package com.seanmahaffey.bapops

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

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
            Toast.makeText(this, "Settings saved", Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}