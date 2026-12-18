package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.ServerCountry
import com.example.model.VpnTunnelState
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.LavenderGlow
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.SecureEmerald
import com.example.ui.theme.SurfaceStroke
import com.example.ui.theme.TextMuted

@Composable
fun PariaCrownLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(44.dp, 28.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.10f, h * 0.84f)
            lineTo(w * 0.04f, h * 0.25f)
            lineTo(w * 0.30f, h * 0.56f)
            lineTo(w * 0.50f, h * 0.10f)
            lineTo(w * 0.70f, h * 0.56f)
            lineTo(w * 0.96f, h * 0.25f)
            lineTo(w * 0.90f, h * 0.84f)
            close()
        }
        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(LavenderGlow, NeonViolet, ElectricPurple)
            )
        )
        drawRoundRect(
            color = LavenderGlow,
            topLeft = Offset(w * 0.10f, h * 0.86f),
            size = Size(w * 0.80f, h * 0.11f),
            cornerRadius = CornerRadius(4f, 4f)
        )
        drawCircle(color = LavenderGlow, radius = 2.6.dp.toPx(), center = Offset(w * 0.05f, h * 0.22f))
        drawCircle(color = Color.White, radius = 3.2.dp.toPx(), center = Offset(w * 0.50f, h * 0.08f))
        drawCircle(color = LavenderGlow, radius = 2.6.dp.toPx(), center = Offset(w * 0.95f, h * 0.22f))
    }
}

@Composable
fun WorldMapShieldHero(
    tunnelState: VpnTunnelState,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "shieldGlow")
    val orbitPulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val shieldAccent = when (tunnelState) {
        VpnTunnelState.CONNECTED -> SecureEmerald
        VpnTunnelState.KILL_SWITCH_LOCKED, VpnTunnelState.ERROR -> CrimsonAlert
        VpnTunnelState.CONNECTING, VpnTunnelState.RECONNECTING -> AmberPulse
        VpnTunnelState.DISCONNECTED -> NeonViolet
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(145.dp)
    ) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h * 0.50f

        // Dotted world-map pattern silhouette
        val cols = 42
        val rows = 14
        val stepX = w / cols
        val stepY = h / rows
        for (r in 1 until rows) {
            for (c in 2 until cols - 2) {
                val nx = c.toFloat() / cols
                val ny = r.toFloat() / rows
                val inContinents =
                    // Americas
                    (nx in 0.12f..0.30f && ny in 0.18f..0.46f) ||
                        (nx in 0.22f..0.33f && ny in 0.50f..0.82f) ||
                        // Europe + Africa
                        (nx in 0.43f..0.57f && ny in 0.16f..0.40f) ||
                        (nx in 0.45f..0.58f && ny in 0.42f..0.78f) ||
                        // Asia + Australia
                        (nx in 0.58f..0.86f && ny in 0.18f..0.56f) ||
                        (nx in 0.75f..0.87f && ny in 0.64f..0.82f)
                if (inContinents) {
                    val dist = kotlin.math.hypot(c * stepX - cx, r * stepY - cy)
                    val alpha = (0.45f - (dist / (w * 0.75f))).coerceIn(0.08f, 0.42f)
                    drawCircle(
                        color = ElectricPurple.copy(alpha = alpha),
                        radius = 1.6.dp.toPx(),
                        center = Offset(c * stepX, r * stepY)
                    )
                }
            }
        }

        // Radial glow behind shield
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(shieldAccent.copy(alpha = 0.38f * orbitPulse), Color.Transparent),
                center = Offset(cx, cy),
                radius = 74.dp.toPx()
            ),
            radius = 74.dp.toPx(),
            center = Offset(cx, cy)
        )

        // Shield body
        val sw = 58.dp.toPx()
        val sh = 68.dp.toPx()
        val shieldPath = Path().apply {
            moveTo(cx, cy - sh * 0.52f)
            lineTo(cx + sw * 0.50f, cy - sh * 0.32f)
            cubicTo(
                cx + sw * 0.50f, cy + sh * 0.10f,
                cx + sw * 0.32f, cy + sh * 0.38f,
                cx, cy + sh * 0.54f
            )
            cubicTo(
                cx - sw * 0.32f, cy + sh * 0.38f,
                cx - sw * 0.50f, cy + sh * 0.10f,
                cx - sw * 0.50f, cy - sh * 0.32f
            )
            close()
        }
        drawPath(
            path = shieldPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    shieldAccent.copy(alpha = 0.45f),
                    ElectricPurple.copy(alpha = 0.85f)
                )
            )
        )
        drawPath(
            path = shieldPath,
            color = LavenderGlow.copy(alpha = 0.9f),
            style = Stroke(width = 2.dp.toPx())
        )

        // Padlock inside shield
        val lockW = 20.dp.toPx()
        val lockH = 16.dp.toPx()
        drawArc(
            color = Color.White,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(cx - lockW * 0.32f, cy - lockH * 0.72f),
            size = Size(lockW * 0.64f, lockH * 0.75f),
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(cx - lockW / 2f, cy - lockH * 0.15f),
            size = Size(lockW, lockH),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )
        drawCircle(
            color = ElectricPurple,
            radius = 2.3.dp.toPx(),
            center = Offset(cx, cy + lockH * 0.28f)
        )

        // Orbiting glowing ring
        rotate(degrees = -14f, pivot = Offset(cx, cy + 4.dp.toPx())) {
            drawOval(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        LavenderGlow.copy(alpha = 0.9f * orbitPulse),
                        shieldAccent,
                        Color.Transparent
                    )
                ),
                topLeft = Offset(cx - 56.dp.toPx(), cy - 13.dp.toPx()),
                size = Size(112.dp.toPx(), 28.dp.toPx()),
                style = Stroke(width = 2.dp.toPx())
            )
        }
    }
}

@Composable
fun CircularCountryFlag(
    country: ServerCountry,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            when (country) {
                ServerCountry.GERMANY -> {
                    drawRect(color = Color(0xFF121212), topLeft = Offset.Zero, size = Size(w, h / 3f))
                    drawRect(color = Color(0xFFDD0000), topLeft = Offset(0f, h / 3f), size = Size(w, h / 3f))
                    drawRect(color = Color(0xFFFFCE00), topLeft = Offset(0f, (h * 2f) / 3f), size = Size(w, h / 3f))
                }
                ServerCountry.USA -> {
                    val stripes = 7
                    val sh = h / stripes
                    for (i in 0 until stripes) {
                        drawRect(
                            color = if (i % 2 == 0) Color(0xFFD22630) else Color.White,
                            topLeft = Offset(0f, i * sh),
                            size = Size(w, sh + 0.5f)
                        )
                    }
                    drawRect(
                        color = Color(0xFF0A3161),
                        topLeft = Offset.Zero,
                        size = Size(w * 0.48f, h * 0.54f)
                    )
                    for (ry in 1..3) {
                        for (rx in 1..3) {
                            drawCircle(
                                color = Color.White,
                                radius = w * 0.032f,
                                center = Offset(w * 0.11f * rx, h * 0.13f * ry)
                            )
                        }
                    }
                }
                ServerCountry.CLOUDFLARE_AUTO -> {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFF7C3AED), Color(0xFF0EA5E9))
                        )
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.85f),
                        radius = w * 0.30f,
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                    drawOval(
                        color = Color.White.copy(alpha = 0.7f),
                        topLeft = Offset(w * 0.33f, h * 0.20f),
                        size = Size(w * 0.34f, h * 0.60f),
                        style = Stroke(width = 1.3.dp.toPx())
                    )
                }
                ServerCountry.CUSTOM -> {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(ElectricPurple, Color(0xFF3B0764))
                        )
                    )
                    drawCircle(
                        color = LavenderGlow,
                        radius = w * 0.22f,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
        }
    }
}

@Composable
fun SignalStrengthBars(
    pingMs: Int?,
    isConfigured: Boolean,
    modifier: Modifier = Modifier
) {
    val activeBars = when {
        !isConfigured || pingMs == null -> 0
        pingMs < 90 -> 4
        pingMs < 150 -> 3
        pingMs < 240 -> 2
        else -> 1
    }
    val barColor = when (activeBars) {
        4, 3 -> SecureEmerald
        2 -> AmberPulse
        1 -> CrimsonAlert
        else -> TextMuted.copy(alpha = 0.45f)
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        val heights = listOf(6.dp, 9.dp, 12.dp, 15.dp)
        heights.forEachIndexed { idx, barHeight ->
            val filled = idx < activeBars
            Canvas(modifier = Modifier.size(3.dp, barHeight)) {
                drawRoundRect(
                    color = if (filled) barColor else TextMuted.copy(alpha = 0.35f),
                    cornerRadius = CornerRadius(2f, 2f)
                )
            }
        }
    }
}

@Composable
fun GlowingEarthNetworkGraphic(modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(140.dp)
    ) {
        val w = size.width
        val h = size.height
        val radius = w * 0.62f
        val center = Offset(w * 0.50f, h + radius * 0.58f)

        // Atmosphere glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    NeonViolet.copy(alpha = 0.36f),
                    ElectricPurple.copy(alpha = 0.14f),
                    Color.Transparent
                ),
                center = Offset(w * 0.50f, h * 0.38f),
                radius = w * 0.52f
            ),
            radius = w * 0.52f,
            center = Offset(w * 0.50f, h * 0.38f)
        )

        // Sphere fill
        drawCircle(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF2B1469), Color(0xFF0A051D))
            ),
            radius = radius,
            center = center
        )

        // Wireframe arcs
        drawCircle(
            color = LavenderGlow.copy(alpha = 0.55f),
            radius = radius,
            center = center,
            style = Stroke(width = 1.6.dp.toPx())
        )
        drawOval(
            color = NeonViolet.copy(alpha = 0.28f),
            topLeft = Offset(center.x - radius * 0.45f, center.y - radius),
            size = Size(radius * 0.90f, radius * 2f),
            style = Stroke(width = 1.dp.toPx())
        )

        // Glowing network nodes & arcs across horizon
        val nodes = listOf(
            Offset(w * 0.18f, h * 0.70f),
            Offset(w * 0.34f, h * 0.42f),
            Offset(w * 0.52f, h * 0.56f),
            Offset(w * 0.68f, h * 0.36f),
            Offset(w * 0.84f, h * 0.64f)
        )
        for (i in 0 until nodes.size - 1) {
            val a = nodes[i]
            val b = nodes[i + 1]
            val arc = Path().apply {
                moveTo(a.x, a.y)
                quadraticTo((a.x + b.x) / 2f, minOf(a.y, b.y) - 26.dp.toPx(), b.x, b.y)
            }
            drawPath(
                path = arc,
                color = LavenderGlow.copy(alpha = 0.65f),
                style = Stroke(width = 1.3.dp.toPx())
            )
        }
        nodes.forEach { pt ->
            drawCircle(color = NeonViolet.copy(alpha = 0.4f), radius = 6.dp.toPx(), center = pt)
            drawCircle(color = Color.White, radius = 2.5.dp.toPx(), center = pt)
        }
    }
}
