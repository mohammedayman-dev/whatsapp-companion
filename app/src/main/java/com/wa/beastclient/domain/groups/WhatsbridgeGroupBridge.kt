package com.wa.beastclient.domain.groups

import com.wa.bridge.whatsbridge.Whatsbridge

/**
 * The real bridge: the native library does the talking, this only names the calls.
 *
 * Kept in its own file so the rules in [GroupManagement] stay free of Android and JNI, and can
 * be tested on a plain JVM.
 */
object WhatsbridgeGroupBridge : GroupBridge {
    override fun createGroup(subject: String, participantsCsv: String): String =
        Whatsbridge.createGroupJson(subject, participantsCsv)

    override fun addParticipants(groupJid: String, participantsCsv: String): String =
        Whatsbridge.addGroupParticipantsJson(groupJid, participantsCsv)

    override fun removeParticipants(groupJid: String, participantsCsv: String): String =
        Whatsbridge.removeGroupParticipantsJson(groupJid, participantsCsv)

    override fun promoteParticipants(groupJid: String, participantsCsv: String): String =
        Whatsbridge.promoteGroupParticipantsJson(groupJid, participantsCsv)

    override fun demoteParticipants(groupJid: String, participantsCsv: String): String =
        Whatsbridge.demoteGroupParticipantsJson(groupJid, participantsCsv)

    override fun leaveGroup(groupJid: String) = Whatsbridge.leaveGroup(groupJid)

    override fun setSubject(groupJid: String, subject: String): String =
        Whatsbridge.setGroupSubjectJson(groupJid, subject)

    override fun setDescription(groupJid: String, description: String): String =
        Whatsbridge.setGroupDescriptionJson(groupJid, description)

    override fun inviteLink(groupJid: String, reset: Boolean): String =
        Whatsbridge.groupInviteLinkJson(groupJid, reset)
}

/** The operations the app uses, wired to the native bridge. */
val groupOperations: GroupOperations = GroupOperations(WhatsbridgeGroupBridge)
