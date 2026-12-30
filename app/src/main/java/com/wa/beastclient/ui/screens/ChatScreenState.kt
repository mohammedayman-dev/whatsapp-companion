package com.wa.beastclient.ui.screens

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.TextFieldValue
import com.wa.beastclient.core.linkpreview.LinkPreviewData
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.domain.scheduling.ScheduledMessage

/**
 * The chat screen's own transient state: which sheet or dialog is open, and what it is open for.
 *
 * This is the first piece of the state holder the screen is being split onto. Every one of these
 * used to be a `remember` inside a 6,500-line composable, which is why the screen was one enormous
 * method that a phone's verifier could reject. Holding them in one object lets the sections of the
 * screen become composables that take this object and a set of actions instead of closing over the
 * whole screen.
 *
 * The holder is remembered per chat, so switching chats drops a sheet that belonged to the other
 * one. The call-back sheet already behaved that way; the rest now do too, which is the correct
 * behaviour rather than a change anyone will notice.
 */
@Stable
internal class ChatScreenState {
    /** The message whose "who reacted" sheet is open. */
    var reactionDetailsTarget by mutableStateOf<MessageEntity?>(null)

    /** The person whose quick-action popup is open. */
    var participantPopupTarget by mutableStateOf<ParticipantPopupTarget?>(null)

    /** The message whose edit history is open. */
    var editHistoryTarget by mutableStateOf<MessageEntity?>(null)

    /** The message being edited in the edit dialog. */
    var editMessageDialogTarget by mutableStateOf<MessageEntity?>(null)

    /** The call message whose "call back" dialog is open. */
    var callInfoDialogTarget by mutableStateOf<MessageEntity?>(null)

    /** Whether the call-back confirmation sheet is open, and whether it defaults to video. */
    var callBackConfirmIsVideo by mutableStateOf<Boolean?>(null)

    /** What is typed in the message box. */
    var draft by mutableStateOf(TextFieldValue(""))

    /** Whether the attachment tray is showing instead of the keyboard. */
    var showAttachTray by mutableStateOf(false)

    /** Whether the emoji picker is showing instead of the keyboard. */
    var showEmojiPicker by mutableStateOf(false)

    /** Whether the composer is being held up for the keyboard to settle. */
    var holdDockForIme by mutableStateOf(false)

    /** The message being replied to, shown above the composer. */
    var replyTarget by mutableStateOf<MessageEntity?>(null)

    /** The link preview for what is typed, and the URL the user dismissed it for. */
    var draftLinkPreview by mutableStateOf<LinkPreviewData?>(null)
    var dismissedLinkUrl by mutableStateOf<String?>(null)

    /** The scheduled message being edited, if any. */
    var editingScheduledMessage by mutableStateOf<ScheduledMessage?>(null)

    /** Whether the quick-schedule sheet and the full schedule dialog are open. */
    var showQuickSchedule by mutableStateOf(false)
    var showScheduleDialog by mutableStateOf(false)

    /** Whether the next send should also mention everyone. */
    var ghostMentionEveryone by mutableStateOf(false)

    /** Set when something (a send, a jump) should bring the list back to the newest message. */
    var scrollToBottomPending by mutableStateOf(false)

    /** Whether the overflow menu, in-chat search, scheduled messages and wallpaper sheets are open. */
    var showOverflow by mutableStateOf(false)
    var showSearchInChat by mutableStateOf(false)
    var showScheduledSheet by mutableStateOf(false)
    var showWallpaperDialog by mutableStateOf(false)

    /** Whether the ghost-mode override sheet is open. */
    var showGhostOverrideSheet by mutableStateOf(false)

    companion object {
        /**
         * Only the draft has to survive process death, exactly as it did when it was a
         * `rememberSaveable` in the screen; the open sheets and trays can be forgotten, because
         * nobody wants a tray restored under a keyboard days later.
         */
        val Saver: Saver<ChatScreenState, Any> = Saver(
            save = { state -> with(TextFieldValue.Saver) { save(state.draft) } },
            restore = { saved ->
                ChatScreenState().apply {
                    draft = TextFieldValue.Saver.restore(saved) ?: TextFieldValue("")
                }
            }
        )
    }
}

/**
 * What the composer asks the app to do, as a small interface rather than the whole view model.
 *
 * The composer needs three things from the app: keep the draft, send what is typed, and start or
 * stop a voice recording. Naming them here lets the composer be rendered, and looked at, without a
 * view model behind it, which is how its new look gets checked before it reaches a phone.
 */
internal interface ChatComposerActions {
    fun saveDraft(chatJid: String, text: String)

    fun sendText(
        chatJid: String,
        text: String,
        quoted: MessageEntity?,
        ghostMentionEveryone: Boolean,
        allowUnsavedColdStart: Boolean,
        explicitMentionsCsv: String,
        linkPreview: LinkPreviewData?
    )

    fun toggleVoiceRecording(chatJid: String, start: Boolean, allowUnsavedColdStart: Boolean)
}
