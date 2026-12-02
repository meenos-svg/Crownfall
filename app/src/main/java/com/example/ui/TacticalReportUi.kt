package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.RoundEventKind
import com.example.data.Side
import com.example.data.StackReport
import com.example.data.TacticalReport
import com.example.data.RowClass
import com.example.data.formatTactical
import kotlinx.coroutines.delay

// The tactical report's own dark palette (part 110)
private val Obsidian = Color(0xFF121318)
private val Slate = Color(0xFF1B1D24)
private val SlateHi = Color(0xFF252833)
private val Bronze = Color(0xFFC69C53)
private val Ink = Color(0xFFE8E2D4)
private val Dim = Color(0xFF9A958A)
private val Emerald = Color(0xFF3FBF7F)
private val Crimson = Color(0xFFD2463C)
private val Amber = Color(0xFFE0A030)
private val Teal = Color(0xFF3AB7A8)
private val Violet = Color(0xFF9B6BFF)
private val Gold = Color(0xFFF2C14E)
private val AttC = Color(0xFFE0685A)
private val DefC = Color(0xFF5A9BE0)

/**
 * The 4-tab tactical battle report behind "Battle Details": a pinned verdict header, then Tactics / Layers / Replay /
 * Buffs. [me] is the side the reader fought on (or followed). [onClassic] opens the older details page.
 */
@Composable
fun TacticalReportDialog(report: TacticalReport, me: Side, onClassic: () -> Unit, onDismiss: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Obsidian).statusBarsPadding().navigationBarsPadding()) {
            ReportTitleBar("Battle Details", onBack = onDismiss)
            VerdictHeader(report, me)
            val tabs = listOf("Tactics", "Layers", "Replay", "Buffs")
            TabRow(selectedTabIndex = tab, containerColor = Slate, contentColor = Bronze,
                indicator = { pos -> TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(pos[tab]), color = Bronze) }) {
                tabs.forEachIndexed { i, t ->
                    Tab(selected = tab == i, onClick = { tab = i }, modifier = Modifier.testTag("tactical_tab_$i"),
                        text = { Text(t, color = if (tab == i) Bronze else Dim, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1) })
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (tab) {
                    0 -> TacticsTab(report, me, onClassic)
                    1 -> LayersTab(report, me)
                    2 -> ReplayTab(report)
                    else -> BuffsTab(report)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- pinned verdict header

@Composable
private fun VerdictHeader(r: TacticalReport, me: Side) {
    val won = r.winner == me
    val glow = if (won) listOf(Color(0xFF2E5E3A), Color(0xFF6B5320)) else listOf(Color(0xFF5E1E1A), Color(0xFF6B3A1A))
    Column(Modifier.fillMaxWidth().background(Brush.horizontalGradient(glow)).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (won) "VICTORY" else "DEFEAT", color = if (won) Gold else Color(0xFFFF8A70), fontSize = 26.sp,
                fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.weight(1f).testTag("tactical_verdict"))
            TPill("Fought ${r.roundsFought} / 20 Rounds", Bronze)
            Spacer(Modifier.width(6.dp))
            TPill(r.battleType, Ink)
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SideStrip(r, Side.ATTACKER, Modifier.weight(1f))
            SideStrip(r, Side.DEFENDER, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SideStrip(r: TacticalReport, s: Side, modifier: Modifier) {
    val sum = r.summary(s)
    Column(modifier.background(Color(0x66000000), RoundedCornerShape(6.dp)).padding(6.dp)) {
        Text((if (sum.allianceTag.isNotBlank()) "[${sum.allianceTag}] " else "") + sum.lordName,
            color = if (s == Side.ATTACKER) AttC else DefC, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("Power lost -${formatTactical(sum.powerLost)}", color = Ink, fontSize = 12.sp)
        Spacer(Modifier.height(3.dp))
        CasualtyBar(sum.surviving, sum.wounded, sum.dead)
        Text("${formatTactical(sum.surviving)} · ${formatTactical(sum.wounded)} · ${formatTactical(sum.dead)}", color = Dim, fontSize = 11.sp)
    }
}

@Composable
private fun CasualtyBar(surv: Long, wounded: Long, dead: Long) {
    val total = (surv + wounded + dead).coerceAtLeast(1L).toFloat()
    Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(SlateHi)) {
        listOf(surv to Emerald, wounded to Amber, dead to Crimson).forEach { (v, c) ->
            if (v > 0) Box(Modifier.weight(v / total).height(8.dp).background(c))
        }
    }
}

@Composable
private fun TPill(text: String, color: Color, bg: Color = Color(0x55000000)) {
    Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.background(bg, RoundedCornerShape(10.dp)).border(BorderStroke(1.dp, color.copy(alpha = 0.6f)), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp))
}

@Composable
private fun TCard(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Slate, RoundedCornerShape(8.dp)).border(BorderStroke(1.dp, Bronze.copy(alpha = 0.55f)), RoundedCornerShape(8.dp))
        .padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = Bronze, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
        content()
    }
}

// ---------------------------------------------------------------- tab 1: tactics

@Composable
private fun TacticsTab(r: TacticalReport, me: Side, onClassic: () -> Unit) {
    LazyColumn(contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { TimelineCard(r) }
        item { ShieldCard(r) }
        item { SpecialsCard(r) }
        item {
            TCard("Tactical Post-Mortem") {
                r.insights(me).forEach { line ->
                    Row { Text("➤ ", color = Gold, fontSize = 14.sp); Text(line, color = Ink, fontSize = 14.sp) }
                }
            }
        }
        item {
            Text("Classic details: armies, every bonus, why", color = Bronze, fontSize = 13.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onClassic).padding(8.dp).testTag("tactical_classic"))
        }
    }
}

@Composable
private fun TimelineCard(r: TacticalReport) {
    TCard("Frontline Collapse & Meat-Shield Timeline") {
        Side.entries.forEach { s ->
            Text(if (s == Side.ATTACKER) "Attacker" else "Defender", color = if (s == Side.ATTACKER) AttC else DefC, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            (0..2).forEach { row ->
                if (r.rowShare(s, row, 0) < 0f) return@forEach
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("R$row ${RowClass.ofRow(row).label}", color = Dim, fontSize = 11.sp, modifier = Modifier.width(78.dp))
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (rd in 1..r.roundsFought) {
                            val v = r.rowShare(s, row, rd)
                            Box(Modifier.weight(1f).height(12.dp).clip(RoundedCornerShape(2.dp)).background(when {
                                v < 0f -> SlateHi
                                v == 0f -> Crimson
                                v < 0.5f -> Amber
                                else -> Emerald
                            }))
                        }
                    }
                }
            }
            val fc = r.frontCollapse(s)
            if (r.rowShare(s, 1, 0) >= 0f) TPill(
                if (fc == null) "Infantry held all ${r.roundsFought} rounds" else "Frontline collapsed in round $fc",
                if (fc == null) Emerald else Crimson)
        }
        Text("Round 1 → ${r.roundsFought}. Green: over half standing, amber: thinning, red: gone.", color = Dim, fontSize = 11.sp)
    }
}

@Composable
private fun ShieldCard(r: TacticalReport) {
    TCard("Meat-Shield Efficiency & Overkill") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Side.entries.forEach { s ->
                Column(Modifier.weight(1f).background(SlateHi, RoundedCornerShape(6.dp)).padding(8.dp)) {
                    Text(if (s == Side.ATTACKER) "Attacker" else "Defender", color = if (s == Side.ATTACKER) AttC else DefC, fontSize = 12.sp)
                    Text("🛡 ${formatTactical(r.overkill(s))}", color = Teal, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("damage nullified", color = Dim, fontSize = 11.sp)
                }
            }
        }
        Side.entries.forEach { s ->
            val trampled = r.stacks(s).filter { it.wasTrampledMicroLayer }
            if (trampled.isNotEmpty()) {
                Text("⚠ Micro-layer trampled (${if (s == Side.ATTACKER) "attacker" else "defender"})! ${trampled.size} stack${if (trampled.size == 1) " was" else "s were"} " +
                    "below the ${formatTactical(if (s == Side.ATTACKER) r.thresholds.first else r.thresholds.second)}-troop layer threshold, " +
                    "letting 85% of the overkill (${formatTactical(r.spill(s))} total) bleed into the backline.",
                    color = Color(0xFFFFD9A0), fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().background(Color(0x66B8501E), RoundedCornerShape(6.dp))
                        .border(BorderStroke(1.dp, Amber), RoundedCornerShape(6.dp)).padding(8.dp).testTag("tactical_trample_warning"))
            }
        }
    }
}

@Composable
private fun SpecialsCard(r: TacticalReport) {
    val h = r.tacticalHighlights
    TCard("Class Special Performance") {
        Row { Spacer(Modifier.weight(1.6f)); Text("Attacker", color = AttC, fontSize = 11.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f)); Text("Defender", color = DefC, fontSize = 11.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f)) }
        SpecialRow("🐎 Cavalry flank (R1-3)", "kills past the front line", h.cavalryFlankKills)
        SpecialRow("🔮 Mage arcane melt", "armour-pierce bonus damage", h.mageArmorPierceBonusDamage)
        SpecialRow("", "cleave onto the next row", h.mageCleaveDamage)
        SpecialRow("💣 Siege artillery", "backline kills", h.siegeBacklineKills)
        if (h.trapsSmashed > 0) SpecialRow("", "traps smashed", h.trapsSmashed to 0L)
    }
}

@Composable
private fun SpecialRow(title: String, sub: String, v: Pair<Long, Long>) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1.6f)) {
            if (title.isNotEmpty()) Text(title, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(sub, color = Dim, fontSize = 11.sp)
        }
        Text(formatTactical(v.first), color = Ink, fontSize = 14.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        Text(formatTactical(v.second), color = Ink, fontSize = 14.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

// ---------------------------------------------------------------- tab 2: formation & layers

private enum class LayerView(val label: String) { BOTH("Side-by-Side"), ATT("Attacker"), DEF("Defender") }

@Composable
private fun LayersTab(r: TacticalReport, me: Side) {
    var view by remember { mutableStateOf(LayerView.BOTH) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LayerView.entries.forEach { v ->
                val on = v == view
                Text(v.label, color = if (on) Obsidian else Bronze, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) Bronze else Slate)
                        .border(BorderStroke(1.dp, Bronze), RoundedCornerShape(14.dp)).clickable { view = v }.padding(vertical = 6.dp)
                        .testTag("layers_${v.name.lowercase()}"))
            }
        }
        val rows = (0..5).map { row -> row to (r.stacks(Side.ATTACKER).filter { it.rowOrder == row } to r.stacks(Side.DEFENDER).filter { it.rowOrder == row }) }
        LazyColumn(contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            rows.forEach { (row, pair) ->
                val (a, d) = pair
                val traps = row == 0 && r.trapsStart > 0
                if (a.isEmpty() && d.isEmpty() && !traps) return@forEach
                item(key = "h$row") {
                    Text("ROW $row — ${RowClass.ofRow(row).label.uppercase()}" + when (row) { 1 -> " (FRONT)"; 5 -> " (BACK)"; else -> "" },
                        color = Bronze, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
                }
                if (traps) item(key = "traps") { TrapLedger(r) }
                when (view) {
                    LayerView.BOTH -> items((0 until maxOf(a.size, d.size)).toList(), key = { "b$row-$it" }) { i ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.weight(1f)) { a.getOrNull(i)?.let { StackCell(it, r, compact = true) } }
                            Box(Modifier.weight(1f)) { d.getOrNull(i)?.let { StackCell(it, r, compact = true) } }
                        }
                    }
                    LayerView.ATT -> items(a, key = { "a$row-${it.tier}-${it.type}" }) { StackCell(it, r, compact = false) }
                    LayerView.DEF -> items(d, key = { "d$row-${it.tier}-${it.type}" }) { StackCell(it, r, compact = false) }
                }
            }
        }
    }
}

@Composable
private fun TrapLedger(r: TacticalReport) {
    val left = r.trapsLeftByRound.lastOrNull() ?: r.trapsStart
    val gone = r.trapsLeftByRound.indexOfFirst { it == 0L }.takeIf { it >= 0 }?.plus(1)
    Row(Modifier.fillMaxWidth().background(Slate, RoundedCornerShape(6.dp)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("🪤 Wall traps (defender)", color = DefC, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text("${formatTactical(r.trapsStart)} → ${formatTactical(left)}", color = Ink, fontSize = 13.sp)
        Spacer(Modifier.width(6.dp))
        TPill(if (gone != null) "Destroyed R$gone" else if (left == r.trapsStart) "Untouched" else "Held", if (gone != null) Crimson else Teal)
    }
}

@Composable
private fun StackCell(st: StackReport, r: TacticalReport, compact: Boolean) {
    val sideC = if (st.side == Side.ATTACKER) AttC else DefC
    val (tag, tagC) = when {
        st.wasTrampledMicroLayer -> "Trampled (<${formatTactical(if (st.side == Side.ATTACKER) r.thresholds.first else r.thresholds.second)} layer)" to Crimson
        st.untouched -> "Untouched" to Dim
        st.collapsedAtRound != null -> ("Collapsed R${st.collapsedAtRound}" + if (st.overkillAbsorbed > 0) " (Ate ${formatTactical(st.overkillAbsorbed)} Overkill)" else "") to
            (if (st.overkillAbsorbed > 0) Teal else Gold)
        else -> "Held" to Emerald
    }
    Column(Modifier.fillMaxWidth().background(Slate, RoundedCornerShape(6.dp)).border(BorderStroke(1.dp, sideC.copy(alpha = 0.35f)), RoundedCornerShape(6.dp))
        .padding(7.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("T${st.tier}", color = Obsidian, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.background(Bronze, RoundedCornerShape(3.dp)).padding(horizontal = 4.dp))
            Text(" ${st.troopClass.icon} ${if (compact) "" else st.troopClass.label}", color = Ink, fontSize = 13.sp, maxLines = 1)
            Spacer(Modifier.weight(1f))
            Text("⚔ ${formatTactical(st.killsDealt)}", color = Gold, fontSize = 12.sp)
        }
        Text("${formatTactical(st.initialCount)} → ${formatTactical(st.survivingCount)}", color = Ink, fontSize = 13.sp)
        Text("W ${formatTactical(st.woundedCount)} · D ${formatTactical(st.deadCount)}" +
            if (!compact) " · dealt ${formatTactical(st.damageDealt)} · took ${formatTactical(st.damageTaken)}" else "", color = Dim, fontSize = 11.sp)
        Text(tag, color = tagC, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 2)
    }
}

// ---------------------------------------------------------------- tab 3: round replay

@Composable
private fun ReplayTab(r: TacticalReport) {
    val n = r.roundLogs.size.coerceAtLeast(1)
    var round by remember { mutableIntStateOf(1) }
    var playing by remember { mutableStateOf(false) }
    var speed by remember { mutableIntStateOf(1) }
    LaunchedEffect(playing, speed) {
        while (playing) {
            delay(1400L / speed)
            if (round < n) round++ else playing = false
        }
    }
    val snap = r.roundLogs.getOrNull(round - 1)
    LazyColumn(contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepBtn("⏮", "replay_prev") { playing = false; round = (round - 1).coerceAtLeast(1) }
                Text("Round $round / $n", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).testTag("replay_round"))
                StepBtn("⏭", "replay_next") { playing = false; round = (round + 1).coerceAtMost(n) }
                Spacer(Modifier.width(8.dp))
                StepBtn(if (playing) "⏸" else "▶", "replay_play") { if (!playing && round >= n) round = 1; playing = !playing }
                Spacer(Modifier.width(4.dp))
                StepBtn("${speed}x", "replay_speed") { speed = if (speed == 1) 2 else 1 }
            }
            if (n > 1) Slider(value = round.toFloat(), onValueChange = { playing = false; round = it.toInt().coerceIn(1, n) },
                valueRange = 1f..n.toFloat(), steps = (n - 2).coerceAtLeast(0),
                colors = SliderDefaults.colors(thumbColor = Bronze, activeTrackColor = Bronze, inactiveTrackColor = SlateHi))
        }
        item { Battlefield(r, round) }
        item {
            TCard("Round $round") {
                val feed = snap?.feed.orEmpty()
                if (feed.isEmpty()) Text("Both lines traded blows.", color = Dim, fontSize = 13.sp)
                feed.forEach { Row { Text("• ", color = Bronze, fontSize = 13.sp); Text(it, color = Ink, fontSize = 13.sp) } }
            }
        }
        item {
            Text("◆ crimson: cavalry flank   ◆ violet: mage cleave   ◆ amber: siege lob   ◯ gold: shield soaked overkill",
                color = Dim, fontSize = 11.sp)
        }
    }
}

@Composable
private fun StepBtn(t: String, tag: String, onClick: () -> Unit) {
    Box(Modifier.size(38.dp).clip(RoundedCornerShape(6.dp)).background(Slate).border(BorderStroke(1.dp, Bronze), RoundedCornerShape(6.dp))
        .clickable(onClick = onClick).testTag(tag), contentAlignment = Alignment.Center) { Text(t, color = Bronze, fontSize = 15.sp) }
}

/** Column centre (0..10) for a side's row: attacker R5..R1 on the left facing the centre, defender R0..R5 on the right. */
private fun col(side: Side, row: Int): Int = if (side == Side.ATTACKER) 5 - row else 5 + row

/**
 * Both armies as 11 columns of HP bars, with this round's flank, cleave, siege and shield events drawn as arcs.
 * Paths, strokes and text layouts are created once and reused every frame.
 */
@Composable
private fun Battlefield(r: TacticalReport, round: Int) {
    val measurer = rememberTextMeasurer()
    val labelStyle = remember { TextStyle(color = Dim, fontSize = 10.sp, textAlign = TextAlign.Center) }
    val iconStyle = remember { TextStyle(fontSize = 14.sp) }
    val labels = remember(measurer) { (0..5).map { measurer.measure("R$it", labelStyle) } }
    val icons = remember(measurer) { RowClass.entries.map { measurer.measure(it.icon, iconStyle) } }
    val skull = remember(measurer) { measurer.measure("💀", iconStyle) }
    val arc = remember { Path() }
    val head = remember { Path() }
    val arcStroke = remember { Stroke(width = 5f, cap = StrokeCap.Round) }
    val dashStroke = remember { Stroke(width = 4f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))) }
    val ring = remember { Stroke(width = 5f) }
    val fade = remember { Animatable(0f) }
    LaunchedEffect(round) { fade.snapTo(0f); fade.animateTo(1f, tween(650)) }
    val snap = r.roundLogs.getOrNull(round - 1)

    Canvas(Modifier.fillMaxWidth().height(250.dp).background(Slate, RoundedCornerShape(8.dp)).border(BorderStroke(1.dp, Bronze.copy(alpha = 0.5f)), RoundedCornerShape(8.dp))
        .testTag("replay_canvas")) {
        val cw = size.width / 11f
        val top = 70f; val barH = size.height - top - 46f; val barW = cw * 0.46f
        fun cx(side: Side, row: Int) = (col(side, row) + 0.5f) * cw
        // centre line
        drawLine(Bronze.copy(alpha = 0.35f), Offset(5f * cw, 10f), Offset(5f * cw, size.height - 10f), strokeWidth = 2f)
        for (side in Side.entries) for (row in 0..5) {
            val share = r.rowShare(side, row, round)
            if (share < 0f) continue
            val x = cx(side, row)
            val c = if (side == Side.ATTACKER) AttC else DefC
            drawRoundRect(SlateHi, Offset(x - barW / 2, top), Size(barW, barH), CornerRadius(6f))
            val h = barH * share
            drawRoundRect(if (share == 0f) Crimson.copy(alpha = 0.3f) else c.copy(alpha = 0.55f + 0.45f * share),
                Offset(x - barW / 2, top + barH - h), Size(barW, h), CornerRadius(6f))
            val ic = if (share == 0f) skull else icons[row]
            drawText(ic, topLeft = Offset(x - ic.size.width / 2f, top - ic.size.height - 4f), alpha = if (share == 0f) 0.9f else 1f)
            val lb = labels[row]
            drawText(lb, topLeft = Offset(x - lb.size.width / 2f, size.height - 40f))
        }
        // this round's events
        val a = fade.value
        snap?.keyEvents?.forEach { e ->
            val foe = if (e.by == Side.ATTACKER) Side.DEFENDER else Side.ATTACKER
            when (e.kind) {
                RoundEventKind.CAV_FLANK_STRIKE -> arcTo(arc, head, cx(e.by, 2), top, cx(foe, backRow(r, foe, round, 3)), top + 10f, top - 60f, Crimson.copy(alpha = a), arcStroke)
                RoundEventKind.MAGE_CLEAVE -> {
                    val front = frontRow(r, foe, round)
                    arcTo(arc, head, cx(e.by, 3), top + 20f, cx(foe, front), top + 30f, top - 30f, Violet.copy(alpha = a), arcStroke)
                    arcTo(arc, head, cx(foe, front), top + 30f, cx(foe, (front + 1).coerceAtMost(5)), top + 40f, top, Violet.copy(alpha = a * 0.8f), dashStroke)
                }
                RoundEventKind.SIEGE_VOLLEY -> {
                    val tgt = if (foe == Side.DEFENDER && r.rowShare(foe, 0, round) > 0f) 0 else backRow(r, foe, round, 5)
                    arcTo(arc, head, cx(e.by, 5), top, cx(foe, tgt), top + 6f, 4f, Amber.copy(alpha = a), arcStroke)
                }
                RoundEventKind.STACK_WIPED_ABSORBED -> {
                    val x = cx(e.by, frontRow(r, e.by, round - 1))
                    drawCircle(Gold.copy(alpha = a * 0.9f), radius = cw * (0.45f + 0.25f * a), center = Offset(x, top + barH * 0.35f), style = ring)
                }
                else -> {}
            }
        }
    }
}

/** First row with troops on [side] at the start of the round (after round - 1). */
private fun frontRow(r: TacticalReport, side: Side, after: Int): Int =
    (1..5).firstOrNull { r.rowShare(side, it, after.coerceAtLeast(0)) > 0f } ?: 1

/** A back row with troops ([prefer] first, then further forward). */
private fun backRow(r: TacticalReport, side: Side, round: Int, prefer: Int): Int =
    (prefer downTo 1).firstOrNull { r.rowShare(side, it, (round - 1).coerceAtLeast(0)) > 0f } ?: prefer

private fun DrawScope.arcTo(path: Path, head: Path, x0: Float, y0: Float, x1: Float, y1: Float, peak: Float, color: Color, stroke: Stroke) {
    path.reset()
    path.moveTo(x0, y0)
    path.cubicTo(x0 + (x1 - x0) * 0.25f, peak, x0 + (x1 - x0) * 0.75f, peak, x1, y1)
    drawPath(path, color, style = stroke)
    val dir = if (x1 >= x0) 1f else -1f
    head.reset()
    head.moveTo(x1, y1)
    head.lineTo(x1 - dir * 16f, y1 - 14f)
    head.lineTo(x1 - dir * 4f, y1 - 18f)
    head.close()
    drawPath(head, color)
}

// ---------------------------------------------------------------- tab 4: buff convergence

@Composable
private fun BuffsTab(r: TacticalReport) {
    val max = (r.buffs.flatMap { listOf(it.attacker, it.defender) } + r.trapAtk).maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
    LazyColumn(contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        item {
            Row { Text("Attacker", color = AttC, fontSize = 12.sp, modifier = Modifier.weight(1f)); Text("Defender", color = DefC, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f)) }
            Text("Every bonus each side fought with: gear, research, heroes, buildings, VIP and alliance tech combined.", color = Dim, fontSize = 11.sp)
        }
        item { CountCompare("Army march size", r.marchSize.first, r.marchSize.second) }
        items(r.buffs, key = { it.label }) { b -> BuffCompare(b.label, b.attacker, b.defender, max) }
        item { BuffCompare("Trap ATK", 0.0, r.trapAtk, max, leftNa = true) }
        if (r.allianceTech.isNotEmpty()) {
            item { Text("ALLIANCE TECH", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
            val atMax = r.allianceTech.flatMap { listOf(it.attacker, it.defender) }.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
            items(r.allianceTech, key = { "at_" + it.label }) { b -> BuffCompare(b.label, b.attacker, b.defender, atMax) }
        }
    }
}

@Composable
private fun BuffCompare(label: String, a: Double, d: Double, max: Double, leftNa: Boolean = false) {
    Column(Modifier.fillMaxWidth().background(Slate, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 5.dp)) {
        Row {
            Text(if (leftNa) "—" else "+${"%.1f".format(a)}%", color = if (a > d) Gold else Ink, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(label, color = Bronze, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1.4f))
            Text("+${"%.1f".format(d)}%", color = if (d > a) Gold else Ink, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
        Row(Modifier.height(6.dp)) {
            Box(Modifier.weight(1f).height(6.dp), contentAlignment = Alignment.CenterEnd) {
                Box(Modifier.fillMaxWidth((a / max).toFloat().coerceIn(0f, 1f)).height(6.dp).background(AttC, RoundedCornerShape(3.dp)))
            }
            Spacer(Modifier.width(4.dp))
            Box(Modifier.weight(1f).height(6.dp), contentAlignment = Alignment.CenterStart) {
                Box(Modifier.fillMaxWidth((d / max).toFloat().coerceIn(0f, 1f)).height(6.dp).background(DefC, RoundedCornerShape(3.dp)))
            }
        }
    }
}

@Composable
private fun CountCompare(label: String, a: Long, d: Long) {
    val m = maxOf(a, d, 1L).toDouble()
    Column(Modifier.fillMaxWidth().background(Slate, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 5.dp)) {
        Row {
            Text(formatTactical(a), color = Ink, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(label, color = Bronze, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1.4f))
            Text(formatTactical(d), color = Ink, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
        Row(Modifier.height(6.dp)) {
            Box(Modifier.weight(1f).height(6.dp), contentAlignment = Alignment.CenterEnd) {
                Box(Modifier.fillMaxWidth((a / m).toFloat()).height(6.dp).background(AttC, RoundedCornerShape(3.dp)))
            }
            Spacer(Modifier.width(4.dp))
            Box(Modifier.weight(1f).height(6.dp), contentAlignment = Alignment.CenterStart) {
                Box(Modifier.fillMaxWidth((d / m).toFloat()).height(6.dp).background(DefC, RoundedCornerShape(3.dp)))
            }
        }
    }
}
