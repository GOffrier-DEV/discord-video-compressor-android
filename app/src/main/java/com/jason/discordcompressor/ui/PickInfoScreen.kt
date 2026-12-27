package com.jason.discordcompressor.ui

import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun PickScreen(
    modifier: Modifier = Modifier,
    onPickClick: () -> Unit,
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        PulsingPlayGlyph()
        Spacer(Modifier.height(28.dp))
        Text(
            text = "Shrink a video for Discord",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Pick a video and we'll compress it to fit your target size.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(36.dp))
        Button(
            onClick = onPickClick,
            modifier = Modifier.fillMaxWidth(0.75f).height(52.dp),
        ) {
            Text("Choose a video", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun PulsingPlayGlyph() {
    val infinite = rememberInfiniteTransition(label = "pick-pulse")
    val scaleAnim by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse-scale",
    )
    val primary = MaterialTheme.colorScheme.primary
    val container = MaterialTheme.colorScheme.primaryContainer
    Canvas(modifier = Modifier.size(104.dp).scale(scaleAnim)) {
        drawCircle(color = container)
        val path = Path().apply {
            val w = size.width
            val h = size.height
            moveTo(w * 0.40f, h * 0.30f)
            lineTo(w * 0.40f, h * 0.70f)
            lineTo(w * 0.70f, h * 0.5f)
            close()
        }
        drawPath(path, color = primary)
    }
}

@Composable
fun InfoScreen(
    modifier: Modifier = Modifier,
    uri: Uri,
    meta: VideoMeta,
    onPickDifferent: () -> Unit,
    onCompress: (targetMb: Double) -> Unit,
) {
    var targetMbText by remember(uri) { mutableStateOf("10") }
    val targetMb = targetMbText.toDoubleOrNull()
    val isValid = targetMb != null && targetMb > 0.0

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(20.dp),
        ) {
            Column(Modifier.padding(20.dp)) {
                Text(
                    text = meta.fileName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(16.dp))
                InfoRow(label = "Duration", value = formatDuration(meta.durationMs))
                Spacer(Modifier.height(8.dp))
                InfoRow(label = "Resolution", value = formatResolution(meta.width, meta.height))
            }
        }

        Spacer(Modifier.height(28.dp))

        OutlinedTextField(
            value = targetMbText,
            onValueChange = { new ->
                if (new.length <= 7 && new.all { it.isDigit() || it == '.' } && new.count { it == '.' } <= 1) {
                    targetMbText = new
                }
            },
            label = { Text("Target size (MB)") },
            supportingText = { Text("Discord's free upload limit is 10 MB") },
            isError = targetMbText.isNotEmpty() && !isValid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(28.dp))

        Button(
            onClick = { targetMb?.let(onCompress) },
            enabled = isValid,
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            Text("Compress", style = MaterialTheme.typography.titleMedium)
        }

        Spacer(Modifier.height(12.dp))

        TextButton(
            onClick = onPickDifferent,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Choose a different video")
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, fontWeight = FontWeight.Medium)
    }
}
