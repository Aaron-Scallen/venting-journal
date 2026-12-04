package com.ventjournal.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ventjournal.app.data.Entry
import com.ventjournal.core.reply.KindWordsError
import com.ventjournal.core.reply.KindWordsException
import kotlinx.coroutines.launch

/**
 * [askKindWords] sends this entry for a reply and saves it; it is only called after the confirm dialog.
 */
@Composable
fun EntryDetailScreen(
    entry: Entry,
    askKindWords: suspend () -> Result<String>,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var confirmSend by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var waiting by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var reply by remember(entry.id, entry.reply) { mutableStateOf(entry.reply) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onBack) { Text("Back") }
            HelpButton(onHelp)
        }
        Text(formatWhen(entry.createdAt), style = MaterialTheme.typography.labelLarge)
        Text(entry.text, style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onEdit) { Text("Edit") }
            TextButton(onClick = { confirmDelete = true }) { Text("Delete") }
        }

        val shownReply = reply
        if (shownReply != null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Kind words", style = MaterialTheme.typography.titleSmall)
                    Text(shownReply)
                }
            }
            HelpButton(onHelp)
        } else if (waiting) {
            CircularProgressIndicator()
        } else {
            Button(onClick = { failure = null; confirmSend = true }) { Text(UiText.KIND_WORDS_BUTTON) }
        }
        failure?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
            HelpButton(onHelp)
        }
    }

    if (confirmSend) {
        AlertDialog(
            onDismissRequest = { confirmSend = false },
            text = { Text(UiText.KIND_WORDS_CONFIRM) },
            confirmButton = {
                TextButton(onClick = {
                    confirmSend = false
                    waiting = true
                    scope.launch {
                        askKindWords()
                            .onSuccess { reply = it }
                            .onFailure { e ->
                                val kind = (e as? KindWordsException)?.error ?: KindWordsError.Other
                                failure = UiText.kindWordsFailure(kind)
                            }
                        waiting = false
                    }
                }) { Text(UiText.SEND) }
            },
            dismissButton = { TextButton(onClick = { confirmSend = false }) { Text(UiText.CANCEL) } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            text = { Text("Delete this entry? This can't be undone.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(UiText.CANCEL) } },
        )
    }
}
