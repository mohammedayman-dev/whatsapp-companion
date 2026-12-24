package com.wa.beastclient.domain.groups

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The group rules, the refusal paths and the permission checks.
 *
 * Nothing here needs a phone or a connection: the bridge is a fake that answers with the JSON the
 * native side produces, or throws the tagged error it throws, so the unhappy paths are covered as
 * closely as the happy one.
 */
class GroupManagementTest {

    // ---- what the user typed -----------------------------------------------------------------

    @Test
    fun aSubjectCannotBeEmptyOrOverTheProtocolLimit() {
        assertEquals(SubjectProblem.EMPTY, checkSubject(""))
        assertEquals(SubjectProblem.EMPTY, checkSubject("   "))
        assertEquals(SubjectProblem.NONE, checkSubject("Family"))
        assertEquals(SubjectProblem.NONE, checkSubject("a".repeat(GroupLimits.SUBJECT_MAX)))
        assertEquals(SubjectProblem.TOO_LONG, checkSubject("a".repeat(GroupLimits.SUBJECT_MAX + 1)))
    }

    @Test
    fun aDescriptionMayBeEmptyBecauseEmptyClearsIt() {
        assertEquals(SubjectProblem.NONE, checkDescription(""))
        assertEquals(SubjectProblem.NONE, checkDescription("a".repeat(GroupLimits.DESCRIPTION_MAX)))
        assertEquals(SubjectProblem.TOO_LONG, checkDescription("a".repeat(GroupLimits.DESCRIPTION_MAX + 1)))
    }

    @Test
    fun aNewGroupNeedsAtLeastOnePersonAndNoMoreThanTheGroupHolds() {
        assertEquals(ParticipantsProblem.NOBODY_PICKED, checkNewGroupParticipants(0))
        assertEquals(ParticipantsProblem.NONE, checkNewGroupParticipants(1))
        assertEquals(ParticipantsProblem.NONE, checkNewGroupParticipants(GroupLimits.PARTICIPANTS_MAX))
        assertEquals(ParticipantsProblem.TOO_MANY, checkNewGroupParticipants(GroupLimits.PARTICIPANTS_MAX + 1))
    }

    @Test
    fun participantJidsAreTrimmedDedupedAndJoinedTheWayTheBridgeTakesThem() {
        assertEquals("a@s.whatsapp.net,b@s.whatsapp.net", participantsCsv(listOf(" a@s.whatsapp.net ", "b@s.whatsapp.net", "a@s.whatsapp.net", "")))
    }

    // ---- who may do what ---------------------------------------------------------------------

    @Test
    fun onlyAnAdminAddsPeople() {
        assertFalse(GroupPermissions.canAddParticipants(selfIsAdmin = false))
        assertTrue(GroupPermissions.canAddParticipants(selfIsAdmin = true))
    }

    @Test
    fun aMemberCannotRemoveAnyoneButThemselvesAndAnAdminCannotRemoveAnotherAdmin() {
        assertFalse(GroupPermissions.canRemoveParticipant(selfIsAdmin = false, targetIsAdmin = false, targetIsSelf = false))
        assertTrue(GroupPermissions.canRemoveParticipant(selfIsAdmin = true, targetIsAdmin = false, targetIsSelf = false))
        assertFalse(GroupPermissions.canRemoveParticipant(selfIsAdmin = true, targetIsAdmin = true, targetIsSelf = false))
        // Leaving is not removing: it is always yours to do, from the remove path too.
        assertTrue(GroupPermissions.canRemoveParticipant(selfIsAdmin = false, targetIsAdmin = false, targetIsSelf = true))
    }

    @Test
    fun promotionNeedsAnAdminAndOnlyWorksOnAMemberWhoIsNotYou() {
        assertFalse(GroupPermissions.canPromoteParticipant(selfIsAdmin = false, targetIsAdmin = false, targetIsSelf = false))
        assertTrue(GroupPermissions.canPromoteParticipant(selfIsAdmin = true, targetIsAdmin = false, targetIsSelf = false))
        assertFalse(GroupPermissions.canPromoteParticipant(selfIsAdmin = true, targetIsAdmin = true, targetIsSelf = false))
        assertFalse(GroupPermissions.canPromoteParticipant(selfIsAdmin = true, targetIsAdmin = false, targetIsSelf = true))
    }

    @Test
    fun demotionNeedsAnAdminAndOnlyWorksOnAnotherAdmin() {
        assertFalse(GroupPermissions.canDemoteParticipant(selfIsAdmin = false, targetIsAdmin = true, targetIsSelf = false))
        assertTrue(GroupPermissions.canDemoteParticipant(selfIsAdmin = true, targetIsAdmin = true, targetIsSelf = false))
        assertFalse(GroupPermissions.canDemoteParticipant(selfIsAdmin = true, targetIsAdmin = false, targetIsSelf = false))
        assertFalse(GroupPermissions.canDemoteParticipant(selfIsAdmin = true, targetIsAdmin = true, targetIsSelf = true))
    }

    @Test
    fun groupInfoIsOpenToMembersUntilAdminsLockIt() {
        assertTrue(GroupPermissions.canEditGroupInfo(selfIsAdmin = false, infoLocked = false))
        assertFalse(GroupPermissions.canEditGroupInfo(selfIsAdmin = false, infoLocked = true))
        assertTrue(GroupPermissions.canEditGroupInfo(selfIsAdmin = true, infoLocked = true))
    }

    @Test
    fun theLastAdminCannotLeaveBeforePromotingSomeoneElse() {
        assertTrue(GroupPermissions.canLeaveGroup(selfIsAdmin = false, adminCount = 3))
        assertTrue(GroupPermissions.canLeaveGroup(selfIsAdmin = true, adminCount = 2))
        assertFalse(GroupPermissions.canLeaveGroup(selfIsAdmin = true, adminCount = 1))
        assertTrue(GroupPermissions.canLeaveGroup(selfIsAdmin = false, adminCount = 1))
    }

    // ---- reading what the bridge said --------------------------------------------------------

    @Test
    fun everyBridgeTagBecomesTheFailureTheUiNames() {
        assertEquals(GroupFailure.NOT_ADMIN, failureFromBridgeMessage("forbidden: change subject refused, only a group admin can do that"))
        assertEquals(GroupFailure.NOT_MEMBER, failureFromBridgeMessage("not_member: remove participants refused, you are not in this group"))
        assertEquals(GroupFailure.GROUP_GONE, failureFromBridgeMessage("not_found: that group no longer exists"))
        assertEquals(GroupFailure.NOT_CONNECTED, failureFromBridgeMessage("offline: not connected"))
        assertEquals(GroupFailure.RATE_LIMITED, failureFromBridgeMessage("rate_limited: create group is being held back"))
        assertEquals(GroupFailure.INVALID_INPUT, failureFromBridgeMessage("invalid: a group needs a subject"))
        assertEquals(GroupFailure.CONFLICT, failureFromBridgeMessage("conflict: the group description changed"))
        assertEquals(GroupFailure.REFUSED, failureFromBridgeMessage("server: create group refused by WhatsApp (500)"))
        assertEquals(GroupFailure.REFUSED, failureFromBridgeMessage("failed: leave group failed: socket gone"))
        // No tag at all is not a guess.
        assertEquals(GroupFailure.UNKNOWN, failureFromBridgeMessage("something broke"))
        assertEquals(GroupFailure.UNKNOWN, failureFromBridgeMessage(null))
        assertEquals(GroupFailure.UNKNOWN, failureFromBridgeMessage(""))
    }

    @Test
    fun participantRowsKeepWhoWasRefusedAndWhy() {
        val json = """
            {"results":[
              {"jid":"1@s.whatsapp.net","phoneJid":"1@s.whatsapp.net","ok":true,"status":"200","error":"","reason":"ok"},
              {"jid":"2@lid","phoneJid":"2@s.whatsapp.net","ok":false,"status":"403","error":"403","reason":"forbidden"},
              {"jid":"3@s.whatsapp.net","phoneJid":"3@s.whatsapp.net","ok":false,"status":"409","error":"409","reason":"conflict"}
            ]}
        """.trimIndent()
        val changes = parseParticipantChanges(json)
        assertEquals(3, changes.size)
        assertNull(changes[0].failure)
        assertEquals(GroupFailure.NOT_ADMIN, changes[1].failure)
        assertEquals(GroupFailure.ALREADY_MEMBER, changes[2].failure)
        assertEquals("2@s.whatsapp.net", changes[1].phoneJid)

        val summary = summarizeParticipantChanges(changes)
        assertEquals(1, summary.changed)
        assertEquals(2, summary.refused)
        // Not being an admin is the answer the person can act on, so it wins over the others.
        assertEquals(GroupFailure.NOT_ADMIN, summary.failure)
        assertFalse(summary.allChanged)
        assertFalse(summary.noneChanged)
    }

    @Test
    fun aBrokenOrEmptyAnswerIsNoAnswerRatherThanASilentSuccess() {
        assertTrue(parseParticipantChanges("not json").isEmpty())
        assertTrue(parseParticipantChanges("{}").isEmpty())
        assertTrue(parseParticipantChanges("""{"results":[]}""").isEmpty())
        assertNull(parseCreatedGroup("{}"))
        assertNull(parseCreatedGroup("{\"jid\":\"\"}"))
        assertEquals("", parseField("not json", "subject"))
    }

    @Test
    fun aCreatedGroupCarriesItsJidSubjectAndMembers() {
        val created = parseCreatedGroup(
            """{"jid":"120363000000000000@g.us","subject":"Family","participantCount":2,"participants":["1@s.whatsapp.net","2@s.whatsapp.net"]}"""
        )
        assertEquals("120363000000000000@g.us", created?.jid)
        assertEquals("Family", created?.subject)
        assertEquals(2, created?.participants?.size)
    }

    @Test
    fun groupInfoCarriesTheNameDescriptionInviteLinkAndTheAdmins() {
        val info = parseGroupInfo(
            """
            {"jid":"120363000000000000@g.us","subject":"Family","description":"Sunday lunch",
             "isLocked":true,"isAnnounce":false,"participantCount":3,
             "inviteLink":"https://chat.whatsapp.com/AbCdEfGh",
             "participants":[
               {"jid":"1@s.whatsapp.net","phoneJid":"1@s.whatsapp.net","isAdmin":true,"isSuperAdmin":false},
               {"jid":"2@lid","phoneJid":"2@s.whatsapp.net","isAdmin":false,"isSuperAdmin":false},
               {"jid":"3@lid","phoneJid":"","isAdmin":false,"isSuperAdmin":true}
             ]}
            """.trimIndent()
        )
        assertEquals("Family", info?.subject)
        assertEquals("Sunday lunch", info?.description)
        assertEquals("https://chat.whatsapp.com/AbCdEfGh", info?.inviteLink)
        assertEquals(true, info?.isLocked)
        assertEquals(3, info?.participantCount)
        assertEquals(setOf("1@s.whatsapp.net", "3@lid"), info?.adminJids)
        assertNull(parseGroupInfo("not json"))
        assertNull(parseGroupInfo("""{"jid":""}"""))
    }

    // ---- the operations ----------------------------------------------------------------------

    @Test
    fun creatingAGroupReturnsIt() {
        val bridge = FakeBridge(
            createGroupResult = """{"jid":"120363000000000000@g.us","subject":"Family","participants":["1@s.whatsapp.net"]}"""
        )
        val result = GroupOperations(bridge).createGroup("Family", listOf("1@s.whatsapp.net"))
        assertTrue(result is GroupResult.Ok)
        assertEquals("120363000000000000@g.us", (result as GroupResult.Ok<CreatedGroup>).value.jid)
        assertEquals(listOf("create:Family:1@s.whatsapp.net"), bridge.calls)
    }

    @Test
    fun anEmptySubjectIsRefusedBeforeAnythingIsSent() {
        val bridge = FakeBridge()
        val result = GroupOperations(bridge).createGroup("   ", listOf("1@s.whatsapp.net"))
        assertEquals(GroupFailure.INVALID_INPUT, (result as GroupResult.Failed).failure)
        assertTrue(bridge.calls.isEmpty())
    }

    @Test
    fun aNewGroupWithNobodyPickedIsRefusedBeforeAnythingIsSent() {
        val bridge = FakeBridge()
        val result = GroupOperations(bridge).createGroup("Family", emptyList())
        assertEquals(GroupFailure.INVALID_INPUT, (result as GroupResult.Failed).failure)
        assertTrue(bridge.calls.isEmpty())
    }

    @Test
    fun theServerRefusingBecauseYouAreNotAnAdminReachesTheCaller() {
        val bridge = FakeBridge(createGroupThrows = RuntimeException("forbidden: create group refused, only a group admin can do that"))
        val result = GroupOperations(bridge).createGroup("Family", listOf("1@s.whatsapp.net"))
        assertEquals(GroupFailure.NOT_ADMIN, (result as GroupResult.Failed).failure)
        assertTrue(result.detail.contains("create group"))
    }

    @Test
    fun addingPeopleReportsTheOnesThatLandedAndTheOnesThatDidNot() {
        val bridge = FakeBridge(
            addResult = """{"results":[
                {"jid":"1@s.whatsapp.net","phoneJid":"","ok":true,"status":"200","error":"","reason":"ok"},
                {"jid":"2@s.whatsapp.net","phoneJid":"","ok":false,"status":"403","error":"403","reason":"forbidden"}
            ]}"""
        )
        val result = GroupOperations(bridge).addParticipants("g@g.us", listOf("1@s.whatsapp.net", "2@s.whatsapp.net"))
        val changes = (result as GroupResult.Ok<List<ParticipantChange>>).value
        val summary = summarizeParticipantChanges(changes)
        assertEquals(1, summary.changed)
        assertEquals(GroupFailure.NOT_ADMIN, summary.failure)
    }

    @Test
    fun aDisconnectedBridgeIsNotReportedAsAServerRefusal() {
        val bridge = FakeBridge(addThrows = RuntimeException("offline: not connected"))
        val result = GroupOperations(bridge).addParticipants("g@g.us", listOf("1@s.whatsapp.net"))
        assertEquals(GroupFailure.NOT_CONNECTED, (result as GroupResult.Failed).failure)
    }

    @Test
    fun promotingSomeoneWhoCannotBePromotedKeepsTheServerWordForIt() {
        val bridge = FakeBridge(
            promoteResult = """{"results":[{"jid":"1@s.whatsapp.net","phoneJid":"","ok":false,"status":"403","error":"403","reason":"forbidden"}]}"""
        )
        val result = GroupOperations(bridge).promoteParticipants("g@g.us", listOf("1@s.whatsapp.net"))
        val summary = summarizeParticipantChanges((result as GroupResult.Ok<List<ParticipantChange>>).value)
        assertEquals(0, summary.changed)
        assertEquals(GroupFailure.NOT_ADMIN, summary.failure)
        assertTrue(summary.noneChanged)
    }

    @Test
    fun leavingSucceedsOnlyWhenTheBridgeDoes() {
        val ok = GroupOperations(FakeBridge()).leaveGroup("g@g.us")
        assertTrue(ok is GroupResult.Ok)

        val refused = GroupOperations(FakeBridge(leaveThrows = RuntimeException("not_member: leave group refused, you are not in this group")))
            .leaveGroup("g@g.us")
        assertEquals(GroupFailure.NOT_MEMBER, (refused as GroupResult.Failed).failure)
    }

    @Test
    fun renamingReturnsTheNameTheServerAccepted() {
        val bridge = FakeBridge(setSubjectResult = """{"subject":"Family"}""")
        val result = GroupOperations(bridge).setSubject("g@g.us", "  Family  ")
        assertEquals("Family", (result as GroupResult.Ok<String>).value)
        assertEquals(listOf("subject:g@g.us:Family"), bridge.calls)
    }

    @Test
    fun aSubjectOverTheLimitNeverLeavesThePhone() {
        val bridge = FakeBridge()
        val result = GroupOperations(bridge).setSubject("g@g.us", "a".repeat(GroupLimits.SUBJECT_MAX + 1))
        assertEquals(GroupFailure.INVALID_INPUT, (result as GroupResult.Failed).failure)
        assertTrue(bridge.calls.isEmpty())
    }

    @Test
    fun anEmptyDescriptionIsSentSoItClearsTheOneThere() {
        val bridge = FakeBridge(setDescriptionResult = """{"description":""}""")
        val result = GroupOperations(bridge).setDescription("g@g.us", "   ")
        assertEquals("", (result as GroupResult.Ok<String>).value)
        assertEquals(listOf("description:g@g.us:"), bridge.calls)
    }

    @Test
    fun theInviteLinkComesBackAndAResetIsAskedForOnPurpose() {
        val bridge = FakeBridge(inviteLinkResult = """{"link":"https://chat.whatsapp.com/AbCdEfGh","reset":true}""")
        val result = GroupOperations(bridge).inviteLink("g@g.us", reset = true)
        assertEquals("https://chat.whatsapp.com/AbCdEfGh", (result as GroupResult.Ok<String>).value)
        assertEquals(listOf("link:g@g.us:true"), bridge.calls)
    }

    @Test
    fun anAnswerWithoutALinkIsNotTreatedAsOne() {
        val bridge = FakeBridge(inviteLinkResult = """{"link":""}""")
        val result = GroupOperations(bridge).inviteLink("g@g.us", reset = false)
        assertEquals(GroupFailure.UNKNOWN, (result as GroupResult.Failed).failure)
    }

    @Test
    fun theActionTrackerClearsItsBusyStateOnBothEnds() {
        val tracker = GroupActionTracker()
        assertFalse(tracker.isBusy())

        tracker.begin("add participants")
        assertTrue(tracker.isBusy())
        assertEquals("add participants", tracker.running.value)

        tracker.finish()
        assertFalse(tracker.isBusy())
        assertNull(tracker.lastFailure.value)

        tracker.begin("promote")
        tracker.fail(GroupFailure.NOT_ADMIN)
        assertFalse(tracker.isBusy())
        assertEquals(GroupFailure.NOT_ADMIN, tracker.lastFailure.value)

        // A new action starts with a clean slate, so yesterday's refusal is not shown again.
        tracker.begin("demote")
        assertNull(tracker.lastFailure.value)
    }

    /** Records what was asked of it and answers the way the native bridge does. */
    private class FakeBridge(
        private val createGroupResult: String = "{}",
        private val addResult: String = "{}",
        private val promoteResult: String = "{}",
        private val setSubjectResult: String = "{}",
        private val setDescriptionResult: String = "{}",
        private val inviteLinkResult: String = "{}",
        private val createGroupThrows: RuntimeException? = null,
        private val addThrows: RuntimeException? = null,
        private val leaveThrows: RuntimeException? = null
    ) : GroupBridge {
        val calls = mutableListOf<String>()

        override fun createGroup(subject: String, participantsCsv: String): String {
            calls.add("create:$subject:$participantsCsv")
            createGroupThrows?.let { throw it }
            return createGroupResult
        }

        override fun addParticipants(groupJid: String, participantsCsv: String): String {
            calls.add("add:$groupJid:$participantsCsv")
            addThrows?.let { throw it }
            return addResult
        }

        override fun removeParticipants(groupJid: String, participantsCsv: String): String {
            calls.add("remove:$groupJid:$participantsCsv")
            return "{}"
        }

        override fun promoteParticipants(groupJid: String, participantsCsv: String): String {
            calls.add("promote:$groupJid:$participantsCsv")
            return promoteResult
        }

        override fun demoteParticipants(groupJid: String, participantsCsv: String): String {
            calls.add("demote:$groupJid:$participantsCsv")
            return "{}"
        }

        override fun leaveGroup(groupJid: String) {
            calls.add("leave:$groupJid")
            leaveThrows?.let { throw it }
        }

        override fun setSubject(groupJid: String, subject: String): String {
            calls.add("subject:$groupJid:$subject")
            return setSubjectResult
        }

        override fun setDescription(groupJid: String, description: String): String {
            calls.add("description:$groupJid:$description")
            return setDescriptionResult
        }

        override fun inviteLink(groupJid: String, reset: Boolean): String {
            calls.add("link:$groupJid:$reset")
            return inviteLinkResult
        }
    }
}
