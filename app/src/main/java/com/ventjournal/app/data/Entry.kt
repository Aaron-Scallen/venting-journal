package com.ventjournal.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.ventjournal.core.backup.BackupEntry

@Entity(tableName = "entries")
data class Entry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    val text: String,
    val reply: String? = null,
    val repliedAt: Long? = null,
)

/** The one unfinished entry, kept encrypted so it survives the app locking mid-thought. */
@Entity(tableName = "draft")
data class Draft(@PrimaryKey val id: Int = 1, val text: String)

fun Entry.toBackup() = BackupEntry(createdAt = createdAt, text = text, reply = reply, repliedAt = repliedAt)
fun BackupEntry.toEntry() = Entry(createdAt = createdAt, text = text, reply = reply, repliedAt = repliedAt)
