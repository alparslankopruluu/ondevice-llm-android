package dev.ondevice.llm

import android.app.Application
import dev.ondevice.llm.core.inference.ApproximateTokenEstimator
import dev.ondevice.llm.core.inference.FakeLlmEngine
import dev.ondevice.llm.core.model.EngineCapabilities
import dev.ondevice.llm.core.model.EngineKind
import dev.ondevice.llm.core.model.ModelSpec
import dev.ondevice.llm.feature.chat.ChatTurnCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class OnDeviceLlmApp : Application() {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var chatTurnCoordinator: ChatTurnCoordinator
        private set

    override fun onCreate() {
        super.onCreate()
        val onDeviceEngine = FakeLlmEngine(
            capabilities = EngineCapabilities(
                kind = EngineKind.Fake,
                contextWindowTokens = FakeLlmEngine.DEFAULT_CONTEXT_WINDOW_TOKENS,
            ),
        )
        val cloudEngine = FakeLlmEngine(
            capabilities = EngineCapabilities(
                kind = EngineKind.Cloud,
                contextWindowTokens = 8_192,
            ),
            responder = { request ->
                FakeLlmEngine.tokenizePreservingSpaces(
                    "Fake cloud reply: ${request.messages.last().content}",
                )
            },
        )
        chatTurnCoordinator = ChatTurnCoordinator(
            tokenEstimator = ApproximateTokenEstimator(),
            onDeviceEngine = onDeviceEngine,
            cloudEngine = cloudEngine,
        )
        applicationScope.launch {
            val spec = ModelSpec(
                id = "fake-skeleton",
                displayName = "Fake skeleton model",
                contextWindowTokens = FakeLlmEngine.DEFAULT_CONTEXT_WINDOW_TOKENS,
            )
            onDeviceEngine.load(spec)
            cloudEngine.load(spec.copy(contextWindowTokens = 8_192))
        }
    }
}
