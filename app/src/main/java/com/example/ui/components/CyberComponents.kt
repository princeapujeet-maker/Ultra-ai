package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.CyberPurple
import com.example.ui.theme.CyberRed
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.voice.CompanionOrbState
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun CyberGlassCard(
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f)
        ),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(
                    accentColor.copy(alpha = 0.65f),
                    CyberPurple.copy(alpha = 0.35f),
                    NeonGreen.copy(alpha = 0.45f)
                )
            )
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    badge: String? = null,
    badgeColor: Color = MaterialTheme.colorScheme.primary
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (!badge.isNullOrBlank()) {
            StatusPill(text = badge, color = badgeColor)
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun JeetAnimeAvatarOrb(
    orbState: CompanionOrbState,
    rmsLevel: Float = 0f,
    size: Dp = 112.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "orb_anim")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_rotation"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )

    val stateColor = when (orbState) {
        CompanionOrbState.IDLE -> NeonCyan
        CompanionOrbState.LISTENING -> NeonGreen
        CompanionOrbState.THINKING -> CyberPurple
        CompanionOrbState.SPEAKING -> ElectricBlue
        CompanionOrbState.WORKING -> NeonCyan
        CompanionOrbState.GENERATING_IMAGE -> CyberPurple
        CompanionOrbState.GENERATING_VIDEO -> ElectricBlue
        CompanionOrbState.UPLOADING -> NeonGreen
        CompanionOrbState.WARNING -> CyberAmber
        CompanionOrbState.ERROR -> CyberRed
    }

    val stateLabel = when (orbState) {
        CompanionOrbState.IDLE -> "READY • প্রস্তুত"
        CompanionOrbState.LISTENING -> "LISTENING • শুনছি..."
        CompanionOrbState.THINKING -> "THINKING • ভাবছি..."
        CompanionOrbState.SPEAKING -> "SPEAKING • বলছি..."
        CompanionOrbState.WORKING -> "WORKING • কাজ চলছে"
        CompanionOrbState.GENERATING_IMAGE -> "IMAGE AI • ছবি তৈরি হচ্ছে"
        CompanionOrbState.GENERATING_VIDEO -> "VIDEO AI • প্রসেসিং"
        CompanionOrbState.UPLOADING -> "UPLOADING • আপলোড হচ্ছে"
        CompanionOrbState.WARNING -> "WARNING • সতর্কতা"
        CompanionOrbState.ERROR -> "ERROR • ত্রুটি"
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(size + 26.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = (this.size.minDimension / 2f) - 6f
                val reactiveScale = if (orbState == CompanionOrbState.LISTENING || orbState == CompanionOrbState.SPEAKING) {
                    1f + (rmsLevel * 0.14f) + ((pulse - 1f) * 0.4f)
                } else {
                    pulse * 0.98f
                }

                // Outer glow ring
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(stateColor, CyberPurple, NeonGreen, stateColor)
                    ),
                    radius = radius * reactiveScale,
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                )

                // Neural nodes orbiting
                val nodeCount = 6
                for (i in 0 until nodeCount) {
                    val angleRad = Math.toRadians((rotation + i * (360f / nodeCount)).toDouble())
                    val nx = center.x + (radius * cos(angleRad)).toFloat()
                    val ny = center.y + (radius * sin(angleRad)).toFloat()
                    drawCircle(
                        color = stateColor.copy(alpha = 0.9f),
                        radius = 3.5.dp.toPx(),
                        center = Offset(nx, ny)
                    )
                }
            }

            Image(
                painter = painterResource(id = R.drawable.img_jeet_avatar_idle_1797350341275),
                contentDescription = "JEET AI Ultra Anime Female Companion Avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .border(2.dp, stateColor, CircleShape)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        StatusPill(text = stateLabel, color = stateColor)
    }
}

@Composable
fun EmptyCyberState(
    title: String,
    description: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                RoundedCornerShape(16.dp)
            )
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
