package dev.ondevice.llm.core.model

/**
 * Inputs to the routing policy. Token counts are supplied by the caller so the
 * policy itself stays a pure function of integers and availability flags.
 */
data class RoutingInput(
    val promptTokens: Int,
    val reservedOutputTokens: Int,
    val onDeviceContextLimit: Int,
    val onDeviceAvailable: Boolean,
    val cloudAvailable: Boolean,
    val preferOnDevice: Boolean = true,
)

sealed interface RoutingDecision {
    data class UseOnDevice(
        val requiredTokens: Int,
        val remainingTokens: Int,
    ) : RoutingDecision

    data class UseCloud(
        val reason: CloudReason,
        val requiredTokens: Int,
    ) : RoutingDecision

    data class Unavailable(
        val reason: UnavailableReason,
    ) : RoutingDecision
}

enum class CloudReason {
    OnDeviceUnavailable,
    ContextOverflow,
    PreferCloud,
}

enum class UnavailableReason {
    InvalidRequest,
    NoBackendAvailable,
    ContextOverflowAndCloudUnavailable,
}
