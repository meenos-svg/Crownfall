package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.PlayerEmpire
import com.example.data.Research
import com.example.data.ResearchTier
import com.example.data.ResearchType
import com.example.data.formatCompact
import com.example.data.formatCountdown
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ParchmentIvory

private val Gold = Color(0xFFF1DFAE)
private val Green = Color(0xFF5BE38F)
private val Red = Color(0xFFFF6B5E)

/** The Research Academy's research screen: three tiers of research, the current research and its timer. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResearchScreen(
    empire: PlayerEmpire,
    nowEpochMs: Long,
    onStart: (ResearchType) -> Unit,
    onSpeedup: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    var picked by remember { mutableStateOf<ResearchType?>(null) }
    val active = ResearchType.fromRaw(empire.activeResearchKey)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF1A120B), Color(0xFF0E0A07), Color(0xFF070504))))
        ) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(Color(0xFF4A3520), Color(0x004A3520))))
                        .padding(start = 18.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("RESEARCH", color = Gold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 24.sp,
                        modifier = Modifier.weight(1f))
                    Text("Academy Lv ${empire.academyLevel}", color = Color(0xFFBDB3A0), fontFamily = FontFamily.Serif, fontSize = 15.sp)
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Close", tint = CrownGold, modifier = Modifier.size(30.dp)) }
                }

                // what the scholars are working on
                Surface(
                    color = Color(0xFF221810), border = BorderStroke(1.dp, CrownGold.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(14.dp)
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (active == null) {
                            Text("📜", fontSize = 28.sp)
                            Spacer(Modifier.width(10.dp))
                            Text("Your scholars are idle. Pick a research below.", color = Color(0xFFD9CDB5),
                                fontFamily = FontFamily.Serif, fontSize = 15.sp)
                        } else {
                            Text(active.icon, fontSize = 28.sp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                val lv = Research.level(empire, active) + 1
                                Text("${active.title} → Lv $lv", color = ParchmentIvory, fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                val total = Research.durationMs(active, lv).toFloat()
                                val left = (empire.activeResearchEndsAtMs - nowEpochMs).coerceAtLeast(0L)
                                LinearProgressIndicator(
                                    progress = { (1f - left / total).coerceIn(0f, 1f) },
                                    color = Color(0xFF3FA0E8), trackColor = Color(0xFF0B1420),
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).height(8.dp).clip(RoundedCornerShape(4.dp))
                                )
                                Text(formatCountdown(left), color = Gold, fontSize = 13.sp)
                            }
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = Color(0xFFC98A2B), border = BorderStroke(1.dp, Color(0xFFF2C766)), shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.clickable(onClick = onSpeedup)
                            ) {
                                Text("Speed Up", color = Color.White, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                            }
                        }
                    }
                }

                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
                    ResearchTier.entries.forEach { tier ->
                        val locked = empire.academyLevel < tier.reqAcademy
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)) {
                            Box(Modifier.weight(1f).height(1.dp).background(CrownGold.copy(alpha = 0.4f)))
                            Text("  ${tier.label}  ", color = Gold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                            Box(Modifier.weight(1f).height(1.dp).background(CrownGold.copy(alpha = 0.4f)))
                        }
                        Text(
                            if (locked) "Unlocks at Research Academy Lv ${tier.reqAcademy}" else "${Research.tierPercent(empire, tier)}% complete",
                            color = if (locked) Red else Green, fontSize = 13.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                        ) {
                            ResearchType.entries.filter { it.tier == tier }.forEach { r ->
                                ResearchNode(r, empire, locked, active == r) { picked = r }
                            }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }

    picked?.let { r -> ResearchDetail(r, empire, onStart = { onStart(r); picked = null }, onDismiss = { picked = null }) }
}

@Composable
private fun ResearchNode(r: ResearchType, empire: PlayerEmpire, locked: Boolean, running: Boolean, onClick: () -> Unit) {
    val lv = Research.level(empire, r)
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(104.dp).clickable(onClick = onClick)) {
        Box(
            Modifier.size(76.dp).clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFF6A4A26), Color(0xFF241608))))
                .border(3.dp, if (running) Color(0xFF3FA0E8) else if (locked) Color(0xFF6B6255) else Color(0xFFD9A93B), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(r.icon, fontSize = 34.sp, color = if (locked) Color(0x88FFFFFF) else Color.White)
            if (locked) Icon(Icons.Filled.Lock, null, tint = Color(0xFFE0D3B5), modifier = Modifier.size(26.dp))
        }
        Text(r.title.uppercase(), color = ParchmentIvory, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
            fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
        Text("$lv/${ResearchType.MAX_LEVEL}", color = if (lv >= ResearchType.MAX_LEVEL) Green else Gold, fontSize = 13.sp)
    }
}

@Composable
private fun ResearchDetail(r: ResearchType, empire: PlayerEmpire, onStart: () -> Unit, onDismiss: () -> Unit) {
    val lv = Research.level(empire, r)
    val maxed = lv >= ResearchType.MAX_LEVEL
    val cost = Research.cost(r, lv + 1)
    val blocker = Research.blocker(empire, r)
    Dialog(onDismissRequest = onDismiss) {
        Surface(color = Color(0xFF1E150D), border = BorderStroke(2.dp, Color(0xFFB08A55)), shape = RoundedCornerShape(10.dp)) {
            Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(r.icon, fontSize = 44.sp)
                Text(r.title, color = Gold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                Text("Lv $lv/${ResearchType.MAX_LEVEL} • ${r.tier.label}", color = Color(0xFFBDB3A0), fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(r.effect, color = ParchmentIvory, fontFamily = FontFamily.Serif, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Text("+${lv * r.perLevel}%", color = Color(0xFFF2E3B6), fontFamily = FontFamily.Serif, fontSize = 16.sp)
                    if (!maxed) Text(" +${r.perLevel}%", color = Green, fontFamily = FontFamily.Serif, fontSize = 16.sp)
                }
                if (!maxed) {
                    Spacer(Modifier.height(12.dp))
                    Text("COST FOR LV ${lv + 1}", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        CostChip("🌾", cost.food, empire.food)
                        CostChip("🪵", cost.timber, empire.timber)
                        CostChip("🪨", cost.stone, empire.stone)
                        CostChip("🪙", cost.gold, empire.gold)
                    }
                    Text("⏳ ${formatCountdown(Research.durationMs(r, lv + 1))}", color = Color(0xFFD9CDB5), fontSize = 14.sp,
                        modifier = Modifier.padding(top = 8.dp))
                }
                Spacer(Modifier.height(14.dp))
                if (blocker != null) {
                    Text(blocker, color = if (maxed) Green else Red, fontSize = 14.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                }
                GildedButton(
                    text = if (maxed) "Close" else "Research",
                    enabled = maxed || blocker == null,
                    onClick = if (maxed) onDismiss else onStart,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun CostChip(icon: String, need: Long, have: Long) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(icon, fontSize = 18.sp)
        Text(formatCompact(need), color = if (have >= need) ParchmentIvory else Red, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}
