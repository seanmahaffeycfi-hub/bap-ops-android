package com.seanmahaffey.bapops

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.RadioButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.seanmahaffey.bapops.data.MileageEntry
import com.seanmahaffey.bapops.data.RecordType
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Add or edit one trip. Open with EXTRA_TRIP_ID to edit. */
class MileageEntryActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_TRIP_ID = "trip_id"
    }

    private val viewModel: MileageViewModel by viewModels()
    private val displayDateFormat = SimpleDateFormat("MM/dd/yyyy", Locale.US)

    private var editing: MileageEntry? = null
    private var selectedDateMillis: Long = System.currentTimeMillis()
    private var startLat: Double? = null
    private var startLng: Double? = null
    private var endLat: Double? = null
    private var endLng: Double? = null
    private var pendingTarget: End? = null

    private enum class End { START, END }

    private lateinit var dateButton: Button
    private lateinit var radio501: RadioButton
    private lateinit var radio1099: RadioButton
    private lateinit var startOdometer: EditText
    private lateinit var endOdometer: EditText
    private lateinit var startAddress: EditText
    private lateinit var endAddress: EditText
    private lateinit var startStatus: TextView
    private lateinit var endStatus: TextView
    private lateinit var milesLabel: TextView

    private val requestLocationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val target = pendingTarget
            pendingTarget = null
            if (granted && target != null) captureLocation(target)
            else if (!granted) toast("Location permission is needed to capture GPS. You can type the address instead.")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_mileage_entry)

        dateButton = findViewById(R.id.dateButton)
        radio501 = findViewById(R.id.radio501)
        radio1099 = findViewById(R.id.radio1099)
        startOdometer = findViewById(R.id.startMileageInput)
        endOdometer = findViewById(R.id.endMileageInput)
        startAddress = findViewById(R.id.startAddressInput)
        endAddress = findViewById(R.id.endAddressInput)
        startStatus = findViewById(R.id.startLocationLabel)
        endStatus = findViewById(R.id.endLocationLabel)
        milesLabel = findViewById(R.id.milesLabel)

        dateButton.text = displayDateFormat.format(selectedDateMillis)
        dateButton.setOnClickListener { showDatePicker() }
        findViewById<Button>(R.id.captureStartLocationButton).setOnClickListener { requestCapture(End.START) }
        findViewById<Button>(R.id.captureEndLocationButton).setOnClickListener { requestCapture(End.END) }
        findViewById<Button>(R.id.saveButton).setOnClickListener { validateAndSave() }
        findViewById<Button>(R.id.cancelButton).setOnClickListener { finish() }
        findViewById<Button>(R.id.deleteButton).setOnClickListener { confirmDelete() }

        val watcher = object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = updateMiles()
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        }
        startOdometer.addTextChangedListener(watcher)
        endOdometer.addTextChangedListener(watcher)

        val tripId = intent.getLongExtra(EXTRA_TRIP_ID, 0L)
        if (tripId != 0L) {
            findViewById<TextView>(R.id.titleLabel).text = "Edit Trip"
            viewModel.load(tripId) { trip -> if (trip != null) populate(trip) else finish() }
        }
    }

    private fun populate(trip: MileageEntry) {
        editing = trip
        selectedDateMillis = trip.date
        dateButton.text = displayDateFormat.format(trip.date)
        radio501.isChecked = trip.recordType == RecordType.NONPROFIT_501
        radio1099.isChecked = trip.recordType == RecordType.TAX_1099
        startOdometer.setText(formatOdometer(trip.startMileage))
        endOdometer.setText(formatOdometer(trip.endMileage))
        startAddress.setText(trip.startAddress.orEmpty())
        endAddress.setText(trip.endAddress.orEmpty())
        startLat = trip.startLat; startLng = trip.startLng
        endLat = trip.endLat; endLng = trip.endLng
        startStatus.text = if (trip.startLat != null) "GPS captured ✓" else "No GPS"
        endStatus.text = if (trip.endLat != null) "GPS captured ✓" else "No GPS"
        findViewById<View>(R.id.deleteButton).visibility = View.VISIBLE
    }

    private fun formatOdometer(value: Double): String =
        if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

    private fun updateMiles() {
        val start = startOdometer.text.toString().toDoubleOrNull()
        val end = endOdometer.text.toString().toDoubleOrNull()
        milesLabel.text = if (start != null && end != null && end >= start) {
            String.format(Locale.US, "Miles: %.1f", end - start)
        } else {
            "Miles: —"
        }
    }

    private fun showDatePicker() {
        val calendar = Calendar.getInstance().apply { timeInMillis = selectedDateMillis }
        android.app.DatePickerDialog(
            this,
            { _, year, month, day ->
                calendar.set(year, month, day)
                selectedDateMillis = calendar.timeInMillis
                dateButton.text = displayDateFormat.format(selectedDateMillis)
            },
            calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    // --- GPS + address ---
    private fun requestCapture(target: End) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            == PackageManager.PERMISSION_GRANTED
        ) {
            captureLocation(target)
        } else {
            pendingTarget = target
            requestLocationPermission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun captureLocation(target: End) {
        val status = if (target == End.START) startStatus else endStatus
        val addressField = if (target == End.START) startAddress else endAddress
        status.text = "Getting GPS…"
        lifecycleScope.launch {
            val location = runCatching {
                LocationServices.getFusedLocationProviderClient(this@MileageEntryActivity)
                    .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token)
                    .await()
            }.getOrNull()
            if (location == null) {
                status.text = "Couldn't get GPS - try again, or type the address"
                return@launch
            }
            if (target == End.START) {
                startLat = location.latitude; startLng = location.longitude
            } else {
                endLat = location.latitude; endLng = location.longitude
            }
            status.text = "GPS captured ✓  Looking up address…"
            val address = AddressLookup.lookup(this@MileageEntryActivity, location.latitude, location.longitude)
            if (address != null) {
                addressField.setText(address)
                status.text = "GPS captured ✓"
            } else {
                status.text = "GPS captured ✓  (address lookup unavailable - type it)"
            }
        }
    }

    // --- save / delete ---
    private fun validateAndSave() {
        val recordType = when {
            radio501.isChecked -> RecordType.NONPROFIT_501
            radio1099.isChecked -> RecordType.TAX_1099
            else -> return toast("Pick TBAP or HTS/Work")
        }
        val start = startOdometer.text.toString().trim().toDoubleOrNull()
            ?: return toast("Enter the starting odometer")
        val end = endOdometer.text.toString().trim().toDoubleOrNull()
            ?: return toast("Enter the ending odometer")
        if (end < start) return toast("Ending odometer can't be less than starting odometer")

        val now = System.currentTimeMillis()
        val base = editing
        val trip = (base ?: MileageEntry(
            date = selectedDateMillis, startMileage = start, endMileage = end, recordType = recordType,
            startLat = null, startLng = null, endLat = null, endLng = null, createdAt = now,
            tripNumber = MileageEntry.tripNumberFor(now, start)
        )).copy(
            date = selectedDateMillis,
            startMileage = start,
            endMileage = end,
            recordType = recordType,
            startLat = startLat, startLng = startLng,
            endLat = endLat, endLng = endLng,
            startAddress = startAddress.text.toString().trim().ifEmpty { null },
            endAddress = endAddress.text.toString().trim().ifEmpty { null },
            updatedAt = now,
            isSynced = false,
            isEdited = base != null
        )

        viewModel.previousTrip(base?.id ?: -1L) { previous ->
            if (previous != null && previous.endMileage == start) {
                AlertDialog.Builder(this)
                    .setTitle("Same odometer as last trip")
                    .setMessage("Starting odometer ${formatOdometer(start)} matches the last trip's ending odometer. Save anyway?")
                    .setPositiveButton("Save") { _, _ -> save(trip) }
                    .setNegativeButton("Go back", null)
                    .show()
            } else {
                save(trip)
            }
        }
    }

    private fun save(trip: MileageEntry) {
        viewModel.save(trip) {
            toast(if (editing == null) "Trip saved" else "Trip updated")
            finish()
        }
    }

    private fun confirmDelete() {
        val trip = editing ?: return
        AlertDialog.Builder(this)
            .setTitle("Delete this trip?")
            .setMessage("It will also be removed from the Sheet.")
            .setPositiveButton("Delete") { _, _ ->
                viewModel.delete(trip) {
                    toast("Trip deleted")
                    finish()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
