package dev.ondevice.llm.core.model

/**
 * A single generation turn. [maxOutputTokens] is reserved against the engine
 * context window by [dev.ondevice.llm.core.inference.RoutingPolicy] before any
 * tokens are produced.
 */
data class GenerationRequest(
    val messages: List<ChatMessage>,
    val maxOutputTokens: Int,
    val temperature: Float = 0.8f,
) {
    init {
        require(maxOutputTokens > 0) { "maxOutputTokens must be > 0, was $maxOutputTokens" }
        require(temperature >= 0f) { "temperature must be >= 0, was $temperature" }
    }
}

sealed interface GenerationEvent {
    /** A decoded text fragment. Fragments concatenate to the full reply. */
    data class Token(val text: String) : GenerationEvent

    data class Completed(val finishReason: FinishReason) : GenerationEvent

    data class Failed(val error: LlmError) : GenerationEvent
}

enum class FinishReason {
    /** The model ended the turn on its own. */
    Stop,

    /** Generation stopped because [GenerationRequest.maxOutputTokens] was reached. */
    MaxTokens,
}

sealed class LlmError(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    class NotLoaded : LlmError("Engine is not loaded")

    class Closed : LlmError("Engine is closed")

    class ContextOverflow(
        val requiredTokens: Int,
        val contextWindowTokens: Int,
    ) : LlmError(
        "Request needs $requiredTokens tokens but the context window is $contextWindowTokens",
    )

    class Unavailable(message: String) : LlmError(message)

    class Backend(message: String, cause: Throwable? = null) : LlmError(message, cause)
}
