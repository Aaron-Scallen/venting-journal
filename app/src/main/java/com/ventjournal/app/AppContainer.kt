package com.ventjournal.app

import android.content.Context
import com.ventjournal.app.backup.BackupManager
import com.ventjournal.app.data.Draft
import com.ventjournal.app.data.DraftStore
import com.ventjournal.app.data.EntryRepository
import com.ventjournal.app.data.JournalDatabase
import com.ventjournal.app.security.KeyManager
import com.ventjournal.app.security.LockState
import com.ventjournal.app.settings.ApiKeyStore
import com.ventjournal.app.speech.Speech
import com.ventjournal.app.speech.SpeechInput
import com.ventjournal.core.reply.KindWordsClient

/** Hand-wired dependencies. The database exists only while the journal is unlocked. */
class AppContainer(private val app: Context) {
    val keyManager by lazy { KeyManager(app) }
    val apiKeys by lazy { ApiKeyStore(app) }
    val kindWords by lazy { KindWordsClient(apiKey = { apiKeys.get() }) }
    val speech: Speech by lazy { SpeechInput(app) }

    @Volatile private var db: JournalDatabase? = null

    val lockState = LockState(
        saveDraft = { text -> db?.entryDao()?.saveDraft(Draft(text = text)) },
        closeDatabase = { db?.close(); db = null },
    )

    /** Opens the database right away (so a wrong key fails here, not on the first query), then forgets the key. */
    fun unlockWith(passphrase: ByteArray) {
        try {
            val opened = JournalDatabase.open(app, passphrase.copyOf())
            try {
                opened.openHelper.writableDatabase
            } catch (e: Exception) {
                opened.close(); throw e
            }
            db = opened
            lockState.unlocked()
        } finally {
            passphrase.fill(0)
        }
    }

    private fun requireDb() = db ?: error("Journal is locked")
    fun repository() = EntryRepository(requireDb().entryDao())
    fun drafts() = DraftStore(requireDb().entryDao())
    fun backups() = BackupManager(repository())
}
