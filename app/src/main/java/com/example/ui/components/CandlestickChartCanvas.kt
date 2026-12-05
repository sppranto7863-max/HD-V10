package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.engine.TechnicalAnalysisEngine
import com.example.domain.model.Candle
import com.example.ui.theme.HdBearishRed
import com.example.ui.theme.HdCyberMint
import com.example.ui.theme.HdNeonGreen
import com.example.ui.theme.HdObsidianBlack
import com.example.ui.theme.HdTextMuted
import com.example.ui.theme.HdTextSecondary
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Interactive trading candlestick chart canvas with dark grid, price axis,
 * time axis, EMA-9/EMA-20 overlays, current price tag, and moving green
 * scanning laser line when HD AI is scanning.
 */
@Composable
fun CandlestickChartCanvas(
    candles: List<Candle>,
    isScanning: Boolean,
    showEmaOverlay: Boolean = true,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val infiniteTransition = rememberInfiniteTransition(label = "scan_line")
    val scanProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_y"
    )

    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                colors = listOf(Color(0xFF0A141D), HdObsidianBlack, Color(0xFF07110C))
            )
        )
    ) {
        if (candles.isEmpty()) {
            Text(
                text = "Waiting for live market candlesticks...",
                color = HdTextSecondary,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp)
            )
        } else {
            val visibleCandles = candles.takeLast(46)
            val closes = candles.map { it.close }
            val ema9All = TechnicalAnalysisEngine.calculateEmaSeries(closes, 9)
            val ema20All = TechnicalAnalysisEngine.calculateEmaSeries(closes, 20)
            val offsetIdx = (candles.size - visibleCandles.size).coerceAtLeast(0)

            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val rightAxisWidth = 76.dp.toPx()
                val bottomAxisHeight = 24.dp.toPx()
                val chartW = (w - rightAxisWidth).coerceAtLeast(40f)
                val chartH = (h - bottomAxisHeight).coerceAtLeast(40f)

                val minLow = visibleCandles.minOf { it.low }
                val maxHigh = visibleCandles.maxOf { it.high }
                val pad = ((maxHigh - minLow) * 0.12).coerceAtLeast(1e-6)
                val pMin = minLow - pad
                val pMax = maxHigh + pad
                val pRange = (pMax - pMin).coerceAtLeast(1e-8)

                fun priceToY(p: Double): Float {
                    return (chartH - ((p - pMin) / pRange * chartH)).toFloat()
                }

                // Grid lines & right price labels
                val gridRows = 5
                val gridColor = Color(0xFF1B2E25)
                for (r in 0..gridRows) {
                    val y = chartH * (r.toFloat() / gridRows)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(chartW, y),
                        strokeWidth = 1f
                    )
                    val priceVal = pMax - (pRange * r / gridRows)
                    val priceLabel = if (priceVal > 100) "%.2f".format(priceVal) else "%.5f".format(priceVal)
                    val measured = textMeasurer.measure(
                        text = priceLabel,
                        style = TextStyle(
                            color = HdTextMuted,
                            fontSize = 9.sp,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    )
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(chartW + 6.dp.toPx(), (y - measured.size.height / 2f).coerceIn(0f, chartH - measured.size.height))
                    )
                }

                // Vertical grid + bottom time labels
                val stepCols = maxOf(1, visibleCandles.size / 4)
                val slotW = chartW / visibleCandles.size.toFloat()
                val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                for (i in visibleCandles.indices step stepCols) {
                    val x = i * slotW + slotW / 2f
                    drawLine(
                        color = gridColor.copy(alpha = 0.65f),
                        start = Offset(x, 0f),
                        end = Offset(x, chartH),
                        strokeWidth = 1f
                    )
                    val timeLabel = timeFmt.format(Date(visibleCandles[i].openTimeMs))
                    val tm = textMeasurer.measure(
                        text = timeLabel,
                        style = TextStyle(
                            color = HdTextMuted,
                            fontSize = 9.sp,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    )
                    drawText(
                        textLayoutResult = tm,
                        topLeft = Offset((x - tm.size.width / 2f).coerceIn(0f, chartW - tm.size.width), chartH + 4.dp.toPx())
                    )
                }

                // Candlesticks
                val bodyW = (slotW * 0.64f).coerceIn(3f, 18.dp.toPx())
                visibleCandles.forEachIndexed { idx, c ->
                    val cx = idx * slotW + slotW / 2f
                    val color = if (c.isBullish) Color(0xFF00E676) else HdBearishRed
                    val yHigh = priceToY(c.high)
                    val yLow = priceToY(c.low)
                    val yOpen = priceToY(c.open)
                    val yClose = priceToY(c.close)

                    // Wick
                    drawLine(
                        color = color,
                        start = Offset(cx, yHigh),
                        end = Offset(cx, yLow),
                        strokeWidth = 1.6.dp.toPx()
                    )

                    // Body
                    val top = minOf(yOpen, yClose)
                    val bodyH = kotlin.math.abs(yClose - yOpen).coerceAtLeast(2.dp.toPx())
                    drawRect(
                        color = color,
                        topLeft = Offset(cx - bodyW / 2f, top),
                        size = Size(bodyW, bodyH)
                    )
                }

                // EMA 9 and EMA 20 overlays
                if (showEmaOverlay && ema9All.size == candles.size && ema20All.size == candles.size) {
                    var prev9: Offset? = null
                    var prev20: Offset? = null
                    for (i in visibleCandles.indices) {
                        val cx = i * slotW + slotW / 2f
                        val e9 = ema9All[offsetIdx + i]
                        val e20 = ema20All[offsetIdx + i]
                        if (!e9.isNaN()) {
                            val pt = Offset(cx, priceToY(e9))
                            prev9?.let { drawLine(HdCyberMint.copy(alpha = 0.85f), it, pt, strokeWidth = 1.5.dp.toPx()) }
                            prev9 = pt
                        }
                        if (!e20.isNaN()) {
                            val pt = Offset(cx, priceToY(e20))
                            prev20?.let { drawLine(Color(0xFFFFB300).copy(alpha = 0.85f), it, pt, strokeWidth = 1.5.dp.toPx()) }
                            prev20 = pt
                        }
                    }
                }

                // Current live price horizontal dashed line + pill
                val lastPrice = visibleCandles.last().close
                val curY = priceToY(lastPrice)
                drawLine(
                    color = Color(0xFF2196F3),
                    start = Offset(0f, curY),
                    end = Offset(chartW, curY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                )
                val priceStr = if (lastPrice > 100) "%.2f".format(lastPrice) else "%.5f".format(lastPrice)
                val pillLayout = textMeasurer.measure(
                    text = priceStr,
                    style = TextStyle(
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                )
                drawRoundRect(
                    color = Color(0xFF1976D2),
                    topLeft = Offset(chartW + 2.dp.toPx(), curY - 10.dp.toPx()),
                    size = Size(rightAxisWidth - 4.dp.toPx(), 20.dp.toPx()),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
                )
                drawText(
                    textLayoutResult = pillLayout,
                    topLeft = Offset(chartW + 6.dp.toPx(), curY - pillLayout.size.height / 2f)
                )

                // Moving green scanning laser line during active scan
                if (isScanning) {
                    val laserY = scanProgress * chartH
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                HdNeonGreen.copy(alpha = 0.28f),
                                HdNeonGreen.copy(alpha = 0.7f),
                                HdNeonGreen.copy(alpha = 0.28f),
                                Color.Transparent
                            ),
                            startY = laserY - 28.dp.toPx(),
                            endY = laserY + 28.dp.toPx()
                        ),
                        topLeft = Offset(0f, (laserY - 28.dp.toPx()).coerceAtLeast(0f)),
                        size = Size(w, 56.dp.toPx())
                    )
                    drawLine(
                        color = HdNeonGreen,
                        start = Offset(0f, laserY),
                        end = Offset(w, laserY),
                        strokeWidth = 2.5.dp.toPx()
                    )
                }
            }
        }
    }
}
