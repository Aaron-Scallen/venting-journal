package com.ventjournal.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(entities = [Entry::class, Draft::class], version = 1, exportSchema = false)
abstract class JournalDatabase : RoomDatabase() {
    abstract fun entryDao(): EntryDao

    companion object {
        private const val NAME = com.ventjournal.app.security.KeyManager.DB_NAME

        /** Opens the SQLCipher-encrypted database with the unwrapped [passphrase]. */
        fun open(context: Context, passphrase: ByteArray): JournalDatabase {
            System.loadLibrary("sqlcipher")
            return Room.databaseBuilder(context.applicationContext, JournalDatabase::class.java, NAME)
                .openHelperFactory(SupportOpenHelperFactory(passphrase))
                .build()
        }

        /** Unencrypted, in-memory: tests only. */
        fun inMemory(context: Context): JournalDatabase =
            Room.inMemoryDatabaseBuilder(context, JournalDatabase::class.java)
                .allowMainThreadQueries()
                .build()
    }
}
