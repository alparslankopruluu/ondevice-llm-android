package dev.ondevice.llm.core.inference

import dev.ondevice.llm.core.model.ChatMessage
import dev.ondevice.llm.core.model.ChatRole
import org.junit.Assert.assertEquals
import org.junit.Test

class ApproximateTokenEstimatorTest {

    private val estimator = ApproximateTokenEstimator()

    @Test
    fun emptyTextIsZeroTokens() {
        assertEquals(0, estimator.estimate(""))
    }

    @Test
    fun roundsPartialGroupsUp() {
        assertEquals(1, estimator.estimate("a"))
        assertEquals(1, estimator.estimate("abcd"))
        assertEquals(2, estimator.estimate("abcde"))
    }

    @Test
    fun conversationAddsPerMessageOverhead() {
        val tokens = estimator.estimateConversation(
            listOf(
                ChatMessage(ChatRole.User, "abcd"),
                ChatMessage(ChatRole.Assistant, "abcd"),
            ),
        )

        assertEquals(
            2 * TokenEstimator.PER_MESSAGE_OVERHEAD_TOKENS + 2,
            tokens,
        )
    }
}
