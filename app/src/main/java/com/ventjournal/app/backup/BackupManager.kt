package com.ventjournal.app.backup

import com.ventjournal.app.data.EntryRepository
import com.ventjournal.app.data.toBackup
import com.ventjournal.app.data.toEntry
import com.ventjournal.core.backup.BackupCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream

class BackupManager(private val repo: EntryRepository) {
    // Key stretching takes seconds: keep it off the main thread.
    suspend fun export(out: OutputStream, password: CharArray) = withContext(Dispatchers.Default) {
        val bytes = BackupCodec.encrypt(repo.allOnce().map { it.toBackup() }, password)
        withContext(Dispatchers.IO) { out.use { it.write(bytes) } }
    }

    /** Adds entries not already on the phone. All-or-nothing; returns how many were added. */
    suspend fun restore(input: InputStream, password: CharArray): Result<Int> = withContext(Dispatchers.Default) {
        val bytes = withContext(Dispatchers.IO) { input.use { it.readBytes() } }
        val incoming = BackupCodec.decrypt(bytes, password).getOrElse { return@withContext Result.failure(it) }
        val existing = repo.allOnce().map { it.toBackup() }
        val toAdd = BackupCodec.newEntries(existing, incoming)
        repo.addAll(toAdd.map { it.toEntry() })
        Result.success(toAdd.size)
    }
}
