package com.seanmahaffey.bapops

import android.content.res.ColorStateList
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.seanmahaffey.bapops.data.RecordType

/**
 * Start Trip: pick TBAP or HTS/Work, type the odometer, check the auto-captured
 * start location, tap Start. The start is saved on the phone (ActiveTripStore)
 * until End Trip. Open with EXTRA_EDIT_START to correct the trip in progress.
 */
class StartTripActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_EDIT_START = "edit_start"
    }

    private val viewModel: MileageViewModel by viewModels()
    private var recordType: RecordType? = null
    private var editing: ActiveTrip? = null

    private lateinit var tbapButton: Button
    private lateinit var htsButton: Button
    private lateinit var odometer: EditText
    private lateinit var address: EditText
    private lateinit var location: LocationCapture

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_start_trip)

        tbapButton = findViewById(R.id.typeTbapButton)
        htsButton = findViewById(R.id.typeHtsButton)
        odometer = findViewById(R.id.startOdometerInput)
        address = findViewById(R.id.startAddressInput)
        location = LocationCapture(this, findViewById(R.id.startLocationStatus), address)

        tbapButton.setOnClickListener { selectType(RecordType.NONPROFIT_501) }
        htsButton.setOnClickListener { selectType(RecordType.TAX_1099) }
        findViewById<Button>(R.id.recaptureStartButton).setOnClickListener { location.capture() }
        findViewById<Button>(R.id.cancelButton).setOnClickListener { finish() }
        findViewById<Button>(R.id.startButton).setOnClickListener { validateAndStart() }
        selectType(null)

        val active = ActiveTripStore.get(this)
        if (intent.getBooleanExtra(EXTRA_EDIT_START, false) && active != null) {
            editing = active
            findViewById<TextView>(R.id.titleLabel).text = "Edit Start"
            findViewById<Button>(R.id.startButton).text = "Update start"
            selectType(active.recordType)
            odometer.setText(formatOdometer(active.startOdometer))
            address.setText(active.startAddress)
            location.restore(active.startLat, active.startLng)
            findViewById<TextView>(R.id.startLocationStatus).text =
                if (active.startLat != null) "GPS captured ✓" else "No GPS - address typed"
        } else if (savedInstanceState == null) {
            location.capture()
        }
    }

    private fun selectType(type: RecordType?) {
        recordType = type
        val on = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.sage_serenity))
        val off = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.bloom_blush))
        tbapButton.backgroundTintList = if (type == RecordType.NONPROFIT_501) on else off
        htsButton.backgroundTintList = if (type == RecordType.TAX_1099) on else off
        tbapButton.text = if (type == RecordType.NONPROFIT_501) "✓ TBAP" else "TBAP"
        htsButton.text = if (type == RecordType.TAX_1099) "✓ HTS / Work" else "HTS / Work"
    }

    private fun validateAndStart() {
        val type = recordType ?: return toast("Pick TBAP or HTS/Work")
        val start = odometer.text.toString().trim().toDoubleOrNull()
            ?: return toast("Enter the starting odometer")
        val where = address.text.toString().trim()
        if (where.isEmpty()) return toast("Waiting for the start location - or type the address")

        val trip = ActiveTrip(
            recordType = type,
            startOdometer = start,
            startLat = location.lat,
            startLng = location.lng,
            startAddress = where,
            startedAt = editing?.startedAt ?: System.currentTimeMillis()
        )
        viewModel.previousTrip(-1L) { previous ->
            if (previous != null && previous.endMileage == start) {
                AlertDialog.Builder(this)
                    .setTitle("Same odometer as last trip")
                    .setMessage("Starting odometer ${formatOdometer(start)} matches the last trip's ending odometer. Start anyway?")
                    .setPositiveButton("Start") { _, _ -> save(trip) }
                    .setNegativeButton("Go back", null)
                    .show()
            } else {
                save(trip)
            }
        }
    }

    private fun save(trip: ActiveTrip) {
        ActiveTripStore.save(this, trip)
        toast(if (editing == null) "Trip started" else "Start updated")
        finish()
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}

/** 50211.0 -> "50211", 50211.2 -> "50211.2" */
fun formatOdometer(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
