package com.example.ui

import androidx.compose.foundation.background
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
                            d.defXY?.let { (x, y) -> Text("Battle Position: (X:$x Y:$y)", color = PaperBlue, fontSize = 16.sp) }
                        }
                        ReportActions(starred, onDelete, onStar)
                    }
                    Text(reportStamp(log.createdAt?.toDate()?.time ?: 0L), color = PaperInk, fontSize = 14.sp,
                        modifier = Modifier.align(Alignment.End).padding(end = 16.dp))
                    Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp).height(1.dp).background(Color(0x44000000)))
                    ReportBanner(if (harvest) "banner_harvest" else "banner_battle", com.example.R.drawable.img_battle_crest_1795493493410)

                    // ---- resources
                    TanHeader(if (harvest) "Gathered" else if (iAttacked) "Resources Plundered" else "Resources Lost")
                    PaperPanel {
                        val lost = !iAttacked && !harvest
                        val res = listOf(Triple("🌾", "Food", log.lootFood), Triple("🪵", "Timber", log.lootTimber),
                            Triple("🪨", "Stone", log.lootStone), Triple("🪙", "Gold", log.lootGold))
                        if (lost && res.all { it.third == 0L }) Text(if (iWon) "Your walls held: nothing was taken." else "Nothing was taken (your Storehouse protected it).",
                            color = WinGreen, fontSize = 15.sp, modifier = Modifier.fillMaxWidth().padding(10.dp), textAlign = TextAlign.Center)
                        else res.forEachIndexed { i, (ic, n, v) -> PaperRow(ic, n, (if (lost && v > 0) "-" else "") + "%,d".format(v), shaded = i % 2 == 1) }
                    }
                    if (!harvest) {

                    // ---- attacker VS defender
                    VsBar()
                    PaperPanel {
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            SideCard(Modifier.weight(1f), d.attAvatar, tagged(log.attackerTag, log.attackerName), d.attXY,
                                kills = log.defenderLosses, won = log.attackerWon, alignEnd = false)
                            SideCard(Modifier.weight(1f), d.defAvatar, tagged(log.defenderTag, log.defenderName), d.defXY,
                                kills = log.attackerLosses, won = !log.attackerWon, alignEnd = true)
                        }
                    }

                    // ---- why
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
                        if (!d.present) Text("Older report: full details are recorded for battles from now on.", color = PaperDim, fontSize = 12.sp,
                            modifier = Modifier.padding(top = 4.dp))
                    }

                    // ---- each side's losses
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                        TeamBox(Modifier.weight(1f), "${log.attackerName}'s team", listOf(
                            "Kills" to log.defenderLosses, "Losses" to log.attackerLosses, "Wounded" to log.attackerWounded,
                            "Survivors" to (d.attLeft?.values?.sum() ?: -1L)))
                        TeamBox(Modifier.weight(1f), "${log.defenderName}'s team", listOf(
                            "Kills" to log.attackerLosses, "Losses" to log.defenderLosses, "Wounded" to log.defenderWounded,
                            "Survivors" to (d.defLeft?.values?.sum() ?: -1L), "Trap Losses" to log.trapsLost))
                    }

                    // ---- armies troop by troop
                    if (d.attSent != null || d.defBefore != null) {
                        TanHeader("Armies", center = true)
                        PaperPanel {
                            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                                Text("Troop", color = PaperDim, fontSize = 12.sp, modifier = Modifier.weight(1.4f))
                                Text("Attacker", color = AtkRed, fontSize = 12.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                                Text("Defender", color = DefBlue, fontSize = 12.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                            }
                            TroopType.entries.forEachIndexed { i, t ->
                                val as_ = d.attSent?.get(t) ?: 0L; val al = d.attLeft?.get(t) ?: 0L
                                val ds = d.defBefore?.get(t) ?: 0L; val dl = d.defLeft?.get(t) ?: 0L
                                if (as_ == 0L && ds == 0L) return@forEachIndexed
                                Row(Modifier.fillMaxWidth().background(if (i % 2 == 1) Color(0xFFE8DCC4) else Color.Transparent).padding(vertical = 6.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text("${troopEmblem(t)} ${t.displayName.substringAfter(" ")}", color = PaperInk, fontSize = 14.sp, modifier = Modifier.weight(1.4f), maxLines = 1)
                                    ArmyCell(as_, al, Modifier.weight(1f))
                                    ArmyCell(ds, dl, Modifier.weight(1f))
                                }
                            }
                            Text("sent → came back", color = PaperDim, fontSize = 11.sp, modifier = Modifier.align(Alignment.End).padding(top = 2.dp))
                        }
                    }

                    // ---- bonuses
                    if (d.present) {
                        TanHeader("Attack Bonuses", center = true)
                        PaperPanel {
                            d.attBonus.forEachIndexed { i, (n, v) -> BonusRow(n, pct(v), shaded = i % 2 == 1, on = v != 0.0) }
                            BonusRow("Troop tiers", "×${"%.2f".format(d.attTier)}", shaded = false, on = d.attTier > 1.0)
                            BonusRow("Army mix (counters)", pct(log.counterPct.toDouble() * if (log.battleType == "DEFENSE") -1 else 1), shaded = true, on = log.counterPct != 0)
                        }
                        if (castle) {
                            TanHeader("Castle Defences", center = true)
                            PaperPanel {
                                BonusRow("Castle Wall Lv ${d.wallLevel}", "+${formatCompact(d.wallPower)}", shaded = false, on = d.wallPower > 0)
                                BonusRow("Keep", "+${formatCompact(d.keepPower)}", shaded = true, on = d.keepPower > 0)
                                if (d.traps.isEmpty()) BonusRow("Wall traps", "None", shaded = false, on = false)
                                d.traps.entries.forEachIndexed { i, (t, n) -> BonusRow("${t.icon} ${t.title} ×$n", "+${formatCompact(n * t.defense)}", shaded = i % 2 == 0, on = true) }
                                d.defBonus.forEachIndexed { i, (n, v) -> BonusRow("$n (troops)", pct(v), shaded = i % 2 == 1, on = v != 0.0) }
                                BonusRow("Troop tiers", "×${"%.2f".format(d.defTier)}", shaded = false, on = d.defTier > 1.0)
                            }
                        }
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

