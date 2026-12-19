package com.seanmahaffey.bapops

import android.content.Context
import com.seanmahaffey.bapops.data.RecordType

/**
 * The trip in progress between Start Trip and End Trip. Kept on the phone
 * (not in the Sheet) so it survives the app closing, the phone sleeping or a
 * restart. Only one trip can be in progress at a time.
 */
data class ActiveTrip(
    val recordType: RecordType,
    val startOdometer: Double,
    val startLat: Double?,
    val startLng: Double?,
    val startAddress: String,
    /** When Start was tapped; also the time in the Trip ID. */
    val startedAt: Long
)

object ActiveTripStore {
    private const val PREFS = "active_trip"

    fun get(context: Context): ActiveTrip? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!p.contains("startedAt")) return null
        val type = runCatching { RecordType.valueOf(p.getString("recordType", "")!!) }.getOrNull() ?: return null
        return ActiveTrip(
            recordType = type,
            startOdometer = java.lang.Double.longBitsToDouble(p.getLong("startOdometer", 0L)),
            startLat = if (p.contains("startLat")) java.lang.Double.longBitsToDouble(p.getLong("startLat", 0L)) else null,
            startLng = if (p.contains("startLng")) java.lang.Double.longBitsToDouble(p.getLong("startLng", 0L)) else null,
            startAddress = p.getString("startAddress", "").orEmpty(),
            startedAt = p.getLong("startedAt", 0L)
        )
    }

    fun save(context: Context, trip: ActiveTrip) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            clear()
            putString("recordType", trip.recordType.name)
            putLong("startOdometer", java.lang.Double.doubleToRawLongBits(trip.startOdometer))
            trip.startLat?.let { putLong("startLat", java.lang.Double.doubleToRawLongBits(it)) }
            trip.startLng?.let { putLong("startLng", java.lang.Double.doubleToRawLongBits(it)) }
            putString("startAddress", trip.startAddress)
            putLong("startedAt", trip.startedAt)
        }.commit()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit()
    }
}
