# FluxCtrl

**A native client for Fluxer, the free and open chat platform, with calls.**

[![Latest release](https://img.shields.io/github/v/release/VoidedKN0X/FluxCtrl?label=download)](https://github.com/VoidedKN0X/FluxCtrl/releases/latest) ![Android 15+](https://img.shields.io/badge/Android-15%2B-3DDC84?logo=android&logoColor=white) [![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE) ![Telemetry-free](https://img.shields.io/badge/telemetry-none-brightgreen) ![Google-free](https://img.shields.io/badge/Google-free-brightgreen) [![Sponsor](https://img.shields.io/badge/sponsor-GitHub-ea4aaa?logo=githubsponsors&logoColor=white)](https://github.com/sponsors/VoidedKN0X)

FluxCtrl reads and writes your [Fluxer](https://fluxer.com) chats, communities, channels and threads in a small native app, and makes voice and video calls: no web view around Fluxer's web app, no Electron, no Google services. It works with fluxer.com and with self-hosted Fluxer servers. Notifications follow your own notification settings on the server and come from FluxCtrl's own connection, so they also work on de-Googled phones.

Part of the [Ctrl series](#the-ctrl-series) by VKNXWorks. It's the Android version of [FluxCtrl for Linux phones](https://github.com/VoidedKN0X/FluxCtrl-Linux), with the same features where Android allows.

FluxCtrl is an independent client written from Fluxer's public API documentation. It contains no code from Fluxer, whose server and apps are free software by their own authors under the AGPL-3.0. FluxCtrl is not made or endorsed by Fluxer; "Fluxer" is used only to say what it connects to.

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/VoidedKN0X/FluxCtrl"><img src=".github/assets/badge_obtainium.png" alt="Get it on Obtainium" height="80"></a> <a href="https://voidedkn0x.github.io/CtrlF-Droid/"><img src=".github/assets/badge_ctrlf-droid.png" alt="Get it from our F-Droid repo" height="80"></a>

## Screenshots

<p>
<img src=".github/assets/screenshots/1-chats.png" width="200" alt="Chats">
<img src=".github/assets/screenshots/2-channel.png" width="200" alt="Channel">
<img src=".github/assets/screenshots/3-direct-message.png" width="200" alt="Direct message">
<img src=".github/assets/screenshots/4-direct-message-light.png" width="200" alt="Direct message light">
</p>

## Features

- **Signing in** on fluxer.com or any self-hosted Fluxer (the server is discovered from its `/.well-known/fluxer`, so its addresses, sign-in style, limits and voice support are its own): email or username and password; Fluxer's proof-of-work check is solved on the phone by itself (no puzzle to click); a second factor with an authenticator or backup code; approving a sign-in from a new place by email (FluxCtrl waits and continues by itself, with "send again"); creating an account (with the server's terms and your date of birth); a password reset email
- **Chats:** direct messages and groups, newest first, pinned ones on top, with the latest message, "typing…", unread marks and mention counts; mark read, pin to the top, notification settings (mute for 15 minutes to "until I turn it back on"), close or leave. **Friends** with requests to accept or decline, waiting requests, blocked people and adding friends by username; new direct messages and new groups, adding people to a group; your personal notes
- **Communities** in your own order (folders), with unread dots and mention counts; channels by category (open and close), text, announcement, voice channels with who's in them, forums, link channels and active threads; joining by invite link, creating invite links, mark all as read, leave; member lists from the Gateway (hoisted roles, online, offline, more as you scroll), role colours
- **Messages** with Fluxer's markdown (bold, italics, underline, strike, code, quotes, headings, small text, lists, spoilers, masked links), mentions of people, roles and channels (tap to open), @everyone/@here, custom emoji (big when alone), timestamps, replies with the original above (tap to jump), forwarded messages, pictures (full screen with pinch and double-tap zoom), videos and audio, files to save, link previews and rich embeds, stickers, polls with voting, reactions (tap to add or remove, long-press to see who, emoji picker with recent ones first and your communities' custom emoji), threads started from a message, system messages, day separators and a "NEW" line at the first unread message, older messages as you scroll up. Long-press a message for quick reactions, reply (mention the author or not), edit, copy text, copy link, pin, start a thread, mark unread, save and delete
- **Writing:** files (several, optionally as spoilers), replies and edits, the emoji picker, `:shortcodes:` turned into emoji, suggestions for @people, @roles, @everyone, #channels and :emoji:, typing indicators (can be turned off), Enter sends (optional); a message shows at once and is confirmed by the server, one that didn't go can be retried
- **Per channel:** pinned messages, search (in the channel, the community or everywhere, with filters for pictures, files and links), threads (active and archived, start, leave), forum posts, member lists, notification settings
- **People:** profiles with picture, names, status and custom status, pronouns, bio, roles in the community, member since, communities and friends you share, your private note, and Message, Call, Add friend / Accept / Cancel / Remove, Block / Unblock
- **Inbox:** where you were mentioned, and your saved messages
- **Calls:** voice and video in direct messages, groups and voice channels, through the server's LiveKit call service, in the same call screen as FluxCtrl for Linux (LiveKit's own JavaScript client): everyone's camera or initials, who's speaking, microphone, camera (front and back), speaker and leave. Calls in direct messages ring the others; incoming calls ring with your ringtone, with **Answer** and **Decline**. A call keeps going in the background (a notification brings you back). A call in Fluxer's peer-to-peer mode is moved to LiveKit when you join. Call encryption (`e2ee_key`) is passed to LiveKit's end-to-end encryption
- **Notifications** in the Ctrl style: one per channel (new messages add lines), with **Mark as read** and **Reply** (typed in the notification; not while the app lock is on), following your notification settings on the server: per community (all messages, only mentions or nothing, mutes, ignoring @everyone and role mentions, push), per channel and conversation, and for all direct messages. Reading a channel here or elsewhere takes its notification away
- **Run in the background** (on by default), as on Linux in one of two ways:
  - **Stay connected** (the default): FluxCtrl keeps its Gateway connection while you're away, also after a restart, so notifications and calls arrive without Google. Started without a window it identifies without typing and presence traffic; its only regular wake-up is the Gateway's heartbeat (about every 41 seconds) and no wake lock is held.
  - **Push through UnifiedPush** (FluxCtrl for Linux's push through ntfy): Fluxer's own push (Web Push, encrypted for this phone) through a UnifiedPush distributor app such as [ntfy](https://ntfy.sh/docs/subscribe/phone/); FluxCtrl then doesn't run in the background at all. It makes its own key pair, registers the distributor's address with your server and opens each push itself; your server decides what is pushed (your notification settings there), and its "clear" pushes take away notifications you read elsewhere. Needs a server with push and a distributor that the server can reach.

  Off: the connection closes a minute after you leave FluxCtrl
- **Your account:** status (online, idle, do not disturb, invisible), custom status (with an emoji and when it clears), friends, your profile on the website, sign out (ends the session on the server)
- **Settings backup:** save and restore FluxCtrl's settings as a file, in the same format as FluxCtrl for Linux, both ways (never your sign-in, PIN or messages; privacy settings only get stricter)
- **App lock** with its own PIN and optional fingerprint unlock (notification text is hidden while it's locked), and **Hide in screenshots** / **Hide in recent apps**
- Long-press the icon for **Chats**, **Communities** and **Inbox**
- **English, Dutch, French and German**, following your phone's language
- **Ctrl look**, shared by every Ctrl app: dark and light, following your phone's dark theme setting, one accent colour per app (FluxCtrl's is green, or your wallpaper's), your phone's own fonts; landscape, tablet and foldable layouts
- **Short vibrations** when you switch tabs, flip a switch or type your PIN; a firmer one when you hold a row in a list and after a wrong PIN. They are Android's own touch feedback, which has its setting in Android

## Requirements

- Android 15 or newer, on a 64-bit ARM phone (nearly every phone from the last several years)
- A Fluxer account, on fluxer.com or a self-hosted Fluxer server
- **Google-free and de-Googled:** no Google Play services, Firebase or other Google libraries. Notifications and calls don't need Google either. Calls use Android's own WebView (its WebRTC); any up-to-date WebView works, also on de-Googled phones

## Install

1. Open the [latest release](https://github.com/VoidedKN0X/FluxCtrl/releases/latest) on your phone, scroll down to **Assets** and tap the file that ends in `.apk` (for example `FluxCtrl-v0.1.0.apk`). The "Source code" zip and tar.gz files are not the app; you don't need them.
2. Open it on your phone. Android may ask you to allow installing apps from your browser or file manager.
3. Updates install over the old version. You stay signed in and your settings are kept.

**Automatic updates:** on your phone, tap one of the buttons above.

- **Obtainium:** install [Obtainium](https://github.com/ImranR98/Obtainium) first. The button adds FluxCtrl and installs every new release for you.
- **F-Droid:** adds the [CtrlF-Droid repo](https://voidedkn0x.github.io/CtrlF-Droid/) to F-Droid, Droid-ify or Neo Store, with every Ctrl app and automatic updates.

If the Obtainium button doesn't open the app, add `https://github.com/VoidedKN0X/FluxCtrl` in Obtainium by hand.

## Is it safe to install?

- **Open source.** All of FluxCtrl's code is in this repo, under the GPL-3.0 licence. Anyone can read it.
- **Built by GitHub, not on a personal computer.** Every release on the Releases page is built by [the build workflow](.github/workflows/build.yml) on GitHub Actions, straight from the code in this repo. Each build also runs the unit tests and checks that the app has no Google libraries. The signing key is kept away from the build: one job builds the APK without any secrets, and a separate job that runs no code from this repo signs it and checks the signature against the fingerprint below.
- **Always signed with the same key.** Android refuses to install an update signed with a different key over FluxCtrl, and the CtrlF-Droid repo only accepts APKs signed with this key. The SHA-256 fingerprint of FluxCtrl's signing certificate is:

  ```
  B6:15:85:A8:17:41:75:5D:9D:76:F6:EC:40:0E:39:C3:EA:E6:91:4F:52:00:E9:42:F9:6A:CF:BD:69:13:A3:04
  ```

  Advanced users can check it with [AppVerifier](https://github.com/soupslurpr/AppVerifier).

**Check a download.** Every release is built and published by GitHub Actions, never on a personal computer:

- The release notes end with the APK's **SHA-256** checksum. Compare it with `sha256sum FluxCtrl-vX.Y.Z.apk` (or `Get-FileHash` on Windows).
- Each release APK has a signed **build provenance attestation**. With the [GitHub CLI](https://cli.github.com/), `gh attestation verify FluxCtrl-vX.Y.Z.apk -R VoidedKN0X/FluxCtrl` proves it was built by this repo's workflow from the tagged commit.
- The signing-certificate fingerprint above stays the same for every release.

**Permissions.** FluxCtrl asks for only these:

| Permission | What FluxCtrl uses it for |
| --- | --- |
| Full network access | Talking to your Fluxer server (its API, Gateway and media addresses) and, during a call, its LiveKit call server. Nothing else: no analytics, no other servers. |
| View network connections | Reconnecting at once when the phone gets a network back, and "Load pictures: not on mobile data". |
| Show notifications | Notifications for the messages your notification settings say should notify, and ringing calls. Asked for after you sign in. |
| Run foreground service (special use) | **Run in the background, Stay connected:** without Google's push, FluxCtrl keeps its own connection open while you're away; Android only allows that from a foreground service, whose quiet notification shows while it runs. With push through UnifiedPush, or Run in the background off: no service at all. |
| Run at startup | After a restart (or an update), the background connection comes back while Run in the background is on. |
| Record audio | Your microphone in calls. Asked for when your first call starts; never used outside a call. |
| Take pictures and videos | Your camera in calls, when you turn it on. Asked for then; never used otherwise. |
| Run foreground service (microphone) | A call keeps your microphone while the call screen isn't in front or the screen is off. Only during a call. |
| Change your audio settings | Calls play through the loudspeaker in the phone's communication mode (echo cancellation), as on the Linux phone. |
| Use biometric hardware | Optional fingerprint unlock for the app lock. |
| Hide other apps' floating windows | While the lock or PIN screen, the sign-in screens or a destructive confirmation is showing, other apps' floating windows are hidden over it, so nothing can cover or imitate it. No prompt. |
| App-internal broadcasts (`com.vknxworks.fluxctrl.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`) | Added by AndroidX so that only FluxCtrl itself can send to its own internal receivers. It isn't something you grant and gives no access to anything. |

No location, contacts or storage permission. Files you send come from Android's file picker; files you save go where you choose.

See [Privacy](#privacy) for what happens to your data.

## Getting started

- **Sign in:** type your server's address (`fluxer.com`, or the address you open your own Fluxer at), tap **Continue**, then sign in with your email (or username) and password. Allow notifications when Android asks.
- **Chats:** your direct messages and groups; the people button opens Friends, the pencil starts a new conversation. Long-press a chat for Mark as read, Pin to the top and its notification settings.
- **Communities:** tap one for its channels; the plus joins one with an invite link. Long-press for Mark all as read, notifications, an invite link and Leave.
- **Chat:** long-press a message for reactions, Reply, Edit, Copy, Pin, Start a thread, Mark unread, Save and Delete. Tap the channel name at the top for its topic, call, pins, search, threads, invite and notification settings. Type `@`, `#` or `:` for suggestions.
- **Calls:** the phone button at the top of a direct message or group, or **Join voice** on a voice channel. Android asks for the microphone when your first call starts, and for the camera when you turn it on.
- **Inbox:** messages that mention you, and the ones you saved.

Your status, Friends, Settings, Sign out and About are behind your picture at the top right of every tab.

## App lock

Turn it on under **Settings > Privacy and security > App lock** (tap your picture at the top right, then **Settings**). It's off until you turn it on.

- **Its own app PIN** of at least 6 digits, separate from your phone's screen lock. Very obvious PINs such as 111111 or 123456 are refused.
- **Unlock with fingerprint** (optional) only accepts strong biometrics, checked by the phone's secure hardware. The PIN is still needed after the phone restarts and at least every 72 hours.
- **The PIN is never stored.** It's stretched with 600,000 rounds of PBKDF2 and mixed with a key held in the phone's secure hardware.
- **Wrong PINs:** after 5 tries you wait 30 seconds, doubling up to 15 minutes. Restarting the app or the phone, or changing the clock, doesn't skip the wait.
- **Lock again:** as soon as you leave the app (the default), after 1, 5 or 15 minutes or 1 hour away, or only when the app restarts.
- **While it's locked**, notifications only say "New message" or "New mention", without who or what, and have no Reply.
- **Forgot your PIN?** It can't be recovered. The lock screen offers to turn the lock off and sign you out on this phone (as FluxCtrl for Linux does). If your phone has a screen lock (PIN, pattern or password), it asks for that first, so someone who picks up your unlocked phone can't reset FluxCtrl's lock and get in.

**Hide in screenshots** and **Hide in recent apps** (both off by default): the first keeps FluxCtrl out of screenshots and screen recordings, the second shows a blank card in the recent-apps view while screenshots still work. With the app lock on, the recent-apps view always shows a blank card.

## Privacy

**Telemetry-free.** FluxCtrl has no analytics, crash reporting, usage stats or tracking of any kind, and talks to nobody but your Fluxer server (and its call server during a call). Every build checks that the app has no Google libraries.

- **Connections** are HTTPS/WSS only, checked against the phone's certificate authorities and the ones you installed yourself under Android's Settings > Security > Encryption & credentials (for a self-hosted server with its own certificate authority, as other Ctrl apps for self-hosted servers allow). Only install a certificate authority you trust.
- **Your password** goes only to the server you sign in to, over HTTPS. FluxCtrl keeps the server's address and the session token it hands out, sealed on the phone (AES-256-GCM, with a key protected by the phone's secure hardware). Signing out ends that session on the server.
- **Nothing else about your account is stored**: communities, messages and settings come from the server each time and live in memory only (messages of channels you're not looking at are dropped when you leave the app). Pictures are cached on the phone and deleted when you sign out.
- **Calls** run in a web view that shows only the call page bundled with the app; it can reach nothing but the LiveKit server of the call, never navigates anywhere and keeps no cookies or storage.
- FluxCtrl is left out of Android's cloud backup and its phone-to-phone transfer.
- The Support, Report a bug, Source code and Licence links on the You page, and links in messages, open in your browser only when you tap them.

## Security

Found a security problem? Please don't open a public issue: [report it privately](https://github.com/VoidedKN0X/FluxCtrl/security/advisories/new). [SECURITY.md](SECURITY.md) says what counts, which versions get fixes and how releases are built and protected.

## What FluxCtrl can't do on Android

- **Push** comes through a UnifiedPush distributor you install (such as ntfy), not Google's. FluxCtrl speaks the UnifiedPush protocol itself instead of using its connector library, whose current versions need a Google library (Tink). With **Stay connected**, Android may hold the connection back in deep sleep, so a notification can arrive a little late; a dropped connection resumes when the phone wakes or the network comes back.
- **Passkeys and single sign-on:** FluxCtrl signs in with a password (and an authenticator or backup code). Accounts that only have a passkey or single sign-on need a password or an authenticator app set on the website first.
- **Profile pictures, banners and account security** are edited on the website (the You page links there).
- **Peer-to-peer and stage calls:** Fluxer's peer-to-peer calls are moved to LiveKit when you join (channels that are peer-to-peer only can't be joined), stage channels are hidden (as Fluxer advises for clients without them), and screen sharing isn't offered. The camera pauses while the call screen isn't in front (Android doesn't let apps use the camera in the background); the microphone keeps going.
- **Theme choice:** FluxCtrl follows your phone's dark theme like every Ctrl app on Android; FluxCtrl for Linux's Light, Dark and Pure black setting is kept in settings backups but not offered here.
- **Fluxer links from other apps** open in your browser: Android only lets a website's own app claim its links. Links to your server's channels and invites inside FluxCtrl open in FluxCtrl.
- **Lottie stickers** (animated vector stickers) show as their name.

## How FluxCtrl is made

FluxCtrl is a one-person project by VoidedKN0X (VKNXWorks). Much of the code is written with the help of AI (Claude, by Anthropic). I decide what the app does, review the changes and use the app myself. Every change is listed in the [changelog](CHANGELOG.md), and you can read every line of code here.

## Build from source

You need [Android Studio](https://developer.android.com/studio), or JDK 17 and the Android SDK.

1. Clone the repo:
   ```bash
   git clone https://github.com/VoidedKN0X/FluxCtrl.git
   cd FluxCtrl
   ```
2. Build the app and run the unit tests:
   ```bash
   ./gradlew assembleDebug testDebugUnitTest
   ```
   On Windows, use `gradlew.bat assembleDebug`.
3. The APK is in `app/build/outputs/apk/debug/`. Copy it to your phone and install it.

Or open the folder in Android Studio and press **Run** with your phone connected.

**Trying it without an account:** `tools/fluxmock.py` is a stand-in for a Fluxer server with made-up people, communities and messages (`python3 -I tools/fluxmock.py 18480`, on `127.0.0.1` only). Debug builds (never release builds) may use plain HTTP to the emulator's host: sign in to `http://10.0.2.2:18480` as `tester` / `test-password` in the emulator, or `adb shell am start -n com.vknxworks.fluxctrl.debug/com.vknxworks.fluxctrl.MainActivity --es server http://10.0.2.2:18480 --es login tester --es password test-password`. `curl 'http://127.0.0.1:18480/mock/say?channel=3002&user=1003&text=hi'` makes someone write, `/mock/typing` type and `/mock/ring` call. For calls, run a local LiveKit dev server (`livekit-server --dev --bind 127.0.0.1 --node-ip 127.0.0.1`), start the mock with `LIVEKIT_URL=ws://127.0.0.1:7880`, `adb reverse tcp:7880 tcp:7880` and `adb reverse tcp:7881 tcp:7881`, and open `http://127.0.0.1:18480/mock/peer.html` in a browser (headless Chromium with `--use-fake-device-for-media-stream --use-fake-ui-for-media-stream`) as the other person in the call; `tools/cdp.mjs` reads the call page's state in a debug build. `tools/check-rapid-back.sh` is the Back regression check.

**Dependency verification.** Every library and build plugin download is checked against the sha256 checksums in `gradle/verification-metadata.xml`, and the build fails on any mismatch. When you change a dependency, a plugin or the Gradle version, run the **Dependency verification metadata** workflow (Actions tab, *Run workflow*), check the diff of the file it prints and commit it in the same push.

## Support the project

FluxCtrl is free and open source. If it's useful to you, you can support development on [GitHub Sponsors](https://github.com/sponsors/VoidedKN0X). In the app, tap your picture: **About** at the bottom of the You page has **Support FluxCtrl** and **Report a bug**, which opens the [issue tracker](https://github.com/VoidedKN0X/FluxCtrl/issues). Please report bugs and ideas with the [bug report and feature request forms](https://github.com/VoidedKN0X/FluxCtrl/issues/new/choose). Starring the repo helps too.

## The Ctrl series

Native apps for self-hosted services and everyday tools, all with the same design. Most of them exist for Android and for Linux phones (postmarketOS / Phosh). The Android apps install from their Releases page or the [CtrlF-Droid](https://github.com/VoidedKN0X/CtrlF-Droid) F-Droid repo, the Linux apps with apk from the [Ctrl apk repository](https://github.com/VoidedKN0X/ctrl-apk).

| App | What it's for | Android | Linux |
| --- | --- | --- | --- |
| AdCtrl | Control your AdGuard Home DNS server | [AdCtrl](https://github.com/VoidedKN0X/AdCtrl) | [AdCtrl-Linux](https://github.com/VoidedKN0X/AdCtrl-Linux) |
| ArrCtrl | Radarr, Sonarr, Prowlarr, Bazarr, qBittorrent, autobrr and Cleanuparr in one app | [ArrCtrl](https://github.com/VoidedKN0X/ArrCtrl) | [ArrCtrl-Linux](https://github.com/VoidedKN0X/ArrCtrl-Linux) |
| AskCtrl | Chat with Claude, OpenAI and your own AI servers, with your own keys | [AskCtrl](https://github.com/VoidedKN0X/AskCtrl) | [AskCtrl-Linux](https://github.com/VoidedKN0X/AskCtrl-Linux) |
| AuthCtrl | Offline two-factor authenticator with an encrypted vault | [AuthCtrl](https://github.com/VoidedKN0X/AuthCtrl) | [AuthCtrl-Linux](https://github.com/VoidedKN0X/AuthCtrl-Linux) |
| BeamCtrl | TV remote for phones with an IR blaster | [BeamCtrl](https://github.com/VoidedKN0X/BeamCtrl) | – |
| BinCtrl | Waste collection calendar for Belgium, with reminders | [BinCtrl](https://github.com/VoidedKN0X/BinCtrl) | [BinCtrl-Linux](https://github.com/VoidedKN0X/BinCtrl-Linux) |
| CallCtrl | Phone app: dialer, call history and in-call screen | [CallCtrl](https://github.com/VoidedKN0X/CallCtrl) | – |
| CameraCtrl | Private camera with RAW (DNG) on every lens | [CameraCtrl](https://github.com/VoidedKN0X/CameraCtrl) | [CameraCtrl-Linux](https://github.com/VoidedKN0X/CameraCtrl-Linux) |
| ChatCtrl | Matrix chat client for matrix.org and self-hosted Synapse | [ChatCtrl](https://github.com/VoidedKN0X/ChatCtrl) | [ChatCtrl-Linux](https://github.com/VoidedKN0X/ChatCtrl-Linux) |
| ClockCtrl | Alarms, timers, stopwatch and world clock | [ClockCtrl](https://github.com/VoidedKN0X/ClockCtrl) | [ClockCtrl-Linux](https://github.com/VoidedKN0X/ClockCtrl-Linux) |
| ContactCtrl | Contacts: browse, edit, import and export | [ContactCtrl](https://github.com/VoidedKN0X/ContactCtrl) | – |
| CordCtrl | Unofficial, native Discord client | [CordCtrl](https://github.com/VoidedKN0X/CordCtrl) | [CordCtrl-Linux](https://github.com/VoidedKN0X/CordCtrl-Linux) |
| CraftyCtrl | Manage Minecraft servers on Crafty Controller | [CraftyCtrl](https://github.com/VoidedKN0X/CraftyCtrl) | [CraftyCtrl-Linux](https://github.com/VoidedKN0X/CraftyCtrl-Linux) |
| DateCtrl | Calendar for the calendars on your phone and your accounts | [DateCtrl](https://github.com/VoidedKN0X/DateCtrl) | [DateCtrl-Linux](https://github.com/VoidedKN0X/DateCtrl-Linux) |
| DiagCtrl | Offline phone tests and reports | [DiagCtrl](https://github.com/VoidedKN0X/DiagCtrl) | – |
| DocCtrl | Private, offline viewer for PDFs, e-books and comics | [DocCtrl](https://github.com/VoidedKN0X/DocCtrl) | [DocCtrl-Linux](https://github.com/VoidedKN0X/DocCtrl-Linux) |
| FilesCtrl | File manager with NFS, SMB, SFTP, FTP and WebDAV | [FilesCtrl](https://github.com/VoidedKN0X/FilesCtrl) | [FilesCtrl-Linux](https://github.com/VoidedKN0X/FilesCtrl-Linux) |
| **FluxCtrl** (this app) | Native Fluxer chat client with voice and video calls | [FluxCtrl](https://github.com/VoidedKN0X/FluxCtrl) | [FluxCtrl-Linux](https://github.com/VoidedKN0X/FluxCtrl-Linux) |
| FrigateCtrl | Watch and review your Frigate NVR cameras | [FrigateCtrl](https://github.com/VoidedKN0X/FrigateCtrl) | [FrigateCtrl-Linux](https://github.com/VoidedKN0X/FrigateCtrl-Linux) |
| GalleryCtrl | Private, offline gallery with an encrypted vault | [GalleryCtrl](https://github.com/VoidedKN0X/GalleryCtrl) | [GalleryCtrl-Linux](https://github.com/VoidedKN0X/GalleryCtrl-Linux) |
| HomeCtrl | Native app for your Home Assistant | [HomeCtrl](https://github.com/VoidedKN0X/HomeCtrl) | [HomeCtrl-Linux](https://github.com/VoidedKN0X/HomeCtrl-Linux) |
| ImmichCtrl | Photos and backup for your Immich server | [ImmichCtrl](https://github.com/VoidedKN0X/ImmichCtrl) | [ImmichCtrl-Linux](https://github.com/VoidedKN0X/ImmichCtrl-Linux) |
| JellyCtrl | Movies, shows, music and Live TV from Jellyfin | [JellyCtrl](https://github.com/VoidedKN0X/JellyCtrl) | [JellyCtrl-Linux](https://github.com/VoidedKN0X/JellyCtrl-Linux) |
| LijnCtrl | Live De Lijn bus and tram departures | [LijnCtrl](https://github.com/VoidedKN0X/LijnCtrl) | [LijnCtrl-Linux](https://github.com/VoidedKN0X/LijnCtrl-Linux) |
| LinkCtrl | Connect your phone and computer (KDE Connect) | [LinkCtrl](https://github.com/VoidedKN0X/LinkCtrl) | [LinkCtrl-Linux](https://github.com/VoidedKN0X/LinkCtrl-Linux) |
| LumenCtrl | Private, offline photo and video editor | [LumenCtrl](https://github.com/VoidedKN0X/LumenCtrl) | [LumenCtrl-Linux](https://github.com/VoidedKN0X/LumenCtrl-Linux) |
| MailCtrl | Email for Gmail and Proton Mail | [MailCtrl](https://github.com/VoidedKN0X/MailCtrl) | [MailCtrl-Linux](https://github.com/VoidedKN0X/MailCtrl-Linux) |
| MapsCtrl | Private, offline maps and navigation | [MapsCtrl](https://github.com/VoidedKN0X/MapsCtrl) | [MapsCtrl-Linux](https://github.com/VoidedKN0X/MapsCtrl-Linux) |
| MemoCtrl | Notes on your Memos server | [MemoCtrl](https://github.com/VoidedKN0X/MemoCtrl) | [MemoCtrl-Linux](https://github.com/VoidedKN0X/MemoCtrl-Linux) |
| NaviCtrl | Music player for Navidrome servers | [NaviCtrl](https://github.com/VoidedKN0X/NaviCtrl) | [NaviCtrl-Linux](https://github.com/VoidedKN0X/NaviCtrl-Linux) |
| NtfyCtrl | Shared ntfy push service for the Ctrl apps, with topics and history | – | [NtfyCtrl-Linux](https://github.com/VoidedKN0X/NtfyCtrl-Linux) |
| PaperCtrl | Scan and browse documents on Paperless-ngx | [PaperCtrl](https://github.com/VoidedKN0X/PaperCtrl) | [PaperCtrl-Linux](https://github.com/VoidedKN0X/PaperCtrl-Linux) |
| PrintCtrl | Bambu Lab printers through Bambuddy, and Spoolman spools | [PrintCtrl](https://github.com/VoidedKN0X/PrintCtrl) | [PrintCtrl-Linux](https://github.com/VoidedKN0X/PrintCtrl-Linux) |
| ProxCtrl | Manage your Proxmox VE server | [ProxCtrl](https://github.com/VoidedKN0X/ProxCtrl) | [ProxCtrl-Linux](https://github.com/VoidedKN0X/ProxCtrl-Linux) |
| RecorderCtrl | Private, offline voice recorder | [RecorderCtrl](https://github.com/VoidedKN0X/RecorderCtrl) | [RecorderCtrl-Linux](https://github.com/VoidedKN0X/RecorderCtrl-Linux) |
| ReelCtrl | Video and music player for the files on your phone and network streams | [ReelCtrl](https://github.com/VoidedKN0X/ReelCtrl) | [ReelCtrl-Linux](https://github.com/VoidedKN0X/ReelCtrl-Linux) |
| RideCtrl | Offline maintenance, fuel and mod log for your vehicles | [RideCtrl](https://github.com/VoidedKN0X/RideCtrl) | [RideCtrl-Linux](https://github.com/VoidedKN0X/RideCtrl-Linux) |
| SeerrCtrl | Request movies and shows on Seerr / Jellyseerr | [SeerrCtrl](https://github.com/VoidedKN0X/SeerrCtrl) | [SeerrCtrl-Linux](https://github.com/VoidedKN0X/SeerrCtrl-Linux) |
| SendCtrl | Send files and text to nearby devices with LocalSend | [SendCtrl](https://github.com/VoidedKN0X/SendCtrl) | [SendCtrl-Linux](https://github.com/VoidedKN0X/SendCtrl-Linux) |
| ShutterCtrl | Remote control and photo transfer for Canon cameras | [ShutterCtrl](https://github.com/VoidedKN0X/ShutterCtrl) | – |
| SkyCtrl | Weather, air quality, pollen and warnings for your places | [SkyCtrl](https://github.com/VoidedKN0X/SkyCtrl) | [SkyCtrl-Linux](https://github.com/VoidedKN0X/SkyCtrl-Linux) |
| SoundCtrl | JBL headphones and speakers, without the account | [SoundCtrl](https://github.com/VoidedKN0X/SoundCtrl) | – |
| SumCtrl | Offline calculator, unit converter and work tools | [SumCtrl](https://github.com/VoidedKN0X/SumCtrl) | [SumCtrl-Linux](https://github.com/VoidedKN0X/SumCtrl-Linux) |
| SynapseCtrl | Administer your Matrix Synapse server | [SynapseCtrl](https://github.com/VoidedKN0X/SynapseCtrl) | [SynapseCtrl-Linux](https://github.com/VoidedKN0X/SynapseCtrl-Linux) |
| TalkCtrl | Cardo intercom settings, radio and updates | [TalkCtrl](https://github.com/VoidedKN0X/TalkCtrl) | – |
| TapoCtrl | Tapo plugs, bulbs and cameras on your home network | [TapoCtrl](https://github.com/VoidedKN0X/TapoCtrl) | [TapoCtrl-Linux](https://github.com/VoidedKN0X/TapoCtrl-Linux) |
| TextCtrl | Private SMS and MMS messaging | [TextCtrl](https://github.com/VoidedKN0X/TextCtrl) | – |
| TrueCtrl | Monitor and manage your TrueNAS server | [TrueCtrl](https://github.com/VoidedKN0X/TrueCtrl) | [TrueCtrl-Linux](https://github.com/VoidedKN0X/TrueCtrl-Linux) |
| TubeCtrl | YouTube without ads, with SponsorBlock, Return YouTube Dislike and DeArrow | [TubeCtrl](https://github.com/VoidedKN0X/TubeCtrl) | [TubeCtrl-Linux](https://github.com/VoidedKN0X/TubeCtrl-Linux) |
| VaultCtrl | Bitwarden and Vaultwarden password manager | [VaultCtrl](https://github.com/VoidedKN0X/VaultCtrl) | [VaultCtrl-Linux](https://github.com/VoidedKN0X/VaultCtrl-Linux) |
| WakeCtrl | Keep the screen awake, per app or while charging | [WakeCtrl](https://github.com/VoidedKN0X/WakeCtrl) | – |
| WrtCtrl | Manage your OpenWrt router | [WrtCtrl](https://github.com/VoidedKN0X/WrtCtrl) | [WrtCtrl-Linux](https://github.com/VoidedKN0X/WrtCtrl-Linux) |

## License


FluxCtrl is licensed under the [GNU General Public License v3.0](LICENSE). © VKNXWorks

FluxCtrl uses your phone's own fonts; nothing is downloaded. The call screen bundles LiveKit's JavaScript client ([livekit-client](https://github.com/livekit/client-sdk-js), Apache-2.0, `app/src/main/assets/call/LICENSE.livekit-client`). The emoji names come from GitHub's [gemoji](https://github.com/github/gemoji) list (MIT licence). Fluxer is AGPL-3.0 software by its own authors; FluxCtrl only talks to it over its documented API.
