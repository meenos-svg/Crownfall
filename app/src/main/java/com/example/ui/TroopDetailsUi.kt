package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.Army
import com.example.data.Fortifications
import com.example.data.MarchFormation
import com.example.data.PlayerEmpire
import com.example.data.Research
import com.example.data.TroopRoster
import com.example.data.TroopTiers
import com.example.data.TroopType
import com.example.data.WorldMarch
import com.example.data.formatCompact
import kotlin.math.roundToLong

private val DBg = Color(0xFF1A1C22)
private val DPanel = Color(0xFF23262E)
private val DGoldT = Color(0xFFE8C66A)
private val DText = Color(0xFFE6E1D6)
private val DDim = Color(0xFF9A968C)
private val CardBlue = Color(0xFF223A5E)

/** Which order the classes show in. */
private val ORDER = listOf(TroopType.CAVALRY, TroopType.ARCHERS, TroopType.INFANTRY, TroopType.PIKEMEN, TroopType.MAGES, TroopType.SIEGE)

/**
 * Troop Details (the Drill Yard flag): everything you own by class and tier, inside the castle and out on marches.
 * Tap a lower tier with the gold arrow to upgrade it; the bar at the bottom edits march formations I-V.
 */
@Composable
fun TroopDetailsScreen(
    empire: PlayerEmpire, marches: List<WorldMarch>, upkeepPerHour: Double?, onLoadUpkeep: () -> Unit,
    onUpgrade: (TroopType, Int, Int, Long) -> Unit, onSaveFormation: (Int, String, Army?) -> Unit, onDismiss: () -> Unit
) {
    LaunchedEffect(Unit) { onLoadUpkeep() }
    var outside by remember { mutableStateOf(false) }
    var upgrade by remember { mutableStateOf<Triple<TroopType, Int, Long>?>(null) }
    var editSlot by remember { mutableStateOf<Int?>(null) }
    val home = Army.of(empire)
    val mine = marches.filter { it.ownerUid == empire.userId && it.status != "DONE" }
    val outUnits = mine.sumOf { it.infantrySent + it.cavalrySent + it.archersSent + it.siegeSent }
    val wounded = empire.wounded.values.sum()

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(DBg).statusBarsPadding().navigationBarsPadding().testTag("troop_details")) {
            ReportTitleBar("Troop Details", onBack = onDismiss)
            // ---- totals
            Column(Modifier.fillMaxWidth().background(DPanel).padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row {
                    Stat("👥 Total Troops", "%,d".format(home.units + outUnits), Modifier.weight(1f))
                    Stat("🌾 Food upkeep", upkeepPerHour?.let { "%,d/h".format(it.roundToLong()) } ?: "…", Modifier.weight(1f))
                }
                Row {
                    Stat("🥾 Dispatches", "${mine.size}/${Research.marchSlots(empire)}", Modifier.weight(1f))
                    Stat("⛑ Wounded", "${formatCompact(wounded)}/${formatCompact(Fortifications.beds(empire))}", Modifier.weight(1f))
                }
            }
            // ---- tabs
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TabBtn("Troops Inside", !outside, Modifier.weight(1f)) { outside = false }
                TabBtn("Troops Outside", outside, Modifier.weight(1f)) { outside = true }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                if (!outside) {
                    Divider("Troops Inside ${"%,d".format(home.units)}")
                    if (home.isEmpty) Text("No troops at home. Train some at the Barracks, Stables, Archery Range, Mage Spire or Siege Workshop.",
                        color = DDim, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
                    ORDER.filter { home[it] > 0 }.forEach { t ->
                        val top = TroopTiers.tier(empire, t)
                        ClassBar(t, home[t])
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            val tiers = home.tiersOf(t).ifEmpty { listOf(top) }
                            tiers.forEach { tier ->
                                val n = if (home.tiers.containsKey(t)) home.tier(t, tier) else home[t]
                                TierCard(t, tier, n, canUpgrade = tier < top && t != TroopType.PIKEMEN) { upgrade = Triple(t, tier, n) }
                            }
                        }
                    }
                    Divider("Trap: ${"%,d".format(Fortifications.trapsTotal(empire))}/${"%,d".format(Fortifications.trapCapacity(empire))}")
                    Text("Tap a troop with the gold arrow to upgrade it to a higher tier you've unlocked.", color = DDim, fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                } else {
                    Divider("Troops Outside ${"%,d".format(outUnits)}")
                    if (mine.isEmpty()) Text("No armies out right now.", color = DDim, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
                    mine.forEach { m ->
                        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).background(DPanel, RoundedCornerShape(8.dp)).padding(10.dp)) {
                            Text("${if (m.status == "RETURNING") "↩ Returning from" else "⚔ To"} ${m.targetName.ifBlank { m.targetType }}",
                                color = DText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(listOf("Infantry" to m.infantrySent, "Cavalry" to m.cavalrySent, "Archers" to m.archersSent, "Siege" to m.siegeSent)
                                .filter { it.second > 0 }.joinToString(" • ") { "${it.first} ${formatCompact(it.second)}" }.ifBlank { "—" },
                                color = DDim, fontSize = 12.sp)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            // ---- formations
            Row(Modifier.fillMaxWidth().background(DPanel).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("⚙ Formation\nSettings", color = DDim, fontSize = 12.sp, lineHeight = 14.sp, modifier = Modifier.width(78.dp))
                for (slot in 1..5) {
                    val on = empire.marchFormations[slot] != null
                    Box(Modifier.weight(1f).padding(horizontal = 3.dp).size(46.dp).clip(CircleShape)
                        .background(Brush.radialGradient(if (on) listOf(Color(0xFF8A6A2A), Color(0xFF3A2A10)) else listOf(Color(0xFF4A4038), Color(0xFF26221E))))
                        .border(BorderStroke(2.dp, if (on) DGoldT else Color(0xFF6A6050)), CircleShape)
                        .clickable { editSlot = slot }.testTag("formation_$slot"), contentAlignment = Alignment.Center) {
                        Text(MarchFormation.label(slot), color = if (on) DGoldT else DText, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            }
        }
    }
    upgrade?.let { (t, from, n) ->
        UpgradeDialog(t, empire, from = from, top = TroopTiers.tier(empire, t), owned = n,
            onUpgrade = { to, q -> onUpgrade(t, from, to, q); upgrade = null }, onDismiss = { upgrade = null })
    }
    editSlot?.let { slot ->
        FormationEditor(slot, empire, home, onSave = { name, army -> onSaveFormation(slot, name, army); editSlot = null },
            onClear = { onSaveFormation(slot, "", null); editSlot = null }, onDismiss = { editSlot = null })
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = DText, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(value, color = DGoldT, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 10.dp))
    }
}

@Composable
private fun TabBtn(text: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Text(text, color = if (on) Color(0xFF2A2218) else DText, fontSize = 15.sp, textAlign = TextAlign.Center,
        modifier = modifier.clip(RoundedCornerShape(4.dp))
            .background(if (on) Brush.verticalGradient(listOf(Color(0xFFE8DFC8), Color(0xFFBDB29A))) else Brush.verticalGradient(listOf(Color(0xFF4A5A6E), Color(0xFF2E3A4A))))
            .clickable(onClick = onClick).padding(vertical = 10.dp))
}

@Composable
private fun Divider(text: String) {
    Text(text, color = DText, fontSize = 16.sp, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().background(Color(0xFF1E2128)).padding(vertical = 8.dp))
}

@Composable
private fun ClassBar(t: TroopType, n: Long) {
    Text("${troopIcon(t)}  ${t.displayName}   ${"%,d".format(n)}", color = DText, fontSize = 17.sp, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Color(0xFF2A2E38), Color(0xFF353A46), Color(0xFF2A2E38)))).padding(vertical = 8.dp))
}

private fun troopIcon(t: TroopType) = when (t) {
    TroopType.INFANTRY, TroopType.PIKEMEN -> "🛡"; TroopType.CAVALRY -> "🐎"; TroopType.ARCHERS -> "🏹"; TroopType.MAGES -> "🔮"; TroopType.SIEGE -> "🪨"
}

@Composable
private fun TierCard(t: TroopType, tier: Int, n: Long, canUpgrade: Boolean, onUpgrade: () -> Unit) {
    val art = troopArt(t, tier)
    Box(Modifier.width(112.dp).height(150.dp).clip(RoundedCornerShape(6.dp)).background(CardBlue)
        .border(BorderStroke(2.dp, Color(0xFF5A7AA8)), RoundedCornerShape(6.dp))
        .clickable(enabled = canUpgrade, onClick = onUpgrade).testTag("troop_card_${t.name}_$tier")) {
        if (art != 0) Image(painterResource(art), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(104.dp))
        else Box(Modifier.fillMaxWidth().height(104.dp), contentAlignment = Alignment.Center) { Text(troopIcon(t), fontSize = 40.sp) }
        Text(TroopTiers.roman(tier), color = DGoldT, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 15.sp,
            modifier = Modifier.padding(4.dp).clip(CircleShape).background(Color(0xCC1A1C22)).padding(horizontal = 7.dp, vertical = 2.dp))
        if (canUpgrade) Text("⇧", color = Color(0xFF2A1F0A), fontSize = 16.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(26.dp).clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFFFFE08A), Color(0xFFB8862A)))).padding(top = 1.dp))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xE01A2436)).padding(vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(TroopRoster.of(t, tier).name, color = DText, fontSize = 11.sp, maxLines = 1)
            Text("%,d".format(n), color = DGoldT, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Edit formation [slot]: a name and how many of each type and tier it sends. */
@Composable
private fun FormationEditor(slot: Int, empire: PlayerEmpire, home: Army, onSave: (String, Army) -> Unit, onClear: () -> Unit, onDismiss: () -> Unit) {
    val existing = empire.marchFormations[slot]
    val cap = Research.marchCap(empire)
    var name by remember { mutableStateOf(existing?.name ?: "Formation ${MarchFormation.label(slot)}") }
    // one slider per type and tier you own; starts from the saved formation (fitted to what's home)
    val start = remember { existing?.fit(home, null) ?: Army() }
    val picks = remember { mutableStateMapOf<Pair<TroopType, Int>, Long>() }
    val rows = ORDER.flatMap { t -> home.tiersOf(t).ifEmpty { if (home[t] > 0) listOf(TroopTiers.tier(empire, t)) else emptyList() }.map { t to it } }
    LaunchedEffect(Unit) {
        rows.forEach { (t, tier) -> picks[t to tier] = if (start.tiers.containsKey(t)) start.tier(t, tier) else if (tier == rows.first { it.first == t }.second) start[t] else 0L }
    }
    fun have(t: TroopType, tier: Int) = if (home.tiers.containsKey(t)) home.tier(t, tier) else home[t]
    val total = picks.values.sum()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DBg,
        title = { Text("Formation ${MarchFormation.label(slot)}", color = DGoldT, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(name, { name = it.take(20) }, singleLine = true, label = { Text("Name") }, modifier = Modifier.fillMaxWidth().testTag("formation_name"))
                Text("March size ${"%,d".format(total)} / ${"%,d".format(cap)}", color = if (total > cap) Color(0xFFE0786A) else DDim, fontSize = 12.sp)
                if (rows.isEmpty()) Text("Train some troops first.", color = DDim, fontSize = 13.sp)
                rows.forEach { (t, tier) ->
                    val max = have(t, tier).coerceAtLeast(1L)
                    val v = (picks[t to tier] ?: 0L).coerceIn(0L, max)
                    Text("${troopIcon(t)} ${TroopRoster.of(t, tier).name} (T$tier): ${"%,d".format(v)}", color = DText, fontSize = 13.sp)
                    Slider(value = v.toFloat(), onValueChange = { picks[t to tier] = it.roundToLong() }, valueRange = 0f..max.toFloat(),
                        colors = SliderDefaults.colors(thumbColor = DGoldT, activeTrackColor = Color(0xFF3B82F6)), modifier = Modifier.height(28.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Highest first", color = DGoldT, fontSize = 13.sp, modifier = Modifier.clickable {
                        val a = com.example.data.TierPicks.highestFirst(home, cap)
                        rows.forEach { (t, tier) -> picks[t to tier] = if (a.tiers.containsKey(t)) a.tier(t, tier) else if (home.tiers.containsKey(t)) 0L else a[t] }
                    }.padding(6.dp))
                    Text("With meat shields", color = DGoldT, fontSize = 13.sp, modifier = Modifier.clickable {
                        val a = com.example.data.TierPicks.withMeatShields(home, cap)
                        rows.forEach { (t, tier) -> picks[t to tier] = if (a.tiers.containsKey(t)) a.tier(t, tier) else if (home.tiers.containsKey(t)) 0L else a[t] }
                    }.padding(6.dp))
                    Text("None", color = DDim, fontSize = 13.sp, modifier = Modifier.clickable { rows.forEach { picks[it] = 0L } }.padding(6.dp))
                }
            }
        },
        confirmButton = {
            TextButton(enabled = total > 0, onClick = {
                var a = Army()
                rows.forEach { (t, tier) -> val n = picks[t to tier] ?: 0L; if (n > 0) a = a.withTier(t, tier, n) }
                onSave(name, a)
            }, modifier = Modifier.testTag("formation_save")) { Text("Save", color = DGoldT, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            Row {
                if (existing != null) TextButton(onClick = onClear) { Text("Clear", color = Color(0xFFE0786A)) }
                TextButton(onClick = onDismiss) { Text("Cancel", color = DDim) }
            }
        }
    )
}
