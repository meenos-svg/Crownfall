package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.GemItem
import com.example.data.Lord
import com.example.data.LordSkillType
import com.example.data.NodeVisualState
import com.example.data.PlayerEmpire
import com.example.data.TalentNodeDef
import com.example.data.TalentTree
import com.example.data.TalentTreeTab
import com.example.data.Vip

// The Lord Talent Tree screen (part 133): three trees, a node graph drawn on a Canvas, and an inspector.

private val Obsidian = Color(0xFF12141A)
private val Slate = Color(0xFF1E222D)
private val Gold = Color(0xFFD4AF37)
private val BrightGold = Color(0xFFFFD54F)
private val Iron = Color(0xFF2E3340)
private val LockedBorder = Color(0xFF3A3F4B)
private val PillBg = Color(0xFF0D0F14)
private val Silver = Color(0xFFCFD8DC)
private val NextGreen = Color(0xFF69F0AE)
private val ErrorRed = Color(0xFFFF6E6E)
private val Muted = Color(0xFF9AA0AA)

private val ROW_HEIGHT = 108.dp
private val SIDE_PAD = 40.dp

/** The three preset pages: the server's WAR / ECONOMY / CUSTOM presets (talents and gear); the third needs VIP 9. */
private data class PresetPage(val key: String, val label: String, val vip: Int)
private val PAGES = listOf(PresetPage("WAR", "Page 1", 0), PresetPage("ECONOMY", "Page 2", 0), PresetPage("CUSTOM", "Page 3", 9))

fun TalentTreeTab.accentColor() = Color(accent)
fun TalentTreeTab.lineColor() = Color(line)

@Composable
fun LordTalentTreeScreen(
    empire: PlayerEmpire,
    onLearn: (nodeId: String, count: Int) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    savedPresets: Set<String> = emptySet(),
    activePreset: String = "",
    onLoadPresets: () -> Unit = {},
    onSavePreset: (String) -> Unit = {},
    onApplyPreset: (String) -> Unit = {},
    initialTab: TalentTreeTab = TalentTreeTab.WARFARE,
    focusNodeId: String? = null
) {
    var tab by rememberSaveable { mutableStateOf(TalentTree.byId[focusNodeId]?.tree ?: initialTab) }
    var inspect by rememberSaveable { mutableStateOf(focusNodeId) }
    var confirmReset by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf<PresetPage?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { onLoadPresets() }

    val earned = Lord.pointsEarned(empire)
    val free = Lord.pointsFree(empire)
    val vip = Vip.level(empire.vipPoints)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Obsidian).statusBarsPadding().navigationBarsPadding().testTag("talent_tree_screen")) {
            Column(Modifier.fillMaxSize()) {
                // ---- A. header
                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(Slate).border(2.dp, Gold, CircleShape), contentAlignment = Alignment.Center) {
                        Text("${Lord.level(empire.honor)}", color = BrightGold, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Lord Talents", color = BrightGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                        Text("Lord Lv ${Lord.level(empire.honor)}", color = Muted, fontSize = 11.sp)
                    }
                    Surface(color = Slate, shape = RoundedCornerShape(50), border = BorderStroke(1.dp, Gold)) {
                        Text("★ TP: $free / $earned", color = BrightGold, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp).testTag("talent_points"))
                    }
                    TextButton(onClick = onDismiss, modifier = Modifier.testTag("talent_close")) { Text("✕", color = Silver, fontSize = 18.sp) }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PAGES.forEach { p ->
                        val locked = vip < p.vip
                        val on = activePreset == p.key
                        Surface(
                            color = if (on) Gold.copy(alpha = 0.22f) else Slate, shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, if (on) BrightGold else LockedBorder),
                            modifier = Modifier.clickable {
                                if (locked) notice = "${p.label} unlocks at VIP ${p.vip}." else page = p
                            }.testTag("talent_page_${p.key}")
                        ) {
                            Text((if (locked) "🔒 " else "") + p.label + if (p.vip > 0) " [VIP ${p.vip}]" else "",
                                color = if (locked) Muted else if (on) BrightGold else Silver, fontSize = 11.sp, maxLines = 1,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    val tomes = empire.items[GemItem.TALENT_RESET.name] ?: 0L
                    Surface(color = Slate, shape = RoundedCornerShape(50), border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.6f)),
                        modifier = Modifier.clickable { confirmReset = true }.testTag("talent_reset")) {
                        Text("Reset", color = ErrorRed, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                    if (confirmReset) {
                        AlertDialog(
                            onDismissRequest = { confirmReset = false }, containerColor = Slate,
                            title = { Text("Reset all talents?", color = BrightGold) },
                            text = { Text("Every point comes back to spend again. Cost: " + if (tomes > 0) "Talent Reset Tome ×1 (you have $tomes)." else "💎 ${"%,d".format(Lord.RESET_GEMS)}.", color = Silver) },
                            confirmButton = { TextButton(onClick = { confirmReset = false; onReset() }) { Text("Reset", color = ErrorRed) } },
                            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel", color = Silver) } }
                        )
                    }
                }

                // ---- B. tree tabs
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                    TalentTreeTab.entries.forEach { t ->
                        val on = t == tab
                        Column(Modifier.weight(1f).clickable { tab = t; inspect = null }.padding(vertical = 6.dp).testTag("talent_tab_${t.name}"),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${t.icon} ${t.title} (${TalentTree.spentIn(empire, t)})", color = if (on) Color.White else Muted,
                                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, fontSize = 13.sp, maxLines = 1)
                            Spacer(Modifier.height(5.dp))
                            Box(Modifier.fillMaxWidth(0.8f).height(3.dp).clip(RoundedCornerShape(2.dp))
                                .background(if (on) t.lineColor() else Color.Transparent)
                                .drawBehind { if (on) drawRect(t.lineColor().copy(alpha = 0.35f), topLeft = Offset(0f, -6f), size = Size(size.width, size.height + 12f)) })
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Iron))

                // ---- C/D. the node graph
                TalentGraph(empire = empire, tree = tab, selected = inspect, onTap = { inspect = it }, modifier = Modifier.weight(1f))
            }

            // ---- E. inspector
            val node = inspect?.let { TalentTree.byId[it] }
            AnimatedVisibility(visible = node != null, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)) {
                node?.let { NodeInspector(empire, it, onLearn = onLearn, onClose = { inspect = null }) }
            }

            notice?.let { msg ->
                LaunchedEffect(msg) { kotlinx.coroutines.delay(2_500); notice = null }
                Surface(color = Slate, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Gold),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 96.dp)) {
                    Text(msg, color = Silver, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                }
            }
            page?.let { p ->
                val saved = p.key in savedPresets
                AlertDialog(
                    onDismissRequest = { page = null }, containerColor = Slate,
                    title = { Text(p.label, color = BrightGold) },
                    text = {
                        Text(
                            (if (saved) "Activate ${p.label}? Your talents and equipped gear switch to what you saved there." else "${p.label} is empty.") +
                                "\n\nOr save your current talents and gear to ${p.label}.",
                            color = Silver
                        )
                    },
                    confirmButton = {
                        if (saved && activePreset != p.key) TextButton(onClick = { page = null; onApplyPreset(p.key) }, modifier = Modifier.testTag("talent_page_activate")) {
                            Text("Activate Preset", color = BrightGold)
                        }
                    },
                    dismissButton = {
                        Row {
                            TextButton(onClick = { page = null; onSavePreset(p.key) }, modifier = Modifier.testTag("talent_page_save")) { Text("Save current", color = Silver) }
                            TextButton(onClick = { page = null }) { Text("Cancel", color = Muted) }
                        }
                    }
                )
            }
        }
    }
}

/** The scrollable node graph for one tree: connectors on a Canvas behind, medallions placed on top. */
@Composable
private fun TalentGraph(empire: PlayerEmpire, tree: TalentTreeTab, selected: String?, onTap: (String) -> Unit, modifier: Modifier = Modifier) {
    val nodes = remember(tree) { TalentTree.of(tree) }
    val rows = (nodes.maxOfOrNull { it.row } ?: 0) + 1
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = maxWidth
        val graphHeight = ROW_HEIGHT * rows + 40.dp
        fun cx(n: TalentNodeDef): Dp = SIDE_PAD + (width - SIDE_PAD * 2) * (n.columnSlot / 4f)
        fun cy(n: TalentNodeDef): Dp = 20.dp + ROW_HEIGHT * n.row + 36.dp
        fun size(n: TalentNodeDef): Dp = when {
            n.isActiveSkill -> 72.dp
            nodes.count { it.row == n.row } >= 5 || width < 380.dp -> 54.dp
            else -> 58.dp
        }
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(graphHeight)) {
                Canvas(Modifier.fillMaxSize()) {
                    with(density) {
                        nodes.forEach { child ->
                            child.parents.forEach { (pid, need) ->
                                val parent = TalentTree.byId[pid] ?: return@forEach
                                val from = Offset(cx(parent).toPx(), (cy(parent) + size(parent) / 2).toPx())
                                val to = Offset(cx(child).toPx(), (cy(child) - size(child) / 2).toPx())
                                val pr = TalentTree.rank(empire, pid)
                                val bothMaxed = pr >= parent.maxRank && TalentTree.rank(empire, child.id) >= child.maxRank
                                val met = pr >= need
                                val path = Path().apply {
                                    moveTo(from.x, from.y)
                                    val midY = (from.y + to.y) / 2f
                                    cubicTo(from.x, midY, to.x, midY, to.x, to.y)
                                }
                                when {
                                    bothMaxed -> {
                                        drawPath(path, BrightGold.copy(alpha = 0.18f), style = Stroke(8.dp.toPx(), cap = StrokeCap.Round))
                                        drawPath(path, BrightGold, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                                    }
                                    met -> {
                                        drawPath(path, tree.lineColor().copy(alpha = 0.18f), style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
                                        drawPath(path, tree.lineColor(), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                                    }
                                    else -> drawPath(path, Iron, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                                }
                            }
                        }
                        // the capstone choice: an "OR" diamond between the two exclusive nodes
                        nodes.filter { it.exclusiveSiblingId != null && it.id < it.exclusiveSiblingId!! }.forEach { a ->
                            val b = TalentTree.byId[a.exclusiveSiblingId] ?: return@forEach
                            val c = Offset(((cx(a) + cx(b)) / 2).toPx(), cy(a).toPx())
                            val s = 13.dp.toPx()
                            drawLine(Iron, Offset(cx(a).toPx() + size(a).toPx() / 2, c.y), Offset(c.x - s, c.y), 2.dp.toPx())
                            drawLine(Iron, Offset(c.x + s, c.y), Offset(cx(b).toPx() - size(b).toPx() / 2, c.y), 2.dp.toPx())
                            rotate(45f, c) {
                                drawRect(Slate, Offset(c.x - s / 1.4f, c.y - s / 1.4f), Size(s * 1.42f, s * 1.42f))
                                drawRect(BrightGold, Offset(c.x - s / 1.4f, c.y - s / 1.4f), Size(s * 1.42f, s * 1.42f), style = Stroke(1.5.dp.toPx()))
                            }
                        }
                    }
                }
                nodes.filter { it.exclusiveSiblingId != null && it.id < it.exclusiveSiblingId!! }.forEach { a ->
                    val b = TalentTree.byId[a.exclusiveSiblingId] ?: return@forEach
                    Text("OR", color = BrightGold, fontSize = 9.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        modifier = Modifier.offset(x = (cx(a) + cx(b)) / 2 - 12.dp, y = cy(a) - 6.dp).width(24.dp))
                }
                nodes.forEach { n ->
                    val s = size(n)
                    val labelW = if (nodes.count { it.row == n.row } >= 5) 68.dp else 92.dp
                    Box(Modifier.offset(x = cx(n) - labelW / 2, y = cy(n) - s / 2 - if (n.isActiveSkill) 10.dp else 0.dp).width(labelW)) {
                        TalentNodeComposable(empire, n, s, selected = n.id == selected, onClick = { onTap(n.id) })
                    }
                }
            }
        }
    }
}

private fun emblem(n: TalentNodeDef): String = when (n.id) {
    "ACT_W01" -> "↩"; "ACT_W02" -> "📯"; "ACT_W03A" -> "✚"; "ACT_W03B" -> "☄"
    "ACT_E01" -> "🌾"; "ACT_E02" -> "⛏"; "ACT_E03" -> "⚡"
    "ACT_B01" -> "⚡"; "ACT_B02" -> "🪤"; "ACT_B03" -> "🏰"
    else -> when (n.troopClassTag) {
        "INFANTRY" -> "🛡"; "CAVALRY" -> "🐎"; "MAGE" -> "🔮"; "RANGED" -> "🏹"; "SIEGE" -> "🪨"; "TRAP" -> "🗡"; "ALL" -> "⚔"
        else -> {
            val k = n.stats.keys
            when {
                "march_cap" in k -> "🚩"; "build_speed" in k -> "🔨"; "research_speed" in k -> "📜"; "train_speed" in k -> "🎖"
                "gather_speed" in k -> "⛏"; "load" in k -> "🐫"; "stamina_regen" in k -> "⚡"; "monster_march_speed" in k -> "🐉"
                "beds_flat" in k -> "⛑"; "heal_speed" in k -> "✚"; "garrison_def" in k -> "🏰"
                k.any { it.startsWith("yield_") } -> "🌾"
                else -> n.tree.icon
            }
        }
    }
}

/** A medallion: a circle for passives, a crest with a SKILL banner for active skills; rank pill and label below. */
@Composable
private fun TalentNodeComposable(empire: PlayerEmpire, n: TalentNodeDef, s: Dp, selected: Boolean, onClick: () -> Unit) {
    val state = TalentTree.state(empire, n)
    val rank = TalentTree.rank(empire, n.id)
    val accent = n.tree.lineColor()
    val border = when (state) {
        NodeVisualState.LOCKED -> LockedBorder
        NodeVisualState.AVAILABLE -> accent.copy(alpha = 0.85f)
        NodeVisualState.PARTIAL -> accent
        NodeVisualState.MAXED -> BrightGold
        NodeVisualState.MUTUALLY_EXCLUDED -> ErrorRed.copy(alpha = 0.7f)
    }
    val dim = state == NodeVisualState.LOCKED || state == NodeVisualState.MUTUALLY_EXCLUDED
    val shape = if (n.isActiveSkill) CutCornerShape(30) else CircleShape
    Column(Modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
        .testTag("talent_node_${n.id}"), horizontalAlignment = Alignment.CenterHorizontally) {
        if (n.isActiveSkill) {
            Surface(color = Color(0xFF7A1F1F), shape = RoundedCornerShape(3.dp), border = BorderStroke(1.dp, Gold)) {
                Text("SKILL", color = BrightGold, fontSize = 7.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 5.dp))
            }
            Spacer(Modifier.height(1.dp))
        }
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(s)
                    .drawBehind {
                        if (state == NodeVisualState.MAXED) drawCircle(BrightGold.copy(alpha = 0.22f), radius = size.minDimension / 2 + 6.dp.toPx())
                        if (state == NodeVisualState.PARTIAL) drawCircle(accent.copy(alpha = 0.20f), radius = size.minDimension / 2 + 5.dp.toPx())
                        if (selected) drawCircle(Color.White.copy(alpha = 0.18f), radius = size.minDimension / 2 + 8.dp.toPx())
                    }
                    .clip(shape)
                    .background(Brush.radialGradient(listOf(if (n.isActiveSkill) Color(0xFF3A1E24) else Color(0xFF262A36), Obsidian)))
                    .border(if (n.isActiveSkill) 3.dp else 2.dp, border, shape)
                    .then(if (n.isActiveSkill) Modifier.padding(3.dp).border(1.dp, Color(0xFFB71C1C).copy(alpha = if (dim) 0.3f else 0.9f), shape) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                Text(emblem(n), fontSize = if (n.isActiveSkill) 28.sp else 22.sp,
                    color = Color.White.copy(alpha = if (dim) 0.45f else 1f))
                if (dim) Box(Modifier.matchParentSizeCompat().background(Color(0x8C12141A)))
                if (state == NodeVisualState.PARTIAL) {
                    Canvas(Modifier.size(s)) {
                        drawArc(accent, -90f, 360f * rank / n.maxRank, false, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round),
                            topLeft = Offset(2.dp.toPx(), 2.dp.toPx()), size = Size(size.width - 4.dp.toPx(), size.height - 4.dp.toPx()))
                    }
                }
            }
            if (state == NodeVisualState.MUTUALLY_EXCLUDED || state == NodeVisualState.LOCKED) {
                Box(Modifier.align(Alignment.TopEnd).size(16.dp).clip(CircleShape)
                    .background(if (state == NodeVisualState.MUTUALLY_EXCLUDED) Color(0xFF8E1B1B) else PillBg)
                    .border(1.dp, if (state == NodeVisualState.MUTUALLY_EXCLUDED) ErrorRed else LockedBorder, CircleShape),
                    contentAlignment = Alignment.Center) { Text("🔒", fontSize = 8.sp) }
            }
        }
        // rank pill, overlapping the rim
        Surface(color = PillBg, shape = RoundedCornerShape(50), border = BorderStroke(1.dp, border), modifier = Modifier.offset(y = (-8).dp)) {
            Text("$rank/${n.maxRank}", color = if (state == NodeVisualState.MAXED) BrightGold else Silver, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
        }
        Text(n.name, color = if (dim) Muted else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 11.sp, modifier = Modifier.offset(y = (-6).dp))
    }
}

/** A box filling its parent, without needing a BoxScope receiver. */
private fun Modifier.matchParentSizeCompat(): Modifier = this.fillMaxSize()

/** The node inspector: what it does now and at the next rank, why it's locked, and +1 / Max. */
@Composable
private fun NodeInspector(empire: PlayerEmpire, n: TalentNodeDef, onLearn: (String, Int) -> Unit, onClose: () -> Unit) {
    val rank = TalentTree.rank(empire, n.id)
    val blocker = TalentTree.blocker(empire, n)
    val maxAdd = TalentTree.maxAdd(empire, n)
    val accent = n.tree.lineColor()
    Surface(color = Slate, shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp), border = BorderStroke(1.dp, Gold.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp).testTag("talent_inspector")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(if (n.isActiveSkill) CutCornerShape(30) else CircleShape).background(Obsidian)
                    .border(2.dp, accent, if (n.isActiveSkill) CutCornerShape(30) else CircleShape), contentAlignment = Alignment.Center) {
                    Text(emblem(n), fontSize = 22.sp)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(n.name, color = BrightGold, fontWeight = FontWeight.Bold, fontSize = 17.sp, fontFamily = FontFamily.Serif)
                    val tags = listOfNotNull(n.tree.title, n.kind.label, n.troopClassTag?.let { if (it == "ALL") "All troops" else it.lowercase().replaceFirstChar { c -> c.uppercase() } })
                    Text(tags.joinToString(" • "), color = if (n.troopClassTag == "MAGE") Color(0xFFB388FF) else Muted, fontSize = 12.sp)
                }
                Text("$rank/${n.maxRank}", color = if (rank >= n.maxRank) BrightGold else Silver, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                TextButton(onClick = onClose) { Text("✕", color = Silver) }
            }
            if (n.isActiveSkill) {
                Text(n.codex, color = Silver, fontSize = 13.sp)
                val cd = n.cooldownSeconds?.let { "Cooldown ${formatHours(it)}" }
                val dur = n.durationSeconds?.let { "lasts ${formatHours(it)}" }
                Text(listOfNotNull(cd, dur).joinToString(" • "), color = Muted, fontSize = 12.sp)
                Text(if (rank > 0) "Cast it from the ✦ Lord Skills button on the city or realm screen." else "Learn it, then cast it from the ✦ Lord Skills button.",
                    color = Color(0xFFFFB74D), fontSize = 12.sp)
            } else {
                Text("Now: " + if (rank > 0) TalentTree.effectText(n, rank) else "—", color = Silver, fontSize = 13.sp)
                if (rank < n.maxRank) Text("Next: " + TalentTree.effectText(n, rank + 1), color = NextGreen, fontSize = 13.sp)
                Text("Max: " + TalentTree.effectText(n, n.maxRank), color = Muted, fontSize = 12.sp)
                if (n.pendingStats.isNotEmpty()) {
                    Text("⏳ " + n.pendingStats.joinToString(", ") { TalentTree.statName(it) } + ": arrives in a later update.",
                        color = Color(0xFFFFB74D), fontSize = 12.sp)
                }
            }
            if (blocker != null && rank < n.maxRank) Text(blocker, color = ErrorRed, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (blocker == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { onLearn(n.id, 1) }, colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF1A140C)),
                        modifier = Modifier.weight(1f).testTag("talent_plus_one")) { Text("+1 Point", fontWeight = FontWeight.Bold) }
                    if (maxAdd > 1) OutlinedButton(onClick = { onLearn(n.id, maxAdd) }, border = BorderStroke(1.dp, Gold),
                        modifier = Modifier.weight(1f).testTag("talent_max")) { Text("Max (+$maxAdd)", color = BrightGold, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

private fun formatHours(secs: Long): String = if (secs % 3600 == 0L) "${secs / 3600}h" else "${secs / 3600}h ${secs % 3600 / 60}m"
