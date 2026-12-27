package com.jason.discordcompressor.compress

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Pure bitrate/resolution/retry math, ported 1:1 from the `discord-video-compress` bash/ffmpeg
 * reference tool. Kept free of Android/ffmpeg-kit types so it's trivially unit-testable.
 *
 * Reference tool constants and formulas (see the bash script's "bitrate budget" and
 * "resolution / framerate scaling" sections):
 *  - SAFETY_FACTOR headroom below the hard byte target, for container/muxing overhead.
 *  - MIN_VIDEO_BPS floor below which shrinking the video bitrate further stops helping.
 *  - Audio bitrate tiers by duration (more bits for short clips, fewer for long ones).
 *  - Resolution tiers capping the SHORT axis (not blindly "height") based on video bitrate.
 *  - A corrective retry shrink factor (0.96) applied to the previous video bitrate when the
 *    first encode overshoots the target size.
 */
object BitratePlanner {

    const val SAFETY_FACTOR: Double = 0.93
    const val MIN_VIDEO_BPS: Int = 150_000
    const val MAX_ATTEMPTS: Int = 3
    private const val RETRY_SHRINK_FACTOR: Double = 0.96

    /** x264 psy-RD / adaptive-quantization tuning — the "quality breakthrough" params. */
    const val X264_PARAMS: String = "aq-mode=3:aq-strength=0.8:psy-rd=1.00,0.15"

    /** Always-on light denoise filter, applied before any scaling. */
    const val DENOISE_FILTER: String = "hqdn3d=1.5:1.5:6:6"

    /** Display dimensions/orientation derived from coded width/height + display rotation. */
    data class DisplayDims(
        val width: Int,
        val height: Int,
        val isPortrait: Boolean,
        val shortSide: Int,
    )

    /**
     * Resolves true on-screen width/height/orientation from the raw coded dimensions and the
     * display rotation (0/90/180/270). A 90 or 270 rotation swaps width and height — this is
     * what makes a portrait phone clip's "short axis" its (coded) width, not its height.
     */
    fun computeDisplayDims(codedWidth: Int, codedHeight: Int, rotationDegrees: Int): DisplayDims {
        val normalized = ((rotationDegrees % 180) + 180) % 180
        val (w, h) = if (normalized == 90) codedHeight to codedWidth else codedWidth to codedHeight
        return DisplayDims(
            width = w,
            height = h,
            isPortrait = h > w,
            shortSide = min(w, h),
        )
    }

    /** Total A/V bitrate budget for the whole clip, with safety-factor headroom applied. */
    fun totalBitrateBps(targetMb: Double, durationSec: Double): Long {
        require(durationSec > 0) { "durationSec must be > 0" }
        return (targetMb * 1024 * 1024 * 8 * SAFETY_FACTOR / durationSec).roundToLong()
    }

    /** Audio bitrate (bps) by duration tier: <=40s -> 128k, <=120s -> 96k, else 64k. */
    fun audioBitrateBps(durationSec: Double): Int = when {
        durationSec <= 40.0 -> 128_000
        durationSec <= 120.0 -> 96_000
        else -> 64_000
    }

    /** Remaining bitrate for video after audio, floored at MIN_VIDEO_BPS. */
    fun videoBitrateBps(totalBps: Long, audioBps: Int): Int {
        val v = totalBps - audioBps
        return max(v, MIN_VIDEO_BPS.toLong()).toInt()
    }

    /**
     * Tallest resolution tier (short axis) the video bitrate can still look decent at, capped at
     * the source's own short axis (never upscale).
     */
    fun targetShortSide(videoBps: Int, srcShort: Int): Int {
        val tier = when {
            videoBps > 1_200_000 -> 1080
            videoBps > 700_000 -> 720
            videoBps > 350_000 -> 480
            else -> 360
        }
        return min(tier, srcShort)
    }

    /** True when the source fps should be capped to 30 (low-bitrate budgets only). */
    fun isFpsCapped(videoBps: Int, srcFps: Double): Boolean = videoBps < 1_000_000 && srcFps > 30.0

    /**
     * Builds the -vf filter chain: denoise always on, then an orientation-aware lanczos scale
     * down to [targetShort] on the short axis (skipped entirely if no downscale is needed).
     */
    fun buildVfChain(targetShort: Int, srcShort: Int, isPortrait: Boolean): String {
        if (targetShort >= srcShort) return DENOISE_FILTER
        val scale = if (isPortrait) {
            "scale=$targetShort:-2:flags=lanczos"
        } else {
            "scale=-2:$targetShort:flags=lanczos"
        }
        return "$DENOISE_FILTER,$scale"
    }

    /**
     * Corrective retry bitrate: shrink the previous video bitrate proportionally to how far over
     * the target the previous attempt landed, with a further 4% safety trim, floored at
     * MIN_VIDEO_BPS.
     */
    fun nextVideoBps(currentBps: Int, targetBytes: Long, actualBytes: Long): Int {
        require(actualBytes > 0) { "actualBytes must be > 0" }
        val shrunk = currentBps * (targetBytes.toDouble() / actualBytes.toDouble()) * RETRY_SHRINK_FACTOR
        return max(shrunk.roundToInt(), MIN_VIDEO_BPS)
    }

    /** Preflight check: true when the budget forces a noticeably soft result. */
    fun isLowQualityWarning(targetShort: Int, videoBps: Int): Boolean =
        targetShort <= 360 || videoBps <= (MIN_VIDEO_BPS * 1.3)
}
