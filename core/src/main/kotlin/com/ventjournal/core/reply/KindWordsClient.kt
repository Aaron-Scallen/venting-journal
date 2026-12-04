package com.ventjournal.core.reply

import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.BadRequestException
import com.anthropic.errors.PaymentRequiredException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StopReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration

enum class KindWordsError { NoKey, Network, Rejected, OutOfCredit, Other }

class KindWordsException(val error: KindWordsError, cause: Throwable? = null) : Exception(error.name, cause)

/**
 * Sends ONE journal entry to Claude and returns a short, warm reply.
 * This is the only network call in the app; callers must only invoke it after the user confirms.
 */
class KindWordsClient(
    private val apiKey: () -> String?,
    private val baseUrl: String = "https://api.anthropic.com",
    private val maxRetries: Int = 2,
) {
    companion object {
        const val MODEL = "claude-haiku-5-5"
        /** Room for adaptive thinking plus a 3-6 sentence reply. */
        const val MAX_TOKENS = 2000L
    }

    suspend fun reply(entryText: String): Result<String> {
        val key = apiKey()?.trim()
        if (key.isNullOrEmpty()) return Result.failure(KindWordsException(KindWordsError.NoKey))
        return withContext(Dispatchers.IO) {
            val client = AnthropicOkHttpClient.builder()
                .apiKey(key)
                .baseUrl(baseUrl)
                .maxRetries(maxRetries)
                .timeout(Duration.ofSeconds(30))
                .build()
            try {
                val params = MessageCreateParams.builder()
                    .model(MODEL)
                    .maxTokens(MAX_TOKENS)
                    .system(ReplyPrompt.SYSTEM)
                    .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).build())
                    .addUserMessage(entryText)
                    .build()
                val message = client.messages().create(params)
                val text = message.content().firstNotNullOfOrNull { block -> block.text().orElse(null)?.text() }
                if (message.stopReason().orElse(null) == StopReason.REFUSAL || text.isNullOrBlank()) {
                    Result.failure(KindWordsException(KindWordsError.Other))
                } else {
                    Result.success(text.trim())
                }
            } catch (e: Exception) {
                Result.failure(KindWordsException(classify(e), e))
            } finally {
                client.close()
            }
        }
    }

    private fun classify(e: Exception): KindWordsError = when (e) {
        is UnauthorizedException, is PermissionDeniedException -> KindWordsError.Rejected
        is PaymentRequiredException -> KindWordsError.OutOfCredit
        is BadRequestException ->
            if (e.message.orEmpty().contains("credit", ignoreCase = true)) KindWordsError.OutOfCredit else KindWordsError.Other
        is AnthropicServiceException -> KindWordsError.Other
        is AnthropicIoException -> KindWordsError.Network
        else -> if (e.cause is java.io.IOException || e is java.io.IOException) KindWordsError.Network else KindWordsError.Other
    }
}
