package com.ventjournal.app.security

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking

/**
 * Locks the journal whenever the app leaves the foreground. Before closing the database it saves
 * any half-written entry, so a phone call mid-thought loses nothing.
 */
class LockState(
    private val saveDraft: suspend (String) -> Unit,
    private val closeDatabase: () -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
) : DefaultLifecycleObserver {
    private val _isLocked = MutableStateFlow(true)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    /** Set by the editor while it is on screen; returns the text typed so far. */
    var draftProvider: (() -> String?)? = null

    private var skipNextLock = false
    private var leftAt: Long? = null

    fun unlocked() { _isLocked.value = false }

    /** Call just before opening the file picker or another app we come straight back from. */
    fun allowOneTripAway() { skipNextLock = true }

    fun lock() {
        if (_isLocked.value) return
        val text = draftProvider?.invoke()
        if (!text.isNullOrBlank()) runBlocking { saveDraft(text) }
        closeDatabase()
        _isLocked.value = true
    }

    override fun onStop(owner: LifecycleOwner) {
        if (skipNextLock) { skipNextLock = false; leftAt = clock(); return }
        lock()
    }

    /** Call from the activity's onResume. Clears an unused skip and locks if a skipped trip ran long. */
    fun returnedToApp() {
        skipNextLock = false
        val left = leftAt ?: return
        leftAt = null
        if (clock() - left > MAX_TRIP_MS) lock()
    }

    private companion object { const val MAX_TRIP_MS = 60_000L }
}
