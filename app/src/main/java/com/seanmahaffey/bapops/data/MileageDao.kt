package com.seanmahaffey.bapops.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MileageDao {
    @Insert
    suspend fun insert(entry: MileageEntry): Long

    @Update
    suspend fun update(entry: MileageEntry)

    @Query("SELECT * FROM mileage_entries WHERE isDeleted = 0 ORDER BY date DESC, id DESC")
    fun getAllActive(): Flow<List<MileageEntry>>

    @Query("SELECT COUNT(*) FROM mileage_entries WHERE isSynced = 0")
    fun countUnsynced(): Flow<Int>

    @Query("SELECT * FROM mileage_entries WHERE id = :id")
    suspend fun getById(id: Long): MileageEntry?

    /** The most recent trip other than [excludeId] (the one being edited, or -1). */
    @Query("SELECT * FROM mileage_entries WHERE isDeleted = 0 AND id != :excludeId ORDER BY date DESC, id DESC LIMIT 1")
    suspend fun getLastEntryExcluding(excludeId: Long): MileageEntry?

    @Query("SELECT * FROM mileage_entries WHERE isSynced = 0 ORDER BY id")
    suspend fun getUnsynced(): List<MileageEntry>

    /** Only marks synced if the trip wasn't edited again while uploading. */
    @Query("UPDATE mileage_entries SET isSynced = 1 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markSyncedIfUnchanged(id: Long, updatedAt: Long)

    @Query("DELETE FROM mileage_entries WHERE id = :id AND isDeleted = 1")
    suspend fun purgeDeleted(id: Long)
}
