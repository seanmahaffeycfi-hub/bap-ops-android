package com.seanmahaffey.bapops

import android.content.Context
import com.seanmahaffey.bapops.data.AppDatabase
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SyncManager(private val context: Context) {

    private val settings = SettingsManager(context)
    private val isoDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private suspend fun checkPreconditions(): SyncResult? {
        val detectedSsid = withTimeoutOrNull(5000) { WifiChecker.getCurrentSsid(context) } ?: ""
        if (!detectedSsid.equals(settings.targetWifiSsid, ignoreCase = true)) {
            return SyncResult.NotOnTargetNetwork(detectedSsid)
        }
        if (settings.serverBaseUrl.isBlank() || settings.authToken.isBlank()) {
            return SyncResult.MissingSettings
        }
        return null
    }

    suspend fun syncExpenses(): SyncResult {
        checkPreconditions()?.let { return it }

        val dao = AppDatabase.getInstance(context).expenseDao()
        val unsynced = dao.getUnsynced()
        if (unsynced.isEmpty()) return SyncResult.Success(0)

        val api = RetrofitClient.create(settings.serverBaseUrl, settings.authToken)
        var successCount = 0

        for (expense in unsynced) {
            try {
                val payload = ExpenseApiPayload(
                    date = isoDateFormat.format(Date(expense.date)),
                    description = expense.description,
                    amount = String.format(Locale.US, "%.2f", expense.amount),
                    record_type = expense.recordType.name,
                    is_car_expense = expense.isCarExpense,
                    receipt_image_url = null,
                    ocr_raw_text = expense.ocrRawText
                )
                val response = api.postExpense(payload)
                if (response.isSuccessful) {
                    dao.markSynced(expense.id)
                    successCount++
                } else {
                    val errorBody = response.errorBody()?.string() ?: "Unknown error"
                    return SyncResult.NetworkError("Expense rejected (${response.code()}): $errorBody")
                }
            } catch (e: Exception) {
                return SyncResult.NetworkError(e.message ?: "Unknown error")
            }
        }
        return SyncResult.Success(successCount)
    }

    suspend fun syncDonations(): SyncResult {
        checkPreconditions()?.let { return it }

        val dao = AppDatabase.getInstance(context).donationDao()
        val unsynced = dao.getUnsynced()
        if (unsynced.isEmpty()) return SyncResult.Success(0)

        val api = RetrofitClient.create(settings.serverBaseUrl, settings.authToken)
        var successCount = 0

        for (donation in unsynced) {
            try {
                val payload = DonationApiPayload(
                    date = isoDateFormat.format(Date(donation.date)),
                    description = donation.description,
                    value = String.format(Locale.US, "%.2f", donation.value),
                    donor_name = donation.donorName,
                    receipt_generated = donation.receiptGenerated
                )
                val response = api.postDonation(payload)
                if (response.isSuccessful) {
                    dao.markSynced(donation.id)
                    successCount++
                } else {
                    val errorBody = response.errorBody()?.string() ?: "Unknown error"
                    return SyncResult.NetworkError("Donation rejected (${response.code()}): $errorBody")
                }
            } catch (e: Exception) {
                return SyncResult.NetworkError(e.message ?: "Unknown error")
            }
        }
        return SyncResult.Success(successCount)
    }

    suspend fun syncVaseActivity(): SyncResult {
        checkPreconditions()?.let { return it }

        val dao = AppDatabase.getInstance(context).vaseActivityDao()
        val unsynced = dao.getUnsynced()
        if (unsynced.isEmpty()) return SyncResult.Success(0)

        val api = RetrofitClient.create(settings.serverBaseUrl, settings.authToken)
        var successCount = 0

        for (vase in unsynced) {
            try {
                val payload = VaseActivityApiPayload(
                    date = isoDateFormat.format(Date(vase.date)),
                    location = vase.location,
                    poc_name = vase.pocName,
                    poc_phone = vase.pocPhone,
                    poc_email = vase.pocEmail,
                    address = vase.address,
                    delivered = vase.delivered,
                    returned = vase.returned,
                    notes = vase.notes
                )
                // A row already synced once (remoteId set) means this is an
                // edit — e.g. more vases returned weeks after delivery — so
                // PATCH the existing remote row instead of POSTing a duplicate.
                val response = if (vase.remoteId != null) {
                    api.patchVaseActivity(vase.remoteId, payload)
                } else {
                    api.postVaseActivity(payload)
                }
                if (response.isSuccessful) {
                    val remoteId = response.body()?.id ?: vase.remoteId
                    dao.markSynced(vase.id, remoteId)
                    successCount++
                } else {
                    val errorBody = response.errorBody()?.string() ?: "Unknown error"
                    return SyncResult.NetworkError("Vase activity rejected (${response.code()}): $errorBody")
                }
            } catch (e: Exception) {
                return SyncResult.NetworkError(e.message ?: "Unknown error")
            }
        }
        return SyncResult.Success(successCount)
    }

    /** Trips go to the Google Sheet over any internet connection (no Wi-Fi gate). */
    suspend fun syncTrips(): SyncResult {
        val url = settings.sheetUrl
        val secret = settings.sheetSecret
        if (url.isBlank() || secret.isBlank()) return SyncResult.MissingSettings

        val dao = AppDatabase.getInstance(context).mileageDao()
        val pending = dao.getUnsynced()
        var count = 0
        for (trip in pending) {
            try {
                val reply = if (trip.isDeleted) {
                    TripSheetClient.delete(url, secret, trip)
                } else {
                    TripSheetClient.upsert(url, secret, trip)
                }
                if (!reply.ok) return SyncResult.NetworkError("The Sheet refused a trip: ${reply.error ?: "unknown error"}")
                if (trip.isDeleted) dao.purgeDeleted(trip.id) else dao.markSyncedIfUnchanged(trip.id, trip.updatedAt)
                count++
            } catch (e: Exception) {
                return SyncResult.NetworkError(e.message ?: "Couldn't reach the Sheet")
            }
        }
        return SyncResult.Success(count)
    }

    suspend fun syncAll(): SyncResult {
        // Driving-only mode: just the trip log (see Features).
        if (!Features.NON_DRIVING_ENABLED) return syncTrips()

        checkPreconditions()?.let { return it }
        var totalCount = 0
        val steps: List<suspend () -> SyncResult> =
            listOf(::syncExpenses, ::syncDonations, ::syncVaseActivity, ::syncTrips)
        for (step in steps) {
            when (val result = step()) {
                is SyncResult.Success -> totalCount += result.count
                else -> return result
            }
        }
        return SyncResult.Success(totalCount)
    }
}

sealed class SyncResult {
    data class Success(val count: Int) : SyncResult()
    data class NotOnTargetNetwork(val detectedSsid: String) : SyncResult()
    object MissingSettings : SyncResult()
    data class NetworkError(val message: String) : SyncResult()
}