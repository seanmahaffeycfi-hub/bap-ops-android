package com.seanmahaffey.bapops

import com.google.gson.Gson
import com.seanmahaffey.bapops.data.MileageEntry
import com.seanmahaffey.bapops.data.RecordType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Talks to the trip log's Google Apps Script web app (see sheets/TripLog.gs).
 * Every request carries the shared secret from Settings; the script refuses
 * anything without it. Apps Script answers a POST with a redirect to the
 * result, which OkHttp follows automatically.
 */
object TripSheetClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
    private val gson = Gson()
    private val json = "application/json; charset=utf-8".toMediaType()

    data class Reply(val ok: Boolean = false, val error: String? = null)

    /** Tag values as stored in the Sheet. */
    fun sheetTag(type: RecordType): String = when (type) {
        RecordType.NONPROFIT_501 -> "501"
        RecordType.TAX_1099 -> "1099"
    }

    suspend fun ping(url: String, secret: String): Reply =
        post(url, mapOf("secret" to secret, "action" to "ping"))

    /** Adds or updates the trip: a new row in All Entries, and its row in Current Trips. */
    suspend fun upsert(url: String, secret: String, trip: MileageEntry): Reply =
        post(url, mapOf("secret" to secret, "action" to "upsert", "sync_key" to trip.tripId, "trip" to payload(trip)))

    /** Logs a D- row in All Entries and removes the trip from Current Trips. */
    suspend fun delete(url: String, secret: String, trip: MileageEntry): Reply =
        post(url, mapOf("secret" to secret, "action" to "delete", "sync_key" to trip.tripId, "trip" to payload(trip)))

    private fun payload(trip: MileageEntry): Map<String, Any?> {
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        return mapOf(
            "trip_number" to trip.tripNumber.ifEmpty { MileageEntry.tripNumberFor(trip.createdAt, trip.startMileage) },
            "edited" to trip.isEdited,
            "date" to day.format(Date(trip.date)),
            "start_odometer" to trip.startMileage,
            "start_lat" to trip.startLat,
            "start_lng" to trip.startLng,
            "start_address" to trip.startAddress.orEmpty(),
            "end_odometer" to trip.endMileage,
            "end_lat" to trip.endLat,
            "end_lng" to trip.endLng,
            "end_address" to trip.endAddress.orEmpty(),
            "miles" to Math.round(trip.miles * 10) / 10.0,
            "tag" to sheetTag(trip.recordType),
            "logged_at" to stamp.format(Date(trip.createdAt)),
            "updated_at" to stamp.format(Date(trip.updatedAt)),
            "updated_ms" to trip.updatedAt
        )
    }

    private suspend fun post(url: String, body: Map<String, Any?>): Reply = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .post(gson.toJson(body).toRequestBody(json))
            .build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("Sheet returned HTTP ${response.code}")
            runCatching { gson.fromJson(text, Reply::class.java) }.getOrNull()
                ?: throw IOException(
                    "Unexpected reply from the Sheet - check the web app URL and that it's deployed for \"Anyone\""
                )
        }
    }
}
