# Manual QA checklist: pairing, translation, lock, backup

Things the automated tests cannot reach. Everything here needs a real phone and, for the pairing
and lock steps, a real WhatsApp account.

Run the automated suite first, so a failure there is not mistaken for a device problem:

```
./gradlew :app:testDebugUnitTest
```

Add `-Proborazzi.record=true` if you also want the screenshots written to
`app/build/outputs/roborazzi/`.

What the automated tests already cover, so you do not have to repeat it by hand:

| Area | Covered by |
| --- | --- |
| Translation cache: survives a restart, trimmed at 400 entries, one entry per language | `MessageTranslationCacheTest` |
| Settings backup: export, restore, custom themes, device-only settings stay out | `SettingsBackupRestoreRoundTripTest` |
| Theme and glass keys, blur and tint maths | `WuppGlassIntensityTest` |
| Per-chat lock flag on disk, and that a history sync does not clear it | `ChatLockDaoTest`, `ChatLockSessionTest` |
| Language sheet and the translated line under a message | `TranslationUiTest` |
| Glass picker in the look settings | `StyleStudioGlassPickerTest` |
| Chat list row: name, last message, tap opens | `ChatListRowInteractionTest` |

What is left is listed below. Use a debug build on a phone with a screen lock and a fingerprint or
face enrolled, and a second phone with WhatsApp for the pairing steps.

## 1. Pairing a device

1. Fresh install. The link screen offers a QR code, and "Link with phone number instead".
2. On the other phone: WhatsApp > Linked devices > Link a device, and scan the QR.
   - The QR refreshes instead of freezing on "Generating QR code..." forever.
   - If the QR expires, "Reload QR" gives a new one that works.
3. Pair again from scratch using the phone number path: enter the number with country code, get the
   8-character code, enter it on WhatsApp, and confirm the session comes up.
   - A number typed with a leading `+`, spaces or a leading zero is either cleaned up or rejected
     with a clear message, never sent to the server as typed.
4. After pairing, chats and history arrive. Kill the app and reopen it: the session is still there,
   no second pairing prompt.
5. Check the linked-device heartbeat: Settings should show days remaining, not a blank or "expired"
   on day one.

## 2. Translation

Translation runs on the phone through ML Kit. The first use of a language pair downloads a model,
so do the first run on Wi-Fi.

1. Long-press a message in a chat and tap Translate. The "Translate to" sheet appears the first
   time; pick Arabic.
   - Every language in the list is selectable and the sheet does not jump or clip.
2. The translated text appears under the original message, in the same bubble, right-aligned for
   your own messages and left-aligned for incoming ones.
3. Tap the translated line. It hides, and the original message is untouched.
4. Translate a second message with the same text in the same chat. It should come back
   immediately (cache hit), with no visible model work.
5. Turn on airplane mode and translate a message in a language pair you already downloaded. It
   still works. Translate a pair you have never used: it should fail with an error message, not a
   crash, and the app stays usable.
6. Kill the app, reopen, and translate the same sentence again. It should be instant, which is the
   on-disk cache doing its job.
7. Check a right-to-left message (Arabic, Urdu, Hebrew): the translation is readable, not reversed,
   and does not break the bubble layout.
8. Translate in a group chat and in a channel, and check the translation follows the message when
   you scroll.

## 3. Home screen shortcuts (no widget in this build)

This build has no home screen widget: there is no `AppWidgetProvider` and no widget receiver in
`AndroidManifest.xml`, and `res/xml/` holds only `shortcuts.xml` and `file_paths.xml`. The closest
things to check on a launcher are the shortcuts and the notification actions:

1. Long-press the app icon. "New chat" and "Camera" shortcuts are listed and open the right screen.
2. Pin the "New chat" shortcut to the home screen, then use it from the launcher. It opens the new
   chat picker, not a blank screen.
3. With a message notification showing, use quick reply from the notification shade. The reply
   sends, and the chat shows it.
4. Mute a chat from its notification. The chat is muted in the app afterwards.

If a widget was expected here, that is a missing feature, not a bug in this build.

## 4. Per-chat lock and App Lock

1. Settings > App Lock & Locked Chats: turn on device lock, and set a timeout.
2. Open a chat > contact info > Chat lock. The chat disappears from the chat list.
3. Reveal hidden chats (the locked-chats entry point in Settings) and open the locked chat. It asks
   for the fingerprint or the phone PIN, and opens only after a successful check.
4. Cancel the prompt. The chat does not open.
5. Leave the chat, open it again within the App Lock timeout. It should not ask a second time in the
   same session; after the timeout or after a cold start it asks again.
6. Lock all chats from that same screen, then open the previously unlocked chat. It asks again.
7. On a phone with no screen lock and no biometrics, a locked chat still opens (the gate is skipped
   rather than locking the user out).
8. Force stop the app and reopen. The chat is still locked, and the lock survives a history sync
   (wait for messages to arrive, then check again).

## 5. Backup and restore

The backup file is plain readable JSON. It is not encrypted, so treat it like a screenshot of your
settings: it contains your account number and per-chat privacy choices, but not your App Lock PIN,
secret code, vault lock, wallpapers or session.

1. Settings > Back up settings > Save file. The file saves and the share sheet opens with the JSON.
2. Change the theme, glass strength, accent, a per-chat privacy switch and one chat's lock state.
3. Restore the file you saved in step 1 (Choose JSON file, or paste the JSON).
   - You are asked to confirm replacing your settings.
   - The theme, glass strength, accent, home layout and per-chat privacy choices go back to what
     they were in step 1.
   - The per-chat lock flag goes back too.
4. Restore a file made on a different account. Per-chat settings are skipped and the app says so;
   global settings still apply.
5. Try to restore junk: a text file, `{}`, an empty file, and a JSON with `"formatVersion": 99`.
   Each is rejected with a readable message and nothing changes.
6. Restore a file exported by an older build (version 1, no `account` or `chats`). It imports and
   keeps working.
7. After restoring, kill and reopen the app. The restored settings are still there.

## 6. Before you ship

- Rotate the phone on the link screen, the language sheet and the look settings.
- Switch the app language to Arabic and repeat steps 2.1 and 5.1: text is not clipped, and layouts
  mirror.
- Check the glass setting at Off on a bright screen: text stays readable on every screen.
- Watch for a first-run crash on a clean install with no network, and on a phone in battery saver.
