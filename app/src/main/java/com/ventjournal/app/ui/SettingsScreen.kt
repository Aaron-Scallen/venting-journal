package com.ventjournal.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.ventjournal.core.backup.BackupCodec

@Composable
fun SettingsScreen(
    hasKey: Boolean,
    onSaveKey: (String) -> Unit,
    onClearKey: () -> Unit,
    onExport: (CharArray) -> Unit,
    onRestore: (CharArray) -> Unit,
    status: String?,
    onBack: () -> Unit,
    onHelp: () -> Unit,
) {
    var key by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var restorePw by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onBack) { Text("Back") }
            HelpButton(onHelp)
        }
        status?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        formError?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        Text("Kind words", style = MaterialTheme.typography.titleMedium)
        Text(if (hasKey) "Your AI key is saved." else "Add your Anthropic API key to turn on kind words.")
        OutlinedTextField(
            value = key, onValueChange = { key = it }, label = { Text("API key") },
            visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onSaveKey(key); key = "" }, enabled = key.isNotBlank()) { Text("Save key") }
            if (hasKey) OutlinedButton(onClick = onClearKey) { Text("Remove key") }
        }

        HorizontalDivider()
        Text("Backup", style = MaterialTheme.typography.titleMedium)
        Text(UiText.BACKUP_WARNING)
        OutlinedTextField(
            value = pw, onValueChange = { pw = it }, label = { Text("Backup password (8+ characters)") },
            visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = pw2, onValueChange = { pw2 = it }, label = { Text("Type it again") },
            visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = {
            formError = when {
                !BackupCodec.isAcceptablePassword(pw.toCharArray()) -> "Use at least 8 characters."
                pw != pw2 -> "The two passwords don't match."
                else -> null
            }
            if (formError == null) { onExport(pw.toCharArray()); pw = ""; pw2 = "" }
        }) { Text("Export encrypted backup") }

        OutlinedTextField(
            value = restorePw, onValueChange = { restorePw = it }, label = { Text("Password of the backup to restore") },
            visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(onClick = { onRestore(restorePw.toCharArray()); restorePw = "" }, enabled = restorePw.isNotEmpty()) {
            Text("Restore from backup")
        }
    }
}
