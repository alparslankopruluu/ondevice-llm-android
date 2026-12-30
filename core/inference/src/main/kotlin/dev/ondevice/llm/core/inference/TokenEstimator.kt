package dev.ondevice.llm.core.inference

import dev.ondevice.llm.core.model.ChatMessage
import kotlin.math.ceil

/**
 * Estimates token counts for routing. This is not a model tokenizer.
 *
 * The default implementation uses a documented character heuristic so routing
 * can be unit-tested without native LiteRT-LM code. A later PR can swap in the
 * tokenizer that ships with the loaded `.litertlm` model.
 */
fun interface TokenEstimator {
    fun estimate(text: String): Int

    fun estimateConversation(messages: List<ChatMessage>): Int =
        messages.sumOf { message ->
            PER_MESSAGE_OVERHEAD_TOKENS + estimate(message.content)
        }

    companion object {
        /**
         * Coarse stand-in for chat-template tokens around each message. This is
         * an accounting constant for tests, not a measured tokenizer result.
         */
        const val PER_MESSAGE_OVERHEAD_TOKENS: Int = 4
    }
}

/**
 * Approximates tokens as `ceil(codePoints / 4)`. Empty text is 0 tokens.
 *
 * English prose is often near 4 characters per token; other scripts are not.
 * Routing decisions that depend on this estimator must be treated as
 * conservative only after a real tokenizer is wired in.
 */
class ApproximateTokenEstimator : TokenEstimator {
    override fun estimate(text: String): Int {
        if (text.isEmpty()) return 0
        val codePoints = text.codePointCount(0, text.length)
        return ceil(codePoints / 4.0).toInt().coerceAtLeast(1)
    }
}
