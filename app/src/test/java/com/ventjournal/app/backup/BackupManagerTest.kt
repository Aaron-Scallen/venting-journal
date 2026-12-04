package com.ventjournal.app.backup

import androidx.test.core.app.ApplicationProvider
import com.ventjournal.app.data.EntryRepository
import com.ventjournal.app.data.JournalDatabase
import com.ventjournal.core.backup.BackupError
import com.ventjournal.core.backup.BackupException
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class BackupManagerTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val phoneA = JournalDatabase.inMemory(ctx)
    private val phoneB = JournalDatabase.inMemory(ctx)
    private val repoA = EntryRepository(phoneA.entryDao())
    private val repoB = EntryRepository(phoneB.entryDao())

    @After fun close() { phoneA.close(); phoneB.close() }

    private suspend fun exportFromA(pw: String): ByteArray {
        repoA.add("one", now = 1); repoA.add("two", now = 2)
        val out = ByteArrayOutputStream()
        BackupManager(repoA).export(out, pw.toCharArray())
        return out.toByteArray()
    }

    @Test fun restore_onto_new_phone_brings_entries_back() = runTest {
        val bytes = exportFromA("password1")
        val n = BackupManager(repoB).restore(ByteArrayInputStream(bytes), "password1".toCharArray()).getOrThrow()
        assertEquals(2, n)
        assertEquals(listOf("one", "two"), repoB.allOnce().map { it.text })
    }

    @Test fun restore_twice_adds_no_duplicates() = runTest {
        val bytes = exportFromA("password1")
        BackupManager(repoB).restore(ByteArrayInputStream(bytes), "password1".toCharArray())
        val second = BackupManager(repoB).restore(ByteArrayInputStream(bytes), "password1".toCharArray()).getOrThrow()
        assertEquals(0, second)
        assertEquals(2, repoB.allOnce().size)
    }

    @Test fun wrong_password_imports_nothing_and_keeps_existing() = runTest {
        val bytes = exportFromA("password1")
        repoB.add("already here", now = 9)
        val r = BackupManager(repoB).restore(ByteArrayInputStream(bytes), "nope-nope".toCharArray())
        assertEquals(BackupError.WrongPasswordOrDamaged, (r.exceptionOrNull() as BackupException).error)
        assertEquals(listOf("already here"), repoB.allOnce().map { it.text })
    }
}
