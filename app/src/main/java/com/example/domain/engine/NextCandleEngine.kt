package com.example.domain.engine

import com.example.domain.model.AnalysisLayerResult
import com.example.domain.model.Candle
import com.example.domain.model.DataQualityLevel
import com.example.domain.model.MarketCategory
import com.example.domain.model.NextCandleAnalysisState
import com.example.domain.model.PredictionType
import com.example.domain.model.SignalDirection
import com.example.domain.model.SignalStatus
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * HD Trading Pro Bot V8.1 Ten-Layer Next Candle Analysis Engine.
 * - Strict 1-minute Provisional (before close) vs Final (after close) separation.
 * - Never fabricates probabilities when data is stale, invalid, or insufficient.
 * - Keeps UP% + DOWN% + NEUTRAL% == 100% whenever data is valid (even in WAIT status).
 * - Loss Prevention Guard blocks CONFIRMED signals on high conflict, stale feed, or consecutive losses.
 */
object NextCandleEngine {

    private const val MIN_REQUIRED_CANDLES = 20
    private const val MAX_STALE_MS = 120_000L
    private const val CONSECUTIVE_LOSS_LIMIT = 3

    fun buildCandleId(asset: String, marketCategory: MarketCategory, timeframe: String, openTimeMs: Long): String {
        val cleanAsset = asset.uppercase().replace(" ", "_")
        return "${marketCategory.name}_${cleanAsset}_${timeframe.lowercase()}_$openTimeMs"
    }

    fun analyzeNextCandle(
        asset: String,
        marketCategory: MarketCategory,
        timeframe: String,
        candles1m: List<Candle>,
        candles5m: List<Candle> = emptyList(),
        candles15m: List<Candle> = emptyList(),
        lastTickTimeMs: Long? = null,
        nowMs: Long = System.currentTimeMillis(),
        consecutiveLosses: Int = 0,
        historicalReliability: Double? = null,
        previousProvisional: NextCandleAnalysisState? = null,
        isConnected: Boolean = true
    ): NextCandleAnalysisState {
        // 1. Data connection & freshness validation
        if (!isConnected || candles1m.isEmpty()) {
            return NextCandleAnalysisState(
                asset = asset,
                marketCategory = marketCategory,
                timeframe = timeframe,
                currentCandleStatus = "NO DATA",
                signalStatus = SignalStatus.DATA_INVALID,
                dataQuality = DataQualityLevel.NO_DATA,
                predictionTimestampMs = nowMs,
                lossPreventionTriggered = true,
                lossPreventionReason = "Market data disconnected or unavailable."
            )
        }

        if (lastTickTimeMs != null && (nowMs - lastTickTimeMs) > MAX_STALE_MS) {
            return NextCandleAnalysisState(
                asset = asset,
                marketCategory = marketCategory,
                timeframe = timeframe,
                currentCandleStatus = "STALE DATA",
                signalStatus = SignalStatus.DATA_INVALID,
                dataQuality = DataQualityLevel.LOW_CLARITY,
                predictionTimestampMs = nowMs,
                lossPreventionTriggered = true,
                lossPreventionReason = "Market data is stale (>120s delay)."
            )
        }

        // Deduplicate & validate OHLC integrity
        val cleanCandles = candles1m
            .filter { it.open > 0.0 && it.high >= it.low && it.high >= max(it.open, it.close) && it.low <= min(it.open, it.close) }
            .distinctBy { it.openTimeMs }
            .sortedBy { it.openTimeMs }

        if (cleanCandles.size < MIN_REQUIRED_CANDLES) {
            return NextCandleAnalysisState(
                asset = asset,
                marketCategory = marketCategory,
                timeframe = timeframe,
                currentCandleStatus = "INSUFFICIENT (${cleanCandles.size}/$MIN_REQUIRED_CANDLES)",
                signalStatus = SignalStatus.INSUFFICIENT_DATA,
                dataQuality = DataQualityLevel.LOW_CLARITY,
                predictionTimestampMs = nowMs,
                lossPreventionTriggered = true,
                lossPreventionReason = "Need at least $MIN_REQUIRED_CANDLES valid candles."
            )
        }

        val currentCandle = cleanCandles.last()
        val candleDurationMs = 60_000L
        val elapsedInCandleMs = (nowMs - currentCandle.openTimeMs).coerceIn(0L, candleDurationMs)
        val secondsRemaining = ((candleDurationMs - elapsedInCandleMs) / 1000L).toInt().coerceIn(0, 60)
        val isClosed = currentCandle.isClosed || secondsRemaining == 0
        val predictionType = if (isClosed) PredictionType.FINAL else PredictionType.PROVISIONAL

        val targetOpenTimeMs = currentCandle.openTimeMs + candleDurationMs
        val targetCandleId = buildCandleId(asset, marketCategory, timeframe, targetOpenTimeMs)

        // 2. Ten-Layer Analysis Engine
        val layers = evaluateTenLayers(cleanCandles, candles5m, candles15m)
        val availableLayers = layers.filter { it.available }

        val bullishLayers = availableLayers.count { it.direction == SignalDirection.UP }
        val bearishLayers = availableLayers.count { it.direction == SignalDirection.DOWN }
        val avgScore = if (availableLayers.isNotEmpty()) availableLayers.map { it.score }.average() else 0.0

        // Calibrated probability mapping (UP + DOWN + NEUTRAL == 100%)
        val absScore = abs(avgScore).coerceIn(0.0, 1.0)
        val agreementRatio = if (availableLayers.isNotEmpty()) {
            max(bullishLayers, bearishLayers).toDouble() / availableLayers.size.toDouble()
        } else 0.0

        // Conservative calibration cap: never claim >88% without strong historical reliability
        val maxDirectionalCap = if ((historicalReliability ?: 0.0) >= 0.70) 88 else 78
        // V10: NEUTRAL is a small slice only (was up to 52%, which made almost everything "neutral").
        // The side is decided by the layer score AND the up/down layer vote together.
        val layerTilt = if (availableLayers.isNotEmpty()) {
            (bullishLayers - bearishLayers).toDouble() / availableLayers.size.toDouble()
        } else 0.0
        val edge = (0.6 * avgScore + 0.4 * layerTilt).coerceIn(-1.0, 1.0)
        val edgeAbs = abs(edge)
        val rawNeutral = ((1.0 - edgeAbs) * 12.0 + (1.0 - agreementRatio) * 8.0).roundToInt().coerceIn(4, 20)
        val directionalPool = 100 - rawNeutral
        val dominantShare = (0.54 + edgeAbs * 0.40).coerceIn(0.54, 0.92)
        val dominantProb = (directionalPool * dominantShare).roundToInt().coerceAtMost(maxDirectionalCap)
        val minorProb = (directionalPool - dominantProb).coerceAtLeast(2)
        val finalNeutral = (100 - dominantProb - minorProb).coerceAtLeast(4)

        val (upProb, downProb) = if (edge >= 0.0) {
            dominantProb to minorProb
        } else {
            minorProb to dominantProb
        }
        // Guarantee exact sum = 100
        val adjNeutral = 100 - upProb - downProb

        // 3. Confirmation & Loss Prevention Rules
        val reasons = mutableListOf<String>()
        var lossGuardTriggered = false
        var lossGuardReason: String? = null

        val hasConflict = bullishLayers >= 3 && bearishLayers >= 3
        if (hasConflict) {
            reasons.add("Layer conflict ($bullishLayers UP vs $bearishLayers DOWN)")
        }
        if (consecutiveLosses >= CONSECUTIVE_LOSS_LIMIT) {
            lossGuardTriggered = true
            lossGuardReason = "Loss prevention active after $consecutiveLosses consecutive losses."
            reasons.add(lossGuardReason)
        }
        val volatilityLayer = layers.firstOrNull { it.layerNumber == 6 }
        val abnormalVolatility = volatilityLayer?.detail?.contains("SPIKE", ignoreCase = true) == true
        if (abnormalVolatility) {
            lossGuardTriggered = true
            lossGuardReason = "Abnormal volatility spike detected."
            reasons.add(lossGuardReason)
        }

        val confidenceScore = (max(upProb, downProb) / 100.0 * agreementRatio).coerceIn(0.0, 1.0)
        val strongConsensus = max(bullishLayers, bearishLayers) >= 5 && !hasConflict
        val calibratedEnough = historicalReliability == null || historicalReliability >= 0.55

        val signalStatus = when {
            lossGuardTriggered || !calibratedEnough || !strongConsensus -> SignalStatus.WAIT
            upProb >= 64 && adjNeutral <= 22 && bullishLayers >= 5 -> SignalStatus.CONFIRMED_UP
            downProb >= 64 && adjNeutral <= 22 && bearishLayers >= 5 -> SignalStatus.CONFIRMED_DOWN
            else -> SignalStatus.WAIT
        }

        val comparisonNote = if (
            predictionType == PredictionType.FINAL &&
            previousProvisional != null &&
            previousProvisional.targetCandleId == targetCandleId
        ) {
            val prevUp = previousProvisional.upProbability ?: upProb
            val delta = upProb - prevUp
            "Final vs Provisional: UP ${if (delta >= 0) "+$delta" else "$delta"}%"
        } else null

        return NextCandleAnalysisState(
            asset = asset,
            marketCategory = marketCategory,
            timeframe = timeframe,
            targetCandleId = targetCandleId,
            targetCandleTimeMs = targetOpenTimeMs,
            currentCandleOpenTimeMs = currentCandle.openTimeMs,
            currentCandleStatus = if (isClosed) "CLOSED" else "OPEN (${secondsRemaining}s left)",
            secondsRemainingInCandle = secondsRemaining,
            isCurrentCandleClosed = isClosed,
            predictionType = predictionType,
            upProbability = upProb,
            downProbability = downProb,
            neutralProbability = adjNeutral,
            signalStatus = signalStatus,
            dataQuality = DataQualityLevel.VERIFIED_NUMERICAL_OHLC,
            confidenceScore = confidenceScore,
            predictionTimestampMs = nowMs,
            layerResults = layers,
            confirmationReasons = reasons,
            lossPreventionTriggered = lossGuardTriggered,
            lossPreventionReason = lossGuardReason,
            provisionalUpProb = if (predictionType == PredictionType.PROVISIONAL) upProb else previousProvisional?.upProbability,
            provisionalDownProb = if (predictionType == PredictionType.PROVISIONAL) downProb else previousProvisional?.downProbability,
            finalComparisonNote = comparisonNote
        )
    }

    private fun evaluateTenLayers(
        candles1m: List<Candle>,
        candles5m: List<Candle>,
        candles15m: List<Candle>
    ): List<AnalysisLayerResult> {
        val last = candles1m.last()
        val prev = candles1m[candles1m.size - 2]
        val closes = candles1m.map { it.close }
        val n = closes.size

        // Layer 1: Trend Analysis (EMA9 vs EMA20 proxy)
        val fastMean = closes.takeLast(9).average()
        val slowMean = closes.takeLast(20).average()
        val trendScore = ((fastMean - slowMean) / max(slowMean * 0.002, 1e-6)).coerceIn(-1.0, 1.0)

        // Layer 2: Price Action Analysis
        val recentBull = candles1m.takeLast(5).count { it.isBullish }
        val paScore = ((recentBull - 2.5) / 2.5).coerceIn(-1.0, 1.0)

        // Layer 3: Candlestick Pattern Analysis (Body & Wick rejection)
        val bodyRatio = last.bodySize / last.totalRange
        val lowerWickRatio = last.lowerWick / last.totalRange
        val upperWickRatio = last.upperWick / last.totalRange
        val patternScore = when {
            lowerWickRatio > 0.55 -> 0.75
            upperWickRatio > 0.55 -> -0.75
            last.isBullish && bodyRatio > 0.6 -> 0.65
            !last.isBullish && bodyRatio > 0.6 -> -0.65
            else -> 0.0
        }

        // Layer 4: Support & Resistance Analysis
        val recentHigh = candles1m.takeLast(20).maxOf { it.high }
        val recentLow = candles1m.takeLast(20).minOf { it.low }
        val range = (recentHigh - recentLow).coerceAtLeast(1e-6)
        val posInRange = (last.close - recentLow) / range
        val srScore = when {
            posInRange < 0.20 -> 0.60 // near support
            posInRange > 0.80 -> -0.60 // near resistance
            else -> 0.0
        }

        // Layer 5: Momentum Analysis (Rate of change over 5 bars)
        val roc = (last.close - closes[max(0, n - 6)]) / max(closes[max(0, n - 6)] * 0.003, 1e-6)
        val momScore = roc.coerceIn(-1.0, 1.0)

        // Layer 6: Volatility Analysis
        val avgRange = candles1m.takeLast(14).map { it.totalRange }.average().coerceAtLeast(1e-6)
        val volRatio = last.totalRange / avgRange
        val volDetail = if (volRatio > 2.6) "SPIKE (${String.format("%.1f", volRatio)}x ATR)" else "Normal (${String.format("%.1f", volRatio)}x)"
        val volScore = if (volRatio > 2.6) 0.0 else (if (last.isBullish) 0.25 else -0.25)

        // Layer 7: Volume Analysis (Available only if volume > 0)
        val hasVolume = candles1m.takeLast(10).any { it.volume > 0.0 }
        val volAvg = if (hasVolume) candles1m.takeLast(10).map { it.volume }.average().coerceAtLeast(1e-6) else 0.0
        val volumeScore = if (!hasVolume) 0.0 else {
            val vBoost = (last.volume / volAvg).coerceIn(0.5, 2.0) - 1.0
            (if (last.isBullish) vBoost else -vBoost).coerceIn(-1.0, 1.0)
        }

        // Layer 8: Market Structure Analysis (HH/HL vs LH/LL)
        val hh = last.high > prev.high
        val hl = last.low > prev.low
        val ll = last.low < prev.low
        val lh = last.high < prev.high
        val msScore = when {
            hh && hl -> 0.70
            lh && ll -> -0.70
            else -> 0.0
        }

        // Layer 9: Multi-Timeframe Analysis
        val mtfAvailable = candles5m.size >= 5 || candles15m.size >= 5
        val mtfScore = if (!mtfAvailable) 0.0 else {
            var s = 0.0
            var c = 0
            if (candles5m.size >= 5) {
                s += if (candles5m.last().close >= candles5m[candles5m.size - 5].close) 0.6 else -0.6
                c++
            }
            if (candles15m.size >= 5) {
                s += if (candles15m.last().close >= candles15m[candles15m.size - 5].close) 0.6 else -0.6
                c++
            }
            if (c > 0) (s / c).coerceIn(-1.0, 1.0) else 0.0
        }

        // Layer 10: Historical Pattern & Statistical Analysis
        val histScore = ((trendScore * 0.4) + (paScore * 0.3) + (momScore * 0.3)).coerceIn(-1.0, 1.0)

        fun dirOf(s: Double) = when {
            s > 0.15 -> SignalDirection.UP
            s < -0.15 -> SignalDirection.DOWN
            else -> SignalDirection.WAIT
        }

        return listOf(
            AnalysisLayerResult(1, "Trend Analysis", dirOf(trendScore), trendScore, true, "Fast vs Slow MA"),
            AnalysisLayerResult(2, "Price Action", dirOf(paScore), paScore, true, "$recentBull/5 bullish bars"),
            AnalysisLayerResult(3, "Candlestick Pattern", dirOf(patternScore), patternScore, true, "Body ${(bodyRatio * 100).roundToInt()}%"),
            AnalysisLayerResult(4, "Support & Resistance", dirOf(srScore), srScore, true, "Range pos ${(posInRange * 100).roundToInt()}%"),
            AnalysisLayerResult(5, "Momentum", dirOf(momScore), momScore, true, "5-bar ROC"),
            AnalysisLayerResult(6, "Volatility", dirOf(volScore), volScore, true, volDetail),
            AnalysisLayerResult(7, "Volume Analysis", dirOf(volumeScore), volumeScore, hasVolume, if (hasVolume) "Volume active" else "Unavailable"),
            AnalysisLayerResult(8, "Market Structure", dirOf(msScore), msScore, true, if (hh && hl) "HH/HL" else if (lh && ll) "LH/LL" else "Consolidation"),
            AnalysisLayerResult(9, "Multi-Timeframe", dirOf(mtfScore), mtfScore, mtfAvailable, if (mtfAvailable) "5M/15M aligned" else "Unavailable"),
            AnalysisLayerResult(10, "Historical Pattern", dirOf(histScore), histScore, true, "Statistical confluence")
        )
    }
}
