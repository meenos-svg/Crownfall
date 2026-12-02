package com.example.ui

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.Alliance
import com.example.data.Army
import com.example.data.BattleLog
import com.example.data.Cosmetics
import com.example.data.PlayerEmpire
import com.example.data.WyrmInfo
import com.example.data.WyrmPhase
import com.example.data.WyrmRewards
import com.example.data.WyrmShop
import com.example.data.WyrmState
import com.example.data.WyrmStrike
import com.example.data.formatCountdown
import com.example.data.formatTactical

private val WObsidian = Color(0xFF121318)
private val WSlate = Color(0xFF1B1D24)
private val WSlateHi = Color(0xFF252833)
private val WBronze = Color(0xFFC69C53)
private val WInk = Color(0xFFE8E2D4)
private val WDim = Color(0xFF9A958A)
private val WEmerald = Color(0xFF3FBF7F)
private val WViolet = Color(0xFF9B6BFF)
private val WEmber = Color(0xFFE0603A)

private fun phaseColor(p: WyrmPhase) = when (p) { WyrmPhase.SCALES -> WEmerald; WyrmPhase.WINGS -> Color(0xFF5AB4E0); WyrmPhase.FURY -> WEmber }

/** The avatar ring for an earned frame (part 115), or null for the usual gold ring. */
fun frameBrush(frame: String?): Brush? = when (frame) {
    "WYRMSCALE" -> Brush.sweepGradient(listOf(WEmerald, WViolet, Color(0xFF1E5A3C), WBronze, WEmerald))
    else -> null
}

/** A small pill on the realm map: the Wyrm is awake (tap to open), or when it next rises. */
@Composable
fun WyrmBanner(state: WyrmState?, nowEpochMs: Long, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val w = state?.wyrm
    val text = when {
        w != null && w.isAlive -> "🐲 ${w.name} is awake • ${formatCountdown(w.leavesAtMs - nowEpochMs)} left"
        state != null && state.nextRiseMs > nowEpochMs -> "🐲 Ancient Wyrm rises in ${formatCountdown(state.nextRiseMs - nowEpochMs)}"
        else -> return
    }
    Text(text, color = if (w?.isAlive == true) WInk else WDim, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.clip(RoundedCornerShape(14.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xE61E3A2C), Color(0xE62A1E3A))))
            .border(BorderStroke(1.dp, if (w?.isAlive == true) WEmerald else WBronze.copy(alpha = 0.5f)), RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen).padding(horizontal = 12.dp, vertical = 6.dp).testTag("wyrm_banner"))
}

/**
 * The Ancient Wyrm event: its health and phase, the timers, your standing, strike and rally, the leaderboards,
 * the rewards, the Scales shop and your titles / frames.
 */
@Composable
fun WyrmEventScreen(
    state: WyrmState?,
    shop: WyrmShop?,
    empire: PlayerEmpire,
    alliance: Alliance?,
    nowEpochMs: Long,
    onStrike: (WyrmInfo, Army) -> Unit,
    onRally: (WyrmInfo) -> Unit,
    onLoadShop: () -> Unit,
    onBuy: (String) -> Unit,
    onSetCosmetics: (String?, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var board by remember { mutableStateOf(0) }   // 0 lords, 1 alliances
    var strikeOpen by remember { mutableStateOf(false) }
    var shopOpen by remember { mutableStateOf(false) }
    var looksOpen by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { onLoadShop() }
    val w = state?.wyrm
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(WObsidian).statusBarsPadding().navigationBarsPadding()) {
            ReportTitleBar("The Ancient Wyrm", onBack = onDismiss)
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                item { WyrmHeader(state, nowEpochMs) }
                if (w != null) item { WyrmHealth(w) }
                item { PhaseCards(w?.let { WyrmPhase.of(it.phase) }) }
                if (w != null && w.isAlive) item { Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        WyrmButton("⚔ Strike", WEmerald, Modifier.weight(1f).testTag("wyrm_strike")) { strikeOpen = true }
                        WyrmButton("📯 Rally", WBronze, Modifier.weight(1f).testTag("wyrm_rally"), enabled = alliance != null) { onRally(w); onDismiss() }
                    }
                    if (alliance == null) Text("Join an alliance to rally it.", color = WDim, fontSize = 12.sp)
                    Text("Nobody dies: everyone it strikes down goes to your hospital, and what doesn't fit goes to the Royal Sanctuary.",
                        color = WDim, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                } }
                item { MyStanding(state) }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        WyrmButton("🪙 Scales Shop (${formatTactical(shop?.scales ?: state?.scales ?: empire.wyrmScales)})", WViolet,
                            Modifier.weight(1f).testTag("wyrm_shop")) { onLoadShop(); shopOpen = true }
                        WyrmButton("🏅 Titles & Frames", WBronze, Modifier.weight(1f).testTag("wyrm_looks")) { onLoadShop(); looksOpen = true }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Lords", "Alliances").forEachIndexed { i, t ->
                            val on = board == i
                            Text(t, color = if (on) WObsidian else WBronze, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) WBronze else WSlate)
                                    .clickable { board = i }.padding(vertical = 6.dp))
                        }
                    }
                }
                if (board == 0) {
                    val lords = state?.topPlayers.orEmpty()
                    if (lords.isEmpty()) item { Text("No one has struck it yet.", color = WDim, fontSize = 13.sp) }
                    items(lords.withIndex().toList(), key = { "l${it.index}" }) { (i, l) ->
                        BoardRow(i + 1, (if (!l.tag.isNullOrBlank()) "[${l.tag}] " else "") + l.name, l.damage, "${l.hits} hits")
                    }
                } else {
                    val al = state?.topAlliances.orEmpty()
                    if (al.isEmpty()) item { Text("No alliance has struck it yet.", color = WDim, fontSize = 13.sp) }
                    items(al.withIndex().toList(), key = { "a${it.index}" }) { (i, a) ->
                        BoardRow(i + 1, "[${a.tag}] ${a.name}", a.damage, "${a.members} lords")
                    }
                }
                item { RewardsCard() }
            }
        }
        if (strikeOpen && w != null) StrikeDialog(w, empire, onStrike = { army -> onStrike(w, army); strikeOpen = false; onDismiss() },
            onDismiss = { strikeOpen = false })
        if (shopOpen) WyrmShopDialog(shop, onBuy, onDismiss = { shopOpen = false })
        if (looksOpen) CosmeticsDialog(shop, onSetCosmetics, onDismiss = { looksOpen = false })
    }
}

@Composable
private fun WyrmHeader(state: WyrmState?, nowEpochMs: Long) {
    val w = state?.wyrm
    Box(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(10.dp))
        .background(Brush.radialGradient(listOf(Color(0xFF2E5A40), Color(0xFF22183A), WObsidian)))
        .border(BorderStroke(1.dp, WBronze.copy(alpha = 0.6f)), RoundedCornerShape(10.dp))) {
        Text("🐲", fontSize = 84.sp, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 18.dp))
        Column(Modifier.align(Alignment.CenterStart).padding(14.dp).fillMaxWidth(0.66f)) {
            Text(w?.name ?: "The Ancient Wyrm", color = WInk, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
            if (w != null) Text("Level ${w.level}", color = WBronze, fontSize = 14.sp)
            Spacer(Modifier.height(6.dp))
            val line = when {
                w != null && w.isAlive -> "Awake in the Black Soil • ${formatCountdown(w.leavesAtMs - nowEpochMs)} left"
                w != null && w.status == "SLAIN" -> "Slain${w.slainBy?.let { " by $it" } ?: ""}"
                w != null -> "Sank back beneath the Black Soil"
                else -> "Rises every Friday at 20:00 New York time, for 24 hours"
            }
            Text(line, color = if (w?.isAlive == true) WEmerald else WDim, fontSize = 13.sp)
            if (w?.isAlive != true && state != null && state.nextRiseMs > nowEpochMs) {
                Text("Next rises in ${formatCountdown(state.nextRiseMs - nowEpochMs)}", color = WInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun WyrmHealth(w: WyrmInfo) {
    Column(Modifier.fillMaxWidth().background(WSlate, RoundedCornerShape(8.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Text("Health", color = WBronze, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("${formatTactical(w.hp)} / ${formatTactical(w.maxHp)}", color = WInk, fontSize = 13.sp)
        }
        val ph = WyrmPhase.of(w.phase)
        Canvas(Modifier.fillMaxWidth().height(18.dp).testTag("wyrm_hp")) {
            drawRoundRect(WSlateHi, size = size, cornerRadius = CornerRadius(8f))
            drawRoundRect(phaseColor(ph), size = Size(size.width * w.hpFraction, size.height), cornerRadius = CornerRadius(8f))
            for (f in listOf(1f / 3f, 2f / 3f)) drawLine(WInk.copy(alpha = 0.7f), Offset(size.width * f, 0f), Offset(size.width * f, size.height), strokeWidth = 3f)
        }
        Row { listOf("Fury", "Wings", "Scales").forEach { Text(it, color = WDim, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) } }
    }
}

@Composable
private fun PhaseCards(current: WyrmPhase?) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        WyrmPhase.entries.forEach { p ->
            val on = p == current
            Row(Modifier.fillMaxWidth().background(if (on) phaseColor(p).copy(alpha = 0.18f) else WSlate, RoundedCornerShape(8.dp))
                .border(BorderStroke(if (on) 1.5.dp else 1.dp, if (on) phaseColor(p) else WSlateHi), RoundedCornerShape(8.dp)).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(p.icon, fontSize = 20.sp, modifier = Modifier.width(30.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.label + if (on) "  • NOW" else "", color = if (on) phaseColor(p) else WInk, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(p.rules, color = WDim, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun MyStanding(state: WyrmState?) {
    val m = state?.mine
    Row(Modifier.fillMaxWidth().background(WSlate, RoundedCornerShape(8.dp)).padding(10.dp)) {
        listOf("Your damage" to formatTactical(m?.damage ?: 0), "Hits" to "${m?.hits ?: 0}",
            "Rank" to (m?.rank?.let { "#$it" } ?: "—"), "Scales earned" to formatTactical(m?.scales ?: 0)).forEach { (k, v) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(v, color = WInk, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(k, color = WDim, fontSize = 11.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun BoardRow(rank: Int, name: String, damage: Long, extra: String) {
    Row(Modifier.fillMaxWidth().background(WSlate, RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(when (rank) { 1 -> "🥇"; 2 -> "🥈"; 3 -> "🥉"; else -> "#$rank" }, color = WBronze, fontSize = 14.sp, modifier = Modifier.width(36.dp))
        Text(name, color = WInk, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(formatTactical(damage), color = WEmerald, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(extra, color = WDim, fontSize = 11.sp)
        }
    }
}

@Composable
private fun RewardsCard() {
    Column(Modifier.fillMaxWidth().background(WSlate, RoundedCornerShape(8.dp)).border(BorderStroke(1.dp, WBronze.copy(alpha = 0.5f)), RoundedCornerShape(8.dp))
        .padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Rewards (by mail when it falls or leaves)", color = WBronze, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        WyrmRewards.ranks.forEach { (k, v) ->
            Row { Text(k, color = WInk, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(78.dp)); Text(v, color = WDim, fontSize = 12.sp) }
        }
        Text(WyrmRewards.ALLIANCES, color = WDim, fontSize = 12.sp)
        Text(WyrmRewards.SLAIN, color = WEmerald, fontSize = 12.sp)
    }
}

@Composable
private fun WyrmButton(text: String, color: Color, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Text(text, color = if (enabled) WObsidian else WDim, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.clip(RoundedCornerShape(8.dp)).background(if (enabled) color else WSlateHi)
            .clickable(enabled = enabled, onClick = onClick).padding(vertical = 12.dp))
}

@Composable
private fun StrikeDialog(w: WyrmInfo, empire: PlayerEmpire, onStrike: (Army) -> Unit, onDismiss: () -> Unit) {
    var army by remember { mutableStateOf(Army.of(empire).scaled(0.5f)) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = WSlate,
        title = { Text("Strike ${w.name}", color = WBronze, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(WyrmPhase.of(w.phase).let { "${it.icon} ${it.label}: ${it.rules}" }, color = WDim, fontSize = 12.sp)
                ArmyPicker(home = Army.of(empire), army = army, onChange = { army = it }, accent = WEmerald,
                    cap = com.example.data.Research.marchCap(empire))
            }
        },
        confirmButton = { TextButton(onClick = { onStrike(army) }, enabled = !army.isEmpty, modifier = Modifier.testTag("wyrm_strike_go")) {
            Text("March", color = if (army.isEmpty) WDim else WEmerald, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = WDim) } }
    )
}

@Composable
private fun WyrmShopDialog(shop: WyrmShop?, onBuy: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = WSlate,
        title = { Text("Scales Shop • 🪙 ${formatTactical(shop?.scales ?: 0)}", color = WViolet, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (shop == null) Text("Loading…", color = WDim)
                shop?.items.orEmpty().forEach { it ->
                    val can = it.left > 0 && (shop?.scales ?: 0) >= it.price
                    Row(Modifier.fillMaxWidth().background(WSlateHi, RoundedCornerShape(6.dp)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(it.title, color = WInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("${it.left} of ${it.weekly} left this week", color = WDim, fontSize = 11.sp)
                        }
                        Text("🪙 ${it.price}", color = if (can) WObsidian else WDim, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(if (can) WViolet else WSlate)
                                .clickable(enabled = can) { onBuy(it.key) }.padding(horizontal = 10.dp, vertical = 6.dp).testTag("wyrm_buy_${it.key}"))
                    }
                }
                Text("Limits reset when the next Wyrm rises.", color = WDim, fontSize = 11.sp)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = WDim) } }
    )
}

@Composable
private fun CosmeticsDialog(shop: WyrmShop?, onSet: (String?, String?) -> Unit, onDismiss: () -> Unit) {
    var title by remember(shop?.title) { mutableStateOf(shop?.title) }
    var frame by remember(shop?.frame) { mutableStateOf(shop?.frame) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = WSlate,
        title = { Text("Titles & Frames", color = WBronze, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (shop != null && shop.titles.isEmpty() && shop.frames.isEmpty()) {
                    Text("Strike the killing blow, or finish in the top 3, when the Ancient Wyrm is slain to earn the Wyrmslayer title and the Wyrmscale frame.",
                        color = WDim, fontSize = 13.sp)
                }
                if (shop?.titles?.isNotEmpty() == true) {
                    Text("Title", color = WInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Choice("None", title == null) { title = null }
                    shop.titles.forEach { t -> Choice(Cosmetics.titleName(t) ?: t, title == t) { title = t } }
                }
                if (shop?.frames?.isNotEmpty() == true) {
                    Text("Avatar frame", color = WInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Choice("Gold (default)", frame == null) { frame = null }
                    shop.frames.forEach { f ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(22.dp).border(BorderStroke(3.dp, frameBrush(f) ?: Brush.linearGradient(listOf(WBronze, WBronze))), CircleShape))
                            Spacer(Modifier.width(8.dp))
                            Choice(Cosmetics.frameName(f) ?: f, frame == f) { frame = f }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSet(title, frame); onDismiss() }, enabled = shop != null && (shop.titles.isNotEmpty() || shop.frames.isNotEmpty())) {
                Text("Save", color = WBronze, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = WDim) } }
    )
}

@Composable
private fun Choice(label: String, on: Boolean, onClick: () -> Unit) {
    Text((if (on) "◉ " else "○ ") + label, color = if (on) WBronze else WInk, fontSize = 14.sp,
        modifier = Modifier.clickable(onClick = onClick).padding(vertical = 3.dp))
}

/** A Wyrm strike's report (opened from Mail like any battle). */
@Composable
fun WyrmStrikeReport(log: BattleLog, s: WyrmStrike, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(WObsidian).statusBarsPadding().navigationBarsPadding()) {
            ReportTitleBar("Wyrm Strike", onBack = onDismiss)
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Column(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Color(0xFF1E3A2C), Color(0xFF2A1E3A))), RoundedCornerShape(10.dp))
                        .padding(12.dp)) {
                        Text(if (s.slain) "WYRM SLAIN!" else "STRIKE LANDED", color = if (s.slain) Color(0xFFF2C14E) else WEmerald, fontSize = 24.sp,
                            fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.testTag("wyrm_report_verdict"))
                        Text("${log.attackerName} vs ${s.name} (level ${s.level}) • ${s.rounds} / 10 rounds", color = WInk, fontSize = 13.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("Damage dealt", color = WDim, fontSize = 12.sp)
                        Text(formatTactical(s.damage), color = WInk, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                            drawRoundRect(WSlateHi, size = size, cornerRadius = CornerRadius(7f))
                            val before = s.hpBefore.toFloat() / s.maxHp; val after = s.hpAfter.toFloat() / s.maxHp
                            drawRoundRect(WEmber.copy(alpha = 0.6f), size = Size(size.width * before, size.height), cornerRadius = CornerRadius(7f))
                            drawRoundRect(phaseColor(s.phaseEnd), size = Size(size.width * after, size.height), cornerRadius = CornerRadius(7f))
                        }
                        Text("Health ${formatTactical(s.hpBefore)} → ${formatTactical(s.hpAfter)} • ${s.phaseStart.label}" +
                            if (s.phaseEnd != s.phaseStart) " → ${s.phaseEnd.label}" else "", color = WDim, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        Text("Sent ${formatTactical(s.sent)} • wounded ${formatTactical(s.wounded)} (hospital, overflow to the Sanctuary) • nobody died",
                            color = WInk, fontSize = 12.sp)
                    }
                }
                if (s.stacks.isNotEmpty()) item {
                    Column(Modifier.fillMaxWidth().background(WSlate, RoundedCornerShape(8.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Your layers, front to back", color = WBronze, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        s.stacks.forEach { st ->
                            Row {
                                Text("T${st.tier} ${st.type.displayName}" + if (st.soaked > 0) " 🛡" else "", color = WInk, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                Text("${formatTactical(st.start)} → ${formatTactical(st.left)}", color = if (st.dead > 0) WEmber else WInk, fontSize = 13.sp)
                            }
                        }
                    }
                }
                item { Text("Round by round", color = WBronze, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                items(s.feed.withIndex().toList(), key = { it.index }) { (_, e) ->
                    Row { Text("R${e.first}", color = WDim, fontSize = 12.sp, modifier = Modifier.width(32.dp)); Text(e.second, color = WInk, fontSize = 13.sp) }
                }
            }
        }
    }
}
