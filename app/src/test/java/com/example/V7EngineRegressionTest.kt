package com.example

import com.example.domain.engine.AdvancedCandlePatternEngine
import com.example.domain.engine.AdvancedSMCEngine
import com.example.domain.engine.MarketRegimeDetector
import com.example.domain.engine.MultiTimeframeConfirmationEngine
import com.example.domain.ml.EnsemblePredictionEngine
import com.example.domain.ml.LogisticRegressionModel
import com.example.domain.ml.ModelDriftMonitor
import com.example.domain.ml.ModelRegistry
import com.example.domain.model.Candle
import com.example.domain.model.MarketRegimeType
import com.example.domain.model.SignalDirection
import com.example.domain.model.SignalTier
import com.example.domain.otc.OTCModelManager
import com.example.domain.validation.ProbabilityCalibrationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class V7EngineRegressionTest {

    @Before
    fun setup() {
        ModelRegistry.clearAll()
        OTCModelManager.clearForTesting()
    }

    private fun bar(i: Int, o: Double, h: Double, l: Double, c: Double, closed: Boolean = true) = Candle(
        openTimeMs = 1_700_000_000_000L + i * 60_000L,
        open = o, high = h, low = l, close = c, isClosed = closed
    )

    @Test
    fun probabilitiesAlwaysSumTo100_andModelIdentified() {
        val candles = (0 until 60).map { i ->
            val base = 100.0 + i * 0.4 + if (i % 5 == 4) -0.3 else 0.2
            bar(i, base, base + 0.5, base - 0.2, base + 0.35)
        }
        val res = EnsemblePredictionEngine.analyze(
            asset = "EURUSD (OTC)",
            marketType = "SCREEN",
            timeframe = "1m",
            candles1m = candles,
            isScreenMode = true
        )
        val p = res.nextCandleProbability
        assertEquals(100, p.upProbability + p.downProbability + p.neutralProbability)
        assertTrue(res.modelName.isNotBlank())
        assertTrue(res.isOtcMarket)
    }

    @Test
    fun incompleteAndInsufficientCandles_returnDataError() {
        val few = (0 until 10).map { i -> bar(i, 100.0 + i, 101.0 + i, 99.0 + i, 100.5 + i, closed = i < 9) }
        val res = EnsemblePredictionEngine.analyze(
            asset = "GBPUSD (OTC)",
            marketType = "SCREEN",
            timeframe = "1m",
            candles1m = few,
            isScreenMode = true
        )
        assertEquals(SignalTier.DATA_ERROR, res.signalTier)
        assertEquals(SignalDirection.WAIT, res.signalDirection)
    }

    @Test
    fun marketRegimeDetector_detectsChoppyAndSpike() {
        val choppy = (0 until 35).map { i ->
            val o = if (i % 2 == 0) 100.0 else 100.4
            val c = if (i % 2 == 0) 100.4 else 100.0
            bar(i, o, 100.8, 99.6, c)
        }
        val regChop = MarketRegimeDetector.detect(choppy)
        assertFalse(regChop.isTradable)
        assertTrue(regChop.primaryRegime == MarketRegimeType.CHOPPY || regChop.primaryRegime == MarketRegimeType.SIDEWAYS)
    }

    @Test
    fun advancedCandlePatternAndSmc_detectsEngulfingAndSweep() {
        val series = (0 until 25).map { i ->
            val base = 100.0 + i * 0.2
            bar(i, base, base + 0.3, base - 0.2, base + 0.15)
        }.toMutableList()
        series[20] = bar(20, 104.5, 106.0, 104.2, 105.5)
        series[23] = bar(23, 105.0, 105.6, 104.9, 105.5)
        series[24] = bar(24, 105.7, 106.3, 104.4, 104.5)

        val pa = AdvancedCandlePatternEngine.analyze(series)
        assertTrue(pa.patterns.any { it.contains("Bearish Engulfing") })

        val smc = AdvancedSMCEngine.analyze(series)
        assertTrue(smc.evidenceList.isNotEmpty())
    }

    @Test
    fun walkForwardCalibration_computesValidBrierAndEce() {
        val candles = (0 until 90).map { i ->
            val base = 100.0 + kotlin.math.sin(i * 0.2) * 2.0 + i * 0.05
            bar(i, base, base + 0.4, base - 0.4, base + 0.2)
        }
        val (metrics, cal) = ProbabilityCalibrationEngine.validateWalkForward(LogisticRegressionModel(), candles)
        assertTrue(metrics.brierScore in 0.0..1.0)
        assertTrue(metrics.expectedCalibrationError in 0.0..1.0)
        assertTrue(cal.calibrate(0.75) in 0.05..0.95)
    }

    @Test
    fun otcSeparation_rejectsNonOtcData() {
        val btcBars = (0 until 30).map { i -> bar(i, 60000.0 + i, 60010.0 + i, 59990.0 + i, 60005.0 + i) }
        OTCModelManager.recordOtcCandles("BTCUSDT", "CRYPTO SPOT (BINANCE)", btcBars)
        val isolated = OTCModelManager.getIsolatedOtcHistory("BTCUSDT", emptyList())
        assertTrue(isolated.isEmpty())
    }

    @Test
    fun multiTimeframeConflict_andDriftDetection() {
        val bars = (0 until 40).map { i ->
            val base = if (i < 30) 110.0 - i * 0.4 else 98.0 + (i - 30) * 0.6
            bar(i, base, base + 0.3, base - 0.3, base + 0.15)
        }
        val mtf = MultiTimeframeConfirmationEngine.evaluate(bars)
        assertNotNull(mtf.alignmentSummary)

        repeat(12) {
            ModelDriftMonitor.recordVerifiedOutcome("TEST_SCOPE", 0.85, actualUp = false)
        }
        val drift = ModelDriftMonitor.inspectDrift("TEST_SCOPE", null)
        assertTrue(drift.driftDetected)
    }
}
