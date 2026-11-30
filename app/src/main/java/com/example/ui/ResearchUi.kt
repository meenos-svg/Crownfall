package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import com.example.data.ResearchType
import com.example.data.formatCompact
import com.example.data.formatCountdown
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ParchmentIvory

private val Gold = Color(0xFFF1DFAE)
private val Green = Color(0xFF5BE38F)
private val Red = Color(0xFFFF6B5E)

private val Page = Brush.verticalGradient(listOf(Color(0xFFE6DCC6), Color(0xFFD6C9AE)))
private val Ink2 = Color(0xFF4A3A2A)

/**
 * The Research Academy as a book: the first page shows the four research books (Resources,
 * Development, Military, Defense) around what your scholars are studying; each book opens a tree
 * where new branches unlock as the research above them reaches Lv 3.
 */
@Composable
fun ResearchScreen(
    empire: PlayerEmpire,
    nowEpochMs: Long,
    onStart: (ResearchType) -> Unit,
    onSpeedup: () -> Unit,
    onDismiss: () -> Unit
) {
    var branch by remember { mutableStateOf<com.example.data.ResearchBranch?>(null) }
    BackHandler { if (branch != null) branch = null else onDismiss() }
    var picked by remember { mutableStateOf<ResearchType?>(null) }
    val active = ResearchType.fromRaw(empire.activeResearchKey)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF14110F)).statusBarsPadding().navigationBarsPadding()) {
            ReportTitleBar(branch?.title ?: "Academy Lv. ${empire.academyLevel}", onBack = { if (branch != null) branch = null else onDismiss() }) {
                if (branch != null) IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Close", tint = Color(0xFFE05A3A), modifier = Modifier.size(30.dp)) }
            }
            // the book
            Box(
                Modifier.weight(1f).fillMaxWidth().padding(10.dp).clip(RoundedCornerShape(6.dp)).background(Page)
                    .border(BorderStroke(3.dp, Brush.verticalGradient(listOf(Color(0xFF8A6D3B), Color(0xFF4A3520)))), RoundedCornerShape(6.dp))
            ) {
                val b = branch
                if (b == null) BookHome(empire, active, nowEpochMs) { branch = it }
                else BranchTree(b, empire, active) { picked = it }
            }
            // research queue bar
            Row(Modifier.fillMaxWidth().background(Color(0xFF2A2724)).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (active == null) {
                    Text("Research Queue available", color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                } else {
                    Text(active.icon, fontSize = 26.sp)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        val lv = Research.level(empire, active) + 1
                        val total = Research.durationMs(active, lv).toFloat()
                        val left = (empire.activeResearchEndsAtMs - nowEpochMs).coerceAtLeast(0L)
                        Text("${active.title} → Lv $lv   ${formatCountdown(left)}", color = Color.White, fontSize = 14.sp)
                        LinearProgressIndicator(progress = { (1f - left / total).coerceIn(0f, 1f) }, color = Color(0xFF3FA0E8), trackColor = Color(0xFF0B1420),
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(7.dp).clip(RoundedCornerShape(4.dp)))
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(color = Color(0xFFC98A2B), border = BorderStroke(1.dp, Color(0xFFF2C766)), shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.clickable(onClick = onSpeedup).testTag("research_speedup")) {
                        Text("Speed Up", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
            }
        }
    }

    picked?.let { r -> ResearchDetail(r, empire, onStart = { onStart(r); picked = null }, onDismiss = { picked = null }) }
}

/** First page: the four books in a ring around the current study. */
@Composable
private fun BookHome(empire: PlayerEmpire, active: ResearchType?, nowEpochMs: Long, onOpen: (com.example.data.ResearchBranch) -> Unit) {
    Box(Modifier.fillMaxSize()) {
        // faint compass rings drawn on the page
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val c = androidx.compose.ui.geometry.Offset(size.width / 2, size.height * 0.40f)
            for (r in listOf(0.30f, 0.36f, 0.42f)) drawCircle(Color(0x22604A2A), radius = size.width * r, center = c,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 4f))
        }
        Column(Modifier.fillMaxSize().padding(top = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                BranchBadge(com.example.data.ResearchBranch.RESOURCES, empire, onOpen)
                BranchBadge(com.example.data.ResearchBranch.DEVELOPMENT, empire, onOpen)
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(1.dp))
                // centre: what is being studied
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(130.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFF6A6A6A), Color(0xFF2A2A2A))))
                        .border(BorderStroke(5.dp, Brush.linearGradient(listOf(Color(0xFFE8C474), Color(0xFF7A5A20)))), CircleShape),
                        contentAlignment = Alignment.Center) {
                        Text(active?.icon ?: "📜", fontSize = 56.sp)
                    }
                    Text(if (active != null) "Studying ${active.title}" else "Scholars idle", color = Color.White, fontSize = 15.sp,
                        modifier = Modifier.padding(top = 4.dp).background(Color(0xCC2A2724), RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 3.dp))
                }
                Spacer(Modifier.width(1.dp))
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                BranchBadge(com.example.data.ResearchBranch.DEFENSE, empire, onOpen)
                BranchBadge(com.example.data.ResearchBranch.MILITARY, empire, onOpen)
            }
            Text("New branches open when the research above them reaches Lv 3.\nEach level also needs the Academy at that level.",
                color = Ink2, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 26.dp, start = 20.dp, end = 20.dp))
        }
    }
}

@Composable
private fun BranchBadge(b: com.example.data.ResearchBranch, empire: PlayerEmpire, onOpen: (com.example.data.ResearchBranch) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onOpen(b) }.testTag("research_branch_${b.name.lowercase()}")) {
        Box(Modifier.size(98.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(b.tint), Color(b.tint).copy(alpha = 0.55f))))
            .border(BorderStroke(5.dp, Color(0xFFC8B48A)), CircleShape), contentAlignment = Alignment.Center) {
            Text(b.icon, fontSize = 46.sp)
        }
        Scroll(b.title, Ink2)
        Text("${Research.branchPercent(empire, b)}%", color = Ink2, fontSize = 12.sp)
    }
}

@Composable
private fun Scroll(text: String, color: Color) {
    Text(text, color = color, fontSize = 15.sp, fontFamily = FontFamily.Serif, textAlign = TextAlign.Center, maxLines = 1,
        modifier = Modifier.offset(y = (-8).dp).background(Brush.verticalGradient(listOf(Color(0xFFF2E6CC), Color(0xFFD9C7A0))), RoundedCornerShape(4.dp))
            .border(BorderStroke(1.dp, Color(0xFFB09A70)), RoundedCornerShape(4.dp)).padding(horizontal = 12.dp, vertical = 2.dp))
}

/** One branch as a tree: nodes in a 3-wide grid, lines from each research to the ones it opens. */
@Composable
private fun BranchTree(b: com.example.data.ResearchBranch, empire: PlayerEmpire, active: ResearchType?, onPick: (ResearchType) -> Unit) {
    val nodes = ResearchType.entries.filter { it.branch == b }
    val rows = (nodes.maxOf { it.row } + 1)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        val rowH = 170.dp
        val colW = maxWidth / 3
        Box(Modifier.fillMaxWidth().height(rowH * rows + 20.dp)) {
            androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                val cw = size.width / 3; val rh = rowH.toPx()
                fun c(r: ResearchType) = androidx.compose.ui.geometry.Offset(cw * r.col + cw / 2, rh * r.row + rh * 0.38f + 20.dp.toPx())
                nodes.forEach { r ->
                    val p = r.parent ?: return@forEach
                    val open = Research.level(empire, p) >= 3
                    drawLine(if (open) Color(0xFFE8B860) else Color(0xFF9A8E7A), c(p), c(r), strokeWidth = if (open) 9f else 5f,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
            nodes.forEach { r ->
                Box(Modifier.offset(x = colW * r.col, y = rowH * r.row + 20.dp).width(colW), contentAlignment = Alignment.TopCenter) {
                    TreeNode(r, empire, active == r) { onPick(r) }
                }
            }
        }
    }
}

@Composable
private fun TreeNode(r: ResearchType, empire: PlayerEmpire, running: Boolean, onClick: () -> Unit) {
    val lv = Research.level(empire, r)
    val locked = Research.locked(empire, r)
    val maxed = lv >= ResearchType.MAX_LEVEL
    val tint = Color(r.branch.tint)
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick).testTag("research_${r.name.lowercase()}")) {
        Box(Modifier.size(96.dp).clip(CircleShape)
            .background(if (locked) Brush.radialGradient(listOf(Color(0xFF8A8478), Color(0xFF4A453E))) else Brush.radialGradient(listOf(tint, tint.copy(alpha = 0.55f), Color(0xFF2A1A10))))
            .border(BorderStroke(if (running) 5.dp else 4.dp, if (running) Color(0xFF3FA0E8) else Color(0xFFC8B48A)), CircleShape)) {
            Text(r.icon, fontSize = 44.sp, color = if (locked) Color(0x88FFFFFF) else Color.White, modifier = Modifier.align(Alignment.Center).offset(y = (-6).dp))
            Text("$lv/${ResearchType.MAX_LEVEL}", color = when { maxed -> Green; locked -> Red; else -> Color.White }, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xAA000000)).padding(vertical = 2.dp))
            if (locked) Icon(Icons.Filled.Lock, null, tint = Color(0xFFE0D3B5), modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(20.dp))
        }
        Scroll(r.title, when { maxed -> Color(0xFF2E9A3A); locked -> Color(0xFFB0383A); else -> Ink2 })
        Text("+${lv * r.perLevel}% ${r.effect.lowercase()}", color = Ink2, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2,
            modifier = Modifier.width(118.dp).offset(y = (-6).dp))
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
                Text("Lv $lv/${ResearchType.MAX_LEVEL} • ${r.branch.title} • ${r.tier.label}", color = Color(0xFFBDB3A0), fontSize = 13.sp)
                r.parent?.let { p -> Text("Opens at ${p.title} Lv 3 (now Lv ${Research.level(empire, p)})", color = Color(0xFFBDB3A0), fontSize = 12.sp) }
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
