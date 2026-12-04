package com.ventjournal.app.data

import kotlinx.coroutines.flow.Flow

class EntryRepository(private val dao: EntryDao) {
    /** Newest first. */
    fun entries(): Flow<List<Entry>> = dao.all()
    suspend fun allOnce(): List<Entry> = dao.allOnce()
    suspend fun add(text: String, now: Long): Long = dao.insert(Entry(createdAt = now, text = text))
    suspend fun addAll(entries: List<Entry>) { dao.insertAll(entries) }
    suspend fun update(entry: Entry) = dao.update(entry)
    suspend fun delete(id: Long) = dao.delete(id)
    suspend fun get(id: Long): Entry? = dao.get(id)
    suspend fun setReply(id: Long, reply: String, now: Long) = dao.setReply(id, reply, now)
}

class DraftStore(private val dao: EntryDao) {
    suspend fun save(text: String) = dao.saveDraft(Draft(text = text))
    suspend fun load(): String? = dao.draft()
    suspend fun clear() = dao.clearDraft()
}
