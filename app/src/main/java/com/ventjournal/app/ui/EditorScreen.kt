package com.ventjournal.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.ventjournal.app.speech.Speech
import com.ventjournal.app.speech.SpeechError
import com.ventjournal.app.speech.SpeechText

/**
 * [registerDraft] hands the screen's current text to the lock, so a half-written entry is saved if the app locks.
 * [ensureMicPermission] asks for RECORD_AUDIO if needed and reports whether it was granted.
 */
@Composable
fun EditorScreen(
    initialText: String,
    speech: Speech,
    ensureMicPermission: ((Boolean) -> Unit) -> Unit,
    registerDraft: ((() -> String?)?) -> Unit,
    onSave: (String) -> Unit,
    onCancel: () -> Unit,
    onHelp: () -> Unit,
) {
    // Cursor starts at the end, so a restored draft picks up right where it left off.
    var field by remember { mutableStateOf(TextFieldValue(initialText, TextRange(initialText.length))) }
    val text = field.text
    var listening by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    val current by rememberUpdatedState(text)

    DisposableEffect(Unit) {
        registerDraft { current }
        onDispose { registerDraft(null); speech.stop() }
    }

    fun fail(e: SpeechError) { listening = false; notice = SpeechText.message(e) }

    Column(Modifier.fillMaxSize().padding(16.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HelpButton(onHelp)
        OutlinedTextField(
            value = field,
            onValueChange = { field = it },
            modifier = Modifier.fillMaxWidth().weight(1f).testTag("editor"),
            placeholder = { Text("What's on your mind?") },
        )
        notice?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                notice = null
                if (listening) { speech.stop(); listening = false; return@OutlinedButton }
                if (!speech.isAvailable()) { fail(SpeechError.Unavailable); return@OutlinedButton }
                ensureMicPermission { granted ->
                    if (!granted) { fail(SpeechError.PermissionDenied); return@ensureMicPermission }
                    listening = true
                    speech.start(
                        onText = { heard ->
                            val joined = SpeechText.append(field.text, heard)
                            field = TextFieldValue(joined, TextRange(joined.length))
                            listening = false
                        },
                        onError = ::fail,
                    )
                }
            }) { Text(if (listening) "Stop listening" else "Speak") }
            Button(onClick = { if (text.isNotBlank()) onSave(text.trim()) }, enabled = text.isNotBlank()) { Text("Save") }
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    }
}
