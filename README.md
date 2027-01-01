# Nubi for Android

The Android companion of [Nubi](https://github.com/hitraj2003/nubi-notch), the notch for Claude Code and Codex on Windows. It connects to Nubi on your PC over an encrypted line (iroh). Kotlin and Compose, Android 8 or newer.

Early version: it needs Nubi 0.1.9 or newer on the PC. Download it from the [latest release](https://github.com/hitraj2003/nubi-android/releases/latest); it looks for newer versions once a day, and you can turn that off in its settings.

## Build

Needs JDK 17 or newer and the Android SDK, its place in `local.properties` (`sdk.dir=...`) or `ANDROID_HOME`.

```
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

The app is then `app/build/outputs/apk/debug/app-debug.apk`. In Nubi on the PC, open Settings, Connections, Phone, and scan the code.

`try-pc/` is a practice PC with made-up agents. It uses Nubi's own connection code, so clone this repository as `phone/android` inside a clone of nubi-notch to run it.

The messages between phone and PC are described in [phone-messages.md](https://github.com/hitraj2003/nubi-notch/blob/main/docs/phone-messages.md).

## Licence

MIT, see `LICENSE`. The fonts JetBrains Mono and Geist (here as Nubi Figures) are under the SIL Open Font License 1.1, see `licenses/`.
