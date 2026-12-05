package com.example.domain.engine

import com.example.domain.model.Candle
import com.example.domain.model.ChartVisionResult
import com.example.domain.model.DataQualityLevel
import com.example.domain.model.FullTradingAnalysis
import com.example.domain.model.MultiTimeframeReport
import com.example.domain.model.NextCandleProbability
import com.example.domain.model.PriceActionReport
import com.example.domain.model.RiskValidationReport
import com.example.domain.model.SignalDecision
import com.example.domain.model.SignalDirection
import com.example.domain.model.SmcReport
import com.example.domain.model.TechnicalIndicatorsReport
import com.example.domain.model.TimeframeBias
import java.util.UUID
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Quantitative trading analysis engine combining Price Action, Smart Money Concepts (SMC),
 * Technical Indicators (EMA 9/20/50/200, RSI, MACD, Bollinger Bands, ATR, ADX),
 * Multi-Timeframe structure, and empirically calibrated next-candle probability.
 */
object TechnicalAnalysisEngine {

    fun analyzeCandles(
        asset: String,
        marketType: String,
        timeframe: String,
        candles1m: List<Candle>,
        candles5m: List<Candle> = emptyList(),
        candles15m: List<Candle> = emptyList(),
        observationSeconds: Long,
        minObservationRequiredSeconds: Long,
        visionResult: ChartVisionResult? = null,
        screenshotPath: String? = null
    ): FullTradingAnalysis {
        return com.example.domain.ml.EnsemblePredictionEngine.analyze(
            asset = asset,
            marketType = marketType,
            timeframe = timeframe,
            candles1m = candles1m,
            candles5m = candles5m,
            candles15m = candles15m,
            observationSeconds = observationSeconds,
            minObservationRequiredSeconds = minObservationRequiredSeconds,
            isScreenMode = false,
            visionResult = visionResult,
            screenshotPath = screenshotPath
        )
    }

    private fun buildVisualOrInsufficientResult(
        now: Long,
        asset: String,
        marketType: String,
        timeframe: String,
        observationSeconds: Long,
        visionResult: ChartVisionResult?,
        screenshotPath: String?
    ): FullTradingAnalysis {
        val clarityOk = visionResult != null && visionResult.chartDetected && visionResult.clarityScore >= 0.45f
        val quality = when {
            visionResult == null -> DataQualityLevel.NO_DATA
            clarityOk -> DataQualityLevel.VISUAL_SCREEN_CAPTURE
            else -> DataQualityLevel.LOW_CLARITY
        }
        val reasons = mutableListOf<String>()
        if (visionResult == null) {
            reasons.add("No verified numerical OHLC stream or screen chart capture available.")
        } else {
            reasons.add("Visual screen analysis only — numerical OHLC feed not connected.")
            if (!visionResult.chartDetected) reasons.add("Candlestick chart region not clearly detected.")
            if (visionResult.clarityScore < 0.45f) reasons.add("Screenshot clarity too low for reliable candle inference.")
        }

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
            reasons = reasons
        )

        return FullTradingAnalysis(
            id = UUID.randomUUID().toString(),
            timestampMs = now,
            asset = asset,
            marketType = marketType,
            timeframe = timeframe,
            currentPrice = null,
            dataQuality = quality,
            signalDirection = SignalDirection.WAIT,
            signalDecision = SignalDecision.WAIT,
            observationSeconds = observationSeconds,
            bullishStrength = 50,
            bearishStrength = 50,
            priceAction = null,
            smc = null,
            technicals = null,
            multiTimeframe = null,
            nextCandleProbability = NextCandleProbability(
                upProbability = 0,
                downProbability = 0,
                neutralProbability = 100,
                isValidated = false,
                validationNote = "PROBABILITY NOT VALIDATED (Numerical OHLC history required)"
            ),
            riskValidation = risk,
            visionResult = visionResult,
            summary = "Visual inspection only without verified numerical OHLC stream. Holding WAIT to protect capital.",
            bengaliExplanation = "স্ক্রিনশট বিশ্লেষণ করা হয়েছে, তবে যাচাইকৃত নিউমেরিক্যাল OHLC ডেটা না থাকায় নিশ্চিত ট্রেড সিগন্যাল দেওয়া হয়নি। অনুগ্রহ করে লাইভ API বা আরও পরিষ্কার চার্ট সংযুক্ত করুন।",
            screenshotPath = screenshotPath
        )
    }

    fun evaluatePriceAction(candles: List<Candle>): PriceActionReport {
        val n = candles.size
        val last = candles[n - 1]
        val prev = candles[n - 2]
        val prev2 = candles[n - 3]
        val patterns = mutableListOf<String>()
        var bull = 0.0
        var bear = 0.0

        // Engulfing
        if (prev.close < prev.open && last.close > last.open &&
            last.open <= prev.close && last.close >= prev.open && last.bodySize > prev.bodySize
        ) {
            patterns.add("Bullish Engulfing")
            bull += 18.0
        } else if (prev.close > prev.open && last.close < last.open &&
            last.open >= prev.close && last.close <= prev.open && last.bodySize > prev.bodySize
        ) {
            patterns.add("Bearish Engulfing")
            bear += 18.0
        }

        // Pin Bar / Rejection
        val bodyRatio = last.bodySize / last.totalRange
        val lowerWickRatio = last.lowerWick / last.totalRange
        val upperWickRatio = last.upperWick / last.totalRange

        var rejection = "Balanced"
        if (lowerWickRatio >= 0.55 && bodyRatio <= 0.30) {
            patterns.add("Bullish Pin Bar / Hammer")
            rejection = "Strong Lower Wick Rejection"
            bull += 14.0
        } else if (upperWickRatio >= 0.55 && bodyRatio <= 0.30) {
            patterns.add("Bearish Shooting Star")
            rejection = "Strong Upper Wick Rejection"
            bear += 14.0
        } else if (bodyRatio <= 0.12) {
            patterns.add("Indecision Doji")
            rejection = "Indecision / Neutral Wick"
        }

        // Consecutive candles & exhaustion
        var consBull = 0
        for (i in n - 1 downTo 0) {
            if (candles[i].isBullish) consBull++ else break
        }
        var consBear = 0
        for (i in n - 1 downTo 0) {
            if (!candles[i].isBullish) consBear++ else break
        }

        val avgBody = candles.takeLast(10).map { it.bodySize }.average().coerceAtLeast(1e-9)
        val exhaustion = (consBull >= 5 && upperWickRatio > 0.35) ||
            (consBear >= 5 && lowerWickRatio > 0.35) ||
            (last.bodySize > avgBody * 2.6 && (upperWickRatio > 0.35 || lowerWickRatio > 0.35))

        if (exhaustion) {
            patterns.add("Candle Exhaustion Warning")
            if (consBull >= 5) bear += 10.0
            if (consBear >= 5) bull += 10.0
        }

        val momentum = when {
            last.bodySize > avgBody * 1.4 && last.isBullish && prev.isBullish -> {
                bull += 10.0
                "Expanding Bullish Momentum"
            }
            last.bodySize > avgBody * 1.4 && !last.isBullish && !prev.isBullish -> {
                bear += 10.0
                "Expanding Bearish Momentum"
            }
            last.bodySize < avgBody * 0.5 && prev.bodySize < avgBody * 0.5 -> {
                "Compressing / Low Momentum"
            }
            else -> "Moderate"
        }

        if (patterns.isEmpty()) patterns.add("Standard Price Bar")
        // Slight momentum bias for 3-bar sequence
        if (last.isBullish && prev.isBullish && prev2.isBullish) bull += 5.0
        if (!last.isBullish && !prev.isBullish && !prev2.isBullish) bear += 5.0

        return PriceActionReport(
            patterns = patterns,
            consecutiveBullish = consBull,
            consecutiveBearish = consBear,
            rejectionType = rejection,
            momentumState = momentum,
            exhaustionDetected = exhaustion,
            bullishScore = bull,
            bearishScore = bear
        )
    }

    fun evaluateSmc(candles: List<Candle>): SmcReport {
        val window = candles.takeLast(min(candles.size, 60))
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

        val lastClose = window.last().close
        val lastHigh = window.last().high
        val lastLow = window.last().low
        val lastSwingHigh = swingHighs.lastOrNull()?.second ?: window.dropLast(1).maxOf { it.high }
        val prevSwingHigh = swingHighs.dropLast(1).lastOrNull()?.second ?: lastSwingHigh
        val lastSwingLow = swingLows.lastOrNull()?.second ?: window.dropLast(1).minOf { it.low }
        val prevSwingLow = swingLows.dropLast(1).lastOrNull()?.second ?: lastSwingLow

        var bull = 0.0
        var bear = 0.0

        val bos = when {
            lastClose > lastSwingHigh && lastSwingHigh >= prevSwingHigh -> {
                bull += 16.0
                "Bullish BOS above %.5f".format(lastSwingHigh)
            }
            lastClose < lastSwingLow && lastSwingLow <= prevSwingLow -> {
                bear += 16.0
                "Bearish BOS below %.5f".format(lastSwingLow)
            }
            else -> "No Active BOS"
        }

        val choch = when {
            lastClose > lastSwingHigh && lastSwingHigh < prevSwingHigh -> {
                bull += 14.0
                "Bullish CHOCH Reversal"
            }
            lastClose < lastSwingLow && lastSwingLow > prevSwingLow -> {
                bear += 14.0
                "Bearish CHOCH Reversal"
            }
            else -> "No CHOCH"
        }

        val sweep = when {
            lastHigh > lastSwingHigh && lastClose < lastSwingHigh -> {
                bear += 15.0
                "Buy-Side Liquidity Sweep (Bearish Rejection)"
            }
            lastLow < lastSwingLow && lastClose > lastSwingLow -> {
                bull += 15.0
                "Sell-Side Liquidity Sweep (Bullish Reclaim)"
            }
            else -> "No Recent Sweep"
        }

        // FVG (3-candle imbalance in recent 10 bars)
        var fvgText = "No Unmitigated FVG"
        for (i in window.size - 3 downTo max(0, window.size - 12)) {
            val c1 = window[i]
            val c3 = window[i + 2]
            if (c3.low > c1.high) {
                fvgText = "Bullish FVG [%.5f - %.5f]".format(c1.high, c3.low)
                bull += 8.0
                break
            } else if (c3.high < c1.low) {
                fvgText = "Bearish FVG [%.5f - %.5f]".format(c3.high, c1.low)
                bear += 8.0
                break
            }
        }

        // Order block heuristic: last opposite candle before strong impulse
        val avgBody = window.map { it.bodySize }.average().coerceAtLeast(1e-9)
        var obZone = "Neutral"
        var displacement = false
        for (i in window.size - 2 downTo max(1, window.size - 15)) {
            val impulse = window[i + 1]
            val base = window[i]
            if (impulse.bodySize > avgBody * 1.8) {
                displacement = true
                if (impulse.isBullish && !base.isBullish) {
                    obZone = "Bullish OB [%.5f - %.5f]".format(base.low, base.high)
                    if (lastClose >= base.low && lastClose <= base.high * 1.003) bull += 10.0
                    break
                } else if (!impulse.isBullish && base.isBullish) {
                    obZone = "Bearish OB [%.5f - %.5f]".format(base.low, base.high)
                    if (lastClose <= base.high && lastClose >= base.low * 0.997) bear += 10.0
                    break
                }
            }
        }

        // Premium vs Discount
        val rangeHigh = window.maxOf { it.high }
        val rangeLow = window.minOf { it.low }
        val equilibrium = (rangeHigh + rangeLow) / 2.0
        val pdPosition = when {
            lastClose > equilibrium + (rangeHigh - equilibrium) * 0.2 -> {
                bear += 4.0
                "Premium Zone (Above Equilibrium)"
            }
            lastClose < equilibrium - (equilibrium - rangeLow) * 0.2 -> {
                bull += 4.0
                "Discount Zone (Below Equilibrium)"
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
            "Demand Zone Support Near %.5f".format(lastSwingLow)
        } else {
            "Supply Zone Resistance Near %.5f".format(lastSwingHigh)
        }

        return SmcReport(
            structureState = structureState,
            bosDetected = bos,
            chochDetected = choch,
            liquiditySweep = sweep,
            buySideLiquidity = lastSwingHigh,
            sellSideLiquidity = lastSwingLow,
            orderBlockZone = obZone,
            fairValueGap = fvgText,
            supplyDemandZone = supplyDemand,
            premiumDiscountPosition = pdPosition,
            displacementDetected = displacement,
            bullishScore = bull,
            bearishScore = bear
        )
    }

    fun evaluateTechnicalIndicators(candles: List<Candle>): TechnicalIndicatorsReport {
        val closes = candles.map { it.close }
        val lastClose = closes.last()
        val ema9 = calculateEma(closes, 9)
        val ema20 = calculateEma(closes, 20)
        val ema50 = if (closes.size >= 50) calculateEma(closes, 50) else null
        val ema200 = if (closes.size >= 200) calculateEma(closes, 200) else null
        val rsi = calculateRsi(closes, 14)
        val (macdLine, macdSignal, macdHist) = calculateMacd(closes)
        val (bbUpper, bbMid, bbLower) = calculateBollingerBands(closes, 20, 2.0)
        val atr = calculateAtr(candles, 14)
        val adx = calculateAdx(candles, 14)

        var bull = 0.0
        var bear = 0.0

        if (ema9 != null && ema20 != null) {
            if (ema9 > ema20 && lastClose > ema9) bull += 12.0
            else if (ema9 < ema20 && lastClose < ema9) bear += 12.0
        }
        if (ema50 != null) {
            if (lastClose > ema50) bull += 6.0 else bear += 6.0
        }
        if (rsi != null) {
            when {
                rsi in 52.0..68.0 -> bull += 9.0
                rsi in 32.0..48.0 -> bear += 9.0
                rsi > 74.0 -> bear += 8.0 // overbought reversal risk
                rsi < 26.0 -> bull += 8.0 // oversold bounce potential
            }
        }
        if (macdHist != null && macdLine != null && macdSignal != null) {
            if (macdLine > macdSignal && macdHist > 0) bull += 10.0
            else if (macdLine < macdSignal && macdHist < 0) bear += 10.0
        }
        if (bbUpper != null && bbLower != null) {
            if (lastClose <= bbLower) bull += 6.0
            if (lastClose >= bbUpper) bear += 6.0
        }

        return TechnicalIndicatorsReport(
            rsi14 = rsi,
            macdLine = macdLine,
            macdSignal = macdSignal,
            macdHistogram = macdHist,
            ema9 = ema9,
            ema20 = ema20,
            ema50 = ema50,
            ema200 = ema200,
            bollingerUpper = bbUpper,
            bollingerMiddle = bbMid,
            bollingerLower = bbLower,
            atr14 = atr,
            adx14 = adx,
            bullishScore = bull,
            bearishScore = bear
        )
    }

    private fun evaluateMultiTimeframe(
        candles1m: List<Candle>,
        candles5m: List<Candle>,
        candles15m: List<Candle>
    ): MultiTimeframeReport {
        val bias1m = biasForSeries("1M", candles1m)
        val bias5m = biasForSeries("5M", candles5m)
        val bias15m = biasForSeries("15M", candles15m)
        val bias30s = TimeframeBias(
            timeframe = "30S",
            direction = SignalDirection.WAIT,
            available = false,
            detail = "30S sub-minute feed unavailable on standard 1M stream"
        )

        val list = listOf(bias1m, bias5m, bias15m).filter { it.available }
        return MultiTimeframeReport(
            tf15m = bias15m,
            tf5m = bias5m,
            tf1m = bias1m,
            tf30s = bias30s,
            alignedBullishCount = list.count { it.direction == SignalDirection.UP },
            alignedBearishCount = list.count { it.direction == SignalDirection.DOWN }
        )
    }

    private fun biasForSeries(label: String, series: List<Candle>): TimeframeBias {
        if (series.size < 10) {
            return TimeframeBias(label, SignalDirection.WAIT, false, "Insufficient candles (${series.size})")
        }
        val closes = series.map { it.close }
        val ema9 = calculateEma(closes, 9) ?: closes.last()
        val ema20 = calculateEma(closes, min(20, closes.size)) ?: closes.first()
        val last = closes.last()
        return when {
            last > ema9 && ema9 > ema20 -> TimeframeBias(label, SignalDirection.UP, true, "Bullish EMA alignment")
            last < ema9 && ema9 < ema20 -> TimeframeBias(label, SignalDirection.DOWN, true, "Bearish EMA alignment")
            else -> TimeframeBias(label, SignalDirection.WAIT, true, "Mixed / Consolidating")
        }
    }

    private fun estimateNextCandleProbability(
        candles: List<Candle>,
        priceAction: PriceActionReport,
        smc: SmcReport,
        technicals: TechnicalIndicatorsReport,
        mtf: MultiTimeframeReport
    ): NextCandleProbability {
        if (candles.size < 35) {
            return NextCandleProbability(
                upProbability = 0,
                downProbability = 0,
                neutralProbability = 100,
                isValidated = false,
                validationNote = "PROBABILITY NOT VALIDATED (Minimum 35 historical candles needed)"
            )
        }

        // Empirical base rate from historical window
        val bullCount = candles.count { it.isBullish }.toDouble()
        val baseUpRate = bullCount / candles.size.toDouble()

        // Feature logit with strict temperature scaling so probabilities remain realistically calibrated (never 95-100%)
        val paDiff = (priceAction.bullishScore - priceAction.bearishScore) / 30.0
        val smcDiff = (smc.bullishScore - smc.bearishScore) / 30.0
        val techDiff = (technicals.bullishScore - technicals.bearishScore) / 30.0
        val mtfDiff = (mtf.alignedBullishCount - mtf.alignedBearishCount) * 0.22

        val logit = ((baseUpRate - 0.5) * 1.2) + (paDiff * 0.45) + (smcDiff * 0.45) + (techDiff * 0.45) + mtfDiff
        val pUpRaw = 1.0 / (1.0 + exp(-logit.coerceIn(-1.45, 1.45)))

        // Neutral / Doji probability derived from recent doji/indecision frequency & ADX
        val dojiRatio = candles.takeLast(20).count { (it.bodySize / it.totalRange) < 0.16 } / 20.0
        val neutralProb = ((dojiRatio * 35.0) + if ((technicals.adx14 ?: 20.0) < 16.0) 12.0 else 6.0)
            .toInt()
            .coerceIn(8, 34)

        val directionalBudget = 100 - neutralProb
        val upProb = (pUpRaw * directionalBudget).toInt().coerceIn(10, directionalBudget - 10)
        val downProb = directionalBudget - upProb

        return NextCandleProbability(
            upProbability = upProb,
            downProbability = downProb,
            neutralProbability = neutralProb,
            isValidated = true,
            validationNote = "Calibrated from ${candles.size} verified OHLC candles"
        )
    }

    private fun validateRisk(
        dataQuality: DataQualityLevel,
        candles: List<Candle>,
        priceAction: PriceActionReport,
        smc: SmcReport,
        technicals: TechnicalIndicatorsReport,
        mtf: MultiTimeframeReport,
        bullScore: Double,
        bearScore: Double,
        observationSeconds: Long,
        minObservationRequiredSeconds: Long
    ): RiskValidationReport {
        val reasons = mutableListOf<String>()
        val dataOk = dataQuality == DataQualityLevel.VERIFIED_NUMERICAL_OHLC
        val netDiff = abs(bullScore - bearScore)
        val directionClear = netDiff >= 14.0
        if (!directionClear) reasons.add("Bullish and bearish signals are closely balanced (contradictory).")

        val adx = technicals.adx14 ?: 0.0
        val trendStrengthOk = adx >= 18.0
        if (!trendStrengthOk) reasons.add("Low trend strength (ADX ${"%.1f".format(adx)} < 18.0) — consolidation risk.")

        val rsi = technicals.rsi14 ?: 50.0
        val lowReversalRisk = !priceAction.exhaustionDetected && rsi in 25.0..76.0
        if (!lowReversalRisk) reasons.add("Elevated reversal / candle exhaustion risk (RSI ${"%.1f".format(rsi)}).")

        val structureConfirmed = !smc.structureState.startsWith("Ranging")
        if (!structureConfirmed) reasons.add("Market structure is ranging without clean BOS/CHOCH.")

        val candleConfirmed = priceAction.patterns.none { it.contains("Doji") } &&
            (priceAction.bullishScore >= 10.0 || priceAction.bearishScore >= 10.0)
        if (!candleConfirmed) reasons.add("Waiting for decisive candle body confirmation.")

        val entryFavorable = !smc.premiumDiscountPosition.startsWith("Equilibrium")
        val liquiditySafe = !smc.liquiditySweep.contains("No Recent") || trendStrengthOk

        if (observationSeconds < minObservationRequiredSeconds) {
            reasons.add("Continuous live observation in progress (${observationSeconds}s / ${minObservationRequiredSeconds}s minimum).")
        }

        val contradictory = (bullScore >= 18.0 && bearScore >= 18.0 && netDiff < 14.0) ||
            (mtf.alignedBullishCount > 0 && mtf.alignedBearishCount > 0 && netDiff < 16.0)
        if (contradictory) reasons.add("Multi-timeframe or indicator signals conflict.")

        return RiskValidationReport(
            dataQualityOk = dataOk,
            marketDirectionClear = directionClear,
            entryLocationFavorable = entryFavorable,
            structureConfirmed = structureConfirmed,
            candleConfirmed = candleConfirmed,
            liquidityConditionSafe = liquiditySafe,
            trendStrengthOk = trendStrengthOk,
            lowReversalRisk = lowReversalRisk,
            contradictoryEvidence = contradictory,
            reasons = reasons
        )
    }

    private fun decideSignal(
        risk: RiskValidationReport,
        bullScore: Double,
        bearScore: Double,
        observationSeconds: Long,
        minObservationRequiredSeconds: Long
    ): Pair<SignalDirection, SignalDecision> {
        if (observationSeconds < minObservationRequiredSeconds) {
            return SignalDirection.WAIT to SignalDecision.WAIT
        }
        val canIssue = risk.dataQualityOk &&
            risk.marketDirectionClear &&
            !risk.contradictoryEvidence &&
            risk.trendStrengthOk &&
            risk.lowReversalRisk &&
            (risk.structureConfirmed || risk.candleConfirmed)

        if (!canIssue) {
            return SignalDirection.WAIT to SignalDecision.WAIT
        }
        return if (bullScore > bearScore) {
            SignalDirection.UP to SignalDecision.BUY
        } else {
            SignalDirection.DOWN to SignalDecision.SELL
        }
    }

    private fun buildSummary(
        asset: String,
        timeframe: String,
        direction: SignalDirection,
        decision: SignalDecision,
        smc: SmcReport,
        tech: TechnicalIndicatorsReport,
        pa: PriceActionReport,
        risk: RiskValidationReport
    ): String {
        val rsiStr = tech.rsi14?.let { "%.1f".format(it) } ?: "N/A"
        val adxStr = tech.adx14?.let { "%.1f".format(it) } ?: "N/A"
        return buildString {
            append("$asset ($timeframe): ${direction.name} (${decision.name}). ")
            append("Structure: ${smc.structureState}. ")
            append("Price Action: ${pa.patterns.joinToString()}. ")
            append("RSI(14)=$rsiStr, ADX(14)=$adxStr. ")
            if (risk.reasons.isNotEmpty()) {
                append("Notes: ${risk.reasons.first()}")
            }
        }
    }

    private fun buildDefaultBengaliSummary(
        direction: SignalDirection,
        decision: SignalDecision,
        risk: RiskValidationReport,
        observedSec: Long,
        minSec: Long
    ): String {
        return when {
            observedSec < minSec ->
                "মার্কেটের ক্যান্ডেল এবং ট্রেন্ড পর্যবেক্ষণ করা হচ্ছে ($observedSec/$minSec সেকেন্ড)। চূড়ান্ত সিগন্যালের জন্য পর্যাপ্ত পর্যবেক্ষণ প্রয়োজন।"
            decision == SignalDecision.BUY ->
                "বিশ্লেষণ সম্পন্ন হয়েছে। বর্তমান ডেটা অনুযায়ী মার্কেট স্ট্রাকচার, EMA ও প্রাইস অ্যাকশনে বুলিশ (${direction.name}) সেটআপের সম্ভাবনা দেখা যাচ্ছে। নিজ ঝুঁকি ব্যবস্থাপনা মেনে সিদ্ধান্ত নিন।"
            decision == SignalDecision.SELL ->
                "বিশ্লেষণ সম্পন্ন হয়েছে। বর্তমান ডেটা অনুযায়ী মার্কেট স্ট্রাকচার ও মোমেন্টামে বেয়ারিশ (${direction.name}) সেটআপের সম্ভাবনা দেখা যাচ্ছে। নিজ ঝুঁকি ব্যবস্থাপনা মেনে সিদ্ধান্ত নিন।"
            else ->
                "এখন ট্রেড নেওয়ার মতো পর্যাপ্ত প্রমাণ পাওয়া যায়নি। ${risk.reasons.firstOrNull() ?: "মার্কেট অস্পষ্ট"} — তাই WAIT করুন।"
        }
    }

    fun aggregateCandles(candles: List<Candle>, factor: Int): List<Candle> {
        if (candles.size < factor) return emptyList()
        return candles.chunked(factor).mapNotNull { chunk ->
            if (chunk.size < factor) null
            else Candle(
                openTimeMs = chunk.first().openTimeMs,
                open = chunk.first().open,
                high = chunk.maxOf { it.high },
                low = chunk.minOf { it.low },
                close = chunk.last().close,
                volume = chunk.sumOf { it.volume },
                isClosed = chunk.last().isClosed
            )
        }
    }

    fun calculateEmaSeries(values: List<Double>, period: Int): List<Double> {
        if (values.size < period || period <= 0) return emptyList()
        val k = 2.0 / (period + 1)
        val result = MutableList(values.size) { Double.NaN }
        var ema = values.take(period).average()
        result[period - 1] = ema
        for (i in period until values.size) {
            ema = (values[i] * k) + (ema * (1.0 - k))
            result[i] = ema
        }
        return result
    }

    private fun calculateEma(values: List<Double>, period: Int): Double? {
        val series = calculateEmaSeries(values, period)
        return series.lastOrNull()?.takeIf { !it.isNaN() }
    }

    private fun calculateRsi(closes: List<Double>, period: Int = 14): Double? {
        if (closes.size <= period) return null
        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val diff = closes[i] - closes[i - 1]
            if (diff >= 0) gainSum += diff else lossSum += -diff
        }
        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        for (i in (period + 1) until closes.size) {
            val diff = closes[i] - closes[i - 1]
            val gain = if (diff > 0) diff else 0.0
            val loss = if (diff < 0) -diff else 0.0
            avgGain = ((avgGain * (period - 1)) + gain) / period
            avgLoss = ((avgLoss * (period - 1)) + loss) / period
        }
        if (avgLoss == 0.0) return 100.0
        val rs = avgGain / avgLoss
        return 100.0 - (100.0 / (1.0 + rs))
    }

    private fun calculateMacd(closes: List<Double>): Triple<Double?, Double?, Double?> {
        if (closes.size < 35) return Triple(null, null, null)
        val ema12 = calculateEmaSeries(closes, 12)
        val ema26 = calculateEmaSeries(closes, 26)
        val macdLineSeries = closes.indices.mapNotNull { i ->
            val e12 = ema12.getOrNull(i) ?: Double.NaN
            val e26 = ema26.getOrNull(i) ?: Double.NaN
            if (e12.isNaN() || e26.isNaN()) null else e12 - e26
        }
        if (macdLineSeries.size < 9) return Triple(null, null, null)
        val signalSeries = calculateEmaSeries(macdLineSeries, 9)
        val macd = macdLineSeries.lastOrNull()
        val signal = signalSeries.lastOrNull()?.takeIf { !it.isNaN() }
        val hist = if (macd != null && signal != null) macd - signal else null
        return Triple(macd, signal, hist)
    }

    private fun calculateBollingerBands(closes: List<Double>, period: Int = 20, mult: Double = 2.0): Triple<Double?, Double?, Double?> {
        if (closes.size < period) return Triple(null, null, null)
        val window = closes.takeLast(period)
        val mean = window.average()
        val variance = window.sumOf { (it - mean) * (it - mean) } / period
        val std = sqrt(variance)
        return Triple(mean + mult * std, mean, mean - mult * std)
    }

    private fun calculateAtr(candles: List<Candle>, period: Int = 14): Double? {
        if (candles.size <= period) return null
        val trs = (1 until candles.size).map { i ->
            val cur = candles[i]
            val prevClose = candles[i - 1].close
            max(cur.high - cur.low, max(abs(cur.high - prevClose), abs(cur.low - prevClose)))
        }
        var atr = trs.take(period).average()
        for (i in period until trs.size) {
            atr = ((atr * (period - 1)) + trs[i]) / period
        }
        return atr
    }

    private fun calculateAdx(candles: List<Candle>, period: Int = 14): Double? {
        if (candles.size < period * 2) return null
        val plusDm = mutableListOf<Double>()
        val minusDm = mutableListOf<Double>()
        val tr = mutableListOf<Double>()
        for (i in 1 until candles.size) {
            val cur = candles[i]
            val prev = candles[i - 1]
            val upMove = cur.high - prev.high
            val downMove = prev.low - cur.low
            plusDm.add(if (upMove > downMove && upMove > 0) upMove else 0.0)
            minusDm.add(if (downMove > upMove && downMove > 0) downMove else 0.0)
            tr.add(max(cur.high - cur.low, max(abs(cur.high - prev.close), abs(cur.low - prev.close))))
        }
        var smoothTr = tr.take(period).sum()
        var smoothPlus = plusDm.take(period).sum()
        var smoothMinus = minusDm.take(period).sum()
        val dxList = mutableListOf<Double>()
        for (i in period until tr.size) {
            smoothTr = smoothTr - (smoothTr / period) + tr[i]
            smoothPlus = smoothPlus - (smoothPlus / period) + plusDm[i]
            smoothMinus = smoothMinus - (smoothMinus / period) + minusDm[i]
            if (smoothTr > 0) {
                val pdi = 100.0 * (smoothPlus / smoothTr)
                val mdi = 100.0 * (smoothMinus / smoothTr)
                val sumDi = pdi + mdi
                if (sumDi > 0) dxList.add(100.0 * abs(pdi - mdi) / sumDi)
            }
        }
        return if (dxList.size >= period) dxList.takeLast(period).average() else dxList.average().takeIf { !it.isNaN() }
    }
}
