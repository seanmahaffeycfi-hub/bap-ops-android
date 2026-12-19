package com.seanmahaffey.bapops

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.TextView
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.seanmahaffey.bapops.data.MileageEntry
import com.seanmahaffey.bapops.data.RecordType
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** All logged trips, newest first. Tap one to edit or delete it. */
class TripListActivity : AppCompatActivity() {

    private val viewModel: MileageViewModel by viewModels()
    private var trips: List<MileageEntry> = emptyList()
    private val dateFormat = SimpleDateFormat("MM/dd/yyyy", Locale.US)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_trip_list)

        val listView = findViewById<ListView>(R.id.tripListView)
        val emptyLabel = findViewById<TextView>(R.id.emptyLabel)
        val syncLabel = findViewById<TextView>(R.id.syncStatusLabel)

        findViewById<Button>(R.id.addTripButton).setOnClickListener {
            startActivity(Intent(this, MileageEntryActivity::class.java))
        }
        listView.setOnItemClickListener { _, _, position, _ ->
            startActivity(
                Intent(this, MileageEntryActivity::class.java)
                    .putExtra(MileageEntryActivity.EXTRA_TRIP_ID, trips[position].id)
            )
        }

        lifecycleScope.launch {
            viewModel.trips.collect { list ->
                trips = list
                emptyLabel.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                listView.adapter = ArrayAdapter(
                    this@TripListActivity, android.R.layout.simple_list_item_1, list.map(::label)
                )
            }
        }
        lifecycleScope.launch {
            viewModel.unsyncedCount.collect { n ->
                syncLabel.text = if (n == 0) "All trips uploaded to the Sheet" else "$n change(s) waiting to upload"
            }
        }
    }

    private fun label(trip: MileageEntry): String {
        val tag = if (trip.recordType == RecordType.NONPROFIT_501) "TBAP" else "HTS/Work"
        val miles = String.format(Locale.US, "%.1f mi", trip.miles)
        val route = listOfNotNull(trip.startAddress, trip.endAddress)
            .joinToString(" → ") { it.substringBefore(",") }
        val pending = if (trip.isSynced) "" else "  · not uploaded yet"
        val tripId = (if (trip.isEdited) "E-" else "") + trip.tripNumber
        return "${dateFormat.format(Date(trip.date))} · $tag · $miles$pending" +
            (if (route.isNotEmpty()) "\n$route" else "") +
            "\nTrip ID $tripId"
    }
}
