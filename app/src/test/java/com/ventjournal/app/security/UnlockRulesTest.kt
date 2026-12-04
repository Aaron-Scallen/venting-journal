package com.ventjournal.app.security

import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class UnlockRulesTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun fresh_install_is_first_run() =
        assertEquals(KeyState.FirstRun, KeyState.of(keyFileExists = false, keyAliasExists = false, databaseExists = false))

    @Test fun normal_when_both_halves_exist() =
        assertEquals(KeyState.Ready, KeyState.of(keyFileExists = true, keyAliasExists = true, databaseExists = true))

    @Test fun lost_keystore_key_with_existing_journal_is_KeyLost_not_a_silent_reset() =
        assertEquals(KeyState.KeyLost, KeyState.of(keyFileExists = true, keyAliasExists = false, databaseExists = true))

    @Test fun missing_key_file_with_existing_journal_is_KeyLost() =
        assertEquals(KeyState.KeyLost, KeyState.of(keyFileExists = false, keyAliasExists = true, databaseExists = true))

    @Test fun leftovers_without_a_journal_are_safe_to_restart() =
        assertEquals(KeyState.FirstRun, KeyState.of(keyFileExists = true, keyAliasExists = false, databaseExists = false))

    @Test fun key_file_write_is_atomic_and_leaves_no_temp() {
        val target = File(tmp.root, "db_key.bin")
        KeyFile.writeAtomically(target, byteArrayOf(1, 2, 3))
        assertContentEquals(byteArrayOf(1, 2, 3), target.readBytes())
        assertFalse(File(tmp.root, "db_key.bin.tmp").exists())
    }
}
