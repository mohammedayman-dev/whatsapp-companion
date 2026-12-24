package com.wa.beastclient.core.service

import android.app.Application
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * A reply typed in the notification that did not go out has to say why where the person is looking.
 * The reason is the whole point of the line: a notification that only says "not sent" leaves them
 * guessing, which is what the toast did before.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class NotificationReplyFailureTest {

    @Test
    fun `the failure line carries the reason`() {
        RuntimeEnvironment.getApplication()

        val line = appString(R.string.notification_reply_failed, "no connection")

        assertTrue("the reason must survive into the line: $line", line.contains("no connection"))
    }
}
