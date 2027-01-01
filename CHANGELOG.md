# Changelog

What changed in each FluxCtrl release. Every release on the [Releases page](https://github.com/VoidedKN0X/FluxCtrl/releases) also lists the exact changes in that build.

To publish a new version: bump `versionCode` and `versionName` in `app/build.gradle.kts`, add a section here, and push to `main`. Pushes without a version bump only build; they don't make a release.

## v0.1.10 (2027-01-01)

Checked before this release was published, with a made-up Fluxer server, with builds shrunk like the released one that could reach only that server, and without a crash. **On a Samsung Galaxy S9:** updated from 0.1.9 with the app lock on, where a wrong PIN was refused and the right one opened the app. **On an Android emulator:** the tallest panel in six text sizes on its side and in three upright: opened, an entry tapped, scrolled to its last line and closed with Back; and a friend removed, after Cancel had kept them; and a message typed on its side in English at normal text size and in German at the largest, plain, as an answer with a file, and with the list of names open; and the same field upright after a turn on its side and back, also with three navigation buttons. Not tried: a real Fluxer server and a real fingerprint.

### Fixed
- **FluxCtrl asks before it removes a friend.** One tap was enough before, and only a new friend request brings a friend back.
- **With large text on a phone on its side, the message field stays in sight above the keyboard.** When you answered a message with a file attached, the lines above the field pushed it behind the keyboard. Those lines scroll now.
- **After you turn the phone on its side and back, the message field is where it belongs.** It slid down until the app was started again: the keyboard covered its lower part, and with three navigation buttons it lay behind them, where a tap on it left the app.
- **A panel that fills almost the whole screen reacts to taps.** In two of the Ctrl apps, such a panel took no tap and didn't close with Back, with the phone on its side or with large text. FluxCtrl has the same kind of panel; a narrow strip above it stays free now.

## v0.1.9 (2026-12-31)

Checked before this release was published, with a made-up Fluxer server, with builds shrunk like the released one that could reach only that server, and without a crash. **On a Samsung Galaxy S9:** updated from 0.1.8 with the app lock on, where the PIN opened the app and the sign-in was kept; a message sent; a chat on its side and at the largest text; and the app lock turned off and on again, with a restart after each. A word typed upright in English and with the phone on its side in English at the normal and in German at the largest text (a chat, the emoji, the search, a new message, a new post's title and message, your own status and its emoji; the server's address, the name, the password, the code and a new account's date of birth): it could be read above the keyboard, and the password's field stood above it. A status set for 4 hours kept its time after its text was changed and after a restart; "Today" ended at midnight. **On an Android emulator:** the same for adding a friend, joining a community, a note, starting a thread (English only) and adding people to a group. A note of 73 signs was sent whole, opened again whole, and emptied; an invite link of 66 signs was asked for whole. In 0.1.8 both were cut after 40 signs. In 0.1.8, on its side, the word stood behind the keyboard in the panel for a new message, and for the most part in the one for an emoji; in a chat in German at the largest text the field was only a strip and the word could not be read. Fifteen settings of FluxCtrl and four of a community's notifications were changed and were still so after a restart, and the status "Idle" too. **Not tried:** a real Fluxer account, calls, an emoji of a community in your own status, the fingerprint, and a real finger.

### Fixed
- **With large text and the phone on its side, what you type in a chat can be read.** The keyboard left the message field only a strip of its height. The chat's title makes room for it while the keyboard is open.
- **With the phone on its side, what you type to find people for a new message, or an emoji, can be read.** The panels were half open then, with the keyboard over their fields. They open to their full height now, and so do the panels for your own status and for a new post.
- **A note about someone keeps its full length when you change it, and it can be emptied.** It was cut to 40 signs at the first change, and "Save" was off while the field was empty. An invite link and a thread's name can be longer than 40 signs too.
- With the phone on its side, the title of a sign-in page makes room for the field you type in.
- **A status of your own that ends at a set time keeps that time when you change its text.** Before, saving it again made it stay for good. "Today" ends at midnight now, not 24 hours later, and an emoji of a community stays with it.

## v0.1.8 (2026-12-30)

Checked before this release was published, with test copies that can't use the internet and a made-up server on a computer, and without a crash of FluxCtrl. **On a Samsung Galaxy S9,** with copies shrunk like the released one: updated from 0.1.7 with the app lock on, where the PIN and the sign-in were kept; a message sent; the app lock turned off and on again, each with a restart; a chat at the largest text upright, and on its side at the largest and at the normal text. **On an Android emulator,** with copies that measure every page: German and French at the largest text upright, German on its side at the largest and at the normal text, with the menus, lists and questions open. Scrolling up in a chat while a new message comes in was tried there with 0.1.7 and 0.1.8, with a server that answers slowly. **Not tried:** a real Fluxer account, calls, and a real finger.

### Fixed
- **Scrolling up in a chat keeps loading older messages when a new one comes in meanwhile.** Before, the new message called that load off: what the server sent was thrown away, and nothing older appeared, also when you scrolled on.
- Switching between active and archived threads while they load no longer shows an error.
- **"Custom status" shows every choice for when it clears.** The last ones, such as "4 hours" and "Today", were squeezed into narrow strips at the edge, and with large text they had no room at all. The search page's chips for pictures, files and links wrap to the next line in the same way.
- **With large text or the phone on its side, menus at the bottom of the screen scroll to their last row,** such as a voice channel's and "Custom status".
- With large text, names of chats, channels and people, and settings, get more lines instead of ending in dots.

## v0.1.7 (2026-12-29)

Checked before this release was published, with a made-up Fluxer server; no real one was contacted. On a Samsung Galaxy S9 and on an Android emulator, each with a build like the released one except that it can only reach the made-up server. On the Galaxy S9: updated from 0.1.6 with the app lock on, the PIN and the sign-in were kept; the lock was turned off and on again; "Try again" while something else was being typed sent the message that hadn't gone and left the text you were typing; a refused change to a message came back into the field and could be saved then. On the emulator: "Try again" for a message with a reply and a file, and while another message was being changed (0.1.6 mixed them up); a message whose answer got lost was in the chat once; one that hadn't gone was still there after a new connection and after the background, and "Try again" then sent it once; a status, a custom status and "Mark unread" that the server refused were taken back; "Mark unread" at the newest message stayed (0.1.6: read again in the same second), also after FluxCtrl had been in the background, after the connection had dropped and when a new message came in; a file from a message saved to a new place was whole, and it replaced an earlier file of the same name whole after Android had ended FluxCtrl while the place was being chosen; with the server refusing the file or switched off meanwhile FluxCtrl left no empty file; the letters in the status bar with a sheet open while the phone changed from dark to light; the pages and the question for signing out upright and on its side, in normal and in the largest text, the question also in German, French and Dutch. **Not tried:** a real Fluxer server, a real finger, a phone with full storage, and on the Galaxy S9 everything named here for the emulator only.

### Fixed
- **"Try again" sends a message that didn't go exactly as it was,** with its files and its reply. Before, its text was put into the message field and sent together with what you were just typing there; while you were changing another message, that one was replaced by both; and the files and the reply were lost.
- **A change to a message that the server refuses is no longer lost.** Your text comes back into the field. When you are writing something else by then, it waits, FluxCtrl says so, and it comes back once that is sent or cancelled. This works as long as the chat stays open.
- A message that didn't go stays in the chat until you send it again or delete it, also when FluxCtrl was in the background or connected anew. It is gone when FluxCtrl is closed.
- **"Mark unread" works at the newest message of a chat.** It did nothing there: the chat closed, but it had marked itself read again at once. Now it stays unread until you open it again.
- When the server refuses a status, a custom status or "Mark unread", FluxCtrl takes it back and says why. Before, it looked as if it had been set.
- A short chat always opens at its newest message. Found by reading the code, after CordCtrl did it.
- A file from a message no longer stays behind empty when Android ended FluxCtrl while you chose the place and the server couldn't be reached afterwards. 0.1.6 said it was repaired, but that case was still missing.
- When a file can't be saved or a picture can't be loaded, the message is in plain words instead of "HTTP 404" or Android's own English text.
- With the phone on its side, a question uses more of the screen and scrolls as a whole, so that a long one can be read in large text. Buttons that don't fit beside each other stand under each other.
- When the phone changes between light and dark while a sheet is open, the letters in the status bar change with it.

## v0.1.6 (2026-12-27)

Checked before this release was published, with a made-up Fluxer server, never the real one. On a Samsung Galaxy S9 with a build like the released one: updated from 0.1.5 with the app lock on, where the PIN and the sign-in were kept and a wrong PIN was refused, with the background of every key still there; a message after 14 seconds without use, which went out once; a page in front of the server that answers "401", where FluxCtrl stayed signed in, also after a new start, while 0.1.5 signed out, and the server's own refusal, which ended at the sign-in page; a long press on a message's picture, name and first line, a short tap on them, the same with compact messages and with a webhook's message; the PIN page on its side in German with larger text, also turned in the middle of a PIN; a file from a message saved; the settings saved to a file and taken back; and the lock turned off, which was still so after a restart. On an Android emulator with a test build: settings saved after Android had ended FluxCtrl behind its file page; settings that can't be read, where no file was written and an earlier one stayed as it was; damaged settings with "Try again" and "Start over"; a damaged lock file, where the PIN still worked, and its copy damaged as well, where FluxCtrl stayed locked; a setting that couldn't be saved; a file from a message, saved also after Android had ended FluxCtrl, and one the server no longer had, which left nothing behind; a pretended fingerprint in Android's own prompt, where the switch asked for the PIN first; and "Forgot PIN?" with a real screen lock, which signed out and deleted the settings. **Not tried:** the real server, calls, a real finger, "Forgot PIN?" on a phone with a screen lock, a phone with full storage.

### Changed
- **Turning on fingerprint unlock asks for your PIN first.** That way nobody can add their own finger while the app happens to be open. If it is on already, nothing changes.

### Fixed
- **A proxy, a VPN or a hotel's Wi-Fi that answers "401" no longer signs you out.** FluxCtrl took that for the server's answer and deleted the sign-in from the phone. Now only the server's own refusal does that.
- **A message after a short pause no longer fails.** When your Fluxer server, or a proxy before it, had just ended an unused connection, a message or another change could fail although you were online. Changes now get their own connection, and still go out only once.
- "Delete everything and reset" (Forgot PIN?) now also deletes FluxCtrl's settings, with a damaged settings file that was put aside before. They stayed on the phone, also your own server's address. The question before it now says so.
- An address typed with http:// is answered with "FluxCtrl only connects over HTTPS" instead of "Can't reach the server".
- "Not known if it was done" now comes first in the message after a change without an answer, so that it isn't cut off.
- Turning the lock off is refused when the app locks at that same moment.
- Back and Cancel no longer leave a PIN page while your PIN is being checked or saved. The page says "Saving…" meanwhile.
- The PIN keys no longer move when a longer message comes or goes.
- Holding the first line of a message opened its writer's profile instead of the menu with "Delete" and "Copy text".
- After a wrong PIN, some of the keys you had pressed lost their background.
- With the phone on its side, the PIN keys were below the edge of the screen. They now stand beside the dots.
- A setting that can't be saved, for example because the phone's storage is full, says so. Before, the switch only jumped back.
- A file from a message that can't be fetched leaves no empty file behind in the place you chose, and neither do settings that can't be read. The file is also saved when Android ended FluxCtrl while you chose the place.

## v0.1.5 (2026-12-25)

Checked before this release was published, on a Samsung Galaxy S9 with a made-up Fluxer server. A build like the released one, updated from 0.1.4 with the app lock on: the PIN and the sign-in were kept, and a wrong PIN was refused. When the server took a message and the connection ended before its answer, 0.1.4 sent it twice, and this version once. A message that never reached the server stayed in the chat with a note, also after leaving the chat and opening it again; closing the app removed it. On its own: the lock turned on, off and on again, and after signing out the sign-in page kept the own server's address, also after three restarts. A test build with a made-up confirmation instead of the phone's screen lock: with a damaged lock file the PIN still worked; with damaged settings FluxCtrl said so, and Try again brought them back once the file was good; Start over asked first, put the damaged file aside and kept the sign-in; "Forgot PIN?" signed out and removed the lock. Not tried on a phone: full storage, a web page in place of the server's answer, a sign-in that can't be opened, a lock file damaged in both places, several addresses for one server, calls, notifications, and the fingerprint.

### Fixed
- **"Wrong PIN" for the right PIN after a phone update.** The PIN is checked with a key in the phone's secure hardware, and after a system update some phones can't use that key any more. FluxCtrl now asks the hardware itself. If the key is lost, the lock screen says so, your fingerprint opens it, and you choose a PIN again. Without a fingerprint, the phone's screen lock lets you reset the lock and keep your sign-in. If the secure storage only didn't answer, it says that instead of counting a wrong try.
- **A saved sign-in that can't be opened no longer looks like signed out.** FluxCtrl says what happened, keeps it exactly as it was saved, and tries again by itself. Signing in again is your choice.
- Turning the phone keeps the page you are on and what you were typing.
- When a server has several addresses and the first ones lead nowhere, which can happen with a VPN, FluxCtrl tries them side by side instead of waiting for one after the other.
- **A message goes out once.** When the connection ended before the answer, FluxCtrl could send the same message again by itself. It now says under the message that it isn't known whether it was sent, and that goes by itself when the message is in the chat.
- A message that wasn't sent stays in the chat when it loads again, until FluxCtrl is closed. Before, it disappeared.
- A web page that something in between sends, such as a proxy's sign-in page, is no longer taken as the server's answer to a change.
- **Damaged settings no longer count as none.** When the file with your settings couldn't be read, FluxCtrl started with the standard settings without a word, and the next change replaced your own. Now it says so, changes nothing, and lets you try again or start over. Until then "Hide in screenshots" and "Hide in recent apps" count as on, notifications leave out the text, others don't see you typing, and pictures load when you tap them. A file that is only unreadable for a moment is tried again by itself.
- When you sign out and the sign-in can't be deleted from the phone, usually because its storage is full, FluxCtrl says so. Before, it came back at the next start without a word.
- When you were signed out, the sign-in page could show fluxer.com instead of your own server, although its address was still saved. Now the server you used last shows.
- No settings file is saved while your settings can't be read, and FluxCtrl says so. It would have held the standard settings (checked only in automatic tests).

### Security
- **The app lock only goes off once that is saved.** On a phone with full storage, turning it off could delete its keys although "off" wasn't saved, and at the next start no PIN opened the lock any more. Now the lock stays on, your PIN keeps working, and FluxCtrl says so.
- **A damaged lock file no longer opens the app.** Android reads such a file as an empty one, so FluxCtrl took it for "no app lock". The lock is now saved in two places with a checksum. If one is damaged, the other counts and your PIN keeps working. If both are, the app stays locked.
- New keys for the PIN and your sign-in are no longer made in the separate security chip but in the phone's ordinary secure hardware, and a key that still works moves over by itself. This gives up some protection against someone who takes the phone apart, for keys that survive a phone update.
- Without a key, your sign-in is not saved, and never saved unencrypted.
- A key is only replaced after the new copy was read back and opened, and nothing is deleted before that.

## v0.1.4 (2026-12-23)

Checked before this release was published, with test builds on a Samsung Galaxy S9, a made-up account and a stand-in server: updating from 0.1.3 with the app lock on keeps you signed in. On all three tabs, tapping the tab goes back to the top. Not tried: a real Fluxer server.

### Fixed
- **Tap the tab you're on to go back to the top** of its page, in the bar at the bottom and in the side rail in landscape. Until now that did nothing.

### Behind the scenes
- The "typing" line and the sign-in page's question to the server wait while the app isn't on screen. No difference in battery use was measured.

## v0.1.3 (2026-12-23)

Checked on a phone before this release was published: start signed in with a made-up account on a stand-in server, the unread counts in the tab bar and the landscape rail, light and dark, large text, four languages. The app lock's reset was checked by reading the code, not on the phone.

### Fixed
- **"Forgot PIN?" always signs out before the app lock goes.** When signing out was interrupted, by closing the app for example, the lock could go off while you were still signed in.
- **The unread count no longer covers the tab's icon.** It sits beside the icon, and after the name on the tab you're on.
- **Inbox:** the choice between Mentions and Saved lines up with the title and the cards.

### Changed
- **The blur behind the tab bar** is the app's own code now, drawn only when what's behind it changes, instead of a library's. It looks the same.
- **Switches in Settings** have the same icon tile as the other rows.

## v0.1.2 (2026-12-17)

### Security
- **On a locked phone, message notifications only say "New message"**, not who wrote what. Android shows the full notification once the phone is unlocked.
- Pictures in link previews only load through the Fluxer server's own media proxy. A preview without such an address has no picture, so a sender's server never learns that you read the message.
- A push message is only taken from the push app you registered with: an app that identifies itself as another one is turned away.
- Requests with your sign-in never follow a redirect to another address.
- The sign-in screens (password, codes, new account) never show in screenshots or screen recordings, and copied text has no preview.
- The keyboard is asked not to learn from what you type in FluxCtrl. Words it already knows are still suggested.
- Releases are signed with APK Signature Scheme v3 as well as v2, with the same key: updates install as before.

### Fixed
- Unread counts are round, also with large text, and the name of the current tab starts clear of its count.
- A switch's explanation is never cut short; tiles next to each other are the same height; sideways, the tab names keep clear of the screen's edge; single-line texts end in an ellipsis or shrink instead of being cut off.
- Screen readers say what the message field is for.

## v0.1.1 (2026-12-15)

### Fixed
- **With Android's notification permission refused, FluxCtrl no longer keeps its background connection running** (it's only there for notifications and ringing calls); it starts again once you allow notifications. Refused, the permission is no longer asked at every start: turn **Notifications** on in Settings to be asked again (or to open Android's notification settings for FluxCtrl).
- **Notifications and calls opened while Android had closed FluxCtrl in the background now open what they point at**, and an answered call is never joined a second time when FluxCtrl comes back after a restart.
- **Sideways**, the screens keep clear of the navigation buttons and the camera cutout.
- With large text or display size, the tab bar no longer squeezes a tab out of sight; the label of the current tab gives way instead.

### Changed
- The floating tab bar sits 16 dp lower, closer to the bottom edge, as in every Ctrl app.

## v0.1.0 (2026-12-15)

The first Android version of FluxCtrl, the Ctrl series' native client for Fluxer, the free and open chat platform (until now only on Linux phones).

### New
- **Sign in** on fluxer.com or any self-hosted Fluxer: email or username and password, Fluxer's proof-of-work check solved on the phone by itself, a second factor with an authenticator or backup code, approving a sign-in from a new place by email, creating an account and a password reset email. The sign-in is sealed on the phone, and **Sign out** ends it on the server.
- **Chats** (direct messages and groups, pinned ones on top, with the latest message and "typing…"), **Friends** (requests, waiting, blocked, add by username), new conversations and groups; **Communities** in your folders' order with categories, threads, forums, link and voice channels (who's there), unread and mention counts, mutes, invite links, joining and leaving.
- **Messages** with Fluxer's markdown, mentions, custom emoji, timestamps, replies, forwarded and system messages, pictures, videos, audio and files, link previews, stickers, polls and reactions; older messages load as you scroll up, with a "New" line and Jump to present.
- **Reply**, **Edit**, **Delete**, **Copy**, **Pin**, **Start a thread**, **Mark unread** and **Save**; files (optionally as spoilers); suggestions for @people, roles, #channels and :emoji:; typing indicators (can be turned off).
- **Member lists**, **profiles** (with your note, Call, friend requests and Block), **pinned messages**, **search** (channel, community or everywhere; pictures, files, links), **threads** and **forum posts**; the **Inbox** with your mentions and saved messages.
- **Voice and video calls** in direct messages, groups and voice channels through the server's LiveKit, in the same call screen as FluxCtrl for Linux (LiveKit's own client in a web view): cameras or initials, who's speaking, microphone, camera (front/back), speaker, leave. Incoming calls ring with **Answer** and **Decline**; a call keeps going in the background. The microphone and camera are asked for only when a call needs them.
- **Status** and **custom status**.
- **Notifications** that follow your notification settings on the server, one per channel with **Mark as read** and **Reply**, gone once you've read it anywhere. Change those settings from the community, channel and conversation screens.
- **Run in the background** (on by default): FluxCtrl's own connection keeps notifications and calls coming without Google, waking only for the Gateway's heartbeat.
- **Push through UnifiedPush** (off by default), FluxCtrl for Linux's push through ntfy: Fluxer's encrypted Web Push through a distributor app such as ntfy, with nothing running in the background.
- Launcher shortcuts for Chats, Communities and Inbox.
- **Settings backup** in the same format as FluxCtrl for Linux, the **app lock** with PIN and fingerprint (notification text and Reply hidden while locked), **Hide in screenshots** and **Hide in recent apps**.
- Connections to self-hosted servers with their own certificate authority (installed on the phone).
- English, Dutch, French and German.
