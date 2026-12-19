package com.seanmahaffey.bapops

import android.Manifest
import android.content.pm.PackageManager
import android.widget.EditText
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * GPS + street address for one screen. Create it in onCreate (it registers the
 * permission request). capture() fills [addressField] from the Geocoder and
 * reports progress in [status]; the address stays editable either way.
 */
class LocationCapture(
    private val activity: ComponentActivity,
    private val status: TextView,
    private val addressField: EditText
) {
    var lat: Double? = null
        private set
    var lng: Double? = null
        private set

    private val permission =
        activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) fetch() else status.text = "No location permission - type the address"
        }

    fun restore(lat: Double?, lng: Double?) {
        this.lat = lat; this.lng = lng
    }

    fun capture() {
        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.ACCESS_FINE_LOCATION)
            == PackageManager.PERMISSION_GRANTED
        ) fetch() else permission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun fetch() {
        status.text = "Getting location…"
        activity.lifecycleScope.launch {
            val location = runCatching {
                LocationServices.getFusedLocationProviderClient(activity)
                    .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token)
                    .await()
            }.getOrNull()
            if (location == null) {
                status.text = "Couldn't get GPS - tap Recapture, or type the address"
                return@launch
            }
            lat = location.latitude; lng = location.longitude
            status.text = "GPS captured ✓  Looking up address…"
            val address = AddressLookup.lookup(activity, location.latitude, location.longitude)
            if (address != null) {
                addressField.setText(address)
                status.text = "GPS captured ✓  Check the address, edit if needed"
            } else {
                status.text = "GPS captured ✓  (no address found - type it)"
            }
        }
    }
}
