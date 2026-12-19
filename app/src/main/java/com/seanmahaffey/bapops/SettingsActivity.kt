package com.seanmahaffey.bapops

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {

    private lateinit var settings: SettingsManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        settings = SettingsManager(this)

        val serverUrlInput = findViewById<android.widget.EditText>(R.id.serverUrlInput)
        val wifiSsidInput = findViewById<android.widget.EditText>(R.id.wifiSsidInput)
        val authTokenInput = findViewById<android.widget.EditText>(R.id.authTokenInput)
        val saveButton = findViewById<android.widget.Button>(R.id.saveSettingsButton)
        val sheetUrlInput = findViewById<android.widget.EditText>(R.id.sheetUrlInput)
        val sheetSecretInput = findViewById<android.widget.EditText>(R.id.sheetSecretInput)
        val sheetTestLabel = findViewById<android.widget.TextView>(R.id.sheetTestLabel)

        sheetUrlInput.setText(settings.sheetUrl)
        sheetSecretInput.setText(settings.sheetSecret)
        if (!Features.NON_DRIVING_ENABLED) {
            findViewById<View>(R.id.djangoSettingsGroup).visibility = View.GONE
        }

        findViewById<android.widget.Button>(R.id.testSheetButton).setOnClickListener {
            val url = sheetUrlInput.text.toString().trim()
            val secret = sheetSecretInput.text.toString().trim()
            if (url.isEmpty() || secret.isEmpty()) {
                sheetTestLabel.text = "Enter the web app URL and secret key first"
                return@setOnClickListener
            }
            sheetTestLabel.text = "Testing…"
            lifecycleScope.launch {
                sheetTestLabel.text = try {
                    val reply = TripSheetClient.ping(url, secret)
                    if (reply.ok) "Connected ✓" else "The Sheet refused it: ${reply.error ?: "unknown error"}"
                } catch (e: Exception) {
                    "Couldn't connect: ${e.message}"
                }
            }
        }

        serverUrlInput.setText(settings.serverBaseUrl)
        wifiSsidInput.setText(settings.targetWifiSsid)
        authTokenInput.setText(settings.authToken)

        // Opened via the "bapops://setup?url=...&ssid=..." QR code from the
        // Django Network Setup page — pre-fill but don't auto-save, so a
        // stale/old QR can't silently overwrite settings without review.
        intent?.data?.let { uri ->
            if (uri.scheme == "bapops" && uri.host == "setup") {
                uri.getQueryParameter("url")?.let { serverUrlInput.setText(it) }
                uri.getQueryParameter("ssid")?.let { wifiSsidInput.setText(it) }
                Toast.makeText(this, "Pre-filled from QR — review and Save", Toast.LENGTH_LONG).show()
            }
        }

        saveButton.setOnClickListener {
            var url = serverUrlInput.text.toString().trim()
            if (url.isNotEmpty() && !url.endsWith("/")) {
                url += "/"
            }
            settings.serverBaseUrl = url
            settings.targetWifiSsid = wifiSsidInput.text.toString().trim()
            settings.authToken = authTokenInput.text.toString().trim()
            settings.sheetUrl = sheetUrlInput.text.toString().trim()
            settings.sheetSecret = sheetSecretInput.text.toString().trim()
            TripUploadWorker.enqueue(this)
            Toast.makeText(this, "Settings saved", Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}