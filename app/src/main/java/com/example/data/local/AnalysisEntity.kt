package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "analysis_history")
data class AnalysisEntity(
    @PrimaryKey val id: String,
    val timestampMs: Long,
    val asset: String,
    val marketType: String,
    val timeframe: String,
    val currentPrice: Double?,
    val dataQuality: String,
    val signalDirection: String,
    val signalDecision: String,
    val signalTier: String = signalDirection,
    val modelName: String = "HD-Ensemble-V8.1",
    val modelVersion: String = "8.1.0",
    val isOtcMarket: Boolean = false,
    val regimeLabel: String = "Unknown",
    val observationSeconds: Long,
    val upProbability: Int,
    val downProbability: Int,
    val neutralProbability: Int,
    val probabilityValidated: Boolean,
    val summary: String,
    val bengaliExplanation: String,
    val screenshotPath: String?,
    val outcome: String = "PENDING", // PENDING, WON, LOST, NEUTRAL_OUTCOME
    // V8.1 Smart Learning Memory & Next Candle fields
    val candleId: String = "",
    val predictionType: String = "FINAL", // PROVISIONAL / FINAL
    val signalStatus: String = "WAIT", // WAIT / CONFIRMED UP / CONFIRMED DOWN / DATA INVALID / INSUFFICIENT DATA
    val confidenceScore: Double = 0.0,
    val failedLayers: String = ""
)
