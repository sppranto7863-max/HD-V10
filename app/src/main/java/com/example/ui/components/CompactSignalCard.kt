package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Minimize
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.engine.ConsensusEngine
import com.example.domain.model.LiveSessionState
import com.example.domain.model.ObservationPhase
import com.example.domain.model.SignalDecision
import com.example.domain.model.SignalDirection
import com.example.domain.model.SignalStatus
import com.example.domain.model.SignalTier
import com.example.ui.theme.HdBearishRed
import com.example.ui.theme.HdCyberMint
import com.example.ui.theme.HdNeonGreen
import com.example.ui.theme.HdObsidianBlack
import com.example.ui.theme.HdSurfaceElevated
import com.example.ui.theme.HdTextPrimary
import com.example.ui.theme.HdTextSecondary
import com.example.ui.theme.HdWaitAmber
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * V7 Compact Floating Result Panel (248.dp wide):
 * Displays:
 * - HD TRADING PRO BOT V8.1
 * - ASSET | TIMEFRAME | MARKET TYPE | MODEL | DATA QUALITY
 * - UP: XX% | DOWN: XX% | NEUTRAL: XX% (sum = 100%)
 * - SIGNAL: STRONG UP / UP / DOWN / STRONG DOWN / NEUTRAL / WAIT / DATA ERROR + LONG/SHORT mode
 * - Top supporting reason, opposing evidence, market regime, validation status, observation & updated time
 * - Clean action chips: ANALYZE | NEXT CANDLE | EXPLAIN
 */
@Composable
fun CompactSignalCard(
    sessionState: LiveSessionState,
    onAnalyze: () -> Unit,
    onToggleNextCandle: () -> Unit,
    onExplainBengali: () -> Unit,
    onScanAgain: () -> Unit,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onOpenFullAnalysis: (() -> Unit)? = null,
    onWin: (() -> Unit)? = null,
    onLoss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val analysis = sessionState.latestAnalysis
    val direction = analysis?.signalDirection ?: SignalDirection.WAIT
    val tier = analysis?.signalTier ?: SignalTier.WAIT
    val prob = analysis?.nextCandleProbability

    val signalColor = when {
        sessionState.phase == ObservationPhase.SCREEN_ACCESS_REQUIRED ||
            sessionState.phase == ObservationPhase.INTERRUPTED ||
            sessionState.phase == ObservationPhase.ERROR ||
            tier == SignalTier.DATA_ERROR -> HdBearishRed
        sessionState.phase == ObservationPhase.SCANNING -> HdNeonGreen
        direction == SignalDirection.UP -> HdNeonGreen
        direction == SignalDirection.DOWN -> HdBearishRed
        else -> HdWaitAmber
    }

    val signalMainText = when (sessionState.phase) {
        ObservationPhase.SCREEN_ACCESS_REQUIRED -> "ACCESS"
        ObservationPhase.SCANNING -> "SCANNING"
        ObservationPhase.INTERRUPTED -> "STOPPED"
        ObservationPhase.ERROR -> "ERROR"
        else -> tier.label
    }

    val nextState = sessionState.nextCandleState
    val isDataBad = sessionState.signalStatus == SignalStatus.DATA_INVALID ||
        sessionState.signalStatus == SignalStatus.INSUFFICIENT_DATA ||
        tier == SignalTier.DATA_ERROR
    val upPct = nextState?.upProbability ?: prob?.upProbability ?: 33
    val downPct = nextState?.downProbability ?: prob?.downProbability ?: 33
    val neutralPct = nextState?.neutralProbability ?: prob?.neutralProbability ?: (100 - upPct - downPct)

    val timeFormatted = analysis?.timestampMs?.let {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(it))
    } ?: "--:--:--"

    val obsSec = sessionState.observationElapsedSeconds
    val obsStr = String.format(Locale.US, "%02d:%02d", obsSec / 60, obsSec % 60)

    Surface(
        modifier = modifier
            .width(172.dp)
            .shadow(
                elevation = 14.dp,
                shape = RoundedCornerShape(12.dp),
                ambientColor = HdNeonGreen,
                spotColor = signalColor
            )
            .border(
                width = 1.2.dp,
                brush = Brush.linearGradient(
                    colors = listOf(HdNeonGreen, HdCyberMint, HdNeonGreen.copy(alpha = 0.65f))
                ),
                shape = RoundedCornerShape(12.dp)
            )
            .testTag("compact_signal_card"),
        shape = RoundedCornerShape(12.dp),
        color = Color(0xF0050907)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header: HD TRADING PRO BOT V8.1 + Minimize + Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "HD TRADING PRO BOT V10",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.5.sp,
                    letterSpacing = 0.4.sp,
                    color = HdCyberMint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onMinimize,
                        modifier = Modifier
                            .size(22.dp)
                            .testTag("signal_minimize_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Minimize,
                            contentDescription = "Minimize",
                            tint = HdTextSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(22.dp)
                            .testTag("signal_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = HdTextSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            // V9.5: one tiny meta line instead of the big metadata grid
            Text(
                text = "${analysis?.asset ?: "--"} \u2022 ${analysis?.timeframe?.uppercase() ?: "1M"} \u2022 ${analysis?.marketType ?: "--"}",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 7.sp,
                color = HdTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            val specialPhase = sessionState.phase == ObservationPhase.SCREEN_ACCESS_REQUIRED ||
                sessionState.phase == ObservationPhase.SCANNING ||
                sessionState.phase == ObservationPhase.INTERRUPTED ||
                sessionState.phase == ObservationPhase.ERROR

            val gaugeStatus = if (nextState == null && analysis != null) {
                when (analysis.signalDecision) {
                    SignalDecision.BUY -> SignalStatus.CONFIRMED_UP
                    SignalDecision.SELL -> SignalStatus.CONFIRMED_DOWN
                    else -> sessionState.signalStatus
                }
            } else sessionState.signalStatus

            // V10: ONE consistent answer from V8.1 + AC Trader + ML (any 2 agreeing = the call)
            val consensus = if (isDataBad || analysis == null && nextState == null) null
            else ConsensusEngine.fromSession(sessionState)
            val gauge = consensus?.toGauge()

            if (specialPhase) {
                Text(
                    text = signalMainText,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    letterSpacing = 1.0.sp,
                    color = signalColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.testTag("signal_direction_text")
                )
                if (sessionState.phase == ObservationPhase.SCANNING) {
                    Spacer(modifier = Modifier.height(3.dp))
                    val doneCount = sessionState.completedStages.size
                    LinearProgressIndicator(
                        progress = { doneCount / 15f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = HdNeonGreen,
                        trackColor = HdSurfaceElevated
                    )
                }
            } else {
                DirectionGauge(
                    values = gauge,
                    modifier = Modifier.testTag("signal_direction_text")
                )
                Spacer(modifier = Modifier.height(2.dp))
                val contPct = consensus?.contPct ?: 50
                val revPct = consensus?.revPct ?: 50
                val contArrow = if (gauge?.upDominant == false) "\u25BC" else "\u25B2"
                Text(
                    text = if (gauge == null) "Cont -- | Rev Risk --" else "Cont $contArrow $contPct% | Rev Risk $revPct%",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 7.5.sp,
                    color = HdTextPrimary,
                    maxLines = 1
                )
                if (gauge != null) {
                    CandleCountdown()
                }
                val note = sessionState.setupNote
                if (note != null) {
                    Text(
                        text = note + if (sessionState.consecutiveLosses > 0) " \u2022 Loss streak ${sessionState.consecutiveLosses}" else "",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 7.sp,
                        color = if (sessionState.consecutiveLosses >= 2) HdBearishRed else HdTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val ac = sessionState.acSignal
                if (ac != null) {
                    Text(
                        text = "AC: ${if (ac.direction == SignalDirection.WAIT) "AVOID" else ac.direction.label} \u2022 ${ac.expiry} \u2022 ${ac.riskLevel}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 7.sp,
                        color = HdTextSecondary,
                        maxLines = 1
                    )
                }
            }

            // V10: NEXT CANDLE panel - left: status + engine votes, right: BIG next-candle call
            AnimatedVisibility(
                visible = sessionState.showNextCandlePanel && (analysis != null || nextState != null),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                val callLabel = consensus?.callLabel ?: "WAIT"
                val callColor = when (callLabel) {
                    "UP" -> HdNeonGreen
                    "DOWN" -> HdBearishRed
                    else -> HdWaitAmber
                }
                val callBig = when (callLabel) {
                    "UP" -> "UP \u25B2"
                    "DOWN" -> "DOWN \u25BC"
                    else -> "WAIT"
                }
                val callCaption = when {
                    consensus == null -> "NEXT CANDLE"
                    consensus.confirmed -> "NEXT CANDLE \u2022 TAKE"
                    else -> "NEXT CANDLE \u2022 NO TRADE"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .background(Color(0xFF0A1610), RoundedCornerShape(6.dp))
                        .border(0.6.dp, callColor.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "NEXT CANDLE \u2022 ${nextState?.predictionType?.label ?: "PROVISIONAL"}",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 7.sp,
                            color = HdCyberMint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = nextState?.currentCandleStatus ?: "1M",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 7.sp,
                            color = HdTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val voteLine = consensus?.votes?.joinToString(" ") { v ->
                            val arrow = when (v.direction) {
                                SignalDirection.UP -> "\u25B2"
                                SignalDirection.DOWN -> "\u25BC"
                                SignalDirection.WAIT -> "-"
                            }
                            "${v.source}$arrow"
                        } ?: "--"
                        Text(
                            text = voteLine,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            color = HdTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = callBig,
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp,
                            color = callColor,
                            maxLines = 1
                        )
                        Text(
                            text = callCaption,
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 6.sp,
                            color = callColor,
                            maxLines = 1
                        )
                    }
                }
            }

            // Concise Bengali Explanation
            val displayMessage = when {
                !sessionState.latestError.isNullOrBlank() -> sessionState.latestError!!
                analysis != null && analysis.bengaliExplanation.isNotBlank() -> analysis.bengaliExplanation
                else -> "চার্ট স্ক্যান করতে ANALYZE চাপুন"
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = displayMessage,
                fontSize = 8.5.sp,
                lineHeight = 11.sp,
                color = HdTextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = onOpenFullAnalysis != null) { onOpenFullAnalysis?.invoke() }
            )

            Spacer(modifier = Modifier.height(5.dp))

            // V9.5: WIN / LOSS tap (only while a confirmed call is waiting for its result)
            if (sessionState.pendingCall != null && onWin != null && onLoss != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    CompactActionChip(
                        label = "\u2714 WIN",
                        accent = HdNeonGreen,
                        onClick = onWin,
                        tag = "btn_win",
                        modifier = Modifier.weight(1f)
                    )
                    CompactActionChip(
                        label = "\u2718 LOSS",
                        accent = HdBearishRed,
                        onClick = onLoss,
                        tag = "btn_loss",
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
            }

            // 3 Clean Action Chips: ANALYZE | NEXT CANDLE | EXPLAIN
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactActionChip(
                    label = "ANALYZE",
                    accent = HdNeonGreen,
                    onClick = onAnalyze,
                    tag = "btn_analyze",
                    modifier = Modifier.weight(1f)
                )
                CompactActionChip(
                    label = "NEXT CANDLE",
                    accent = HdCyberMint,
                    onClick = onToggleNextCandle,
                    tag = "btn_next_candle",
                    modifier = Modifier.weight(1.25f)
                )
                CompactActionChip(
                    label = if (sessionState.isExplainingAi) "AI..." else "EXPLAIN",
                    accent = HdWaitAmber,
                    icon = Icons.Default.VolumeUp,
                    onClick = onExplainBengali,
                    tag = "btn_explain_bn",
                    modifier = Modifier.weight(1.05f)
                )
            }
        }
    }
}

@Composable
private fun MetaLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 7.sp,
            color = HdTextSecondary
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 7.sp,
            color = HdTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp)
        )
    }
}

@Composable
private fun CompactActionChip(
    label: String,
    accent: Color,
    tag: String,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(5.dp),
        color = accent.copy(alpha = 0.16f),
        border = BorderStroke(0.7.dp, accent.copy(alpha = 0.6f)),
        modifier = modifier.testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(9.dp)
                )
                Spacer(modifier = Modifier.width(2.dp))
            }
            Text(
                text = label,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 7.5.sp,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}


private fun secondsToCandleClose(): Int =
    (60 - (System.currentTimeMillis() / 1000 % 60)).toInt()

/** Seconds until the current 1m candle closes (= when the next candle opens). */
@Composable
private fun CandleCountdown() {
    var remaining by remember { mutableStateOf(secondsToCandleClose()) }
    LaunchedEffect(Unit) {
        while (true) {
            val v = secondsToCandleClose()
            if (v != remaining) remaining = v
            // sleep until the next whole second (one tiny recomposition per second)
            delay(1000L - (System.currentTimeMillis() % 1000L) + 5L)
        }
    }
    val color = when {
        remaining <= 5 -> HdBearishRed
        remaining <= 10 -> HdWaitAmber
        else -> HdTextSecondary
    }
    Text(
        text = "\u23F1 NEXT CANDLE IN ${remaining}s",
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 8.sp,
        color = color,
        maxLines = 1
    )
}
