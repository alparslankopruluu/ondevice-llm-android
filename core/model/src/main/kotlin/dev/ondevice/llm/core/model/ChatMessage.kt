package dev.ondevice.llm.core.model

enum class ChatRole {
    System,
    User,
    Assistant,
}

data class ChatMessage(
    val role: ChatRole,
    val content: String,
)
