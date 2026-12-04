package com.ventjournal.app.ui

import com.ventjournal.core.reply.KindWordsError

/** Exact on-screen wording shared by screens and tests. */
object UiText {
    const val NEED_HELP = "Need more help?"
    const val KIND_WORDS_BUTTON = "I could use some kind words"
    const val KIND_WORDS_CONFIRM =
        "This one entry will be sent to Claude, an AI service, to write you a reply. Nothing else leaves your phone."
    const val SEND = "Send"
    const val CANCEL = "Cancel"
    const val REPLY_FAILED = "Couldn't get a reply right now. Your entry is safe."
    const val BACKUP_WARNING = "Keep your backup password somewhere safe. Without it, the backup can't be opened."

    fun kindWordsFailure(error: KindWordsError): String = when (error) {
        KindWordsError.NoKey -> "$REPLY_FAILED Add your key in Settings first."
        KindWordsError.Network -> "$REPLY_FAILED Check your internet connection and try again."
        KindWordsError.Rejected -> "$REPLY_FAILED The key in Settings wasn't accepted. Check it and try again."
        KindWordsError.OutOfCredit -> "$REPLY_FAILED Your AI account is out of credit."
        KindWordsError.Other -> "$REPLY_FAILED Please try again later."
    }
}
