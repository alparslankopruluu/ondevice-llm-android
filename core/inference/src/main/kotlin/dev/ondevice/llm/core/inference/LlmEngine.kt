package dev.ondevice.llm.core.inference

import dev.ondevice.llm.core.model.EngineCapabilities
import dev.ondevice.llm.core.model.GenerationEvent
import dev.ondevice.llm.core.model.GenerationRequest
import dev.ondevice.llm.core.model.ModelSpec
import kotlinx.coroutines.flow.Flow

/**
 * Streaming text-generation engine.
 *
 * Contract for implementations, including a future LiteRT-LM adapter:
 * - [generate] returns a cold [Flow]. Collection starts the turn.
 * - Cancelling the collector must cancel in-flight generation and leave the
 *   engine usable for a later [generate] call. LiteRT-LM currently requires
 *   `Conversation.cancel()` and then a cloned conversation; the adapter owns
 *   that dance so callers only cancel the Flow.
 * - [generate] must not throw for expected backend failures; emit
 *   [GenerationEvent.Failed] instead. Cancellation still propagates as
 *   [kotlinx.coroutines.CancellationException].
 * - [load] is idempotent for the same [ModelSpec].
 */
interface LlmEngine : AutoCloseable {
    val capabilities: EngineCapabilities

    val isLoaded: Boolean

    suspend fun load(model: ModelSpec)

    fun generate(request: GenerationRequest): Flow<GenerationEvent>

    suspend fun unload()
}
