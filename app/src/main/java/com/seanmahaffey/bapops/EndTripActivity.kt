package com.seanmahaffey.bapops

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.seanmahaffey.bapops.data.MileageEntry
import com.seanmahaffey.bapops.data.RecordType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * End Trip: confirm the saved start, type the ending odometer, check the
 * auto-captured end location, Save -> summary popup -> Save uploads to the Sheet.
 */
class EndTripActivity : AppCompatActivity() {

    private val viewModel: MileageViewModel by viewModels()
    private val whenFormat = SimpleDateFormat("MM/dd/yyyy h:mm a", Locale.US)
    private var active: ActiveTrip? = null

    private lateinit var startSummary: TextView
    private lateinit var confirmCheck: CheckBox
    private lateinit var odometer: EditText
    private lateinit var address: EditText
    private lateinit var milesLabel: TextView
    private lateinit var saveButton: Button
    private lateinit var location: LocationCapture

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_end_trip)

        startSummary = findViewById(R.id.startSummary)
        confirmCheck = findViewById(R.id.startConfirmCheck)
        odometer = findViewById(R.id.endOdometerInput)
        address = findViewById(R.id.endAddressInput)
        milesLabel = findViewById(R.id.milesLabel)
        saveButton = findViewById(R.id.saveButton)
        location = LocationCapture(this, findViewById(R.id.endLocationStatus), address)

        findViewById<Button>(R.id.editStartButton).setOnClickListener {
            startActivity(Intent(this, StartTripActivity::class.java)
                .putExtra(StartTripActivity.EXTRA_EDIT_START, true))
        }
        findViewById<Button>(R.id.recaptureEndButton).setOnClickListener { location.capture() }
        findViewById<Button>(R.id.cancelButton).setOnClickListener { finish() }
        findViewById<Button>(R.id.discardButton).setOnClickListener { confirmDiscard() }
        saveButton.setOnClickListener { validateAndReview() }
        odometer.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = updateMiles()
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        if (savedInstanceState == null) location.capture()
    }

    override fun onResume() {
        super.onResume()
        // Re-read every time: the start may have just been edited.
        val trip = ActiveTripStore.get(this) ?: return finish()
        if (trip != active) confirmCheck.isChecked = false
        active = trip
        startSummary.text = "${tagLabel(trip.recordType)} · odometer ${formatOdometer(trip.startOdometer)}\n" +
            "${trip.startAddress}\nStarted ${whenFormat.format(Date(trip.startedAt))}"
        updateMiles()
    }

    private fun tagLabel(type: RecordType) = if (type == RecordType.NONPROFIT_501) "TBAP" else "HTS/Work"

    private fun updateMiles() {
        val start = active?.startOdometer
        val end = odometer.text.toString().toDoubleOrNull()
        milesLabel.text = if (start != null && end != null && end >= start)
            String.format(Locale.US, "Miles: %.1f", end - start) else "Miles: —"
    }

    private fun validateAndReview() {
        val trip = active ?: return
        if (!confirmCheck.isChecked) return toast("Confirm the starting info first (or Edit start)")
        val end = odometer.text.toString().trim().toDoubleOrNull()
            ?: return toast("Enter the ending odometer")
        if (end < trip.startOdometer) return toast("Ending odometer can't be less than ${formatOdometer(trip.startOdometer)}")
        val where = address.text.toString().trim()
        if (where.isEmpty()) return toast("Waiting for the end location - or type the address")

        val now = System.currentTimeMillis()
        val entry = MileageEntry(
            date = trip.startedAt,
            startMileage = trip.startOdometer,
            endMileage = end,
            recordType = trip.recordType,
            startLat = trip.startLat, startLng = trip.startLng,
            endLat = location.lat, endLng = location.lng,
            startAddress = trip.startAddress,
            endAddress = where,
            createdAt = trip.startedAt,
            updatedAt = now,
            tripNumber = MileageEntry.tripNumberFor(trip.startedAt, trip.startOdometer)
        )
        val summary = """
            Trip ID: ${entry.tripNumber}
            Date: ${SimpleDateFormat("MM/dd/yyyy", Locale.US).format(Date(trip.startedAt))}
            Trip for: ${tagLabel(trip.recordType)}

            Start: ${formatOdometer(trip.startOdometer)}
            ${trip.startAddress}

            End: ${formatOdometer(end)}
            $where

            Miles: ${String.format(Locale.US, "%.1f", entry.miles)}
        """.trimIndent()

        AlertDialog.Builder(this)
            .setTitle("Save this trip?")
            .setMessage(summary)
            .setPositiveButton("Save") { _, _ -> save(entry) }
            .setNegativeButton("Go back", null)
            .show()
    }

    private fun save(entry: MileageEntry) {
        saveButton.isEnabled = false
        saveButton.text = "Saving…"
        viewModel.saveAndUpload(entry) { message ->
            ActiveTripStore.clear(this)
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private fun confirmDiscard() {
        AlertDialog.Builder(this)
            .setTitle("Discard this trip?")
            .setMessage("The trip in progress is thrown away. Nothing is sent to the Sheet.")
            .setPositiveButton("Discard") { _, _ ->
                ActiveTripStore.clear(this)
                toast("Trip discarded")
                finish()
            }
            .setNegativeButton("Keep it", null)
            .show()
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
