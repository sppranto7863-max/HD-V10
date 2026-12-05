package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AnalysisEntity
import com.example.data.network.MarketFeedState
import com.example.data.preferences.UserSettings
import com.example.data.repository.AccuracyStats
import com.example.data.voice.VoiceStatus
import com.example.domain.model.LiveSessionState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val coordinator = TradingSessionCoordinator.getInstance(application)

    val sessionState: StateFlow<LiveSessionState> = coordinator.sessionState
    val marketFeed: StateFlow<MarketFeedState> = coordinator.marketFeed
    val userSettings: StateFlow<UserSettings> = coordinator.userSettings
    val latestCapturedBitmap: StateFlow<Bitmap?> = coordinator.latestCapturedBitmap
    val voiceStatus: StateFlow<VoiceStatus> = coordinator.voiceAssistant.status
    val aiStatusMessage: StateFlow<String?> = coordinator.aiStatusMessage

    val historyList: StateFlow<List<AnalysisEntity>> = coordinator.historyRepository.allHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val accuracyStats: StateFlow<AccuracyStats> = coordinator.historyRepository.accuracyStats
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AccuracyStats())

    init {
        coordinator.ensureMarketConnected()
    }

    fun startAnalysis(requireExternalScreenCapture: Boolean) {
        coordinator.startScanSession(requireExternalScreenCapture)
    }

    fun explainInBengali() = coordinator.explainCurrentAnalysisInBengali()
    fun toggleNextCandle() = coordinator.toggleNextCandlePanel()
    fun minimizeCard() = coordinator.minimizePanel()
    fun expandCard() = coordinator.expandPanel()
    fun closeCard() = coordinator.closeSession()

    fun reconnectMarket(symbol: String, timeframe: String, customWsUrl: String) {
        coordinator.reconnectMarket(symbol, timeframe, customWsUrl)
    }

    fun updateObservationTarget(seconds: Long) {
        viewModelScope.launch { coordinator.settingsRepository.updateObservationTargetSeconds(seconds) }
    }

    fun updateAutoVoice(enabled: Boolean) {
        viewModelScope.launch { coordinator.settingsRepository.updateAutoVoice(enabled) }
    }

    fun cycleVoice() { coordinator.voiceAssistant.cycleVoice() }
    fun cyclePitch() { coordinator.voiceAssistant.cyclePitch() }

    fun updateContinuousObservation(enabled: Boolean) {
        viewModelScope.launch { coordinator.settingsRepository.updateContinuousObservation(enabled) }
    }

    fun updateSaveScreenshots(enabled: Boolean) {
        viewModelScope.launch { coordinator.settingsRepository.updateSaveScreenshots(enabled) }
    }

    fun updateOverlayBadgeSize(dp: Int) {
        viewModelScope.launch { coordinator.settingsRepository.updateOverlayBadgeSize(dp) }
    }

    fun markOutcome(id: String, outcome: String) {
        val item = historyList.value.firstOrNull { it.id == id }
        coordinator.updateHistoryOutcome(id, outcome, item)
    }

    fun exportHistoryCsv(): String {
        return coordinator.historyRepository.exportToCsv(historyList.value)
    }

    fun deleteHistoryItem(id: String) {
        viewModelScope.launch { coordinator.historyRepository.delete(id) }
    }

    fun clearHistory() {
        viewModelScope.launch { coordinator.historyRepository.clearAll() }
    }

    fun speakPhrase(text: String) {
        coordinator.voiceAssistant.speak(text, forceSpeak = true)
    }
}
