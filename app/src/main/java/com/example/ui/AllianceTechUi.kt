package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import com.example.data.AllianceNode
import com.example.data.AllianceTechState
import com.example.data.PlayerEmpire
import com.example.data.formatCompact
import com.example.data.formatCountdown
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ForgedIron
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WeatheredAsh

private fun fmt(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else "%.1f".format(v)

/** Alliance Tech (part 66): members donate, officers and the leader research. */
@Composable
fun AllianceTechScreen(
    empire: PlayerEmpire, state: AllianceTechState?, nowMs: Long,
    onLoad: () -> Unit, onDonate: (AllianceNode, Boolean) -> Unit, onResearch: (AllianceNode) -> Unit, onOpenShop: () -> Unit, onDismiss: () -> Unit
) {
    LaunchedEffect(Unit) { onLoad() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = ForgedIron, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.padding(14.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Alliance Tech", color = CrownGold, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = onOpenShop, border = BorderStroke(1.dp, CrownGold), modifier = Modifier.testTag("atech_shop")) { Text("🏅 Shop", color = CrownGold) }
                    Spacer(Modifier.width(6.dp))
                    OutlinedButton(onClick = onDismiss, border = BorderStroke(1.dp, CrownGold)) { Text("Close", color = CrownGold) }
                }
                val st = state ?: AllianceTechState()
                Text("🏅 ${"%,d".format(st.honorCoins)} Honor Coins • donations ${st.charges}/${AllianceTechState.MAX_CHARGES}" +
                    (if (st.charges < AllianceTechState.MAX_CHARGES && st.nextChargeMs > nowMs) " • +1 in ${formatCountdown(st.nextChargeMs - nowMs)}" else ""),
                    color = ParchmentIvory, fontSize = 13.sp)
                Text("Donate 5K Food, 5K Wood, 1K Stone (100 XP, 600 coins) or 💎 20 (300 XP, 1,800 coins). Officers and the leader research a full tech. " +
                    "Helps give 30 coins, joining a rally 500.", color = WeatheredAsh, fontSize = 11.sp)
                AllianceNode.BRANCHES.forEach { br ->
                    Text(br.uppercase(), color = CrownGold, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.padding(top = 6.dp))
                    st.nodes.filter { it.node.branch == br }.forEach { n ->
                        Column(Modifier.fillMaxWidth().background(Color(0x22FFFFFF), RoundedCornerShape(10.dp))
                            .border(BorderStroke(1.dp, if (n.full) CrownGold else Color(0x22FFFFFF)), RoundedCornerShape(10.dp)).padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val nArt = namedArt("tech_${n.node.name.lowercase()}")
                            androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                if (nArt != 0) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(nArt), null, modifier = Modifier.size(40.dp).padding(end = 6.dp))
                                Text((if (nArt != 0) "" else "${n.node.icon} ") + "${n.node.title} • Lv ${n.level}/${n.max}", color = ParchmentIvory, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                            Text(n.node.what + ": " + (if (n.level > 0) "+${fmt(n.value)}${n.node.unit}" else "none yet") +
                                (if (!n.maxed) " → +${fmt(n.next)}${n.node.unit}" else " (max)") +
                                (if (n.node.needsTurf) " • works once territory banners arrive" else ""), color = WeatheredAsh, fontSize = 11.sp)
                            if (!n.maxed) {
                                LinearProgressIndicator(progress = { n.progress }, modifier = Modifier.fillMaxWidth(), color = CrownGold)
                                Text("${formatCompact(n.xp)} / ${formatCompact(n.need ?: 0)} XP", color = WeatheredAsh, fontSize = 11.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (n.full) {
                                        OutlinedButton(onClick = { onResearch(n.node) }, enabled = st.canResearch, modifier = Modifier.weight(1f).testTag("atech_research_${n.node.name}")) {
                                            Text(if (st.canResearch) "Research" else "Officers research", fontSize = 12.sp)
                                        }
                                    } else {
                                        val canRes = empire.food >= AllianceTechState.RES_FOOD && empire.timber >= AllianceTechState.RES_WOOD && empire.stone >= AllianceTechState.RES_STONE
                                        OutlinedButton(onClick = { onDonate(n.node, false) }, enabled = st.charges > 0 && canRes, modifier = Modifier.weight(1f).testTag("atech_donate_${n.node.name}")) {
                                            Text("Donate", fontSize = 12.sp)
                                        }
                                        OutlinedButton(onClick = { onDonate(n.node, true) }, enabled = st.charges > 0 && empire.gems >= AllianceTechState.GEMS, modifier = Modifier.weight(1f)) {
                                            Text("💎 20", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
