# Discord Video Compressor (Android)

Compresses a video down to fit under a target size (default **10 MB**, Discord's
non-Nitro upload limit) at the best quality that budget allows. It's an Android
port of a desktop ffmpeg/bash tool, using the same engine logic:

- True two-pass H.264/AAC encoding (`libx264`, `-preset slow`)
- Psychovisual/adaptive-quantization tuning (`aq-mode=3`, `psy-rd=1.00,0.15`) —
  spends bits on detail the eye notices instead of flattening everything evenly
- A light `hqdn3d` denoise pass — noise is the most expensive thing to encode,
  so stripping it frees bitrate for real detail
- Rotation-aware resolution tiering — correctly handles portrait phone video
  (tiers cap the *short* axis, not blindly "height")
- A corrective retry loop (up to 3 attempts) if the first pass overshoots the
  target, reusing pass-1's stats log on retries instead of redoing it
- Plain 8-bit H.264 (no AV1/HEVC/10-bit) so output plays on every Discord
  client/device without exception

UI: single-screen Compose flow (pick → compress → result), dynamic
Material You theming, animated progress, and **Open**/**Share** actions on
the compressed result.

## Requirements

- **JDK 21**
- **Android SDK** with:
  - `platforms;android-37.2` (compileSdk/targetSdk 37 — set via
    `compileSdkVersion("android-37.2")` since current Compose releases need
    the `.2` minor revision; plain `android-37.0` is not enough)
  - `build-tools;37.0.0` (or newer)
  - `platform-tools`
- A device or emulator running **Android 8.0 (API 26)** or newer. Supported
  ABIs: `arm64-v8a`, `x86_64` (whatever the ffmpeg-kit dependency ships —
  covers any real device from the last 5+ years; Google Play has required
  64-bit support since 2019).

The Gradle wrapper (`./gradlew`, Gradle 9.9.4) is checked in — no separate
Gradle install needed. Android Gradle Plugin 9.5.3 has built-in Kotlin
support (Kotlin 2.5.0), so there's no `org.jetbrains.kotlin.android` plugin
to configure separately.

### Installing the SDK components (if you don't already have them)

```bash
sdkmanager --sdk_root=$ANDROID_HOME \
  "platform-tools" "platforms;android-37.2" "build-tools;37.0.0"
```

Point Gradle at your SDK via `local.properties` (not checked in):

```properties
sdk.dir=/path/to/your/Android/sdk
```

## Building

```bash
./gradlew :app:assembleDebug     # unsigned debug build
./gradlew :app:assembleRelease   # signed release build — see "Release signing" below
```

## Running on a device

Over USB, or wirelessly (Android 11+):

```bash
# Wireless: on the device, Settings > Developer options > Wireless debugging
# > Pair device with pairing code, then:
adb pair <ip>:<pairing-port> <six-digit-code>
adb connect <ip>:<port>        # the IP:port shown on the main Wireless debugging screen

adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.jason.discordcompressor/.MainActivity
```

The app also registers as a share target for videos (e.g. "Share" from
Google Photos/Gallery) via a `SEND` intent-filter.

## Release signing

Release builds are signed from a properties file kept **outside this repo**
(never commit a keystore or its passwords). `app/build.gradle.kts` looks for:

```
~/Android/keystores/discord-compressor-keystore.properties
```

containing:

```properties
storeFile=/absolute/path/to/discord-compressor-release.jks
storePassword=...
keyAlias=discord-compressor
keyPassword=...
```

To generate a new keystore (PKCS12 only supports one password, so
`keyPassword` must equal `storePassword`):

```bash
mkdir -p ~/Android/keystores
keytool -genkeypair -v \
  -keystore ~/Android/keystores/discord-compressor-release.jks \
  -alias discord-compressor -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass "<password>" -keypass "<same password>" \
  -dname "CN=Your Name, OU=Personal, O=Personal, L=Unknown, ST=Unknown, C=US"
```

If that properties file isn't present, `assembleRelease` still builds (R8
minified) but produces an **unsigned** APK.

**Back up `~/Android/keystores/` somewhere safe.** If the keystore is lost,
a future release build is signed with a different key, which Android treats
as a different app for update purposes (fine for sideloading — just
reinstall — but you lose update continuity under the same signature).

## Project structure

```
app/src/main/java/com/jason/discordcompressor/
├── MainActivity.kt          # entry point; handles launcher + SEND-intent (share sheet) launch
├── compress/
│   ├── BitratePlanner.kt     # pure bitrate/resolution-tier/retry math (no Android deps — unit-testable)
│   └── VideoCompressor.kt    # the ffmpeg-kit driven two-pass compression engine
└── ui/
    ├── CompressorApp.kt      # top-level state machine (Pick/Info/Compressing/Done) + transitions
    ├── PickInfoScreen.kt
    ├── CompressingScreen.kt
    ├── ResultScreen.kt
    ├── Format.kt
    └── theme/Theme.kt        # dynamic color (API 31+) with a static fallback below that
```

## Dependencies of note

- [`dev.ffmpegkit-maintained:ffmpeg-kit-full-gpl`](https://github.com/ffmpegkit-maintained/ffmpeg) —
  a community-maintained continuation of `arthenica/ffmpeg-kit`, which was
  archived in July 2026. Same `com.arthenica.ffmpegkit` package/API, just
  republished under a new Maven group ID on Maven Central. The `-full-gpl`
  variant bundles `libx264`, which the two-pass + psy-RD/AQ tuning above
  depends on (GPL-3.0; fine for this personal, non-distributed app).

## License

Copyright (C) 2026 GOffrier-DEV.

This program is free software: you can redistribute it and/or modify it
under the terms of the GNU General Public License as published by the Free
Software Foundation, either version 3 of the License, or (at your option)
any later version. See [LICENSE](LICENSE) for the full text.

This project is GPL-3.0 (rather than a permissive license) because it
bundles `ffmpeg-kit-full-gpl`, which itself includes GPL-licensed code
(`libx264`) — a distributed combined work has to carry GPL-compatible terms.
