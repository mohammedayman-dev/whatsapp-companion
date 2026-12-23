# Wupp (personal build)

A personal Android build of Wupp: a free app that links to your existing WhatsApp account as a second device, like WhatsApp Web, and adds privacy controls and an AMOLED interface.

This repository is a fork of [Wupp](https://github.com/hanzalaramz/Wupp) at commit
`731dc6467c0fd0fc217ea1b05afdf4acc2855e1d` (2026-12-07), the last upstream commit published
under the MIT License. Everything upstream published after that commit is PolyForm Strict 1.0.0
and is never pulled in. See `NOTICE` and `FORK.md`.

The `applicationId` is `com.mohammed.wuppbuild`, so this build installs next to the official app
and cannot collide with upstream's signing key.

**Current version:** `0.2.0-build.409` (release `build-172`).

---

<div align="center">

<h2><a id="screenshots"></a>Screenshots</h2>

<b>Chats</b>

<img src="assets/screenshots/chats_dark.png" alt="Chat list in the AMOLED dark theme" width="24%" />
<img src="assets/screenshots/chat_dark.png" alt="A chat showing an edited message, a kept deleted message, a reply and a reaction" width="24%" />
<img src="assets/screenshots/chats_light.png" alt="Chat list in the light theme" width="24%" />
<img src="assets/screenshots/chat_light.png" alt="A chat in the light theme" width="24%" />

<br/><br/>

<b>Settings</b>

<img src="assets/screenshots/settings_privacy.png" alt="Privacy settings: ghost mode, hidden read receipts and anti-delete" width="24%" />
<img src="assets/screenshots/settings_calls.png" alt="Call settings" width="24%" />
<img src="assets/screenshots/settings_appearance.png" alt="Appearance settings with sticker size, emoji style and message bar options" width="24%" />
<img src="assets/screenshots/settings_updates.png" alt="Updates, backup and GitHub support settings" width="24%" />

<b>New in this build</b>

<img src="assets/screenshots/translation.png" alt="A message translated under the original, with Show original to switch back" width="32%" />
<img src="assets/screenshots/group-nicknames.png" alt="Group members in Contact info, each with a name only this phone shows" width="32%" />

<sub>Every screenshot is drawn from the app's own UI code with made-up people, so no real account appears.</sub>

</div>

---

## What it does

Wupp talks to WhatsApp the way WhatsApp Web does: you link it once by scanning a QR code, and
from then on it receives your chats on its own.

- **Privacy.** Ghost mode, read receipts you can keep from being sent, deleted messages that stay
  visible after the sender removes them, and a per-chat lock.
- **Look.** An AMOLED dark theme and a light theme, a sticker dock, per-chat wallpapers, and text
  size that can differ per chat.
- **Per-chat controls.** A picture of your own for a chat, a notification sound of its own, its own
  automatic translation, and its own notification behaviour.
- **Translation.** Translate a message from its long-press menu, read the translation under the
  original, and switch back with "Show original". Translation runs on the phone.
- **Storage.** The storage screen shows what saved media takes, by chat and by kind of media, and
  clears just what you tick. In a chat you can select messages and clear their files while keeping
  the messages.
- **Names.** Give a group member a name only this phone shows, in the group's member list.
- **Calls.** Voice and video calls through the same linked account.

## Install

1. Open the [releases page](https://github.com/mohammedayman-dev/whatsapp-companion/releases) and
   take the newest build.
2. Pick the file for the phone: `arm64-v8a` for almost every phone from the last few years,
   `armeabi-v7a` for older 32-bit phones, `universal` if you are not sure.
3. Allow installing apps from this source when Android asks, then open the file.
4. Open Wupp and pair it: on the phone that has WhatsApp, go to **Linked devices**, then **Link a
   device**, and scan the code Wupp shows.

Updates install over the previous build; you do not have to pair again.

## Build it

You need JDK 17, the Android SDK with platform 37 and build-tools 36, and a Rust toolchain for the
bridge.

```bash
./gradlew :app:assembleDebug     # a debug build
./gradlew :app:assembleRelease   # a release build (needs the signing key)
./gradlew :app:testDebugUnitTest # the unit tests
cd rustbridge && cargo check --lib
```

The same steps run in GitHub Actions on every push: `.github/workflows/build-apk.yml` builds and
tests, and `.github/workflows/publish-release.yml` publishes a build as a release when asked.

The signing key, the `applicationId` and the version scheme must not change: a build that changes
any of them stops installing over the last one.

## License and upstream

Upstream Wupp is MIT licensed up to commit `731dc64`. Later upstream work is under PolyForm
Strict 1.0.0 and is not used here. This build keeps the upstream licence and notice files:
`LICENSE`, `NOTICE`, and `FORK.md` for the exact boundary.

This is an independent project. It is not made by, endorsed by, or affiliated with WhatsApp or
Meta.
