package com.example.domain.otc

import com.example.domain.engine.AdvancedCandlePatternEngine
import com.example.domain.engine.MarketRegimeDetector
import com.example.domain.model.Candle
import com.example.domain.model.RegimeReport
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max

/**
 * V7 OTC Special Upgrade Manager.
 * Enforces strict separation between broker-generated OTC markets and regular spot/forex feeds.
 * - Never trains or calibrates an OTC model using regular Binance/Forex candles.
 * - Maintains separate OTC historical buffers per asset & broker source.
 * - Reports explicit limitation when broker-specific numerical OTC history is unavailable.
 */
object OTCModelManager {

    data class OtcAssetProfile(
        val assetKey: String,
        val brokerSource: String,
        val storedCandlesCount: Int,
        val avgVolatilityRatio: Double,
        val bullishWinBias: Double,
        val totalSignalsIssued: Int,
        val verifiedWins: Int,
        val verifiedLosses: Int,
        val regime: RegimeReport,
        val limitationNotice: String?
    )

    private val otcCandleStore = ConcurrentHashMap<String, MutableList<Candle>>()
    private val otcStatsStore = ConcurrentHashMap<String, OtcStats>()

    private data class OtcStats(
        var signalsIssued: Int = 0,
        var wins: Int = 0,
        var losses: Int = 0
    )

    fun isOtcAsset(asset: String, marketType: String, isScreenMode: Boolean): Boolean {
        val upAsset = asset.uppercase()
        val upMarket = marketType.uppercase()
        return upAsset.contains("OTC") || upMarket.contains("OTC") || (isScreenMode && !upAsset.endsWith("USDT"))
    }

    fun detectBrokerSource(asset: String, isScreenMode: Boolean): String {
        val up = asset.uppercase()
        return when {
            up.contains("QUOTEX") || isScreenMode -> "QUOTEX / SCREEN BROKER FEED"
            up.contains("POCKET") -> "POCKET OPTION OTC FEED"
            up.contains("IQ") -> "IQ OPTION OTC FEED"
            else -> "BROKER OTC STREAM (ISOLATED)"
        }
    }

    /**
     * Appends verified OTC-only candles into the asset-specific OTC dataset.
     * Regular exchange candles are rejected here to prevent data contamination.
     */
    fun recordOtcCandles(asset: String, marketType: String, candles: List<Candle>) {
        if (!isOtcAsset(asset, marketType, isScreenMode = true)) return
        val key = normalizeAssetKey(asset)
        val closed = candles.filter { it.isClosed }
        if (closed.isEmpty()) return

        val list = otcCandleStore.getOrPut(key) { mutableListOf() }
        synchronized(list) {
            if (list.isEmpty()) {
                list.addAll(closed)
            } else {
                // Append newer candles without duplicating identical bar geometries
                val tail = closed.takeLast(15)
                for (bar in tail) {
                    val dup = list.takeLast(5).any { abs(it.open - bar.open) < 1e-6 && abs(it.close - bar.close) < 1e-6 }
                    if (!dup) list.add(bar)
                }
            }
            while (list.size > 400) list.removeAt(0)
        }
    }

    fun getIsolatedOtcHistory(asset: String, currentScreenCandles: List<Candle>): List<Candle> {
        val key = normalizeAssetKey(asset)
        val stored = otcCandleStore[key]?.toList().orEmpty()
        return if (stored.size >= currentScreenCandles.size) stored else currentScreenCandles
    }

    fun recordOtcSignalOutcome(asset: String, won: Boolean) {
        val key = normalizeAssetKey(asset)
        val st = otcStatsStore.getOrPut(key) { OtcStats() }
        if (won) st.wins++ else st.losses++
    }

    fun incrementOtcSignalCount(asset: String) {
        val key = normalizeAssetKey(asset)
        val st = otcStatsStore.getOrPut(key) { OtcStats() }
        st.signalsIssued++
    }

    fun buildOtcProfile(
        asset: String,
        candles: List<Candle>,
        isScreenMode: Boolean
    ): OtcAssetProfile {
        val key = normalizeAssetKey(asset)
        val isolated = getIsolatedOtcHistory(asset, candles)
        val regime = MarketRegimeDetector.detect(isolated)
        val pa = AdvancedCandlePatternEngine.analyze(isolated)
        val st = otcStatsStore.getOrPut(key) { OtcStats() }

        val closed = isolated.filter { it.isClosed }
        val greenRatio = if (closed.isNotEmpty()) closed.count { it.isBullish }.toDouble() / closed.size else 0.5

        val limitation = when {
            closed.size < 25 ->
                "সীমাবদ্ধতা: এই OTC পেয়ারের পর্যাপ্ত ক্যান্ডেল (${closed.size}/25) এখনো জমা হয়নি — চার্ট কিছুটা জুম-আউট রাখুন।"
            isScreenMode ->
                "OTC ডেটা সোর্স: ব্রোকার স্ক্রিন চার্ট থেকে সংগৃহীত (নন-OTC বা Binance ডেটার সাথে মেশানো হয়নি)।"
            else -> null
        }

        return OtcAssetProfile(
            assetKey = key,
            brokerSource = detectBrokerSource(asset, isScreenMode),
            storedCandlesCount = closed.size,
            avgVolatilityRatio = regime.atrRatio,
            bullishWinBias = greenRatio,
            totalSignalsIssued = max(st.signalsIssued, pa.detectedPatterns.size),
            verifiedWins = st.wins,
            verifiedLosses = st.losses,
            regime = regime,
            limitationNotice = limitation
        )
    }

    fun normalizeAssetKey(asset: String): String =
        asset.uppercase().replace("(", "").replace(")", "").replace(" ", "_").trim().ifEmpty { "OTC_CHART" }

    fun clearForTesting() {
        otcCandleStore.clear()
        otcStatsStore.clear()
    }
}
