package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ActiveSkillSlot
import com.example.data.LordSkills
import com.example.data.PlayerEmpire
import com.example.data.SkillCardState
import com.example.data.SkillDrawerCategory
import kotlinx.coroutines.delay

// The Lord skill quick-cast (part 134): a HUD button on the city and realm screens and a slide-up drawer.

private val DObsidian = Color(0xFF12141A)
private val DSlate = Color(0xFF1E222D)
private val DGoldTrim = Color(0xFFD4AF37)
private val DBright = Color(0xFFFFD54F)
private val DEmerald = Color(0xFF00E676)
private val DMuted = Color(0xFF9AA0AA)
private val DSilver = Color(0xFFCFD8DC)

/** Ticks once a second while shown, so buff and cooldown timers run live. */
@Composable
private fun rememberNowMs(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1_000L); now = System.currentTimeMillis() } }
    return now
}

private fun skillGlyph(id: String): String = when (id) {
    "ACT_W01" -> "↩"; "ACT_W02" -> "📯"; "ACT_W03A" -> "✚"; "ACT_W03B" -> "☄"
    "ACT_E01" -> "🌾"; "ACT_E02" -> "⛏"; "ACT_E03" -> "⚡"
    "ACT_B01" -> "⚡"; "ACT_B02" -> "🪤"; "ACT_B03" -> "🏰"
    else -> "✦"
}

/** The 48dp HUD button: green pulsing ring while a buff runs, gold badge with skills ready to cast. */
@Composable
fun LordSkillHudButton(empire: PlayerEmpire, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val now = rememberNowMs()
    val ready = LordSkills.readyCount(empire, now)
    val active = LordSkills.anyActive(empire, now)
    val pulse by rememberInfiniteTransition(label = "skillPulse").animateFloat(
        initialValue = 0.35f, targetValue = 0.95f, animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a"
    )
    Box(modifier.size(56.dp).testTag("lord_skill_hud"), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(48.dp)
                .drawBehind { if (active) drawCircle(DEmerald.copy(alpha = pulse * 0.6f), radius = size.minDimension / 2 + 4.dp.toPx(), style = Stroke(3.dp.toPx())) }
                .clip(CircleShape).background(DObsidian).border(2.dp, DGoldTrim, CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) { Text("👑", fontSize = 20.sp); Text("✦", fontSize = 10.sp, color = Color(0xFFB388FF), modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp)) }
        if (ready > 0) {
            Box(Modifier.align(Alignment.TopEnd).size(18.dp).clip(CircleShape).background(DBright).border(1.dp, DObsidian, CircleShape),
                contentAlignment = Alignment.Center) { Text("$ready", color = DObsidian, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

/** The slide-up drawer with every Lord skill: cast the ready ones, watch buffs and cooldowns run. */
@Composable
fun LordSkillDrawer(
    visible: Boolean,
    empire: PlayerEmpire,
    onCast: (String) -> Unit,
    onOpenTalents: (focusNodeId: String?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier.fillMaxSize()) {
        AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color(0x99000000))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss))
        }
        AnimatedVisibility(visible, enter = slideInVertically { it }, exit = slideOutVertically { it }, modifier = Modifier.align(Alignment.BottomCenter)) {
            Surface(color = DObsidian, shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp), border = BorderStroke(1.dp, DGoldTrim.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth().heightIn(max = 620.dp).testTag("lord_skill_drawer")) {
                SkillGrid(empire, onCast, onOpenTalents, onClose = onDismiss, modifier = Modifier.navigationBarsPadding())
            }
        }
    }
}

/** The cast grid itself (the drawer, and the Command Sanctum in part 135). */
@Composable
fun SkillGrid(empire: PlayerEmpire, onCast: (String) -> Unit, onOpenTalents: (String?) -> Unit, onClose: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val now = rememberNowMs()
    var filter by remember { mutableStateOf<SkillDrawerCategory?>(null) }
    var confirm by remember { mutableStateOf<ActiveSkillSlot?>(null) }
    var lockedOpen by remember { mutableStateOf(false) }
    val slots = LordSkills.slots(empire, now).filter { filter == null || it.category == filter }
    val unlocked = slots.filter { it.isUnlocked }
    val locked = slots.filter { !it.isUnlocked }
    Column(modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Lord Active Skills", color = DBright, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                val cdr = LordSkills.cdrPct(empire)
                Surface(color = DSlate, shape = RoundedCornerShape(50)) {
                    Text(if (cdr > 0) "Command Sanctum Lv ${empire.sanctumLevel}: -${"%.1f".format(cdr)}% Skill CD" else "Build the Command Sanctum (Castle 6) to cut cooldowns",
                        color = DMuted, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                }
            }
            TextButton(onClick = { onOpenTalents(null) }, modifier = Modifier.testTag("skill_open_talents")) { Text("Talents", color = DBright, fontWeight = FontWeight.Bold) }
            if (onClose != null) TextButton(onClick = onClose) { Text("✕", color = DSilver, fontSize = 18.sp) }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (listOf<SkillDrawerCategory?>(null) + SkillDrawerCategory.entries).forEach { c ->
                val on = filter == c
                Surface(color = if (on) DGoldTrim.copy(alpha = 0.25f) else DSlate, shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, if (on) DBright else Color(0xFF3A3F4B)),
                    modifier = Modifier.clickable { filter = c }.testTag("skill_filter_${c?.name ?: "ALL"}")) {
                    Text(c?.title ?: "All", color = if (on) DBright else DSilver, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (unlocked.isEmpty()) Text("No skills learned yet. Active skills sit on rows 2, 5 and 9 of each talent tree.", color = DMuted, fontSize = 13.sp)
            unlocked.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { s -> SkillCard(s, Modifier.weight(1f)) { if (s.requiresConfirmation) confirm = s else onCast(s.node.id) } }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            if (locked.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().clickable { lockedOpen = !lockedOpen }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("🔒 Locked in Talent Tree (${locked.size})", color = DMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(if (lockedOpen) "▴" else "▾", color = DMuted)
                }
                if (lockedOpen) locked.forEach { s ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(DSlate.copy(alpha = 0.6f))
                        .clickable { onOpenTalents(s.node.id) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(skillGlyph(s.node.id), fontSize = 18.sp, color = Color.White.copy(alpha = 0.45f))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.node.name, color = DMuted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("${s.node.tree.title} • ${com.example.data.TalentTree.requirement(empire, s.node) ?: "Learn it in the tree"}", color = DMuted, fontSize = 11.sp)
                        }
                        Text("›", color = DMuted, fontSize = 18.sp)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
    confirm?.let { s ->
        AlertDialog(
            onDismissRequest = { confirm = null }, containerColor = DSlate,
            title = { Text("Cast ${s.node.name}?", color = DBright) },
            text = { Text(s.node.codex + "\n\nCooldown: " + LordSkills.duration(s.effectiveCooldownSec) + ".", color = DSilver) },
            confirmButton = { TextButton(onClick = { confirm = null; onCast(s.node.id) }, modifier = Modifier.testTag("skill_confirm_cast")) { Text("Cast", color = DBright, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel", color = DSilver) } }
        )
    }
}

@Composable
private fun SkillCard(s: ActiveSkillSlot, modifier: Modifier, onCast: () -> Unit) {
    val state = s.state
    val border = when (state) {
        SkillCardState.READY -> DGoldTrim
        SkillCardState.ACTIVE, SkillCardState.ARMED -> DEmerald
        else -> Color(0xFF3A3F4B)
    }
    Surface(color = DSlate, shape = RoundedCornerShape(12.dp), border = BorderStroke(if (state == SkillCardState.ACTIVE || state == SkillCardState.ARMED) 2.dp else 1.dp, border),
        modifier = modifier.testTag("skill_card_${s.node.id}")) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(40.dp).clip(CutCornerShape(30)).background(DObsidian).border(1.5.dp, border, CutCornerShape(30)), contentAlignment = Alignment.Center) {
                        Text(skillGlyph(s.node.id), fontSize = 20.sp, color = Color.White.copy(alpha = if (state == SkillCardState.COOLDOWN) 0.4f else 1f))
                    }
                    if (state == SkillCardState.COOLDOWN && s.effectiveCooldownSec > 0) {
                        val frac = (s.cooldownRemainingSec.toFloat() / s.effectiveCooldownSec).coerceIn(0f, 1f)
                        Canvas(Modifier.size(40.dp)) {
                            drawArc(Color(0xB3000000), -90f, 360f * frac, true, topLeft = Offset.Zero, size = Size(size.width, size.height))
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.node.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2, lineHeight = 14.sp)
                    Text(s.category.title, color = DMuted, fontSize = 10.sp)
                }
            }
            Text(s.node.codex, color = DSilver, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 4)
            when (state) {
                SkillCardState.READY -> {
                    Text("CD: ${LordSkills.duration(s.effectiveCooldownSec)}", color = DMuted, fontSize = 10.sp)
                    Button(onClick = onCast, colors = ButtonDefaults.buttonColors(containerColor = DGoldTrim, contentColor = DObsidian),
                        modifier = Modifier.fillMaxWidth().height(36.dp).testTag("skill_cast_${s.node.id}")) { Text("CAST", fontWeight = FontWeight.Bold) }
                }
                SkillCardState.ACTIVE -> {
                    val total = s.node.durationSeconds ?: 1L
                    LinearProgressIndicator(progress = { (s.activeBuffRemainingSec.toFloat() / total).coerceIn(0f, 1f) }, color = DEmerald,
                        trackColor = DObsidian, strokeCap = StrokeCap.Round, modifier = Modifier.fillMaxWidth().height(5.dp))
                    Text("ACTIVE: ${LordSkills.duration(s.activeBuffRemainingSec)}", color = DEmerald, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                SkillCardState.ARMED -> Text("READY FOR YOUR NEXT BATTLE", color = DEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth())
                SkillCardState.COOLDOWN -> Text("⏳ ${LordSkills.duration(s.cooldownRemainingSec)}", color = DSilver, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                SkillCardState.LOCKED -> Unit
            }
        }
    }
}
