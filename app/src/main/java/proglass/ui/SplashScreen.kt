package proglass.ui
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.font.FontWeight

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
 * ProGlass wordmark rises beneath it, the feature pill fades in, and a
 * teal progress shimmer runs. ~2.1 seconds, then [onFinished].
 */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val pane = remember { Animatable(0f) }
    val textA = remember { Animatable(0f) }
    val tagA = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { pane.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
        launch {
            delay(320)
            textA.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        }
        launch {
            delay(620)
            tagA.animateTo(1f, tween(600, easing = FastOutSlowInEasing))
        }
        delay(2100)
        onFinished()
    }
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Brand.Navy, Color(0xFF081A2E)))
        ),
    ) {
        // Decorative glass glows + faint floating panes.
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Brand.Teal.copy(alpha = 0.20f), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.10f),
                    radius = size.minDimension * 0.42f,
                ),
                center = Offset(size.width * 0.88f, size.height * 0.10f),
                radius = size.minDimension * 0.42f,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Brand.NavyLight.copy(alpha = 0.28f), Color.Transparent),
                    center = Offset(size.width * 0.08f, size.height * 0.94f),
                    radius = size.minDimension * 0.48f,
                ),
                center = Offset(size.width * 0.08f, size.height * 0.94f),
                radius = size.minDimension * 0.48f,
            )
            val deco = listOf(
                Triple(0.15f, 0.16f, 34f), Triple(0.85f, 0.32f, 26f),
                Triple(0.09f, 0.60f, 22f), Triple(0.79f, 0.73f, 42f),
                Triple(0.29f, 0.88f, 20f),
            )
            deco.forEach { (fx, fy, s) ->
                val pivot = Offset(size.width * fx, size.height * fy)
                withTransform({ rotate(25f, pivot = pivot) }) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.05f),
                        topLeft = Offset(pivot.x - s / 2f, pivot.y - s / 2f),
                        size = androidx.compose.ui.geometry.Size(s, s),
                        cornerRadius = CornerRadius(s * 0.22f, s * 0.22f),
                    )
                }
            }
        }

        Column(
            Modifier.fillMaxSize().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            BrandMark(size = 164f, progress = pane.value)
            Spacer(Modifier.height(26.dp))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .alpha(textA.value)
                    .offset(y = (18 * (1f - textA.value)).dp),
            ) {
                Text(
                    "ProGlass",
                    color = Color.White, fontSize = 38.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                )
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier.width(52.dp).height(3.dp)
                        .background(Brand.Teal, RoundedCornerShape(2.dp)),
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Glass industry companion app",
                    color = Brand.GlassLight.copy(alpha = 0.9f),
                    fontSize = 14.sp, letterSpacing = 0.4.sp,
                )
            }
            Spacer(Modifier.height(18.dp))
            Box(
                Modifier
                    .alpha(tagA.value)
                    .offset(y = (14 * (1f - tagA.value)).dp)
                    .background(Color.White.copy(alpha = 0.10f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    "Inquiry · Proforma · Optimization",
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                )
            }
            Spacer(Modifier.height(34.dp))
            Box(Modifier.width(200.dp).alpha(textA.value)) {
                LinearProgressIndicator(
                    progress = { pane.value },
                    modifier = Modifier.fillMaxWidth().height(5.dp),
                    color = Brand.Teal,
                    trackColor = Color.White.copy(alpha = 0.18f),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Loading your workspace…",
                color = Color(0xFF8FB4CC).copy(alpha = 0.45f + 0.55f * textA.value),
                fontSize = 12.sp,
            )
        }

        Text(
            "Version $APP_VERSION_LABEL · Made for the glass industry",
            color = Color.White.copy(alpha = 0.45f),
            fontSize = 11.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 30.dp)
                .alpha(tagA.value),
        )
    }
}
