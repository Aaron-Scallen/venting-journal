package com.ventjournal.app.security

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LockStateTest {
    private val saved = mutableListOf<String>()
    private var closed = 0
    private val state = LockState(saveDraft = { saved += it }, closeDatabase = { closed++ })
    private val owner = object : LifecycleOwner {
        override val lifecycle: Lifecycle get() = throw UnsupportedOperationException()
    }

    @Test fun starts_locked() = assertTrue(state.isLocked.value)

    @Test fun lock_on_stop() {
        state.unlocked()
        state.onStop(owner)
        assertTrue(state.isLocked.value)
        assertEquals(1, closed)
    }

    @Test fun pending_draft_saved_before_lock() {
        state.unlocked()
        state.draftProvider = { "half a thought" }
        state.onStop(owner)
        assertEquals(listOf("half a thought"), saved)
    }

    @Test fun blank_draft_is_not_saved() {
        state.unlocked()
        state.draftProvider = { "   " }
        state.onStop(owner)
        assertTrue(saved.isEmpty())
    }

    @Test fun one_trip_away_skips_exactly_one_lock() {
        state.unlocked()
        state.allowOneTripAway()
        state.onStop(owner)
        assertFalse(state.isLocked.value)
        state.onStop(owner)
        assertTrue(state.isLocked.value)
    }

    @Test fun locking_twice_closes_once() {
        state.unlocked()
        state.lock(); state.lock()
        assertEquals(1, closed)
    }
}

class LockStateReturnTest {
    private var now = 0L
    private val state = LockState(saveDraft = {}, closeDatabase = {}, clock = { now })
    private val owner = object : androidx.lifecycle.LifecycleOwner {
        override val lifecycle: androidx.lifecycle.Lifecycle get() = throw UnsupportedOperationException()
    }

    @Test fun skip_flag_is_cleared_when_app_returns_without_leaving() {
        state.unlocked()
        state.allowOneTripAway()   // e.g. a mic dialog that never stops the app
        state.returnedToApp()
        state.onStop(owner)        // a real trip away later
        kotlin.test.assertTrue(state.isLocked.value)
    }

    @Test fun long_trip_to_file_picker_locks_on_return() {
        state.unlocked()
        state.allowOneTripAway()
        state.onStop(owner)
        now += 61_000
        state.returnedToApp()
        kotlin.test.assertTrue(state.isLocked.value)
    }

    @Test fun short_trip_to_file_picker_stays_unlocked() {
        state.unlocked()
        state.allowOneTripAway()
        state.onStop(owner)
        now += 20_000
        state.returnedToApp()
        kotlin.test.assertFalse(state.isLocked.value)
    }
}
