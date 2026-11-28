package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.TimeUtils
import kotlin.math.abs

@Composable
fun VoiceNotePlayerPill(
    seed: String,
    durationMs: Long,
    isPlaying: Boolean,
    progress: Float,
    enabled: Boolean,
    languageBadge: String = "",
    playButtonTestTag: String? = null,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        shape = RoundedCornerShape(24.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                shape = CircleShape,
                modifier = Modifier.size(40.dp)
            ) {
                IconButton(
                    onClick = onTogglePlay,
                    enabled = enabled,
                    modifier = if (playButtonTestTag != null) {
                        Modifier.testTag(playButtonTestTag)
                    } else {
                        Modifier
                    }
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause voice note" else "Play voice note",
                        tint = if (isPlaying) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            WaveformBarStrip(
                seed = seed,
                progress = progress,
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp)
            )

            Spacer(modifier = Modifier.width(8.dp))

            if (languageBadge.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = languageBadge.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            }

            Box(modifier = Modifier.padding(end = 6.dp)) {
                Text(
                    text = TimeUtils.formatDurationMs(durationMs),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun WaveformBarStrip(
    seed: String,
    progress: Float,
    modifier: Modifier = Modifier
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)
    val bars = remember(seed) {
        val hash = abs(seed.hashCode())
        List(32) { i ->
            val v = ((hash shr (i % 16)) xor (i * 37)) and 0x0F
            (0.24f + (v / 15f) * 0.76f).coerceIn(0.2f, 1f)
        }
    }

    Canvas(modifier = modifier) {
        val count = bars.size
        val step = size.width / count
        val barWidth = (step * 0.52f).coerceAtLeast(3f)
        val centerY = size.height / 2f
        bars.forEachIndexed { idx, amp ->
            val barH = size.height * amp
            val x = idx * step + (step - barWidth) / 2f
            val frac = idx.toFloat() / count.toFloat()
            val color = if (progress > 0f && frac <= progress) activeColor else inactiveColor
            drawRoundRect(
                color = color,
                topLeft = Offset(x, centerY - barH / 2f),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
