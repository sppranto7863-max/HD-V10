package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AcTraderResult
import com.example.domain.model.ConsensusResult
import com.example.domain.model.SignalDirection
import com.example.domain.model.SignalStatus
import com.example.ui.theme.HdBearishRed
import com.example.ui.theme.HdNeonGreen
import com.example.ui.theme.HdWaitAmber
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlin.math.roundToInt

/** Final numbers shown on the overlay gauge (UP% + DOWN% == 100, neutral excluded). */
data class GaugeValues(
    val upPct: Int,
    val downPct: Int,
    /** "UP" / "DOWN" (leaning side) or "WAIT" (no real edge). */
    val callLabel: String,
    /** true = at least 2 engines agree on this call. */
    val confirmed: Boolean,
    /** Small caption under the gauge (e.g. "2/3 UP"). null = default caption. */
    val caption: String? = null
) {
    val upDominant: Boolean get() = upPct >= downPct
}

/**
 * Blend V8.1 up/down (neutral removed) with AC Trader's up/down (70/30).
 * If V8.1 has no numbers, AC's own numbers are used.
 * Circle = the leaning side (UP/DOWN). It is "confirmed" only when V8.1 status is CONFIRMED_*;
 * a gap smaller than 8 points is shown as WAIT (no real edge).
 */
fun buildGaugeValues(
    rawUp: Int?,
    rawDown: Int?,
    status: SignalStatus,
    ac: AcTraderResult?
): GaugeValues {
    val u = rawUp ?: 0
    val d = rawDown ?: 0
    var up = when {
        u + d > 0 -> {
            val norm = 100.0 * u / (u + d)
            if (ac != null) (0.7 * norm + 0.3 * ac.upPct).roundToInt() else norm.roundToInt()
        }
        ac != null -> ac.upPct
        else -> 50
    }.coerceIn(5, 95)
    when (status) {
        SignalStatus.CONFIRMED_UP -> up = maxOf(up, 51)
        SignalStatus.CONFIRMED_DOWN -> up = minOf(up, 49)
        else -> {}
    }
    val down = 100 - up
    val confirmed = status == SignalStatus.CONFIRMED_UP || status == SignalStatus.CONFIRMED_DOWN
    val label = when {
        confirmed -> if (up > down) "UP" else "DOWN"
        kotlin.math.abs(up - down) >= 8 -> if (up > down) "UP" else "DOWN"
        else -> "WAIT"
    }
    return GaugeValues(up, down, label, confirmed)
}

/** V10: gauge numbers come from the 3-way consensus (always consistent with the final call). */
fun ConsensusResult.toGauge(): GaugeValues = GaugeValues(
    upPct = upPct,
    downPct = downPct,
    callLabel = callLabel,
    confirmed = confirmed,
    caption = if (confirmed) "$agree/$total $callLabel \u2022 TAKE" else "$note"
)

@Composable
fun DirectionGauge(
    values: GaugeValues?,
    modifier: Modifier = Modifier
) {
    val dirColor = when (values?.callLabel) {
        "UP" -> HdNeonGreen
        "DOWN" -> HdBearishRed
        else -> HdWaitAmber
    }
    val ringColor = if (values != null && values.confirmed) dirColor else HdWaitAmber
    val upBig = values?.upDominant ?: true
    val upText = values?.let { "${it.upPct}%" } ?: "--"
    val downText = values?.let { "${it.downPct}%" } ?: "--"
    val caption = when {
        values == null -> "NO DATA"
        values.caption != null -> values.caption.orEmpty()
        values.confirmed -> "CONFIRMED"
        values.callLabel == "WAIT" -> "NO EDGE"
        else -> "WEAK \u2022 RISKY"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SideColumn(arrow = "\u25B2", pct = upText, color = HdNeonGreen, big = upBig && values != null)

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(dirColor.copy(alpha = 0.16f), CircleShape)
                    .border(2.dp, ringColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = values?.callLabel ?: "--",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = if ((values?.callLabel?.length ?: 2) > 3) 11.sp else 14.sp,
                    color = dirColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }

            SideColumn(arrow = "\u25BC", pct = downText, color = HdBearishRed, big = !upBig && values != null)
        }
        Text(
            text = caption,
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 7.5.sp,
            color = ringColor,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SideColumn(arrow: String, pct: String, color: Color, big: Boolean) {
    Column(
        modifier = Modifier.width(54.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = arrow,
            fontWeight = FontWeight.Bold,
            fontSize = if (big) 20.sp else 12.sp,
            color = if (big) color else color.copy(alpha = 0.55f)
        )
        Text(
            text = pct,
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = if (big) 22.sp else 12.sp,
            color = if (big) color else color.copy(alpha = 0.55f),
            maxLines = 1
        )
    }
}
