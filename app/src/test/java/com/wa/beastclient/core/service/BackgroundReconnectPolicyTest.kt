package com.wa.beastclient.core.service

import android.app.Application
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * When the background watchdog must not touch the socket.
 *
 * Three different things stop it, and each one has its own cost if it is ignored: offline mode is
 * the user's explicit choice, a session that ended for good only produces failed reconnects, and a
 * server rate limit gets longer when a client keeps knocking. These cases pin each reason on its
 * own and the one state where reconnecting is correct.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BackgroundReconnectPolicyTest {

    private fun blocked(
        offlineMode: Boolean = false,
        terminalSyncHalted: Boolean = false,
        nowElapsedMs: Long = 1_000_000L,
        rateLimitedUntilElapsedMs: Long = 0L
    ) = WaRealtimeService.isBackgroundReconnectBlocked(
        offlineMode = offlineMode,
        terminalSyncHalted = terminalSyncHalted,
        nowElapsedMs = nowElapsedMs,
        rateLimitedUntilElapsedMs = rateLimitedUntilElapsedMs
    )

    @Test
    fun aHealthySessionIsLeftToReconnectOnItsOwn() {
        assertFalse(blocked())
    }

    @Test
    fun offlineModeStopsTheWatchdog() {
        assertTrue(blocked(offlineMode = true))
    }

    @Test
    fun aSessionThatEndedForGoodStopsTheWatchdog() {
        assertTrue(blocked(terminalSyncHalted = true))
    }

    @Test
    fun anActiveRateLimitStopsTheWatchdog() {
        assertTrue(blocked(nowElapsedMs = 1_000_000L, rateLimitedUntilElapsedMs = 1_060_000L))
    }

    @Test
    fun theWatchdogRunsAgainOnceTheRateLimitHasPassed() {
        assertFalse(blocked(nowElapsedMs = 1_060_001L, rateLimitedUntilElapsedMs = 1_060_000L))
    }

    @Test
    fun theMomentTheLimitEndsIsAlreadyAllowed() {
        assertFalse(blocked(nowElapsedMs = 1_060_000L, rateLimitedUntilElapsedMs = 1_060_000L))
    }

    @Test
    fun aRateLimitInThePastNeverBlocks() {
        assertFalse(blocked(nowElapsedMs = 5_000_000L, rateLimitedUntilElapsedMs = 1_000_000L))
    }
}
