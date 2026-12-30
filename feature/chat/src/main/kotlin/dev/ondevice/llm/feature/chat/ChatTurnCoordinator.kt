package dev.ondevice.llm.feature.chat

import dev.ondevice.llm.core.inference.LlmEngine
import dev.ondevice.llm.core.inference.RoutingPolicy
import dev.ondevice.llm.core.inference.TokenEstimator
import dev.ondevice.llm.core.model.GenerationEvent
import dev.ondevice.llm.core.model.GenerationRequest
import dev.ondevice.llm.core.model.LlmError
import dev.ondevice.llm.core.model.RoutingDecision
import dev.ondevice.llm.core.model.RoutingInput
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

sealed interface ChatTurnEvent {
    data class Routed(val decision: RoutingDecision) : ChatTurnEvent

    data class Generation(val event: GenerationEvent) : ChatTurnEvent
}

/**
 * Estimates tokens, applies [RoutingPolicy], then streams from the chosen
 * [LlmEngine]. Cancelling collection cancels the underlying generation Flow.
 */
class ChatTurnCoordinator(
    private val tokenEstimator: TokenEstimator,
    private val onDeviceEngine: LlmEngine,
    private val cloudEngine: LlmEngine?,
    private val preferOnDevice: Boolean = true,
) {
    fun send(request: GenerationRequest): Flow<ChatTurnEvent> = flow {
        val promptTokens = tokenEstimator.estimateConversation(request.messages)
        val decision = RoutingPolicy.decide(
            RoutingInput(
                promptTokens = promptTokens,
                reservedOutputTokens = request.maxOutputTokens,
                onDeviceContextLimit = onDeviceEngine.capabilities.contextWindowTokens,
                onDeviceAvailable = onDeviceEngine.isLoaded,
                cloudAvailable = cloudEngine?.isLoaded == true,
                preferOnDevice = preferOnDevice,
            ),
        )
        emit(ChatTurnEvent.Routed(decision))

        when (decision) {
            is RoutingDecision.UseOnDevice -> {
                emitAll(onDeviceEngine.generate(request).map { ChatTurnEvent.Generation(it) })
            }
            is RoutingDecision.UseCloud -> {
                val engine = cloudEngine
                if (engine == null) {
                    emit(
                        ChatTurnEvent.Generation(
                            GenerationEvent.Failed(
                                LlmError.Unavailable("Cloud engine is not configured"),
                            ),
                        ),
                    )
                } else {
                    emitAll(engine.generate(request).map { ChatTurnEvent.Generation(it) })
                }
            }
            is RoutingDecision.Unavailable -> {
                emit(
                    ChatTurnEvent.Generation(
                        GenerationEvent.Failed(
                            LlmError.Unavailable("No backend can serve this turn: ${decision.reason}"),
                        ),
                    ),
                )
            }
        }
    }
}
