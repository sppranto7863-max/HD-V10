package com.example.domain.model

enum class SignalDirection(val label: String, val subtitle: String) {
    UP("UP", "BULLISH SIGNAL"),
    DOWN("DOWN", "BEARISH SIGNAL"),
    WAIT("WAIT", "NO VALID SIGNAL")
}

/**
 * V7 Granular Signal Tier (maps cleanly to LONG/BUY, SHORT/SELL, NEUTRAL, WAIT, or DATA_ERROR).
 */
enum class SignalTier(val label: String, val tradeAction: String) {
    STRONG_UP("STRONG UP", "LONG / BUY"),
    UP("UP", "LONG / BUY"),
    STRONG_DOWN("STRONG DOWN", "SHORT / SELL"),
    DOWN("DOWN", "SHORT / SELL"),
    NEUTRAL("NEUTRAL", "HOLD / NO EDGE"),
    WAIT("WAIT", "WAIT (FILTERED)"),
    DATA_ERROR("DATA ERROR", "INVALID / INCOMPLETE DATA")
}

enum class SignalDecision {
    BUY,
    SELL,
    WAIT
}

enum class DataQualityLevel(val label: String) {
    VERIFIED_NUMERICAL_OHLC("VERIFIED OHLC"),
    VISUAL_SCREEN_CAPTURE("VISUAL ANALYSIS"),
    LOW_CLARITY("LOW CLARITY"),
    NO_DATA("NO DATA")
}

enum class MarketRegimeType(val label: String, val tradable: Boolean) {
    STRONG_UPTREND("Strong Uptrend", true),
    STRONG_DOWNTREND("Strong Downtrend", true),
    WEAK_TREND("Weak Trend", true),
    SIDEWAYS("Sideways Market", false),
    CHOPPY("Choppy Market", false),
    HIGH_VOLATILITY("High Volatility", true),
    LOW_VOLATILITY("Low Volatility", false),
    VOLATILITY_EXPANSION("Volatility Expansion", true),
    VOLATILITY_CONTRACTION("Volatility Contraction", false),
    SUDDEN_SPIKE("Sudden Spike", false),
    POSSIBLE_REVERSAL("Possible Reversal", false),
    UNSTABLE_MARKET("Unstable Market", false)
}

enum class AnalysisStage(val stepNumber: Int, val title: String) {
    SCREEN_CAPTURE(1, "Screen Capture"),
    CHART_DETECTION(2, "Chart Detection"),
    CANDLE_RECOGNITION(3, "Candle Recognition"),
    ASSET_RECOGNITION(4, "Asset Recognition"),
    TIMEFRAME_DETECTION(5, "Timeframe Detection"),
    PRICE_ACTION_ANALYSIS(6, "Price Action Analysis"),
    MARKET_STRUCTURE_ANALYSIS(7, "Market Structure Analysis"),
    LIQUIDITY_ANALYSIS(8, "Liquidity Analysis"),
    SMC_ANALYSIS(9, "SMC Analysis"),
    TECHNICAL_INDICATOR_ANALYSIS(10, "Technical Indicator Analysis"),
    TREND_REVERSAL_DETECTION(11, "Trend and Reversal Detection"),
    MULTI_TIMEFRAME_ANALYSIS(12, "Multi-Timeframe Analysis"),
    NEXT_CANDLE_ESTIMATION(13, "Next Candle Estimation"),
    RISK_VALIDATION(14, "Risk Validation"),
    FINAL_DECISION(15, "Final Decision")
}

enum class ObservationPhase(val label: String) {
    IDLE("STANDBY"),
    SCREEN_ACCESS_REQUIRED("SCREEN ACCESS REQUIRED"),
    SCANNING("SCANNING MARKET..."),
    OBSERVING_INITIAL("OBSERVING MARKET"),
    VALIDATED_SIGNAL("ANALYSIS COMPLETE"),
    INTERRUPTED("SCREEN SHARE INTERRUPTED"),
    ERROR("CONNECTION ERROR")
}

data class Candle(
    val openTimeMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double = 0.0,
    val isClosed: Boolean = true
) {
    val isBullish: Boolean get() = close >= open
    val bodySize: Double get() = kotlin.math.abs(close - open)
    val totalRange: Double get() = (high - low).coerceAtLeast(1e-9)
    val upperWick: Double get() = high - maxOf(open, close)
    val lowerWick: Double get() = minOf(open, close) - low
    val bodyToWickRatio: Double get() = bodySize / (upperWick + lowerWick).coerceAtLeast(1e-9)
}

data class ChartVisionResult(
    val chartDetected: Boolean,
    val greenCandleColumns: Int,
    val redCandleColumns: Int,
    val detectedBodyCount: Int,
    val avgUpperWickRatio: Float,
    val avgLowerWickRatio: Float,
    val visualTrendSlope: Float,
    val clarityScore: Float,
    val imageWidth: Int,
    val imageHeight: Int,
    val dominantDirectionHint: SignalDirection
)

data class CandlePatternHit(
    val name: String,
    val bias: SignalDirection,
    val candleIndex: Int,
    val locationLabel: String,
    val bodyToWickRatio: Double,
    val rangeToAtrRatio: Double,
    val confidence: Double
)

data class PriceActionReport(
    val patterns: List<String>,
    val detectedPatterns: List<CandlePatternHit> = emptyList(),
    val consecutiveBullish: Int,
    val consecutiveBearish: Int,
    val rejectionType: String,
    val momentumState: String,
    val exhaustionDetected: Boolean,
    val bullishScore: Double,
    val bearishScore: Double
)

data class StructureEvidence(
    val type: String,
    val bias: SignalDirection,
    val priceLevel: Double?,
    val timestampMs: Long,
    val detail: String
)

data class SmcReport(
    val structureState: String,
    val bosDetected: String,
    val chochDetected: String,
    val liquiditySweep: String,
    val buySideLiquidity: Double?,
    val sellSideLiquidity: Double?,
    val equalHighsLevel: Double? = null,
    val equalLowsLevel: Double? = null,
    val orderBlockZone: String,
    val fairValueGap: String,
    val supplyDemandZone: String,
    val premiumDiscountPosition: String,
    val breakoutState: String = "No Breakout",
    val retestState: String = "No Retest",
    val displacementDetected: Boolean,
    val bullishScore: Double,
    val bearishScore: Double,
    val evidenceList: List<StructureEvidence> = emptyList()
)

data class TechnicalIndicatorsReport(
    val rsi14: Double?,
    val macdLine: Double?,
    val macdSignal: Double?,
    val macdHistogram: Double?,
    val ema9: Double?,
    val ema20: Double?,
    val ema50: Double?,
    val ema200: Double?,
    val bollingerUpper: Double?,
    val bollingerMiddle: Double?,
    val bollingerLower: Double?,
    val atr14: Double?,
    val adx14: Double?,
    val bullishScore: Double,
    val bearishScore: Double
)

data class TimeframeBias(
    val timeframe: String,
    val direction: SignalDirection,
    val available: Boolean,
    val detail: String
)

data class MultiTimeframeReport(
    val tf15m: TimeframeBias,
    val tf5m: TimeframeBias,
    val tf1m: TimeframeBias,
    val tf30s: TimeframeBias,
    val tf30m: TimeframeBias = TimeframeBias("30M", SignalDirection.WAIT, false, "Unavailable"),
    val alignedBullishCount: Int,
    val alignedBearishCount: Int,
    val alignmentSummary: String = "Neutral",
    val hasConflict: Boolean = false,
    val reversalWarning: Boolean = false
)

data class RegimeReport(
    val primaryRegime: MarketRegimeType,
    val secondaryRegime: MarketRegimeType? = null,
    val isTradable: Boolean,
    val adxValue: Double?,
    val atrRatio: Double,
    val efficiencyRatio: Double,
    val reason: String
)

data class FeatureContribution(
    val featureName: String,
    val impactScore: Double, // positive = supports UP, negative = supports DOWN
    val humanLabel: String
)

data class ExplainabilityReport(
    val modelUsed: String,
    val modelVersion: String,
    val positiveEvidence: List<String>, // Supporting the chosen direction (or UP if WAIT)
    val negativeEvidence: List<String>, // Opposing the chosen direction (or DOWN if WAIT)
    val featureContributions: List<FeatureContribution>
)

data class MultiHorizonEstimate(
    val next2CandlesDirection: SignalDirection,
    val next2CandlesProb: Int,
    val next2CandlesValidated: Boolean,
    val next3CandlesDirection: SignalDirection,
    val next3CandlesProb: Int,
    val next3CandlesValidated: Boolean,
    val validationNote: String
)

data class ModelValidationMetrics(
    val modelName: String,
    val modelVersion: String,
    val sampleCount: Int,
    val oosAccuracy: Double,
    val brierScore: Double,
    val logLoss: Double,
    val expectedCalibrationError: Double,
    val precision: Double,
    val recall: Double,
    val f1Score: Double,
    val rocAuc: Double,
    val truePositives: Int,
    val falsePositives: Int,
    val trueNegatives: Int,
    val falseNegatives: Int,
    val reliabilityBins: List<Pair<Double, Double>>, // (predictedMeanProb, empiricalWinFreq)
    val confidenceInterval95: Pair<Double, Double>,
    val isPromoted: Boolean,
    val driftDetected: Boolean,
    val lastTrainedTimestampMs: Long,
    val note: String
)

data class NextCandleProbability(
    val upProbability: Int,
    val downProbability: Int,
    val neutralProbability: Int,
    val isValidated: Boolean,
    val validationNote: String,
    val modelUncertainty: Double = 0.5,
    val trendContinuationProb: Int = 50,
    val reversalPossibilityProb: Int = 25,
    val multiHorizon: MultiHorizonEstimate? = null
)

data class RiskValidationReport(
    val dataQualityOk: Boolean,
    val marketDirectionClear: Boolean,
    val entryLocationFavorable: Boolean,
    val structureConfirmed: Boolean,
    val candleConfirmed: Boolean,
    val liquidityConditionSafe: Boolean,
    val trendStrengthOk: Boolean,
    val lowReversalRisk: Boolean,
    val contradictoryEvidence: Boolean,
    val reasons: List<String>
)

data class FullTradingAnalysis(
    val id: String,
    val timestampMs: Long,
    val asset: String,
    val marketType: String,
    val timeframe: String,
    val currentPrice: Double?,
    val dataQuality: DataQualityLevel,
    val signalDirection: SignalDirection,
    val signalDecision: SignalDecision,
    val signalTier: SignalTier = when (signalDirection) {
        SignalDirection.UP -> SignalTier.UP
        SignalDirection.DOWN -> SignalTier.DOWN
        SignalDirection.WAIT -> SignalTier.WAIT
    },
    val directionalModeLabel: String = when (signalDirection) {
        SignalDirection.UP -> "LONG / BUY"
        SignalDirection.DOWN -> "SHORT / SELL"
        SignalDirection.WAIT -> "WAIT"
    },
    val modelName: String = "HD-Ensemble-V7",
    val modelVersion: String = "7.0.0",
    val isOtcMarket: Boolean = false,
    val otcLimitationNote: String? = null,
    val observationSeconds: Long,
    val bullishStrength: Int,
    val bearishStrength: Int,
    val signalQualityScore: Int = 0,
    val trendStrengthScore: Int = 0,
    val priceAction: PriceActionReport?,
    val smc: SmcReport?,
    val technicals: TechnicalIndicatorsReport?,
    val multiTimeframe: MultiTimeframeReport?,
    val regimeReport: RegimeReport? = null,
    val explainability: ExplainabilityReport? = null,
    val validationMetrics: ModelValidationMetrics? = null,
    val nextCandleProbability: NextCandleProbability,
    val riskValidation: RiskValidationReport,
    val visionResult: ChartVisionResult?,
    val summary: String,
    val bengaliExplanation: String,
    val screenshotPath: String?
)

data class LiveSessionState(
    val phase: ObservationPhase = ObservationPhase.IDLE,
    val completedStages: Set<AnalysisStage> = emptySet(),
    val currentStage: AnalysisStage? = null,
    val observationElapsedSeconds: Long = 0L,
    val observationTargetSeconds: Long = 120L,
    val isPanelExpanded: Boolean = false,
    val showNextCandlePanel: Boolean = false,
    val isExplainingAi: Boolean = false,
    val latestAnalysis: FullTradingAnalysis? = null,
    val latestError: String? = null,
    val screenSharingActive: Boolean = false,
    val overlayServiceRunning: Boolean = false,
    val signalStatus: SignalStatus = SignalStatus.WAIT,
    val nextCandleState: NextCandleAnalysisState? = null,
    val activeMarketCategory: MarketCategory = MarketCategory.REAL,
    val candleCountdownSeconds: Int = 60,
    val consecutiveLosses: Int = 0,
    val lossGuardActive: Boolean = false,
    val acSignal: AcTraderResult? = null,
    val pendingCall: PendingCall? = null,
    val setupNote: String? = null
)


// ==================== V8.1 UPGRADE MODELS ====================

enum class SignalStatus(val label: String) {
    WAIT("WAIT"),
    CONFIRMED_UP("CONFIRMED UP"),
    CONFIRMED_DOWN("CONFIRMED DOWN"),
    DATA_INVALID("DATA INVALID"),
    INSUFFICIENT_DATA("INSUFFICIENT DATA")
}

enum class PredictionType(val label: String) {
    PROVISIONAL("PROVISIONAL"),
    FINAL("FINAL")
}

enum class MarketCategory(val label: String) {
    REAL("REAL"),
    OTC("OTC")
}

data class AnalysisLayerResult(
    val layerNumber: Int,
    val layerName: String,
    val direction: SignalDirection,
    val score: Double,
    val available: Boolean,
    val detail: String
)

data class NextCandleAnalysisState(
    val asset: String = "--",
    val marketCategory: MarketCategory = MarketCategory.REAL,
    val timeframe: String = "1m",
    val targetCandleId: String = "",
    val targetCandleTimeMs: Long = 0L,
    val currentCandleOpenTimeMs: Long = 0L,
    val currentCandleStatus: String = "STANDBY",
    val secondsRemainingInCandle: Int = 60,
    val isCurrentCandleClosed: Boolean = false,
    val predictionType: PredictionType = PredictionType.PROVISIONAL,
    val upProbability: Int? = null,
    val downProbability: Int? = null,
    val neutralProbability: Int? = null,
    val signalStatus: SignalStatus = SignalStatus.WAIT,
    val dataQuality: DataQualityLevel = DataQualityLevel.NO_DATA,
    val confidenceScore: Double = 0.0,
    val predictionTimestampMs: Long = 0L,
    val layerResults: List<AnalysisLayerResult> = emptyList(),
    val confirmationReasons: List<String> = emptyList(),
    val lossPreventionTriggered: Boolean = false,
    val lossPreventionReason: String? = null,
    val provisionalUpProb: Int? = null,
    val provisionalDownProb: Int? = null,
    val finalComparisonNote: String? = null
)


// ==================== V9.5: AC TRADER LOGIC RESULT ====================
data class AcTraderResult(
    val direction: SignalDirection,   // UP / DOWN / WAIT (WAIT == AC "AVOID")
    val confidence: Int,
    val expiry: String,               // "1m" / "3m" / "5m" / "NONE"
    val riskLevel: String,            // LOW / MEDIUM / HIGH
    val reasons: List<String>,
    val upPct: Int,
    val downPct: Int,
    val setupTag: String = ""
)

// ==================== V10: 3-WAY CONSENSUS ====================
/** One engine's opinion (V8.1 / AC Trader / ML ensemble). upPct is neutral-free (0..100). */
data class ConsensusVote(
    val source: String,
    val direction: SignalDirection,
    val upPct: Int
)

/**
 * Single final answer used everywhere (gauge, Cont/Rev Risk, voice, overlay pill).
 * confirmed == at least 2 independent engines agree on the same side.
 */
data class ConsensusResult(
    val direction: SignalDirection,
    val confirmed: Boolean,
    val upPct: Int,
    val downPct: Int,
    val contPct: Int,
    val revPct: Int,
    val agree: Int,
    val total: Int,
    val votes: List<ConsensusVote>,
    val note: String
) {
    val callLabel: String
        get() = when (direction) {
            SignalDirection.UP -> "UP"
            SignalDirection.DOWN -> "DOWN"
            SignalDirection.WAIT -> "WAIT"
        }
}

/** A confirmed UP/DOWN call waiting for the user's WIN / LOSS tap. */
data class PendingCall(
    val direction: SignalDirection,
    val upPct: Int,
    val downPct: Int,
    val setupTag: String,
    val createdMs: Long,
    val asset: String
)
