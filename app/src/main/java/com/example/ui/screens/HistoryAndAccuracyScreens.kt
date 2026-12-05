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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.AnalysisEntity
import com.example.data.repository.AccuracyStats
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
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    historyList: List<AnalysisEntity>,
    onBack: () -> Unit,
    onMarkOutcome: (String, String) -> Unit,
    onDeleteItem: (String) -> Unit,
    onClearAll: () -> Unit,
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
                Text("PREDICTION HISTORY", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = HdTextPrimary)
                Text("Local Room Database • Screenshot Archive", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = HdCyberMint)
            }
            if (historyList.isNotEmpty()) {
                IconButton(onClick = onClearAll, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear History", tint = HdBearishRed)
                }
            }
        }

        if (historyList.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("No Saved Analyses Yet", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = HdTextPrimary)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Completed live observation analyses and captured chart thumbnails will appear here.",
                    fontSize = 13.sp,
                    color = HdTextSecondary
                )
            }
        } else {
            val fmt = SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault())
            LazyColumn(
                modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(historyList, key = { it.id }) { item ->
                    val dirColor = when (item.signalDirection) {
                        "UP" -> HdNeonGreen
                        "DOWN" -> HdBearishRed
                        else -> HdWaitAmber
                    }
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = HdSurfaceCard),
                        border = BorderStroke(0.9.dp, HdBorderSubtle)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("${item.asset} • ${item.timeframe.uppercase()}", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = HdTextPrimary)
                                    Text("${fmt.format(Date(item.timestampMs))} • ${item.dataQuality}", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = HdTextSecondary)
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = dirColor.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, dirColor)
                                ) {
                                    Text(
                                        text = "${item.signalDirection} (${item.signalDecision})",
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = dirColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            if (!item.screenshotPath.isNullOrBlank() && File(item.screenshotPath).exists()) {
                                Spacer(Modifier.height(8.dp))
                                AsyncImage(
                                    model = File(item.screenshotPath),
                                    contentDescription = "Saved chart screenshot",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(8.dp))
                                )
                            }

                            Spacer(Modifier.height(8.dp))
                            Text(item.summary, fontSize = 12.sp, color = HdTextSecondary)

                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (item.signalDecision == "BUY" || item.signalDecision == "SELL") {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutcomeButton("WON", item.outcome == "WON", HdNeonGreen) { onMarkOutcome(item.id, "WON") }
                                        OutcomeButton("LOST", item.outcome == "LOST", HdBearishRed) { onMarkOutcome(item.id, "LOST") }
                                    }
                                } else {
                                    Text("Observation: ${item.observationSeconds}s", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = HdCyberMint)
                                }

                                IconButton(onClick = { onDeleteItem(item.id) }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = HdTextSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OutcomeButton(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(1.dp, if (selected) accent else HdBorderSubtle),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) accent.copy(alpha = 0.2f) else Color.Transparent
        ),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
        modifier = Modifier.height(32.dp)
    ) {
        Text(label, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (selected) accent else HdTextSecondary)
    }
}

@Composable
fun AccuracyScreen(
    stats: AccuracyStats,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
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
                Text("ACCURACY DASHBOARD", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = HdTextPrimary)
                Text("Real Verified Outcomes Only • Zero Fake Metrics", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = HdCyberMint)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = HdSurfaceCard),
                    border = BorderStroke(1.2.dp, HdNeonGreen.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("EMPIRICAL WIN RATE", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = HdTextSecondary)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stats.winRatePercent?.let { "%.1f%%".format(it) } ?: "NOT YET VALIDATED",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (stats.winRatePercent != null) 38.sp else 20.sp,
                            color = if (stats.winRatePercent != null) HdNeonGreen else HdWaitAmber
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (stats.verifiedOutcomesCount > 0)
                                "Calculated from ${stats.verifiedOutcomesCount} verified directional trades"
                            else
                                "Mark completed BUY/SELL signals as WON or LOST in Prediction History to calibrate accuracy.",
                            fontSize = 12.sp,
                            color = HdTextSecondary
                        )
                    }
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AccuracyTile("WON", stats.wonCount.toString(), HdNeonGreen, Modifier.weight(1f))
                    AccuracyTile("LOST", stats.lostCount.toString(), HdBearishRed, Modifier.weight(1f))
                    AccuracyTile("PENDING", stats.pendingCount.toString(), HdWaitAmber, Modifier.weight(1f))
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AccuracyTile(
                        "BUY WIN RATE",
                        stats.buyWinRatePercent?.let { "%.1f%%".format(it) } ?: "N/A",
                        HdCyberMint,
                        Modifier.weight(1f)
                    )
                    AccuracyTile(
                        "SELL WIN RATE",
                        stats.sellWinRatePercent?.let { "%.1f%%".format(it) } ?: "N/A",
                        HdCyberMint,
                        Modifier.weight(1f)
                    )
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = HdSurfaceElevated),
                    border = BorderStroke(0.9.dp, HdBorderSubtle)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("DISCIPLINE & CAPITAL PROTECTION", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = HdTextPrimary)
                        Spacer(Modifier.height(6.dp))
                        Text("Total Stored Sessions: ${stats.totalAnalyses}", fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = HdTextSecondary)
                        Text("WAIT Decisions (Unclear Markets Avoided): ${stats.waitSignalsCount}", fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = HdWaitAmber)
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onOpenHistory,
                            border = BorderStroke(1.dp, HdNeonGreen),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("VERIFY OUTCOMES IN HISTORY", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, color = HdNeonGreen)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccuracyTile(title: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = HdSurfaceCard),
        border = BorderStroke(0.9.dp, HdBorderSubtle),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp, color = HdTextSecondary)
            Spacer(Modifier.height(4.dp))
            Text(value, fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = color)
        }
    }
}
