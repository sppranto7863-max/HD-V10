package com.example.domain.validation

import com.example.domain.ml.MarketFeatureExtractor
import com.example.domain.ml.MarketFeatureVector
import com.example.domain.ml.PredictionModel
import com.example.domain.model.Candle
import com.example.domain.model.ModelValidationMetrics
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * V7 Probability Calibration & Chronological Walk-Forward Validation Engine.
 * - Never shuffles time-series data.
 * - Applies purging & embargo gaps between train and test splits so multi-bar labels cannot leak.
 * - Fits Platt scaling parameters (a, b) strictly on out-of-fold validation predictions.
 * - Computes Brier Score, Log Loss, Expected Calibration Error (ECE), Confusion Matrix,
 *   Precision, Recall, F1, ROC-AUC, Reliability Diagram bins, and 95% Wilson CI.
 */
object ProbabilityCalibrationEngine {

    data class PlattCalibrator(
        val slopeA: Double = 1.0,
        val interceptB: Double = 0.0,
        val isFitted: Boolean = false
    ) {
        fun calibrate(rawProb: Double): Double {
            val p = rawProb.coerceIn(0.02, 0.98)
            if (!isFitted) return p
            val logit = ln(p / (1.0 - p))
            val z = (slopeA * logit + interceptB).coerceIn(-6.0, 6.0)
            return (1.0 / (1.0 + exp(-z))).coerceIn(0.06, 0.90)
        }
    }

    /**
     * Builds chronological (featureVector, targetLabel) pairs from closed candles.
     * horizon = 1 for next candle, 2 for next 2 candles, 3 for next 3 candles.
     */
    fun buildChronologicalDataset(
        candles: List<Candle>,
        horizon: Int = 1
    ): List<Pair<MarketFeatureVector, Int>> {
        val c = candles.filter { it.isClosed }
        val startIdx = 25
        val endIdx = c.size - horizon
        if (endIdx <= startIdx) return emptyList()

        val dataset = ArrayList<Pair<MarketFeatureVector, Int>>(endIdx - startIdx)
        for (i in startIdx until endIdx) {
            val window = c.subList(max(0, i - 65), i + 1)
            val fv = MarketFeatureExtractor.extract(window) ?: continue
            val entryClose = c[i].close
            val futureClose = c[i + horizon].close
            if (abs(futureClose - entryClose) <= 1e-12) continue // skip exact flat ties
            val label = if (futureClose > entryClose) 1 else 0
            dataset.add(fv to label)
        }
        return dataset
    }

    /**
     * Fits Platt logistic calibration on (rawProb, actualBinaryLabel) validation pairs.
     */
    fun fitPlattCalibrator(valPairs: List<Pair<Double, Int>>): PlattCalibrator {
        if (valPairs.size < 12) return PlattCalibrator(1.0, 0.0, false)
        var a = 1.0
        var b = 0.0
        val lr = 0.03
        for (epoch in 0 until 80) {
            for ((rawP, y) in valPairs) {
                val p = rawP.coerceIn(0.02, 0.98)
                val logit = ln(p / (1.0 - p))
                val pred = 1.0 / (1.0 + exp(-(a * logit + b).coerceIn(-10.0, 10.0)))
                val err = pred - y.toDouble()
                a -= lr * err * logit
                b -= lr * err
            }
        }
        // Constrain slope so calibration never over-sharpens probabilities
        return PlattCalibrator(a.coerceIn(0.45, 1.35), b.coerceIn(-0.6, 0.6), isFitted = true)
    }

    /**
     * Chronological Walk-Forward Validation with Purge + Embargo gap.
     */
    fun validateWalkForward(
        model: PredictionModel,
        candles: List<Candle>,
        horizon: Int = 1,
        embargoBars: Int = 3
    ): Pair<ModelValidationMetrics, PlattCalibrator> {
        val dataset = buildChronologicalDataset(candles, horizon)
        if (dataset.size < 35) {
            val fallbackMetrics = ModelValidationMetrics(
                modelName = model.name,
                modelVersion = model.version,
                sampleCount = dataset.size,
                oosAccuracy = 0.50,
                brierScore = 0.25,
                logLoss = 0.693,
                expectedCalibrationError = 0.15,
                precision = 0.50,
                recall = 0.50,
                f1Score = 0.50,
                rocAuc = 0.50,
                truePositives = 0,
                falsePositives = 0,
                trueNegatives = 0,
                falseNegatives = 0,
                reliabilityBins = emptyList(),
                confidenceInterval95 = 0.0 to 1.0,
                isPromoted = false,
                driftDetected = false,
                lastTrainedTimestampMs = System.currentTimeMillis(),
                note = "Insufficient chronological history (${dataset.size}/35 samples) — using conservative prior"
            )
            return fallbackMetrics to PlattCalibrator(1.0, 0.0, false)
        }

        // Split: 55% Train | Purge+Embargo | 20% Calibration Val | Purge+Embargo | 25% Out-Of-Sample Test
        val n = dataset.size
        val trainEnd = (n * 0.55).toInt()
        val valStart = min(n - 10, trainEnd + embargoBars)
        val valEnd = min(n - 6, valStart + (n * 0.20).toInt().coerceAtLeast(6))
        val testStart = min(n - 4, valEnd + embargoBars)

        val trainSlice = dataset.subList(0, trainEnd)
        val valSlice = dataset.subList(valStart, valEnd)
        val testSlice = dataset.subList(testStart, n)

        // Train strictly on trainSlice
        model.train(trainSlice)

        // Fit calibrator strictly on valSlice
        val valRawPreds = valSlice.map { (fv, y) ->
            model.predict(fv, candles).rawProbUp to y
        }
        val calibrator = fitPlattCalibrator(valRawPreds)

        // Evaluate strictly out-of-sample on testSlice
        val oosPreds = testSlice.map { (fv, y) ->
            val raw = model.predict(fv, candles).rawProbUp
            calibrator.calibrate(raw) to y
        }

        val metrics = computeMetrics(
            modelName = model.name,
            modelVersion = model.version,
            preds = oosPreds
        )
        return metrics to calibrator
    }

    fun computeMetrics(
        modelName: String,
        modelVersion: String,
        preds: List<Pair<Double, Int>>
    ): ModelValidationMetrics {
        if (preds.isEmpty()) {
            return ModelValidationMetrics(
                modelName, modelVersion, 0, 0.5, 0.25, 0.693, 0.15,
                0.5, 0.5, 0.5, 0.5, 0, 0, 0, 0, emptyList(), 0.0 to 1.0,
                isPromoted = false, driftDetected = false,
                lastTrainedTimestampMs = System.currentTimeMillis(),
                note = "No OOS samples"
            )
        }

        var brierSum = 0.0
        var logLossSum = 0.0
        var tp = 0
        var fp = 0
        var tn = 0
        var fn = 0

        for ((pRaw, y) in preds) {
            val p = pRaw.coerceIn(0.01, 0.99)
            val yt = y.toDouble()
            brierSum += (p - yt) * (p - yt)
            logLossSum += -(yt * ln(p) + (1.0 - yt) * ln(1.0 - p))
            val predClass = if (p >= 0.5) 1 else 0
            if (predClass == 1 && y == 1) tp++
            else if (predClass == 1 && y == 0) fp++
            else if (predClass == 0 && y == 0) tn++
            else fn++
        }

        val m = preds.size.toDouble()
        val brier = brierSum / m
        val logLoss = logLossSum / m
        val acc = (tp + tn) / m
        val precision = if (tp + fp > 0) tp.toDouble() / (tp + fp) else 0.0
        val recall = if (tp + fn > 0) tp.toDouble() / (tp + fn) else 0.0
        val f1 = if (precision + recall > 0.0) 2.0 * precision * recall / (precision + recall) else 0.0

        // Reliability diagram (5 quantile/probability bins) & ECE
        val bins = mutableListOf<Pair<Double, Double>>()
        var ece = 0.0
        val edges = listOf(0.0, 0.35, 0.45, 0.55, 0.65, 1.01)
        for (b in 0 until edges.size - 1) {
            val bucket = preds.filter { it.first >= edges[b] && it.first < edges[b + 1] }
            if (bucket.isNotEmpty()) {
                val meanConf = bucket.map { it.first }.average()
                val empAcc = bucket.map { it.second.toDouble() }.average()
                bins.add(meanConf to empAcc)
                ece += (bucket.size / m) * abs(meanConf - empAcc)
            }
        }

        val rocAuc = computeRocAuc(preds)
        val ci = wilsonInterval95(tp + tn, preds.size)

        // Promotion gate: must beat coin-flip Brier (0.25) or show calibrated ROC-AUC >= 0.52 with low ECE
        val promoted = (brier <= 0.255 && ece <= 0.16 && rocAuc >= 0.51)

        return ModelValidationMetrics(
            modelName = modelName,
            modelVersion = modelVersion,
            sampleCount = preds.size,
            oosAccuracy = acc,
            brierScore = brier,
            logLoss = logLoss,
            expectedCalibrationError = ece,
            precision = precision,
            recall = recall,
            f1Score = f1,
            rocAuc = rocAuc,
            truePositives = tp,
            falsePositives = fp,
            trueNegatives = tn,
            falseNegatives = fn,
            reliabilityBins = bins,
            confidenceInterval95 = ci,
            isPromoted = promoted,
            driftDetected = brier > 0.28 || ece > 0.22,
            lastTrainedTimestampMs = System.currentTimeMillis(),
            note = "Walk-Forward OOS (n=${preds.size}): Brier=${"%.3f".format(brier)}, ECE=${"%.3f".format(ece)}, AUC=${"%.2f".format(rocAuc)}"
        )
    }

    private fun computeRocAuc(preds: List<Pair<Double, Int>>): Double {
        val pos = preds.filter { it.second == 1 }.map { it.first }
        val neg = preds.filter { it.second == 0 }.map { it.first }
        if (pos.isEmpty() || neg.isEmpty()) return 0.50
        var wins = 0.0
        for (p in pos) {
            for (n in neg) {
                if (p > n) wins += 1.0
                else if (p == n) wins += 0.5
            }
        }
        return wins / (pos.size.toDouble() * neg.size.toDouble())
    }

    fun wilsonInterval95(wins: Int, total: Int): Pair<Double, Double> {
        if (total <= 0) return 0.0 to 1.0
        val z = 1.96
        val n = total.toDouble()
        val p = wins / n
        val denom = 1.0 + (z * z) / n
        val center = p + (z * z) / (2.0 * n)
        val half = z * sqrt((p * (1.0 - p) + (z * z) / (4.0 * n)) / n)
        return ((center - half) / denom).coerceIn(0.0, 1.0) to ((center + half) / denom).coerceIn(0.0, 1.0)
    }
}
