package com.seanmahaffey.bapops

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.seanmahaffey.bapops.data.VaseActivity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class VaseActivityEntryActivity : AppCompatActivity() {

    private val viewModel: VaseActivityViewModel by viewModels()

    private var selectedDateMillis: Long = System.currentTimeMillis()
    private val displayDateFormat = SimpleDateFormat("MM/dd/yyyy", Locale.US)

    // Non-zero when opened to edit an existing delivery rather than create a new one.
    private var existingId: Long = 0L
    private val isEditMode: Boolean get() = existingId != 0L
    private var loadedEntity: VaseActivity? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_vase_activity_entry)

        existingId = intent.getLongExtra(EXTRA_VASE_ACTIVITY_ID, 0L)

        val dateButton = findViewById<Button>(R.id.dateButton)
        val saveButton = findViewById<Button>(R.id.saveButton)
        val deliveredInput = findViewById<EditText>(R.id.deliveredInput)
        val returnedInput = findViewById<EditText>(R.id.returnedInput)

        dateButton.text = displayDateFormat.format(selectedDateMillis)
        dateButton.setOnClickListener { showDatePicker(dateButton) }
        saveButton.setOnClickListener { saveVaseActivity() }

        val shortWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { updateShortValue() }
        }
        deliveredInput.addTextChangedListener(shortWatcher)
        returnedInput.addTextChangedListener(shortWatcher)

        if (isEditMode) {
            saveButton.text = "Save Changes"
            viewModel.loadVaseActivity(existingId) { existing ->
                existing?.let {
                    loadedEntity = it
                    populateAndLockDeliveryFields(it)
                }
            }
        } else {
            updateShortValue()
        }
    }

    private fun populateAndLockDeliveryFields(entry: VaseActivity) {
        selectedDateMillis = entry.date

        findViewById<Button>(R.id.dateButton).apply {
            text = displayDateFormat.format(selectedDateMillis)
            isEnabled = false
        }
        findViewById<EditText>(R.id.locationInput).apply { setText(entry.location); isEnabled = false }
        findViewById<EditText>(R.id.pocNameInput).apply { setText(entry.pocName); isEnabled = false }
        findViewById<EditText>(R.id.pocPhoneInput).apply { setText(entry.pocPhone); isEnabled = false }
        findViewById<EditText>(R.id.pocEmailInput).apply { setText(entry.pocEmail); isEnabled = false }
        findViewById<EditText>(R.id.addressInput).apply { setText(entry.address); isEnabled = false }
        findViewById<EditText>(R.id.deliveredInput).apply { setText(entry.delivered.toString()); isEnabled = false }

        // Only these two stay editable, and stay editable forever — this
        // entry never re-locks them, no matter how much time passes.
        findViewById<EditText>(R.id.returnedInput).setText(entry.returned.toString())
        findViewById<EditText>(R.id.notesInput).setText(entry.notes)

        updateShortValue()
    }

    private fun updateShortValue() {
        val delivered = findViewById<EditText>(R.id.deliveredInput).text.toString().toIntOrNull() ?: 0
        val returned = findViewById<EditText>(R.id.returnedInput).text.toString().toIntOrNull() ?: 0
        findViewById<TextView>(R.id.shortValue).text = "Short: ${delivered - returned}"
    }

    private fun showDatePicker(dateButton: Button) {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = selectedDateMillis
        android.app.DatePickerDialog(
            this,
            { _, year, month, dayOfMonth ->
                calendar.set(year, month, dayOfMonth)
                selectedDateMillis = calendar.timeInMillis
                dateButton.text = displayDateFormat.format(selectedDateMillis)
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun saveVaseActivity() {
        val location = findViewById<EditText>(R.id.locationInput).text.toString().trim()
        val pocName = findViewById<EditText>(R.id.pocNameInput).text.toString().trim()
        val pocPhone = findViewById<EditText>(R.id.pocPhoneInput).text.toString().trim()
        val pocEmail = findViewById<EditText>(R.id.pocEmailInput).text.toString().trim()
        val address = findViewById<EditText>(R.id.addressInput).text.toString().trim()
        val delivered = findViewById<EditText>(R.id.deliveredInput).text.toString().trim().toIntOrNull() ?: 0
        val returned = findViewById<EditText>(R.id.returnedInput).text.toString().trim().toIntOrNull() ?: 0
        val notes = findViewById<EditText>(R.id.notesInput).text.toString().trim()

        if (!isEditMode && location.isEmpty()) {
            Toast.makeText(this, "Enter the location", Toast.LENGTH_SHORT).show()
            return
        }
        if (!isEditMode && delivered == 0 && returned == 0) {
            Toast.makeText(this, "Enter at least one of delivered or returned", Toast.LENGTH_SHORT).show()
            return
        }
        if (returned > delivered) {
            Toast.makeText(this, "Returned can't exceed delivered", Toast.LENGTH_SHORT).show()
            return
        }

        if (isEditMode) {
            val original = loadedEntity ?: return
            // Delivery fields are locked in the UI, so only returned/notes
            // can actually have changed here — copy() preserves everything
            // else (id, remoteId, createdAt, delivered, location, etc.).
            // isSynced resets to false so this edit actually gets pushed.
            val updated = original.copy(
                returned = returned,
                notes = notes,
                isSynced = false
            )
            viewModel.updateVaseActivity(updated) {
                Toast.makeText(this, "Vase activity updated", Toast.LENGTH_SHORT).show()
                finish()
            }
        } else {
            val vaseActivity = VaseActivity(
                date = selectedDateMillis,
                location = location,
                pocName = pocName,
                pocPhone = pocPhone,
                pocEmail = pocEmail,
                address = address,
                delivered = delivered,
                returned = returned,
                notes = notes
            )
            viewModel.saveVaseActivity(vaseActivity) {
                Toast.makeText(this, "Vase activity saved", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    companion object {
        const val EXTRA_VASE_ACTIVITY_ID = "extra_vase_activity_id"
    }
}
