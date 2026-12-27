# ffmpeg-kit (dev.ffmpegkit-maintained:ffmpeg-kit-full-gpl — the maintained continuation of the
# archived arthenica/ffmpeg-kit; same com.arthenica.ffmpegkit package/API, just a new Maven
# group ID) uses JNI + reflection for native bindings; keep its classes.
-keep class com.arthenica.** { *; }
-dontwarn com.arthenica.**
