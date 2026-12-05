package com.example.data.network

import android.util.Log
import com.example.domain.model.Candle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class FeedConnectionState(val label: String) {
    DISCONNECTED("DISCONNECTED"),
    CONNECTING("CONNECTING"),
    CONNECTED("LIVE CONNECTED"),
    ERROR("CONNECTION ERROR")
}

data class MarketFeedState(
    val symbol: String = "BTCUSDT",
    val timeframe: String = "1m",
    val marketType: String = "CRYPTO SPOT (BINANCE)",
    val connectionState: FeedConnectionState = FeedConnectionState.DISCONNECTED,
    val candles1m: List<Candle> = emptyList(),
    val candles5m: List<Candle> = emptyList(),
    val candles15m: List<Candle> = emptyList(),
    val latencyMs: Long? = null,
    val lastTickTimeMs: Long? = null,
    val errorMessage: String? = null
)

/**
 * Real-time market data client using Binance Spot Public REST + WebSocket streams
 * or an optional user-configured authorized WebSocket URL. Never injects simulated data.
 */
class LiveMarketRepository {

    companion object {
        private const val TAG = "LiveMarketRepo"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val _feedState = MutableStateFlow(MarketFeedState())
    val feedState: StateFlow<MarketFeedState> = _feedState.asStateFlow()

    private var activeWebSocket: WebSocket? = null

    suspend fun connectAndLoad(
        symbol: String,
        timeframe: String,
        customWsUrl: String = ""
    ) {
        disconnect()
        val cleanSymbol = symbol.uppercase().replace("/", "").trim().ifEmpty { "BTCUSDT" }
        val cleanTf = timeframe.lowercase().trim().ifEmpty { "1m" }

        _feedState.value = MarketFeedState(
            symbol = cleanSymbol,
            timeframe = cleanTf,
            marketType = if (customWsUrl.isNotBlank()) "CUSTOM WEBSOCKET" else "CRYPTO SPOT (BINANCE)",
            connectionState = FeedConnectionState.CONNECTING
        )

        val t0 = System.currentTimeMillis()
        try {
            val klinesPrimary = fetchBinanceKlines(cleanSymbol, cleanTf, 400)
            val klines5m = if (cleanTf == "5m") klinesPrimary else runCatching { fetchBinanceKlines(cleanSymbol, "5m", 120) }.getOrDefault(emptyList())
            val klines15m = if (cleanTf == "15m") klinesPrimary else runCatching { fetchBinanceKlines(cleanSymbol, "15m", 40) }.getOrDefault(emptyList())
            val rtt = System.currentTimeMillis() - t0

            _feedState.value = _feedState.value.copy(
                candles1m = klinesPrimary,
                candles5m = klines5m,
                candles15m = klines15m,
                latencyMs = rtt,
                lastTickTimeMs = System.currentTimeMillis(),
                connectionState = FeedConnectionState.CONNECTED,
                errorMessage = null
            )

            val wsUrl = if (customWsUrl.isNotBlank()) {
                customWsUrl
            } else {
                "wss://stream.binance.com:9443/ws/${cleanSymbol.lowercase()}@kline_$cleanTf"
            }
            openWebSocket(wsUrl)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load real market klines", e)
            _feedState.value = _feedState.value.copy(
                connectionState = FeedConnectionState.ERROR,
                errorMessage = e.localizedMessage ?: "Unable to connect to live market API."
            )
        }
    }

    private suspend fun fetchBinanceKlines(symbol: String, interval: String, limit: Int): List<Candle> =
        withContext(Dispatchers.IO) {
            val url = "https://api.binance.com/api/v3/klines?symbol=$symbol&interval=$interval&limit=$limit"
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP ${response.code}: Unable to fetch $symbol $interval klines")
                }
                val body = response.body?.string() ?: throw IllegalStateException("Empty market response")
                val arr = JSONArray(body)
                val list = ArrayList<Candle>(arr.length())
                for (i in 0 until arr.length()) {
                    val row = arr.getJSONArray(i)
                    list.add(
                        Candle(
                            openTimeMs = row.getLong(0),
                            open = row.getString(1).toDouble(),
                            high = row.getString(2).toDouble(),
                            low = row.getString(3).toDouble(),
                            close = row.getString(4).toDouble(),
                            volume = row.getString(5).toDouble(),
                            isClosed = i < arr.length() - 1
                        )
                    )
                }
                list
            }
        }

    private fun openWebSocket(wsUrl: String) {
        val request = Request.Builder().url(wsUrl).build()
        activeWebSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                _feedState.value = _feedState.value.copy(
                    connectionState = FeedConnectionState.CONNECTED,
                    errorMessage = null
                )
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val json = JSONObject(text)
                    val kObj = json.optJSONObject("k") ?: return
                    val candle = Candle(
                        openTimeMs = kObj.getLong("t"),
                        open = kObj.getString("o").toDouble(),
                        high = kObj.getString("h").toDouble(),
                        low = kObj.getString("l").toDouble(),
                        close = kObj.getString("c").toDouble(),
                        volume = kObj.getString("v").toDouble(),
                        isClosed = kObj.getBoolean("x")
                    )
                    val current = _feedState.value.candles1m.toMutableList()
                    if (current.isNotEmpty() && current.last().openTimeMs == candle.openTimeMs) {
                        current[current.lastIndex] = candle
                    } else {
                        current.add(candle)
                        if (current.size > 450) current.removeAt(0)
                    }
                    _feedState.value = _feedState.value.copy(
                        candles1m = current,
                        lastTickTimeMs = System.currentTimeMillis(),
                        connectionState = FeedConnectionState.CONNECTED
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "Unparsed WebSocket frame: ${e.message}")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.e(TAG, "WebSocket failure", t)
                _feedState.value = _feedState.value.copy(
                    connectionState = FeedConnectionState.ERROR,
                    errorMessage = t.localizedMessage ?: "WebSocket disconnected"
                )
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (_feedState.value.connectionState == FeedConnectionState.CONNECTED) {
                    _feedState.value = _feedState.value.copy(
                        connectionState = FeedConnectionState.DISCONNECTED
                    )
                }
            }
        })
    }

    fun disconnect() {
        activeWebSocket?.close(1000, "Switching or closing")
        activeWebSocket = null
        _feedState.value = _feedState.value.copy(
            connectionState = FeedConnectionState.DISCONNECTED
        )
    }
}
