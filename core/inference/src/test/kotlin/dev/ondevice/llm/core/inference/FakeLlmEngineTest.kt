package dev.ondevice.llm.core.inference

import app.cash.turbine.test
import dev.ondevice.llm.core.model.ChatMessage
import dev.ondevice.llm.core.model.ChatRole
import dev.ondevice.llm.core.model.FinishReason
import dev.ondevice.llm.core.model.GenerationEvent
import dev.ondevice.llm.core.model.GenerationRequest
import dev.ondevice.llm.core.model.LlmError
import dev.ondevice.llm.core.model.ModelSpec
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class FakeLlmEngineTest {

    private val model = ModelSpec(
        id = "fake-small",
        displayName = "Fake Small",
        contextWindowTokens = 2_048,
    )

    @Test
    fun generateBeforeLoadEmitsNotLoaded() = runTest {
        val engine = FakeLlmEngine(tokenDelay = 10.milliseconds)

        engine.generate(request("hello")).test {
            val event = awaitItem()
            assertTrue(event is GenerationEvent.Failed)
            assertTrue((event as GenerationEvent.Failed).error is LlmError.NotLoaded)
            awaitComplete()
        }
    }

    @Test
    fun streamsDeterministicTokensThenCompletes() = runTest {
        val engine = loadedEngine(
            tokens = listOf("Hello", " ", "world"),
            tokenDelayMs = 40,
        )

        engine.generate(request("ignored", maxOutputTokens = 16)).test {
            assertEquals(GenerationEvent.Token("Hello"), awaitItem())
            assertEquals(GenerationEvent.Token(" "), awaitItem())
            assertEquals(GenerationEvent.Token("world"), awaitItem())
            assertEquals(GenerationEvent.Completed(FinishReason.Stop), awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun tokenPacingFollowsVirtualTime() = runTest {
        val engine = loadedEngine(
            tokens = listOf("A", "B"),
            tokenDelayMs = 100,
        )
        val stamps = mutableListOf<Pair<Long, GenerationEvent>>()

        engine.generate(request("ignored", maxOutputTokens = 8)).collect { event ->
            stamps += testScheduler.currentTime to event
        }

        assertEquals(
            listOf(
                100L to GenerationEvent.Token("A"),
                200L to GenerationEvent.Token("B"),
                200L to GenerationEvent.Completed(FinishReason.Stop),
            ),
            stamps,
        )
    }

    @Test
    fun cancellingCollectorStopsFurtherTokens() = runTest {
        val engine = loadedEngine(
            tokens = listOf("A", "B", "C", "D"),
            tokenDelayMs = 50,
        )
        val collected = mutableListOf<GenerationEvent>()

        val job = launch {
            engine.generate(request("ignored", maxOutputTokens = 16)).collect { event ->
                collected += event
            }
        }

        advanceTimeBy(120)
        runCurrent()
        job.cancel()
        job.join()
        advanceUntilIdle()

        assertEquals(
            listOf(GenerationEvent.Token("A"), GenerationEvent.Token("B")),
            collected,
        )
        assertFalse(collected.any { it is GenerationEvent.Completed })
    }

    @Test
    fun engineRemainsUsableAfterCancellation() = runTest {
        val engine = loadedEngine(
            tokens = listOf("A", "B", "C"),
            tokenDelayMs = 30,
        )

        val first = launch {
            engine.generate(request("ignored", maxOutputTokens = 8)).collect { }
        }
        advanceTimeBy(30)
        runCurrent()
        first.cancel()
        first.join()

        engine.generate(request("ignored", maxOutputTokens = 8)).test {
            assertEquals(GenerationEvent.Token("A"), awaitItem())
            assertEquals(GenerationEvent.Token("B"), awaitItem())
            assertEquals(GenerationEvent.Token("C"), awaitItem())
            assertEquals(GenerationEvent.Completed(FinishReason.Stop), awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun stopsWithMaxTokensWhenReplyExceedsReservation() = runTest {
        val engine = loadedEngine(
            tokens = listOf("A", "B", "C", "D"),
            tokenDelayMs = 5,
        )

        engine.generate(request("ignored", maxOutputTokens = 2)).test {
            assertEquals(GenerationEvent.Token("A"), awaitItem())
            assertEquals(GenerationEvent.Token("B"), awaitItem())
            assertEquals(GenerationEvent.Completed(FinishReason.MaxTokens), awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun defaultResponderIsDeterministicForTheSamePrompt() {
        val request = request("Ping")
        val first = FakeLlmEngine.defaultReplyTokens(request)
        val second = FakeLlmEngine.defaultReplyTokens(request)
        assertEquals(first, second)
        assertEquals("Fake reply: Ping", first.joinToString(separator = ""))
    }

    private suspend fun loadedEngine(
        tokens: List<String>,
        tokenDelayMs: Long,
    ): FakeLlmEngine {
        val engine = FakeLlmEngine(
            tokenDelay = tokenDelayMs.milliseconds,
            responder = { tokens },
            tokenEstimator = TokenEstimator { 1 },
        )
        engine.load(model)
        return engine
    }

    private fun request(
        userText: String,
        maxOutputTokens: Int = 32,
    ) = GenerationRequest(
        messages = listOf(ChatMessage(ChatRole.User, userText)),
        maxOutputTokens = maxOutputTokens,
    )
}
