package com.jason.discordcompressor.compress

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegSession
import com.arthenica.ffmpegkit.ReturnCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToLong

sealed class CompressionOutcome {
    data class Success(val outputFile: File, val sizeBytes: Long, val resolutionLabel: String) : CompressionOutcome()
    data class Failure(val message: String) : CompressionOutcome()
    object Cancelled : CompressionOutcome()
}

/**
 * Ports the `discord-video-compress` bash/ffmpeg tool's two-pass H.264/AAC pipeline to Android,
 * running on top of the `ffmpeg-kit-full-gpl` fork (libx264-capable; see README for why this
 * particular dependency was chosen over the archived arthenica/ffmpeg-kit).
 *
 * Not thread-safe for concurrent compress() calls — this class assumes one compression in
 * flight at a time, matching how the UI workstream is expected to drive it (one job, a
 * cancel button).
 */
class VideoCompressor(private val context: Context) {

    @Volatile private var cancelRequested = false
    @Volatile private var activeSessionId: Long? = null

    fun cancel() {
        cancelRequested = true
        activeSessionId?.let { FFmpegKit.cancel(it) }
    }

    suspend fun compress(
        inputUri: Uri,
        targetMb: Double,
        onProgress: (percent: Int, label: String) -> Unit,
    ): CompressionOutcome = withContext(Dispatchers.IO) {
        runCompression(inputUri, targetMb, onProgress)
    }

    // Block-bodied (not expression-bodied) on purpose: the attempt loop below is an
    // unconditional `while (true)` with every exit via an explicit `return` inside it, and no
    // `break`. A block body lets the compiler's reachability analysis prove the implicit
    // fall-through after the loop is unreachable (so no trailing return is needed); an
    // expression body would instead type the whole block by its last statement's *value*,
    // which for a `while` loop is always Unit regardless of break/return, and fail to typecheck.
    private suspend fun runCompression(
        inputUri: Uri,
        targetMb: Double,
        onProgress: (percent: Int, label: String) -> Unit,
    ): CompressionOutcome {
        cancelRequested = false
        activeSessionId = null

        val workDir = File(context.cacheDir, "compress-${System.currentTimeMillis()}")
        workDir.mkdirs()

        try {
            onProgress(0, "Reading input...")

            val displayName = queryDisplayName(inputUri) ?: "video.mp4"
            val inputFile = copyUriToFile(inputUri, workDir, displayName)
                ?: return CompressionOutcome.Failure("Could not read the selected video file.")

            if (cancelRequested) return CompressionOutcome.Cancelled

            val probe = probeVideo(inputFile)
                ?: return CompressionOutcome.Failure("Could not read video metadata — the file may be corrupt or an unsupported format.")

            if (probe.durationSec <= 0.0) {
                return CompressionOutcome.Failure("Video duration is zero or invalid.")
            }

            val targetBytes = (targetMb * 1024 * 1024).roundToLong()

            val totalBps = BitratePlanner.totalBitrateBps(targetMb, probe.durationSec)
            val audioBps = if (probe.hasAudio) BitratePlanner.audioBitrateBps(probe.durationSec) else 0
            var videoBps = BitratePlanner.videoBitrateBps(totalBps, audioBps)

            val targetShort = BitratePlanner.targetShortSide(videoBps, probe.display.shortSide)
            val vfChain = BitratePlanner.buildVfChain(targetShort, probe.display.shortSide, probe.display.isPortrait)
            val capFps = BitratePlanner.isFpsCapped(videoBps, probe.fps)

            val outputFile = allocateOutputFile(displayName)
            val passLogPath = File(workDir, "pass").absolutePath

            var attempt = 1
            var reusePass1 = false

            while (true) {
                if (cancelRequested) return CompressionOutcome.Cancelled

                if (!reusePass1) {
                    val pass1Args = buildPass1Args(
                        inputPath = inputFile.absolutePath,
                        videoBps = videoBps,
                        vfChain = vfChain,
                        capFps = capFps,
                        passLogPath = passLogPath,
                    )
                    val pass1Result = runSession(
                        args = pass1Args,
                        durationSec = probe.durationSec,
                        basePct = 0,
                        label = "Pass 1/2 — analyzing...",
                        onProgress = onProgress,
                    )
                    when {
                        cancelRequested || ReturnCode.isCancel(pass1Result.returnCode) ->
                            return CompressionOutcome.Cancelled
                        !ReturnCode.isSuccess(pass1Result.returnCode) ->
                            return CompressionOutcome.Failure(
                                "ffmpeg pass 1 failed: ${pass1Result.failStackTrace ?: pass1Result.returnCode}"
                            )
                    }
                } else {
                    onProgress(50, "Pass 2/2 — encoding (reusing prior analysis)...")
                }

                if (cancelRequested) return CompressionOutcome.Cancelled

                val pass2Args = buildPass2Args(
                    inputPath = inputFile.absolutePath,
                    videoBps = videoBps,
                    vfChain = vfChain,
                    capFps = capFps,
                    passLogPath = passLogPath,
                    hasAudio = probe.hasAudio,
                    audioBps = audioBps,
                    outputPath = outputFile.absolutePath,
                )
                val pass2Result = runSession(
                    args = pass2Args,
                    durationSec = probe.durationSec,
                    basePct = 50,
                    label = "Pass 2/2 — encoding...",
                    onProgress = onProgress,
                )
                when {
                    cancelRequested || ReturnCode.isCancel(pass2Result.returnCode) ->
                        return CompressionOutcome.Cancelled
                    !ReturnCode.isSuccess(pass2Result.returnCode) ->
                        return CompressionOutcome.Failure(
                            "ffmpeg pass 2 failed: ${pass2Result.failStackTrace ?: pass2Result.returnCode}"
                        )
                }

                val actualBytes = outputFile.length()
                if (actualBytes <= targetBytes || attempt >= BitratePlanner.MAX_ATTEMPTS) {
                    onProgress(100, "Done")
                    return CompressionOutcome.Success(
                        outputFile = outputFile,
                        sizeBytes = actualBytes,
                        resolutionLabel = "${targetShort}p" + if (capFps) ", 30fps" else "",
                    )
                }

                videoBps = BitratePlanner.nextVideoBps(videoBps, targetBytes, actualBytes)
                reusePass1 = true
                attempt++
            }
        } finally {
            workDir.deleteRecursively()
        }
    }

    // --- ffmpeg argument building -----------------------------------------------------------

    private fun buildPass1Args(
        inputPath: String,
        videoBps: Int,
        vfChain: String,
        capFps: Boolean,
        passLogPath: String,
    ): Array<String> = buildList {
        add("-hide_banner"); add("-nostdin"); add("-y")
        add("-i"); add(inputPath)
        add("-c:v"); add("libx264")
        add("-preset"); add("slow")
        add("-x264-params"); add(BitratePlanner.X264_PARAMS)
        add("-b:v"); add(videoBps.toString())
        add("-pass"); add("1")
        add("-passlogfile"); add(passLogPath)
        add("-vf"); add(vfChain)
        if (capFps) { add("-r"); add("30") }
        add("-pix_fmt"); add("yuv420p")
        add("-an")
        add("-f"); add("null")
        add("-")
    }.toTypedArray()

    private fun buildPass2Args(
        inputPath: String,
        videoBps: Int,
        vfChain: String,
        capFps: Boolean,
        passLogPath: String,
        hasAudio: Boolean,
        audioBps: Int,
        outputPath: String,
    ): Array<String> = buildList {
        add("-hide_banner"); add("-nostdin"); add("-y")
        add("-i"); add(inputPath)
        add("-c:v"); add("libx264")
        add("-preset"); add("slow")
        add("-x264-params"); add(BitratePlanner.X264_PARAMS)
        add("-b:v"); add(videoBps.toString())
        add("-pass"); add("2")
        add("-passlogfile"); add(passLogPath)
        add("-vf"); add(vfChain)
        if (capFps) { add("-r"); add("30") }
        add("-pix_fmt"); add("yuv420p")
        if (hasAudio) {
            add("-c:a"); add("aac")
            add("-b:a"); add(audioBps.toString())
            add("-ar"); add("48000")
            add("-ac"); add("2")
        } else {
            add("-an")
        }
        add("-movflags"); add("+faststart")
        add(outputPath)
    }.toTypedArray()

    // --- session execution / progress mapping -------------------------------------------------

    /**
     * Runs one ffmpeg session to completion, mapping its time-based statistics onto this pass's
     * half of the overall 0-100 range (basePct..basePct+50), mirroring the bash reference's
     * `run_pass` awk scaling.
     */
    private suspend fun runSession(
        args: Array<String>,
        durationSec: Double,
        basePct: Int,
        label: String,
        onProgress: (Int, String) -> Unit,
    ): FFmpegSession = suspendCancellableCoroutine { cont ->
        onProgress(basePct, label)
        val session = FFmpegKit.executeWithArgumentsAsync(
            args,
            { completed ->
                if (cont.isActive) cont.resumeWith(Result.success(completed))
            },
            null,
            { statistics ->
                val sec = statistics.time / 1000.0
                val frac = if (durationSec > 0) (sec / durationSec).coerceIn(0.0, 1.0) else 0.0
                val pct = (basePct + frac * 50.0).toInt().coerceIn(basePct, basePct + 50)
                onProgress(pct, label)
            },
        )
        activeSessionId = session.sessionId
        cont.invokeOnCancellation {
            FFmpegKit.cancel(session.sessionId)
        }
        if (cancelRequested) {
            FFmpegKit.cancel(session.sessionId)
        }
    }

    // --- input staging -------------------------------------------------------------------------

    /**
     * ffmpeg-kit's typed probing wrapper (StreamInformation) doesn't cleanly expose the
     * side_data display-rotation field the bash reference reads via `ffprobe
     * stream_side_data=rotation`, so probing instead uses Android's own MediaMetadataRetriever
     * (duration/rotation/audio-presence) and MediaExtractor (frame rate) against the already
     * locally-staged file. These are framework-native, content-Uri-agnostic once we have a real
     * path, and return the same coded width/height + separate display-rotation split the bash
     * script's disp_w/disp_h math expects.
     */
    private data class ProbeResult(
        val durationSec: Double,
        val display: BitratePlanner.DisplayDims,
        val fps: Double,
        val hasAudio: Boolean,
    )

    private fun probeVideo(file: File): ProbeResult? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: return null
            val codedWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                ?: return null
            val codedHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                ?: return null
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"

            val display = BitratePlanner.computeDisplayDims(codedWidth, codedHeight, rotation)
            val fps = probeFps(file)

            ProbeResult(
                durationSec = durationMs / 1000.0,
                display = display,
                fps = fps,
                hasAudio = hasAudio,
            )
        } catch (e: Exception) {
            null
        } finally {
            retriever.release()
        }
    }

    /**
     * Source frame rate via MediaExtractor's video track format. Falls back to 30.0 (i.e.
     * "assume no fps cap needed") if the container doesn't expose KEY_FRAME_RATE, since the only
     * thing fps is used for downstream is the ">30" cap check.
     */
    private fun probeFps(file: File): Double {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (!mime.startsWith("video/")) continue
                if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                    return try {
                        format.getFloat(MediaFormat.KEY_FRAME_RATE).toDouble()
                    } catch (e: ClassCastException) {
                        format.getInteger(MediaFormat.KEY_FRAME_RATE).toDouble()
                    }
                }
                return 30.0
            }
            30.0
        } catch (e: Exception) {
            30.0
        } finally {
            extractor.release()
        }
    }

    /**
     * Stages the (likely content://) input locally before touching ffmpeg. ffmpeg-kit's fork
     * does carry over the original arthenica saf:/getSafParameterForRead mechanism for addressing
     * SAF Uris directly, but that path re-opens the Uri under the hood per ffmpeg invocation and
     * this pipeline invokes ffmpeg 2-4 times (pass 1, pass 2, and up to 2 corrective pass-2-only
     * retries) against the *same* input — copying once up front to a real file is simpler and
     * avoids re-deriving/re-validating a SAF parameter on every attempt, at the cost of one
     * extra local copy (bounded by video file size, written to app cache, cleaned up after).
     */
    private fun copyUriToFile(uri: Uri, workDir: File, displayName: String): File? {
        val ext = displayName.substringAfterLast('.', "mp4").ifBlank { "mp4" }
        val dest = File(workDir, "source.$ext")
        return try {
            val input = context.contentResolver.openInputStream(uri) ?: return null
            input.use { inStream ->
                dest.outputStream().use { outStream -> inStream.copyTo(outStream) }
            }
            dest
        } catch (e: Exception) {
            null
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun allocateOutputFile(displayName: String): File {
        val base = displayName.substringBeforeLast('.', displayName)
        val outDir = File(context.getExternalFilesDir(null), "compressed").apply { mkdirs() }
        var candidate = File(outDir, "${base}_discord.mp4")
        var n = 1
        while (candidate.exists()) {
            candidate = File(outDir, "${base}_discord_$n.mp4")
            n++
        }
        return candidate
    }
}
