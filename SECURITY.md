# Security policy

Thank you for helping keep FluxCtrl and its users safe.

## Reporting a problem

**Please don't report security problems in a public issue.** Report them privately instead:

1. Go to the [Security tab](https://github.com/VoidedKN0X/FluxCtrl/security) of this repo.
2. Click **Report a vulnerability** and describe what you found, how to reproduce it, and which version of FluxCtrl you used.

Only the maintainer can see the report. I'll reply as soon as I can, work on a fix, and credit you in the changelog if you'd like.

Problems in Fluxer itself (its server, its web app or its other apps) and in LiveKit aren't FluxCtrl's to fix: report those to their authors.

## Supported versions

Only the latest release gets security fixes. Please update before reporting, and check the [changelog](CHANGELOG.md) to see whether it's already fixed.

## What counts

FluxCtrl talks only to the Fluxer server you sign in to (and its LiveKit call server during a call) and keeps your sign-in (the server's address and a session token) sealed on the phone. So these count:

- Any way for your session token, messages or settings to leave the phone for anywhere but your Fluxer server, or to end up readable by another app
- FluxCtrl talking to any server other than yours and its call server, or a server, message or call making FluxCtrl run code, open files or go somewhere you didn't choose
- The call page reaching anything but the call's LiveKit server, navigating away, or getting the microphone or camera outside a call you joined
- Messages, embeds, links or attachments that make FluxCtrl do something you didn't ask for (open a link without a tap, send a message, react, join a call), or that crash or hang it in a way that could be abused
- FluxCtrl acting on your account without you doing something (beyond keeping the connection alive and marking what you read as read)
- Ways around the app lock, notification text or Reply showing while it's locked, or protected screens showing up in screenshots when they shouldn't
- Another app on the phone being able to read FluxCtrl's data, start its background connection or a call, or make it do something you didn't ask for
- Pushes that FluxCtrl shows without them being encrypted for its own key, or another app registering or unregistering FluxCtrl's push
- Weaknesses in the app lock PIN or in how the sign-in or the push keys are sealed
- Anything that lets someone run code or read files they shouldn't

## How releases are protected

Every release is built from this repo by GitHub Actions and signed with the same release key. Its SHA-256 certificate fingerprint is:

```
B6:15:85:A8:17:41:75:5D:9D:76:F6:EC:40:0E:39:C3:EA:E6:91:4F:52:00:E9:42:F9:6A:CF:BD:69:13:A3:04
```

The key never meets the build: the job that runs Gradle (and with it every plugin and library) has no secrets and produces an unsigned APK. A separate job that checks out nothing and runs no build code signs that APK, then refuses to pass it on unless it is signed by exactly this certificate and its contents are unchanged.

The [CtrlF-Droid repo](https://voidedkn0x.github.io/CtrlF-Droid/) only accepts APKs signed with this key.
