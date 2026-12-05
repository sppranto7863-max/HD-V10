package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Api
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.network.FeedConnectionState
import com.example.data.network.MarketFeedState
import com.example.data.repository.AccuracyStats
import com.example.data.voice.VoiceStatus
import com.example.domain.model.LiveSessionState
import com.example.domain.model.SignalDirection
import com.example.ui.components.HdLogoEmblem
import com.example.ui.theme.HdBearishRed
import com.example.ui.theme.HdBorderSubtle
import com.example.ui.theme.HdCyberMint
import com.example.ui.theme.HdDeepEmerald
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
fun DashboardScreen(
    sessionState: LiveSessionState,
    marketFeed: MarketFeedState,
    accuracyStats: AccuracyStats,
    voiceStatus: VoiceStatus,
    hasOverlayPermission: Boolean,
    hasMediaProjection: Boolean,
    onLaunchFloatingAssistant: () -> Unit,
    onOpenQuotex: () -> Unit,
    onOpenDemoMode: () -> Unit,
    onOpenLiveScan: () -> Unit,
    onOpenFullAnalysis: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenAccuracy: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenApiSettings: () -> Unit,
    onOpenSettings: () -> Unit,
    onTestBengaliVoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(HdObsidianBlack),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Brand Hero Banner
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = HdSurfaceCard),
                    border = BorderStroke(1.2.dp, HdNeonGreen.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(HdDeepEmerald, HdSurfaceCard)
                                )
                            )
                            .padding(18.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            HdLogoEmblem(
                                size = 68.dp,
                                isScanning = sessionState.phase.name == "SCANNING"
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "HD TRADING PRO BOT",
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp,
                                    color = HdTextPrimary
                                )
                                Text(
                                    text = "HD AI • Floating Chart Intelligence",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = HdCyberMint
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                StatusRow(
                                    feedState = marketFeed.connectionState,
                                    overlayActive = sessionState.overlayServiceRunning,
                                    screenGranted = hasMediaProjection
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Button(
                            onClick = onOpenQuotex,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HdCyberMint,
                                contentColor = HdObsidianBlack
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("btn_open_quotex")
                        ) {
                            Text(
                                text = "OPEN QUOTEX LIVE SCREEN",
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onLaunchFloatingAssistant,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = HdNeonGreen,
                                    contentColor = HdObsidianBlack
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("btn_launch_overlay")
                            ) {
                                Icon(Icons.Default.PictureInPictureAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (sessionState.overlayServiceRunning) "OVERLAY ACTIVE" else "FLOATING HD AI",
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }

                            OutlinedButton(
                                onClick = onOpenDemoMode,
                                border = BorderStroke(1.2.dp, HdCyberMint),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("btn_open_demo_chart")
                            ) {
                                Icon(Icons.Default.CandlestickChart, contentDescription = null, tint = HdCyberMint, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "LIVE CHART VIEW",
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = HdCyberMint
                                )
                            }
                        }
                    }
                }
            }

            // Latest Market Signal Summary Card
            item {
                val latest = sessionState.latestAnalysis
                val dir = latest?.signalDirection ?: SignalDirection.WAIT
                val accent = when (dir) {
                    SignalDirection.UP -> HdNeonGreen
                    SignalDirection.DOWN -> HdBearishRed
                    SignalDirection.WAIT -> HdWaitAmber
                }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = HdSurfaceCard),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier.clickable { onOpenFullAnalysis() }
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "LATEST HD AI DECISION",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    color = HdTextSecondary
                                )
                                Text(
                                    text = latest?.let { "${it.asset} • ${it.timeframe.uppercase()}" }
                                        ?: "${marketFeed.symbol} • ${marketFeed.timeframe.uppercase()}",
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    color = HdTextPrimary
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = accent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, accent)
                            ) {
                                Text(
                                    text = latest?.signalDirection?.label ?: "STANDBY",
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = latest?.summary
                                ?: "Tap Floating HD AI or Live Chart View and tap the glowing HD logo to start real market observation.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = HdTextSecondary
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Quality: ${latest?.dataQuality?.label ?: "LIVE STREAM"}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = HdCyberMint
                            )
                            Text(
                                text = "Tap for Full SMC & Indicators →",
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = HdNeonGreen
                            )
                        }
                    }
                }
            }

            // Quick Telemetry & Bengali Voice Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MiniStatCard(
                        title = "VERIFIED WIN RATE",
                        value = accuracyStats.winRatePercent?.let { "%.1f%%".format(it) } ?: "N/A",
                        subtitle = "${accuracyStats.verifiedOutcomesCount} verified",
                        accent = HdNeonGreen,
                        onClick = onOpenAccuracy,
                        modifier = Modifier.weight(1f)
                    )
                    MiniStatCard(
                        title = "BENGALI VOICE",
                        value = if (voiceStatus.bengaliSupported) "READY" else "TEXT MODE",
                        subtitle = "Tap to test voice",
                        accent = HdCyberMint,
                        onClick = onTestBengaliVoice,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // All Workspace Modules Grid
            item {
                Text(
                    text = "TRADING WORKSPACE & TOOLS",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    letterSpacing = 1.sp,
                    color = HdTextSecondary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DashboardTile(
                            icon = Icons.Default.DocumentScanner,
                            title = "Live Scan",
                            subtitle = "15-stage CV & OCR",
                            accent = HdNeonGreen,
                            onClick = onOpenLiveScan,
                            modifier = Modifier.weight(1f),
                            tag = "tile_live_scan"
                        )
                        DashboardTile(
                            icon = Icons.Default.Analytics,
                            title = "Full Analysis",
                            subtitle = "PA • SMC • MTF • AI",
                            accent = HdCyberMint,
                            onClick = onOpenFullAnalysis,
                            modifier = Modifier.weight(1f),
                            tag = "tile_full_analysis"
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DashboardTile(
                            icon = Icons.Default.Security,
                            title = "Permissions",
                            subtitle = if (hasOverlayPermission && hasMediaProjection) "All Granted" else "Setup Overlay/Screen",
                            accent = if (hasOverlayPermission && hasMediaProjection) HdNeonGreen else HdWaitAmber,
                            onClick = onOpenPermissions,
                            modifier = Modifier.weight(1f),
                            tag = "tile_permissions"
                        )
                        DashboardTile(
                            icon = Icons.Default.Api,
                            title = "API & WebSocket",
                            subtitle = marketFeed.connectionState.label,
                            accent = if (marketFeed.connectionState == FeedConnectionState.CONNECTED) HdNeonGreen else HdWaitAmber,
                            onClick = onOpenApiSettings,
                            modifier = Modifier.weight(1f),
                            tag = "tile_api_settings"
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DashboardTile(
                            icon = Icons.Default.History,
                            title = "Prediction History",
                            subtitle = "${accuracyStats.totalAnalyses} saved logs",
                            accent = HdCyberMint,
                            onClick = onOpenHistory,
                            modifier = Modifier.weight(1f),
                            tag = "tile_history"
                        )
                        DashboardTile(
                            icon = Icons.Default.QueryStats,
                            title = "Accuracy Stats",
                            subtitle = "Calibrated outcomes",
                            accent = HdNeonGreen,
                            onClick = onOpenAccuracy,
                            modifier = Modifier.weight(1f),
                            tag = "tile_accuracy"
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DashboardTile(
                            icon = Icons.Default.CandlestickChart,
                            title = "Demo Mode",
                            subtitle = "Reference Video View",
                            accent = HdWaitAmber,
                            onClick = onOpenDemoMode,
                            modifier = Modifier.weight(1f),
                            tag = "tile_demo_mode"
                        )
                        DashboardTile(
                            icon = Icons.Default.Settings,
                            title = "Settings",
                            subtitle = "Observation & Voice",
                            accent = HdTextPrimary,
                            onClick = onOpenSettings,
                            modifier = Modifier.weight(1f),
                            tag = "tile_settings"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusRow(
    feedState: FeedConnectionState,
    overlayActive: Boolean,
    screenGranted: Boolean
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        MiniPill(
            text = if (feedState == FeedConnectionState.CONNECTED) "WS LIVE" else "WS OFF",
            color = if (feedState == FeedConnectionState.CONNECTED) HdNeonGreen else HdWaitAmber
        )
        MiniPill(
            text = if (overlayActive) "OVERLAY ON" else "OVERLAY OFF",
            color = if (overlayActive) HdCyberMint else HdTextSecondary
        )
        MiniPill(
            text = if (screenGranted) "SCREEN OK" else "NO SCREEN",
            color = if (screenGranted) HdNeonGreen else HdWaitAmber
        )
    }
}

@Composable
private fun MiniPill(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(0.7.dp, color.copy(alpha = 0.55f))
    ) {
        Text(
            text = text,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun MiniStatCard(
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = HdSurfaceElevated),
        border = BorderStroke(0.9.dp, HdBorderSubtle),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp, color = HdTextSecondary)
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = accent)
            Text(subtitle, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = HdTextSecondary)
        }
    }
}

@Composable
private fun DashboardTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = HdSurfaceCard),
        border = BorderStroke(1.dp, HdBorderSubtle),
        modifier = modifier.testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accent.copy(alpha = 0.14f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(title, fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = HdTextPrimary)
                Text(subtitle, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = HdTextSecondary)
            }
        }
    }
}
