<div align="center">

<img src=".github/assets/logo.png" width="72" alt="Nubi logo">

# Nubi for Android

**Your Claude Code and Codex agents, in your pocket.**

See what every agent on your PC is doing, approve commands, answer questions and check your usage limits
from your phone.

[![Latest release](https://img.shields.io/github/v/release/hitraj2003/nubi-android?label=download&color=f5c842)](https://github.com/hitraj2003/nubi-android/releases/latest)
[![Android 8 or newer](https://img.shields.io/badge/Android-8%2B-3ddc84)](#install)
[![Built with Kotlin](https://img.shields.io/badge/built%20with-Kotlin-7f52ff)](#build-from-source)
[![MIT license](https://img.shields.io/badge/license-MIT-34c759)](LICENSE)

[**Download for Android**](https://github.com/hitraj2003/nubi-android/releases/latest) ·
[Install](#install) ·
[What it does](#what-it-does) ·
[Questions](#questions) ·
[Report a problem](https://github.com/hitraj2003/nubi-android/issues/new)

<img src=".github/assets/agents.webp" width="190" alt="Agents page: two agents wait for an answer, two are working">
<img src=".github/assets/controls.webp" width="190" alt="Controls page with music, volume, brightness and tiles such as Wi-Fi and dark mode">
<img src=".github/assets/music.webp" width="190" alt="Music page with the song that plays on the PC">
<img src=".github/assets/clipboard.webp" width="190" alt="Clipboard page with what was copied on the PC">

</div>

## The Nubi family

| | What it is | Get it |
|---|---|---|
| [**Nubi Notch**](https://github.com/hitraj2003/nubi-notch) | The app on your Windows PC. The phone apps need it. | [Download for Windows](https://github.com/hitraj2003/nubi-notch/releases/latest) |
| **Nubi for Android** | This app | [Download for Android](https://github.com/hitraj2003/nubi-android/releases/latest) |
| [**Nubi for iPhone**](https://github.com/hitraj2003/nubi-ios) | The same app for iPhone | [Download for iPhone](https://github.com/hitraj2003/nubi-ios/releases/latest) |

## What is it?

[Nubi Notch](https://github.com/hitraj2003/nubi-notch) watches Claude Code and Codex on your Windows PC. This app
connects to it, so you can leave the desk while your agents work. It is free and open source, and there is no account.

This is an early version: expect rough edges.

## What it does

- **Answer agents**: allow or deny a command, pick an answer or type your own. Allowing always asks for your fingerprint, face or screen lock first.
- **Follow the work**: every agent on your PC, what it is doing now, and its full chat. Write to it, or stop it.
- **Start a task**: pick a folder and Claude or Codex, and say what to do. You choose the folders on the PC.
- **Check your limits**: how much of your Claude and Codex usage is gone.
- **Control the PC**: lock it, change volume and brightness, switch Wi-Fi, Bluetooth and dark mode, and control the music.
- **Carry things over**: the PC's clipboard, photos, files on the shelf, the note and the timer.
- **Use a real terminal** on the PC. This is off until you turn it on there.
- **Write the daily summary** of what your agents finished. A plain list also works without the PC.
- **Get told** when an agent needs you, is finished, or a limit is almost reached. With **Stay connected** this also
  works while the app is closed.

More than one PC works too. Not ready yet: unlocking the PC from the phone, and keeping rules and skills the same on
several PCs. Both show in the sample data only.

## Install

You need Android 8 or newer, and [Nubi Notch](https://github.com/hitraj2003/nubi-notch/releases/latest) 0.1.9 or newer on your Windows PC.

1. Download `nubi-android-0.1.apk` from the [latest release](https://github.com/hitraj2003/nubi-android/releases/latest).
2. Open it on the phone. Android asks once whether your browser may install apps.
3. On the PC, open Nubi's settings, go to **Connections**, turn on **Phone** and press **Show the code**.
4. In the app, press **Scan the code**. You can also paste or type it.

No PC at hand? **Look around with samples** shows the app with made-up data.

## Questions

### Does it work away from home?

Yes. On the same Wi-Fi the phone talks to the PC directly. Elsewhere it goes over the internet.

### Who can see what I send?

Only your phone and your PC. The line between them is encrypted from end to end with [iroh](https://iroh.computer).
When the two cannot reach each other directly, iroh's relay servers pass the data on and cannot read it.
Nubi has no server of its own.

### What if I lose my phone?

On the PC, open Connections, then Phone, and press **Remove** beside it. It loses access at once. Until then nobody
can allow a command without your fingerprint, face or screen lock.

### Can I limit what the phone may do?

Yes, on the PC, in the same place. Allowing commands, starting agents and the terminal each have their own switch.

### How do I get updates?

The app looks on GitHub once a day and tells you. You download the new version and install it over the old one; your
PCs stay connected. You can turn this off in Settings.

### It does not connect. What now?

The PC must be awake, with Nubi 0.1.9 or newer open and Phone turned on. A sleeping PC cannot be woken from the phone.

## Build from source

You need JDK 17 or newer and the Android SDK, its place in `local.properties` (`sdk.dir=...`) or `ANDROID_HOME`.

```
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

The app is then `app/build/outputs/apk/debug/app-debug.apk`.

| Folder | What is in it |
|---|---|
| `app` | The app: Kotlin and Jetpack Compose |
| `try-pc` | A practice PC with made-up agents. It uses Nubi's own connection code: to run it, clone this repository as `phone/android` inside a clone of nubi-notch |

The messages between phone and PC are described in
[phone-messages.md](https://github.com/hitraj2003/nubi-notch/blob/main/docs/phone-messages.md).

## License

Nubi is [MIT licensed](LICENSE). The fonts JetBrains Mono and Geist (here as Nubi Figures) are under the SIL Open
Font License 1.1, see [licenses](licenses). Claude is a trademark of Anthropic, and Codex and OpenAI are trademarks of
OpenAI. Android is a trademark of Google LLC. Nubi is an independent project and is not made or endorsed by them.
