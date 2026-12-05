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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.UserSettings
import com.example.ui.theme.HdBorderSubtle
import com.example.ui.theme.HdCyberMint
import com.example.ui.theme.HdNeonGreen
import com.example.ui.theme.HdObsidianBlack
import com.example.ui.theme.HdSurfaceCard
import com.example.ui.theme.HdSurfaceElevated
import com.example.ui.theme.HdTextPrimary
import com.example.ui.theme.HdTextSecondary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: UserSettings,
    onBack: () -> Unit,
    onUpdateObservationTarget: (Long) -> Unit,
    onUpdateContinuousMode: (Boolean) -> Unit,
    onUpdateAutoVoice: (Boolean) -> Unit,
    onUpdateSaveScreenshots: (Boolean) -> Unit,
    onUpdateBadgeSize: (Int) -> Unit,
    voiceStatus: com.example.data.voice.VoiceStatus? = null,
    onCycleVoice: (() -> Unit)? = null,
    onCyclePitch: (() -> Unit)? = null,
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
                Text("HD TRADING PRO SETTINGS", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = HdTextPrimary)
                Text("Observation Discipline • Voice • Overlay", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = HdCyberMint)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = HdSurfaceCard),
                    border = BorderStroke(1.dp, HdBorderSubtle)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("CONTINUOUS LIVE OBSERVATION", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = HdNeonGreen)
                        Spacer(Modifier.height(6.dp))
                        SettingSwitchRow(
                            title = "Enforce 2–5 Min Observation Gate",
                            subtitle = "Requires minimum live candle observation before issuing BUY/SELL.",
                            checked = settings.continuousObservationMode,
                            onCheckedChange = onUpdateContinuousMode
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Observation Window: ${settings.observationTargetSeconds / 60} min (${settings.observationTargetSeconds}s)",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = HdTextPrimary
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(120L to "2 Min (Min)", 180L to "3 Min (Pref)", 300L to "5 Min (Max)").forEach { (sec, label) ->
                                val selected = settings.observationTargetSeconds == sec
                                Surface(
                                    onClick = { onUpdateObservationTarget(sec) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) HdNeonGreen.copy(alpha = 0.2f) else HdSurfaceElevated,
                                    border = BorderStroke(1.dp, if (selected) HdNeonGreen else HdBorderSubtle)
                                ) {
                                    Text(
                                        text = label,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = if (selected) HdNeonGreen else HdTextSecondary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                }
                            }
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
                        Text("BENGALI VOICE & ARCHIVING", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = HdCyberMint)
                        SettingSwitchRow(
                            title = "Auto Bengali Voice Alerts (বাংলা ভয়েস)",
                            subtitle = "Speaks scan start, observation, and setup alerts in Bengali.",
                            checked = settings.autoVoiceEnabled,
                            onCheckedChange = onUpdateAutoVoice
                        )
                        if (voiceStatus != null && onCycleVoice != null && onCyclePitch != null) {
                            Text(
                                "ভয়েস: ${voiceStatus.selectedVoiceName} (${voiceStatus.voiceCount}টা পাওয়া গেছে)",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = HdTextSecondary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    onClick = onCycleVoice,
                                    shape = RoundedCornerShape(8.dp),
                                    color = HdSurfaceElevated,
                                    border = BorderStroke(1.dp, HdCyberMint)
                                ) {
                                    Text(
                                        "ভয়েস বদলাও",
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = HdCyberMint,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                                Surface(
                                    onClick = onCyclePitch,
                                    shape = RoundedCornerShape(8.dp),
                                    color = HdSurfaceElevated,
                                    border = BorderStroke(1.dp, HdNeonGreen)
                                ) {
                                    Text(
                                        "পিচ: ${voiceStatus.pitchLabel}",
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = HdNeonGreen,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                            Text(
                                "কণ্ঠ ভারী লাগলে প্রথমে \"পিচ\" বাড়ান, তারপর \"ভয়েস বদলাও\" চেপে অন্য কণ্ঠ বেছে নিন।",
                                fontSize = 10.sp,
                                color = HdTextSecondary
                            )
                        }
                        SettingSwitchRow(
                            title = "Save Chart Screenshot History",
                            subtitle = "Stores local thumbnails of analyzed chart captures in History.",
                            checked = settings.saveCapturedScreenshots,
                            onCheckedChange = onUpdateSaveScreenshots
                        )
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = HdSurfaceCard),
                    border = BorderStroke(1.dp, HdBorderSubtle)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("FLOATING HD LOGO SIZE: ${settings.overlayBadgeSizeDp} dp", fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = HdTextPrimary)
                        Slider(
                            value = settings.overlayBadgeSizeDp.toFloat(),
                            onValueChange = { onUpdateBadgeSize(it.roundToInt()) },
                            valueRange = 34f..64f,
                            colors = SliderDefaults.colors(
                                thumbColor = HdNeonGreen,
                                activeTrackColor = HdNeonGreen
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = HdTextPrimary)
            Text(subtitle, fontSize = 11.sp, color = HdTextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = HdObsidianBlack,
                checkedTrackColor = HdNeonGreen
            )
        )
    }
}
