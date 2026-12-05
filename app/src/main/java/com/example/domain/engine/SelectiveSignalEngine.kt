package com.example.domain.engine

import com.example.domain.model.Candle
import com.example.domain.model.SignalDirection
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Strict "only when everything lines up" signal gate (trend + 5m confirmation + pullback to EMA20
 * + rejection/engulfing trigger candle + support/resistance confluence + RSI room).
 * Mirrors tools/backtest.py line by line, so the Python backtester measures THIS logic.
 * It never claims certainty: a signal means "all conditions met", not "guaranteed win".
 */
data class SelectiveSignal(
    val direction: SignalDirection,
    val score: Int,
    val passed: List<String>,
    val blockedBy: String?,
    val bengaliNote: String
)

object SelectiveSignalEngine {

    const val MIN_SCORE = 85
    private const val MIN_CANDLES = 150

    fun evaluate(input: List<Candle>): SelectiveSignal {
        val c = input.filter { it.isClosed }
        if (c.size < MIN_CANDLES) return wait("ক্যান্ডেল কম (${c.size}/$MIN_CANDLES)", 0, emptyList())

        val closes = c.map { it.close }
        val e20 = emaSeries(closes, 20)
        val e50 = emaSeries(closes, 50)
        val a = atrLast(c, 14)
        if (a <= 0.0) return wait("মার্কেট ফ্ল্যাট", 0, emptyList())

        val n = c.size
        val last = c[n - 1]
        val prev = c[n - 2]
        val price = last.close
        val sep = e20[n - 1] - e50[n - 1]
        val slope = e50[n - 1] - e50[n - 11]
        val up = sep >= 0.35 * a && slope > 0.0 && price > e50[n - 1]
        val dn = -sep >= 0.35 * a && slope < 0.0 && price < e50[n - 1]
        if (!up && !dn) return wait("পরিষ্কার ট্রেন্ড নেই", 0, emptyList())

        val dir = if (up) SignalDirection.UP else SignalDirection.DOWN
        val s = if (up) 1.0 else -1.0
        val passed = mutableListOf("trend")
        var score = 20

        val regime = MarketFilters.regime(c, up)
        if (!regime.ok) return wait(regime.reason ?: "মার্কেট রিজিম ঠিক নেই", score, passed)
        passed.add("regime")

        // 5m confirmation (EMA9 vs EMA21 on 5-minute candles)
        val h = aggregate(c, 5)
        val hc = h.map { it.close }
        if (hc.size < 22) return wait("৫মি ডেটা কম", score, passed)
        val h9 = emaSeries(hc, 9).last()
        val h21 = emaSeries(hc, 21).last()
        if (s * (h9 - h21) <= 0.0) return wait("৫ মিনিটের ট্রেন্ড মিলছে না", score, passed)
        score += 15
        passed.add("5m")

        // pullback toward EMA20
        var counter = 0
        for (i in n - 5 until n - 1) {
            val x = c[i]
            val against = if (up) x.close < x.open else x.close > x.open
            if (against) counter++
        }
        var touched = false
        for (i in n - 5 until n) {
            val x = c[i]
            if (up && x.low <= e20[n - 1] + 0.5 * a) touched = true
            if (!up && x.high >= e20[n - 1] - 0.5 * a) touched = true
        }
        if (counter < 1 || !touched) return wait("পুলব্যাক হয়নি", score, passed)
        score += 15
        passed.add("pullback")

        // trigger candle
        val rng = max(last.high - last.low, 1e-12)
        val body = abs(last.close - last.open)
        val trigger: Boolean
        if (up) {
            val wick = min(last.open, last.close) - last.low
            val bull = last.close > last.open
            val engulf = prev.close < prev.open && last.close > prev.open && last.open <= prev.close
            trigger = bull && body >= 0.35 * rng && last.close > prev.close &&
                last.close > e20[n - 1] && (wick >= 0.25 * rng || engulf)
        } else {
            val wick = last.high - max(last.open, last.close)
            val bear = last.close < last.open
            val engulf = prev.close > prev.open && last.close < prev.open && last.open >= prev.close
            trigger = bear && body >= 0.35 * rng && last.close < prev.close &&
                last.close < e20[n - 1] && (wick >= 0.25 * rng || engulf)
        }
        if (!trigger) return wait("কনফার্মেশন ক্যান্ডেল নেই", score, passed)
        if (rng > 2.5 * a) return wait("স্পাইক ক্যান্ডেল (ঝুঁকিপূর্ণ)", score, passed)
        score += 20
        passed.add("trigger")

        // level confluence and room to run
        val win = c.subList(n - 150, n - 3)
        val near: Boolean
        val blocked: Boolean
        if (up) {
            val sup = zones(win, a, true)
            val res = zones(win, a, false)
            val lowRef = min(last.low, prev.low)
            near = sup.any { abs(lowRef - it.first) <= 0.6 * a }
            blocked = res.any { it.first - price > 0.0 && it.first - price <= 0.8 * a }
        } else {
            val sup = zones(win, a, false)
            val res = zones(win, a, true)
            val highRef = max(last.high, prev.high)
            near = sup.any { abs(highRef - it.first) <= 0.6 * a }
            blocked = res.any { price - it.first > 0.0 && price - it.first <= 0.8 * a }
        }
        if (blocked) return wait("সামনে বিপরীত লেভেল আছে", score, passed)
        if (near) {
            score += 15
            passed.add("level")
        }
        score += 5
        passed.add("room")

        val r = rsiLast(closes, 14)
        val rsiOk = if (up) r in 42.0..68.0 else r in 32.0..58.0
        if (rsiOk) {
            score += 10
            passed.add("rsi")
        }

        if (score < MIN_SCORE) return wait("স্কোর কম ($score/$MIN_SCORE)", score, passed)

        val word = if (up) "UP (BUY)" else "DOWN (SELL)"
        val note = "সব শর্ত মিলেছে → $word। স্কোর $score/100। এটা নিশ্চিত জয় নয়; ব্যাকটেস্টে হার যাচাই করুন, ছোট স্টেক রাখুন।"
        return SelectiveSignal(dir, score, passed, null, note)
    }

    private fun wait(reason: String, score: Int, passed: List<String>): SelectiveSignal =
        SelectiveSignal(
            SignalDirection.WAIT, score, passed, reason,
            "অপেক্ষা করুন: $reason"
        )

    private fun emaSeries(v: List<Double>, p: Int): List<Double> {
        val k = 2.0 / (p + 1)
        val out = ArrayList<Double>(v.size)
        out.add(v[0])
        for (i in 1 until v.size) out.add(v[i] * k + out[i - 1] * (1 - k))
        return out
    }

    private fun atrLast(c: List<Candle>, p: Int): Double {
        var sum = 0.0
        for (i in c.size - p until c.size) {
            val pc = c[i - 1].close
            sum += max(c[i].high - c[i].low, max(abs(c[i].high - pc), abs(c[i].low - pc)))
        }
        return sum / p
    }

    private fun rsiLast(closes: List<Double>, p: Int): Double {
        var gains = 0.0
        var losses = 0.0
        for (i in 1..p) {
            val d = closes[i] - closes[i - 1]
            gains += max(d, 0.0)
            losses += max(-d, 0.0)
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

    private fun aggregate(c: List<Candle>, f: Int): List<Candle> {
        val out = ArrayList<Candle>()
        var i = c.size % f
        while (i + f <= c.size) {
            val g = c.subList(i, i + f)
            out.add(
                Candle(
                    openTimeMs = g[0].openTimeMs,
                    open = g[0].open,
                    high = g.maxOf { it.high },
                    low = g.minOf { it.low },
                    close = g[f - 1].close
                )
            )
            i += f
        }
        return out
    }

    /** Swing-pivot zones; returns (price, touches) with at least 2 touches. */
    private fun zones(c: List<Candle>, a: Double, lows: Boolean): List<Pair<Double, Int>> {
        val pv = ArrayList<Double>()
        for (i in 3 until c.size - 3) {
            var ok = true
            for (j in 1..3) {
                if (lows) {
                    if (!(c[i].low < c[i - j].low && c[i].low < c[i + j].low)) ok = false
                } else {
                    if (!(c[i].high > c[i - j].high && c[i].high > c[i + j].high)) ok = false
                }
            }
            if (ok) pv.add(if (lows) c[i].low else c[i].high)
        }
        pv.sort()
        val res = ArrayList<Pair<Double, Int>>()
        var cur = ArrayList<Double>()
        for (p in pv) {
            if (cur.isNotEmpty() && p - cur[cur.size - 1] > 0.4 * a) {
                res.add(Pair(cur.sum() / cur.size, cur.size))
                cur = ArrayList()
            }
            cur.add(p)
        }
        if (cur.isNotEmpty()) res.add(Pair(cur.sum() / cur.size, cur.size))
        return res.filter { it.second >= 2 }
    }
}
