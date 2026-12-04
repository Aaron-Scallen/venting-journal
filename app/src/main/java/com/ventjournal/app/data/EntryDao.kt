package com.ventjournal.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface EntryDao {
    @Query("SELECT * FROM entries ORDER BY createdAt DESC, id DESC")
    fun all(): Flow<List<Entry>>

    @Query("SELECT * FROM entries ORDER BY createdAt ASC, id ASC")
    suspend fun allOnce(): List<Entry>

    @Query("SELECT * FROM entries WHERE id = :id")
    suspend fun get(id: Long): Entry?

    @Insert
    suspend fun insert(entry: Entry): Long

    /** Runs in one transaction: all rows land or none do. */
    @Insert
    suspend fun insertAll(entries: List<Entry>): List<Long>

    @Update
    suspend fun update(entry: Entry)

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE entries SET reply = :reply, repliedAt = :now WHERE id = :id")
    suspend fun setReply(id: Long, reply: String, now: Long)

    @Query("SELECT text FROM draft WHERE id = 1")
    suspend fun draft(): String?

    @Upsert
    suspend fun saveDraft(draft: Draft)

    @Query("DELETE FROM draft")
    suspend fun clearDraft()
}
