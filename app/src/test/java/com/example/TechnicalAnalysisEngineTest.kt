package com.example

import com.example.domain.engine.TechnicalAnalysisEngine
import com.example.domain.model.Candle
import com.example.domain.model.DataQualityLevel
import com.example.domain.model.SignalDecision
import com.example.domain.model.SignalDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TechnicalAnalysisEngineTest {

    @Test
    fun insufficientCandles_returnsWaitAndUnvalidatedProbability() {
        val fewCandles = (0 until 10).map { i ->
            Candle(
                openTimeMs = 1700000000000L + i * 60_000L,
                open = 100.0 + i,
                high = 101.0 + i,
                low = 99.5 + i,
                close = 100.5 + i
            )
        }
        val result = TechnicalAnalysisEngine.analyzeCandles(
            asset = "BTCUSDT",
            marketType = "CRYPTO SPOT",
            timeframe = "1m",
            candles1m = fewCandles,
            observationSeconds = 180L,
            minObservationRequiredSeconds = 120L
        )
        assertEquals(SignalDirection.WAIT, result.signalDirection)
        assertEquals(SignalDecision.WAIT, result.signalDecision)
        assertFalse(result.nextCandleProbability.isValidated)
        assertEquals(DataQualityLevel.NO_DATA, result.dataQuality)
    }

    @Test
    fun observationGateBelowMinimum_forcesWaitEvenInStrongTrend() {
        val bullishTrend = (0 until 50).map { i ->
            val base = 100.0 + i * 0.8
            Candle(
                openTimeMs = 1700000000000L + i * 60_000L,
                open = base,
                high = base + 0.9,
                low = base - 0.1,
                close = base + 0.7
            )
        }
        val result = TechnicalAnalysisEngine.analyzeCandles(
            asset = "BTCUSDT",
            marketType = "CRYPTO SPOT",
            timeframe = "1m",
            candles1m = bullishTrend,
            observationSeconds = 45L,
            minObservationRequiredSeconds = 120L
        )
        assertEquals(SignalDecision.WAIT, result.signalDecision)
        assertTrue(result.nextCandleProbability.isValidated)
        assertTrue(result.nextCandleProbability.upProbability in 10..90)
        assertNotNull(result.technicals?.rsi14)
    }
}
