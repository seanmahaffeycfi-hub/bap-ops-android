package com.seanmahaffey.bapops.data

import androidx.room3.Entity
import androidx.room3.PrimaryKey

@Entity(tableName = "vase_activity")
data class VaseActivity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val date: Long,
    val location: String,
    val pocName: String,
    val pocPhone: String,
    val pocEmail: String,
    val address: String,
    val delivered: Int,
    val returned: Int,
    val notes: String,
    val createdAt: Long = System.currentTimeMillis(),
    val isSynced: Boolean = false,
    // The Django-side row id, once this entry has been synced at least once.
    // Needed so a later edit (e.g. more vases returned weeks after delivery)
    // PATCHes the same remote row instead of POSTing a duplicate.
    val remoteId: Long? = null
)
