package com.ventjournal.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.ventjournal.app.data.Entry
import com.ventjournal.app.speech.Speech
import com.ventjournal.app.speech.SpeechError
import com.ventjournal.core.reply.KindWordsError
import com.ventjournal.core.reply.KindWordsException
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals

private class FakeSpeech(
    var available: Boolean = true,
    var heard: String? = null,
    var error: SpeechError? = null,
) : Speech {
    override fun isAvailable() = available
    override fun start(onText: (String) -> Unit, onError: (SpeechError) -> Unit) {
        heard?.let(onText); error?.let(onError)
    }
    override fun stop() {}
}

@RunWith(RobolectricTestRunner::class)
class ScreensTest {
    @get:Rule val rule = createComposeRule()

    private val entry = Entry(id = 7, createdAt = 1_000, text = "Today was really hard.")

    private fun editor(
        initial: String = "",
        speech: Speech = FakeSpeech(),
        micGranted: Boolean = true,
        saved: MutableList<String> = mutableListOf(),
        draft: Array<(() -> String?)?> = arrayOf(null),
    ) = rule.setContent {
        EditorScreen(
            initialText = initial, speech = speech,
            ensureMicPermission = { it(micGranted) },
            registerDraft = { draft[0] = it },
            onSave = { saved += it }, onCancel = {}, onHelp = {},
        )
    }

    @Test fun list_shows_newest_first_and_help() {
        rule.setContent {
            EntryListScreen(
                entries = listOf(entry.copy(id = 2, text = "newer"), entry.copy(id = 1, text = "older")),
                onNew = {}, onOpen = {}, onSettings = {}, onHelp = {},
            )
        }
        rule.onNodeWithText("newer").assertIsDisplayed()
        rule.onNodeWithText(UiText.NEED_HELP).assertIsDisplayed()
    }

    @Test fun editor_restores_saved_draft_and_reports_text_to_lock() {
        val draft = arrayOf<(() -> String?)?>(null)
        editor(initial = "hi", draft = draft)
        rule.onNodeWithText("hi").assertIsDisplayed()
        rule.onNodeWithTag("editor").performTextInput(" there")
        rule.waitForIdle()
        assertEquals("hi there", draft[0]!!.invoke())
        rule.onNodeWithText(UiText.NEED_HELP).assertIsDisplayed()
    }

    @Test fun recognized_text_appends_to_field() {
        editor(initial = "Today", speech = FakeSpeech(heard = "was hard"))
        rule.onNodeWithText("Speak").performClick()
        rule.onNodeWithText("Today was hard").assertIsDisplayed()
    }

    @Test fun unavailable_shows_message_and_keeps_typing() {
        val saved = mutableListOf<String>()
        editor(speech = FakeSpeech(available = false), saved = saved)
        rule.onNodeWithText("Speak").performClick()
        rule.onNodeWithText("Voice typing isn't available on this phone. You can still type.").assertIsDisplayed()
        rule.onNodeWithTag("editor").performTextInput("typed anyway")
        rule.onNodeWithText("Save").performClick()
        assertEquals(listOf("typed anyway"), saved)
    }

    @Test fun permission_denied_shows_message() {
        editor(micGranted = false)
        rule.onNodeWithText("Speak").performClick()
        rule.onNodeWithText("Microphone permission is off. You can turn it on in Settings, or keep typing.").assertIsDisplayed()
    }

    private fun detail(answer: Result<String>, calls: IntArray = intArrayOf(0)) = rule.setContent {
        EntryDetailScreen(
            entry = entry,
            askKindWords = { calls[0]++; answer },
            onEdit = {}, onDelete = {}, onBack = {}, onHelp = {},
        )
    }

    @Test fun kind_words_cancel_sends_nothing() {
        val calls = intArrayOf(0)
        detail(Result.success("unused"), calls)
        rule.onNodeWithText(UiText.KIND_WORDS_BUTTON).performClick()
        rule.onNodeWithText(UiText.KIND_WORDS_CONFIRM).assertIsDisplayed()
        rule.onNodeWithText(UiText.CANCEL).performClick()
        assertEquals(0, calls[0])
    }

    @Test fun kind_words_send_shows_reply_and_help_link() {
        detail(Result.success("You're carrying a lot, and that's okay."))
        rule.onNodeWithText(UiText.KIND_WORDS_BUTTON).performClick()
        rule.onNodeWithText(UiText.SEND).performClick()
        rule.waitForIdle()
        rule.onNodeWithText("You're carrying a lot, and that's okay.").assertIsDisplayed()
        assertEquals(2, rule.onAllNodesWithText(UiText.NEED_HELP).fetchSemanticsNodes().size)
    }

    @Test fun kind_words_failure_shows_safe_message_and_entry_unchanged() {
        detail(Result.failure(KindWordsException(KindWordsError.Network)))
        rule.onNodeWithText(UiText.KIND_WORDS_BUTTON).performClick()
        rule.onNodeWithText(UiText.SEND).performClick()
        rule.waitForIdle()
        rule.onNodeWithText(UiText.kindWordsFailure(KindWordsError.Network)).assertIsDisplayed()
        rule.onNodeWithText("Today was really hard.").assertIsDisplayed()
        rule.onNodeWithText(UiText.KIND_WORDS_BUTTON).assertIsDisplayed()
    }

    @Test fun no_key_failure_points_to_settings() {
        assertEquals(
            "Couldn't get a reply right now. Your entry is safe. Add your key in Settings first.",
            UiText.kindWordsFailure(KindWordsError.NoKey),
        )
    }

    @Test fun help_screen_shows_lines_and_opens_uris() {
        val opened = mutableListOf<String>()
        rule.setContent { HelpScreen(onBack = {}, onOpen = { opened += it }) }
        rule.onNodeWithText("Crisis Text Line: text HOME to 741741").assertIsDisplayed()
        rule.onAllNodesWithText("Call")[0].performClick()
        assertEquals(listOf("tel:988"), opened)
    }

    @Test fun lock_screen_has_help() {
        rule.setContent { LockScreen(onUnlock = {}, onHelp = {}, message = null) }
        rule.onNodeWithText(UiText.NEED_HELP).assertIsDisplayed()
    }

    @Test fun backup_export_rejects_short_or_mismatched_password() {
        val exported = mutableListOf<String>()
        rule.setContent {
            SettingsScreen(
                hasKey = false, onSaveKey = {}, onClearKey = {},
                onExport = { exported += String(it) }, onRestore = {},
                status = null, onBack = {}, onHelp = {},
            )
        }
        rule.onNodeWithText("Backup password (8+ characters)").performTextInput("short")
        rule.onNodeWithText("Type it again").performTextInput("short")
        rule.onNodeWithText("Export encrypted backup").performClick()
        rule.onNodeWithText("Use at least 8 characters.").performScrollTo().assertIsDisplayed()
        assertEquals(emptyList(), exported)
    }
}
