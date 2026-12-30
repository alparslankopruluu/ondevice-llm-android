package dev.ondevice.llm.core.inference

import dev.ondevice.llm.core.model.CloudReason
import dev.ondevice.llm.core.model.RoutingDecision
import dev.ondevice.llm.core.model.RoutingInput
import dev.ondevice.llm.core.model.UnavailableReason

/**
 * Pure routing policy: choose on-device vs cloud from token accounting and
 * backend availability. No I/O, clocks, or Android types.
 *
 * On-device is eligible only when
 * `promptTokens + reservedOutputTokens <= onDeviceContextLimit`.
 * The reserved output budget is counted up front so a prompt that fits can
 * still be sent to the cloud if the requested completion would overflow the
 * on-device window.
 */
object RoutingPolicy {
    fun decide(input: RoutingInput): RoutingDecision {
        if (input.promptTokens < 0 ||
            input.reservedOutputTokens <= 0 ||
            input.onDeviceContextLimit <= 0
        ) {
            return RoutingDecision.Unavailable(UnavailableReason.InvalidRequest)
        }

        val requiredTokens = requiredTokens(input.promptTokens, input.reservedOutputTokens)
            ?: return RoutingDecision.Unavailable(UnavailableReason.InvalidRequest)

        val fitsOnDevice = requiredTokens <= input.onDeviceContextLimit
        val canUseOnDevice = input.onDeviceAvailable && fitsOnDevice

        if (input.preferOnDevice && canUseOnDevice) {
            return RoutingDecision.UseOnDevice(
                requiredTokens = requiredTokens,
                remainingTokens = input.onDeviceContextLimit - requiredTokens,
            )
        }

        if (input.cloudAvailable) {
            val reason = when {
                !input.preferOnDevice -> CloudReason.PreferCloud
                !input.onDeviceAvailable -> CloudReason.OnDeviceUnavailable
                else -> CloudReason.ContextOverflow
            }
            return RoutingDecision.UseCloud(reason = reason, requiredTokens = requiredTokens)
        }

        if (canUseOnDevice) {
            return RoutingDecision.UseOnDevice(
                requiredTokens = requiredTokens,
                remainingTokens = input.onDeviceContextLimit - requiredTokens,
            )
        }

        val reason = if (input.onDeviceAvailable && !fitsOnDevice) {
            UnavailableReason.ContextOverflowAndCloudUnavailable
        } else {
            UnavailableReason.NoBackendAvailable
        }
        return RoutingDecision.Unavailable(reason)
    }

    internal fun requiredTokens(promptTokens: Int, reservedOutputTokens: Int): Int? {
        val sum = promptTokens.toLong() + reservedOutputTokens.toLong()
        if (sum > Int.MAX_VALUE) return null
        return sum.toInt()
    }
}
