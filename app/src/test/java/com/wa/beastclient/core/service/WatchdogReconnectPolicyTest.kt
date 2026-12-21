package com.wa.beastclient.core.service

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * When the watchdog is allowed to heal a socket on its own.
 *
 * The watchdog used to keep its timing inline in the service loop, where nothing could pin it. A
 * reconnect that fires too soon turns a flapping network into a burst of connection attempts, and
 * one that waits too long leaves the user offline while the app looks connected. These cases fix
 * both ends: the first gap is short, later ones back off, and the gap is always respected.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class WatchdogReconnectPolicyTest {

    @Test
    fun theFirstReconnectComesAfterAMinute() {
        assertEquals(60_000L, WaRealtimeService.computeWatchdogReconnectCooldownMs(0))
    }

    @Test
    fun theSecondReconnectWaitsTwiceAsLong() {
        assertEquals(120_000L, WaRealtimeService.computeWatchdogReconnectCooldownMs(1))
    }

    @Test
    fun laterReconnectsHoldAtFiveMinutes() {
        assertEquals(300_000L, WaRealtimeService.computeWatchdogReconnectCooldownMs(2))
        assertEquals(300_000L, WaRealtimeService.computeWatchdogReconnectCooldownMs(5))
    }

    @Test
    fun aNegativeFailureCountIsTreatedAsTheFirstAttempt() {
        assertEquals(60_000L, WaRealtimeService.computeWatchdogReconnectCooldownMs(-3))
    }

    @Test
    fun aReconnectInsideTheCooldownIsRefused() {
        assertFalse(
            WaRealtimeService.shouldNudgeReconnectNow(
                nowElapsedMs = 90_000L,
                lastAttemptElapsedMs = 60_000L,
                cooldownMs = 60_000L
            )
        )
    }

    @Test
    fun aReconnectAtTheCooldownIsAllowed() {
        assertTrue(
            WaRealtimeService.shouldNudgeReconnectNow(
                nowElapsedMs = 120_000L,
                lastAttemptElapsedMs = 60_000L,
                cooldownMs = 60_000L
            )
        )
    }

    @Test
    fun aFreshProcessStillWaitsOutTheFirstCooldown() {
        assertFalse(
            WaRealtimeService.shouldNudgeReconnectNow(
                nowElapsedMs = 30_000L,
                lastAttemptElapsedMs = 0L,
                cooldownMs = 60_000L
            )
        )
        assertTrue(
            WaRealtimeService.shouldNudgeReconnectNow(
                nowElapsedMs = 60_000L,
                lastAttemptElapsedMs = 0L,
                cooldownMs = 60_000L
            )
        )
    }
}
