package com.example.domain.engine

import com.example.domain.model.Candle
import com.example.domain.model.CandlePatternHit
import com.example.domain.model.PriceActionReport
import com.example.domain.model.SignalDirection
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * V7 Advanced Candle Pattern Recognition Engine.
 * Verifies 15+ candlestick formations with exact candle location, body-to-wick ratio,
 * and ATR-normalized range comparison. Never invents unverified patterns.
 */
object AdvancedCandlePatternEngine {

    fun analyze(candles: List<Candle>): PriceActionReport {
        val c = candles.filter { it.isClosed }
        if (c.size < 4) {
            return PriceActionReport(
                patterns = listOf("Insufficient closed bars"),
                detectedPatterns = emptyList(),
                consecutiveBullish = 0,
                consecutiveBearish = 0,
                rejectionType = "None",
                momentumState = "Unknown",
                exhaustionDetected = false,
                bullishScore = 0.0,
                bearishScore = 0.0
            )
        }

        val n = c.size
        val last = c[n - 1]
        val prev = c[n - 2]
        val prev2 = c[n - 3]
        val atr = computeAtr(c, min(14, n - 1)).coerceAtLeast(1e-9)

        val hits = mutableListOf<CandlePatternHit>()
        var bull = 0.0
        var bear = 0.0

        val bodyRatio = last.bodySize / last.totalRange
        val upperWickRatio = last.upperWick / last.totalRange
        val lowerWickRatio = last.lowerWick / last.totalRange
        val rangeToAtr = last.totalRange / atr

        fun addHit(name: String, bias: SignalDirection, idx: Int, loc: String, conf: Double, pts: Double) {
            hits.add(
                CandlePatternHit(
                    name = name,
                    bias = bias,
                    candleIndex = idx,
                    locationLabel = loc,
                    bodyToWickRatio = last.bodyToWickRatio,
                    rangeToAtrRatio = rangeToAtr,
                    confidence = conf
                )
            )
            if (bias == SignalDirection.UP) bull += pts
            if (bias == SignalDirection.DOWN) bear += pts
        }

        // 1. Bullish / Bearish Engulfing
        if (!prev.isBullish && last.isBullish && last.open <= prev.close && last.close >= prev.open && last.bodySize > prev.bodySize * 1.05) {
            addHit("Bullish Engulfing", SignalDirection.UP, n - 1, "Last Closed Bar (#${n - 1})", 0.84, 18.0)
        } else if (prev.isBullish && !last.isBullish && last.open >= prev.close && last.close <= prev.open && last.bodySize > prev.bodySize * 1.05) {
            addHit("Bearish Engulfing", SignalDirection.DOWN, n - 1, "Last Closed Bar (#${n - 1})", 0.84, 18.0)
        }

        // 2. Morning Star & Evening Star (3-candle patterns)
        val prevSmallBody = prev.bodySize <= prev2.bodySize * 0.45
        if (!prev2.isBullish && prev2.bodySize > 0.5 * atr && prevSmallBody && last.isBullish && last.close > (prev2.open + prev2.close) / 2.0) {
            addHit("Morning Star", SignalDirection.UP, n - 1, "3-Bar Reversal (#${n - 3}..#${n - 1})", 0.86, 20.0)
        }
        if (prev2.isBullish && prev2.bodySize > 0.5 * atr && prevSmallBody && !last.isBullish && last.close < (prev2.open + prev2.close) / 2.0) {
            addHit("Evening Star", SignalDirection.DOWN, n - 1, "3-Bar Reversal (#${n - 3}..#${n - 1})", 0.86, 20.0)
        }

        // 3. Hammer / Pin Bar (Bullish Rejection) & Shooting Star (Bearish Rejection)
        val recentLow = c.takeLast(8).minOf { it.low }
        val recentHigh = c.takeLast(8).maxOf { it.high }
        var rejectionType = "Balanced"

        if (lowerWickRatio >= 0.56 && bodyRatio <= 0.30 && upperWickRatio <= 0.16) {
            val atSwingLow = last.low <= recentLow + 0.15 * atr
            val label = if (atSwingLow) "Hammer (Swing Low Rejection)" else "Bullish Pin Bar"
            addHit(label, SignalDirection.UP, n - 1, if (atSwingLow) "Swing Low Zone" else "Pullback Bar", 0.80, 15.0)
            rejectionType = "Strong Lower Wick Rejection (${(lowerWickRatio * 100).toInt()}%)"
        } else if (upperWickRatio >= 0.56 && bodyRatio <= 0.30 && lowerWickRatio <= 0.16) {
            val atSwingHigh = last.high >= recentHigh - 0.15 * atr
            val label = if (atSwingHigh) "Shooting Star (Swing High Rejection)" else "Bearish Pin Bar"
            addHit(label, SignalDirection.DOWN, n - 1, if (atSwingHigh) "Swing High Zone" else "Pullback Bar", 0.80, 15.0)
            rejectionType = "Strong Upper Wick Rejection (${(upperWickRatio * 100).toInt()}%)"
        } else if (lowerWickRatio >= 0.34 && last.isBullish) {
            addHit("Long Lower Wick Rejection", SignalDirection.UP, n - 1, "Last Closed Bar", 0.68, 8.0)
            rejectionType = "Lower Wick Buying Pressure"
        } else if (upperWickRatio >= 0.34 && !last.isBullish) {
            addHit("Long Upper Wick Rejection", SignalDirection.DOWN, n - 1, "Last Closed Bar", 0.68, 8.0)
            rejectionType = "Upper Wick Selling Pressure"
        }

        // 4. Inside Bar & Outside Bar
        if (last.high < prev.high && last.low > prev.low) {
            addHit("Inside Bar (Compression)", SignalDirection.WAIT, n - 1, "Inside Bar #${n - 2}", 0.72, 0.0)
        } else if (last.high > prev.high && last.low < prev.low && hits.none { it.name.contains("Engulfing") }) {
            val bias = if (last.isBullish) SignalDirection.UP else SignalDirection.DOWN
            addHit("Outside Bar Expansion", bias, n - 1, "Expanding Range Bar", 0.74, 10.0)
        }

        // 5. Doji
        if (bodyRatio <= 0.11) {
            addHit("Doji (Indecision)", SignalDirection.WAIT, n - 1, "Last Closed Bar", 0.85, 0.0)
            rejectionType = "Indecision Doji"
        }

        // 6. Strong Bullish / Bearish Momentum Candle (ATR verified)
        if (bodyRatio >= 0.68 && rangeToAtr in 0.85..2.35) {
            if (last.isBullish) {
                addHit("Strong Bullish Momentum Candle", SignalDirection.UP, n - 1, "Body ${(bodyRatio * 100).toInt()}% • ${"%.1f".format(rangeToAtr)}x ATR", 0.81, 13.0)
            } else {
                addHit("Strong Bearish Momentum Candle", SignalDirection.DOWN, n - 1, "Body ${(bodyRatio * 100).toInt()}% • ${"%.1f".format(rangeToAtr)}x ATR", 0.81, 13.0)
            }
        }

        // 7. Consecutive Candle Pattern & Exhaustion
        var consBull = 0
        for (i in n - 1 downTo 0) if (c[i].isBullish) consBull++ else break
        var consBear = 0
        for (i in n - 1 downTo 0) if (!c[i].isBullish) consBear++ else break

        if (consBull == 3) {
            addHit("Three Consecutive Bullish (3 Soldiers)", SignalDirection.UP, n - 1, "Bars #${n - 3}..#${n - 1}", 0.75, 8.0)
        } else if (consBear == 3) {
            addHit("Three Consecutive Bearish (3 Crows)", SignalDirection.DOWN, n - 1, "Bars #${n - 3}..#${n - 1}", 0.75, 8.0)
        }

        val exhaustion = (consBull >= 5) || (consBear >= 5) || (rangeToAtr > 2.55)
        if (exhaustion) {
            addHit("Exhaustion / Over-Extension Warning", SignalDirection.WAIT, n - 1, "Streak=${max(consBull, consBear)} • ${"%.1f".format(rangeToAtr)}x ATR", 0.82, 0.0)
        }

        val momentumState = when {
            exhaustion -> "Exhausted / Over-Extended"
            last.bodySize > 0.75 * atr && last.isBullish && prev.isBullish -> "Strong Bullish Expansion"
            last.bodySize > 0.75 * atr && !last.isBullish && !prev.isBullish -> "Strong Bearish Expansion"
            last.bodySize < 0.30 * atr && prev.bodySize < 0.30 * atr -> "Low Momentum Compression"
            else -> "Balanced Flow"
        }

        val names = if (hits.isEmpty()) listOf("Standard Price Action Bar") else hits.map { it.name }

        return PriceActionReport(
            patterns = names,
            detectedPatterns = hits,
            consecutiveBullish = consBull,
            consecutiveBearish = consBear,
            rejectionType = rejectionType,
            momentumState = momentumState,
            exhaustionDetected = exhaustion,
            bullishScore = bull,
            bearishScore = bear
        )
    }

    private fun computeAtr(c: List<Candle>, p: Int): Double {
        if (c.size <= 1 || p <= 0) return 0.0
        var sum = 0.0
        for (i in c.size - p until c.size) {
            val pc = c[i - 1].close
            sum += max(c[i].high - c[i].low, max(abs(c[i].high - pc), abs(c[i].low - pc)))
        }
        return sum / p
    }
}
