package dev.ondevice.llm.core.inference

import dev.ondevice.llm.core.model.CloudReason
import dev.ondevice.llm.core.model.RoutingDecision
import dev.ondevice.llm.core.model.RoutingInput
import dev.ondevice.llm.core.model.UnavailableReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutingPolicyTest {

    @Test
    fun usesOnDeviceWhenPromptPlusReservedOutputFits() {
        val decision = RoutingPolicy.decide(
            input(
                promptTokens = 100,
                reservedOutputTokens = 50,
                onDeviceContextLimit = 150,
            ),
        )

        assertEquals(
            RoutingDecision.UseOnDevice(requiredTokens = 150, remainingTokens = 0),
            decision,
        )
    }

    @Test
    fun remainingTokensAreContextMinusRequired() {
        val decision = RoutingPolicy.decide(
            input(
                promptTokens = 10,
                reservedOutputTokens = 20,
                onDeviceContextLimit = 100,
            ),
        ) as RoutingDecision.UseOnDevice

        assertEquals(30, decision.requiredTokens)
        assertEquals(70, decision.remainingTokens)
    }

    @Test
    fun routesToCloudWhenReservedOutputWouldOverflowOnDeviceWindow() {
        val decision = RoutingPolicy.decide(
            input(
                promptTokens = 120,
                reservedOutputTokens = 40,
                onDeviceContextLimit = 150,
                cloudAvailable = true,
            ),
        )

        assertEquals(
            RoutingDecision.UseCloud(
                reason = CloudReason.ContextOverflow,
                requiredTokens = 160,
            ),
            decision,
        )
    }

    @Test
    fun promptAloneFittingIsNotEnoughWhenOutputReservationOverflows() {
        val decision = RoutingPolicy.decide(
            input(
                promptTokens = 140,
                reservedOutputTokens = 16,
                onDeviceContextLimit = 150,
                cloudAvailable = true,
            ),
        )

        assertTrue(decision is RoutingDecision.UseCloud)
        assertEquals(CloudReason.ContextOverflow, (decision as RoutingDecision.UseCloud).reason)
    }

    @Test
    fun routesToCloudWhenOnDeviceIsUnavailable() {
        val decision = RoutingPolicy.decide(
            input(
                promptTokens = 8,
                reservedOutputTokens = 8,
                onDeviceAvailable = false,
                cloudAvailable = true,
            ),
        )

        assertEquals(
            RoutingDecision.UseCloud(
                reason = CloudReason.OnDeviceUnavailable,
                requiredTokens = 16,
            ),
            decision,
        )
    }

    @Test
    fun honorsPreferCloudEvenWhenOnDeviceFits() {
        val decision = RoutingPolicy.decide(
            input(
                promptTokens = 8,
                reservedOutputTokens = 8,
                preferOnDevice = false,
                cloudAvailable = true,
            ),
        )

        assertEquals(
            RoutingDecision.UseCloud(
                reason = CloudReason.PreferCloud,
                requiredTokens = 16,
            ),
            decision,
        )
    }

    @Test
    fun usesOnDeviceWhenCloudIsDownAndTheRequestFits() {
        val decision = RoutingPolicy.decide(
            input(
                promptTokens = 8,
                reservedOutputTokens = 8,
                preferOnDevice = false,
                cloudAvailable = false,
                onDeviceAvailable = true,
            ),
        )

        assertTrue(decision is RoutingDecision.UseOnDevice)
    }

    @Test
    fun unavailableWhenOverflowAndCloudIsDown() {
        val decision = RoutingPolicy.decide(
            input(
                promptTokens = 200,
                reservedOutputTokens = 20,
                onDeviceContextLimit = 128,
                cloudAvailable = false,
            ),
        )

        assertEquals(
            RoutingDecision.Unavailable(UnavailableReason.ContextOverflowAndCloudUnavailable),
            decision,
        )
    }

    @Test
    fun unavailableWhenNoBackendIsAvailable() {
        val decision = RoutingPolicy.decide(
            input(
                promptTokens = 4,
                reservedOutputTokens = 4,
                onDeviceAvailable = false,
                cloudAvailable = false,
            ),
        )

        assertEquals(
            RoutingDecision.Unavailable(UnavailableReason.NoBackendAvailable),
            decision,
        )
    }

    @Test
    fun invalidWhenReservedOutputIsNotPositive() {
        val decision = RoutingPolicy.decide(
            input(promptTokens = 4, reservedOutputTokens = 0),
        )

        assertEquals(
            RoutingDecision.Unavailable(UnavailableReason.InvalidRequest),
            decision,
        )
    }

    @Test
    fun invalidWhenPromptTokensAreNegative() {
        val decision = RoutingPolicy.decide(
            input(promptTokens = -1, reservedOutputTokens = 8),
        )

        assertEquals(
            RoutingDecision.Unavailable(UnavailableReason.InvalidRequest),
            decision,
        )
    }

    @Test
    fun invalidWhenTokenSumOverflowsInt() {
        val decision = RoutingPolicy.decide(
            input(
                promptTokens = Int.MAX_VALUE,
                reservedOutputTokens = 1,
                onDeviceContextLimit = Int.MAX_VALUE,
                cloudAvailable = true,
            ),
        )

        assertEquals(
            RoutingDecision.Unavailable(UnavailableReason.InvalidRequest),
            decision,
        )
    }

    private fun input(
        promptTokens: Int,
        reservedOutputTokens: Int,
        onDeviceContextLimit: Int = 2_048,
        onDeviceAvailable: Boolean = true,
        cloudAvailable: Boolean = true,
        preferOnDevice: Boolean = true,
    ) = RoutingInput(
        promptTokens = promptTokens,
        reservedOutputTokens = reservedOutputTokens,
        onDeviceContextLimit = onDeviceContextLimit,
        onDeviceAvailable = onDeviceAvailable,
        cloudAvailable = cloudAvailable,
        preferOnDevice = preferOnDevice,
    )
}
