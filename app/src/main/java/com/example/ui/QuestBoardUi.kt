package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.Activity
import com.example.data.ActivityChest
import com.example.data.ActivityState
import com.example.data.ActivityTask
import com.example.data.Daily
import com.example.data.formatCompact

// Parchment palette for the quest board (part 123)
private val Parch = Color(0xFFECE4D0)
private val ParchEdge = Color(0xFFB5A483)
private val Ink = Color(0xFF4A3B2A)
private val InkDim = Color(0xFF7D6E5A)
private val PtsRed = Color(0xFFB0402A)
private val TrackDark = Color(0xFF5E5A55)
private val FillGold = Color(0xFFE3B341)
private val FillTeal = Color(0xFF2FA3A8)
private val Header = Color(0xFF3A2B1D)

private enum class ChestKind { DAILY, EXQUISITE, WEEKLY }
private data class OpenChest(val kind: ChestKind, val chest: ActivityChest)

/** The quest board: weekly chest, daily points with six chests, Exquisite chests (VIP), and the task cards. */
@Composable
fun DailyQuestBoard(
    st: ActivityState,
    nowMs: Long,
    onClaimDaily: (Int) -> Unit,
    onClaimExquisite: (Int) -> Unit,
    onClaimWeekly: (Int) -> Unit
) {
    var open by remember { mutableStateOf<OpenChest?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        WeeklyCard(st, nowMs) { open = OpenChest(ChestKind.WEEKLY, it) }
        Box(Modifier.fillMaxWidth().background(Header, RoundedCornerShape(6.dp)).padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            Text("Daily Tasks", color = Parch, fontSize = 20.sp, fontFamily = FontFamily.Serif)
        }
        ParchmentCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Current Points: ", color = Ink, fontSize = 17.sp)
                Text("${st.pts}", color = PtsRed, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text("⏳ Ends in: ${clock(Daily.msUntilReset(nowMs))}", color = Ink, fontSize = 13.sp)
            }
            Spacer(Modifier.height(10.dp))
            MilestoneTrack(st) { open = OpenChest(ChestKind.DAILY, it) }
            Spacer(Modifier.height(12.dp))
            Text("Exquisite Chest" + if (st.vip) ":" else ": active VIP 1+ only", color = InkDim, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Activity.EXQUISITE.forEachIndexed { i, c ->
                    val tint = listOf(Color(0xFFB8733A), Color(0xFFB9C4CF), Color(0xFFE8B730))[i]
                    val claimed = c.key in st.exquisite
                    val ready = st.vip && st.pts >= c.key && !claimed
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { open = OpenChest(ChestKind.EXQUISITE, c) }.testTag("exquisite_${c.key}")) {
                        ChestIcon(60.dp, claimed = claimed, ready = ready, ring = tint, locked = !st.vip)
                        Text(c.name, color = Color.White, fontSize = 12.sp,
                            modifier = Modifier.background(Color(0xCC5A4B3A), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
                        Row {
                            Text("Points", color = Ink, fontSize = 13.sp)
                            Text("${c.key}", color = PtsRed, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        TaskGrid(st)
    }
    open?.let { o ->
        val (ready, claimed, need) = when (o.kind) {
            ChestKind.DAILY -> Triple(st.pts >= o.chest.key && o.chest.key !in st.claimed, o.chest.key in st.claimed, "Reach ${o.chest.key} points today.")
            ChestKind.EXQUISITE -> Triple(st.vip && st.pts >= o.chest.key && o.chest.key !in st.exquisite, o.chest.key in st.exquisite,
                if (!st.vip) "Needs active VIP 1 or higher." else "Reach ${o.chest.key} points today.")
            ChestKind.WEEKLY -> Triple(st.weekPts >= o.chest.key * Activity.WEEK_STEP && o.chest.key !in st.weekClaimed &&
                (o.chest.key == 1 || (o.chest.key - 1) in st.weekClaimed), o.chest.key in st.weekClaimed,
                if (o.chest.key > 1 && (o.chest.key - 1) !in st.weekClaimed && st.weekPts >= o.chest.key * Activity.WEEK_STEP)
                    "Open the Lv. ${o.chest.key - 1} chest first." else "Reach ${o.chest.key * Activity.WEEK_STEP} points this week.")
        }
        RewardsDialog(o.chest, st.bracket, ready, claimed, need,
            onClaim = {
                when (o.kind) {
                    ChestKind.DAILY -> onClaimDaily(o.chest.key)
                    ChestKind.EXQUISITE -> onClaimExquisite(o.chest.key)
                    ChestKind.WEEKLY -> onClaimWeekly(o.chest.key)
                }
                open = null
            },
            onDismiss = { open = null })
    }
}

@Composable
private fun ParchmentCard(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Parch, Color(0xFFE2D8C0))), RoundedCornerShape(6.dp))
            .border(BorderStroke(2.dp, ParchEdge), RoundedCornerShape(6.dp))
            .padding(12.dp)
    ) { content() }
}

@Composable
private fun WeeklyCard(st: ActivityState, nowMs: Long, onOpen: (ActivityChest) -> Unit) {
    val lvl = st.weekLevel
    val next = Activity.WEEKLY.firstOrNull { it.key !in st.weekClaimed } ?: Activity.WEEKLY.last()
    val ready = st.weekPts >= next.key * Activity.WEEK_STEP && next.key !in st.weekClaimed
    val inLevel = if (lvl >= Activity.WEEKLY.size) Activity.WEEK_STEP else st.weekPts - lvl * Activity.WEEK_STEP
    ParchmentCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("⌛ ${dayClock(Activity.msUntilWeekReset(nowMs))}", color = Ink, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            Text("Weekly: ${st.weekPts} pts", color = InkDim, fontSize = 12.sp)
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { onOpen(next) }.testTag("weekly_chest"), contentAlignment = Alignment.Center) {
            ChestIcon(96.dp, claimed = st.weekClaimed.size >= Activity.WEEKLY.size, ready = ready, ring = Color(0xFF4F7BC9))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(Color(0xFFF6EBCB)).border(2.dp, Color(0xFFA27C33), CircleShape),
                contentAlignment = Alignment.Center) {
                Text("Lv.$lvl", color = InkDim, fontSize = 10.sp)
            }
            Spacer(Modifier.width(6.dp))
            Bar(inLevel / Activity.WEEK_STEP.toFloat(), if (lvl >= Activity.WEEKLY.size) "MAX" else "$inLevel/${Activity.WEEK_STEP}",
                FillGold, Modifier.weight(1f))
        }
    }
}

/** The daily line: six chests at 20 / 60 / 120 / 170 / 220 / 300, evenly spaced, with the fill between them. */
@Composable
private fun MilestoneTrack(st: ActivityState, onOpen: (ActivityChest) -> Unit) {
    val chests = Activity.CHESTS
    val n = chests.size
    // fill: 0 at the left edge, then linear between chest positions (i + 0.5) / n
    val fill = run {
        var prevX = 0f; var prevP = 0
        var f = 1f
        for ((i, c) in chests.withIndex()) {
            val x = (i + 0.5f) / n
            if (st.pts < c.key) { f = prevX + (x - prevX) * (st.pts - prevP) / (c.key - prevP).toFloat(); break }
            prevX = x; prevP = c.key
        }
        f.coerceIn(0f, 1f)
    }
    Column(Modifier.fillMaxWidth().background(Color(0x22000000), RoundedCornerShape(6.dp)).padding(vertical = 6.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(58.dp)) {
            val w = maxWidth
            Box(Modifier.align(Alignment.CenterStart).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(TrackDark))
            Box(Modifier.align(Alignment.CenterStart).width(w * fill).height(8.dp).clip(RoundedCornerShape(4.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xFFFFD36B), FillGold))))
            chests.forEachIndexed { i, c ->
                val size = 46.dp
                Box(Modifier.offset(x = w * ((i + 0.5f) / n) - size / 2).align(Alignment.CenterStart)
                    .clickable { onOpen(c) }.testTag("daily_chest_${c.key}")) {
                    ChestIcon(size, claimed = c.key in st.claimed, ready = st.pts >= c.key && c.key !in st.claimed, ring = Color(0xFFC0392B))
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(20.dp)) {
            val w = maxWidth
            chests.forEachIndexed { i, c ->
                Text("${c.key}", color = if (st.pts >= c.key) PtsRed else Ink, fontSize = 14.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.width(44.dp).offset(x = w * ((i + 0.5f) / n) - 22.dp))
            }
        }
    }
}

/** A chest picture: greyed and ticked once opened, glowing when ready, dimmed with a lock when locked. */
@Composable
private fun ChestIcon(size: Dp, claimed: Boolean, ready: Boolean, ring: Color, locked: Boolean = false) {
    val art = namedArt("quest_chest")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        if (ready) Box(Modifier.size(size).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xCCFFE27A), Color(0x00FFE27A)))))
        Box(Modifier.size(size * 0.86f).clip(CircleShape).background(ring.copy(alpha = 0.22f)).border(2.dp, ring.copy(alpha = 0.8f), CircleShape))
        val dim = claimed || locked
        if (art != 0) {
            Image(painterResource(art), null, modifier = Modifier.size(size * 0.78f).alpha(if (dim) 0.55f else 1f),
                colorFilter = if (claimed) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null)
        } else Text("🎁", fontSize = (size.value * 0.45f).sp, modifier = Modifier.alpha(if (dim) 0.55f else 1f))
        if (claimed) Text("✓", color = Color(0xFF2E8B57), fontWeight = FontWeight.Bold, fontSize = (size.value * 0.36f).sp)
        else if (locked) Text("🔒", fontSize = (size.value * 0.26f).sp, modifier = Modifier.align(Alignment.BottomEnd))
    }
}

@Composable
private fun Bar(frac: Float, label: String, fill: Color, modifier: Modifier = Modifier) {
    Box(modifier.height(20.dp).clip(RoundedCornerShape(10.dp)).background(TrackDark), contentAlignment = Alignment.Center) {
        Box(Modifier.align(Alignment.CenterStart).fillMaxWidth(frac.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(fill))
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Two cards per row, unfinished first. */
@Composable
private fun TaskGrid(st: ActivityState) {
    val tasks = ActivityTask.entries.sortedBy { if (st.progress[it]?.second == true) 1 else 0 }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tasks.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { t -> TaskCard(t, st.progress[t] ?: (0.0 to false), Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun TaskCard(t: ActivityTask, prog: Pair<Double, Boolean>, modifier: Modifier) {
    val (p, done) = prog
    val frac = if (done) 1f else (p / t.target).toFloat().coerceIn(0f, 1f)
    var info by remember { mutableStateOf(false) }
    Column(
        modifier.background(Brush.verticalGradient(listOf(Parch, Color(0xFFE0D5BC))), RoundedCornerShape(6.dp))
            .border(BorderStroke(2.dp, ParchEdge), RoundedCornerShape(6.dp))
            .clickable { info = !info }
            .padding(8.dp)
            .testTag("task_${t.name.lowercase()}")
    ) {
        Box(Modifier.fillMaxWidth().background(Color(0xFFDCCFAE), RoundedCornerShape(12.dp)).padding(vertical = 3.dp), contentAlignment = Alignment.Center) {
            Text(t.title, color = Ink, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val art = if (t.art.isNotEmpty()) namedArt(t.art) else 0
            Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                if (art != 0) Image(painterResource(art), null, modifier = Modifier.size(56.dp))
                else Text(t.icon, fontSize = 34.sp)
            }
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Row {
                    Text("Points", color = Ink, fontSize = 15.sp)
                    Text("+${t.pts}", color = PtsRed, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(4.dp))
                Bar(frac, if (done) "100%" else "${(frac * 100).toInt()}%", if (done) FillTeal else FillGold, Modifier.fillMaxWidth())
            }
        }
        if (info) {
            Spacer(Modifier.height(4.dp))
            Text(t.hint + if (!done && t.target > 1) " (${formatCompact(p.toLong())}/${formatCompact(t.target)})" else "",
                color = InkDim, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun RewardsDialog(chest: ActivityChest, bracket: Int, ready: Boolean, claimed: Boolean, need: String,
                          onClaim: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().background(Parch, RoundedCornerShape(8.dp)).border(BorderStroke(2.dp, ParchEdge), RoundedCornerShape(8.dp))
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Rewards", color = Color(0xFF9A3B2A), fontSize = 22.sp, fontFamily = FontFamily.Serif)
            Text(chest.name, color = InkDim, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            val lines = chest.rewards + chest.crates.map { "📦 $it" + if (bracket > 1) " ×$bracket" else "" }
            Column(Modifier.fillMaxWidth().background(Color(0x14000000), RoundedCornerShape(6.dp)).padding(vertical = 4.dp)) {
                lines.forEachIndexed { i, l ->
                    Text(l, color = Ink, fontSize = 15.sp,
                        modifier = Modifier.fillMaxWidth().background(if (i % 2 == 0) Color(0x10000000) else Color.Transparent)
                            .padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            when {
                claimed -> Text("Opened ✓", color = Color(0xFF2E8B57), fontWeight = FontWeight.Bold)
                ready -> Box(
                    Modifier.clip(RoundedCornerShape(18.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFFF7E7B0), Color(0xFFD9BE70))))
                        .border(1.dp, Color(0xFFA88A3E), RoundedCornerShape(18.dp))
                        .clickable(onClick = onClaim).padding(horizontal = 48.dp, vertical = 10.dp)
                        .testTag("claim_chest")
                ) { Text("Claim", color = Ink, fontSize = 18.sp) }
                else -> Text(need, color = InkDim, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

private fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
}

private fun dayClock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val d = s / 86_400
    return (if (d > 0) "${d}d " else "") + clock((s % 86_400) * 1000)
}
