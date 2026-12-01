package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.IncomingMarch
import com.example.data.formatCompact
import com.example.data.formatCountdown
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ForgedIron
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WeatheredAsh

/** The red early-warning strip under the HUD when something is heading for your castle (part 59). */
@Composable
fun IncomingBanner(list: List<IncomingMarch>, nowEpochMs: Long, onOpen: () -> Unit) {
    val hostile = list.filter { !it.friendly }
    if (hostile.isEmpty()) return
    val next = hostile.minByOrNull { it.arrivesAtMs }!!
    Text(
        "⚠ ${hostile.size} incoming • first in ${formatCountdown(next.arrivesAtMs - nowEpochMs)}" + (next.lord?.let { " • $it" } ?: ""),
        color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp,
        modifier = Modifier.fillMaxWidth().background(Color(0xCCB3261E)).clickable(onClick = onOpen).padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("incoming_banner")
    )
}

@Composable
fun IncomingDialog(list: List<IncomingMarch>, nowEpochMs: Long, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(color = ForgedIron, border = BorderStroke(2.dp, Color(0xFFB3261E)), shape = RoundedCornerShape(12.dp)) {
            Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Early Warning", color = CrownGold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("A taller Watchtower reveals more: lord at Lv 4, kind at 8, size at 12, heroes at 16, exact troops at 20, gear and stats at 24.",
                    color = WeatheredAsh, fontSize = 11.sp)
                if (list.isEmpty()) Text("Nothing is heading your way.", color = ParchmentIvory)
                list.forEach { m ->
                    Column(Modifier.fillMaxWidth().background(Color(0x33B3261E), RoundedCornerShape(8.dp)).padding(10.dp)) {
                        Text((m.kind?.let { k -> when (k) { "RALLY" -> "⚔ Rally"; "SCOUT" -> "👁 Scouts"; "REINFORCE" -> "🤝 Reinforcements"; else -> "⚔ Attack" } } ?: "⚔ March") +
                            " • in ${formatCountdown(m.arrivesAtMs - nowEpochMs)}", color = ParchmentIvory, fontWeight = FontWeight.Bold)
                        Text("From X:${m.x / com.example.data.SERVER_MAP_SCALE} Y:${m.y / com.example.data.SERVER_MAP_SCALE}" +
                            (m.lord?.let { " • " + (if (!m.tag.isNullOrBlank()) "[${m.tag}] " else "") + it } ?: ""), color = WeatheredAsh, fontSize = 12.sp)
                        m.size?.let { Text("Size: ${if (m.troops.isEmpty()) "~" else ""}${formatCompact(it)}", color = WeatheredAsh, fontSize = 12.sp) }
                        if (m.heroes.isNotEmpty()) Text("Heroes: ${m.heroes.joinToString(", ")}", color = WeatheredAsh, fontSize = 12.sp)
                        if (m.troops.isNotEmpty()) Text(m.troops.entries.joinToString(" • ") { "${it.key} ${formatCompact(it.value)}" }, color = WeatheredAsh, fontSize = 12.sp)
                        else if (m.classes.isNotEmpty()) Text("Classes: ${m.classes.joinToString(", ")}", color = WeatheredAsh, fontSize = 12.sp)
                        m.stats?.let { Text(it, color = WeatheredAsh, fontSize = 12.sp) }
                    }
                }
                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Close", color = CrownGold) }
            }
        }
    }
}
