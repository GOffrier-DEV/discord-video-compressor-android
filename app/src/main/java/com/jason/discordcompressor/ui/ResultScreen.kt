package com.jason.discordcompressor.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.jason.discordcompressor.compress.CompressionOutcome
import java.io.File

@Composable
fun ResultScreen(
    modifier: Modifier = Modifier,
    outcome: CompressionOutcome,
    onStartOver: () -> Unit,
) {
    when (outcome) {
        is CompressionOutcome.Success -> SuccessContent(modifier, outcome, onStartOver)
        is CompressionOutcome.Failure -> FailureContent(modifier, outcome, onStartOver)
        CompressionOutcome.Cancelled -> {
            // The app routes Cancelled straight back to the Info screen without ever
            // landing here; this is just a safety net in case that ever changes.
            LaunchedEffect(Unit) { onStartOver() }
        }
    }
}

@Composable
private fun SuccessContent(
    modifier: Modifier,
    outcome: CompressionOutcome.Success,
    onStartOver: () -> Unit,
) {
    val context = LocalContext.current
    val checkProgress = remember { Animatable(0f) }
    var cardVisible by remember { mutableStateOf(false) }

    LaunchedEffect(outcome) {
        cardVisible = true
        checkProgress.snapTo(0f)
        checkProgress.animateTo(1f, animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing))
    }

    val scale by animateFloatAsState(
        targetValue = if (cardVisible) 1f else 0.85f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "card-scale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (cardVisible) 1f else 0f,
        animationSpec = tween(300),
        label = "card-alpha",
    )

    Column(
        modifier = modifier
            .padding(32.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AnimatedCheckmark(progress = checkProgress.value)

        Spacer(Modifier.height(20.dp))

        Text(
            text = "Compressed!",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )

        Spacer(Modifier.height(4.dp))

        Text(
            text = "${formatBytes(outcome.sizeBytes)} · ${outcome.resolutionLabel}",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(32.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = { openVideo(context, outcome.outputFile) },
                modifier = Modifier.weight(1f),
            ) {
                Text("Open")
            }
            Button(
                onClick = { shareVideo(context, outcome.outputFile) },
                modifier = Modifier.weight(1f),
            ) {
                Text("Share")
            }
        }

        Spacer(Modifier.height(16.dp))

        TextButton(onClick = onStartOver) {
            Text("Compress another video")
        }
    }
}

@Composable
private fun AnimatedCheckmark(progress: Float) {
    val primary = MaterialTheme.colorScheme.primary
    val container = MaterialTheme.colorScheme.primaryContainer
    Canvas(modifier = Modifier.size(96.dp)) {
        drawCircle(color = container)

        val p0 = Offset(size.width * 0.28f, size.height * 0.52f)
        val p1 = Offset(size.width * 0.44f, size.height * 0.70f)
        val p2 = Offset(size.width * 0.76f, size.height * 0.32f)

        val seg1 = (progress / 0.45f).coerceIn(0f, 1f)
        val seg2 = ((progress - 0.45f) / 0.55f).coerceIn(0f, 1f)

        val stroke = size.width * 0.09f
        if (seg1 > 0f) {
            drawLine(
                color = primary,
                start = p0,
                end = lerp(p0, p1, seg1),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
        if (seg2 > 0f) {
            drawLine(
                color = primary,
                start = p1,
                end = lerp(p1, p2, seg2),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun FailureContent(
    modifier: Modifier,
    outcome: CompressionOutcome.Failure,
    onRetry: () -> Unit,
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ErrorGlyph()

        Spacer(Modifier.height(20.dp))

        Text(
            text = "Compression failed",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.error,
        )

        Spacer(Modifier.height(8.dp))

        Text(
            text = outcome.message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(32.dp))

        Button(onClick = onRetry) {
            Text("Try again")
        }
    }
}

@Composable
private fun ErrorGlyph() {
    val errorColor = MaterialTheme.colorScheme.error
    val containerColor = MaterialTheme.colorScheme.errorContainer
    Canvas(modifier = Modifier.size(96.dp)) {
        drawCircle(color = containerColor)
        val stroke = size.width * 0.09f
        drawLine(
            color = errorColor,
            start = Offset(size.width * 0.5f, size.height * 0.28f),
            end = Offset(size.width * 0.5f, size.height * 0.60f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = errorColor,
            radius = stroke * 0.65f,
            center = Offset(size.width * 0.5f, size.height * 0.74f),
        )
    }
}

private fun fileProviderUri(context: Context, file: File) =
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

private fun shareVideo(context: Context, file: File) {
    val uri = fileProviderUri(context, file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share video"))
}

private fun openVideo(context: Context, file: File) {
    val uri = fileProviderUri(context, file)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "video/mp4")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No app found to open the video", Toast.LENGTH_SHORT).show()
    }
}
