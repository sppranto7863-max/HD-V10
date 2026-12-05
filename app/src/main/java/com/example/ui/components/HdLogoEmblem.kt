package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.HdCyberMint
import com.example.ui.theme.HdDeepEmerald
import com.example.ui.theme.HdNeonGreen
import com.example.ui.theme.HdObsidianBlack

/**
 * Original Apple-inspired organic shield/fruit silhouette emblem with integrated
 * bold geometric HD monogram, AI indicator dot, black & deep green core,
 * neon green glowing border, and subtle rotating outer ring.
 */
@Composable
fun HdLogoEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    isScanning: Boolean = false,
    accentColor: Color = HdNeonGreen,
    showOuterRing: Boolean = true
) {
    val infiniteTransition = rememberInfiniteTransition(label = "hd_logo_anim")
    val ringRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isScanning) 950 else 5500,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_rotation"
    )
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isScanning) 650 else 1700,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_pulse"
    )

    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "HD AI Logo" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            val radius = minOf(w, h) * 0.44f

            // Outer ambient neon glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.35f * glowPulse),
                        accentColor.copy(alpha = 0.08f * glowPulse),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = minOf(w, h) * 0.52f
                ),
                radius = minOf(w, h) * 0.52f,
                center = Offset(cx, cy)
            )

            // Rotating dashed/arc outer futuristic ring
            if (showOuterRing) {
                val ringRadius = minOf(w, h) * 0.47f
                rotate(degrees = ringRotation, pivot = Offset(cx, cy)) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.95f),
                                HdCyberMint.copy(alpha = 0.2f),
                                accentColor.copy(alpha = 0.85f),
                                Color.Transparent
                            )
                        ),
                        startAngle = 0f,
                        sweepAngle = 140f,
                        useCenter = false,
                        topLeft = Offset(cx - ringRadius, cy - ringRadius),
                        size = Size(ringRadius * 2f, ringRadius * 2f),
                        style = Stroke(width = w * 0.032f, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = accentColor.copy(alpha = 0.7f),
                        startAngle = 195f,
                        sweepAngle = 115f,
                        useCenter = false,
                        topLeft = Offset(cx - ringRadius, cy - ringRadius),
                        size = Size(ringRadius * 2f, ringRadius * 2f),
                        style = Stroke(width = w * 0.024f, cap = StrokeCap.Round)
                    )
                }
            }

            // Dark circular badge core
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(HdDeepEmerald, HdObsidianBlack),
                    center = Offset(cx, cy * 0.85f),
                    radius = radius
                ),
                radius = radius,
                center = Offset(cx, cy)
            )

            // Neon green circular outline
            drawCircle(
                color = accentColor.copy(alpha = 0.9f),
                radius = radius,
                center = Offset(cx, cy),
                style = Stroke(width = w * 0.032f)
            )

            // Original Apple-inspired asymmetric organic emblem silhouette (not Apple trademark)
            val s = radius * 0.78f
            val emblemPath = Path().apply {
                // Top central dip between asymmetrical organic shoulders
                moveTo(cx, cy - s * 0.58f)
                // Right higher shoulder
                cubicTo(
                    cx + s * 0.28f, cy - s * 0.78f,
                    cx + s * 0.78f, cy - s * 0.72f,
                    cx + s * 0.82f, cy - s * 0.22f
                )
                // Right taper down to rounded apex
                cubicTo(
                    cx + s * 0.85f, cy + s * 0.34f,
                    cx + s * 0.42f, cy + s * 0.82f,
                    cx, cy + s * 0.88f
                )
                // Left taper up from apex
                cubicTo(
                    cx - s * 0.42f, cy + s * 0.82f,
                    cx - s * 0.85f, cy + s * 0.34f,
                    cx - s * 0.82f, cy - s * 0.18f
                )
                // Left lower shoulder back to top dip
                cubicTo(
                    cx - s * 0.80f, cy - s * 0.64f,
                    cx - s * 0.30f, cy - s * 0.74f,
                    cx, cy - s * 0.58f
                )
                close()
            }

            drawPath(
                path = emblemPath,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF0A2417),
                        HdObsidianBlack
                    ),
                    start = Offset(cx - s, cy - s),
                    end = Offset(cx + s, cy + s)
                )
            )
            drawPath(
                path = emblemPath,
                color = accentColor.copy(alpha = 0.92f),
                style = Stroke(width = w * 0.025f, join = StrokeJoin.Round)
            )

            // Bold geometric "HD" letters integrated cleanly inside silhouette
            val letterStroke = w * 0.068f
            val lh = s * 0.54f
            val topY = cy - lh * 0.42f
            val botY = cy + lh * 0.62f
            val midY = (topY + botY) / 2f

            // Letter 'H'
            val hLeftX = cx - s * 0.46f
            val hRightX = cx - s * 0.08f
            val hPath = Path().apply {
                moveTo(hLeftX, topY)
                lineTo(hLeftX, botY)
                moveTo(hRightX, topY)
                lineTo(hRightX, botY)
                moveTo(hLeftX, midY)
                lineTo(hRightX, midY)
            }
            drawPath(
                path = hPath,
                color = accentColor,
                style = Stroke(
                    width = letterStroke,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // Letter 'D'
            val dLeftX = cx + s * 0.11f
            val dRightCurveX = cx + s * 0.52f
            val dPath = Path().apply {
                moveTo(dLeftX, topY)
                lineTo(dLeftX, botY)
                moveTo(dLeftX, topY)
                cubicTo(
                    dRightCurveX, topY,
                    dRightCurveX, botY,
                    dLeftX, botY
                )
            }
            drawPath(
                path = dPath,
                color = accentColor,
                style = Stroke(
                    width = letterStroke,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // Small glowing AI indicator dot at upper-right shoulder
            val dotCenter = Offset(cx + s * 0.50f, cy - s * 0.46f)
            drawCircle(
                color = HdCyberMint.copy(alpha = 0.45f * glowPulse),
                radius = w * 0.095f,
                center = dotCenter
            )
            drawCircle(
                color = if (isScanning) Color.White else HdCyberMint,
                radius = w * 0.048f,
                center = dotCenter
            )
        }
    }
}
