package dev.ondevice.llm.core.inference

import dev.ondevice.llm.core.model.ChatRole
import dev.ondevice.llm.core.model.EngineCapabilities
import dev.ondevice.llm.core.model.EngineKind
import dev.ondevice.llm.core.model.FinishReason
import dev.ondevice.llm.core.model.GenerationEvent
import dev.ondevice.llm.core.model.GenerationRequest
import dev.ondevice.llm.core.model.LlmError
import dev.ondevice.llm.core.model.ModelSpec
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

fun interface FakeResponder {
    fun replyTokens(request: GenerationRequest): List<String>
}

/**
 * Deterministic [LlmEngine] for unit tests and the skeleton app.
 *
 * Tokens are emitted in order after [tokenDelay]. [delay] is cancellable, so
 * `runTest` virtual time can assert both pacing and collector cancellation
 * without wall-clock sleeps.
 */
class FakeLlmEngine(
    override val capabilities: EngineCapabilities = EngineCapabilities(
        kind = EngineKind.Fake,
        contextWindowTokens = DEFAULT_CONTEXT_WINDOW_TOKENS,
    ),
    private val tokenDelay: Duration = DEFAULT_TOKEN_DELAY,
    private val responder: FakeResponder = FakeResponder { request ->
        defaultReplyTokens(request)
    },
    private val tokenEstimator: TokenEstimator = ApproximateTokenEstimator(),
) : LlmEngine {

    @Volatile
    private var loadedModel: ModelSpec? = null

    @Volatile
    private var closed: Boolean = false

    override val isLoaded: Boolean
        get() = loadedModel != null && !closed

    override suspend fun load(model: ModelSpec) {
        check(!closed) { "Engine is closed" }
        loadedModel = model
    }

    override fun generate(request: GenerationRequest): Flow<GenerationEvent> = flow {
        if (closed) {
            emit(GenerationEvent.Failed(LlmError.Closed()))
            return@flow
        }
        val model = loadedModel
        if (model == null) {
            emit(GenerationEvent.Failed(LlmError.NotLoaded()))
            return@flow
        }

        val promptTokens = tokenEstimator.estimateConversation(request.messages)
        val requiredTokens = promptTokens.toLong() + request.maxOutputTokens.toLong()
        val contextWindow = minOf(capabilities.contextWindowTokens, model.contextWindowTokens)
        if (requiredTokens > contextWindow) {
            emit(
                GenerationEvent.Failed(
                    LlmError.ContextOverflow(
                        requiredTokens = requiredTokens.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                        contextWindowTokens = contextWindow,
                    ),
                ),
            )
            return@flow
        }

        val tokens = responder.replyTokens(request)
        var emitted = 0
        for (token in tokens) {
            if (emitted >= request.maxOutputTokens) {
                emit(GenerationEvent.Completed(FinishReason.MaxTokens))
                return@flow
            }
            delay(tokenDelay)
            emit(GenerationEvent.Token(token))
            emitted += 1
        }

        val reason = if (emitted >= request.maxOutputTokens && tokens.size > emitted) {
            FinishReason.MaxTokens
        } else {
            FinishReason.Stop
        }
        emit(GenerationEvent.Completed(reason))
    }

    override suspend fun unload() {
        loadedModel = null
    }

    override fun close() {
        closed = true
        loadedModel = null
    }

    companion object {
        const val DEFAULT_CONTEXT_WINDOW_TOKENS: Int = 2_048
        val DEFAULT_TOKEN_DELAY: Duration = 25.milliseconds

        fun defaultReplyTokens(request: GenerationRequest): List<String> {
            val userText = request.messages
                .lastOrNull { it.role == ChatRole.User }
                ?.content
                ?.trim()
                .orEmpty()
            val reply = if (userText.isEmpty()) {
                "Fake engine received an empty prompt."
            } else {
                "Fake reply: $userText"
            }
            return tokenizePreservingSpaces(reply)
        }

        fun tokenizePreservingSpaces(text: String): List<String> {
            if (text.isEmpty()) return emptyList()
            val tokens = mutableListOf<String>()
            val current = StringBuilder()
            var inWhitespace = text.first().isWhitespace()
            for (char in text) {
                val whitespace = char.isWhitespace()
                if (whitespace != inWhitespace && current.isNotEmpty()) {
                    tokens += current.toString()
                    current.clear()
                    inWhitespace = whitespace
                }
                current.append(char)
            }
            if (current.isNotEmpty()) {
                tokens += current.toString()
            }
            return tokens
        }
    }
}
