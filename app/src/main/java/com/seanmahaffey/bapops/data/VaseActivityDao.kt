package com.seanmahaffey.bapops.data

import androidx.room3.Dao
import androidx.room3.Delete
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VaseActivityDao {
    @Insert
    suspend fun insert(vaseActivity: VaseActivity): Long

    @Update
    suspend fun update(vaseActivity: VaseActivity)

    @Delete
    suspend fun delete(vaseActivity: VaseActivity)

    @Query("SELECT * FROM vase_activity WHERE id = :id")
    suspend fun getById(id: Long): VaseActivity?

    @Query("SELECT * FROM vase_activity ORDER BY date ASC")
    fun getAllOldestFirst(): Flow<List<VaseActivity>>

    @Query("SELECT * FROM vase_activity ORDER BY date DESC")
    fun getAllNewestFirst(): Flow<List<VaseActivity>>

    @Query("SELECT * FROM vase_activity WHERE isSynced = 0")
    suspend fun getUnsynced(): List<VaseActivity>

    @Query("UPDATE vase_activity SET isSynced = 1, remoteId = :remoteId WHERE id = :id")
    suspend fun markSynced(id: Long, remoteId: Long?)
}
