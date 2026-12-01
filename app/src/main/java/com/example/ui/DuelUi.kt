package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.Duel
import com.example.data.DuelState
import com.example.data.formatCompact
import com.example.data.formatCountdown
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ForgedIron
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WeatheredAsh

/** The weekly Duel (part 70). */
@Composable
fun DuelScreen(st: DuelState?, nowMs: Long, onLoad: () -> Unit, onClaim: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { onLoad() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = ForgedIron, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.padding(14.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Kingdom Duel", color = CrownGold, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = onDismiss, border = BorderStroke(1.dp, CrownGold)) { Text("Close", color = CrownGold) }
                }
                if (st == null) { Text("Loading…", color = WeatheredAsh); return@Column }
                Text(if (st.resultsDay) "Sunday: results. A new Duel starts Monday." else
                    "Day ${st.day}: ${Duel.THEMES[st.day - 1]} • week ends in ${formatCountdown(st.endsAtMs - nowMs)}", color = ParchmentIvory, fontSize = 14.sp)
                Text(st.rivalName?.let { "Your alliance vs [${st.rivalTag}] $it • days won ${st.wins} – ${st.losses}" } ?: "Join an alliance to duel another one.",
                    color = CrownGold, fontSize = 13.sp)
                st.days.forEach { d ->
                    val today = d.day == st.day
                    Column(Modifier.fillMaxWidth().background(Color(if (today) 0xFF2A1E12 else 0xFF181210), RoundedCornerShape(10.dp))
                        .border(BorderStroke(1.dp, if (today) CrownGold else Color(0x33FFFFFF)), RoundedCornerShape(10.dp)).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Day ${d.day}: ${Duel.THEMES[d.day - 1]}" + if (today) " • TODAY" else "", color = if (today) CrownGold else ParchmentIvory,
                            fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
                        if (today) Text(Duel.HOW[d.day - 1], color = WeatheredAsh, fontSize = 11.sp)
                        Text("Your points: ${formatCompact(d.points)}" + (st.rivalTag?.let { " • alliance ${formatCompact(d.ours)} vs ${formatCompact(d.theirs)}" } ?: ""),
                            color = ParchmentIvory, fontSize = 12.sp)
                        LinearProgressIndicator(progress = { (d.points.toFloat() / d.goals.lastOrNull()?.coerceAtLeast(1)!!).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(), color = CrownGold)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            (1..3).forEach { c ->
                                OutlinedButton(onClick = { onClaim(d.day, c) }, enabled = d.ready(c), modifier = Modifier.weight(1f).testTag("duel_${d.day}_$c")) {
                                    Text(if (c in d.chests) "✓" else "🎁 ${formatCompact(d.goals.getOrElse(c - 1) { 0 })}", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
                Duel.CHESTS.forEachIndexed { i, c -> Text("Chest ${i + 1}: $c", color = WeatheredAsh, fontSize = 11.sp) }
            }
        }
    }
}
