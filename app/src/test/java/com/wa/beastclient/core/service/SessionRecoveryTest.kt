package com.wa.beastclient.core.service

import android.app.Application
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The rule that decides whether a sign-out is really a sign-out.
 *
 * A 401 used to clear the stored identity and delete the session files on the first event, so one
 * dropped socket cost the user their link to WhatsApp. These cases pin the rule: the first two
 * 401s are retried, server-side codes (5xx, 429) get their own longer budget, and every code that
 * describes the link itself still signs out at once.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SessionRecoveryTest {

    @Test
    fun theFirstTwoUnauthorizedEventsAreRetried() {
        assertTrue(WaRealtimeService.isTransientUnauthorizedLogout("401", attempt = 0))
        assertTrue(WaRealtimeService.isTransientUnauthorizedLogout("401", attempt = 1))
    }

    @Test
    fun aSessionThatKeepsBeingRefusedSignsOut() {
        assertFalse(WaRealtimeService.isTransientUnauthorizedLogout("401", attempt = 2))
        assertFalse(WaRealtimeService.isTransientUnauthorizedLogout("401", attempt = 5))
    }

    @Test
    fun deviceRemovedSignsOutImmediately() {
        // 516 means WhatsApp removed this device: retrying would only delay the truth.
        assertFalse(WaRealtimeService.isTransientUnauthorizedLogout("516", attempt = 0))
    }

    @Test
    fun otherCodesAreNeverTreatedAsADroppedSocket() {
        listOf("", "0", "403", "408", "500", "503", "4010").forEach { code ->
            assertFalse("code $code must not be retried", WaRealtimeService.isTransientUnauthorizedLogout(code, 0))
        }
    }

    @Test
    fun serverSideFailuresAreRetriedInsteadOfTearingTheSessionDown() {
        // 503/500/502 say the service is busy, not that the link is gone: retry, do not sign out.
        listOf("500", "502", "503", "504", "429").forEach { code ->
            assertTrue("code $code must be retried", WaRealtimeService.isTransientServerLogout(code, 0))
            assertTrue("code $code must be retried", WaRealtimeService.isTransientServerLogout(code, 5))
        }
    }

    @Test
    fun aServerSideFailureThatNeverClearsSignsOut() {
        assertFalse(WaRealtimeService.isTransientServerLogout("503", attempt = 6))
        assertFalse(WaRealtimeService.isTransientServerLogout("429", attempt = 9))
    }

    @Test
    fun codesThatDescribeTheLinkItselfAreNeverRetried() {
        // 516 is a removed device, 403 a refused account, 408 a request timeout we handle elsewhere.
        listOf("", "0", "516", "403", "408", "401", "4010", "5").forEach { code ->
            assertFalse("code $code must not be retried", WaRealtimeService.isTransientServerLogout(code, 0))
        }
    }

    @Test
    fun whitespaceAroundTheCodeDoesNotChangeTheDecision() {
        assertTrue(WaRealtimeService.isTransientUnauthorizedLogout(" 401 ", attempt = 0))
    }
}
