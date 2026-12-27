# Changelog

All notable changes to this project are documented here. Format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

## [1.0] - 2026-12-27

Initial release — an Android port of the desktop ffmpeg/bash compressor,
with the same compression engine and a native UI on top.

### Added
- Two-pass H.264/AAC compression engine (`compress/VideoCompressor.kt`,
  `compress/BitratePlanner.kt`) via `ffmpeg-kit-full-gpl`:
  - Duration-tiered audio bitrate, rotation-aware resolution tiering (caps
    the short axis, correctly handling portrait phone video), light
    `hqdn3d` denoise, and `aq-mode=3`/`psy-rd` psychovisual tuning.
  - Corrective retry loop (up to 3 attempts) if the first pass overshoots
    the target size, reusing pass 1's stats log on retries instead of
    redoing it.
- Compose UI (pick → compress → result), with:
  - Dynamic Material You theming (API 31+) with a static fallback below
    that.
  - Animated progress (pulsing during analysis, confident fill during
    encoding) with a live estimated-size readout.
  - A celebratory result screen (animated checkmark) with **Open** and
    **Share** actions on the compressed file.
  - Cancel support mid-encode.
- Launch via the app icon (system file picker) or via the share sheet
  (`SEND` intent-filter for `video/*`, e.g. from Gallery/Photos).
- Release signing wired to an external, never-committed keystore.
- `README.md`, `CONTRIBUTING.md`, GPL-3.0 `LICENSE`, `.gitattributes`.

[Unreleased]: https://github.com/GOffrier-DEV/discord-video-compressor-android/compare/v1.0...HEAD
[1.0]: https://github.com/GOffrier-DEV/discord-video-compressor-android/releases/tag/v1.0
