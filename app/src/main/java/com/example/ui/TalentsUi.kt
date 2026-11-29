package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.Lord
import com.example.data.LordTalent
import com.example.data.PlayerEmpire
import com.example.data.TalentBranch
import com.example.data.formatCompact
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ParchmentIvory

private val TGold = Color(0xFFF1DFAE)
private val TDim = Color(0xFFBDB3A0)
private val TPanel = Color(0xFF221810)
private val WarRed = Color(0xFFE0604F)
private val EcoGreen = Color(0xFF6CC27A)

/** Lord talents (from Iron Crown): level from honor, 2 points per level, War and Economy trees. */
@Composable
fun TalentsScreen(empire: PlayerEmpire, onLearn: (LordTalent) -> Unit, onReset: () -> Unit, onDismiss: () -> Unit) {
    val level = Lord.level(empire.honor)
    val free = Lord.pointsFree(empire)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A120B), Color(0xFF070504))))) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(Color(0xFF4A3520), Color(0x004A3520))))
                        .padding(start = 18.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("LORD TALENTS", color = TGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 24.sp,
                        modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Close", tint = CrownGold, modifier = Modifier.size(30.dp)) }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // level card
                    Surface(color = TPanel, border = BorderStroke(1.dp, CrownGold.copy(alpha = 0.5f)), shape = RoundedCornerShape(10.dp)) {
                        Column(Modifier.padding(12.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Lord Level $level", color = TGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp, modifier = Modifier.weight(1f))
                                Text("$free point${if (free == 1L) "" else "s"} to spend", color = if (free > 0) EcoGreen else TDim, fontSize = 14.sp)
                            }
                            if (level < Lord.MAX_LEVEL) {
                                val lo = Lord.honorForLevel(level); val hi = Lord.honorForLevel(level + 1)
                                LinearProgressIndicator(
                                    progress = { ((empire.honor - lo).toFloat() / (hi - lo).coerceAtLeast(1)).coerceIn(0f, 1f) },
                                    color = CrownGold, trackColor = Color(0xFF3A2E22),
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                                )
                                Text("Honor ${formatCompact(empire.honor)} / ${formatCompact(hi)} for level ${level + 1} (+2 points)",
                                    color = TDim, fontSize = 12.sp)
                            } else Text("Highest lord level reached.", color = TDim, fontSize = 12.sp)
                            Text("Earn honor by fighting, gathering, research and daily quests.", color = TDim, fontSize = 12.sp)
                        }
                    }
                    TalentBranch.entries.forEach { br ->
                        val accent = if (br == TalentBranch.WAR) WarRed else EcoGreen
                        Text(br.title.uppercase(), color = accent, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                            modifier = Modifier.padding(top = 6.dp))
                        LordTalent.entries.filter { it.branch == br }.forEach { t -> TalentRow(t, empire, free, accent, onLearn) }
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = onReset,
                        enabled = Lord.pointsSpent(empire) > 0 && empire.gold >= Lord.RESET_GOLD,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Reset all talents • ${formatCompact(Lord.RESET_GOLD)} Gold", color = TGold) }
                }
            }
        }
    }
}

@Composable
private fun TalentRow(t: LordTalent, empire: PlayerEmpire, free: Long, accent: Color, onLearn: (LordTalent) -> Unit) {
    val rank = Lord.rank(empire, t)
    val maxed = rank >= LordTalent.MAX_RANK
    Surface(color = TPanel, border = BorderStroke(1.dp, accent.copy(alpha = if (rank > 0) 0.7f else 0.25f)), shape = RoundedCornerShape(10.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0xFF3A2A18)), contentAlignment = Alignment.Center) {
                Text(t.icon, fontSize = 22.sp)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(t.title, color = ParchmentIvory, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("+${t.perRank}% ${t.effect} per rank", color = TDim, fontSize = 12.sp)
                Text("Rank $rank / ${LordTalent.MAX_RANK}" + if (rank > 0) "  •  now +${rank * t.perRank}%" else "",
                    color = accent, fontSize = 12.sp)
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { onLearn(t) }, enabled = !maxed && free > 0,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF140C06),
                    disabledContainerColor = Color(0xFF2E261E), disabledContentColor = Color(0xFF7A6E60)),
                modifier = Modifier.width(64.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
            ) { Text(if (maxed) "MAX" else "+1", fontWeight = FontWeight.Bold) }
        }
    }
}
