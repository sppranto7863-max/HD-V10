package com.example.domain.vision

import android.graphics.Bitmap
import android.graphics.Color
import com.example.domain.model.Candle
import kotlin.math.max
import kotlin.math.min

/**
 * Reads real candles out of a screenshot of a trading app (Quotex style: green / salmon-red bodies
 * with thin wicks on a dark chart). Output prices are in "pixel units" (higher = higher on screen),
 * which is enough for trend / pullback / candle-shape logic because those are scale independent.
 * It does NOT know the real price numbers.
 */
data class ExtractedChart(
    val candles: List<Candle>,
    val chartTopY: Int,
    val chartBottomY: Int,
    val medianBodyWidth: Int
)

object ScreenCandleExtractor {

    private const val NONE = 0
    private const val GREEN = 1
    private const val RED = 2

    private fun classify(px: Int): Int {
        val r = (px shr 16) and 0xFF
        val g = (px shr 8) and 0xFF
        val b = px and 0xFF
        // Bright bull green (Quotex ~ #0FA958 / TradingView #26A69A style)
        if (g >= 110 && g - r >= 60 && g - b >= 25 && r <= 105) return GREEN
        // Bright bear red / salmon (~ #EF5B49). Dark red artwork behind the chart is excluded by r >= 185.
        if (r >= 170 && r - g >= 75 && r - b >= 60 && g <= 155) return RED
        return NONE
    }

    fun extract(bitmap: Bitmap): ExtractedChart {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 200 || h < 400) return ExtractedChart(emptyList(), 0, 0, 0)

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        // Search band: skip status/header (top 11%) and the buy/sell + nav area (below ~76%).
        val yStart = (h * 0.11f).toInt()
        val yEnd = (h * 0.74f).toInt()
        // Skip price axis (right ~12%) and a tiny left margin.
        val xStart = (w * 0.005f).toInt()
        val xEnd = (w * 0.87f).toInt()

        // Rows that are mostly one solid colour (buttons, banners) are not chart candles.
        val badRow = BooleanArray(h)
        for (y in yStart until yEnd) {
            var cnt = 0
            val base = y * w
            var x = xStart
            while (x < xEnd) {
                if (classify(pixels[base + x]) != NONE) cnt++
                x += 4
            }
            if (cnt * 4 > (xEnd - xStart) * 0.45f) badRow[y] = true
        }

        val colClass = IntArray(w)
        val colTop = IntArray(w)
        val colBot = IntArray(w)

        for (x in xStart until xEnd) {
            var gCount = 0
            var rCount = 0
            var gTop = Int.MAX_VALUE
            var gBot = -1
            var rTop = Int.MAX_VALUE
            var rBot = -1
            var y = yStart
            while (y < yEnd) {
                if (!badRow[y]) {
                    when (classify(pixels[y * w + x])) {
                        GREEN -> { gCount++; if (y < gTop) gTop = y; if (y > gBot) gBot = y }
                        RED -> { rCount++; if (y < rTop) rTop = y; if (y > rBot) rBot = y }
                    }
                }
                y++
            }
            if (gCount >= 4 && gCount > rCount * 2) {
                colClass[x] = GREEN; colTop[x] = gTop; colBot[x] = gBot
            } else if (rCount >= 4 && rCount > gCount * 2) {
                colClass[x] = RED; colTop[x] = rTop; colBot[x] = rBot
            }
        }

        // Group consecutive same-colour columns into candles.
        data class Group(val x0: Int, val x1: Int, val color: Int)
        val groups = ArrayList<Group>()
        var x = xStart
        while (x < xEnd) {
            if (colClass[x] == NONE) { x++; continue }
            val color = colClass[x]
            var x1 = x
            while (x1 + 1 < xEnd && colClass[x1 + 1] == color) x1++
            groups.add(Group(x, x1, color))
            x = x1 + 1
        }
        // Merge groups separated by a 1px gap of same colour (anti-aliasing seams).
        val merged = ArrayList<Group>()
        for (g in groups) {
            val last = merged.lastOrNull()
            if (last != null && last.color == g.color && g.x0 - last.x1 <= 2) {
                merged[merged.size - 1] = Group(last.x0, g.x1, g.color)
            } else merged.add(g)
        }

        // Typical candle-body width: median of the "body-like" groups (wick-only columns are 1-4px).
        val bodyWidths = merged.map { it.x1 - it.x0 + 1 }.filter { it in 8..90 }.sorted()
        if (bodyWidths.size < 3) return ExtractedChart(emptyList(), yStart, yEnd, 0)
        val medianW = bodyWidths[bodyWidths.size / 2]
        val minBody = max(6, (medianW * 0.5f).toInt())
        val maxBody = (medianW * 1.8f).toInt() + 2

        val raw = ArrayList<Pair<Int, Candle>>()
        var chartTop = Int.MAX_VALUE
        var chartBot = -1

        for (g in merged) {
            val gw = g.x1 - g.x0 + 1
            if (gw < minBody) continue            // thin wick-only column or noise
            if (gw > maxBody) continue            // blob (logo, banner) not a candle

            var high = Int.MAX_VALUE
            var low = -1
            for (cx in g.x0..g.x1) {
                if (colClass[cx] == NONE) continue
                high = min(high, colTop[cx])
                low = max(low, colBot[cx])
            }
            if (low <= high) continue

            // Body = rows where most of the group width is coloured.
            var bodyTop = -1
            var bodyBot = -1
            val need = max(3, (gw * 0.6f).toInt())
            for (y in high..low) {
                var cnt = 0
                val base = y * w
                for (cx in g.x0..g.x1) if (classify(pixels[base + cx]) == g.color) cnt++
                if (cnt >= need) {
                    if (bodyTop == -1) bodyTop = y
                    bodyBot = y
                }
            }
            if (bodyTop == -1) { bodyTop = (high + low) / 2; bodyBot = bodyTop + 1 } // doji-like

            chartTop = min(chartTop, high)
            chartBot = max(chartBot, low)

            val centerX = (g.x0 + g.x1) / 2
            val ref = h.toDouble()
            val hi = ref - high
            val lo = ref - low
            val bodyHi = ref - bodyTop
            val bodyLo = ref - bodyBot
            val open: Double
            val close: Double
            if (g.color == GREEN) { open = bodyLo; close = bodyHi } else { open = bodyHi; close = bodyLo }
            raw.add(centerX to Candle(
                openTimeMs = centerX.toLong(),
                open = open, high = hi, low = lo, close = close,
                volume = 0.0, isClosed = true
            ))
        }

        val sorted = raw.sortedBy { it.first }.map { it.second }
        // The right-most candle is still forming.
        val candles = sorted.mapIndexed { i, c -> if (i == sorted.lastIndex) c.copy(isClosed = false) else c }
        return ExtractedChart(
            candles = candles,
            chartTopY = if (chartTop == Int.MAX_VALUE) yStart else chartTop,
            chartBottomY = if (chartBot < 0) yEnd else chartBot,
            medianBodyWidth = medianW
        )
    }
}
