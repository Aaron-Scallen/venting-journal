package com.ventjournal.app.ui

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun HelpButton(onHelp: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(onClick = onHelp, modifier = modifier) { Text(UiText.NEED_HELP) }
}
