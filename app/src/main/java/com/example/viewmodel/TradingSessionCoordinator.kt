package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.data.ai.HdAiAnalyzer
import com.example.data.local.AppDatabase
import com.example.data.network.FeedConnectionState
import com.example.data.network.LiveMarketRepository
import com.example.data.network.MarketFeedState
import com.example.data.preferences.SettingsRepository
import com.example.data.preferences.UserSettings
import com.example.data.repository.AnalysisHistoryRepository
import com.example.data.voice.BengaliVoiceAssistant
import com.example.data.preferences.TradeJournal
import com.example.domain.engine.AcTraderEngine
import com.example.domain.engine.ConsensusEngine
import com.example.domain.model.ConsensusResult
import com.example.domain.model.PendingCall
import com.example.domain.engine.NextCandleEngine
import com.example.ui.components.buildGaugeValues
import com.example.domain.engine.TechnicalAnalysisEngine
import com.example.domain.engine.VisualAnalysisEngine
import com.example.domain.model.Candle
import com.example.domain.vision.ScreenCandleExtractor
import com.example.domain.vision.ExtractedChart
import com.example.service.ScreenCaptureRequestActivity
import android.os.SystemClock
import com.example.domain.model.AnalysisStage
import com.example.domain.model.ChartVisionResult
import com.example.domain.model.DataQualityLevel
import com.example.domain.model.FullTradingAnalysis
import com.example.domain.model.LiveSessionState
import com.example.domain.model.NextCandleProbability
import com.example.domain.model.ObservationPhase
import com.example.domain.model.RiskValidationReport
import com.example.domain.model.SignalDecision
import com.example.domain.model.MarketCategory
import com.example.domain.model.PredictionType
import com.example.domain.model.SignalDirection
import com.example.domain.model.SignalStatus
import com.example.domain.vision.ChartVisionAnalyzer
import com.example.service.MediaProjectionController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Shared application-level coordinator connecting the UI, native floating overlay service,
 * MediaProjection screen capture, Live WebSocket market feed, Technical/SMC engine,
 * HD AI (Firebase AI Logic), Bengali Voice Assistant, and Room History persistence.
 */
class TradingSessionCoordinator private constructor(private val appContext: Context) {

    companion object {
        private const val TAG = "TradingCoordinator"

        @Volatile
        private var INSTANCE: TradingSessionCoordinator? = null

        fun getInstance(context: Context): TradingSessionCoordinator {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: TradingSessionCoordinator(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }
    }

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            kotlinx.coroutines.CoroutineExceptionHandler { _, t ->
                // Never let a background analysis error kill the whole app.
                Log.e(TAG, "Unhandled coroutine error", t)
            }
    )

    private val database = AppDatabase.getInstance(appContext)
    val historyRepository = AnalysisHistoryRepository(database.analysisDao())
    val settingsRepository = SettingsRepository(appContext)
    val marketRepository = LiveMarketRepository()
    val aiAnalyzer = HdAiAnalyzer()
    val voiceAssistant = BengaliVoiceAssistant(appContext)

    val userSettings: StateFlow<UserSettings> = settingsRepository.settingsFlow
        .stateIn(scope, SharingStarted.Eagerly, UserSettings())

    val marketFeed: StateFlow<MarketFeedState> = marketRepository.feedState

    private val _sessionState = MutableStateFlow(LiveSessionState())
    val sessionState: StateFlow<LiveSessionState> = _sessionState.asStateFlow()

    private val _latestCapturedBitmap = MutableStateFlow<Bitmap?>(null)
    val latestCapturedBitmap: StateFlow<Bitmap?> = _latestCapturedBitmap.asStateFlow()

    private val _aiStatusMessage = MutableStateFlow<String?>(null)
    val aiStatusMessage: StateFlow<String?> = _aiStatusMessage.asStateFlow()

    private val _captureHidden = MutableStateFlow(false)
    /** true for a split second while the floating UI hides itself so the screenshot is clean. */
    val captureHidden: StateFlow<Boolean> = _captureHidden.asStateFlow()

    @Volatile var autoScanAfterGrant: Boolean = false

    // Screen-read mode: candles come from the screenshot (works for OTC pairs with no public feed)
    private var screenMode = false
    private var screenCandles: List<Candle> = emptyList()
    private var screenAsset = "SCREEN CHART"
    private var screenTimeframe = "1m"
    private var screenAiNotes: String? = null
    private var screenAiBengali: String? = null

    private var scanJob: Job? = null
    private var observationJob: Job? = null

    init {
        TradeJournal.init(appContext)
        _sessionState.value = _sessionState.value.copy(consecutiveLosses = TradeJournal.lossStreak())
        // V9.5: entry-time voice alert 5s before the candle closes + expire stale calls
        scope.launch {
            var lastAlertCandle = -1L
            while (true) {
                kotlinx.coroutines.delay(1000)
                val pc = _sessionState.value.pendingCall ?: continue
                val nowMs = System.currentTimeMillis()
                if (nowMs - pc.createdMs > 5 * 60 * 1000L) {
                    _sessionState.value = _sessionState.value.copy(pendingCall = null)
                    continue
                }
                val nowSec = nowMs / 1000
                val remaining = 60 - (nowSec % 60)
                val candleId = nowSec / 60
                if (remaining == 5L && candleId != lastAlertCandle) {
                    lastAlertCandle = candleId
                    voiceAssistant.speakCountdown(if (pc.direction == com.example.domain.model.SignalDirection.UP) "UP" else "DOWN")
                }
            }
        }
        scope.launch {
            userSettings.collect { settings ->
                voiceAssistant.setEnabled(settings.autoVoiceEnabled)
                _sessionState.value = _sessionState.value.copy(
                    observationTargetSeconds = settings.observationTargetSeconds
                )
            }
        }
        scope.launch {
            MediaProjectionController.hasPermission.collect { granted ->
                _sessionState.value = _sessionState.value.copy(screenSharingActive = granted)
            }
        }
        scope.launch {
            MediaProjectionController.wasInterrupted.collect { interrupted ->
                if (interrupted && (_sessionState.value.phase == ObservationPhase.SCANNING ||
                        _sessionState.value.phase == ObservationPhase.OBSERVING_INITIAL)
                ) {
                    stopObservationLoop()
                    _sessionState.value = _sessionState.value.copy(
                        phase = ObservationPhase.INTERRUPTED,
                        latestError = "Screen sharing was interrupted. Analysis stopped."
                    )
                }
            }
        }
    }

    fun ensureMarketConnected() {
        val feed = marketFeed.value
        if (feed.connectionState == FeedConnectionState.DISCONNECTED) {
            val settings = userSettings.value
            scope.launch {
                marketRepository.connectAndLoad(
                    symbol = settings.activeSymbol,
                    timeframe = settings.activeTimeframe,
                    customWsUrl = settings.customWebSocketUrl
                )
            }
        }
    }

    fun reconnectMarket(symbol: String, timeframe: String, customWsUrl: String) {
        scope.launch {
            settingsRepository.updateSymbol(symbol)
            settingsRepository.updateTimeframe(timeframe)
            settingsRepository.updateCustomWebSocketUrl(customWsUrl)
            marketRepository.connectAndLoad(symbol, timeframe, customWsUrl)
        }
    }

    fun setOverlayRunning(running: Boolean) {
        _sessionState.value = _sessionState.value.copy(overlayServiceRunning = running)
    }

    fun expandPanel() {
        _sessionState.value = _sessionState.value.copy(isPanelExpanded = true)
    }

    fun minimizePanel() {
        _sessionState.value = _sessionState.value.copy(isPanelExpanded = false)
    }


    /**
     * V8.1 NEXT CANDLE 1-Minute Analysis (Provisional before close, Final after close).
     * Never mixes OTC & REAL data, validates freshness, and speaks natural Bengali voice alerts.
     */
    private var nextCandleBusy = false

    private class NextCalc(
        val result: com.example.domain.model.NextCandleAnalysisState,
        val ac: com.example.domain.model.AcTraderResult?,
        val note: String?,
        val pending: PendingCall?,
        val category: MarketCategory,
        val consensus: ConsensusResult?,
        val finalStatus: SignalStatus
    )

    fun triggerNextCandleAnalysis() {
        if (nextCandleBusy) return          // ignore taps while a calculation is running
        nextCandleBusy = true
        _sessionState.value = _sessionState.value.copy(
            isPanelExpanded = true,
            showNextCandlePanel = true
        )

        // Snapshot all inputs on the main thread
        val feed = marketFeed.value
        val activeCategory = if (screenMode || (feed.symbol.contains("OTC", ignoreCase = true))) {
            MarketCategory.OTC
        } else {
            _sessionState.value.activeMarketCategory
        }
        val candles1m = if (screenMode) screenCandles else feed.candles1m
        val candles5m = if (screenMode) emptyList() else feed.candles5m
        val candles15m = if (screenMode) emptyList() else feed.candles15m
        val assetName = if (screenMode) screenAsset else feed.symbol
        val isConnected = screenMode || feed.connectionState == FeedConnectionState.CONNECTED
        val tickMs = if (screenMode) System.currentTimeMillis() else feed.lastTickTimeMs
        val losses = _sessionState.value.consecutiveLosses
        val previous = _sessionState.value.nextCandleState

        voiceAssistant.speakNextCandleRunning()

        scope.launch {
            try {
                // Heavy engines run on a background thread so the overlay never freezes
                val calc = withContext(Dispatchers.Default) {
                    val rawResult = NextCandleEngine.analyzeNextCandle(
                        asset = assetName,
                        marketCategory = activeCategory,
                        timeframe = "1m",
                        candles1m = candles1m,
                        candles5m = candles5m,
                        candles15m = candles15m,
                        lastTickTimeMs = tickMs,
                        consecutiveLosses = losses,
                        previousProvisional = previous,
                        isConnected = isConnected
                    )

                    // V10: AC Trader logic is evaluated first, then V8.1 + AC + ML are combined by the
                    // 3-way consensus (any 2 agreeing sides = the call). No more contradicting numbers.
                    val acResult = AcTraderEngine.evaluate(
                        candles = candles1m,
                        isOtc = activeCategory == MarketCategory.OTC,
                        consecutiveLosses = losses
                    )
                    val baseState = _sessionState.value.copy(
                        signalStatus = rawResult.signalStatus,
                        nextCandleState = rawResult,
                        acSignal = acResult
                    )
                    val firstPass = ConsensusEngine.fromSession(baseState)

                    // Learn from the user's own results - block setup types that keep losing
                    val tag = acResult?.setupTag.orEmpty()
                    val (tTotal, tWins) = if (tag.isNotBlank()) TradeJournal.stats(tag) else (0 to 0)
                    val tRate = if (tTotal > 0) tWins * 100 / tTotal else -1
                    val blockedByLearning = firstPass?.confirmed == true && tTotal >= 8 && tRate < 45
                    val result = if (blockedByLearning) {
                        rawResult.copy(
                            signalStatus = SignalStatus.WAIT,
                            lossPreventionTriggered = true,
                            lossPreventionReason = "Your own results: this setup type wins only $tRate% ($tTotal trades) - skipped."
                        )
                    } else rawResult
                    val setupNote = when {
                        tag.isBlank() -> null
                        tTotal == 0 -> "Setup: $tag \u2022 new"
                        else -> "Setup: $tag \u2022 win $tRate% ($tTotal)" + if (blockedByLearning) " \u2022 SKIPPED" else ""
                    }
                    val consensus = ConsensusEngine.fromSession(baseState.copy(nextCandleState = result))
                    val finalStatus = when {
                        result.signalStatus == SignalStatus.DATA_INVALID ||
                            result.signalStatus == SignalStatus.INSUFFICIENT_DATA -> result.signalStatus
                        consensus != null && consensus.confirmed && consensus.direction == SignalDirection.UP -> SignalStatus.CONFIRMED_UP
                        consensus != null && consensus.confirmed && consensus.direction == SignalDirection.DOWN -> SignalStatus.CONFIRMED_DOWN
                        else -> SignalStatus.WAIT
                    }
                    val pending = if (consensus != null && consensus.confirmed) PendingCall(
                        direction = consensus.direction,
                        upPct = consensus.upPct,
                        downPct = consensus.downPct,
                        setupTag = tag.ifBlank { "MIXED" },
                        createdMs = System.currentTimeMillis(),
                        asset = assetName
                    ) else null
                    NextCalc(result, acResult, setupNote, pending, activeCategory, consensus, finalStatus)
                }

                val result = calc.result
                _sessionState.value = _sessionState.value.copy(
                    signalStatus = calc.finalStatus,
                    acSignal = calc.ac,
                    pendingCall = calc.pending ?: _sessionState.value.pendingCall,
                    setupNote = calc.note,
                    nextCandleState = result,
                    activeMarketCategory = calc.category,
                    candleCountdownSeconds = result.secondsRemainingInCandle,
                    lossGuardActive = result.lossPreventionTriggered
                )

                when (result.signalStatus) {
                    SignalStatus.DATA_INVALID, SignalStatus.INSUFFICIENT_DATA -> voiceAssistant.speakNoMarketData()
                    else -> {
                        val c = calc.consensus
                        if (c != null) {
                            voiceAssistant.speakConsensus(
                                direction = c.callLabel,
                                upPct = c.upPct,
                                downPct = c.downPct,
                                agree = c.agree,
                                total = c.total,
                                confirmed = c.confirmed,
                                expiry = calc.ac?.expiry,
                                careful = calc.ac?.riskLevel == "HIGH"
                            )
                        } else {
                            voiceAssistant.speakNoSetup()
                        }
                    }
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Next candle analysis failed", t)
            } finally {
                nextCandleBusy = false
            }
        }
    }

    /** V9.5: user taps WIN / LOSS on the overlay -> loss streak + setup statistics. */
    fun recordResult(won: Boolean) {
        val pc = _sessionState.value.pendingCall ?: return
        TradeJournal.record(pc.setupTag, won)
        val streak = TradeJournal.lossStreak()
        _sessionState.value = _sessionState.value.copy(pendingCall = null, consecutiveLosses = streak)
        voiceAssistant.speakResult(won, streak)
    }

    private fun computeAcView(feedCandles1m: List<Candle>): com.example.domain.model.AcTraderResult? {
        val src = if (screenMode) screenCandles else feedCandles1m
        val otc = screenMode || marketFeed.value.symbol.contains("OTC", ignoreCase = true)
        return AcTraderEngine.evaluate(src, otc, _sessionState.value.consecutiveLosses)
    }

    fun setMarketCategory(category: MarketCategory) {
        _sessionState.value = _sessionState.value.copy(activeMarketCategory = category)
    }

    fun toggleNextCandlePanel() {
        _sessionState.value = _sessionState.value.copy(
            showNextCandlePanel = !_sessionState.value.showNextCandlePanel
        )
    }

    fun closeSession() {
        scanJob?.cancel()
        stopObservationLoop()
        voiceAssistant.stop()
        _sessionState.value = _sessionState.value.copy(
            phase = ObservationPhase.IDLE,
            isPanelExpanded = false,
            completedStages = emptySet(),
            currentStage = null,
            observationElapsedSeconds = 0L,
            showNextCandlePanel = false,
            latestError = null
        )
    }

    /** Called by the overlay service once the mediaProjection foreground service is up. */
    fun onProjectionInitResult(ok: Boolean, error: String?) {
        if (ok) {
            if (autoScanAfterGrant) {
                autoScanAfterGrant = false
                scope.launch {
                    delay(700L) // let the permission dialog finish closing
                    startScanSession(requireExternalScreenCapture = true)
                }
            } else {
                _sessionState.value = _sessionState.value.copy(
                    phase = ObservationPhase.IDLE,
                    latestError = null
                )
            }
        } else {
            _sessionState.value = _sessionState.value.copy(
                phase = ObservationPhase.ERROR,
                isPanelExpanded = true,
                latestError = "Screen capture could not start: ${error ?: "unknown"}"
            )
        }
    }

    fun onScreenPermissionDenied() {
        _sessionState.value = _sessionState.value.copy(
            phase = ObservationPhase.SCREEN_ACCESS_REQUIRED,
            isPanelExpanded = true,
            latestError = "Screen capture permission was denied."
        )
    }

    /** Hides the floating UI, waits for a fresh frame, grabs it, then shows the UI again. */
    private suspend fun captureCleanFrame(): Bitmap? {
        _captureHidden.value = true
        val hideStart = SystemClock.elapsedRealtime()
        delay(280L)
        val bmp = try {
            MediaProjectionController.captureFrameBitmap(notBeforeMs = hideStart + 150L)
        } finally {
            _captureHidden.value = false
        }
        return bmp
    }

    private suspend fun readScreen(bitmap: Bitmap): Pair<ExtractedChart, ChartVisionResult> =
        withContext(Dispatchers.Default) {
            val chart = ScreenCandleExtractor.extract(bitmap)
            val vision = ChartVisionAnalyzer.summarize(bitmap.width, bitmap.height, chart)
            chart to vision
        }

    /**
     * Starts a genuine 15-stage screen & market scan.
     * @param requireExternalScreenCapture true when triggered from system overlay or screen scan flow
     * where Android MediaProjection is required to inspect external apps; false when analyzing
     * the live connected market chart workspace directly (still uses MediaProjection if granted!).
     */
    fun startScanSession(requireExternalScreenCapture: Boolean = false) {
        scanJob?.cancel()
        stopObservationLoop()

        val hasMediaProjection = MediaProjectionController.hasPermission.value
        if (requireExternalScreenCapture && !hasMediaProjection) {
            _sessionState.value = _sessionState.value.copy(
                phase = ObservationPhase.SCREEN_ACCESS_REQUIRED,
                isPanelExpanded = true,
                completedStages = emptySet(),
                currentStage = null,
                latestError = "SCREEN ACCESS REQUIRED. Please grant MediaProjection screen sharing in Permissions."
            )
            // Ask for the permission right away (works from the floating HD logo too)
            autoScanAfterGrant = true
            ScreenCaptureRequestActivity.launch(appContext, autoScan = true)
            return
        }

        scanJob = scope.launch {
            val settings = userSettings.value
            val baseObs = if (!requireExternalScreenCapture && settings.continuousObservationMode) settings.observationTargetSeconds else 0L
            var targetObs = baseObs

            _sessionState.value = _sessionState.value.copy(
                phase = ObservationPhase.SCANNING,
                isPanelExpanded = true,
                completedStages = emptySet(),
                currentStage = AnalysisStage.SCREEN_CAPTURE,
                observationElapsedSeconds = 0L,
                observationTargetSeconds = targetObs,
                latestError = null
            )

            voiceAssistant.speakScanStarted()

            val completed = linkedSetOf<AnalysisStage>()
            fun markStageDone(stage: AnalysisStage, next: AnalysisStage?) {
                completed.add(stage)
                _sessionState.value = _sessionState.value.copy(
                    completedStages = completed.toSet(),
                    currentStage = next
                )
            }

            // Stage 1: Screen Capture (real MediaProjection, floating UI hidden so it is not in the picture)
            var capturedBitmap: Bitmap? = null
            screenMode = false
            if (MediaProjectionController.hasPermission.value) {
                MediaProjectionController.initializeProjection(appContext)
                capturedBitmap = if (requireExternalScreenCapture) captureCleanFrame()
                else MediaProjectionController.captureFrameBitmap()
                if (capturedBitmap != null) {
                    _latestCapturedBitmap.value = capturedBitmap
                }
            }
            markStageDone(AnalysisStage.SCREEN_CAPTURE, AnalysisStage.CHART_DETECTION)

            // Ensure live WebSocket feed has a chance to connect if not yet loaded
            if (marketFeed.value.candles1m.isEmpty() &&
                marketFeed.value.connectionState != FeedConnectionState.CONNECTING
            ) {
                marketRepository.connectAndLoad(
                    symbol = settings.activeSymbol,
                    timeframe = settings.activeTimeframe,
                    customWsUrl = settings.customWebSocketUrl
                )
            }

            // Stage 2 & 3: Chart Detection & Candle Recognition (Computer Vision)
            var extracted: ExtractedChart? = null
            val visionResult: ChartVisionResult? = capturedBitmap?.let {
                val (chart, vision) = readScreen(it)
                extracted = chart
                vision
            }
            // Screen mode = we read real candles from the screenshot (external app / OTC pair).
            // The public BTC/crypto feed must NOT be mixed into that analysis.
            screenCandles = extracted?.candles ?: emptyList()
            // Even with too few candles we stay in screen mode (-> clear WAIT + 'zoom out'), never silently fall back to BTC data.
            screenMode = requireExternalScreenCapture && capturedBitmap != null
            markStageDone(AnalysisStage.CHART_DETECTION, AnalysisStage.CANDLE_RECOGNITION)
            markStageDone(AnalysisStage.CANDLE_RECOGNITION, AnalysisStage.ASSET_RECOGNITION)

            // Stage 4 & 5: Asset Recognition & Timeframe Detection
            var detectedAsset = marketFeed.value.symbol
            var detectedTimeframe = marketFeed.value.timeframe
            var aiVisualNotes: String? = null
            var aiBengaliNote: String? = null

            if (capturedBitmap != null && visionResult != null) {
                val aiRes = aiAnalyzer.inspectCapturedChart(capturedBitmap, visionResult)
                aiRes.onSuccess { info ->
                    if (info.detectedAsset.isNotBlank() && info.detectedAsset != "UNKNOWN") {
                        detectedAsset = info.detectedAsset
                    } else if (marketFeed.value.candles1m.isEmpty()) {
                        detectedAsset = "VISUAL CHART"
                    }
                    if (info.detectedTimeframe.isNotBlank() && info.detectedTimeframe != "UNKNOWN") {
                        detectedTimeframe = info.detectedTimeframe
                    }
                    aiVisualNotes = info.structureNotes
                    aiBengaliNote = info.bengaliExplanation
                }
            }
            if (screenMode) {
                screenAsset = if (detectedAsset.isNotBlank() && detectedAsset != marketFeed.value.symbol) detectedAsset else "SCREEN CHART"
                screenTimeframe = detectedTimeframe.takeIf { it.isNotBlank() && it != "UNKNOWN" } ?: "1m"
                screenAiNotes = aiVisualNotes
                screenAiBengali = aiBengaliNote
            }
            markStageDone(AnalysisStage.ASSET_RECOGNITION, AnalysisStage.TIMEFRAME_DETECTION)
            markStageDone(AnalysisStage.TIMEFRAME_DETECTION, AnalysisStage.PRICE_ACTION_ANALYSIS)

            val candles1m = if (screenMode) emptyList() else marketFeed.value.candles1m
            val candles5m = if (screenMode) emptyList() else marketFeed.value.candles5m
            val candles15m = if (screenMode) emptyList() else marketFeed.value.candles15m

            if (candles1m.isEmpty() && capturedBitmap == null) {
                _sessionState.value = _sessionState.value.copy(
                    phase = ObservationPhase.ERROR,
                    latestError = marketFeed.value.errorMessage
                        ?: "No live market OHLC feed or screen capture available. Connect API or grant screen access."
                )
                return@launch
            }

            // Stages 6..12: Real quantitative & visual evaluation
            if (candles1m.size >= 20) {
                withContext(Dispatchers.Default) { TechnicalAnalysisEngine.evaluatePriceAction(candles1m) }
            }
            markStageDone(AnalysisStage.PRICE_ACTION_ANALYSIS, AnalysisStage.MARKET_STRUCTURE_ANALYSIS)
            markStageDone(AnalysisStage.MARKET_STRUCTURE_ANALYSIS, AnalysisStage.LIQUIDITY_ANALYSIS)
            if (candles1m.size >= 20) {
                withContext(Dispatchers.Default) { TechnicalAnalysisEngine.evaluateSmc(candles1m) }
            }
            markStageDone(AnalysisStage.LIQUIDITY_ANALYSIS, AnalysisStage.SMC_ANALYSIS)
            markStageDone(AnalysisStage.SMC_ANALYSIS, AnalysisStage.TECHNICAL_INDICATOR_ANALYSIS)
            if (candles1m.size >= 20) {
                withContext(Dispatchers.Default) { TechnicalAnalysisEngine.evaluateTechnicalIndicators(candles1m) }
            }
            markStageDone(AnalysisStage.TECHNICAL_INDICATOR_ANALYSIS, AnalysisStage.TREND_REVERSAL_DETECTION)
            markStageDone(AnalysisStage.TREND_REVERSAL_DETECTION, AnalysisStage.MULTI_TIMEFRAME_ANALYSIS)
            markStageDone(AnalysisStage.MULTI_TIMEFRAME_ANALYSIS, AnalysisStage.NEXT_CANDLE_ESTIMATION)

            // Save screenshot thumbnail if enabled and captured
            val analysisId = UUID.randomUUID().toString()
            val screenshotPath = if (capturedBitmap != null && settings.saveCapturedScreenshots) {
                MediaProjectionController.saveScreenshotThumbnail(appContext, capturedBitmap, analysisId)
            } else null

            // Stages 13..15: Next Candle Estimation, Risk Validation, Final Decision
            val obsForAnalysis = targetObs
            val feedMarketType = marketFeed.value.marketType
            val screenAssetNow = screenAsset
            val screenTfNow = screenTimeframe
            val screenCandlesNow = screenCandles
            val screenAiNotesNow = screenAiNotes
            val screenAiBengaliNow = screenAiBengali
            val inScreenMode = screenMode
            // V10: the heavy ML/SMC maths runs on a background thread (this was the main cause of lag)
            var analysis: FullTradingAnalysis = withContext(Dispatchers.Default) {
                if (inScreenMode) {
                    VisualAnalysisEngine.buildAnalysis(
                        asset = screenAssetNow,
                        timeframe = screenTfNow,
                        candles = screenCandlesNow,
                        vision = visionResult,
                        screenshotPath = screenshotPath,
                        observationSeconds = 0L,
                        minObservationSeconds = 0L,
                        aiNotes = screenAiNotesNow,
                        aiBengali = screenAiBengaliNow
                    )
                } else {
                    TechnicalAnalysisEngine.analyzeCandles(
                        asset = detectedAsset,
                        marketType = if (candles1m.isNotEmpty()) feedMarketType else "SCREEN CAPTURE (VISUAL)",
                        timeframe = detectedTimeframe,
                        candles1m = candles1m,
                        candles5m = candles5m,
                        candles15m = candles15m,
                        observationSeconds = 0L,
                        minObservationRequiredSeconds = obsForAnalysis,
                        visionResult = visionResult,
                        screenshotPath = screenshotPath
                    )
                }
            }

            if (!screenMode && !aiVisualNotes.isNullOrBlank() && analysis.dataQuality != DataQualityLevel.VERIFIED_NUMERICAL_OHLC) {
                analysis = analysis.copy(
                    summary = "$aiVisualNotes (Visual Screenshot Analysis — not verified OHLC)",
                    bengaliExplanation = aiBengaliNote ?: analysis.bengaliExplanation
                )
            }

            if (screenMode && targetObs > 0L) targetObs = minOf(targetObs, 20L)
            markStageDone(AnalysisStage.NEXT_CANDLE_ESTIMATION, AnalysisStage.RISK_VALIDATION)
            markStageDone(AnalysisStage.RISK_VALIDATION, AnalysisStage.FINAL_DECISION)
            markStageDone(AnalysisStage.FINAL_DECISION, null)

            if (targetObs > 0L) {
                _sessionState.value = _sessionState.value.copy(
                    phase = ObservationPhase.OBSERVING_INITIAL,
                    latestAnalysis = analysis,
                    acSignal = computeAcView(candles1m)
                )
                voiceAssistant.speakObserving()
                startContinuousObservationLoop(
                    targetSeconds = targetObs,
                    initialScreenshotPath = screenshotPath
                )
            } else {
                _sessionState.value = _sessionState.value.copy(
                    phase = ObservationPhase.VALIDATED_SIGNAL,
                    latestAnalysis = analysis,
                    acSignal = computeAcView(candles1m)
                )
                historyRepository.saveAnalysis(analysis)
                if (analysis.bengaliExplanation.isNotBlank()) {
                    voiceAssistant.speak(analysis.bengaliExplanation)
                } else if (analysis.signalDecision == SignalDecision.WAIT) {
                    voiceAssistant.speakNoSetup()
                } else {
                    voiceAssistant.speakValidSetup()
                }
            }
        }
    }

    private fun startContinuousObservationLoop(
        targetSeconds: Long,
        initialScreenshotPath: String?
    ) {
        observationJob?.cancel()
        observationJob = scope.launch {
            var elapsed = 0L
            var lastTickSeen = marketFeed.value.lastTickTimeMs ?: 0L
            var savedFinal = false

            while (true) {
                delay(1000L)
                elapsed++

                if (MediaProjectionController.wasInterrupted.value) {
                    _sessionState.value = _sessionState.value.copy(
                        phase = ObservationPhase.INTERRUPTED,
                        latestError = "Screen sharing interrupted during live observation."
                    )
                    break
                }

                if (screenMode) {
                    val reached = elapsed >= targetSeconds
                    if (elapsed % 5L == 0L || reached) {
                        if (MediaProjectionController.hasPermission.value) {
                            val bmp = captureCleanFrame()
                            if (bmp != null) {
                                _latestCapturedBitmap.value = bmp
                                val (chart, vision) = readScreen(bmp)
                                if (chart.candles.count { it.isClosed } >= VisualAnalysisEngine.MIN_CANDLES) {
                                    screenCandles = chart.candles
                                }
                                val elapsedNow = elapsed
                                val assetNow = screenAsset
                                val tfNow = screenTimeframe
                                val candlesNow = screenCandles
                                val notesNow = screenAiNotes
                                val bengaliNow = screenAiBengali
                                val updated = withContext(Dispatchers.Default) {
                                    VisualAnalysisEngine.buildAnalysis(
                                        asset = assetNow,
                                        timeframe = tfNow,
                                        candles = candlesNow,
                                        vision = vision,
                                        screenshotPath = initialScreenshotPath,
                                        observationSeconds = elapsedNow,
                                        minObservationSeconds = targetSeconds,
                                        aiNotes = notesNow,
                                        aiBengali = bengaliNow
                                    )
                                }
                                _sessionState.value = _sessionState.value.copy(
                                    phase = if (reached) ObservationPhase.VALIDATED_SIGNAL else ObservationPhase.OBSERVING_INITIAL,
                                    observationElapsedSeconds = elapsed,
                                    latestAnalysis = updated
                                )
                                if (reached) {
                                    historyRepository.saveAnalysis(updated)
                                    if (updated.signalDecision == SignalDecision.WAIT) voiceAssistant.speakNoSetup()
                                    else voiceAssistant.speakValidSetup()
                                }
                            }
                        }
                    } else {
                        _sessionState.value = _sessionState.value.copy(observationElapsedSeconds = elapsed)
                    }
                    if (reached) break
                    continue
                }

                val feed = marketFeed.value
                val newTick = (feed.lastTickTimeMs ?: 0L) > lastTickSeen
                val reachedTarget = elapsed == targetSeconds
                val periodicReeval = elapsed % 15L == 0L

                // V10: re-evaluate at most every 3 seconds on new ticks (was every tick = lag)
                if ((newTick && elapsed % 3L == 0L) || reachedTarget || periodicReeval) {
                    lastTickSeen = feed.lastTickTimeMs ?: lastTickSeen

                    var latestBitmap = _latestCapturedBitmap.value
                    var latestVision = _sessionState.value.latestAnalysis?.visionResult
                    if (MediaProjectionController.hasPermission.value && periodicReeval) {
                        MediaProjectionController.captureFrameBitmap()?.let { bmp ->
                            latestBitmap = bmp
                            _latestCapturedBitmap.value = bmp
                            latestVision = ChartVisionAnalyzer.analyzeBitmap(bmp)
                        }
                    }

                    val assetNow = _sessionState.value.latestAnalysis?.asset ?: feed.symbol
                    val tfNow = _sessionState.value.latestAnalysis?.timeframe ?: feed.timeframe
                    val elapsedNow = elapsed
                    val visionNow = latestVision
                    val updated = withContext(Dispatchers.Default) {
                        TechnicalAnalysisEngine.analyzeCandles(
                            asset = assetNow,
                            marketType = if (feed.candles1m.isNotEmpty()) feed.marketType else "SCREEN CAPTURE (VISUAL)",
                            timeframe = tfNow,
                            candles1m = feed.candles1m,
                            candles5m = feed.candles5m,
                            candles15m = feed.candles15m,
                            observationSeconds = elapsedNow,
                            minObservationRequiredSeconds = targetSeconds,
                            visionResult = visionNow,
                            screenshotPath = initialScreenshotPath
                        )
                    }

                    val nextPhase = when {
                        elapsed >= targetSeconds && updated.signalDecision != SignalDecision.WAIT ->
                            ObservationPhase.VALIDATED_SIGNAL
                        elapsed >= 300L ->
                            ObservationPhase.VALIDATED_SIGNAL
                        else -> ObservationPhase.OBSERVING_INITIAL
                    }

                    _sessionState.value = _sessionState.value.copy(
                        phase = nextPhase,
                        observationElapsedSeconds = elapsed,
                        latestAnalysis = updated
                    )

                    if (reachedTarget) {
                        if (updated.signalDecision == SignalDecision.WAIT) {
                            voiceAssistant.speakWaiting()
                        } else {
                            voiceAssistant.speakValidSetup()
                            if (!savedFinal) {
                                historyRepository.saveAnalysis(updated)
                                savedFinal = true
                            }
                        }
                    } else if (nextPhase == ObservationPhase.VALIDATED_SIGNAL && !savedFinal) {
                        historyRepository.saveAnalysis(updated)
                        savedFinal = true
                        if (updated.signalDecision == SignalDecision.WAIT) {
                            voiceAssistant.speakNoSetup()
                        } else {
                            voiceAssistant.speakValidSetup()
                        }
                    }
                } else {
                    _sessionState.value = _sessionState.value.copy(
                        observationElapsedSeconds = elapsed
                    )
                }
            }
        }
    }

    private fun stopObservationLoop() {
        observationJob?.cancel()
        observationJob = null
    }

    fun explainCurrentAnalysisInBengali() {
        val current = _sessionState.value.latestAnalysis ?: return
        if (_sessionState.value.isExplainingAi) return

        scope.launch {
            _sessionState.value = _sessionState.value.copy(isExplainingAi = true)
            _aiStatusMessage.value = null
            val res = aiAnalyzer.generateBengaliExplanation(current)
            res.onSuccess { bnText ->
                val updated = current.copy(bengaliExplanation = bnText)
                _sessionState.value = _sessionState.value.copy(
                    isExplainingAi = false,
                    latestAnalysis = updated
                )
                voiceAssistant.speak(bnText, forceSpeak = true)
            }.onFailure { err ->
                Log.e(TAG, "Explain in Bengali failed", err)
                _sessionState.value = _sessionState.value.copy(isExplainingAi = false)
                _aiStatusMessage.value = err.localizedMessage ?: "HD AI explanation failed."
                // Still speak the grounded local Bengali summary if cloud AI failed
                voiceAssistant.speak(current.bengaliExplanation, forceSpeak = true)
            }
        }
    }

    fun updateHistoryOutcome(id: String, outcome: String, item: com.example.data.local.AnalysisEntity? = null) {
        scope.launch {
            historyRepository.markOutcome(id, outcome, item)
        }
    }
}
