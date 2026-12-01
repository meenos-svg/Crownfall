package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.data.Army
import com.example.data.ArenaState
import com.example.data.ExpeditionState
import com.example.data.HeroState
import com.example.data.Heroes
import com.example.data.PlayerEmpire
import com.example.data.formatCompact
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ForgedIron
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WeatheredAsh

private val Win = Color(0xFF5BD17A)
private val Lose = Color(0xFFE0604F)

@Composable
private fun Header(title: String, onDismiss: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = CrownGold, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.weight(1f))
        OutlinedButton(onClick = onDismiss, border = BorderStroke(1.dp, CrownGold)) { Text("Close", color = CrownGold) }
    }
}

/** Hero Vanguard Arena (part 71). */
@Composable
fun ArenaScreen(
    st: ArenaState?, heroes: HeroState, onLoad: () -> Unit, onSetTeam: (List<String>) -> Unit, onFight: (String) -> Unit,
    onBuyTicket: () -> Unit, onClaim: (String) -> Unit, onShop: (String) -> Unit, onDismiss: () -> Unit
) {
    LaunchedEffect(Unit) { onLoad() }
    var picking by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf(listOf<String>()) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = ForgedIron, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.padding(14.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Header("Hero Arena", onDismiss)
                if (st == null) { Text("Loading…", color = WeatheredAsh); return@Column }
                Text("${st.tier} • rating ${st.rating} • rank #${st.rank} • ${st.wins}W ${st.losses}L", color = CrownGold, fontWeight = FontWeight.Bold)
                Text("🎟 ${st.tickets} tickets • 🏟 ${formatCompact(st.coins)} Arena Coins", color = ParchmentIvory, fontSize = 13.sp)
                Text("Five heroes fight, each with 1,000 troops of its class (tier by stars). Nobody is wounded.", color = WeatheredAsh, fontSize = 11.sp)
                Text("Team (front 2, back 3) • power ${formatCompact(st.power)}" + if (!st.saved) " • using your best heroes" else "", color = ParchmentIvory, fontSize = 13.sp)
                Text(st.team.mapIndexed { i, k -> (if (i < 2) "⚔ " else "🏹 ") + (Heroes.def(k)?.name ?: k) }.joinToString("  "), color = ParchmentIvory, fontSize = 12.sp)
                OutlinedButton(onClick = { picking = !picking; pick = st.team }, modifier = Modifier.testTag("arena_team")) { Text(if (picking) "Cancel" else "Change team") }
                if (picking) {
                    Text("Tap up to 5 heroes in order (first 2 are the front row):", color = WeatheredAsh, fontSize = 11.sp)
                    Heroes.ROSTER.filter { heroes.of(it.key).summoned }.forEach { d ->
                        val i = pick.indexOf(d.key)
                        OutlinedButton(onClick = { pick = if (i >= 0) pick - d.key else if (pick.size < ArenaState.TEAM) pick + d.key else pick }, modifier = Modifier.fillMaxWidth()) {
                            Text((if (i >= 0) "${i + 1}. " else "") + d.name + " • " + "★".repeat(heroes.of(d.key).stars), fontSize = 12.sp)
                        }
                    }
                    OutlinedButton(onClick = { onSetTeam(pick); picking = false }, enabled = pick.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Save team") }
                }
                Text("RIVALS", color = CrownGold, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
                st.rivals.forEach { r ->
                    Row(Modifier.fillMaxWidth().background(Color(0x22FFFFFF), RoundedCornerShape(8.dp)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.name + if (r.npc) " (ladder)" else "", color = ParchmentIvory, fontSize = 14.sp)
                            Text("rating ${r.rating} • power ${formatCompact(r.power)}", color = WeatheredAsh, fontSize = 11.sp)
                        }
                        OutlinedButton(onClick = { onFight(r.id) }, enabled = st.tickets > 0, modifier = Modifier.testTag("arena_fight")) { Text("Fight") }
                    }
                }
                if (st.tickets == 0) OutlinedButton(onClick = onBuyTicket, enabled = st.bought < ArenaState.MAX_BUY) { Text("Buy a ticket • 💎 50 (${st.bought}/5 today)") }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { onClaim("DAILY") }, enabled = st.dailyReady, modifier = Modifier.weight(1f)) { Text("Daily coins", fontSize = 12.sp) }
                    OutlinedButton(onClick = { onClaim("WEEKLY") }, enabled = st.weeklyReady, modifier = Modifier.weight(1f)) { Text("Weekly prize", fontSize = 12.sp) }
                }
                ArenaState.TIERS.forEach { (t, at, what) -> Text("$t ($at): $what", color = if (t == st.tier) CrownGold else WeatheredAsh, fontSize = 11.sp) }
                Text("ARENA SHOP • 500 coins", color = CrownGold, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { onShop("LEG_SHARD") }, enabled = st.coins >= ArenaState.SHOP_PRICE, modifier = Modifier.weight(1f)) { Text("Legendary shard", fontSize = 12.sp) }
                    OutlinedButton(onClick = { onShop("EPIC_MAT") }, enabled = st.coins >= ArenaState.SHOP_PRICE, modifier = Modifier.weight(1f)) { Text("Epic material", fontSize = 12.sp) }
                }
                if (st.log.isNotEmpty()) {
                    Text("RECENT", color = CrownGold, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
                    st.log.forEach { l -> Text((if (l.victory) "Won vs " else "Lost vs ") + l.name + " (" + (if (l.delta >= 0) "+" else "") + l.delta + ")",
                        color = if (l.victory) Win else Lose, fontSize = 12.sp) }
                }
            }
        }
    }
}

/** Solo Expedition (part 71). */
@Composable
fun ExpeditionScreen(st: ExpeditionState?, empire: PlayerEmpire, onLoad: () -> Unit, onFight: (Army) -> Unit, onClaimIdle: () -> Unit, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { onLoad() }
    var army by remember { mutableStateOf(Army.of(empire).scaled(0.5f)) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = ForgedIron, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.padding(14.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Header("Expedition", onDismiss)
                if (st == null) { Text("Loading…", color = WeatheredAsh); return@Column }
                Text("Stages cleared: ${st.stage}/${ExpeditionState.LAST}. No stamina, and no troops are lost.", color = ParchmentIvory, fontSize = 13.sp)
                Column(Modifier.fillMaxWidth().background(Color(0x22FFFFFF), RoundedCornerShape(10.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("🎁 Idle chest: ${"%.1f".format(st.idleHours)} / 24 h", color = CrownGold, fontWeight = FontWeight.Bold)
                    Text("Per hour: ${formatCompact(st.xpRate)} hero XP, ${st.medalRate} medals, ${formatCompact(st.goldRate)} Gold (clear higher stages for more)", color = WeatheredAsh, fontSize = 11.sp)
                    OutlinedButton(onClick = onClaimIdle, enabled = st.stage > 0 && st.idleHours >= 1.0 / 6, modifier = Modifier.testTag("exp_idle")) { Text("Claim") }
                }
                if (!st.done) {
                    Text("Stage ${st.stage + 1}" + (if (st.nextBoss) " (boss)" else "") + " • enemy T${st.nextTier}, power ${formatCompact(st.nextPower)}",
                        color = CrownGold, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
                    Text("Enemy: " + st.nextArmy.entries.joinToString(", ") { "${formatCompact(it.value)} ${it.key}" } + ". Bring what counters them.",
                        color = WeatheredAsh, fontSize = 12.sp)
                    if (st.nextBoss) Text("First clear: ${ExpeditionState.bossPrize(st.stage + 1)}", color = Win, fontSize = 12.sp)
                    ArmyPicker(home = Army.of(empire), army = army, onChange = { army = it }, accent = CrownGold, cap = st.marchCap)
                    OutlinedButton(onClick = { onFight(army) }, enabled = army.power > 0, modifier = Modifier.fillMaxWidth().testTag("exp_fight")) { Text("Fight stage ${st.stage + 1}") }
                } else Text("Every stage is cleared!", color = Win)
            }
        }
    }
}
