package com.seanmahaffey.bapops

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.seanmahaffey.bapops.data.AppDatabase
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val uploadTile = findViewById<TextView>(R.id.syncNowButton)

        if (Features.NON_DRIVING_ENABLED) {
            // The other modules still sync by hand, so Upload stays visible.
            findViewById<View>(R.id.otherModulesGroup).visibility = View.VISIBLE
            uploadTile.visibility = View.VISIBLE
            uploadTile.text = "Sync now"
        } else {
            // Trips upload on their own; the tile only appears while some are waiting.
            val dao = AppDatabase.getInstance(this).mileageDao()
            lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.STARTED) {
                    dao.countUnsynced().collect { waiting ->
                        uploadTile.visibility = if (waiting > 0) View.VISIBLE else View.GONE
                        uploadTile.text = "Upload now\n($waiting waiting)"
                    }
                }
            }
        }

        findViewById<View>(R.id.addExpenseButton).setOnClickListener {
            startActivity(Intent(this, ExpenseEntryActivity::class.java))
        }
        findViewById<View>(R.id.addDonationButton).setOnClickListener {
            startActivity(Intent(this, DonationEntryActivity::class.java))
        }
        findViewById<View>(R.id.addVaseActivityButton).setOnClickListener {
            startActivity(Intent(this, VaseActivityListActivity::class.java))
        }
        findViewById<View>(R.id.addMileageButton).setOnClickListener {
            startActivity(Intent(this, TripListActivity::class.java))
        }
        findViewById<View>(R.id.settingsButton).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        uploadTile.setOnClickListener { syncNow() }
        findViewById<View>(R.id.tripTile).setOnClickListener {
            val target = if (ActiveTripStore.get(this) == null) StartTripActivity::class.java else EndTripActivity::class.java
            startActivity(Intent(this, target))
        }
    }

    override fun onResume() {
        super.onResume()
        // Start Trip becomes End Trip while one is in progress.
        val tile = findViewById<TextView>(R.id.tripTile)
        val active = ActiveTripStore.get(this)
        if (active == null) {
            tile.text = "Start Trip"
            tile.setCompoundDrawablesRelativeWithIntrinsicBounds(0, R.drawable.ic_tile_start, 0, 0)
        } else {
            val started = java.text.SimpleDateFormat("h:mm a", java.util.Locale.US).format(java.util.Date(active.startedAt))
            tile.text = "End Trip\nsince $started"
            tile.setCompoundDrawablesRelativeWithIntrinsicBounds(0, R.drawable.ic_tile_end, 0, 0)
        }
    }

    private fun syncNow() {
        lifecycleScope.launch {
            val result = SyncManager(this@MainActivity).syncAll()
            val message = when (result) {
                is SyncResult.Success -> "Uploaded ${result.count} change(s)"
                is SyncResult.NotOnTargetNetwork -> "Not on the target network. Detected: \"${result.detectedSsid}\""
                is SyncResult.MissingSettings -> "Finish setup in Settings first"
                is SyncResult.NetworkError -> "Upload failed: ${result.message}"
            }
            Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
        }
    }
}
