package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.BattleDetails
import com.example.data.BattleLog
import com.example.data.BattleWhy
import com.example.data.SimCasualties
import com.example.data.SimDetails
import com.example.data.TroopTiers
import com.example.data.TroopType
import com.example.data.formatCompact

private val WinGreen = Color(0xFF2E7A32)
private val AtkRed = Color(0xFFB03A30)
private val DefBlue = Color(0xFF2E66A8)

private fun pct(v: Double) = (if (v >= 0) "+" else "") + "%.0f".format(v) + "%"

/**
 * A full battle report: who attacked whom and where, plunder, attacker VS defender with kills,
 * why it was won or lost, each side's losses, the armies troop by troop, and every bonus that counted.
 */
@Composable
fun BattleReportScreen(log: BattleLog, myUid: String, starred: Boolean, onStar: () -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    // part 116: a strike on the Ancient Wyrm has its own report
    val wyrmStrike = remember(log) { com.example.data.WyrmStrike.from(log) }
    if (wyrmStrike != null) { WyrmStrikeReport(log, wyrmStrike, onDismiss); return }
    val d = BattleDetails(log.details)
    val harvest = log.battleType == "GATHER"
    val iWon = log.victory
    val iAttacked = log.attackerUid == myUid
    val castle = log.defenderUid.isNotBlank() && d.target == "KINGDOM"
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF14110F)).statusBarsPadding().navigationBarsPadding()) {
            ReportTitleBar(when { harvest -> "Harvest Report"; iWon -> "Battle Victory"; else -> "Battle Defeat" }, onBack = onDismiss)
            ParchmentPage {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    // ---- headline
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                when {
                                    harvest -> "Your troops gathered at ${log.defenderName}."
                                    iAttacked && castle -> "My troops attacked ${tagged(log.defenderTag, log.defenderName)}'s Castle!"
                                    iAttacked -> "My troops attacked ${log.defenderName}!"
                                    else -> "${tagged(log.attackerTag, log.attackerName)} attacked my Castle!"
                                }, color = PaperInk, fontSize = 15.sp
                            )
                            d.defTile?.let { (x, y) -> Text("Battle Position: (X:$x Y:$y)", color = PaperBlue, fontSize = 16.sp) }
                        }
                        ReportActions(starred, onDelete, onStar)
                    }
                    Text(reportStamp(log.createdAt?.toDate()?.time ?: 0L), color = PaperInk, fontSize = 14.sp,
                        modifier = Modifier.align(Alignment.End).padding(end = 16.dp))
                    Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp).height(1.dp).background(Color(0x44000000)))
                    ReportBanner(if (harvest) "banner_harvest" else "banner_battle", com.example.R.drawable.img_battle_crest_1795493493410)

                    // ---- resources
                    TanHeader(if (harvest) "Gathered" else if (d.monster) "Crates Won (in your bag)" else if (iAttacked) "Resources Plundered" else "Resources Lost")
                    PaperPanel {
                        val lost = !iAttacked && !harvest
                        val res = listOf(Triple("🌾", "Food", log.lootFood), Triple("🪵", "Timber", log.lootTimber),
                            Triple("🪨", "Stone", log.lootStone), Triple("🪙", "Gold", log.lootGold))
                        if (lost && res.all { it.third == 0L }) Text(if (iWon) "Your walls held: nothing was taken." else "Nothing was taken (your Storehouse protected it).",
                            color = WinGreen, fontSize = 15.sp, modifier = Modifier.fillMaxWidth().padding(10.dp), textAlign = TextAlign.Center)
                        else res.forEachIndexed { i, (ic, n, v) -> PaperRow(ic, n, (if (lost && v > 0) "-" else "") + "%,d".format(v), shaded = i % 2 == 1) }
                    }
                    // ---- part 138: everything the hunt dropped, and the first-kill bonus
                    if (d.monsterLoot.isNotEmpty() || d.firstKill.isNotEmpty()) {
                        TanHeader("Loot")
                        PaperPanel {
                            (d.monsterLoot.filter { !it.item.startsWith("CRATE_") } + d.firstKill).forEachIndexed { i, x ->
                                PaperRow(com.example.data.Loot.icon(x.item),
                                    (if (x.rarity >= 3) "${com.example.data.Loot.rarityName(x.rarity)} • " else "") + x.label +
                                        (if (x in d.firstKill) " (first kill)" else ""),
                                    "×" + "%,d".format(x.qty), shaded = i % 2 == 1)
                            }
                        }
                    }
                    if (!harvest) {

                    // ---- attacker VS defender
                    VsBar()
                    PaperPanel {
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            SideCard(Modifier.weight(1f), d.attAvatar, tagged(log.attackerTag, log.attackerName), d.attTile,
                                kills = log.defenderLosses, won = log.attackerWon, alignEnd = false)
                            SideCard(Modifier.weight(1f), d.defAvatar, tagged(log.defenderTag, log.defenderName), d.defTile,
                                kills = log.attackerLosses, won = !log.attackerWon, alignEnd = true)
                        }
                    }

                    // ---- both teams (part 106: laid out like other 4X reports)
                    val atkLeft = d.attLeft?.values?.sum() ?: -1L
                    val defLeft = d.defLeft?.values?.sum() ?: -1L
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                        TeamBox(Modifier.weight(1f), "${tagged(log.attackerTag, log.attackerName)}'s team", buildList {
                            add("Kills" to log.defenderLosses); add("Losses" to log.attackerLosses)
                            add("Wounded" to log.attackerWounded); add("Survivors" to atkLeft)
                            if (castle) add("Trap Losses" to 0L)
                        })
                        TeamBox(Modifier.weight(1f), "${tagged(log.defenderTag, log.defenderName)}'s team", buildList {
                            add("Kills" to log.attackerLosses); add("Losses" to log.defenderLosses)
                            add("Wounded" to log.defenderWounded); add("Survivors" to defLeft)
                            if (castle) add("Trap Losses" to log.trapsLost)
                        })
                    }

                    // ---- troop attributes: every bonus, both sides, in one list
                    if (d.present) {
                        TanHeader("Troop Attributes", center = true)
                        PaperPanel {
                            CompareHead(log.attackerName, log.defenderName)
                            val atk = LinkedHashMap<String, Double>().apply { d.attBonus.forEach { (n, v) -> put(n, v) }; d.attDefBonus.forEach { (n, v) -> put(n, v) } }
                            val def = LinkedHashMap<String, Double>().apply { d.defAtkBonus.forEach { (n, v) -> put(n, v) }; d.defBonus.forEach { (n, v) -> put(n, v) } }
                            (atk.keys + def.keys).distinct().forEachIndexed { i, n ->
                                val a = atk[n]; val b = def[n]
                                CompareRow(n, a?.let { pct(it) } ?: "—", b?.let { pct(it) } ?: "—", shaded = i % 2 == 1,
                                    dimA = (a ?: 0.0) == 0.0, dimB = (b ?: 0.0) == 0.0)
                            }
                            if (!d.bothSides) Text("Older report: only part of each side's bonuses was recorded.",
                                color = PaperDim, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                        if (castle) {
                            TanHeader("Castle Defences", center = true)
                            PaperPanel {
                                BonusRow("Castle Wall Lv ${d.wallLevel}", "+${formatCompact(d.wallPower)}", shaded = false, on = d.wallPower > 0)
                                BonusRow("Keep", "+${formatCompact(d.keepPower)}", shaded = true, on = d.keepPower > 0)
                                if (d.traps.isEmpty()) BonusRow("Wall traps", "None", shaded = false, on = false)
                                d.traps.entries.forEachIndexed { i, (t, n) -> BonusRow("${t.icon} ${t.title} ×$n", "+${formatCompact(n * t.defense)}", shaded = i % 2 == 0, on = true) }
                            }
                        }
                    }

                    // ---- everything else (troop by troop, why, round by round) behind one button
                    var detailsOpen by remember { mutableStateOf(false) }
                    GildedButton(text = "Battle Details", onClick = { detailsOpen = true },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 60.dp, vertical = 14.dp).testTag("battle_details_button"))
                    if (detailsOpen) {
                        // part 110: the 4-tab tactical report; the classic page for older battles (or on request)
                        val tactical = remember(log) { com.example.data.TacticalReport.from(log) }
                        var classic by remember { mutableStateOf(false) }
                        if (tactical == null || classic) BattleDetailsDialog(log, d, castle, iWon) { if (tactical == null) detailsOpen = false else classic = false }
                        else TacticalReportDialog(tactical, if (log.attackerWon == iWon) com.example.data.Side.ATTACKER else com.example.data.Side.DEFENDER,
                            onClassic = { classic = true }, onDismiss = { detailsOpen = false })
                    }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

private fun tagged(tag: String, name: String) = if (tag.isNotBlank() && tag !in setOf("NPC", "NODE", "DRAGON")) "($tag)$name" else name

@Composable
private fun VsBar() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(top = 10.dp).height(44.dp)) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight().background(Brush.horizontalGradient(listOf(Color(0xFFB0302A), Color(0xFF7A1E1A)))), contentAlignment = Alignment.CenterStart) {
                Text("Attacker", color = Color.White, fontSize = 18.sp, modifier = Modifier.padding(start = 14.dp))
            }
            Box(Modifier.weight(1f).fillMaxHeight().background(Brush.horizontalGradient(listOf(Color(0xFF1E3A6A), Color(0xFF2E66A8)))), contentAlignment = Alignment.CenterEnd) {
                Text("Defender", color = Color.White, fontSize = 18.sp, modifier = Modifier.padding(end = 14.dp))
            }
        }
        Text("VS", color = Color(0xFFF2C14E), fontSize = 28.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Serif, modifier = Modifier.align(Alignment.Center))
    }
}

@Composable
private fun SideCard(modifier: Modifier, avatar: String, name: String, xy: Pair<Long, Long>?, kills: Long, won: Boolean, alignEnd: Boolean) {
    Row(modifier, horizontalArrangement = if (alignEnd) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Top) {
        if (!alignEnd) { AvatarWin(avatar, won); Spacer(Modifier.width(6.dp)) }
        Column(horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start, modifier = Modifier.weight(1f, fill = false)) {
            Text(name, color = PaperInk, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = if (alignEnd) TextAlign.End else TextAlign.Start)
            if (xy != null) Text("X:${xy.first} Y:${xy.second}", color = PaperBlue, fontSize = 15.sp)
            Text("Kills", color = PaperInk, fontSize = 13.sp)
            Text("%,d".format(kills), color = PaperRed, fontSize = 15.sp)
        }
        if (alignEnd) { Spacer(Modifier.width(6.dp)); AvatarWin(avatar, won) }
    }
}

@Composable
private fun AvatarWin(avatar: String, won: Boolean) {
    Box {
        LordAvatar(avatar = avatar, avatarUrl = null, size = 60.dp)
        if (won) Text("★WIN", color = Color(0xFFF2C14E), fontSize = 13.sp, fontWeight = FontWeight.Black,
            modifier = Modifier.align(Alignment.BottomCenter).background(Color(0xAA000000), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp))
    }
}

/** Red attack vs blue defence, sized by power. */
@Composable
private fun PowerBar(atk: Long, def: Long) {
    val total = (atk + def).coerceAtLeast(1).toFloat()
    Row(Modifier.fillMaxWidth()) {
        Text("⚔ ${formatCompact(atk)}", color = AtkRed, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text("🛡 ${formatCompact(def)}", color = DefBlue, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(14.dp).clip(RoundedCornerShape(7.dp))) {
        Box(Modifier.weight((atk / total).coerceIn(0.03f, 0.97f)).fillMaxHeight().background(AtkRed))
        Box(Modifier.weight((def / total).coerceIn(0.03f, 0.97f)).fillMaxHeight().background(DefBlue))
    }
    Row(Modifier.fillMaxWidth()) {
        Text("Attack power", color = PaperDim, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Text("Defence power", color = PaperDim, fontSize = 11.sp)
    }
}

@Composable
private fun TeamBox(modifier: Modifier, title: String, rows: List<Pair<String, Long>>) {
    Column(modifier.padding(horizontal = 6.dp).padding(top = 10.dp)) {
        Text(title, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Color(0xFFC4AE84), Color(0xFFB59C6E)))).padding(vertical = 8.dp, horizontal = 6.dp))
        Column(Modifier.fillMaxWidth().background(Color(0xFFF2EFE9)).padding(horizontal = 10.dp, vertical = 6.dp)) {
            rows.forEach { (k, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text(k, color = PaperInk, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text(if (v < 0) "?" else "%,d".format(v), color = PaperRed, fontSize = 15.sp)
                }
            }
        }
    }
}

/** "Attacker | stat | Defender" header for the side-by-side panels. */
@Composable
private fun CompareHead(atk: String, def: String) {
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(atk, color = AtkRed, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f))
        Spacer(Modifier.weight(1.2f))
        Text(def, color = DefBlue, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

/** One stat with the attacker's value on the left and the defender's on the right. */
@Composable
private fun CompareRow(label: String, a: String, b: String, shaded: Boolean, dimA: Boolean = false, dimB: Boolean = false) {
    Row(Modifier.fillMaxWidth().background(if (shaded) Color(0xFFE8DCC4) else Color.Transparent).padding(horizontal = 6.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(a, color = if (dimA) PaperDim else AtkRed, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Text(label, color = PaperInk, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1.2f))
        Text(b, color = if (dimB) PaperDim else DefBlue, fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

/** One side's troops: emblem, name, tier, how many fought, lost and are left. */
@Composable
private fun ArmyList(before: Map<TroopType, Long>?, after: Map<TroopType, Long>?, tierOf: (TroopType) -> Int?, tint: Color) {
    if (before == null || before.values.sum() == 0L) {
        Text(if (before == null) "Not recorded" else "No troops", color = PaperDim, fontSize = 14.sp, modifier = Modifier.padding(8.dp))
        return
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Text("Troop", color = PaperDim, fontSize = 12.sp, modifier = Modifier.weight(1.6f))
        Text("Fought", color = PaperDim, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        Text("Lost", color = PaperDim, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
        Text("Left", color = PaperDim, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
    }
    TroopType.entries.filter { (before[it] ?: 0L) > 0 }.forEachIndexed { i, t ->
        val b = before[t] ?: 0L; val a = (after?.get(t) ?: b).coerceAtMost(b)
        Row(Modifier.fillMaxWidth().background(if (i % 2 == 1) Color(0xFFE8DCC4) else Color.Transparent).padding(vertical = 6.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1.6f), verticalAlignment = Alignment.CenterVertically) {
                Text("${troopEmblem(t)} ${t.displayName.substringAfter(" ")}", color = PaperInk, fontSize = 14.sp, maxLines = 1)
                tierOf(t)?.let { Text(" ${TroopTiers.roman(it)}", color = tint, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
            Text("%,d".format(b), color = PaperInk, fontSize = 14.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            Text(if (b > a) "-%,d".format(b - a) else "0", color = if (b > a) PaperRed else PaperDim, fontSize = 14.sp, textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
            Text("%,d".format(a), color = PaperInk, fontSize = 14.sp, textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
        }
    }
}

@Composable
private fun ArmyCell(sent: Long, left: Long, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.End) {
        if (sent == 0L) Text("—", color = PaperDim, fontSize = 14.sp)
        else {
            Text("${formatCompact(sent)} → ${formatCompact(left)}", color = PaperInk, fontSize = 13.sp)
            if (sent > left) Text("-${formatCompact(sent - left)}", color = PaperRed, fontSize = 11.sp)
        }
    }
}

@Composable
private fun BonusRow(label: String, value: String, shaded: Boolean, on: Boolean) {
    Row(Modifier.fillMaxWidth().background(if (shaded) Color(0xFFE8DCC4) else Color.Transparent).padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(value, color = if (on) (if (value.startsWith("-")) PaperRed else WinGreen) else PaperDim, fontSize = 15.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.width(78.dp))
        Text(label, color = if (on) PaperInk else PaperDim, fontSize = 15.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
        Text(if (on) "" else "——", color = PaperDim, fontSize = 14.sp, modifier = Modifier.width(30.dp))
    }
}



private val SurvGreen = Color(0xFF2E7A32)
private val SlightGold = Color(0xFFB07A1E)
private val HospBlue = Color(0xFF2E66A8)
private val DeadRed = Color(0xFFB03A30)

/** Everything a round-by-round battle adds to the report. */
@Composable
private fun SimSections(log: BattleLog, d: BattleDetails, sim: SimDetails, castle: Boolean) {
    // casualties, both sides
    TanHeader("Casualties", center = true)
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CasualtyBox(Modifier.weight(1f), "Attacker", AtkRed, sim.attCasualties(d.attSent))
        CasualtyBox(Modifier.weight(1f), "Defender", DefBlue, sim.defCasualties(d.defBefore))
    }

    // stacked bonuses, attacker bar vs defender bar
    TanHeader("Buff Comparison", center = true)
    PaperPanel {
        CompareHead(log.attackerName, log.defenderName)
        val a = sim.attBuff; val b = sim.defBuff
        BuffBar("Attack %", a.atk, b.atk)
        BuffBar("Defence %", a.def, b.def)
        BuffBar("Health %", a.hp, b.hp)
        BuffBar("Damage dealt %", a.dealt, b.dealt)
        BuffBar("Damage taken reduction %", a.red, b.red + if (castle && sim.wallBefore > 0) 8.0 else 0.0)
        BuffBar("Troop tier strength %", (d.attTier - 1) * 100, (d.defTier - 1) * 100)
        if (castle) Text("Defenders take 8% less damage while their wall stands.", color = PaperDim, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
    }

    // per-troop survival
    TanHeader("Troop Survival", center = true)
    PaperPanel {
        Text("Attacker", color = AtkRed, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        SurvivalBars(d.attSent, sim.attAlive, sim.attKills) { d.attTierOf(it) }
        Spacer(Modifier.height(8.dp))
        Text("Defender", color = DefBlue, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        SurvivalBars(d.defBefore, sim.defAlive, sim.defKills) { d.defTierOf(it) }
    }

    // wall and traps
    if (castle && (sim.wallBefore > 0 || sim.trapsFired > 0 || sim.trapsBroken > 0)) {
        TanHeader("Wall & Traps", center = true)
        PaperPanel {
            CompareRow("Wall HP", "—", "${formatCompact(sim.wallBefore)} → ${formatCompact(sim.wallAfter)}", shaded = false)
            sim.wallFellIn?.let { CompareRow("Wall broken", "Round $it", "—", shaded = true) }
            CompareRow("Trap shots", "—", "%,d".format(sim.trapsFired), shaded = false)
            CompareRow("Trap kills", "—", "%,d".format(sim.trapKills), shaded = true)
            CompareRow("Traps smashed by siege", "%,d".format(sim.trapsBroken), "—", shaded = false)
            sim.wallState?.let { ws ->
                CompareRow("Trap casualties", "—", "%,d".format(ws.trapCasualties), shaded = true)
                CompareRow("Auto-repaired (Rampart ${"%.0f".format(ws.autoRepairPct)}%)", "—", "%,d".format(ws.autoRepairedTraps), shaded = false)
                CompareRow("Broken, to repair", "—", "%,d".format(ws.brokenTotal), shaded = true)
                if (ws.brokenTotal > 0) {
                    CompareRow("Repair cost", "—", listOfNotNull(
                        ws.repairCost.food.takeIf { it > 0 }?.let { "${formatCompact(it)} F" }, ws.repairCost.timber.takeIf { it > 0 }?.let { "${formatCompact(it)} W" },
                        ws.repairCost.stone.takeIf { it > 0 }?.let { "${formatCompact(it)} S" }, ws.repairCost.gold.takeIf { it > 0 }?.let { "${formatCompact(it)} G" }
                    ).joinToString(" "), shaded = false)
                    CompareRow("Repair time", "—", com.example.data.formatCountdown(ws.repairTimeSec * 1000L), shaded = true)
                }
            }
        }
    }

    // the rounds, folded away
    val rounds = sim.rounds
    if (rounds.isNotEmpty()) {
        var open by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(top = 10.dp)
            .background(Brush.horizontalGradient(listOf(Color(0xFFC4AE84), Color(0xFFB59C6E))))
            .clickable { open = !open }.padding(horizontal = 16.dp, vertical = 9.dp).testTag("sim_rounds"),
            verticalAlignment = Alignment.CenterVertically) {
            Text("Round by Round (${rounds.size})", color = Color.White, fontSize = 17.sp, modifier = Modifier.weight(1f))
            Text(if (open) "▲" else "▼  Tap to open", color = Color.White, fontSize = 13.sp)
        }
        if (open) PaperPanel {
            rounds.forEachIndexed { i, r -> RoundRow(r, shaded = i % 2 == 1) }
            Text("Battle seed #${java.lang.Long.toHexString(sim.seed and 0xFFFFFFFFL).uppercase()} — same seed, same battle.",
                color = PaperDim, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun CasualtyBox(modifier: Modifier, title: String, tint: Color, c: SimCasualties) {
    Column(modifier.padding(top = 10.dp).background(Color(0xFFF2EFE9), RoundedCornerShape(6.dp))
        .border(BorderStroke(1.dp, tint.copy(alpha = 0.5f)), RoundedCornerShape(6.dp)).padding(10.dp)) {
        Text("$title Casualties", color = tint, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        listOf(Triple("Survived", c.survived, SurvGreen), Triple("Slightly wounded", c.slight, SlightGold),
            Triple("Hospitalized", c.hospital, HospBlue), Triple("Dead", c.dead, DeadRed)).forEach { (k, v, col) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(k, color = col, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text("%,d".format(v), color = col, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** "+148%   Attack %   +192%" with a bar for each side, sized against the bigger of the two. */
@Composable
private fun BuffBar(label: String, a: Double, b: Double) {
    val top = maxOf(a, b, 1.0)
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(pct(a), color = AtkRed, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(64.dp))
            Text(label, color = PaperInk, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Text(pct(b), color = DefBlue, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(64.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // attacker bar grows from the middle to the left, defender's to the right
            Box(Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFDCD3C2))) {
                Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth((a / top).toFloat().coerceIn(0.02f, 1f)).background(AtkRed))
            }
            Box(Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFDCD3C2))) {
                Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth((b / top).toFloat().coerceIn(0.02f, 1f)).background(DefBlue))
            }
        }
    }
}

@Composable
private fun SurvivalBars(fought: Map<TroopType, Long>?, alive: Map<TroopType, Long>, kills: Map<TroopType, Long>, tierOf: (TroopType) -> Int?) {
    val rows = TroopType.entries.filter { (fought?.get(it) ?: 0L) > 0 }
    if (rows.isEmpty()) { Text("No troops", color = PaperDim, fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp)); return }
    rows.forEach { t ->
        val f = fought?.get(t) ?: 0L; val a = (alive[t] ?: 0L).coerceAtMost(f)
        val frac = if (f == 0L) 0f else a.toFloat() / f
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text((tierOf(t)?.let { "T${TroopTiers.roman(it)} " } ?: "") + t.displayName.substringAfter(" "),
                    color = PaperInk, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("${"%,d".format(a)}/${"%,d".format(f)} alive (${(frac * 100).toInt()}%) · ${formatCompact(kills[t] ?: 0L)} kills",
                    color = PaperDim, fontSize = 12.sp)
            }
            Box(Modifier.fillMaxWidth().padding(top = 3.dp).height(7.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFDCD3C2))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(frac.coerceIn(0.01f, 1f))
                    .background(Brush.horizontalGradient(listOf(Color(0xFFD9A62A), SurvGreen))))
            }
        }
    }
}

@Composable
private fun RoundRow(r: com.example.data.SimRound, shaded: Boolean) {
    Column(Modifier.fillMaxWidth().background(if (shaded) Color(0xFFE8DCC4) else Color.Transparent).padding(horizontal = 6.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("R${r.round}", color = PaperInk, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(38.dp))
            Text("⚔ -${"%,d".format(r.attKills)}", color = AtkRed, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text("🛡 -${"%,d".format(r.defKills)}", color = DefBlue, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text("${formatCompact(r.attAlive)} vs ${formatCompact(r.defAlive)}", color = PaperDim, fontSize = 12.sp)
        }
        if (r.events.isNotEmpty()) {
            // part 53 replay events: one line each
            r.events.filter { it.text.isNotEmpty() }.forEach { e ->
                val icon = when (e.kind) {
                    com.example.data.SimEventKind.FLANK -> "🐎"; com.example.data.SimEventKind.MAGE -> "🔮"
                    com.example.data.SimEventKind.TRAPS -> "🪤"; com.example.data.SimEventKind.BREACH -> "🧱"
                    com.example.data.SimEventKind.HERO -> "⚡"; com.example.data.SimEventKind.SIEGE -> "💥"
                    com.example.data.SimEventKind.SHIELD -> "🛡"; com.example.data.SimEventKind.FRONT -> "⚠"; else -> "•"
                }
                Text("$icon ${e.text}", color = if (e.attacker) AtkRed else DefBlue, fontSize = 11.sp, modifier = Modifier.padding(start = 38.dp))
            }
        } else {
            val notes = buildList {
                if (r.attFlank) add("Attacking cavalry flanked the back rows")
                if (r.defFlank) add("Defending cavalry flanked")
                if (r.wallDamage > 0) add(if (r.wallAfter == 0L) "Wall broken! Traps silenced" else "Wall -${formatCompact(r.wallDamage)} (${formatCompact(r.wallAfter)} left)")
                if (r.trapsFired > 0) add("${r.trapsFired} traps fired")
                if (r.trapsBroken > 0) add("Siege smashed ${r.trapsBroken} traps")
            }
            if (notes.isNotEmpty()) Text(notes.joinToString(" · "), color = PaperDim, fontSize = 11.sp, modifier = Modifier.padding(start = 38.dp))
        }
    }
}

/**
 * Battle Details (part 106): each army troop by troop (sent → survivors, losses), why the battle went as it did, and
 * the round-by-round fight, kept off the report's front page.
 */
@Composable
private fun BattleDetailsDialog(log: BattleLog, d: BattleDetails, castle: Boolean, iWon: Boolean, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF14110F)).statusBarsPadding().navigationBarsPadding()) {
            ReportTitleBar("Battle Details", onBack = onDismiss)
            ParchmentPage {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (d.attSent != null || d.defBefore != null) {
                        TanHeader("Attacker: ${tagged(log.attackerTag, log.attackerName)}", center = true)
                        PaperPanel { ArmyList(d.attSent, d.attLeft, { d.attTierOf(it) }, AtkRed) }
                        TanHeader("Defender: ${tagged(log.defenderTag, log.defenderName)}", center = true)
                        PaperPanel { ArmyList(d.defBefore, d.defLeft, { d.defTierOf(it) }, DefBlue) }
                    }
                    // part 108: every (type, tier) stack, front to back
                    val stacks = d.sim?.stacks.orEmpty()
                    if (stacks.isNotEmpty()) {
                        TanHeader("Troops by Tier", value = "${d.sim?.roundsFought ?: 0} rounds", center = true)
                        PaperPanel { StackTable(stacks) }
                    }
                    TanHeader(if (iWon) "Why You Won" else "Why You Lost", center = true)
                    PaperPanel {
                        PowerBar(log.attackerPower, log.defenderPower)
                        Spacer(Modifier.height(6.dp))
                        BattleWhy.reasons(log).forEach { r ->
                            Row(Modifier.padding(vertical = 3.dp)) {
                                Text("•", color = PaperRed, fontSize = 15.sp, modifier = Modifier.width(14.dp))
                                Text(r, color = PaperInk, fontSize = 14.sp)
                            }
                        }
                    }
                    d.sim?.let { sim -> SimSections(log, d, sim, castle) }
                    if (!d.present) Text("Older report: full details are recorded for battles from now on.", color = PaperDim, fontSize = 12.sp,
                        modifier = Modifier.padding(14.dp))
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

/** Part 108: each side's stacks front to back (T1 before T4): fought, fell, left, kills, overkill soaked. */
@Composable
private fun StackTable(stacks: List<com.example.data.SimStack>) {
    listOf(true, false).forEach { att ->
        val side = stacks.filter { it.attacker == att }
        if (side.isEmpty()) return@forEach
        Text(if (att) "Attacker" else "Defender", color = if (att) AtkRed else DefBlue, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
        Row(Modifier.fillMaxWidth()) {
            listOf("Troop" to 1.6f, "Fought" to 1f, "Fell" to 0.9f, "Left" to 0.9f, "Kills" to 0.9f).forEach { (h, w) ->
                Text(h, color = PaperDim, fontSize = 11.sp, textAlign = if (h == "Troop") TextAlign.Start else TextAlign.End, modifier = Modifier.weight(w))
            }
        }
        side.forEach { st ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${troopEmblem(st.type)} ${st.type.displayName.substringAfter(" ")} ${TroopTiers.roman(st.tier)}" +
                    if (st.soaked > 0) " 🛡" else "", color = PaperInk, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1.6f))
                listOf(st.start to 1f, st.dead to 0.9f, st.left to 0.9f, st.kills to 0.9f).forEachIndexed { i, (v, w) ->
                    Text(formatCompact(v), color = if (i == 1 && v > 0) PaperRed else PaperInk, fontSize = 13.sp, textAlign = TextAlign.End, modifier = Modifier.weight(w))
                }
            }
        }
    }
    Text("🛡 = a front layer that soaked overkill damage (a meat shield).", color = PaperDim, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
}

