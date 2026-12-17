package com.deezi.revdex.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background

object Neon {
    val Bg = Color(0xFF0A0E1A)
    val Panel = Color(0xFF131A2B)
    val Panel2 = Color(0xFF1B2438)
    val Cyan = Color(0xFF4DE8FF)
    val Violet = Color(0xFFB46BFF)
    val Pink = Color(0xFFFF5CA8)
    val Green = Color(0xFF3DDC97)
    val Amber = Color(0xFFFFB547)
    val Red = Color(0xFFFF5A5F)
    val Text = Color(0xFFE8ECF8)
    val Muted = Color(0xFF8C97B2)
    val Gradient = Brush.horizontalGradient(listOf(Cyan, Violet))
}

private val colors = darkColorScheme(
    primary = Neon.Cyan,
    onPrimary = Color(0xFF001F26),
    secondary = Neon.Violet,
    tertiary = Neon.Pink,
    background = Neon.Bg,
    surface = Neon.Panel,
    surfaceVariant = Neon.Panel2,
    surfaceContainer = Neon.Panel,
    surfaceContainerHigh = Neon.Panel2,
    surfaceContainerHighest = Neon.Panel2,
    onBackground = Neon.Text,
    onSurface = Neon.Text,
    onSurfaceVariant = Neon.Muted,
    error = Neon.Red,
)

private val type = Typography(
    headlineMedium = TextStyle(fontWeight = FontWeight.Black, fontSize = 26.sp, letterSpacing = 0.5.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 1.sp),
)

@Composable
fun RevDexTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = colors, typography = type, content = content)

/** Segmented neon progress bar, 20 cells. */
@Composable
fun SegmentBar(progress: Float, modifier: Modifier = Modifier, segments: Int = 20) {
    val filled = (progress.coerceIn(0f, 1f) * segments).toInt()
    Row(modifier.fillMaxWidth().height(12.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(segments) { i ->
            val on = i < filled
            val c = if (on) lerpColor(Neon.Cyan, Neon.Violet, i / (segments - 1f)) else Color.White.copy(alpha = 0.12f)
            Box(Modifier.weight(1f).height(12.dp).clip(RoundedCornerShape(2.dp)).background(c))
        }
    }
}

fun lerpColor(a: Color, b: Color, t: Float) = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = 1f,
)

fun statusColor(status: com.deezi.revdex.core.DueStatus) = when (status) {
    com.deezi.revdex.core.DueStatus.OK -> Neon.Green
    com.deezi.revdex.core.DueStatus.SOON -> Neon.Amber
    com.deezi.revdex.core.DueStatus.OVERDUE -> Neon.Red
    com.deezi.revdex.core.DueStatus.UNKNOWN -> Neon.Muted
}

fun healthColor(score: Int) = when {
    score >= 85 -> Neon.Green
    score >= 60 -> Neon.Amber
    else -> Neon.Red
}

fun Modifier.panel(): Modifier = this.clip(RoundedCornerShape(16.dp)).background(Neon.Panel).padding(16.dp)
