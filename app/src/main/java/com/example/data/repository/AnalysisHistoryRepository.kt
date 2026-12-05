package com.example.data.repository

import com.example.data.local.AnalysisDao
import com.example.data.local.AnalysisEntity
import com.example.domain.ml.ModelDriftMonitor
import com.example.domain.model.FullTradingAnalysis
import com.example.domain.otc.OTCModelManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class GroupAccuracyItem(
    val label: String,
    val total: Int,
    val wins: Int,
    val losses: Int,
    val winRatePercent: Double?
)

data class AccuracyStats(
    val totalAnalyses: Int = 0,
    val verifiedOutcomesCount: Int = 0,
    val wonCount: Int = 0,
    val lostCount: Int = 0,
    val pendingCount: Int = 0,
    val winRatePercent: Double? = null,
    val buyWinRatePercent: Double? = null,
    val sellWinRatePercent: Double? = null,
    val otcWinRatePercent: Double? = null,
    val regularWinRatePercent: Double? = null,
    val last24hWinRatePercent: Double? = null,
    val last7dWinRatePercent: Double? = null,
    val waitSignalsCount: Int = 0,
    val modelBreakdown: List<GroupAccuracyItem> = emptyList(),
    val assetBreakdown: List<GroupAccuracyItem> = emptyList(),
    val timeframeBreakdown: List<GroupAccuracyItem> = emptyList(),
    val tierBreakdown: List<GroupAccuracyItem> = emptyList()
)

class AnalysisHistoryRepository(private val dao: AnalysisDao) {

    val allHistory: Flow<List<AnalysisEntity>> = dao.getAllAnalyses()

    val accuracyStats: Flow<AccuracyStats> = allHistory.map { list ->
        val now = System.currentTimeMillis()
        val dayMs = 24L * 3600L * 1000L
        val weekMs = 7L * dayMs

        val directional = list.filter { it.signalDecision == "BUY" || it.signalDecision == "SELL" }
        val verified = directional.filter { it.outcome == "WON" || it.outcome == "LOST" }
        val won = verified.count { it.outcome == "WON" }
        val lost = verified.count { it.outcome == "LOST" }

        val buyVerified = verified.filter { it.signalDecision == "BUY" }
        val sellVerified = verified.filter { it.signalDecision == "SELL" }
        val otcVerified = verified.filter { it.isOtcMarket }
        val regVerified = verified.filter { !it.isOtcMarket }

        val last24h = verified.filter { now - it.timestampMs <= dayMs }
        val last7d = verified.filter { now - it.timestampMs <= weekMs }

        fun groupStats(selector: (AnalysisEntity) -> String): List<GroupAccuracyItem> {
            return directional.groupBy(selector).map { (k, items) ->
                val v = items.filter { it.outcome == "WON" || it.outcome == "LOST" }
                val w = v.count { it.outcome == "WON" }
                val l = v.count { it.outcome == "LOST" }
                GroupAccuracyItem(
                    label = k.ifBlank { "Unknown" },
                    total = items.size,
                    wins = w,
                    losses = l,
                    winRatePercent = if (v.isNotEmpty()) w * 100.0 / v.size else null
                )
            }.sortedByDescending { it.total }
        }

        AccuracyStats(
            totalAnalyses = list.size,
            verifiedOutcomesCount = verified.size,
            wonCount = won,
            lostCount = lost,
            pendingCount = directional.count { it.outcome == "PENDING" },
            winRatePercent = if (verified.isNotEmpty()) (won * 100.0 / verified.size) else null,
            buyWinRatePercent = if (buyVerified.isNotEmpty()) (buyVerified.count { it.outcome == "WON" } * 100.0 / buyVerified.size) else null,
            sellWinRatePercent = if (sellVerified.isNotEmpty()) (sellVerified.count { it.outcome == "WON" } * 100.0 / sellVerified.size) else null,
            otcWinRatePercent = if (otcVerified.isNotEmpty()) (otcVerified.count { it.outcome == "WON" } * 100.0 / otcVerified.size) else null,
            regularWinRatePercent = if (regVerified.isNotEmpty()) (regVerified.count { it.outcome == "WON" } * 100.0 / regVerified.size) else null,
            last24hWinRatePercent = if (last24h.isNotEmpty()) (last24h.count { it.outcome == "WON" } * 100.0 / last24h.size) else null,
            last7dWinRatePercent = if (last7d.isNotEmpty()) (last7d.count { it.outcome == "WON" } * 100.0 / last7d.size) else null,
            waitSignalsCount = list.count { it.signalDecision == "WAIT" },
            modelBreakdown = groupStats { it.modelName },
            assetBreakdown = groupStats { it.asset },
            timeframeBreakdown = groupStats { it.timeframe.uppercase() },
            tierBreakdown = groupStats { it.signalTier }
        )
    }

    suspend fun saveAnalysis(analysis: FullTradingAnalysis) {
        dao.insertAnalysis(
            AnalysisEntity(
                id = analysis.id,
                timestampMs = analysis.timestampMs,
                asset = analysis.asset,
                marketType = analysis.marketType,
                timeframe = analysis.timeframe,
                currentPrice = analysis.currentPrice,
                dataQuality = analysis.dataQuality.label,
                signalDirection = analysis.signalDirection.name,
                signalDecision = analysis.signalDecision.name,
                signalTier = analysis.signalTier.label,
                modelName = analysis.modelName,
                modelVersion = analysis.modelVersion,
                isOtcMarket = analysis.isOtcMarket,
                regimeLabel = analysis.regimeReport?.primaryRegime?.label ?: "Unknown",
                observationSeconds = analysis.observationSeconds,
                upProbability = analysis.nextCandleProbability.upProbability,
                downProbability = analysis.nextCandleProbability.downProbability,
                neutralProbability = analysis.nextCandleProbability.neutralProbability,
                probabilityValidated = analysis.nextCandleProbability.isValidated,
                summary = analysis.summary,
                bengaliExplanation = analysis.bengaliExplanation,
                screenshotPath = analysis.screenshotPath,
                outcome = "PENDING"
            )
        )
    }

    suspend fun markOutcome(id: String, outcome: String, item: AnalysisEntity? = null) {
        dao.updateOutcome(id, outcome)
        if (item != null && (outcome == "WON" || outcome == "LOST")) {
            val won = outcome == "WON"
            val actualUp = if (item.signalDirection == "UP") won else !won
            val scopeKey = if (item.isOtcMarket) "OTC_${OTCModelManager.normalizeAssetKey(item.asset)}" else "REG_${item.asset.uppercase()}_${item.timeframe}"
            ModelDriftMonitor.recordVerifiedOutcome(scopeKey, item.upProbability / 100.0, actualUp)
            if (item.isOtcMarket) {
                OTCModelManager.recordOtcSignalOutcome(item.asset, won)
            }
        }
    }

    suspend fun delete(id: String) {
        dao.deleteById(id)
    }

    suspend fun clearAll() {
        dao.clearAll()
    }

    fun exportToCsv(items: List<AnalysisEntity>): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("id,timestamp,asset,market_type,is_otc,timeframe,model,version,signal_tier,decision,up_pct,down_pct,neutral_pct,regime,data_quality,outcome")
        for (e in items) {
            val ts = fmt.format(Date(e.timestampMs))
            sb.appendLine("${e.id},"$ts","${e.asset}","${e.marketType}",${e.isOtcMarket},${e.timeframe},"${e.modelName}",${e.modelVersion},"${e.signalTier}",${e.signalDecision},${e.upProbability},${e.downProbability},${e.neutralProbability},"${e.regimeLabel}","${e.dataQuality}",${e.outcome}")
        }
        return sb.toString()
    }
}
