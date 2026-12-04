package com.ventjournal.core.help

data class HelpLine(val text: String, val dialUri: String?, val smsUri: String?)

/** Free US support lines shown on the "Need more help?" screen. Works with no internet. */
object HelpResources {
    val lines: List<HelpLine> = listOf(
        HelpLine("988 Suicide & Crisis Lifeline: call or text 988 (free, 24/7)", "tel:988", "sms:988"),
        HelpLine("Crisis Text Line: text HOME to 741741", null, "sms:741741?body=HOME"),
        HelpLine("SAMHSA National Helpline: 1-800-662-4357 (free, confidential)", "tel:18006624357", null),
        HelpLine("If you are in immediate danger, call 911.", "tel:911", null),
    )
}
