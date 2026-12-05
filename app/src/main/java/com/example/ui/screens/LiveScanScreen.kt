package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AnalysisStage
import com.example.domain.model.LiveSessionState
import com.example.domain.model.ObservationPhase
import com.example.ui.components.HdLogoEmblem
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
fun LiveScanScreen(
    sessionState: LiveSessionState,
    capturedBitmap: Bitmap?,
    hasMediaProjection: Boolean,
    onBack: () -> Unit,
    onRequestScreenShare: () -> Unit,
    onStartScreenScan: () -> Unit,
    onStartLiveFeedScan: () -> Unit,
    onOpenFullAnalysis: () -> Unit,
    modifier: Modifier = Modifier
) {
    val completedCount = sessionState.completedStages.size

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HdObsidianBlack),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header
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
                Text("LIVE SCANNING ENGINE", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = HdTextPrimary)
                Text("HD AI • 15-Stage Real Verification", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = HdCyberMint)
            }
            HdLogoEmblem(size = 44.dp, isScanning = sessionState.phase == ObservationPhase.SCANNING)
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Screen Share Status / Error Banner
            if (sessionState.phase == ObservationPhase.SCREEN_ACCESS_REQUIRED || !hasMediaProjection) {
                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = HdSurfaceCard),
                        border = BorderStroke(1.2.dp, if (sessionState.phase == ObservationPhase.SCREEN_ACCESS_REQUIRED) HdBearishRed else HdWaitAmber)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = if (sessionState.phase == ObservationPhase.SCREEN_ACCESS_REQUIRED)
                                    "SCREEN ACCESS REQUIRED" else "ANDROID SCREEN CAPTURE STANDBY",
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = if (sessionState.phase == ObservationPhase.SCREEN_ACCESS_REQUIRED) HdBearishRed else HdWaitAmber
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Grant MediaProjection screen sharing to capture and analyze external trading apps in real time.",
                                fontSize = 12.sp,
                                color = HdTextSecondary
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = onRequestScreenShare,
                                colors = ButtonDefaults.buttonColors(containerColor = HdNeonGreen, contentColor = HdObsidianBlack),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_grant_screen_share")
                            ) {
                                Icon(Icons.Default.ScreenShare, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("GRANT SCREEN ACCESS", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Scan Actions
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onStartScreenScan,
                        colors = ButtonDefaults.buttonColors(containerColor = HdNeonGreen, contentColor = HdObsidianBlack),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("btn_scan_screen")
                    ) {
                        Icon(Icons.Default.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("SCAN SCREEN", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onStartLiveFeedScan,
                        border = BorderStroke(1.dp, HdCyberMint),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("btn_scan_live_feed")
                    ) {
                        Icon(Icons.Default.Sync, contentDescription = null, tint = HdCyberMint, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("SCAN LIVE API", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = HdCyberMint)
                    }
                }
            }

            // Real Completed Stages Progress
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = HdSurfaceCard),
                    border = BorderStroke(1.dp, HdBorderSubtle)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = sessionState.phase.label,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = HdNeonGreen,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "$completedCount / 15 Completed",
                                fontFamily = JetBrainsMonoFontFamily,
                                color = HdTextPrimary,
                                fontSize = 12.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { completedCount / 15f },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = HdNeonGreen,
                            trackColor = HdSurfaceElevated
                        )
                        if (sessionState.observationElapsedSeconds > 0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Live Observation Elapsed: ${sessionState.observationElapsedSeconds}s (Target: ${sessionState.observationTargetSeconds}s)",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = HdCyberMint
                            )
                        }
                    }
                }
            }

            // Captured Screen Bitmap + Computer Vision Telemetry
            if (capturedBitmap != null) {
                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = HdSurfaceCard),
                        border = BorderStroke(1.dp, HdCyberMint.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("LATEST CAPTURED SCREEN FRAME", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = HdCyberMint)
                            Spacer(modifier = Modifier.height(8.dp))
                            Image(
                                bitmap = capturedBitmap.asImageBitmap(),
                                contentDescription = "Captured trading screen",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            sessionState.latestAnalysis?.visionResult?.let { cv ->
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "CV Detection: Chart=${cv.chartDetected} | Green Cols=${cv.greenCandleColumns} | Red Cols=${cv.redCandleColumns} | Clarity=${(cv.clarityScore * 100).toInt()}%",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    color = HdTextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // 15 Real Analysis Stages List
            items(AnalysisStage.entries) { stage ->
                val isDone = stage in sessionState.completedStages
                val isCurrent = sessionState.currentStage == stage
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = when {
                        isCurrent -> HdNeonGreen.copy(alpha = 0.14f)
                        isDone -> HdSurfaceElevated
                        else -> HdSurfaceCard
                    },
                    border = BorderStroke(
                        0.8.dp,
                        when {
                            isCurrent -> HdNeonGreen
                            isDone -> HdCyberMint.copy(alpha = 0.45f)
                            else -> HdBorderSubtle
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isDone) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = when {
                                isDone -> HdNeonGreen
                                isCurrent -> HdWaitAmber
                                else -> HdTextSecondary
                            },
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "${stage.stepNumber}. ${stage.title}",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = if (isDone || isCurrent) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 13.sp,
                            color = if (isDone || isCurrent) HdTextPrimary else HdTextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = when {
                                isDone -> "DONE"
                                isCurrent -> "ACTIVE"
                                else -> "PENDING"
                            },
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = when {
                                isDone -> HdNeonGreen
                                isCurrent -> HdWaitAmber
                                else -> HdTextSecondary
                            }
                        )
                    }
                }
            }

            if (sessionState.latestAnalysis != null) {
                item {
                    Button(
                        onClick = onOpenFullAnalysis,
                        colors = ButtonDefaults.buttonColors(containerColor = HdCyberMint, contentColor = HdObsidianBlack),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Text("OPEN FULL ANALYSIS PANEL", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
