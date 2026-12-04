package com.ventjournal.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ventjournal.core.help.HelpResources

/** Works with no internet and no unlocked journal. [onOpen] receives tel:/sms: URIs. */
@Composable
fun HelpScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("You don't have to carry this alone.", style = MaterialTheme.typography.headlineSmall)
        Text("These are free and you can reach them any time.")
        HelpResources.lines.forEach { line ->
            Card(Modifier.padding(vertical = 4.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(line.text)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        line.dialUri?.let { uri -> Button(onClick = { onOpen(uri) }) { Text("Call") } }
                        line.smsUri?.let { uri -> OutlinedButton(onClick = { onOpen(uri) }) { Text("Text") } }
                    }
                }
            }
        }
        OutlinedButton(onClick = onBack) { Text("Back") }
    }
}
