package com.example.domain.engine

import com.example.domain.model.Candle
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Shared "is this market even tradable right now?" filters used by both signal engines.
 * Most binary-option losses come from entering in chop / spikes / dead hours, not from a bad
 * entry pattern. These filters only ever REMOVE signals; they never create one.
 * Mirrors tools/backtest.py (regime_ok) so the backtester measures the same rules.
 */
object MarketFilters {

    const val MIN_ER = 0.22          // below = choppy / ranging
    const val MAX_ER = 0.85          // above = move already over-extended (late entry)
    const val MAX_WICK_NOISE = 0.68  // avg (1 - body/range) of last 8 candles; above = indecision
    const val MAX_ATR_RATIO = 2.0    // fast ATR / slow ATR above = news spike
    const val MIN_ATR_RATIO = 0.45   // below = dead market

    data class Verdict(val ok: Boolean, val reason: String? = null, val scoreAdjust: Int = 0)

    /** Kaufman efficiency ratio: 1.0 = straight line, 0.0 = pure back-and-forth chop. */
    fun efficiencyRatio(closes: List<Double>, n: Int = 10): Double {
        if (closes.size < n + 1) return 0.5
        val end = closes.size - 1
        val net = abs(closes[end] - closes[end - n])
        var path = 0.0
        for (i in end - n + 1..end) path += abs(closes[i] - closes[i - 1])
        return if (path <= 1e-12) 0.0 else net / path
    }

    /** Average share of each candle that is wick (not body). High = indecision / noise. */
    fun wickNoise(c: List<Candle>, n: Int = 8): Double {
        val t = c.takeLast(n)
        if (t.isEmpty()) return 0.0
        return t.map { x ->
            val r = max(x.high - x.low, 1e-12)
            (r - abs(x.close - x.open)) / r
        }.average()
    }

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

    /** Regime check for a trade in direction [up]. [c] = closed candles, oldest first. */
    fun regime(c: List<Candle>, up: Boolean): Verdict {
        val n = c.size
        if (n < 25) return Verdict(true)
        val closes = c.map { it.close }

        val er = efficiencyRatio(closes, 10)
        if (er < MIN_ER) {
            return Verdict(false, "মার্কেট চপি/রেঞ্জে, কোনো দিক নেই (ER=${String.format(Locale.US, "%.2f", er)})")
        }
        if (er > MAX_ER) {
            return Verdict(false, "মুভ অনেক দূর চলে গেছে, দেরিতে এন্ট্রি ঝুঁকিপূর্ণ")
        }
        if (wickNoise(c, 8) > MAX_WICK_NOISE) {
            return Verdict(false, "ক্যান্ডেলে উইক বেশি, বডি ছোট (ইনডিসিশন/নয়েজ)")
        }

        val slow = atr(c, min(30, n - 1))
        if (slow > 1e-12) {
            val ratio = atr(c, 5) / slow
            if (ratio > MAX_ATR_RATIO) return Verdict(false, "হঠাৎ স্পাইক/নিউজ ভলাটিলিটি, অপেক্ষা করুন")
            if (ratio < MIN_ATR_RATIO) return Verdict(false, "মার্কেট প্রায় মৃত (ভলাটিলিটি খুব কম)")
        }

        // Bigger-picture drift: average of last 10 closes vs the 10 before must agree with the trade.
        val recent = closes.takeLast(10).average()
        val before = closes.subList(n - 20, n - 10).average()
        if (up && recent <= before) return Verdict(false, "বড় ছবির মোমেন্টাম নিচের দিকে, UP ঝুঁকিপূর্ণ")
        if (!up && recent >= before) return Verdict(false, "বড় ছবির মোমেন্টাম উপরের দিকে, DOWN ঝুঁকিপূর্ণ")

        return Verdict(true)
    }

    /**
     * Forex "real market" liquidity by clock (UTC). Weekend returns neutral because Quotex then
     * only offers OTC (broker-generated prices), where sessions do not apply.
     * Bangladesh time = UTC+6, so 12:00-16:59 UTC = 18:00-22:59 BD (London + New York overlap).
     */
    fun sessionAdjust(utcMs: Long): Verdict {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.timeInMillis = utcMs
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val h = cal.get(Calendar.HOUR_OF_DAY)
        if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) return Verdict(true)
        if (dow == Calendar.FRIDAY && h >= 20) {
            return Verdict(false, "শুক্রবার রাতে মার্কেট বন্ধের কাছাকাছি, লিকুইডিটি কম")
        }
        if (h >= 21 || h <= 5) {
            return Verdict(true, "রোলওভার/এশিয়ান সময়: স্প্রেড বেশি, ফেক মুভ হয়", -12)
        }
        if (h in 12..16) {
            return Verdict(true, "লন্ডন–নিউইয়র্ক ওভারল্যাপ (সবচেয়ে ভালো লিকুইডিটি)", 5)
        }
        return Verdict(true)
    }
}
