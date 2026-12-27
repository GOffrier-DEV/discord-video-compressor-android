# Contributing

This is a small personal tool, but issues and pull requests are welcome.

## Getting set up

See [README.md](README.md) for the full environment setup (JDK, Android SDK
components, wireless-debugging device testing, release signing). The short
version:

```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Before opening a PR

- **Build it**: `./gradlew :app:assembleDebug` should succeed with no new
  warnings you introduced.
- **Run it on a real device** if your change touches `compress/` or
  anything in the compression flow — `BitratePlanner.kt` is pure Kotlin
  (no Android/ffmpeg-kit dependencies) specifically so its bitrate/
  resolution-tier/retry math can be reasoned about and tested in isolation,
  but the actual encode path (`VideoCompressor.kt`) can only be meaningfully
  verified by compressing a real video and checking the result lands under
  target size with acceptable quality. A screenshot or a quick note on what
  you tested (source resolution/duration, target size, resulting size) is
  more useful in the PR description than a long explanation.
- Keep changes scoped. This project intentionally stays small: a single
  Compose screen-flow (no navigation library), no settings screen, no
  feature flags. If you're adding a new capability, a short note on why in
  the PR description is appreciated before a lot of code gets written.

## Code conventions

- Kotlin, following the project's existing style (see `gradle.properties`:
  `kotlin.code.style=official`).
- `compress/` holds the encoding engine — keep it free of UI/Compose
  imports. `ui/` calls into it, not the other way around.
- Match the existing comment style: comments explain *why* (a non-obvious
  constraint, a deliberate tradeoff), not *what* the code does line-by-line.

## Reporting bugs

Open an issue with: the device/Android version, the source video's
resolution/duration/codec (`MediaMetadataRetriever`/`ffprobe` output is
fine), the target size you set, and what happened vs. what you expected.
Logs from `adb logcat | grep -i discordcompressor` around the failure are
very helpful, especially anything from `ffmpeg-kit`.

## License

By contributing, you agree your contribution is licensed under this
project's [GPL-3.0 license](LICENSE).
