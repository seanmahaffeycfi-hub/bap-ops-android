package com.seanmahaffey.bapops

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.seanmahaffey.bapops.data.AppDatabase
import com.seanmahaffey.bapops.data.VaseActivity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

class VaseActivityViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = AppDatabase.getInstance(application).vaseActivityDao()

    fun saveVaseActivity(vaseActivity: VaseActivity, onSaved: () -> Unit) {
        viewModelScope.launch {
            dao.insert(vaseActivity)
            onSaved()
        }
    }

    fun updateVaseActivity(vaseActivity: VaseActivity, onSaved: () -> Unit) {
        viewModelScope.launch {
            dao.update(vaseActivity)
            onSaved()
        }
    }

    fun loadVaseActivity(id: Long, onLoaded: (VaseActivity?) -> Unit) {
        viewModelScope.launch {
            onLoaded(dao.getById(id))
        }
    }

    fun getAllNewestFirst(): Flow<List<VaseActivity>> = dao.getAllNewestFirst()
}
