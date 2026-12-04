package com.ventjournal.core.help

import org.junit.Test
import kotlin.test.assertEquals

class HelpResourcesTest {
    @Test fun help_shows_exact_copy() {
        assertEquals(
            listOf(
                "988 Suicide & Crisis Lifeline: call or text 988 (free, 24/7)",
                "Crisis Text Line: text HOME to 741741",
                "SAMHSA National Helpline: 1-800-662-4357 (free, confidential)",
                "If you are in immediate danger, call 911.",
            ),
            HelpResources.lines.map { it.text },
        )
    }

    @Test fun help_buttons_use_tel_and_sms() {
        val l = HelpResources.lines
        assertEquals("tel:988", l[0].dialUri); assertEquals("sms:988", l[0].smsUri)
        assertEquals(null, l[1].dialUri); assertEquals("sms:741741?body=HOME", l[1].smsUri)
        assertEquals("tel:18006624357", l[2].dialUri); assertEquals(null, l[2].smsUri)
        assertEquals("tel:911", l[3].dialUri); assertEquals(null, l[3].smsUri)
    }
}
