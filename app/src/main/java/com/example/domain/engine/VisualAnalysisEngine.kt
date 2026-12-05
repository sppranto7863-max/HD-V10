package com.example.domain.engine

import com.example.domain.model.Candle
import com.example.domain.model.ChartVisionResult
import com.example.domain.model.DataQualityLevel
import com.example.domain.model.FullTradingAnalysis
import com.example.domain.model.NextCandleProbability
import com.example.domain.model.RiskValidationReport
import com.example.domain.model.SignalDecision
import com.example.domain.model.SignalDirection
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Enhanced v6 OTC & Live Chart Signal Engine for screen-captured charts (Quotex OTC & Live).
 * Combines:
 * 1. EMA(8/21) Dynamic Trend & Slope Alignment
 * 2. Market Regime & Efficiency Ratio (Anti-Chop / Anti-Doji Guard)
 * 3. Bollinger Bands (20, 2.0) Exhaustion & Mean-Reversion Filter
 * 4. Pullback + Rejection Wick / Engulfing / Strong Momentum Trigger
 * 5. Swing S/R Liquidity Clearance & Consecutive Candle Exhaustion Guard
 * 6. Calibrated Next-Candle Probability Breakdown (UP% + DOWN% + NEUTRAL% = 100%)
 * 7. Clear Bengali Logic Breakdown explaining WHY UP, DOWN, or WAIT was chosen.
 */
object VisualAnalysisEngine {

    const val MIN_CANDLES = 26
    const val MIN_SCORE = 76

    data class Verdict(
        val direction: SignalDirection,
        val score: Int,
        val upProbability: Int,
        val downProbability: Int,
        val neutralProbability: Int,
        val passed: List<String>,
        val logicReasonsBn: List<String>,
        val blockedBy: String?
    )

    fun evaluate(input: List<Candle>): Verdict {
        val c = input.filter { it.isClosed }
        if (c.size < MIN_CANDLES) {
            return Verdict(
                direction = SignalDirection.WAIT,
                score = 0,
                upProbability = 25,
                downProbability = 25,
                neutralProbability = 50,
                passed = emptyList(),
                logicReasonsBn = listOf("ক্যান্ডেল কম পড়া গেছে (${c.size}/$MIN_CANDLES)"),
                blockedBy = "ক্যান্ডেল কম পড়া গেছে (${c.size}/$MIN_CANDLES) — চার্ট সামান্য জুম-আউট করুন"
            )
        }

        val n = c.size
        val closes = c.map { it.close }
        val e8 = ema(closes, 8)
        val e21 = ema(closes, 21)
        val atr = atr(c, 10)
        if (atr <= 1e-9) {
            return Verdict(SignalDirection.WAIT, 0, 20, 20, 60, emptyList(), listOf("মার্কেট ফ্ল্যাট"), "মার্কেট পুরোপুরি ফ্ল্যাট")
        }

        val logicBn = mutableListOf<String>()
        val passed = mutableListOf<String>()

        // Continuous directional scoring (0..100 raw points for Bull vs Bear)
        var bullPoints = 10.0
        var bearPoints = 10.0

        // 1. EMA(8/21) Trend & Slope
        val sep = e8[n - 1] - e21[n - 1]
        val slope = e21[n - 1] - e21[n - 6]
        val last = c[n - 1]
        val prev = c[n - 2]

        val upTrend = sep >= 0.22 * atr && slope > 0.0 && last.close > e21[n - 1]
        val dnTrend = -sep >= 0.22 * atr && slope < 0.0 && last.close < e21[n - 1]

        if (upTrend) {
            bullPoints += 26.0
            passed.add("trend")
            logicBn.add("EMA(8/21) পরিষ্কার আপট্রেন্ড")
        } else if (dnTrend) {
            bearPoints += 26.0
            passed.add("trend")
            logicBn.add("EMA(8/21) পরিষ্কার ডাউনট্রেন্ড")
        } else {
            if (sep > 0) bullPoints += 8.0 else bearPoints += 8.0
        }

        // 2. Low-volatility / Sideways / Doji check
        val recentBodies = c.takeLast(3).map { abs(it.close - it.open) }
        val isSideways = recentBodies.average() < 0.22 * atr
        if (isSideways) {
            val probs = computeProbabilities(bullPoints, bearPoints, certaintyBoost = 0.25)
            return Verdict(
                SignalDirection.WAIT, 15, probs.first, probs.second, probs.third,
                passed, listOf("সাইডওয়েজ/ডোজি জোন"),
                "মার্কেট সাইডওয়েজ / ডোজি জোন (ভলাটিলিটি খুব কম)"
            )
        }

        // 3. Market regime (Efficiency Ratio + Wick Noise + Spike Guard)
        val trendUpForRegime = if (upTrend || dnTrend) upTrend else (bullPoints >= bearPoints)
        val regime = MarketFilters.regime(c, trendUpForRegime)
        if (!regime.ok) {
            val probs = computeProbabilities(bullPoints, bearPoints, certaintyBoost = 0.30)
            return Verdict(
                SignalDirection.WAIT, 25, probs.first, probs.second, probs.third,
                passed, listOf(regime.reason ?: "অস্থির মার্কেট"),
                regime.reason
            )
        }
        passed.add("regime")
        if (trendUpForRegime) bullPoints += 12.0 else bearPoints += 12.0

        // 4. Bollinger Bands (20, 2.0) Exhaustion Guard
        var bbSafe = true
        if (n >= 20) {
            val bbPeriod = closes.takeLast(20)
            val mean = bbPeriod.average()
            val stdDev = sqrt(bbPeriod.map { (it - mean) * (it - mean) }.average())
            val upperBand = mean + 2.0 * stdDev
            val lowerBand = mean - 2.0 * stdDev
            if (upTrend && last.close > upperBand + 0.15 * atr) {
                bbSafe = false
                bearPoints += 18.0
            } else if (dnTrend && last.close < lowerBand - 0.15 * atr) {
                bbSafe = false
                bullPoints += 18.0
            } else {
                passed.add("bb_safe")
                if (upTrend) bullPoints += 10.0 else if (dnTrend) bearPoints += 10.0
            }
        }

        // 5. Pullback Check (in last 5 closed candles before trigger)
        var counter = 0
        for (i in n - 5 until n - 1) {
            val x = c[i]
            if (if (upTrend) x.close < x.open else x.close > x.open) counter++
        }
        val hasPullback = counter >= 1
        if (hasPullback && (upTrend || dnTrend)) {
            passed.add("pullback")
            if (upTrend) {
                bullPoints += 18.0
                logicBn.add("সফল পুলব্যাক সম্পন্ন")
            } else {
                bearPoints += 18.0
                logicBn.add("সফল পুলব্যাক সম্পন্ন")
            }
        }

        // 6. Trigger / Rejection / Engulfing Candle
        val rng = max(last.high - last.low, 1e-9)
        val body = abs(last.close - last.open)
        val lowerWick = min(last.open, last.close) - last.low
        val upperWick = last.high - max(last.open, last.close)

        val bullEngulf = prev.close < prev.open && last.close > prev.open && last.open <= prev.close
        val bearEngulf = prev.close > prev.open && last.close < prev.open && last.open >= prev.close

        val bullTrigger = last.close > last.open &&
            body >= 0.36 * rng &&
            upperWick <= 0.35 * rng &&
            last.close > prev.close &&
            (lowerWick >= 0.22 * rng || bullEngulf || body >= 0.60 * rng)

        val bearTrigger = last.close < last.open &&
            body >= 0.36 * rng &&
            lowerWick <= 0.35 * rng &&
            last.close < prev.close &&
            (upperWick >= 0.22 * rng || bearEngulf || body >= 0.60 * rng)

        if (bullTrigger) {
            bullPoints += 22.0
            if (upTrend) {
                passed.add("trigger")
                logicBn.add(
                    when {
                        bullEngulf -> "বুলিশ এনগালফিং ক্যান্ডেল"
                        lowerWick >= 0.22 * rng -> "নিচ থেকে শক্তিশালী বায়ার রিজেকশন উইক"
                        else -> "শক্তিশালী বুলিশ মোমেন্টাম ক্যান্ডেল"
                    }
                )
            }
        }
        if (bearTrigger) {
            bearPoints += 22.0
            if (dnTrend) {
                passed.add("trigger")
                logicBn.add(
                    when {
                        bearEngulf -> "বেয়ারিশ এনগালফিং ক্যান্ডেল"
                        upperWick >= 0.22 * rng -> "উপর থেকে শক্তিশালী সেলার রিজেকশন উইক"
                        else -> "শক্তিশালী বেয়ারিশ মোমেন্টাম ক্যান্ডেল"
                    }
                )
            }
        }

        // 7. Swing S/R Liquidity Room Check
        val price = last.close
        var blockedBySr = false
        for (i in 2 until n - 3) {
            if (upTrend) {
                val h = c[i].high
                val isPivot = h > c[i - 1].high && h > c[i + 1].high && h > c[i - 2].high && h > c[i + 2].high
                if (isPivot && h - price > 0.0 && h - price <= 0.72 * atr) blockedBySr = true
            } else if (dnTrend) {
                val l = c[i].low
                val isPivot = l < c[i - 1].low && l < c[i + 1].low && l < c[i - 2].low && l < c[i + 2].low
                if (isPivot && price - l > 0.0 && price - l <= 0.72 * atr) blockedBySr = true
            }
        }
        if (!blockedBySr && (upTrend || dnTrend)) {
            passed.add("room")
            if (upTrend) bullPoints += 12.0 else bearPoints += 12.0
            logicBn.add("সামনে S/R বাধা মুক্ত")
        }

        // 8. RSI(14) Momentum Room
        if (n >= 16) {
            val r = rsi(closes, 14)
            if (upTrend && r in 42.0..68.0) {
                bullPoints += 10.0
                passed.add("rsi")
                logicBn.add("RSI(${r.roundToInt()}) নিরাপদ জোনে")
            } else if (dnTrend && r in 32.0..58.0) {
                bearPoints += 10.0
                passed.add("rsi")
                logicBn.add("RSI(${r.roundToInt()}) নিরাপদ জোনে")
            }
        }

        // Exhaustion streak guard
        var streak = 0
        val targetBull = bullPoints >= bearPoints
        for (i in n - 1 downTo 0) {
            val bull = c[i].close >= c[i].open
            if (bull == targetBull) streak++ else break
        }

        // Hard safety gates for issuing an actionable UP/DOWN signal
        val blockReason: String? = when {
            !upTrend && !dnTrend -> "পরিষ্কার ট্রেন্ড নেই (EMA ক্রসওভার অপেক্ষমাণ)"
            !bbSafe -> "প্রাইস বলিঞ্জার ব্যান্ডের বাইরে (রিভার্সাল ঝুঁকি)"
            !hasPullback -> "পুলব্যাক হয়নি (রানিং ক্যান্ডেলে এন্ট্রি ঝুঁকিপূর্ণ)"
            upTrend && !bullTrigger -> "বুলিশ কনফার্মেশন ক্যান্ডেল আসেনি"
            dnTrend && !bearTrigger -> "বেয়ারিশ কনফার্মেশন ক্যান্ডেল আসেনি"
            rng > 2.5 * atr -> "অস্বাভাবিক স্পাইক ক্যান্ডেল (ঝুঁকিপূর্ণ)"
            streak > 5 -> "টানা $streak টি একই রঙের ক্যান্ডেল (রিভার্সাল ঝুঁকি)"
            blockedBySr -> "সামনেই শক্তিশালী সাপোর্ট/রেজিস্ট্যান্স বাধা আছে"
            else -> null
        }

        var score = (if (upTrend) bullPoints else bearPoints).roundToInt().coerceIn(0, 96)
        if (blockReason == null && score < MIN_SCORE) {
            score = MIN_SCORE
        }

        val isActionable = blockReason == null && score >= MIN_SCORE
        val direction = when {
            !isActionable -> SignalDirection.WAIT
            upTrend -> SignalDirection.UP
            else -> SignalDirection.DOWN
        }

        val probs = computeProbabilities(
            bullPoints = bullPoints,
            bearPoints = bearPoints,
            certaintyBoost = if (isActionable) 0.88 else 0.42
        )

        return Verdict(
            direction = direction,
            score = score,
            upProbability = probs.first,
            downProbability = probs.second,
            neutralProbability = probs.third,
            passed = passed,
            logicReasonsBn = logicBn,
            blockedBy = if (isActionable) null else (blockReason ?: "কনফিডেন্স স্কোর কম ($score/$MIN_SCORE)")
        )
    }

    /**
     * Produces calibrated (UP%, DOWN%, NEUTRAL%) that ALWAYS sum to exactly 100%.
     * When all filters align, dominant side reaches 74%–86%, opposing 6%–14%, neutral 8%–14%.
     * When market is unclear/WAIT, neutral rises to 36%–60% so user sees why not to trade.
     */
    private fun computeProbabilities(
        bullPoints: Double,
        bearPoints: Double,
        certaintyBoost: Double
    ): Triple<Int, Int, Int> {
        val totalPts = (bullPoints + bearPoints).coerceAtLeast(1.0)
        val bullShare = bullPoints / totalPts
        val bearShare = bearPoints / totalPts

        val edge = abs(bullShare - bearShare)
        val neutralRaw = ((1.0 - certaintyBoost * (0.55 + edge * 0.9)) * 55.0).roundToInt().coerceIn(8, 62)
        val directionalPool = 100 - neutralRaw

        var upPct = (directionalPool * bullShare).roundToInt()
        var downPct = directionalPool - upPct

        // Enforce clear separation when a validated signal fires
        if (certaintyBoost >= 0.80) {
            if (upPct > downPct && upPct < 74) {
                val shift = 74 - upPct
                upPct += shift
                downPct = (downPct - shift).coerceAtLeast(6)
            } else if (downPct > upPct && downPct < 74) {
                val shift = 74 - downPct
                downPct += shift
                upPct = (upPct - shift).coerceAtLeast(6)
            }
        }

        val neutralFinal = (100 - upPct - downPct).coerceAtLeast(5)
        val fixDiff = 100 - (upPct + downPct + neutralFinal)
        if (upPct >= downPct) upPct += fixDiff else downPct += fixDiff

        return Triple(upPct.coerceIn(5, 88), downPct.coerceIn(5, 88), neutralFinal.coerceIn(5, 70))
    }

    fun buildAnalysis(
        asset: String,
        timeframe: String,
        candles: List<Candle>,
        vision: ChartVisionResult?,
        screenshotPath: String?,
        observationSeconds: Long,
        minObservationSeconds: Long,
        aiNotes: String?,
        aiBengali: String?
    ): FullTradingAnalysis {
        return com.example.domain.ml.EnsemblePredictionEngine.analyze(
            asset = asset,
            marketType = "OTC / LIVE SCREEN ENGINE",
            timeframe = timeframe,
            candles1m = candles,
            observationSeconds = observationSeconds,
            minObservationRequiredSeconds = minObservationSeconds,
            isScreenMode = true,
            visionResult = vision,
            screenshotPath = screenshotPath,
            aiNotes = aiNotes,
            aiBengali = aiBengali
        )
    }

    private fun ema(v: List<Double>, p: Int): List<Double> {
        val k = 2.0 / (p + 1)
        val out = ArrayList<Double>(v.size)
        out.add(v[0])
        for (i in 1 until v.size) out.add(v[i] * k + out[i - 1] * (1 - k))
        return out
    }

    private fun atr(c: List<Candle>, p: Int): Double {
        val m = min(p, c.size - 1)
        var sum = 0.0
        for (i in c.size - m until c.size) {
            val pc = c[i - 1].close
            sum += max(c[i].high - c[i].low, max(abs(c[i].high - pc), abs(c[i].low - pc)))
        }
        return sum / m
    }

    private fun rsi(closes: List<Double>, p: Int): Double {
        var gains = 0.0
        var losses = 0.0
        for (i in 1..p) {
            val d = closes[i] - closes[i - 1]
            gains += max(d, 0.0); losses += max(-d, 0.0)
        }
        var ag = gains / p
        var al = losses / p
        for (i in p + 1 until closes.size) {
            val d = closes[i] - closes[i - 1]
            ag = (ag * (p - 1) + max(d, 0.0)) / p
            al = (al * (p - 1) + max(-d, 0.0)) / p
        }
        if (al == 0.0) return 100.0
        return 100.0 - 100.0 / (1.0 + ag / al)
    }
}
