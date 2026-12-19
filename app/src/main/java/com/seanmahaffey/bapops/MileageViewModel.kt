package com.seanmahaffey.bapops

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.seanmahaffey.bapops.data.AppDatabase
import com.seanmahaffey.bapops.data.MileageEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

class MileageViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = AppDatabase.getInstance(application).mileageDao()

    val trips: Flow<List<MileageEntry>> = dao.getAllActive()
    val unsyncedCount: Flow<Int> = dao.countUnsynced()

    fun load(id: Long, onLoaded: (MileageEntry?) -> Unit) {
        viewModelScope.launch { onLoaded(dao.getById(id)) }
    }

    /** The most recent other trip, for the back-to-back odometer warning. */
    fun previousTrip(excludeId: Long, onLoaded: (MileageEntry?) -> Unit) {
        viewModelScope.launch { onLoaded(dao.getLastEntryExcluding(excludeId)) }
    }

    fun save(entry: MileageEntry, onSaved: () -> Unit) {
        viewModelScope.launch {
            if (entry.id == 0L) dao.insert(entry) else dao.update(entry)
            TripUploadWorker.enqueue(getApplication())
            onSaved()
        }
    }

    /**
     * Saves a finished trip and uploads it right away. If the Sheet can't be
     * reached it stays queued and the background upload takes over.
     */
    fun saveAndUpload(entry: MileageEntry, onDone: (message: String) -> Unit) {
        viewModelScope.launch {
            dao.insert(entry)
            val message = when (val result = SyncManager(getApplication()).syncTrips()) {
                is SyncResult.Success -> "Trip saved and uploaded to the Sheet ✓"
                is SyncResult.MissingSettings -> "Trip saved. Finish the Sheet setup in Settings to upload it."
                is SyncResult.NetworkError, is SyncResult.NotOnTargetNetwork -> {
                    TripUploadWorker.enqueue(getApplication())
                    "Trip saved. No connection to the Sheet - it will upload automatically."
                }
            }
            onDone(message)
        }
    }

    fun delete(entry: MileageEntry, onDeleted: () -> Unit) {
        viewModelScope.launch {
            dao.update(entry.copy(isDeleted = true, isSynced = false, updatedAt = System.currentTimeMillis()))
            TripUploadWorker.enqueue(getApplication())
            onDeleted()
        }
    }
}
