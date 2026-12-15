# FluxCtrl

Native client for Fluxer (the free and open chat platform; fluxer.com and self-hosted servers) in the VKNXWorks Ctrl series, with voice and video calls. The Android port of FluxCtrl-Linux (Rust/GTK, `~/FluxCtrl-Linux` on the dev PC): same approach (Fluxer's documented HTTP API and Gateway, ALTCHA solved on the phone, calls through LiveKit's own JavaScript client), same features, strings and settings file format where Android allows. Kotlin, Jetpack Compose, Material 3, manual DI (`AppContainer`), DataStore for settings, OkHttp for HTTP and WebSockets. Template: DocCtrl; the chat UI and store structure come from CordCtrl's Android port.

## Layout

- `data/flux/` is pure Kotlin (no Android imports), tested on the JVM; ports of FluxCtrl-Linux's `src/api/` and `src/store.rs`:
  - `Model.kt` (lenient kotlinx.serialization models, snake_case, IDs as strings or numbers), `Json.kt`, `Snowflake.kt`, `UserSettings.kt` (status, custom status, folders from `user_settings`).
  - `Markdown.kt`, `Store.kt` (everything the Gateway says, read states, FluxCtrl for Linux's notification rules, permissions via `Perms.kt`; Fluxer's channel overrides arrive as a map), `EmojiTable.kt` (`assets/emoji.tsv`, gemoji).
  - `Instance.kt` (`/.well-known/fluxer`), `Altcha.kt` (ALTCHA v2 PBKDF2 proof of work, multi-threaded), `Rest.kt` + `Api.kt` (`{api}/v1`, headers, ALTCHA retry, 429 waits, multipart uploads, sign-in calls), `Gateway.kt` (JSON, heartbeats, resume within 55 s, ops 3/4/8/14, opcode 12 errors, background identify without typing/presence).
- `data/Session.kt` (session.rs: the signed-in session, applied on the main thread; `rev` drives Compose), `data/Calls.kt` (call.rs: voice state, LiveKit grant, peer-to-peer move, page events), `data/Account.kt` (server + token sealed with the data key), `data/Images.kt`, `data/settings/`.
- `call/`: `CallActivity` (WebView serving `assets/call/` from https://appassets.androidplatform.net with a CSP limited to the grant's LiveKit host; `call.js`/`call.css` are FluxCtrl-Linux's `data/call/` unchanged, `android.js` maps `window.webkit.messageHandlers.flux` to the `fluxAndroid` bridge), `CallService` (microphone FGS, only during a call).
- `data/Push.kt` + `data/flux/WebPush.kt`: push through UnifiedPush (Linux's push through ntfy), the AND_2 protocol spoken directly (the connector library pulls Google's Tink), RFC 8291 decryption with the platform's crypto; `notify/PushReceiver` (exported, token-checked).
- `notify/`: `Notifier` (channels: mentions+DMs high, messages, calls with ringtone, ongoing call, service), `BackgroundService` (specialUse FGS, only while Run in the background + notifications + signed in), `BootReceiver`, `ActionReceiver` (Mark as read, Reply, Decline).
- `ui/`: `home/` (Chats, Communities, Inbox tabs), `screens/` (community, forum/threads, members, pins, search, friends/people, profile, notification settings, viewer), `chat/` (ChatScreen, MessageItem, RichText, Composer, Actions), `signin/` (server, sign-in, second factor, email approval, register), `settings/`.

## Hard rules

- Never log in with a real account or contact real users while developing. Use `tools/fluxmock.py` (made-up data, 127.0.0.1 only; emulator: `http://10.0.2.2:<port>`, `tester` / `test-password`). Debug builds only allow cleartext to 10.0.2.2/127.0.0.1 (`src/debug/res/xml/network_security_config.xml`) and have the `--es server/login/password` sign-in hook; release builds have neither.
- Trust anchors: system and user CAs (`res/xml/network_security_config.xml`), HTTPS only in release.
- Back from a pushed screen goes through `Navigator.back()`, which never pops the root or during a transition (rapid Back once left a blank tab; `tools/check-rapid-back.sh`).
- Background work only with "Run in the background" on (and notifications, and signed in); no wake locks; without it the Gateway closes a minute after the app leaves the screen. The call service runs only during a call.
- Microphone and camera are requested only when a call starts (camera only when turned on in the call). The call page may reach nothing but the grant's LiveKit server.
- **Google-free**, telemetry-free. arm64-v8a only (`-Pctrl.emulatorAbi=x86_64` for local emulator tests only).
- Every user-facing string in `strings.xml` in en/nl/fr/de. New strings: add them to `~/ctrl-android-tools/fluxctrl-strings.py` and run `android-strings.py` (translations from FluxCtrl-Linux's `data/i18n`). Singular/plural pairs are `_one`/`_other` picked by `Context.pl`.
- `GroupRow`'s last parameter is `trailing`: always pass `onClick = { … }` by name.
- Settings open only from the profile picture. The settings backup (`{"app":"FluxCtrl","format":1,"settings":{…},"server":…}`) stays compatible with FluxCtrl-Linux both ways.

## Tests

`./gradlew testDebugUnitTest`: JUnit 4 tests for `data/` (Linux vectors for ALTCHA, origins, emoji names and markdown; store and notification rules with Fluxer's Ready shape, member list ops, permissions, Gateway payloads; HTTP discovery, headers, 429, ALTCHA retry, validation errors, multipart and 401 against a local `HttpServer`; settings backups both ways with a Linux file).

## Build, signing, releasing, changelog

As DocCtrl: AGP 9.5.1, Gradle 9.9.2, Kotlin 2.4.21, Compose BOM 2026.09.00, compileSdk 37, minSdk 35, targetSdk 36; OkHttp 4.12.0; dependency verification in `gradle/verification-metadata.xml`; `build.yml` with an unsigned build job and a separate sign job checking `EXPECTED_CERT_SHA256` (must match README.md and SECURITY.md); a release only when `versionName` is bumped, with a CHANGELOG section for it.
