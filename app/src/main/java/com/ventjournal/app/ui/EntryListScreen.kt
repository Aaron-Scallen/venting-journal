package com.ventjournal.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ventjournal.app.data.Entry
import java.text.DateFormat
import java.util.Date

fun formatWhen(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))

@Composable
fun EntryListScreen(
    entries: List<Entry>,
    onNew: () -> Unit,
    onOpen: (Long) -> Unit,
    onSettings: () -> Unit,
    onHelp: () -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            HelpButton(onHelp)
            TextButton(onClick = onSettings) { Text("Settings") }
        }
        Button(onClick = onNew, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Text("New entry", style = MaterialTheme.typography.titleMedium)
        }
        if (entries.isEmpty()) Text("Nothing here yet. Whenever something's on your mind, tap New entry.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(entries, key = { it.id }) { e ->
                Card(Modifier.fillMaxWidth().clickable { onOpen(e.id) }) {
                    Column(Modifier.padding(12.dp)) {
                        Text(formatWhen(e.createdAt), style = MaterialTheme.typography.labelMedium)
                        Text(e.text.lineSequence().first(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
