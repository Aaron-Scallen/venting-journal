package com.ventjournal.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun LockScreen(
    onUnlock: () -> Unit,
    onHelp: () -> Unit,
    message: String?,
    onStartFresh: (() -> Unit)? = null,
) {
    var confirmFresh by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Journal", style = MaterialTheme.typography.headlineMedium)
        Text("Your entries are locked.")
        Button(onClick = onUnlock) { Text("Unlock") }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        onStartFresh?.let { TextButton(onClick = { confirmFresh = true }) { Text("Start a new journal") } }
        HelpButton(onHelp)
    }
    if (confirmFresh && onStartFresh != null) {
        AlertDialog(
            onDismissRequest = { confirmFresh = false },
            text = {
                Text(
                    "This deletes the entries on this phone so you can start again. " +
                        "If you have a backup file, you can restore it afterwards in Settings."
                )
            },
            confirmButton = { TextButton(onClick = { confirmFresh = false; onStartFresh() }) { Text("Delete and start again") } },
            dismissButton = { TextButton(onClick = { confirmFresh = false }) { Text(UiText.CANCEL) } },
        )
    }
}
