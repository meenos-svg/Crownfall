package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.EmbassyEntry
import com.example.data.EmbassyState
import com.example.data.PlayerEmpire
import com.example.data.TradeStatus
import com.example.data.formatCompact
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ParchmentIvory
import kotlin.math.roundToLong

private val Panel = Color(0xFF1E150D)
private val Edge = Color(0xFFB08A55)
private val Dim = Color(0xFFBDB3A0)

/** Send resources to an alliance member (part 51): pick amounts, see the tax and what arrives. */
@Composable
fun TradeDialog(
    empire: PlayerEmpire,
    targetName: String,
    status: TradeStatus,
    onSend: (food: Long, timber: Long, stone: Long, gold: Long) -> Unit,
    onDismiss: () -> Unit
) {
    var food by remember { mutableLongStateOf(0L) }
    var timber by remember { mutableLongStateOf(0L) }
    var stone by remember { mutableLongStateOf(0L) }
    var gold by remember { mutableLongStateOf(0L) }
    val total = food + timber + stone + gold
    Dialog(onDismissRequest = onDismiss) {
        Surface(color = Panel, border = BorderStroke(2.dp, Edge), shape = RoundedCornerShape(10.dp)) {
            Column(Modifier.padding(18.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Send to $targetName", color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text("Tax ${"%.0f".format(status.taxPct)}% (Guild Supply Lines lowers it) • ${formatCompact(status.left)} left to send today",
                    color = Dim, fontSize = 12.sp)
                // each slider stops where the day's limit would be passed
                fun room(own: Long) = (status.left - (total - own)).coerceAtLeast(0L)
                TradeRow("🌾 Food", food, minOf(empire.food, room(food))) { food = it }
                TradeRow("🪵 Timber", timber, minOf(empire.timber, room(timber))) { timber = it }
                TradeRow("🪨 Stone", stone, minOf(empire.stone, room(stone))) { stone = it }
                TradeRow("🪙 Gold", gold, minOf(empire.gold, room(gold))) { gold = it }
                Text("They receive ${formatCompact(status.arrives(food) + status.arrives(timber) + status.arrives(stone) + status.arrives(gold))} " +
                    "of ${formatCompact(total)} sent", color = ParchmentIvory, fontSize = 14.sp)
                Spacer(Modifier.height(4.dp))
                GildedButton(text = "Send", enabled = total > 0, onClick = { onSend(food, timber, stone, gold) },
                    modifier = Modifier.fillMaxWidth().testTag("trade_send"))
            }
        }
    }
}

@Composable
private fun TradeRow(label: String, value: Long, max: Long, onChange: (Long) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(label, color = ParchmentIvory, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text("${formatCompact(value)} / ${formatCompact(max)}", color = Dim, fontSize = 12.sp)
        }
        Slider(
            value = value.coerceAtMost(max).toFloat(),
            onValueChange = { onChange(it.roundToLong().coerceIn(0L, max)) },
            valueRange = 0f..maxOf(max, 1L).toFloat(),
            enabled = max > 0,
            colors = SliderDefaults.colors(thumbColor = CrownGold, activeTrackColor = CrownGold)
        )
    }
}

/** Your castle's Embassy: allies stationed with you (send them home) and your troops abroad (recall them). */
@Composable
fun EmbassyScreen(
    state: EmbassyState,
    help: com.example.data.AllianceHelpActions = com.example.data.AllianceHelpActions(),
    onRecall: (hostId: String, hostName: String) -> Unit,
    onSendHome: (playerId: String, name: String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(color = Panel, border = BorderStroke(2.dp, Edge), shape = RoundedCornerShape(10.dp)) {
            Column(Modifier.padding(18.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Embassy", color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                Text("Allied troops: ${formatCompact(state.used)} / ${formatCompact(state.cap)}", color = ParchmentIvory, fontSize = 15.sp)
                Text("Alliance members can station troops here. They fight beside yours when the castle is attacked. " +
                    "Room grows with the Embassy and Allied Garrisoning research.", color = Dim, fontSize = 12.sp)
                if (help.chests > 0) {
                    GildedButton(text = "Open ${help.chests} alliance chest${if (help.chests == 1L) "" else "s"} 🎁", onClick = help.onOpenChests,
                        modifier = Modifier.fillMaxWidth().testTag("open_chests"))
                }
                Text("ALLIANCE HELP", color = CrownGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                val open = help.canHelp
                if (open.isEmpty()) Text("No allies need help right now.", color = Dim, fontSize = 13.sp)
                open.forEach { r ->
                    Text("${r.playerName} • ${r.label()} • ${r.helps}/${r.maxHelps} helps", color = ParchmentIvory, fontSize = 13.sp)
                }
                if (open.isNotEmpty()) {
                    GildedButton(text = "Help all (${open.size})", onClick = help.onHelpAll, modifier = Modifier.fillMaxWidth().testTag("help_all"))
                }
                help.requests.filter { it.playerId == help.myId }.forEach { r ->
                    Text("Your ${r.label()}: ${r.helps}/${r.maxHelps} helps received", color = Dim, fontSize = 12.sp)
                }
                Text("STATIONED WITH YOU", color = CrownGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (state.guests.isEmpty()) Text("No allied troops yet.", color = Dim, fontSize = 13.sp)
                state.guests.forEach { g -> EmbassyRow(g, "Send home") { onSendHome(g.playerId, g.name) } }
                Text("YOUR TROOPS ABROAD", color = CrownGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (state.stationed.isEmpty()) Text("None. Tap an ally's castle on the map to reinforce it.", color = Dim, fontSize = 13.sp)
                state.stationed.forEach { s -> EmbassyRow(s, "Recall") { onRecall(s.playerId, s.name) } }
                Spacer(Modifier.height(4.dp))
                GildedButton(text = "Close", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun EmbassyRow(e: EmbassyEntry, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(e.name, color = ParchmentIvory, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("${formatCompact(e.count)} troops • " + e.troops.entries.joinToString(", ") { "${formatCompact(it.value)} ${it.key}" },
                color = Dim, fontSize = 11.sp, maxLines = 2)
        }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(onClick = onClick, border = BorderStroke(1.dp, CrownGold)) { Text(action, color = CrownGold, fontSize = 12.sp) }
    }
}
