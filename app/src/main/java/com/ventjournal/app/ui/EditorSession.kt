package com.ventjournal.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * The entry being written lives here, above the editor screen, so it survives a trip to the help
 * screen and is offered to the lock as a draft until it is saved or cancelled.
 */
class EditorSession {
    var field by mutableStateOf(TextFieldValue(""))
        private set
    var isOpen by mutableStateOf(false)
        private set

    fun open(text: String) { field = TextFieldValue(text, TextRange(text.length)); isOpen = true }
    fun update(value: TextFieldValue) { field = value }
    fun update(text: String) { field = TextFieldValue(text, TextRange(text.length)) }
    fun close() { isOpen = false; field = TextFieldValue("") }
    fun draftText(): String? = if (isOpen) field.text else null
}
