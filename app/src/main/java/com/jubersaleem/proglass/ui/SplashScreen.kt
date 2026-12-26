package com.jubersaleem.proglass.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Small brand mark: three converging glass panes (diamonds). */
@Composable
fun BrandMark(size: Float = 120f, progress: Float = 1f, modifier: Modifier = Modifier) {
    Canvas(modifier.width(size.dp).height(size.dp)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val unit = this.size.minDimension / 108f
        fun diamond(centerX: Float, centerY: Float, half: Float, color: Color, alpha: Float) {
            val spread = (1f - progress) * 26f * unit
            val ox = centerX + spread * (1f - progress)
            val oy = centerY - spread * (1f - progress) * 0.4f
            val path = Path().apply {
                moveTo(ox, oy - half)
                lineTo(ox + half, oy)
                lineTo(ox, oy + half)
                lineTo(ox - half, oy)
                close()
            }
            drawPath(path, color.copy(alpha = alpha * (0.35f + 0.65f * progress)))
        }
        diamond(cx - 16f * unit, cy - 8f * unit, 28f * unit, Color(0xFF2B7FA3), 0.95f)
        diamond(cx + 16f * unit, cy + 8f * unit, 30f * unit, Brand.Teal, 0.95f)
        diamond(cx, cy, 28f * unit, Brand.GlassLight, 0.98f)
        // shine slash on the front pane
        val shine = Path().apply {
            val sx = cx - 8f * unit
            val sy = cy - 20f * unit
            moveTo(sx, sy)
            lineTo(sx + 9f * unit, sy)
            lineTo(sx - 1f * unit, sy + 20f * unit)
            lineTo(sx - 7f * unit, sy + 20f * unit)
            close()
        }
        drawPath(shine, Color.White.copy(alpha = 0.85f * progress))
    }
}

/**
 * Launch animation: glass panes converge into the brand mark, the
 * ProGlass wordmark rises, and a teal progress shimmer runs.
 * Total ~2 seconds, then [onFinished] hands over to the app.
 */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val pane = remember { Animatable(0f) }
    val text = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { pane.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
        launch {
            delay(350)
            text.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
        }
        delay(1900)
        onFinished()
    }
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Brand.Navy, Color(0xFF081A2E)))
        ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(24.dp),
        ) {
            BrandMark(size = 150f, progress = pane.value)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.alpha(text.value),
            ) {
                Text(
                    "ProGlass", color = Color.White, fontSize = 34.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                )
                Text(
                    "Inquiry · Proforma Invoice · Optimization",
                    color = Brand.GlassLight, fontSize = 14.sp,
                )
                Text(
                    "Glass industry companion app",
                    color = Color(0xFF8FB4CC), fontSize = 12.sp,
                )
            }
            Box(
                Modifier.width(180.dp).height(5.dp).alpha(text.value),
            ) {
                LinearProgressIndicator(
                    progress = { pane.value },
                    modifier = Modifier.fillMaxWidth().height(5.dp),
                    color = Brand.Teal,
                    trackColor = Color.White.copy(alpha = 0.18f),
                )
            }
            Text(
                "Loading your workspace…",
                color = Color(0xFF8FB4CC).copy(alpha = 0.4f + 0.6f * text.value),
                fontSize = 12.sp,
            )
        }
        // soft glow dot bottom
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Brand.Teal.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.92f),
                    radius = size.minDimension * 0.45f,
                ),
                radius = size.minDimension * 0.45f,
                center = Offset(size.width * 0.85f, size.height * 0.92f),
            )
        }
    }
}
