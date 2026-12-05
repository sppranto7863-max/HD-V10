package com.example.domain.engine

import com.example.domain.model.AcTraderResult
import com.example.domain.model.Candle
import com.example.domain.model.SignalDirection
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * V9.5 - AC Trader rule logic (Kotlin port of the supplied Python engine) working on V8.1 candles.
 * Output: UP / DOWN / WAIT (WAIT == AC "AVOID"). Rule-based estimate, never a guarantee.
 */
object AcTraderEngine {

    private const val MIN_GAP_RATIO = 0.0012
    private const val MAX_LOSS_STREAK_CAUTION = 2

    private fun body(c: Candle) = abs(c.close - c.open)
    private fun range(c: Candle) = max(c.high - c.low, 1e-9)
    private fun isDoji(c: Candle) = body(c) / range(c) < 0.18

    private fun streak(candles: List<Candle>, lookback: Int = 4): Pair<String, Int> {
        val recent = candles.takeLast(lookback)
        if (recent.isEmpty()) return "NEUTRAL" to 0
        val up = recent.count { it.close > it.open }
        val down = recent.count { it.close < it.open }
        if (down >= max(2, recent.size - 1)) return "DOWN" to down
        if (up >= max(2, recent.size - 1)) return "UP" to up
        return "NEUTRAL" to 0
    }

    private fun momentum(candles: List<Candle>): Double {
        val r = candles.takeLast(5)
        var num = 0.0
        var den = 0.0
        r.forEachIndexed { i, k ->
            val w = (i + 1).toDouble()
            val dir = when {
                k.close > k.open -> 1.0
                k.close < k.open -> -1.0
                else -> 0.0
            }
            num += w * dir * (body(k) / range(k))
            den += w
        }
        return if (den == 0.0) 0.0 else num / den
    }

    private fun hasGapSpace(price: Double, target: Double?, up: Boolean): Boolean {
        if (price <= 0.0) return false
        if (target == null) return true
        if (up && target > price) return (target - price) / price >= MIN_GAP_RATIO
        if (!up && target < price) return (price - target) / price >= MIN_GAP_RATIO
        return false
    }

    private fun pct(scoreUp: Int, scoreDown: Int, m: Double): Int =
        (50.0 + (scoreUp - scoreDown) * 0.35 + m * 12.0).coerceIn(8.0, 92.0).roundToInt()

    private fun wait(conf: Int, risk: String, reasons: List<String>, up: Int) =
        AcTraderResult(SignalDirection.WAIT, conf, "NONE", risk, reasons, up, 100 - up)

    /**
     * @param candles recent candles, oldest first, last one = latest
     * @param isOtc   OTC market? (enables OTC trap logic)
     */
    fun evaluate(candles: List<Candle>, isOtc: Boolean, consecutiveLosses: Int = 0): AcTraderResult? {
        if (candles.size < 3) return null
        val window = candles.takeLast(30)
        val last = window.last()
        val prev = window[window.size - 2]
        val price = last.close
        val m = momentum(window)
        val reasons = mutableListOf<String>()

        // Auto levels: nearest swing high / low of the recent window
        val resistance = window.maxOf { it.high }
        val support = window.minOf { it.low }

        // OTC trap = last candle is mostly a wick (bait)
        val lowerWick = min(last.open, last.close) - last.low
        val upperWick = last.high - max(last.open, last.close)
        val otcTrap = isOtc && (lowerWick > body(last) * 1.5 || upperWick > body(last) * 1.5)

        if (isDoji(last)) {
            return wait(25, "HIGH", listOf("Doji / indecision candle."), pct(0, 0, m))
        }

        var expiry = "1m"
        var risk = "MEDIUM"
        var penalty = 0
        if (consecutiveLosses >= MAX_LOSS_STREAK_CAUTION) {
            expiry = "3m"; risk = "HIGH"; penalty += 15
            reasons += "Loss streak ($consecutiveLosses): stricter setup, no revenge trading."
        }

        val (trend, streakLen) = streak(window)
        var up = 0
        var down = 0
        var usedTrend = false
        var usedTrap = false
        var usedLevel = false

        if (trend == "DOWN" && streakLen >= 2) {
            if (last.close > last.open && body(last) < body(prev)) {
                down += 30; usedTrend = true; reasons += "Weak green counter-candle in bearish momentum."
            } else if (last.close < last.open) {
                down += 35; usedTrend = true; reasons += "Bearish momentum streak continues."
            }
        }
        if (trend == "UP" && streakLen >= 2) {
            if (last.close < last.open && body(last) < body(prev)) {
                up += 30; usedTrend = true; reasons += "Weak red counter-candle in bullish momentum."
            } else if (last.close > last.open) {
                up += 35; usedTrend = true; reasons += "Bullish momentum streak continues."
            }
        }

        if (otcTrap) {
            if (lowerWick > body(last) * 1.5 && last.close > last.open) {
                down += 25; usedTrap = true; reasons += "OTC lower-wick bait: possible trap."
            } else if (upperWick > body(last) * 1.5 && last.close < last.open) {
                up += 25; usedTrap = true; reasons += "OTC upper-wick bait: possible trap."
            }
        }

        if (price >= resistance * 0.9995) {
            if (!otcTrap && last.close < last.open) {
                down += 25; usedLevel = true; reasons += "At resistance with bearish rejection."
            } else if (otcTrap) {
                up += 15; usedTrap = true; reasons += "OTC trap at resistance: breakout/trap continuation."
            }
        }
        if (price <= support * 1.0005) {
            if (!otcTrap && last.close > last.open) {
                up += 25; usedLevel = true; reasons += "At support with bullish reaction."
            } else if (otcTrap) {
                down += 15; usedTrap = true; reasons += "OTC trap at support: breakdown/trap continuation."
            }
        }

        val p = pct(up, down, m)
        if (up == down) return wait(30, "HIGH", reasons + "No clear edge (50-50).", p)

        val goUp = up > down
        // Gap space: only measured against a level that is actually ahead of price
        val target = if (goUp) resistance else support
        val levelAhead = if (goUp) target > price else target < price
        if (levelAhead && !hasGapSpace(price, target, goUp)) {
            return wait(35, "MEDIUM", reasons + "Not enough room toward target.", p)
        }

        val conf = (max(up, down) + 35 - penalty).coerceIn(10, 85)
        if (conf < 55) return wait(conf, "HIGH", reasons + "Confidence too low, wait for cleaner setup.", p)
        if (conf >= 70 && consecutiveLosses == 0) risk = "LOW"

        val upFinal = if (goUp) max(p, 55) else min(p, 45)
        return AcTraderResult(
            if (goUp) SignalDirection.UP else SignalDirection.DOWN,
            conf, expiry, risk, reasons, upFinal, 100 - upFinal,
            setupTag = when {
                usedTrap -> "OTC_TRAP"
                usedTrend -> "TREND"
                usedLevel -> "SR_LEVEL"
                else -> "MIXED"
            }
        )
    }
}
