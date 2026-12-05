package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.network.FeedConnectionState
import com.example.data.network.MarketFeedState
import com.example.domain.model.LiveSessionState
import com.example.domain.model.ObservationPhase
import com.example.ui.components.CandlestickChartCanvas
import com.example.ui.components.CompactSignalCard
import com.example.ui.components.HdLogoEmblem
import com.example.ui.theme.HdBearishRed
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
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Reproduces the supplied reference video's visual interaction layout closely:
 * - Full live trading candlestick chart in the background
 * - Small circular glowing HD AI logo positioned at the upper-right (draggable)
 * - Compact black floating signal card with neon green border directly below the logo
 * - Moving green scanning laser line & "HD AI / SCANNING MARKET..." during scans
 * - Bottom Buy (Green) and Sell (Red) buttons always unobstructed
 */
@Composable
fun DemoModeScreen(
    sessionState: LiveSessionState,
    marketFeed: MarketFeedState,
    onBack: () -> Unit,
    onTapHdLogo: () -> Unit,
    onAnalyze: () -> Unit,
    onToggleNextCandle: () -> Unit,
    onExplainBengali: () -> Unit,
    onScanAgain: () -> Unit,
    onMinimize: () -> Unit,
    onCloseCard: () -> Unit,
    onOpenFullAnalysis: () -> Unit,
    onReconnectFeed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var lastSimulatedOrderNotice by remember { mutableStateOf<String?>(null) }

    val isScanning = sessionState.phase == ObservationPhase.SCANNING
    val currentPrice = marketFeed.candles1m.lastOrNull()?.close

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(HdObsidianBlack)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Compact Chart Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A1014))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = HdTextPrimary
                        )
                    }
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = marketFeed.symbol,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = HdTextPrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = HdWaitAmber.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = if (marketFeed.connectionState == FeedConnectionState.CONNECTED)
                                        "LIVE FEED • DEMO" else "DEMO WORKSPACE",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 9.sp,
                                    color = HdWaitAmber,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = currentPrice?.let { "Price: ${"%.2f".format(it)} • TF ${marketFeed.timeframe.uppercase()}" }
                                ?: (marketFeed.errorMessage ?: "Connecting live market stream..."),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = HdCyberMint
                        )
                    }
                }

                if (marketFeed.connectionState != FeedConnectionState.CONNECTED) {
                    Surface(
                        onClick = onReconnectFeed,
                        shape = RoundedCornerShape(8.dp),
                        color = HdNeonGreen.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, HdNeonGreen)
                    ) {
                        Text(
                            text = "CONNECT",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = HdNeonGreen,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Main Live Chart Area + Floating Draggable HD Logo & Signal Card Overlay
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val density = LocalDensity.current
                val maxWpx = with(density) { maxWidth.toPx() }
                val maxHpx = with(density) { maxHeight.toPx() }

                // Default upper-right position matching reference video
                var offsetX by remember(maxWpx) {
                    mutableFloatStateOf((maxWpx - with(density) { 80.dp.toPx() }).coerceAtLeast(16f))
                }
                var offsetY by remember { mutableFloatStateOf(24f) }

                CandlestickChartCanvas(
                    candles = marketFeed.candles1m,
                    isScanning = isScanning,
                    modifier = Modifier.fillMaxSize()
                )

                // Center Scanning Label matching video
                Box(modifier = Modifier.align(Alignment.Center)) {
                    ScanningCenterBanner(visible = isScanning)
                }

                // Floating Draggable HD Circular Logo + Compact Signal Card below it
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier
                        .offset {
                            val clampedX = offsetX.coerceIn(8f, (maxWpx - 245f).coerceAtLeast(8f))
                            val clampedY = offsetY.coerceIn(8f, (maxHpx - 140f).coerceAtLeast(8f))
                            IntOffset(clampedX.roundToInt(), clampedY.roundToInt())
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    offsetX += dragAmount.x
                                    offsetY += dragAmount.y
                                }
                            }
                            .clickable { onTapHdLogo() }
                            .testTag("floating_hd_logo")
                    ) {
                        HdLogoEmblem(
                            size = 64.dp,
                            isScanning = isScanning
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    AnimatedVisibility(
                        visible = sessionState.isPanelExpanded,
                        enter = fadeIn() + scaleIn(),
                        exit = fadeOut() + scaleOut()
                    ) {
                        CompactSignalCard(
                            sessionState = sessionState,
                            onAnalyze = onAnalyze,
                            onToggleNextCandle = onToggleNextCandle,
                            onExplainBengali = onExplainBengali,
                            onScanAgain = onScanAgain,
                            onMinimize = onMinimize,
                            onClose = onCloseCard,
                            onOpenFullAnalysis = onOpenFullAnalysis
                        )
                    }
                }
            }

            // Bottom Unobstructed Trading Controls Bar (matching reference video)
            Surface(
                color = Color(0xFF0A1014),
                border = BorderStroke(0.6.dp, Color(0xFF1A2A22)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Asset / Timeframe", fontSize = 10.sp, color = HdTextSecondary, fontFamily = JetBrainsMonoFontFamily)
                            Text("${marketFeed.symbol} • ${marketFeed.timeframe.uppercase()}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = HdTextPrimary, fontFamily = SpaceGroteskFontFamily)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Practice Mode Notice", fontSize = 10.sp, color = HdTextSecondary, fontFamily = JetBrainsMonoFontFamily)
                            Text(
                                text = lastSimulatedOrderNotice ?: "User Authorization Required",
                                fontSize = 11.sp,
                                color = HdCyberMint,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                val msg = "Demo BUY authorization logged at ${currentPrice?.let { "%.2f".format(it) } ?: "market"} (No real order executed)."
                                lastSimulatedOrderNotice = "BUY Logged (Demo)"
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF00C853),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("demo_buy_button")
                        ) {
                            Text(
                                text = "Buy",
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.Default.ArrowUpward, contentDescription = "Buy", modifier = Modifier.size(18.dp))
                        }

                        Button(
                            onClick = {
                                val msg = "Demo SELL authorization logged at ${currentPrice?.let { "%.2f".format(it) } ?: "market"} (No real order executed)."
                                lastSimulatedOrderNotice = "SELL Logged (Demo)"
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFE53935),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("demo_sell_button")
                        ) {
                            Text(
                                text = "Sell",
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.Default.ArrowDownward, contentDescription = "Sell", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun ScanningCenterBanner(visible: Boolean) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            Text(
                text = "HD AI",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = HdTextPrimary
            )
            Text(
                text = "SCANNING MARKET...",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                letterSpacing = 1.2.sp,
                color = HdNeonGreen
            )
        }
    }
}
