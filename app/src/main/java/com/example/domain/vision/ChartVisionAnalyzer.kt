package com.example.domain.vision

import android.graphics.Bitmap
import com.example.domain.model.ChartVisionResult
import com.example.domain.model.SignalDirection
import kotlin.math.abs

/**
 * On-device candlestick reader. Uses [ScreenCandleExtractor] to find real candle bodies / wicks in the
 * captured Bitmap (no invented prices) and summarises them.
 */
object ChartVisionAnalyzer {

    fun analyzeBitmap(bitmap: Bitmap): ChartVisionResult = summarize(bitmap.width, bitmap.height, ScreenCandleExtractor.extract(bitmap))

    fun summarize(width: Int, height: Int, chart: ExtractedChart): ChartVisionResult {
        val c = chart.candles
        val green = c.count { it.close >= it.open }
        val red = c.size - green
        val detected = c.size >= 8

        var up = 0f
        var lo = 0f
        var n = 0
        for (k in c) {
            val r = k.totalRange
            up += (k.upperWick / r).toFloat()
            lo += (k.lowerWick / r).toFloat()
            n++
        }

        val slope = if (c.size >= 6) {
            val third = c.size / 3
            val left = c.take(third).map { it.close }.average()
            val right = c.takeLast(third).map { it.close }.average()
            ((right - left) / height.toDouble()).toFloat().coerceIn(-1f, 1f)
        } else 0f

        val clarity = when {
            !detected -> 0.15f
            c.size >= 18 -> 0.85f
            c.size >= 12 -> 0.68f
            else -> 0.5f
        }
        val hint = when {
            !detected -> SignalDirection.WAIT
            slope > 0.05f && green > red -> SignalDirection.UP
            slope < -0.05f && red > green -> SignalDirection.DOWN
            else -> SignalDirection.WAIT
        }
        return ChartVisionResult(
            chartDetected = detected,
            greenCandleColumns = green,
            redCandleColumns = red,
            detectedBodyCount = c.size,
            avgUpperWickRatio = if (n > 0) up / n else 0f,
            avgLowerWickRatio = if (n > 0) lo / n else 0f,
            visualTrendSlope = slope,
            clarityScore = clarity,
            imageWidth = width,
            imageHeight = height,
            dominantDirectionHint = hint
        )
    }
}
