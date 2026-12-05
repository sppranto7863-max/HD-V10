package com.example.domain.engine

import com.example.domain.model.Candle
import com.example.domain.model.MultiTimeframeReport
import com.example.domain.model.SignalDirection
import com.example.domain.model.TimeframeBias
import kotlin.math.min

/**
 * V7 Multi-Timeframe Confirmation Engine.
 * Evaluates available 30s, 1m, 5m, 15m, and 30m series without ever inventing
 * unavailable timeframe data. Detects higher-TF vs lower-TF alignment, conflict,
 * and reversal warnings.
 */
object MultiTimeframeConfirmationEngine {

    fun evaluate(
        candles1m: List<Candle>,
        candles5m: List<Candle> = emptyList(),
        candles15m: List<Candle> = emptyList(),
        candles30m: List<Candle> = emptyList(),
        candles30s: List<Candle> = emptyList()
    ): MultiTimeframeReport {
        val c1 = candles1m.filter { it.isClosed }
        val derived5m = if (candles5m.size >= 12) candles5m else TechnicalAnalysisEngine.aggregateCandles(c1, 5)
        val derived15m = if (candles15m.size >= 10) candles15m else TechnicalAnalysisEngine.aggregateCandles(c1, 15)
        val derived30m = if (candles30m.size >= 8) candles30m else TechnicalAnalysisEngine.aggregateCandles(c1, 30)

        val tf30s = biasFor("30S", candles30s, minBars = 12)
        val tf1m = biasFor("1M", c1, minBars = 12)
        val tf5m = biasFor("5M", derived5m, minBars = 10)
        val tf15m = biasFor("15M", derived15m, minBars = 8)
        val tf30m = biasFor("30M", derived30m, minBars = 8)

        val available = listOf(tf30s, tf1m, tf5m, tf15m, tf30m).filter { it.available }
        val bullCount = available.count { it.direction == SignalDirection.UP }
        val bearCount = available.count { it.direction == SignalDirection.DOWN }

        val higherTf = listOf(tf15m, tf30m, tf5m).firstOrNull { it.available && it.direction != SignalDirection.WAIT }
        val currentTf = tf1m

        val conflict = (bullCount > 0 && bearCount > 0) ||
            (higherTf != null && currentTf.available && currentTf.direction != SignalDirection.WAIT && higherTf.direction != currentTf.direction)

        val reversalWarn = higherTf != null && currentTf.available &&
            higherTf.direction != SignalDirection.WAIT &&
            currentTf.direction != SignalDirection.WAIT &&
            higherTf.direction != currentTf.direction

        val summary = when {
            available.isEmpty() -> "No Multi-Timeframe Data"
            conflict -> "MTF Conflict (Higher TF ${higherTf?.direction?.name ?: "MIXED"} vs 1M ${currentTf.direction.name})"
            bullCount >= 2 && bearCount == 0 -> "Bullish Alignment ($bullCount/${available.size} TFs)"
            bearCount >= 2 && bullCount == 0 -> "Bearish Alignment ($bearCount/${available.size} TFs)"
            else -> "Partial / Neutral Alignment"
        }

        return MultiTimeframeReport(
            tf15m = tf15m,
            tf5m = tf5m,
            tf1m = tf1m,
            tf30s = tf30s,
            tf30m = tf30m,
            alignedBullishCount = bullCount,
            alignedBearishCount = bearCount,
            alignmentSummary = summary,
            hasConflict = conflict,
            reversalWarning = reversalWarn
        )
    }

    private fun biasFor(label: String, series: List<Candle>, minBars: Int): TimeframeBias {
        if (series.size < minBars) {
            return TimeframeBias(
                timeframe = label,
                direction = SignalDirection.WAIT,
                available = false,
                detail = "Unavailable (${series.size}/$minBars bars)"
            )
        }
        val closes = series.map { it.close }
        val ema9 = TechnicalAnalysisEngine.calculateEmaSeries(closes, 9).lastOrNull() ?: closes.last()
        val ema20 = TechnicalAnalysisEngine.calculateEmaSeries(closes, min(20, closes.size)).lastOrNull() ?: closes.first()
        val last = closes.last()
        return when {
            !ema9.isNaN() && !ema20.isNaN() && last > ema9 && ema9 > ema20 ->
                TimeframeBias(label, SignalDirection.UP, true, "Bullish EMA(9>20)")
            !ema9.isNaN() && !ema20.isNaN() && last < ema9 && ema9 < ema20 ->
                TimeframeBias(label, SignalDirection.DOWN, true, "Bearish EMA(9<20)")
            else ->
                TimeframeBias(label, SignalDirection.WAIT, true, "Consolidating / Mixed")
        }
    }
}
