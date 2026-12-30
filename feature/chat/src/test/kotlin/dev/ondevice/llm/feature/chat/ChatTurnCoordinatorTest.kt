package dev.ondevice.llm.feature.chat

import app.cash.turbine.test
import dev.ondevice.llm.core.inference.FakeLlmEngine
import dev.ondevice.llm.core.inference.TokenEstimator
import dev.ondevice.llm.core.model.ChatMessage
import dev.ondevice.llm.core.model.ChatRole
import dev.ondevice.llm.core.model.CloudReason
import dev.ondevice.llm.core.model.EngineCapabilities
import dev.ondevice.llm.core.model.EngineKind
import dev.ondevice.llm.core.model.FinishReason
import dev.ondevice.llm.core.model.GenerationEvent
import dev.ondevice.llm.core.model.GenerationRequest
import dev.ondevice.llm.core.model.LlmError
import dev.ondevice.llm.core.model.ModelSpec
import dev.ondevice.llm.core.model.RoutingDecision
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class ChatTurnCoordinatorTest {

    private val model = ModelSpec(
        id = "fake",
        displayName = "Fake",
        contextWindowTokens = 64,
    )

    @Test
    fun routesToOnDeviceWhenTheTurnFits() = runTest {
        val onDevice = fakeEngine(
            kind = EngineKind.Fake,
            contextWindow = 64,
            tokens = listOf("local"),
        )
        val cloud = fakeEngine(
            kind = EngineKind.Cloud,
            contextWindow = 8_192,
            tokens = listOf("cloud"),
        )
        val coordinator = ChatTurnCoordinator(
            tokenEstimator = TokenEstimator { 4 },
            onDeviceEngine = onDevice,
            cloudEngine = cloud,
        )

        coordinator.send(request(maxOutputTokens = 8)).test {
            val routed = awaitItem() as ChatTurnEvent.Routed
            assertTrue(routed.decision is RoutingDecision.UseOnDevice)
            assertEquals(
                ChatTurnEvent.Generation(GenerationEvent.Token("local")),
                awaitItem(),
            )
            assertEquals(
                ChatTurnEvent.Generation(GenerationEvent.Completed(FinishReason.Stop)),
                awaitItem(),
            )
            awaitComplete()
        }
    }

    @Test
    fun routesToCloudWhenReservedOutputOverflowsOnDeviceContext() = runTest {
        val onDevice = fakeEngine(
            kind = EngineKind.OnDevice,
            contextWindow = 16,
            tokens = listOf("local"),
        )
        val cloud = fakeEngine(
            kind = EngineKind.Cloud,
            contextWindow = 8_192,
            tokens = listOf("cloud"),
        )
        val coordinator = ChatTurnCoordinator(
            tokenEstimator = TokenEstimator { 12 },
            onDeviceEngine = onDevice,
            cloudEngine = cloud,
        )

        coordinator.send(request(maxOutputTokens = 8)).test {
            val routed = awaitItem() as ChatTurnEvent.Routed
            val decision = routed.decision as RoutingDecision.UseCloud
            assertEquals(CloudReason.ContextOverflow, decision.reason)
            assertEquals(
                ChatTurnEvent.Generation(GenerationEvent.Token("cloud")),
                awaitItem(),
            )
            assertEquals(
                ChatTurnEvent.Generation(GenerationEvent.Completed(FinishReason.Stop)),
                awaitItem(),
            )
            awaitComplete()
        }
    }

    @Test
    fun cancellingSendCancelsTheEngineStream() = runTest {
        val onDevice = fakeEngine(
            kind = EngineKind.Fake,
            contextWindow = 64,
            tokens = listOf("A", "B", "C"),
            tokenDelayMs = 40,
        )
        val coordinator = ChatTurnCoordinator(
            tokenEstimator = TokenEstimator { 1 },
            onDeviceEngine = onDevice,
            cloudEngine = null,
        )
        val collected = mutableListOf<ChatTurnEvent>()

        val job = launch {
            coordinator.send(request(maxOutputTokens = 8)).collect { collected += it }
        }
        advanceTimeBy(50)
        runCurrent()
        job.cancel()
        job.join()
        advanceUntilIdle()

        val tokens = collected.mapNotNull { event ->
            (event as? ChatTurnEvent.Generation)?.event as? GenerationEvent.Token
        }
        assertEquals(listOf(GenerationEvent.Token("A")), tokens)
        assertTrue(collected.none { event ->
            val generation = (event as? ChatTurnEvent.Generation)?.event
            generation is GenerationEvent.Completed
        })
    }

    @Test
    fun failsWhenNoBackendCanServeTheTurn() = runTest {
        val onDevice = FakeLlmEngine(
            capabilities = EngineCapabilities(EngineKind.Fake, contextWindowTokens = 8),
            tokenDelay = 1.milliseconds,
            tokenEstimator = TokenEstimator { 1 },
        )
        onDevice.load(model.copy(contextWindowTokens = 8))
        val coordinator = ChatTurnCoordinator(
            tokenEstimator = TokenEstimator { 32 },
            onDeviceEngine = onDevice,
            cloudEngine = null,
        )

        coordinator.send(request(maxOutputTokens = 8)).test {
            val routed = awaitItem() as ChatTurnEvent.Routed
            assertTrue(routed.decision is RoutingDecision.Unavailable)
            val failed = awaitItem() as ChatTurnEvent.Generation
            assertTrue((failed.event as GenerationEvent.Failed).error is LlmError.Unavailable)
            awaitComplete()
        }
    }

    private suspend fun fakeEngine(
        kind: EngineKind,
        contextWindow: Int,
        tokens: List<String>,
        tokenDelayMs: Long = 5,
    ): FakeLlmEngine {
        val engine = FakeLlmEngine(
            capabilities = EngineCapabilities(kind = kind, contextWindowTokens = contextWindow),
            tokenDelay = tokenDelayMs.milliseconds,
            responder = { tokens },
            tokenEstimator = TokenEstimator { 1 },
        )
        engine.load(model.copy(contextWindowTokens = contextWindow.coerceAtLeast(model.contextWindowTokens)))
        return engine
    }

    private fun request(maxOutputTokens: Int) = GenerationRequest(
        messages = listOf(ChatMessage(ChatRole.User, "Hello")),
        maxOutputTokens = maxOutputTokens,
    )
}
