package com.example.domain.ml

import com.example.domain.engine.AdvancedCandlePatternEngine
import com.example.domain.engine.AdvancedSMCEngine
import com.example.domain.engine.MarketFilters
import com.example.domain.engine.MarketRegimeDetector
import com.example.domain.engine.MultiTimeframeConfirmationEngine
import com.example.domain.engine.SelectiveSignalEngine
import com.example.domain.engine.TechnicalAnalysisEngine
import com.example.domain.engine.VisualAnalysisEngine
import com.example.domain.model.Candle
import com.example.domain.model.ChartVisionResult
import com.example.domain.model.DataQualityLevel
import com.example.domain.model.ExplainabilityReport
import com.example.domain.model.FeatureContribution
import com.example.domain.model.FullTradingAnalysis
import com.example.domain.model.MarketRegimeType
import com.example.domain.model.ModelValidationMetrics
import com.example.domain.model.MultiHorizonEstimate
import com.example.domain.model.NextCandleProbability
import com.example.domain.model.RiskValidationReport
import com.example.domain.model.SignalDecision
import com.example.domain.model.SignalDirection
import com.example.domain.model.SignalTier
import com.example.domain.otc.OTCModelManager
import com.example.domain.validation.ProbabilityCalibrationEngine
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * V7 Model Explainability Engine (SHAP-style additive attribution).
 * Separates positive supporting evidence from opposing/negative evidence.
 */
object ModelExplainabilityEngine {

    fun explain(
        modelName: String,
        modelVersion: String,
        targetDirection: SignalDirection,
        contributions: List<FeatureContribution>,
        regimeReason: String?,
        mtfSummary: String?,
        driftReason: String?
    ): ExplainabilityReport {
        val positive = mutableListOf<String>()
        val negative = mutableListOf<String>()

        val forDown = targetDirection == SignalDirection.DOWN

        for (c in contributions.take(8)) {
            if (abs(c.impactScore) < 0.04) continue
            val supportsChosen = if (forDown) c.impactScore < 0 else c.impactScore > 0
            if (supportsChosen) {
                positive.add(c.humanLabel)
            } else {
                negative.add(c.humanLabel)
            }
        }

        if (!regimeReason.isNullOrBlank()) {
            if (targetDirection == SignalDirection.WAIT) negative.add("Regime: $regimeReason")
            else positive.add("Regime: $regimeReason")
        }
        if (!mtfSummary.isNullOrBlank() && mtfSummary != "No Multi-Timeframe Data") {
            if (mtfSummary.contains("Conflict")) negative.add(mtfSummary)
            else positive.add(mtfSummary)
        }
        if (!driftReason.isNullOrBlank() && driftReason.contains("drift", ignoreCase = true)) {
            negative.add(driftReason)
        }

        if (positive.isEmpty()) positive.add("Technical baseline evaluated")
        if (negative.isEmpty()) negative.add("No major opposing filter triggered")

        return ExplainabilityReport(
            modelUsed = modelName,
            modelVersion = modelVersion,
            positiveEvidence = positive.take(5),
            negativeEvidence = negative.take(5),
            featureContributions = contributions
        )
    }
}

/**
 * V7 Signal Quality & Tiered Decision Filter.
 * Maps calibrated probabilities, model agreement, regime, and data quality into:
 * STRONG UP / UP / STRONG DOWN / DOWN / NEUTRAL / WAIT / DATA ERROR.
 */
object SignalQualityEngine {

    data class DecisionResult(
        val tier: SignalTier,
        val direction: SignalDirection,
        val decision: SignalDecision,
        val directionalMode: String,
        val qualityScore: Int,
        val blockReasons: List<String>
    )

    fun evaluate(
        dataQuality: DataQualityLevel,
        closedCount: Int,
        minRequiredBars: Int,
        upProb: Int,
        downProb: Int,
        neutralProb: Int,
        modelDisagreement: Double,
        isRegimeTradable: Boolean,
        regimeReason: String,
        mtfConflict: Boolean,
        driftDetected: Boolean,
        observationElapsed: Long,
        observationRequired: Long,
        strictGateDirection: SignalDirection,
        strictGateBlockedBy: String?
    ): DecisionResult {
        val blocks = mutableListOf<String>()

        if (dataQuality == DataQualityLevel.NO_DATA || dataQuality == DataQualityLevel.LOW_CLARITY || closedCount < minRequiredBars) {
            blocks.add("Data incomplete or low clarity ($closedCount/$minRequiredBars closed bars)")
            return DecisionResult(
                tier = SignalTier.DATA_ERROR,
                direction = SignalDirection.WAIT,
                decision = SignalDecision.WAIT,
                directionalMode = "DATA ERROR",
                qualityScore = 0,
                blockReasons = blocks
            )
        }

        if (observationRequired > 0L && observationElapsed < observationRequired) {
            blocks.add("Observation gate active (${observationElapsed}s / ${observationRequired}s)")
        }
        if (!isRegimeTradable) {
            blocks.add("Market regime unsuitable: $regimeReason")
        }
        if (modelDisagreement > 0.22) {
            blocks.add("ML models disagree strongly (spread=${"%.2f".format(modelDisagreement)})")
        }
        if (mtfConflict) {
            blocks.add("Multi-timeframe conflict detected")
        }
        if (driftDetected) {
            blocks.add("Model calibration/regime drift warning")
        }
        if (strictGateDirection == SignalDirection.WAIT && !strictGateBlockedBy.isNullOrBlank()) {
            blocks.add(strictGateBlockedBy)
        }

        val dominantProb = max(upProb, downProb)
        val edge = abs(upProb - downProb)
        var quality = (dominantProb - (modelDisagreement * 60.0).roundToInt() - (neutralProb / 3)).coerceIn(0, 96)

        if (blocks.isNotEmpty()) {
            quality = min(quality, 48)
            val isNeutral = neutralProb >= 45 && edge < 12
            return DecisionResult(
                tier = if (isNeutral) SignalTier.NEUTRAL else SignalTier.WAIT,
                direction = SignalDirection.WAIT,
                decision = SignalDecision.WAIT,
                directionalMode = "WAIT",
                qualityScore = quality,
                blockReasons = blocks
            )
        }

        if (strictGateDirection == SignalDirection.UP && upProb >= 62 && edge >= 22) {
            val isStrong = upProb >= 76 && modelDisagreement <= 0.12 && quality >= 72
            val tier = if (isStrong) SignalTier.STRONG_UP else SignalTier.UP
            return DecisionResult(
                tier = tier,
                direction = SignalDirection.UP,
                decision = SignalDecision.BUY,
                directionalMode = "LONG / BUY",
                qualityScore = quality.coerceAtLeast(if (isStrong) 76 else 64),
                blockReasons = emptyList()
            )
        }

        if (strictGateDirection == SignalDirection.DOWN && downProb >= 62 && edge >= 22) {
            val isStrong = downProb >= 76 && modelDisagreement <= 0.12 && quality >= 72
            val tier = if (isStrong) SignalTier.STRONG_DOWN else SignalTier.DOWN
            return DecisionResult(
                tier = tier,
                direction = SignalDirection.DOWN,
                decision = SignalDecision.SELL,
                directionalMode = "SHORT / SELL",
                qualityScore = quality.coerceAtLeast(if (isStrong) 76 else 64),
                blockReasons = emptyList()
            )
        }

        blocks.add("Probability edge insufficient for entry (UP=$upProb%, DOWN=$downProb%, NT=$neutralProb%)")
        return DecisionResult(
            tier = if (neutralProb >= 42) SignalTier.NEUTRAL else SignalTier.WAIT,
            direction = SignalDirection.WAIT,
            decision = SignalDecision.WAIT,
            directionalMode = "WAIT",
            qualityScore = min(quality, 52),
            blockReasons = blocks
        )
    }
}

/**
 * V7 Smart Ensemble Prediction Engine.
 * Combines:
 * - Out-of-sample validated ML models (Logistic Regression, Random Forest, XGBoost-style GBDT, GRU Sequence)
 * - Technical Indicator & Decorrelated Feature Engine
 * - Advanced Candle Pattern Engine
 * - Advanced SMC & Market Structure Engine
 * - Market Regime Detector
 * - Multi-Timeframe Confirmation Engine
 * - Strict OTC Isolation via OTCModelManager
 */
object EnsemblePredictionEngine {

    fun analyze(
        asset: String,
        marketType: String,
        timeframe: String,
        candles1m: List<Candle>,
        candles5m: List<Candle> = emptyList(),
        candles15m: List<Candle> = emptyList(),
        candles30m: List<Candle> = emptyList(),
        candles30s: List<Candle> = emptyList(),
        observationSeconds: Long = 0L,
        minObservationRequiredSeconds: Long = 0L,
        isScreenMode: Boolean = false,
        visionResult: ChartVisionResult? = null,
        screenshotPath: String? = null,
        aiNotes: String? = null,
        aiBengali: String? = null
    ): FullTradingAnalysis {
        val now = System.currentTimeMillis()
        val isOtc = OTCModelManager.isOtcAsset(asset, marketType, isScreenMode)
        val effectiveMarketType = if (isOtc) OTCModelManager.detectBrokerSource(asset, isScreenMode) else marketType

        if (isOtc) {
            OTCModelManager.recordOtcCandles(asset, effectiveMarketType, candles1m)
        }

        val workingCandles = if (isOtc) {
            OTCModelManager.getIsolatedOtcHistory(asset, candles1m)
        } else {
            candles1m
        }

        val closed = workingCandles.filter { it.isClosed }
        val minRequired = if (isScreenMode) VisualAnalysisEngine.MIN_CANDLES else 25

        if (closed.size < minRequired) {
            val otcProfile = if (isOtc) OTCModelManager.buildOtcProfile(asset, workingCandles, isScreenMode) else null
            return buildInsufficientResult(
                now = now,
                asset = asset,
                marketType = effectiveMarketType,
                timeframe = timeframe,
                closedCount = closed.size,
                minRequired = minRequired,
                isOtc = isOtc,
                otcLimitation = otcProfile?.limitationNotice ?: "কমপক্ষে $minRequired টি ক্লোজড ক্যান্ডেল প্রয়োজন (পাওয়া গেছে ${closed.size} টি)",
                observationSeconds = observationSeconds,
                visionResult = visionResult,
                screenshotPath = screenshotPath
            )
        }

        // 1. Run specialized V7 domain engines
        val regime = MarketRegimeDetector.detect(closed)
        val priceAction = AdvancedCandlePatternEngine.analyze(closed)
        val smc = AdvancedSMCEngine.analyze(closed)
        val technicals = TechnicalAnalysisEngine.evaluateTechnicalIndicators(closed)
        val mtf = MultiTimeframeConfirmationEngine.evaluate(
            candles1m = closed,
            candles5m = if (isOtc) emptyList() else candles5m,
            candles15m = if (isOtc) emptyList() else candles15m,
            candles30m = if (isOtc) emptyList() else candles30m,
            candles30s = if (isOtc) emptyList() else candles30s
        )

        // 2. Run OOS-validated ML Model Registry (isolated scope per OTC asset vs Regular market)
        val scopeKey = if (isOtc) "OTC_${OTCModelManager.normalizeAssetKey(asset)}" else "REG_${asset.uppercase()}_$timeframe"
        val models = ModelRegistry.getOrEvaluateModels(scopeKey, closed)
        val fv = MarketFeatureExtractor.extract(closed)

        var weightedProbUp = 0.50
        var modelDisagreement = 0.0
        var avgUncertainty = 0.50
        var primaryModelEntry = models.maxByOrNull { it.weight }
        val mergedContributions = mutableMapOf<String, Double>()

        if (fv != null && models.isNotEmpty()) {
            val preds = models.map { entry ->
                val rawPred = entry.model.predict(fv, closed)
                val calP = entry.calibrator.calibrate(rawPred.rawProbUp)
                Triple(entry, rawPred, calP)
            }
            val validPreds = preds.filter { it.second.isTrainedAndValidated }.ifEmpty { preds }
            val wSum = validPreds.sumOf { it.first.weight }.coerceAtLeast(1e-9)
            weightedProbUp = validPreds.sumOf { (it.first.weight / wSum) * it.third }.coerceIn(0.08, 0.92)

            val meanP = validPreds.map { it.third }.average()
            modelDisagreement = sqrt(validPreds.map { (it.third - meanP) * (it.third - meanP) }.average())
            avgUncertainty = validPreds.map { it.second.uncertainty }.average()

            for ((entry, rawPred, _) in validPreds) {
                val w = entry.weight / wSum
                for (fc in rawPred.featureContributions) {
                    mergedContributions[fc.featureName] = (mergedContributions[fc.featureName] ?: 0.0) + fc.impactScore * w
                }
            }
        }

        // 3. Domain rule gate (VisualAnalysisEngine for screen/OTC charts, SelectiveSignalEngine + Technical rules for long OHLC)
        val visualVerdict = VisualAnalysisEngine.evaluate(closed)
        val gateDir: SignalDirection
        val gateBlockedBy: String?
        if (isScreenMode || closed.size < 150) {
            gateDir = visualVerdict.direction
            gateBlockedBy = visualVerdict.blockedBy
        } else {
            val sel = SelectiveSignalEngine.evaluate(closed)
            gateDir = if (sel.direction != SignalDirection.WAIT) sel.direction else visualVerdict.direction
            gateBlockedBy = if (gateDir == SignalDirection.WAIT) (sel.blockedBy ?: visualVerdict.blockedBy) else null
        }

        // Blend ML calibrated probability with rule-gate directional evidence
        val ruleProbUp = when (gateDir) {
            SignalDirection.UP -> (visualVerdict.upProbability / 100.0).coerceIn(0.65, 0.88)
            SignalDirection.DOWN -> (1.0 - (visualVerdict.downProbability / 100.0)).coerceIn(0.12, 0.35)
            SignalDirection.WAIT -> 0.50
        }
        val blendedDirectionalUp = if (gateDir != SignalDirection.WAIT) {
            (0.55 * weightedProbUp + 0.45 * ruleProbUp).coerceIn(0.10, 0.90)
        } else {
            weightedProbUp
        }

        // 4. Calibrate UP% + DOWN% + NEUTRAL% = 100%
        val neutralPct = computeNeutralProbability(
            regime = regime,
            modelDisagreement = modelDisagreement,
            avgUncertainty = avgUncertainty,
            gateDir = gateDir
        )
        val directionalBudget = 100 - neutralPct
        var upPct = (directionalBudget * blendedDirectionalUp).roundToInt().coerceIn(4, directionalBudget - 4)
        var downPct = directionalBudget - upPct

        // Ensure clear separation when both ML and rule gate agree strongly
        if (gateDir == SignalDirection.UP && upPct < 72 && modelDisagreement < 0.14 && regime.isTradable) {
            val shift = min(74 - upPct, downPct - 6).coerceAtLeast(0)
            upPct += shift
            downPct -= shift
        } else if (gateDir == SignalDirection.DOWN && downPct < 72 && modelDisagreement < 0.14 && regime.isTradable) {
            val shift = min(74 - downPct, upPct - 6).coerceAtLeast(0)
            downPct += shift
            upPct -= shift
        }
        val finalNeutral = (100 - upPct - downPct).coerceAtLeast(5)
        val fixSum = 100 - (upPct + downPct + finalNeutral)
        if (upPct >= downPct) upPct += fixSum else downPct += fixSum

        // 5. Drift & Quality Decision Gate
        val drift = ModelDriftMonitor.inspectDrift(scopeKey, regime)
        val dataQuality = if (isScreenMode) DataQualityLevel.VISUAL_SCREEN_CAPTURE else DataQualityLevel.VERIFIED_NUMERICAL_OHLC

        val decisionRes = SignalQualityEngine.evaluate(
            dataQuality = dataQuality,
            closedCount = closed.size,
            minRequiredBars = minRequired,
            upProb = upPct,
            downProb = downPct,
            neutralProb = finalNeutral,
            modelDisagreement = modelDisagreement,
            isRegimeTradable = regime.isTradable,
            regimeReason = regime.reason,
            mtfConflict = mtf.hasConflict,
            driftDetected = drift.driftDetected,
            observationElapsed = observationSeconds,
            observationRequired = minObservationRequiredSeconds,
            strictGateDirection = gateDir,
            strictGateBlockedBy = gateBlockedBy
        )

        if (isOtc && decisionRes.decision != SignalDecision.WAIT) {
            OTCModelManager.incrementOtcSignalCount(asset)
        }

        // 6. Optional 2-candle & 3-candle horizon estimates (only validated if >= 80 chronological bars)
        val multiHorizon = evaluateMultiHorizon(closed)

        // 7. SHAP-style Explainability Report
        val sortedContribs = mergedContributions.entries.map { (k, v) ->
            FeatureContribution(k, v, "$k (${if (v >= 0) "+" else ""}${"%.2f".format(v)})")
        }.sortedByDescending { abs(it.impactScore) }

        val activeModelLabel = if (models.size > 1) {
            "HD-Ensemble (${models.size} OOS Models)"
        } else {
            primaryModelEntry?.model?.name ?: "LogisticRegression-V7"
        }
        val activeModelVersion = primaryModelEntry?.model?.version ?: "7.0.1"

        val explainability = ModelExplainabilityEngine.explain(
            modelName = activeModelLabel,
            modelVersion = activeModelVersion,
            targetDirection = decisionRes.direction,
            contributions = sortedContribs,
            regimeReason = regime.reason,
            mtfSummary = mtf.alignmentSummary,
            driftReason = drift.reason
        )

        val trendStrengthScore = ((regime.efficiencyRatio * 60.0) + ((technicals.adx14 ?: 20.0) * 0.8)).roundToInt().coerceIn(0, 100)
        val trendContinuationProb = if (regime.isTradable) (55 + (regime.efficiencyRatio * 30.0).roundToInt()).coerceIn(50, 84) else 38
        val reversalPossibilityProb = (100 - trendContinuationProb).coerceIn(16, 75)

        val otcProfile = if (isOtc) OTCModelManager.buildOtcProfile(asset, workingCandles, isScreenMode) else null
        val validationMetrics = primaryModelEntry?.metrics?.copy(
            driftDetected = drift.driftDetected,
            note = primaryModelEntry.metrics.note + " | " + drift.reason
        )

        val risk = RiskValidationReport(
            dataQualityOk = true,
            marketDirectionClear = decisionRes.direction != SignalDirection.WAIT,
            entryLocationFavorable = visualVerdict.passed.contains("pullback") || smc.retestState.contains("Confirmed"),
            structureConfirmed = !smc.structureState.startsWith("Ranging") || visualVerdict.passed.contains("trend"),
            candleConfirmed = priceAction.detectedPatterns.any { it.bias != SignalDirection.WAIT },
            liquidityConditionSafe = !smc.breakoutState.startsWith("Fake") && visualVerdict.passed.contains("room"),
            trendStrengthOk = regime.isTradable,
            lowReversalRisk = regime.primaryRegime != MarketRegimeType.POSSIBLE_REVERSAL && !priceAction.exhaustionDetected,
            contradictoryEvidence = mtf.hasConflict || modelDisagreement > 0.22,
            reasons = decisionRes.blockReasons.ifEmpty { explainability.positiveEvidence }
        )

        val bnExplanation = buildBengaliExplanation(
            tier = decisionRes.tier,
            direction = decisionRes.direction,
            upPct = upPct,
            downPct = downPct,
            neutralPct = finalNeutral,
            regime = regime,
            explainability = explainability,
            blockReasons = decisionRes.blockReasons,
            otcNote = otcProfile?.limitationNotice,
            aiBengali = aiBengali
        )

        val summary = buildString {
            append("$asset ($timeframe) [${decisionRes.tier.label}]: ")
            append("UP=$upPct%, DOWN=$downPct%, NEUTRAL=$finalNeutral%. ")
            append("Model=$activeModelLabel, Regime=${regime.primaryRegime.label}. ")
            if (decisionRes.blockReasons.isNotEmpty()) {
                append("Filter: ${decisionRes.blockReasons.first()}. ")
            }
            if (!aiNotes.isNullOrBlank()) append(aiNotes)
        }

        return FullTradingAnalysis(
            id = UUID.randomUUID().toString(),
            timestampMs = now,
            asset = asset,
            marketType = effectiveMarketType,
            timeframe = timeframe,
            currentPrice = closed.lastOrNull()?.close,
            dataQuality = dataQuality,
            signalDirection = decisionRes.direction,
            signalDecision = decisionRes.decision,
            signalTier = decisionRes.tier,
            directionalModeLabel = decisionRes.directionalMode,
            modelName = activeModelLabel,
            modelVersion = activeModelVersion,
            isOtcMarket = isOtc,
            otcLimitationNote = otcProfile?.limitationNotice,
            observationSeconds = observationSeconds,
            bullishStrength = upPct,
            bearishStrength = downPct,
            signalQualityScore = decisionRes.qualityScore,
            trendStrengthScore = trendStrengthScore,
            priceAction = priceAction,
            smc = smc,
            technicals = technicals,
            multiTimeframe = mtf,
            regimeReport = regime,
            explainability = explainability,
            validationMetrics = validationMetrics,
            nextCandleProbability = NextCandleProbability(
                upProbability = upPct,
                downProbability = downPct,
                neutralProbability = finalNeutral,
                isValidated = decisionRes.direction != SignalDirection.WAIT,
                validationNote = explainability.positiveEvidence.take(2).joinToString(" + "),
                modelUncertainty = avgUncertainty,
                trendContinuationProb = trendContinuationProb,
                reversalPossibilityProb = reversalPossibilityProb,
                multiHorizon = multiHorizon
            ),
            riskValidation = risk,
            visionResult = visionResult,
            summary = summary,
            bengaliExplanation = bnExplanation,
            screenshotPath = screenshotPath
        )
    }

    private fun computeNeutralProbability(
        regime: com.example.domain.model.RegimeReport,
        modelDisagreement: Double,
        avgUncertainty: Double,
        gateDir: SignalDirection
    ): Int {
        // V10: smaller neutral slice so UP / DOWN stay readable
        var neutral = 8.0
        if (!regime.isTradable) neutral += 14.0
        if (regime.primaryRegime == MarketRegimeType.SIDEWAYS || regime.primaryRegime == MarketRegimeType.LOW_VOLATILITY) {
            neutral += 8.0
        }
        neutral += (modelDisagreement * 40.0)
        neutral += (avgUncertainty * 10.0)
        if (gateDir == SignalDirection.WAIT) neutral += 6.0
        return neutral.roundToInt().coerceIn(6, 40)
    }

    private fun evaluateMultiHorizon(closed: List<Candle>): MultiHorizonEstimate {
        if (closed.size < 80) {
            return MultiHorizonEstimate(
                next2CandlesDirection = SignalDirection.WAIT,
                next2CandlesProb = 50,
                next2CandlesValidated = false,
                next3CandlesDirection = SignalDirection.WAIT,
                next3CandlesProb = 50,
                next3CandlesValidated = false,
                validationNote = "2/3-candle horizon requires >= 80 historical bars (currently ${closed.size})"
            )
        }
        val fv = MarketFeatureExtractor.extract(closed) ?: return MultiHorizonEstimate(
            SignalDirection.WAIT, 50, false, SignalDirection.WAIT, 50, false, "Feature extraction pending"
        )
        val m2 = LogisticRegressionModel("Horizon2-LR", "7.0.1")
        val (met2, cal2) = ProbabilityCalibrationEngine.validateWalkForward(m2, closed, horizon = 2, embargoBars = 3)
        val p2 = cal2.calibrate(m2.predict(fv, closed).rawProbUp)

        val m3 = LogisticRegressionModel("Horizon3-LR", "7.0.1")
        val (met3, cal3) = ProbabilityCalibrationEngine.validateWalkForward(m3, closed, horizon = 3, embargoBars = 4)
        val p3 = cal3.calibrate(m3.predict(fv, closed).rawProbUp)

        val dir2 = when {
            !met2.isPromoted -> SignalDirection.WAIT
            p2 >= 0.58 -> SignalDirection.UP
            p2 <= 0.42 -> SignalDirection.DOWN
            else -> SignalDirection.WAIT
        }
        val dir3 = when {
            !met3.isPromoted -> SignalDirection.WAIT
            p3 >= 0.58 -> SignalDirection.UP
            p3 <= 0.42 -> SignalDirection.DOWN
            else -> SignalDirection.WAIT
        }

        return MultiHorizonEstimate(
            next2CandlesDirection = dir2,
            next2CandlesProb = (max(p2, 1.0 - p2) * 100.0).roundToInt(),
            next2CandlesValidated = met2.isPromoted,
            next3CandlesDirection = dir3,
            next3CandlesProb = (max(p3, 1.0 - p3) * 100.0).roundToInt(),
            next3CandlesValidated = met3.isPromoted,
            validationNote = "H2 Brier=${"%.3f".format(met2.brierScore)} | H3 Brier=${"%.3f".format(met3.brierScore)}"
        )
    }

    private fun buildBengaliExplanation(
        tier: SignalTier,
        direction: SignalDirection,
        upPct: Int,
        downPct: Int,
        neutralPct: Int,
        regime: com.example.domain.model.RegimeReport,
        explainability: ExplainabilityReport,
        blockReasons: List<String>,
        otcNote: String?,
        aiBengali: String?
    ): String {
        val topSup = explainability.positiveEvidence.take(2).joinToString(" + ")
        val topOpp = explainability.negativeEvidence.firstOrNull() ?: "কোনো বড় বাধা নেই"

        val core = when (direction) {
            SignalDirection.UP ->
                "${tier.label} (LONG/BUY): $topSup। সম্ভাবনা: UP $upPct%, DOWN $downPct%, Neutral $neutralPct%। সতর্কতা: $topOpp।"
            SignalDirection.DOWN ->
                "${tier.label} (SHORT/SELL): $topSup। সম্ভাবনা: DOWN $downPct%, UP $upPct%, Neutral $neutralPct%। সতর্কতা: $topOpp।"
            SignalDirection.WAIT ->
                "${tier.label}: ${blockReasons.firstOrNull() ?: regime.reason}। (UP $upPct%, DOWN $downPct%, Neutral $neutralPct%) — নিশ্চিত সেটআপ ছাড়া ট্রেড নয়।"
        }
        return buildString {
            append(core)
            if (!otcNote.isNullOrBlank()) append("
$otcNote")
            if (!aiBengali.isNullOrBlank()) append("
$aiBengali")
        }
    }

    private fun buildInsufficientResult(
        now: Long,
        asset: String,
        marketType: String,
        timeframe: String,
        closedCount: Int,
        minRequired: Int,
        isOtc: Boolean,
        otcLimitation: String,
        observationSeconds: Long,
        visionResult: ChartVisionResult?,
        screenshotPath: String?
    ): FullTradingAnalysis {
        val risk = RiskValidationReport(
            dataQualityOk = false,
            marketDirectionClear = false,
            entryLocationFavorable = false,
            structureConfirmed = false,
            candleConfirmed = false,
            liquidityConditionSafe = false,
            trendStrengthOk = false,
            lowReversalRisk = false,
            contradictoryEvidence = true,
            reasons = listOf(otcLimitation)
        )
        return FullTradingAnalysis(
            id = UUID.randomUUID().toString(),
            timestampMs = now,
            asset = asset,
            marketType = marketType,
            timeframe = timeframe,
            currentPrice = null,
            dataQuality = if (closedCount == 0) DataQualityLevel.NO_DATA else DataQualityLevel.LOW_CLARITY,
            signalDirection = SignalDirection.WAIT,
            signalDecision = SignalDecision.WAIT,
            signalTier = SignalTier.DATA_ERROR,
            directionalModeLabel = "DATA ERROR",
            modelName = "HD-Ensemble-V7",
            modelVersion = "7.0.1",
            isOtcMarket = isOtc,
            otcLimitationNote = otcLimitation,
            observationSeconds = observationSeconds,
            bullishStrength = 25,
            bearishStrength = 25,
            signalQualityScore = 0,
            trendStrengthScore = 0,
            priceAction = null,
            smc = null,
            technicals = null,
            multiTimeframe = null,
            regimeReport = null,
            explainability = null,
            validationMetrics = null,
            nextCandleProbability = NextCandleProbability(
                upProbability = 25,
                downProbability = 25,
                neutralProbability = 50,
                isValidated = false,
                validationNote = otcLimitation
            ),
            riskValidation = risk,
            visionResult = visionResult,
            summary = "DATA ERROR ($asset): $otcLimitation",
            bengaliExplanation = "DATA ERROR: $otcLimitation",
            screenshotPath = screenshotPath
        )
    }
}
