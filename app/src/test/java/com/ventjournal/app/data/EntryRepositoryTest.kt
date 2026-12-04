package com.ventjournal.app.data

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
class EntryRepositoryTest {
    private val db = JournalDatabase.inMemory(ApplicationProvider.getApplicationContext())
    private val repo = EntryRepository(db.entryDao())
    private val drafts = DraftStore(db.entryDao())

    @After fun close() = db.close()

    @Test fun entries_are_newest_first() = runTest {
        val first = repo.add("first", now = 1)
        val second = repo.add("second", now = 2)
        assertEquals(listOf(second, first), repo.entries().first().map { it.id })
    }

    @Test fun setReply_stores_reply_and_time() = runTest {
        val id = repo.add("hard day", now = 1)
        repo.setReply(id, "That sounds heavy.", now = 5)
        val e = repo.get(id)!!
        assertEquals("That sounds heavy.", e.reply)
        assertEquals(5L, e.repliedAt)
    }

    @Test fun delete_removes_entry() = runTest {
        val id = repo.add("x", now = 1)
        repo.delete(id)
        assertNull(repo.get(id))
    }

    @Test fun draft_round_trips_and_clears() = runTest {
        drafts.save("half")
        drafts.save("half a thought")
        assertEquals("half a thought", drafts.load())
        drafts.clear()
        assertNull(drafts.load())
    }
}
