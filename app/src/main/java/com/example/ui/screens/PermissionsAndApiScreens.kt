package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.network.FeedConnectionState
import com.example.data.network.MarketFeedState
import com.example.data.preferences.UserSettings
import com.example.ui.theme.HdBearishRed
import com.example.ui.theme.HdBorderSubtle
import com.example.ui.theme.HdCyberMint
import com.example.ui.theme.HdNeonGreen
import com.example.ui.theme.HdObsidianBlack
import com.example.ui.theme.HdSurfaceCard
import com.example.ui.theme.HdSurfaceElevated
import com.example.ui.theme.HdTextPrimary
import com.example.ui.theme.HdTextSecondary
import com.example.ui.theme.HdWaitAmber
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily

@Composable
fun PermissionsScreen(
    hasOverlayPermission: Boolean,
    hasMediaProjection: Boolean,
    hasNotificationPermission: Boolean,
    isOverlayRunning: Boolean,
    onBack: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestMediaProjection: () -> Unit,
    onRequestNotifications: () -> Unit,
    onStartOverlayService: () -> Unit,
    onStopOverlayService: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HdObsidianBlack),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = HdTextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("SCREEN & OVERLAY PERMISSIONS", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = HdTextPrimary)
                Text("System Security Compliant Consent", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = HdCyberMint)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                PermissionCard(
                    icon = Icons.Default.Layers,
                    title = "1. Floating Overlay Permission (SYSTEM_ALERT_WINDOW)",
                    description = "Allows the circular HD AI logo and compact Market Signal Card to float over external trading apps.",
                    granted = hasOverlayPermission,
                    actionLabel = if (hasOverlayPermission) "OPEN OVERLAY SETTINGS" else "GRANT OVERLAY PERMISSION",
                    onAction = onRequestOverlayPermission,
                    tag = "btn_perm_overlay"
                )
            }

            item {
                PermissionCard(
                    icon = Icons.Default.ScreenShare,
                    title = "2. Screen Capture Permission (MediaProjection)",
                    description = "Required for real-time candlestick & chart inspection across your screen. Screen sharing stops automatically when revoked.",
                    granted = hasMediaProjection,
                    actionLabel = if (hasMediaProjection) "RE-AUTHORIZE SCREEN SHARE" else "GRANT SCREEN CAPTURE",
                    onAction = onRequestMediaProjection,
                    tag = "btn_perm_mediaprojection"
                )
            }

            item {
                PermissionCard(
                    icon = Icons.Default.Notifications,
                    title = "3. Foreground Service Notifications",
                    description = "Displays the persistent system indicator while the HD AI overlay & screen analyzer are running.",
                    granted = hasNotificationPermission,
                    actionLabel = if (hasNotificationPermission) "GRANTED" else "GRANT NOTIFICATIONS",
                    onAction = onRequestNotifications,
                    tag = "btn_perm_notifications"
                )
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = HdSurfaceElevated),
                    border = BorderStroke(1.2.dp, HdNeonGreen.copy(alpha = 0.6f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("FLOATING ASSISTANT SERVICE", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = HdTextPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (isOverlayRunning)
                                "Floating HD logo is active on screen. Drag to position and tap to scan."
                            else
                                "Start the floating HD AI service after granting overlay permission.",
                            fontSize = 12.sp,
                            color = HdTextSecondary
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onStartOverlayService,
                                enabled = hasOverlayPermission,
                                colors = ButtonDefaults.buttonColors(containerColor = HdNeonGreen, contentColor = HdObsidianBlack),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("btn_start_service")
                            ) {
                                Text("START FLOATING HD", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = onStopOverlayService,
                                border = BorderStroke(1.dp, HdBearishRed),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("btn_stop_service")
                            ) {
                                Text("STOP OVERLAY", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = HdBearishRed)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    tag: String,
    onAction: () -> Unit
) {
    val accent = if (granted) HdNeonGreen else HdWaitAmber
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = HdSurfaceCard),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(title, fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = HdTextPrimary, modifier = Modifier.weight(1f))
                Icon(
                    imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = if (granted) "Granted" else "Required",
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(description, fontSize = 12.sp, color = HdTextSecondary)
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onAction,
                border = BorderStroke(1.dp, accent),
                modifier = Modifier.fillMaxWidth().height(46.dp).testTag(tag)
            ) {
                Text(actionLabel, fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = accent)
            }
        }
    }
}

@Composable
fun ApiSettingsScreen(
    marketFeed: MarketFeedState,
    userSettings: UserSettings,
    onBack: () -> Unit,
    onConnectMarket: (String, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var symbolInput by remember(userSettings.activeSymbol) { mutableStateOf(userSettings.activeSymbol) }
    var tfInput by remember(userSettings.activeTimeframe) { mutableStateOf(userSettings.activeTimeframe) }
    var customWsInput by remember(userSettings.customWebSocketUrl) { mutableStateOf(userSettings.customWebSocketUrl) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HdObsidianBlack),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = HdTextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("API CONNECTION SETTINGS", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = HdTextPrimary)
                Text("Live WebSocket OHLC & Firebase AI Logic", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = HdCyberMint)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                val connColor = when (marketFeed.connectionState) {
                    FeedConnectionState.CONNECTED -> HdNeonGreen
                    FeedConnectionState.CONNECTING -> HdWaitAmber
                    else -> HdBearishRed
                }
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = HdSurfaceCard),
                    border = BorderStroke(1.dp, connColor.copy(alpha = 0.6f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("MARKET FEED STATUS: ${marketFeed.connectionState.label}", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, color = connColor, fontSize = 14.sp)
                        Spacer(Modifier.height(4.dp))
                        Text("Source: ${marketFeed.marketType}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = HdTextPrimary)
                        Text("Loaded Candles: ${marketFeed.candles1m.size} • Latency: ${marketFeed.latencyMs?.let { "${it}ms" } ?: "--"}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = HdTextSecondary)
                        if (!marketFeed.errorMessage.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text("Error: ${marketFeed.errorMessage}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = HdBearishRed)
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = HdSurfaceCard),
                    border = BorderStroke(1.dp, HdBorderSubtle)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("LIVE SYMBOL & TIMEFRAME", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = HdTextPrimary)

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("BTCUSDT", "ETHUSDT", "SOLUSDT", "BNBUSDT").forEach { preset ->
                                Surface(
                                    onClick = { symbolInput = preset },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (symbolInput == preset) HdNeonGreen.copy(alpha = 0.2f) else HdSurfaceElevated,
                                    border = BorderStroke(1.dp, if (symbolInput == preset) HdNeonGreen else HdBorderSubtle)
                                ) {
                                    Text(preset, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = HdTextPrimary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
                                }
                            }
                        }

                        OutlinedTextField(
                            value = symbolInput,
                            onValueChange = { symbolInput = it.uppercase() },
                            label = { Text("Trading Pair Symbol (e.g., BTCUSDT)") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = HdNeonGreen,
                                unfocusedBorderColor = HdBorderSubtle,
                                focusedTextColor = HdTextPrimary,
                                unfocusedTextColor = HdTextPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("1m", "5m", "15m").forEach { tf ->
                                Surface(
                                    onClick = { tfInput = tf },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (tfInput == tf) HdCyberMint.copy(alpha = 0.2f) else HdSurfaceElevated,
                                    border = BorderStroke(1.dp, if (tfInput == tf) HdCyberMint else HdBorderSubtle)
                                ) {
                                    Text(tf.uppercase(), fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = HdTextPrimary, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                                }
                            }
                        }

                        OutlinedTextField(
                            value = customWsInput,
                            onValueChange = { customWsInput = it },
                            label = { Text("Optional Custom Authorized WebSocket URL") },
                            placeholder = { Text("Leave blank for Binance Public Spot WS") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = HdNeonGreen,
                                unfocusedBorderColor = HdBorderSubtle,
                                focusedTextColor = HdTextPrimary,
                                unfocusedTextColor = HdTextPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            onClick = { onConnectMarket(symbolInput, tfInput, customWsInput) },
                            colors = ButtonDefaults.buttonColors(containerColor = HdNeonGreen, contentColor = HdObsidianBlack),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_connect_api")
                        ) {
                            Text("CONNECT LIVE WEBSOCKET", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = HdSurfaceElevated),
                    border = BorderStroke(0.9.dp, HdCyberMint.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("HD AI CLOUD ENGINE (FIREBASE AI LOGIC)", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = HdCyberMint)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Model: gemini-3.8-flash • Secured via Firebase App Check (no client API key required). Handles visual chart inspection and Bengali explanations.",
                            fontSize = 12.sp,
                            color = HdTextSecondary
                        )
                    }
                }
            }
        }
    }
}
