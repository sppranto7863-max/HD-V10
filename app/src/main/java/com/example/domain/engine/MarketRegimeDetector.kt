package com.example.domain.engine

import com.example.domain.model.Candle
import com.example.domain.model.MarketRegimeType
import com.example.domain.model.RegimeReport
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * V7 Market Regime Detection Engine.
 * Classifies market conditions into Strong Uptrend, Strong Downtrend, Weak Trend,
 * Sideways, Choppy, High/Low Volatility, Volatility Expansion/Contraction,
 * Sudden Spike, Possible Reversal, or Unstable Market using ADX, ATR, Efficiency Ratio,
 * and candle range structure.
 */
object MarketRegimeDetector {

    fun detect(candles: List<Candle>): RegimeReport {
        val c = candles.filter { it.isClosed }
        if (c.size < 20) {
            return RegimeReport(
                primaryRegime = MarketRegimeType.UNSTABLE_MARKET,
                isTradable = false,
                adxValue = null,
                atrRatio = 1.0,
                efficiencyRatio = 0.0,
                reason = "পর্যাপ্ত ক্যান্ডেল নেই (${c.size}/20)"
            )
        }

        val n = c.size
        val closes = c.map { it.close }
        val er = MarketFilters.efficiencyRatio(closes, min(10, n - 1))
        val wickNoise = MarketFilters.wickNoise(c, min(8, n))

        val fastAtr = atr(c, min(5, n - 1))
        val slowAtr = atr(c, min(25, n - 1)).coerceAtLeast(1e-9)
        val atrRatio = fastAtr / slowAtr

        val adx = computeAdx(c, 14)

        val ema9 = emaLast(closes, 9)
        val ema21 = emaLast(closes, 21)
        val ema21Prev = emaLast(closes.dropLast(5), 21)
        val slope = ema21 - ema21Prev
        val sep = ema9 - ema21
        val last = c.last()
        val lastRange = last.totalRange

        // Consecutive streak exhaustion / reversal check
        var streak = 0
        val lastBull = last.isBullish
        for (i in n - 1 downTo 0) {
            if (c[i].isBullish == lastBull) streak++ else break
        }

        val secondaryVolRegime = when {
            atrRatio > 2.1 -> MarketRegimeType.SUDDEN_SPIKE
            atrRatio > 1.35 -> MarketRegimeType.VOLATILITY_EXPANSION
            atrRatio < 0.45 -> MarketRegimeType.LOW_VOLATILITY
            atrRatio < 0.72 -> MarketRegimeType.VOLATILITY_CONTRACTION
            atrRatio > 1.15 -> MarketRegimeType.HIGH_VOLATILITY
            else -> null
        }

        // Priority regime classification
        if (atrRatio > 2.1 || lastRange > 2.6 * slowAtr) {
            return RegimeReport(
                primaryRegime = MarketRegimeType.SUDDEN_SPIKE,
                secondaryRegime = MarketRegimeType.HIGH_VOLATILITY,
                isTradable = false,
                adxValue = adx,
                atrRatio = atrRatio,
                efficiencyRatio = er,
                reason = "হঠাৎ স্পাইক ভলাটিলিটি (ATR Ratio=${fmt(atrRatio)}) — এন্ট্রি ঝুঁকিপূর্ণ"
            )
        }

        if (atrRatio < 0.45) {
            return RegimeReport(
                primaryRegime = MarketRegimeType.LOW_VOLATILITY,
                secondaryRegime = MarketRegimeType.VOLATILITY_CONTRACTION,
                isTradable = false,
                adxValue = adx,
                atrRatio = atrRatio,
                efficiencyRatio = er,
                reason = "মার্কেটে ভলাটিলিটি খুব কম / মৃত অবস্থা"
            )
        }

        if (er < 0.22 || wickNoise > 0.68) {
            val isSideways = abs(sep) < 0.18 * slowAtr
            val primary = if (isSideways) MarketRegimeType.SIDEWAYS else MarketRegimeType.CHOPPY
            return RegimeReport(
                primaryRegime = primary,
                secondaryRegime = secondaryVolRegime,
                isTradable = false,
                adxValue = adx,
                atrRatio = atrRatio,
                efficiencyRatio = er,
                reason = "${primary.label} (ER=${fmt(er)}, Wick=${fmt(wickNoise)}) — পরিষ্কার দিক নেই"
            )
        }

        if (streak >= 6 || er > 0.86) {
            return RegimeReport(
                primaryRegime = MarketRegimeType.POSSIBLE_REVERSAL,
                secondaryRegime = secondaryVolRegime,
                isTradable = false,
                adxValue = adx,
                atrRatio = atrRatio,
                efficiencyRatio = er,
                reason = "অতিরিক্ত টানা মুভ (Streak=$streak, ER=${fmt(er)}) — রিভার্সাল ঝুঁকি"
            )
        }

        val strongAdx = adx == null || adx >= 22.0
        if (sep >= 0.25 * slowAtr && slope > 0.0 && last.close > ema21) {
            val reg = if (strongAdx && er >= 0.34) MarketRegimeType.STRONG_UPTREND else MarketRegimeType.WEAK_TREND
            return RegimeReport(
                primaryRegime = reg,
                secondaryRegime = secondaryVolRegime,
                isTradable = true,
                adxValue = adx,
                atrRatio = atrRatio,
                efficiencyRatio = er,
                reason = "${reg.label} শনাক্ত (ER=${fmt(er)})"
            )
        }

        if (-sep >= 0.25 * slowAtr && slope < 0.0 && last.close < ema21) {
            val reg = if (strongAdx && er >= 0.34) MarketRegimeType.STRONG_DOWNTREND else MarketRegimeType.WEAK_TREND
            return RegimeReport(
                primaryRegime = reg,
                secondaryRegime = secondaryVolRegime,
                isTradable = true,
                adxValue = adx,
                atrRatio = atrRatio,
                efficiencyRatio = er,
                reason = "${reg.label} শনাক্ত (ER=${fmt(er)})"
            )
        }

        return RegimeReport(
            primaryRegime = MarketRegimeType.WEAK_TREND,
            secondaryRegime = secondaryVolRegime,
            isTradable = false,
            adxValue = adx,
            atrRatio = atrRatio,
            efficiencyRatio = er,
            reason = "ট্রেন্ড দুর্বল বা অস্পষ্ট — কনফার্মেশনের জন্য WAIT"
        )
    }

    private fun fmt(v: Double): String = String.format(Locale.US, "%.2f", v)

    private fun atr(c: List<Candle>, p: Int): Double {
        val m = min(p, c.size - 1)
        if (m <= 0) return 0.0
        var sum = 0.0
        for (i in c.size - m until c.size) {
            val pc = c[i - 1].close
            sum += max(c[i].high - c[i].low, max(abs(c[i].high - pc), abs(c[i].low - pc)))
        }
        return sum / m
    }

    private fun emaLast(v: List<Double>, p: Int): Double {
        if (v.isEmpty()) return 0.0
        val k = 2.0 / (p + 1)
        var e = v[0]
        for (i in 1 until v.size) e = v[i] * k + e * (1 - k)
        return e
    }

    private fun computeAdx(candles: List<Candle>, period: Int = 14): Double? {
        if (candles.size < period * 2) return null
        val plusDm = mutableListOf<Double>()
        val minusDm = mutableListOf<Double>()
        val tr = mutableListOf<Double>()
        for (i in 1 until candles.size) {
            val cur = candles[i]
            val prev = candles[i - 1]
            val upMove = cur.high - prev.high
            val downMove = prev.low - cur.low
            plusDm.add(if (upMove > downMove && upMove > 0) upMove else 0.0)
            minusDm.add(if (downMove > upMove && downMove > 0) downMove else 0.0)
            tr.add(max(cur.high - cur.low, max(abs(cur.high - prev.close), abs(cur.low - prev.close))))
        }
        var smoothTr = tr.take(period).sum()
        var smoothPlus = plusDm.take(period).sum()
        var smoothMinus = minusDm.take(period).sum()
        val dxList = mutableListOf<Double>()
        for (i in period until tr.size) {
            smoothTr = smoothTr - (smoothTr / period) + tr[i]
            smoothPlus = smoothPlus - (smoothPlus / period) + plusDm[i]
            smoothMinus = smoothMinus - (smoothMinus / period) + minusDm[i]
            if (smoothTr > 0) {
                val pdi = 100.0 * (smoothPlus / smoothTr)
                val mdi = 100.0 * (smoothMinus / smoothTr)
                val sumDi = pdi + mdi
                if (sumDi > 0) dxList.add(100.0 * abs(pdi - mdi) / sumDi)
            }
        }
        return if (dxList.size >= period) dxList.takeLast(period).average() else dxList.average().takeIf { !it.isNaN() }
    }
}
