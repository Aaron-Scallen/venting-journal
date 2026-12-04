package com.ventjournal.core.reply

import org.junit.Test
import kotlin.test.assertTrue

class ReplyPromptTest {
    @Test fun prompt_keeps_the_tone_rules_and_safety_line() {
        val p = ReplyPrompt.SYSTEM
        listOf("3 to 6 sentences", "Do not diagnose", "therapist", "988").forEach {
            assertTrue(p.contains(it), "missing: $it")
        }
    }
}
