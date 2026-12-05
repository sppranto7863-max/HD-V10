package com.example

import com.example.domain.engine.MarketFilters
import com.example.domain.model.Candle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class MarketFiltersTest {

    private fun candle(i: Int, o: Double, c: Double, wick: Double = 0.05) = Candle(
        openTimeMs = 1_700_000_000_000L + i * 60_000L,
        open = o, high = maxOf(o, c) + wick, low = minOf(o, c) - wick, close = c
    )

    @Test
    fun choppyBackAndForth_isBlocked() {
        val c = (0 until 40).map { i ->
            val base = 100.0 + if (i % 2 == 0) 0.0 else 0.3
            candle(i, base, if (i % 2 == 0) base + 0.3 else base - 0.3)
        }
        assertFalse(MarketFilters.regime(c, true).ok)
    }

    @Test
    fun cleanUptrendWithSmallPullbacks_isAllowed() {
        val c = ArrayList<Candle>()
        var p = 100.0
        for (i in 0 until 40) {
            val move = if (i % 4 == 3) -0.15 else 0.35
            c.add(candle(i, p, p + move, 0.04))
            p += move
        }
        assertTrue(MarketFilters.regime(c, true).ok)
        assertFalse(MarketFilters.regime(c, false).ok) // drift disagrees with a DOWN trade
    }

    @Test
    fun fridayNight_blocked_weekendNeutral() {
        fun ms(dow: Int, hour: Int): Long {
            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
            cal.clear(); cal.set(2026, Calendar.NOVEMBER, 1, hour, 0, 0)
            while (cal.get(Calendar.DAY_OF_WEEK) != dow) cal.add(Calendar.DAY_OF_MONTH, 1)
            return cal.timeInMillis
        }
        assertFalse(MarketFilters.sessionAdjust(ms(Calendar.FRIDAY, 21)).ok)
        assertTrue(MarketFilters.sessionAdjust(ms(Calendar.SATURDAY, 21)).ok)
        assertEquals(5, MarketFilters.sessionAdjust(ms(Calendar.TUESDAY, 14)).scoreAdjust)
        assertEquals(-12, MarketFilters.sessionAdjust(ms(Calendar.TUESDAY, 23)).scoreAdjust)
    }
}
