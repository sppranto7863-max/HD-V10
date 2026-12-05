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
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.LiveSessionState
import com.example.domain.model.SignalDirection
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
fun FullAnalysisScreen(
    sessionState: LiveSessionState,
    aiStatusMessage: String?,
    onBack: () -> Unit,
    onStartAnalysis: () -> Unit,
    onExplainBengali: () -> Unit,
    modifier: Modifier = Modifier
) {
    val analysis = sessionState.latestAnalysis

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
                Text("FULL ANALYSIS PANEL", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = HdTextPrimary)
                Text("Price Action • SMC • Technicals • MTF • HD AI", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = HdCyberMint)
            }
        }

        if (analysis == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("No Active Analysis Yet", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = HdTextPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Run a real market scan to inspect Price Action, SMC, Technical Indicators, and Next-Candle Probabilities.",
                    fontSize = 13.sp,
                    color = HdTextSecondary
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onStartAnalysis,
                    colors = ButtonDefaults.buttonColors(containerColor = HdNeonGreen, contentColor = HdObsidianBlack),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("START MARKET ANALYSIS", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold)
                }
            }
            return
        }

        val sigColor = when (analysis.signalDirection) {
            SignalDirection.UP -> HdNeonGreen
            SignalDirection.DOWN -> HdBearishRed
            SignalDirection.WAIT -> HdWaitAmber
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Decision Header Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = HdSurfaceCard),
                    border = BorderStroke(1.3.dp, sigColor)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("${analysis.asset} (${analysis.timeframe.uppercase()})", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = HdTextPrimary)
                                Text("${analysis.marketType} • ${analysis.dataQuality.label}", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = HdCyberMint)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(analysis.signalDirection.label, fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = sigColor)
                                Text(analysis.signalDecision.name, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = sigColor)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(analysis.summary, fontSize = 13.sp, color = HdTextSecondary)
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Bullish vs Bearish Evidence (${analysis.bullishStrength}% / ${analysis.bearishStrength}%)", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = HdTextSecondary)
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { analysis.bullishStrength / 100f },
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                            color = HdNeonGreen,
                            trackColor = HdBearishRed
                        )
                    }
                }
            }

            // Bengali HD AI Explanation + Voice Button
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = HdSurfaceCard),
                    border = BorderStroke(1.dp, HdWaitAmber.copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("HD AI BENGALI ANALYSIS (বাংলা)", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = HdWaitAmber)
                            Button(
                                onClick = onExplainBengali,
                                colors = ButtonDefaults.buttonColors(containerColor = HdWaitAmber, contentColor = HdObsidianBlack),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(36.dp).testTag("btn_full_explain_bn")
                            ) {
                                Icon(Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (sessionState.isExplainingAi) "ANALYZING..." else "EXPLAIN & SPEAK", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(analysis.bengaliExplanation, fontSize = 14.sp, lineHeight = 20.sp, color = HdTextPrimary)
                        if (!aiStatusMessage.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(aiStatusMessage, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = HdBearishRed)
                        }
                    }
                }
            }

            // Next Candle Estimation
            item {
                val prob = analysis.nextCandleProbability
                SectionCard("NEXT CANDLE ESTIMATION", HdCyberMint) {
                    if (prob.isValidated) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MetricBox("UP PROB", "${prob.upProbability}%", HdNeonGreen, Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            MetricBox("DOWN PROB", "${prob.downProbability}%", HdBearishRed, Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            MetricBox("NEUTRAL", "${prob.neutralProbability}%", HdWaitAmber, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(6.dp))
                    } else {
                        Text("PROBABILITY NOT VALIDATED", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, color = HdWaitAmber, fontSize = 14.sp)
                    }
                    Text(prob.validationNote, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = HdTextSecondary)
                }
            }

            // Price Action
            analysis.priceAction?.let { pa ->
                item {
                    SectionCard("PRICE ACTION ANALYSIS", HdNeonGreen) {
                        KeyVal("Patterns", pa.patterns.joinToString(", "))
                        KeyVal("Consecutive", "Bullish: ${pa.consecutiveBullish} | Bearish: ${pa.consecutiveBearish}")
                        KeyVal("Rejection", pa.rejectionType)
                        KeyVal("Momentum", pa.momentumState)
                        KeyVal("Exhaustion", if (pa.exhaustionDetected) "YES (Caution)" else "None")
                    }
                }
            }

            // SMC Analysis
            analysis.smc?.let { smc ->
                item {
                    SectionCard("SMART MONEY CONCEPTS (SMC)", HdCyberMint) {
                        KeyVal("Structure", smc.structureState)
                        KeyVal("BOS", smc.bosDetected)
                        KeyVal("CHOCH", smc.chochDetected)
                        KeyVal("Liquidity Sweep", smc.liquiditySweep)
                        KeyVal("Buy-Side Liq", smc.buySideLiquidity?.let { "%.5f".format(it) } ?: "N/A")
                        KeyVal("Sell-Side Liq", smc.sellSideLiquidity?.let { "%.5f".format(it) } ?: "N/A")
                        KeyVal("Order Block", smc.orderBlockZone)
                        KeyVal("Fair Value Gap", smc.fairValueGap)
                        KeyVal("Supply/Demand", smc.supplyDemandZone)
                        KeyVal("Premium/Discount", smc.premiumDiscountPosition)
                        KeyVal("Displacement", if (smc.displacementDetected) "Detected" else "None")
                    }
                }
            }

            // Technical Indicators
            analysis.technicals?.let { tech ->
                item {
                    SectionCard("TECHNICAL INDICATORS", HdNeonGreen) {
                        KeyVal("RSI (14)", tech.rsi14?.let { "%.2f".format(it) } ?: "N/A")
                        KeyVal("MACD (12,26,9)", tech.macdHistogram?.let { "Hist ${"%.5f".format(it)}" } ?: "N/A")
                        KeyVal("EMA 9 / 20", "${tech.ema9?.let { "%.4f".format(it) } ?: "--"} / ${tech.ema20?.let { "%.4f".format(it) } ?: "--"}")
                        KeyVal("EMA 50 / 200", "${tech.ema50?.let { "%.4f".format(it) } ?: "--"} / ${tech.ema200?.let { "%.4f".format(it) } ?: "Need 200 bars"}")
                        KeyVal("Bollinger (20,2)", "${tech.bollingerLower?.let { "%.4f".format(it) } ?: "--"} .. ${tech.bollingerUpper?.let { "%.4f".format(it) } ?: "--"}")
                        KeyVal("ATR (14)", tech.atr14?.let { "%.5f".format(it) } ?: "N/A")
                        KeyVal("ADX (14)", tech.adx14?.let { "%.2f".format(it) } ?: "N/A")
                    }
                }
            }

            // Multi-Timeframe
            analysis.multiTimeframe?.let { mtf ->
                item {
                    SectionCard("MULTI-TIMEFRAME ALIGNMENT", HdCyberMint) {
                        listOf(mtf.tf15m, mtf.tf5m, mtf.tf1m, mtf.tf30s).forEach { tf ->
                            val c = when (tf.direction) {
                                SignalDirection.UP -> HdNeonGreen
                                SignalDirection.DOWN -> HdBearishRed
                                SignalDirection.WAIT -> HdWaitAmber
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${tf.timeframe}: ${tf.detail}", fontSize = 11.sp, color = HdTextSecondary, modifier = Modifier.weight(1f))
                                Text(if (tf.available) tf.direction.label else "UNAVAILABLE", fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = c)
                            }
                        }
                    }
                }
            }

            // Risk Validation Gate
            item {
                val risk = analysis.riskValidation
                SectionCard("RISK VALIDATION GATES", HdWaitAmber) {
                    GateRow("Verified Data Quality", risk.dataQualityOk)
                    GateRow("Clear Market Direction", risk.marketDirectionClear)
                    GateRow("Structure Confirmed", risk.structureConfirmed)
                    GateRow("Candle Confirmation", risk.candleConfirmed)
                    GateRow("Trend Strength (ADX >= 18)", risk.trendStrengthOk)
                    GateRow("Low Reversal / Exhaustion Risk", risk.lowReversalRisk)
                    GateRow("No Contradictory Evidence", !risk.contradictoryEvidence)
                    if (risk.reasons.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        risk.reasons.forEach { reason ->
                            Text("• $reason", fontSize = 11.sp, color = HdWaitAmber)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, accent: Color, content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = HdSurfaceCard),
        border = BorderStroke(0.9.dp, HdBorderSubtle)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Text(title, fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 0.8.sp, color = accent)
            Spacer(modifier = Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun KeyVal(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = HdTextSecondary)
        Text(value, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = HdTextPrimary, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun GateRow(label: String, passed: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (passed) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
            contentDescription = null,
            tint = if (passed) HdNeonGreen else HdWaitAmber,
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 12.sp, color = if (passed) HdTextPrimary else HdTextSecondary)
    }
}

@Composable
private fun MetricBox(title: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = HdSurfaceElevated,
        border = BorderStroke(0.8.dp, color.copy(alpha = 0.5f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp, color = HdTextSecondary)
            Spacer(Modifier.height(2.dp))
            Text(value, fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = color)
        }
    }
}
