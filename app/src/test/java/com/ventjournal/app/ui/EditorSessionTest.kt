package com.ventjournal.app.ui

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EditorSessionTest {
    @Test fun text_survives_leaving_editor_for_help_and_is_offered_to_the_lock() {
        val s = EditorSession()
        s.open("Today")
        s.update("Today was hard")
        // Editor leaves the screen (help) but the session is still open:
        assertEquals("Today was hard", s.draftText())
        assertEquals("Today was hard", s.field.text)
    }

    @Test fun closed_session_offers_no_draft() {
        val s = EditorSession()
        s.open("x")
        s.close()
        assertNull(s.draftText())
    }

    @Test fun cursor_starts_at_end() {
        val s = EditorSession()
        s.open("hello")
        assertEquals(5, s.field.selection.start)
    }
}
