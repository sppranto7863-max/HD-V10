package com.example

import com.example.domain.engine.NextCandleEngine
import com.example.domain.model.Candle
import com.example.domain.model.MarketCategory
import com.example.domain.model.PredictionType
import com.example.domain.model.SignalStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V81UpgradeTest {

    private fun makeCandles(count: Int, bullish: Boolean = true, lastClosed: Boolean = true): List<Candle> {
        val baseTime = 1_733_000_000_000L
        return (0 until count).map { i ->
            val open = if (bullish) 100.0 + i * 0.35 else 150.0 - i * 0.35
            val close = if (bullish) open + 0.30 else open - 0.30
            Candle(
                openTimeMs = baseTime + i * 60_000L,
                open = open,
                high = maxOf(open, close) + 0.08,
                low = minOf(open, close) - 0.08,
                close = close,
                volume = 120.0 + i * 3.0,
                isClosed = if (i == count - 1) lastClosed else true
            )
        }
    }

    @Test
    fun nextCandle_provisionalBeforeClose_andProbabilitiesSumTo100() {
        val candles = makeCandles(30, bullish = true, lastClosed = false)
        val nowMs = candles.last().openTimeMs + 55_000L // 5 seconds remaining
        val state = NextCandleEngine.analyzeNextCandle(
            asset = "BTCUSDT",
            marketCategory = MarketCategory.REAL,
            timeframe = "1m",
            candles1m = candles,
            lastTickTimeMs = nowMs,
            nowMs = nowMs
        )
        assertEquals(PredictionType.PROVISIONAL, state.predictionType)
        assertEquals(5, state.secondsRemainingInCandle)
        val sum = (state.upProbability ?: 0) + (state.downProbability ?: 0) + (state.neutralProbability ?: 0)
        assertEquals(100, sum)
    }

    @Test
    fun nextCandle_finalAfterClose_andComparesWithProvisional() {
        val candles = makeCandles(30, bullish = true, lastClosed = true)
        val nowMs = candles.last().openTimeMs + 60_000L
        val provisional = NextCandleEngine.analyzeNextCandle(
            asset = "BTCUSDT",
            marketCategory = MarketCategory.REAL,
            timeframe = "1m",
            candles1m = makeCandles(30, bullish = true, lastClosed = false),
            lastTickTimeMs = candles.last().openTimeMs + 55_000L,
            nowMs = candles.last().openTimeMs + 55_000L
        )
        val finalState = NextCandleEngine.analyzeNextCandle(
            asset = "BTCUSDT",
            marketCategory = MarketCategory.REAL,
            timeframe = "1m",
            candles1m = candles,
            lastTickTimeMs = nowMs,
            nowMs = nowMs,
            previousProvisional = provisional
        )
        assertEquals(PredictionType.FINAL, finalState.predictionType)
        assertTrue(finalState.finalComparisonNote != null)
    }

    @Test
    fun lossPrevention_blocksConfirmedSignalAfter3Losses() {
        val candles = makeCandles(30, bullish = true, lastClosed = true)
        val nowMs = candles.last().openTimeMs + 60_000L
        val state = NextCandleEngine.analyzeNextCandle(
            asset = "BTCUSDT",
            marketCategory = MarketCategory.REAL,
            timeframe = "1m",
            candles1m = candles,
            lastTickTimeMs = nowMs,
            nowMs = nowMs,
            consecutiveLosses = 3
        )
        assertEquals(SignalStatus.WAIT, state.signalStatus)
        assertTrue(state.lossPreventionTriggered)
    }

    @Test
    fun invalidOrDisconnectedData_neverFabricatesProbabilities() {
        val state = NextCandleEngine.analyzeNextCandle(
            asset = "BTCUSDT",
            marketCategory = MarketCategory.REAL,
            timeframe = "1m",
            candles1m = emptyList(),
            isConnected = false
        )
        assertEquals(SignalStatus.DATA_INVALID, state.signalStatus)
        assertNull(state.upProbability)
        assertNull(state.downProbability)
    }

    @Test
    fun otcAndRealCandleIds_areStrictlySeparated() {
        val otcId = NextCandleEngine.buildCandleId("EURUSD", MarketCategory.OTC, "1m", 1_733_000_000_000L)
        val realId = NextCandleEngine.buildCandleId("EURUSD", MarketCategory.REAL, "1m", 1_733_000_000_000L)
        assertNotEquals(otcId, realId)
    }
}
