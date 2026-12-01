package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.PlayerEmpire
import com.example.data.Shield
import com.example.data.ShieldOption
import com.example.data.formatCompact
import com.example.data.formatCountdown
import com.example.ui.theme.ArcaneEmerald
import com.example.ui.theme.GildedHighlight
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WeatheredAsh

/** Peace Shield picker: what's left now, and 8h / 24h / 3-day shields that stack on top. */
@Composable
fun ShieldDialog(empire: PlayerEmpire, nowEpochMs: Long, onActivate: (Int) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF1A2420), Color(0xFF0E1412))), RoundedCornerShape(14.dp))
                .border(BorderStroke(1.dp, ArcaneEmerald.copy(alpha = 0.7f)), RoundedCornerShape(14.dp)).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("🛡 Peace Shield", color = ArcaneEmerald, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            Spacer(Modifier.height(10.dp))
            ShieldOptions(empire, nowEpochMs) { onActivate(it); onDismiss() }
            Spacer(Modifier.height(10.dp))
            Text("Close", color = WeatheredAsh, fontSize = 15.sp,
                modifier = Modifier.clickable(onClick = onDismiss).padding(8.dp).testTag("shield_close"))
        }
    }
}

/** The shield status and buy buttons, used in the dialog and the War Room. */
@Composable
fun ShieldOptions(empire: PlayerEmpire, nowEpochMs: Long, onActivate: (Int) -> Unit) {
    val left = Shield.remainingMs(empire, nowEpochMs)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (left > 0) "Shield active: ${Shield.format(left)} left" else "No shield. Rivals can attack your castle.",
            color = if (left > 0) ArcaneEmerald else Color(0xFFE08A7A), fontSize = 15.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Text("Shields stack on top of each other, up to 30 days. Attacking anyone drops your whole shield.",
            color = WeatheredAsh, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Shield.OPTIONS.forEach { o -> ShieldRow(empire, o, nowEpochMs, onActivate) }
    }
}

@Composable
private fun ShieldRow(e: PlayerEmpire, o: ShieldOption, nowMs: Long, onActivate: (Int) -> Unit) {
    val why = Shield.blocker(e, o, nowMs)
    val total = Shield.endAfter(e, o, nowMs) - nowMs
    Row(
        Modifier.fillMaxWidth().background(Color(0x33FFFFFF), RoundedCornerShape(10.dp))
            .border(BorderStroke(1.dp, if (why == null) ArcaneEmerald.copy(alpha = 0.6f) else Color(0x33FFFFFF)), RoundedCornerShape(10.dp))
            .clickable(enabled = why == null) { onActivate(o.hours) }.padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("shield_${o.hours}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("+${o.label}", color = ParchmentIvory, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(why ?: "Total after: ${Shield.format(total)}", color = if (why == null) WeatheredAsh else Color(0xFFE08A7A), fontSize = 12.sp)
        }
        Spacer(Modifier.width(8.dp))
        Text(if (o.hourglasses > 0) "⌛ ${o.hourglasses}" else "🪙 ${formatCompact(o.gold)}",
            color = if (why == null) GildedHighlight else WeatheredAsh, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}
