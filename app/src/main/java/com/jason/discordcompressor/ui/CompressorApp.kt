package com.jason.discordcompressor.ui

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.jason.discordcompressor.compress.CompressionOutcome
import com.jason.discordcompressor.compress.VideoCompressor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Display-only metadata, independent of the compression engine's own probing. */
data class VideoMeta(
    val fileName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
)

/** The whole app is one linear flow; this is the state machine driving it. */
sealed interface AppScreen {
    data object Pick : AppScreen
    data class Loading(val uri: Uri) : AppScreen
    data class Info(val uri: Uri, val meta: VideoMeta) : AppScreen
    data class Compressing(val uri: Uri, val targetMb: Double) : AppScreen
    data class Done(val outcome: CompressionOutcome) : AppScreen
}

/** Coarse stage used only to pick a slide direction for screen transitions. */
private fun AppScreen.stageOrder(): Int = when (this) {
    is AppScreen.Pick, is AppScreen.Loading, is AppScreen.Info -> 0
    is AppScreen.Compressing -> 1
    is AppScreen.Done -> 2
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompressorApp(initialUri: Uri?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val compressor = remember { VideoCompressor(context) }

    var screen by remember {
        mutableStateOf<AppScreen>(if (initialUri != null) AppScreen.Loading(initialUri) else AppScreen.Pick)
    }
    var progressPercent by remember { mutableStateOf(0) }
    var progressLabel by remember { mutableStateOf("") }

    val pickVideoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
            screen = AppScreen.Loading(uri)
        }
    }

    // Whenever we land on a freshly-picked uri, probe its metadata off the main thread,
    // then move on to the Info screen.
    LaunchedEffect(screen) {
        val current = screen
        if (current is AppScreen.Loading) {
            val meta = withContext(Dispatchers.IO) { loadVideoMeta(context, current.uri) }
            screen = AppScreen.Info(current.uri, meta)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Discord Compressor") })
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            AnimatedContent(
                targetState = screen,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    val forward = targetState.stageOrder() >= initialState.stageOrder()
                    val slideFraction = if (forward) 1 else -1
                    (fadeIn(tween(260)) + slideInHorizontally(tween(260)) { w -> slideFraction * w / 5 })
                        .togetherWith(
                            fadeOut(tween(200)) + slideOutHorizontally(tween(200)) { w -> -slideFraction * w / 5 }
                        )
                },
                label = "screen-transition",
            ) { s ->
                when (s) {
                    AppScreen.Pick -> PickScreen(
                        modifier = Modifier.fillMaxSize(),
                        onPickClick = { pickVideoLauncher.launch(arrayOf("video/*")) },
                    )

                    is AppScreen.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }

                    is AppScreen.Info -> InfoScreen(
                        modifier = Modifier.fillMaxSize(),
                        uri = s.uri,
                        meta = s.meta,
                        onPickDifferent = { pickVideoLauncher.launch(arrayOf("video/*")) },
                        onCompress = { targetMb ->
                            val uri = s.uri
                            val meta = s.meta
                            progressPercent = 0
                            progressLabel = "Starting…"
                            screen = AppScreen.Compressing(uri, targetMb)
                            scope.launch {
                                val outcome = compressor.compress(uri, targetMb) { percent, label ->
                                    progressPercent = percent
                                    progressLabel = label
                                }
                                when (outcome) {
                                    is CompressionOutcome.Cancelled -> {
                                        screen = AppScreen.Info(uri, meta)
                                    }
                                    is CompressionOutcome.Success -> {
                                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                        screen = AppScreen.Done(outcome)
                                    }
                                    is CompressionOutcome.Failure -> {
                                        haptics.performHapticFeedback(HapticFeedbackType.Reject)
                                        screen = AppScreen.Done(outcome)
                                    }
                                }
                            }
                        },
                    )

                    is AppScreen.Compressing -> CompressingScreen(
                        modifier = Modifier.fillMaxSize(),
                        percent = progressPercent,
                        label = progressLabel,
                        targetMb = s.targetMb,
                        onCancel = { compressor.cancel() },
                    )

                    is AppScreen.Done -> ResultScreen(
                        modifier = Modifier.fillMaxSize(),
                        outcome = s.outcome,
                        onStartOver = { screen = AppScreen.Pick },
                    )
                }
            }
        }
    }
}

private fun loadVideoMeta(context: Context, uri: Uri): VideoMeta {
    val fileName = queryDisplayName(context, uri)
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        val durationMs = retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull() ?: 0L
        val rawWidth = retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            ?.toIntOrNull() ?: 0
        val rawHeight = retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            ?.toIntOrNull() ?: 0
        val rotation = retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
            ?.toIntOrNull() ?: 0
        val (width, height) = if (rotation == 90 || rotation == 270) {
            rawHeight to rawWidth
        } else {
            rawWidth to rawHeight
        }
        VideoMeta(fileName = fileName, durationMs = durationMs, width = width, height = height)
    } catch (e: Exception) {
        VideoMeta(fileName = fileName, durationMs = 0L, width = 0, height = 0)
    } finally {
        try {
            retriever.release()
        } catch (_: Exception) {
            // ignore
        }
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String {
    if (uri.scheme == "content") {
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && cursor.moveToFirst()) {
                    cursor.getString(nameIndex)?.let { return it }
                }
            }
        } catch (_: Exception) {
            // fall through to the path-based guess below
        }
    }
    return uri.lastPathSegment ?: "video"
}
