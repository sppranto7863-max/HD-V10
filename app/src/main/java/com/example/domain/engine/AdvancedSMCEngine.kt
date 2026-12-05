package com.example.domain.engine

import com.example.domain.model.Candle
import com.example.domain.model.SignalDirection
import com.example.domain.model.SmcReport
import com.example.domain.model.StructureEvidence
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * V7 Advanced Market Structure & Smart Money Concepts (SMC) Engine.
 * Detects BOS, CHOCH, Liquidity Sweeps, Equal Highs/Lows, Order Blocks, FVG,
 * Supply/Demand, Premium/Discount, Breakout vs Fake Breakout, and Retest Confirmation,
 * attaching timestamped StructureEvidence records to every detection.
 */
object AdvancedSMCEngine {

    fun analyze(candles: List<Candle>): SmcReport {
        val c = candles.filter { it.isClosed }
        if (c.size < 15) {
            return SmcReport(
                structureState = "Insufficient Bars",
                bosDetected = "N/A",
                chochDetected = "N/A",
                liquiditySweep = "N/A",
                buySideLiquidity = null,
                sellSideLiquidity = null,
                orderBlockZone = "N/A",
                fairValueGap = "N/A",
                supplyDemandZone = "N/A",
                premiumDiscountPosition = "N/A",
                displacementDetected = false,
                bullishScore = 0.0,
                bearishScore = 0.0
            )
        }

        val window = c.takeLast(min(c.size, 65))
        val evidence = mutableListOf<StructureEvidence>()
        val swingHighs = mutableListOf<Pair<Int, Double>>()
        val swingLows = mutableListOf<Pair<Int, Double>>()

        for (i in 2 until window.size - 2) {
            val h = window[i].high
            val l = window[i].low
            if (h > window[i - 1].high && h > window[i - 2].high && h >= window[i + 1].high && h >= window[i + 2].high) {
                swingHighs.add(i to h)
            }
            if (l < window[i - 1].low && l < window[i - 2].low && l <= window[i + 1].low && l <= window[i + 2].low) {
                swingLows.add(i to l)
            }
        }

        val last = window.last()
        val prev = window[window.size - 2]
        val atr = computeAtr(window, min(14, window.size - 1)).coerceAtLeast(1e-9)

        val lastSwingHigh = swingHighs.lastOrNull()?.second ?: window.dropLast(1).maxOf { it.high }
        val prevSwingHigh = swingHighs.dropLast(1).lastOrNull()?.second ?: lastSwingHigh
        val lastSwingLow = swingLows.lastOrNull()?.second ?: window.dropLast(1).minOf { it.low }
        val prevSwingLow = swingLows.dropLast(1).lastOrNull()?.second ?: lastSwingLow

        // Equal Highs (EQH) & Equal Lows (EQL) liquidity pools
        val eqHigh = if (swingHighs.size >= 2 && abs(lastSwingHigh - prevSwingHigh) <= 0.25 * atr) {
            ((lastSwingHigh + prevSwingHigh) / 2.0).also {
                evidence.add(StructureEvidence("Equal Highs (BSL Pool)", SignalDirection.DOWN, it, last.openTimeMs, "Double top liquidity resting near ${fmt(it)}"))
            }
        } else null

        val eqLow = if (swingLows.size >= 2 && abs(lastSwingLow - prevSwingLow) <= 0.25 * atr) {
            ((lastSwingLow + prevSwingLow) / 2.0).also {
                evidence.add(StructureEvidence("Equal Lows (SSL Pool)", SignalDirection.UP, it, last.openTimeMs, "Double bottom liquidity resting near ${fmt(it)}"))
            }
        } else null

        var bull = 0.0
        var bear = 0.0

        // BOS
        val bos = when {
            last.close > lastSwingHigh && lastSwingHigh >= prevSwingHigh -> {
                bull += 16.0
                evidence.add(StructureEvidence("Bullish BOS", SignalDirection.UP, lastSwingHigh, last.openTimeMs, "Closed above swing high ${fmt(lastSwingHigh)}"))
                "Bullish BOS (${fmt(lastSwingHigh)})"
            }
            last.close < lastSwingLow && lastSwingLow <= prevSwingLow -> {
                bear += 16.0
                evidence.add(StructureEvidence("Bearish BOS", SignalDirection.DOWN, lastSwingLow, last.openTimeMs, "Closed below swing low ${fmt(lastSwingLow)}"))
                "Bearish BOS (${fmt(lastSwingLow)})"
            }
            else -> "No Active BOS"
        }

        // CHOCH
        val choch = when {
            last.close > lastSwingHigh && lastSwingHigh < prevSwingHigh -> {
                bull += 15.0
                evidence.add(StructureEvidence("Bullish CHOCH", SignalDirection.UP, lastSwingHigh, last.openTimeMs, "Trend shift above lower-high ${fmt(lastSwingHigh)}"))
                "Bullish CHOCH Reversal"
            }
            last.close < lastSwingLow && lastSwingLow > prevSwingLow -> {
                bear += 15.0
                evidence.add(StructureEvidence("Bearish CHOCH", SignalDirection.DOWN, lastSwingLow, last.openTimeMs, "Trend shift below higher-low ${fmt(lastSwingLow)}"))
                "Bearish CHOCH Reversal"
            }
            else -> "No CHOCH"
        }

        // Liquidity Sweep & Fake Breakout vs Confirmed Breakout
        var breakoutState = "Consolidating Inside Range"
        val sweep = when {
            last.high > lastSwingHigh && last.close < lastSwingHigh -> {
                bear += 16.0
                breakoutState = "Fake Bullish Breakout (BSL Swept)"
                evidence.add(StructureEvidence("Buy-Side Liquidity Sweep", SignalDirection.DOWN, lastSwingHigh, last.openTimeMs, "Wicked above ${fmt(lastSwingHigh)} and rejected back inside"))
                "BSL Sweep (Bearish Rejection)"
            }
            last.low < lastSwingLow && last.close > lastSwingLow -> {
                bull += 16.0
                breakoutState = "Fake Bearish Breakout (SSL Swept)"
                evidence.add(StructureEvidence("Sell-Side Liquidity Sweep", SignalDirection.UP, lastSwingLow, last.openTimeMs, "Wicked below ${fmt(lastSwingLow)} and reclaimed above"))
                "SSL Sweep (Bullish Reclaim)"
            }
            last.close > lastSwingHigh && last.bodySize > 0.6 * atr -> {
                breakoutState = "Confirmed Bullish Breakout"
                "No Recent Sweep"
            }
            last.close < lastSwingLow && last.bodySize > 0.6 * atr -> {
                breakoutState = "Confirmed Bearish Breakout"
                "No Recent Sweep"
            }
            else -> "No Recent Sweep"
        }

        // Retest confirmation check
        val retestState = when {
            prev.close > lastSwingHigh && last.low <= lastSwingHigh + 0.25 * atr && last.close > lastSwingHigh -> {
                bull += 10.0
                evidence.add(StructureEvidence("Breakout Retest Confirmed", SignalDirection.UP, lastSwingHigh, last.openTimeMs, "Retested broken resistance as support"))
                "Bullish Support Retest"
            }
            prev.close < lastSwingLow && last.high >= lastSwingLow - 0.25 * atr && last.close < lastSwingLow -> {
                bear += 10.0
                evidence.add(StructureEvidence("Breakdown Retest Confirmed", SignalDirection.DOWN, lastSwingLow, last.openTimeMs, "Retested broken support as resistance"))
                "Bearish Resistance Retest"
            }
            else -> "No Active Retest"
        }

        // Fair Value Gap (FVG)
        var fvgText = "No Unmitigated FVG"
        for (i in window.size - 3 downTo max(0, window.size - 12)) {
            val c1 = window[i]
            val c3 = window[i + 2]
            if (c3.low > c1.high + 0.1 * atr) {
                fvgText = "Bullish FVG [${fmt(c1.high)} - ${fmt(c3.low)}]"
                bull += 8.0
                evidence.add(StructureEvidence("Bullish FVG", SignalDirection.UP, c1.high, c3.openTimeMs, fvgText))
                break
            } else if (c3.high < c1.low - 0.1 * atr) {
                fvgText = "Bearish FVG [${fmt(c3.high)} - ${fmt(c1.low)}]"
                bear += 8.0
                evidence.add(StructureEvidence("Bearish FVG", SignalDirection.DOWN, c1.low, c3.openTimeMs, fvgText))
                break
            }
        }

        // Order Block + Displacement
        val avgBody = window.map { it.bodySize }.average().coerceAtLeast(1e-9)
        var obZone = "Neutral"
        var displacement = false
        for (i in window.size - 2 downTo max(1, window.size - 14)) {
            val impulse = window[i + 1]
            val base = window[i]
            if (impulse.bodySize > avgBody * 1.75) {
                displacement = true
                if (impulse.isBullish && !base.isBullish) {
                    obZone = "Bullish OB [${fmt(base.low)} - ${fmt(base.high)}]"
                    if (last.close >= base.low && last.close <= base.high + 0.35 * atr) {
                        bull += 11.0
                        evidence.add(StructureEvidence("Bullish Order Block Mitigation", SignalDirection.UP, base.high, last.openTimeMs, obZone))
                    }
                    break
                } else if (!impulse.isBullish && base.isBullish) {
                    obZone = "Bearish OB [${fmt(base.low)} - ${fmt(base.high)}]"
                    if (last.close <= base.high && last.close >= base.low - 0.35 * atr) {
                        bear += 11.0
                        evidence.add(StructureEvidence("Bearish Order Block Mitigation", SignalDirection.DOWN, base.low, last.openTimeMs, obZone))
                    }
                    break
                }
            }
        }

        // Premium vs Discount
        val rangeHigh = window.maxOf { it.high }
        val rangeLow = window.minOf { it.low }
        val eq = (rangeHigh + rangeLow) / 2.0
        val pdPosition = when {
            last.close > eq + (rangeHigh - eq) * 0.22 -> {
                bear += 4.0
                "Premium Zone"
            }
            last.close < eq - (eq - rangeLow) * 0.22 -> {
                bull += 4.0
                "Discount Zone"
            }
            else -> "Equilibrium (50%)"
        }

        val structureState = when {
            choch.startsWith("Bullish") -> "CHOCH Bullish Shift"
            choch.startsWith("Bearish") -> "CHOCH Bearish Shift"
            bos.startsWith("Bullish") -> "Bullish Structure (HH/HL)"
            bos.startsWith("Bearish") -> "Bearish Structure (LH/LL)"
            else -> "Ranging / Consolidation"
        }

        val supplyDemand = if (pdPosition.startsWith("Discount")) {
            "Demand Support Near ${fmt(lastSwingLow)}"
        } else {
            "Supply Resistance Near ${fmt(lastSwingHigh)}"
        }

        return SmcReport(
            structureState = structureState,
            bosDetected = bos,
            chochDetected = choch,
            liquiditySweep = sweep,
            buySideLiquidity = lastSwingHigh,
            sellSideLiquidity = lastSwingLow,
            equalHighsLevel = eqHigh,
            equalLowsLevel = eqLow,
            orderBlockZone = obZone,
            fairValueGap = fvgText,
            supplyDemandZone = supplyDemand,
            premiumDiscountPosition = pdPosition,
            breakoutState = breakoutState,
            retestState = retestState,
            displacementDetected = displacement,
            bullishScore = bull,
            bearishScore = bear,
            evidenceList = evidence
        )
    }

    private fun fmt(v: Double): String = if (v > 100.0) String.format(Locale.US, "%.2f", v) else String.format(Locale.US, "%.5f", v)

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
