package dev.ondevice.llm.core.model

enum class EngineKind {
    Fake,
    OnDevice,
    Cloud,
}

/**
 * Static limits advertised by an [EngineKind]. [contextWindowTokens] is the
 * combined budget for prompt tokens plus reserved output tokens.
 */
data class EngineCapabilities(
    val kind: EngineKind,
    val contextWindowTokens: Int,
    val supportsStreaming: Boolean = true,
) {
    init {
        require(contextWindowTokens > 0) {
            "contextWindowTokens must be > 0, was $contextWindowTokens"
        }
    }
}

data class ModelSpec(
    val id: String,
    val displayName: String,
    val contextWindowTokens: Int,
    val localPath: String? = null,
) {
    init {
        require(id.isNotBlank()) { "id must not be blank" }
        require(contextWindowTokens > 0) {
            "contextWindowTokens must be > 0, was $contextWindowTokens"
        }
    }
}
