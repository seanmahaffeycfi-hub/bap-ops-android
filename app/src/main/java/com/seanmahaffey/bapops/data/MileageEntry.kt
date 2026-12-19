package com.seanmahaffey.bapops.data

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * One reportable trip. Only TBAP (501) and HTS/Work (1099) trips are logged;
 * any mileage not logged here is personal by definition.
 *
 * tripId is the hidden sync key the Google Sheet matches rows on.
 * tripNumber is the Trip ID people see: MMDDYYHHMM when first saved + the
 * last 3 digits of the starting odometer. It never changes; the Sheet adds
 * E- / D- in front for edited / deleted trips. isDeleted is a tombstone: the
 * row stays until its delete has reached the Sheet.
 */
@Entity(
    tableName = "mileage_entries",
    indices = [Index(value = ["tripId"], unique = true)]
)
data class MileageEntry(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(defaultValue = "''")
    val tripId: String = UUID.randomUUID().toString(),
    val date: Long,
    val startMileage: Double,
    val endMileage: Double,
    val recordType: RecordType,
    val startLat: Double?,
    val startLng: Double?,
    val endLat: Double?,
    val endLng: Double?,
    val startAddress: String? = null,
    val endAddress: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0")
    val updatedAt: Long = System.currentTimeMillis(),
    val isSynced: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val isDeleted: Boolean = false,
    @ColumnInfo(defaultValue = "''")
    val tripNumber: String = "",
    @ColumnInfo(defaultValue = "0")
    val isEdited: Boolean = false
) {
    val miles: Double get() = endMileage - startMileage

    companion object {
        /** MMDDYYHHMM of [submittedAt] + last 3 whole digits of [startOdometer]. */
        fun tripNumberFor(submittedAt: Long, startOdometer: Double): String =
            SimpleDateFormat("MMddyyHHmm", Locale.US).format(Date(submittedAt)) +
                String.format(Locale.US, "%03d", startOdometer.toLong() % 1000)
    }
}
