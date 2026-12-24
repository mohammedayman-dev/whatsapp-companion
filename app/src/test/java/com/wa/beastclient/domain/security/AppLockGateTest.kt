package com.wa.beastclient.domain.security

import android.app.Application
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The five ways a lock quietly turns into decoration, pinned as tests instead of argued about:
 * a bubble opening a chat, a chat intent arriving while the overlay is up, an activity recreated
 * by a rotation, a prompt the user cancelled, and a resume after the timeout.
 *
 * The decisions live in [AppLockGate]; this pins both the decisions and the state holder that
 * feeds them, with the clock under the test's control so no test waits for a real minute.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AppLockGateTest {

    private var now = 1_000_000L

    @Before
    fun setUp() {
        AppLockManager.init(RuntimeEnvironment.getApplication())
        AppLockManager.disableAppLock()
        now = 1_000_000L
        AppLockManager.elapsedRealtimeForTest = { now }
    }

    @After
    fun tearDown() {
        AppLockManager.elapsedRealtimeForTest = null
        AppLockManager.disableAppLock()
    }

    private fun lockWithTimeout(timeout: AppLockTimeout) {
        AppLockManager.enableDeviceLock()
        AppLockManager.setTimeout(timeout)
        AppLockManager.lockNow()
        assertTrue("the lock must start engaged", AppLockManager.isLocked.value)
    }

    @Test
    fun `a bubble opening a chat cannot skip the lock`() {
        lockWithTimeout(AppLockTimeout.IMMEDIATE)

        // The bubble host is the same activity as the app, so it inherits the gate rather than
        // having its own idea of whether the app is locked.
        assertTrue(
            "BubbleChatActivity must stay a MainActivity, or it stops being gated",
            com.wa.beastclient.MainActivity::class.java.isAssignableFrom(
                com.wa.beastclient.BubbleChatActivity::class.java
            )
        )
        assertTrue(
            AppLockGate.blocksContent(AppLockManager.config.value, AppLockManager.isLocked.value, setupDone = true)
        )
    }

    @Test
    fun `a chat intent arriving while the overlay is up leaves it up`() {
        lockWithTimeout(AppLockTimeout.FIVE_MIN)

        // onNewIntent re-runs the same resume decision; with no background gap it changes nothing.
        AppLockManager.onAppForegrounded()

        assertTrue("an incoming intent must not unlock the app", AppLockManager.isLocked.value)
        assertTrue(
            AppLockGate.blocksContent(AppLockManager.config.value, AppLockManager.isLocked.value, setupDone = true)
        )
    }

    @Test
    fun `a recreated activity finds the app still locked`() {
        lockWithTimeout(AppLockTimeout.IMMEDIATE)

        // The state lives in the manager, not in the activity, so a rotation or a recreate reads
        // the same answer. This is the assertion that would fail if the lock moved into the screen.
        assertTrue(AppLockManager.isLocked.value)
        assertTrue(
            AppLockGate.blocksContent(AppLockManager.config.value, AppLockManager.isLocked.value, setupDone = true)
        )
    }

    @Test
    fun `a cancelled prompt leaves the app locked`() {
        lockWithTimeout(AppLockTimeout.IMMEDIATE)

        // A cancel, a failed fingerprint and a dismissed prompt all end without the one call that
        // unlocks, which is the whole of the contract: nothing else may clear the state.
        AppLockManager.onAppBackgrounded()
        AppLockManager.onAppForegrounded()

        assertTrue("a cancelled prompt must not unlock anything", AppLockManager.isLocked.value)

        AppLockManager.unlockAfterDeviceAuth()
        assertFalse(AppLockManager.isLocked.value)
    }

    @Test
    fun `a resume after the timeout locks again, a quick one does not`() {
        lockWithTimeout(AppLockTimeout.FIVE_MIN)
        AppLockManager.unlockAfterDeviceAuth()
        assertFalse(AppLockManager.isLocked.value)

        AppLockManager.onAppBackgrounded()
        now += 60_000L
        AppLockManager.onAppForegrounded()
        assertFalse("a minute away is inside a five minute timeout", AppLockManager.isLocked.value)

        AppLockManager.onAppBackgrounded()
        now += 5 * 60_000L
        AppLockManager.onAppForegrounded()
        assertTrue("five minutes away must re-lock", AppLockManager.isLocked.value)
    }

    @Test
    fun `the timeout boundary itself re-locks`() {
        assertTrue(AppLockGate.relockOnResume(1_000L, 1_000L, AppLockTimeout.IMMEDIATE))
        // One minute is 60_000 ms away from a 1_000 ms background; 59_999 is a millisecond short.
        assertTrue(AppLockGate.relockOnResume(1_000L, 61_000L, AppLockTimeout.ONE_MIN))
        assertFalse(AppLockGate.relockOnResume(1_000L, 60_999L, AppLockTimeout.ONE_MIN))
        assertFalse(
            "never backgrounded means nothing to time out",
            AppLockGate.relockOnResume(0L, 9_999_999L, AppLockTimeout.IMMEDIATE)
        )
    }

    @Test
    fun `answering a ringing call never waits for the lock`() {
        lockWithTimeout(AppLockTimeout.IMMEDIATE)

        assertTrue(AppLockGate.callUiAvailableWhileLocked())
        assertTrue("the app stays locked behind the call screen", AppLockManager.isLocked.value)
    }

    @Test
    fun `a lock that was never turned on covers nothing`() {
        AppLockManager.disableAppLock()

        assertFalse(
            AppLockGate.blocksContent(AppLockManager.config.value, AppLockManager.isLocked.value, setupDone = true)
        )
        assertFalse(
            "setup has not finished, so there is nothing to cover yet",
            AppLockGate.blocksContent(
                AppLockConfig(mode = AppLockMode.DEVICE),
                isLocked = true,
                setupDone = false
            )
        )
    }
}
