package com.wa.beastclient.domain.contacts

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The names the user gives to people in a group, kept on this phone.
 *
 * What breaks quietly here: a name leaking into another group, a blank save wiping the whole
 * group instead of one member, and a stored name coming back mangled after a restart.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LocalGroupNicknameStoreTest {

    private val context = RuntimeEnvironment.getApplication()
    private val group = "120363000000000001@g.us"
    private val otherGroup = "120363000000000002@g.us"
    private val member = "201111111111@s.whatsapp.net"
    private val otherMember = "202222222222@s.whatsapp.net"

    @Before
    fun cleanSlate() {
        // The store keeps an in-memory copy for the session, so a test starts from empty storage
        // and no cache: otherwise one test's names are the next test's leftovers.
        com.wa.beastclient.domain.accounts.AccountManager
            .getScopedPreferences(context, "wupp_group_nicknames")
            .edit().clear().apply()
        LocalGroupNicknameStore.forgetCache()
    }

    @Test
    fun `a member starts with no local name`() {
        assertNull(LocalGroupNicknameStore.nicknameFor(context, group, member))
    }

    @Test
    fun `a name set for one member stays with that member`() {
        assertTrue(LocalGroupNicknameStore.setNickname(context, group, member, "  Big   boss "))

        assertEquals("Big boss", LocalGroupNicknameStore.nicknameFor(context, group, member))
        assertNull(LocalGroupNicknameStore.nicknameFor(context, group, otherMember))
        assertNull("another group must not see it", LocalGroupNicknameStore.nicknameFor(context, otherGroup, member))
    }

    @Test
    fun `a blank name removes just that one`() {
        LocalGroupNicknameStore.setNickname(context, group, member, "Alias")
        LocalGroupNicknameStore.setNickname(context, group, otherMember, "Other")

        assertTrue(LocalGroupNicknameStore.setNickname(context, group, member, "   "))

        assertNull(LocalGroupNicknameStore.nicknameFor(context, group, member))
        assertEquals("Other", LocalGroupNicknameStore.nicknameFor(context, group, otherMember))
    }

    @Test
    fun `setting the same name twice reports no change`() {
        assertTrue(LocalGroupNicknameStore.setNickname(context, group, member, "Same"))
        assertFalse(LocalGroupNicknameStore.setNickname(context, group, member, " Same "))
    }

    @Test
    fun `a name is capped instead of stored unbounded`() {
        val long = "x".repeat(80)

        LocalGroupNicknameStore.setNickname(context, group, member, long)

        assertEquals(32, LocalGroupNicknameStore.nicknameFor(context, group, member)?.length)
    }

    @Test
    fun `every name in a group comes back together`() {
        LocalGroupNicknameStore.setNickname(context, group, member, "One")
        LocalGroupNicknameStore.setNickname(context, group, otherMember, "Two")

        val all = LocalGroupNicknameStore.nicknamesFor(context, group)

        assertEquals(mapOf(member to "One", otherMember to "Two"), all)
    }

    @Test
    fun `stored lines read back the member and the name`() {
        val line = LocalGroupNicknameStore.encode(member, "Alias")

        assertEquals(member to "Alias", LocalGroupNicknameStore.decode(line))
        assertNull(LocalGroupNicknameStore.decode(""))
        assertNull(LocalGroupNicknameStore.decode("nonsense"))
    }

    @Test
    fun `a name set under the phone JID is found when the chat names the member by LID`() {
        LocalGroupNicknameStore.setNickname(context, group, member, "Boss")

        // The bubble can only offer the LID, the user typed the name against the phone JID.
        assertEquals(
            "Boss",
            LocalGroupNicknameStore.nicknameForAny(context, group, listOf("99999@lid", member))
        )
        assertNull(LocalGroupNicknameStore.nicknameForAny(context, group, listOf("99999@lid")))
        assertNull(LocalGroupNicknameStore.nicknameForAny(context, otherGroup, listOf(member)))
    }
}
