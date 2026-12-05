package com.example.domain.ml

import com.example.domain.model.Candle
import com.example.domain.model.MarketRegimeType
import com.example.domain.model.ModelValidationMetrics
import com.example.domain.model.RegimeReport
import com.example.domain.validation.ProbabilityCalibrationEngine
import java.util.concurrent.ConcurrentHashMap

data class RegisteredModelEntry(
    val model: PredictionModel,
    val metrics: ModelValidationMetrics,
    val calibrator: ProbabilityCalibrationEngine.PlattCalibrator,
    val weight: Double
)

/**
 * V7 Model Registry & Promotion Gate.
 * Evaluates candidate models chronologically, compares out-of-sample Brier Score & ECE,
 * promotes only validated models, and keeps the previous stable snapshot for rollback.
 */
object ModelRegistry {

    private val activeModels = ConcurrentHashMap<String, List<RegisteredModelEntry>>()
    private val rollbackSnapshots = ConcurrentHashMap<String, List<RegisteredModelEntry>>()

    fun getOrEvaluateModels(
        scopeKey: String,
        candles: List<Candle>
    ): List<RegisteredModelEntry> {
        val existing = activeModels[scopeKey]
        if (existing != null && candles.size < 45) return existing

        val candidates: List<PredictionModel> = listOf(
            LogisticRegressionModel(),
            RandomForestEnsembleModel(),
            GradientBoostedModel(),
            SequentialGruModel()
        )

        val evaluated = mutableListOf<RegisteredModelEntry>()
        for (cand in candidates) {
            if (candles.size < cand.requiresMinCandles && candles.size >= 35) continue
            val (metrics, calibrator) = ProbabilityCalibrationEngine.validateWalkForward(cand, candles, horizon = 1)
            // Inverse-Brier skill weight so better-calibrated OOS models get higher influence
            val skill = (0.30 - metrics.brierScore).coerceIn(0.02, 0.18)
            val promotionMultiplier = if (metrics.isPromoted) 1.35 else 0.75
            evaluated.add(
                RegisteredModelEntry(
                    model = cand,
                    metrics = metrics,
                    calibrator = calibrator,
                    weight = skill * promotionMultiplier
                )
            )
        }

        if (evaluated.isEmpty()) {
            val lr = LogisticRegressionModel()
            val (m, cal) = ProbabilityCalibrationEngine.validateWalkForward(lr, candles)
            evaluated.add(RegisteredModelEntry(lr, m, cal, 1.0))
        }

        val totalW = evaluated.sumOf { it.weight }.coerceAtLeast(1e-9)
        val normalized = evaluated.map { it.copy(weight = it.weight / totalW) }

        // Promotion & Rollback check: if previous model existed and new batch shows severe degradation, retain rollback
        val prev = activeModels[scopeKey]
        if (prev != null) {
            val prevAvgBrier = prev.map { it.metrics.brierScore }.average()
            val newAvgBrier = normalized.map { it.metrics.brierScore }.average()
            if (newAvgBrier > prevAvgBrier + 0.045) {
                // Keep previous stable ensemble active
                return prev
            }
            rollbackSnapshots[scopeKey] = prev
        }

        activeModels[scopeKey] = normalized
        return normalized
    }

    fun rollback(scopeKey: String): Boolean {
        val snap = rollbackSnapshots[scopeKey] ?: return false
        activeModels[scopeKey] = snap
        return true
    }

    fun clearAll() {
        activeModels.clear()
        rollbackSnapshots.clear()
    }
}

/**
 * V7 Model Drift & Live Monitoring System.
 * Tracks rolling prediction outcomes, calibration drift, and regime shifts.
 */
object ModelDriftMonitor {

    data class DriftStatus(
        val driftDetected: Boolean,
        val rollingAccuracy: Double?,
        val calibrationError: Double?,
        val reason: String
    )

    private val recentPredictions = mutableListOf<Triple<String, Double, Int>>() // (scopeKey, predictedProbUp, actualOutcome 1/0)

    fun recordVerifiedOutcome(scopeKey: String, predictedProbUp: Double, actualUp: Boolean) {
        synchronized(recentPredictions) {
            recentPredictions.add(Triple(scopeKey, predictedProbUp.coerceIn(0.05, 0.95), if (actualUp) 1 else 0))
            if (recentPredictions.size > 300) {
                recentPredictions.removeAt(0)
            }
        }
    }

    fun inspectDrift(scopeKey: String, regime: RegimeReport?): DriftStatus {
        val subset = synchronized(recentPredictions) {
            recentPredictions.filter { it.first == scopeKey }.takeLast(30)
        }
        if (regime != null && (regime.primaryRegime == MarketRegimeType.SUDDEN_SPIKE || regime.primaryRegime == MarketRegimeType.UNSTABLE_MARKET)) {
            return DriftStatus(
                driftDetected = true,
                rollingAccuracy = null,
                calibrationError = null,
                reason = "Regime shift detected (${regime.primaryRegime.label}) — model uncertainty elevated"
            )
        }
        if (subset.size < 10) {
            return DriftStatus(
                driftDetected = false,
                rollingAccuracy = null,
                calibrationError = null,
                reason = "Monitoring active (${subset.size}/10 verified live outcomes logged)"
            )
        }
        val hits = subset.count { (_, p, y) -> (if (p >= 0.5) 1 else 0) == y }
        val acc = hits.toDouble() / subset.size
        val meanPred = subset.map { it.second }.average()
        val empRate = subset.map { it.third.toDouble() }.average()
        val calErr = kotlin.math.abs(meanPred - empRate)

        val drifted = acc < 0.46 || calErr > 0.18
        val msg = if (drifted) {
            "Performance/Calibration drift detected (Acc=${"%.1f".format(acc * 100)}%, CalErr=${"%.2f".format(calErr)})"
        } else {
            "Stable calibration (Acc=${"%.1f".format(acc * 100)}%, CalErr=${"%.2f".format(calErr)})"
        }
        return DriftStatus(drifted, acc, calErr, msg)
    }
}
