package com.ventjournal.app.backup

import com.ventjournal.app.data.EntryRepository
import com.ventjournal.app.data.toBackup
import com.ventjournal.app.data.toEntry
import com.ventjournal.core.backup.BackupCodec
import java.io.InputStream
import java.io.OutputStream

class BackupManager(private val repo: EntryRepository) {
    suspend fun export(out: OutputStream, password: CharArray) {
        val bytes = BackupCodec.encrypt(repo.allOnce().map { it.toBackup() }, password)
        out.use { it.write(bytes) }
    }

    /** Adds entries not already on the phone. All-or-nothing; returns how many were added. */
    suspend fun restore(input: InputStream, password: CharArray): Result<Int> {
        val bytes = input.use { it.readBytes() }
        val incoming = BackupCodec.decrypt(bytes, password).getOrElse { return Result.failure(it) }
        val existing = repo.allOnce().map { it.toBackup() }
        val toAdd = BackupCodec.newEntries(existing, incoming)
        repo.addAll(toAdd.map { it.toEntry() })
        return Result.success(toAdd.size)
    }
}
