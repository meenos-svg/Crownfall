package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AllianceStats
import com.example.data.AllianceTab
import com.example.data.AllianceTechConfig
import com.example.data.AllianceTechState
import com.example.data.DonationCard
import com.example.data.DonationResult
import com.example.data.DonorRank
import com.example.data.PlayerEmpire
import com.example.data.RankPeriod
import com.example.data.TechNodeState
import com.example.data.formatCompact
import com.example.data.formatCountdown

private val TBg = Color(0xFF121318)
private val TCard = Color(0xFF1B1D24)
private val TEdge = Color(0xFF2C2F38)
private val TGold = Color(0xFFC69C53)
private val TText = Color(0xFFEDE6D6)
private val TDim = Color(0xFF8E8A80)
private val TRed = Color(0xFFD9534F)
private val TGreen = Color(0xFF4FC07A)
private val TPurple = Color(0xFFB57CFF)

private fun hms(sec: Long): String = "%02d:%02d:%02d".format(sec / 3600, sec % 3600 / 60, sec % 60)

/** Alliance Technology (part 117): 4 tabs, donations with crits, R4/R5 research timers, rankings. */
@Composable
fun AllianceTechScreen(
    empire: PlayerEmpire, state: AllianceTechState?, nowMs: Long, lastDonation: DonationResult?, rankings: List<DonorRank>,
    onLoad: () -> Unit, onDonate: (String, Int) -> Unit, onResearch: (String) -> Unit, onRecommend: (String?) -> Unit,
    onClearCooldown: () -> Unit, onLoadRankings: (RankPeriod) -> Unit, onOpenShop: () -> Unit, onDismiss: () -> Unit
) {
    LaunchedEffect(Unit) { onLoad() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var ranksOpen by remember { mutableStateOf(false) }
    val st = state ?: AllianceTechState()
    // a research timer that just ran out: reload so the new level shows
    val due = st.nodes.any { it.researchEndsMs != null && it.researchEndsMs <= nowMs }
    LaunchedEffect(due) { if (due) onLoad() }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(TBg).statusBarsPadding().navigationBarsPadding().testTag("alliance_tech_screen")) {
            ReportTitleBar("Alliance Technology", onBack = onDismiss) {
                Row {
                    Text("🏆", fontSize = 22.sp, modifier = Modifier.clickable { ranksOpen = true }.padding(8.dp).testTag("atech_rankings"))
                    Text("🏅", fontSize = 22.sp, modifier = Modifier.clickable { onOpenShop() }.padding(8.dp).testTag("atech_shop"))
                }
            }
            TechHeader(st, nowMs, empire, onClearCooldown)
            TabRow(selectedTabIndex = tab, containerColor = TBg, contentColor = TGold) {
                AllianceTab.entries.forEachIndexed { i, t ->
                    Tab(selected = tab == i, onClick = { tab = i }, modifier = Modifier.testTag("atech_tab_$i"),
                        text = { Text("${t.icon} ${t.title}", fontSize = 12.sp, maxLines = 1, color = if (tab == i) TGold else TDim) })
                }
            }
            val t = AllianceTab.entries[tab]
            val levels = st.levels
            val inTab = st.nodes.filter { it.def.tab == t }
            // the Recommended node is pinned to the top of its tab
            val ordered = inTab.sortedBy { if (it.def.id == st.recommended) 0 else 1 }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (st.nodes.isEmpty()) item {
                    Text(if (state == null) "Loading…" else "Join an alliance to see its technology.", color = TDim, fontSize = 14.sp,
                        modifier = Modifier.fillMaxWidth().padding(top = 40.dp), textAlign = TextAlign.Center)
                }
                items(ordered, key = { it.def.id }) { n -> NodeRow(n, levels, n.def.id == st.recommended, nowMs) { open = n.def.id } }
            }
        }
    }
    open?.let { id ->
        st.node(id)?.let { n ->
            DonationModal(n, st, empire, nowMs, lastDonation?.takeIf { it.node == id }, onDonate = { card -> onDonate(id, card) },
                onResearch = { onResearch(id) }, onRecommend = onRecommend, onClearCooldown = onClearCooldown, onDismiss = { open = null })
        }
    }
    if (ranksOpen) RankingsDialog(rankings, onLoadRankings) { ranksOpen = false }
}

@Composable
private fun TechHeader(st: AllianceTechState, nowMs: Long, empire: PlayerEmpire, onClearCooldown: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("🏅 ${formatCompact(st.honorCoins)} Honor", color = TText, fontSize = 13.sp)
            Text("💰 ${formatCompact(st.funds)} Alliance Funds", color = TText, fontSize = 13.sp)
        }
        CooldownBar(st, nowMs, empire, onClearCooldown)
        st.researching(nowMs).forEach { r ->
            Text("🔬 Researching ${r.def.title} Lv ${r.level + 1} • ${formatCountdown((r.researchEndsMs ?: nowMs) - nowMs)}", color = TGreen, fontSize = 12.sp)
        }
        Text("Research slots: ${st.researching(nowMs).size}/${st.slots}", color = TDim, fontSize = 11.sp)
    }
}

@Composable
private fun CooldownBar(st: AllianceTechState, nowMs: Long, empire: PlayerEmpire, onClearCooldown: () -> Unit) {
    val left = st.cooldownLeft(nowMs)
    val hot = st.overheated(nowMs)
    val frac = (left.toFloat() / st.cooldownCapSec).coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth().testTag("donation_cooldown")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (hot) "Overheated / Cooling Down ${hms(left)}" else "Donation cooldown ${hms(left)} / ${hms(st.cooldownCapSec)}",
                color = if (hot) TRed else TDim, fontSize = 12.sp, fontWeight = if (hot) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
            if (left > 0) {
                val gems = (left + 59) / 60
                Text("Clear 💎$gems", color = if (empire.gems >= gems) TGold else TDim, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).border(BorderStroke(1.dp, TGold), RoundedCornerShape(6.dp))
                        .clickable(enabled = empire.gems >= gems) { onClearCooldown() }.padding(horizontal = 8.dp, vertical = 3.dp).testTag("clear_cooldown"))
            }
        }
        Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(TEdge)) {
            Box(Modifier.fillMaxWidth(frac).height(6.dp).background(if (hot) TRed else TGold))
        }
    }
}

@Composable
private fun Stars(filled: Int, size: Int = 14) {
    Row { repeat(AllianceTechConfig.SUB_STARS) { i -> Text(if (i < filled) "★" else "☆", color = if (i < filled) TGold else TEdge, fontSize = size.sp) } }
}

@Composable
private fun NodeIcon(n: TechNodeState, size: Int) {
    val art = n.def.art?.let { namedArt(it) } ?: 0
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF262932)), contentAlignment = Alignment.Center) {
        if (art != 0) Image(painterResource(art), null, Modifier.size((size - 4).dp))
        else Text(n.def.icon, fontSize = (size / 2).sp)
    }
}

private fun statLine(n: TechNodeState, level: Int) =
    n.def.statsAt(level).entries.joinToString(" • ") { (k, v) -> "${AllianceStats.label(k)} ${AllianceStats.format(k, v)}" }

@Composable
private fun NodeRow(n: TechNodeState, levels: Map<String, Int>, recommended: Boolean, nowMs: Long, onClick: () -> Unit) {
    val locked = !n.unlocked
    val border = when { recommended -> BorderStroke(2.dp, Brush.horizontalGradient(listOf(TGold, Color(0xFFFFE08A), TGold)))
                        n.full && !n.researching(nowMs) -> BorderStroke(1.dp, TGreen); else -> BorderStroke(1.dp, TEdge) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(TCard).border(border, RoundedCornerShape(10.dp))
        .clickable(onClick = onClick).padding(10.dp).alpha(if (locked) 0.55f else 1f).testTag("atech_node_${n.def.id}"),
        verticalAlignment = Alignment.CenterVertically) {
        NodeIcon(n, 46)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(n.def.title, color = TText, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                if (recommended) Text("  ★ Recommended", color = TGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Lv ${n.level}/${n.def.maxLevel}  ", color = TDim, fontSize = 12.sp)
                if (!n.maxed) Stars(n.stars)
            }
            when {
                locked -> Text("🔒 Requires " + n.missing(levels).joinToString(", "), color = TRed, fontSize = 11.sp)
                n.researching(nowMs) -> Text("🔬 Researching • ${formatCountdown((n.researchEndsMs ?: nowMs) - nowMs)}", color = TGreen, fontSize = 11.sp)
                n.maxed -> Text(statLine(n, n.level) + " (max)", color = TGold, fontSize = 11.sp)
                n.full -> Text("Ready to research", color = TGreen, fontSize = 11.sp)
                else -> Text(if (n.level > 0) statLine(n, n.level) else "Next: " + statLine(n, 1), color = TDim, fontSize = 11.sp, maxLines = 2)
            }
        }
    }
}

@Composable
private fun DonationModal(
    n: TechNodeState, st: AllianceTechState, empire: PlayerEmpire, nowMs: Long, last: DonationResult?,
    onDonate: (Int) -> Unit, onResearch: () -> Unit, onRecommend: (String?) -> Unit, onClearCooldown: () -> Unit, onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(14.dp)).background(TBg).border(BorderStroke(1.dp, TGold), RoundedCornerShape(14.dp))) {
            Column(Modifier.padding(14.dp).verticalScroll(rememberScrollState()).testTag("donation_modal"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NodeIcon(n, 54)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(n.def.title, color = TGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                        Text("Lv ${n.level}/${n.def.maxLevel} • ${n.def.tab.title}", color = TDim, fontSize = 12.sp)
                    }
                    Text("✕", color = TDim, fontSize = 20.sp, modifier = Modifier.clickable(onClick = onDismiss).padding(6.dp))
                }
                // current -> next
                n.def.stats.keys.forEach { k ->
                    val cur = (n.def.stats[k] ?: 0.0) * n.level
                    val nxt = (n.def.stats[k] ?: 0.0) * (n.level + 1)
                    Row {
                        Text(AllianceStats.label(k), color = TText, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text(AllianceStats.format(k, cur) + if (!n.maxed) "  →  " + AllianceStats.format(k, nxt) else "  (max)",
                            color = TGold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    if (k in AllianceStats.PENDING) Text("Takes effect once alliance forts get build timers.", color = TDim, fontSize = 10.sp)
                }
                if (!n.maxed) {
                    // the bar in 5 sub-stars
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Stars(n.stars, 18)
                        Spacer(Modifier.weight(1f))
                        Text("${"%,d".format(n.xp)} / ${"%,d".format(n.need ?: 0L)}", color = TDim, fontSize = 12.sp)
                    }
                    Row(Modifier.fillMaxWidth().height(10.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        repeat(AllianceTechConfig.SUB_STARS) { i ->
                            val seg = ((n.progress * AllianceTechConfig.SUB_STARS) - i).coerceIn(0f, 1f)
                            Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(3.dp)).background(TEdge)) {
                                Box(Modifier.fillMaxWidth(seg).height(10.dp).background(TGold))
                            }
                        }
                    }
                }
                when {
                    n.maxed -> Text("Fully researched.", color = TGold, fontSize = 13.sp)
                    !n.unlocked -> Text("🔒 Requires " + n.missing(st.levels).joinToString(", "), color = TRed, fontSize = 13.sp)
                    n.researching(nowMs) -> Text("🔬 Researching level ${n.level + 1}… ${formatCountdown((n.researchEndsMs ?: nowMs) - nowMs)}",
                        color = TGreen, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    n.full -> {
                        val busy = st.researching(nowMs).size >= st.slots
                        val label = when {
                            !st.canResearch -> "Waiting for R4/R5 to Research"
                            busy -> "Research slot busy"
                            else -> "Research • ${formatCountdown((n.secs ?: 0L) * 1000L)}"
                        }
                        BigButton(label, enabled = st.canResearch && !busy, color = TGreen, tag = "atech_research") { onResearch() }
                    }
                    else -> {
                        CooldownBar(st, nowMs, empire, onClearCooldown)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            st.cards.forEach { c -> CardButton(c, st, empire, nowMs, Modifier.weight(1f)) { onDonate(c.card) } }
                        }
                        Text("Every donation rolls x2 (18%), x5 (5%) or x10 (2%) on points, Honor and Funds" +
                            (if (st.rewardPct > 0) ". Generous Tribute adds +${"%.0f".format(st.rewardPct)}% Honor & Funds." else "."),
                            color = TDim, fontSize = 10.sp)
                    }
                }
                if (st.canResearch) {
                    val rec = st.recommended == n.def.id
                    Text(if (rec) "★ Remove Recommended" else "☆ Mark as Recommended", color = TGold, fontSize = 12.sp,
                        modifier = Modifier.clickable { onRecommend(if (rec) null else n.def.id) }.padding(vertical = 4.dp).testTag("atech_recommend"))
                }
            }
            CritPopup(last, Modifier.align(Alignment.Center))
        }
    }
}

@Composable
private fun CardButton(c: DonationCard, st: AllianceTechState, empire: PlayerEmpire, nowMs: Long, modifier: Modifier, onClick: () -> Unit) {
    val hot = c.card != 3 && st.overheated(nowMs)
    val ok = !hot && c.affordable(empire)
    val (title, cost) = when (c.card) {
        1 -> "Basic" to (if (c.free) "FREE today" else "${c.resIcon} ${formatCompact(c.amount)}")
        2 -> "Advanced" to "${c.resIcon} ${formatCompact(c.amount)}"
        else -> "Premium" to "💎 ${c.gems}"
    }
    val accent = when (c.card) { 1 -> TText; 2 -> Color(0xFF6FB7FF); else -> TPurple }
    Column(modifier.clip(RoundedCornerShape(10.dp)).background(TCard).border(BorderStroke(1.dp, if (ok) accent.copy(alpha = 0.7f) else TEdge), RoundedCornerShape(10.dp))
        .clickable(enabled = ok, onClick = onClick).padding(vertical = 10.dp, horizontal = 4.dp).alpha(if (ok) 1f else 0.5f).testTag("donate_card_${c.card}"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(cost, color = TText, fontSize = 12.sp, textAlign = TextAlign.Center)
        Text("+${formatCompact(c.points)} pts", color = TGold, fontSize = 11.sp)
        Text("+${formatCompact(c.points)} 🏅 💰", color = TDim, fontSize = 10.sp)
        if (hot) Text("Overheated", color = TRed, fontSize = 10.sp)
    }
}

@Composable
private fun BigButton(text: String, enabled: Boolean, color: Color, tag: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(8.dp)).background(if (enabled) color else TEdge)
        .clickable(enabled = enabled, onClick = onClick).testTag(tag), contentAlignment = Alignment.Center) {
        Text(text, color = if (enabled) Color.White else TDim, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

/** Floats "CRIT x5! +2,000 Honor!" up and away when a donation rolls x2 or better. */
@Composable
private fun CritPopup(r: DonationResult?, modifier: Modifier) {
    if (r == null || r.mult < 2) return
    val anim = remember(r.stamp) { Animatable(0f) }
    LaunchedEffect(r.stamp) { anim.animateTo(1f, tween(1600)) }
    if (anim.value >= 1f) return
    val color = when (r.mult) { 10 -> Color(0xFFFF6BD6); 5 -> TPurple; else -> TGold }
    Column(modifier.padding(bottom = (anim.value * 140).dp).alpha(1f - anim.value * anim.value).testTag("crit_popup"),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(r.title, color = color, fontSize = (26 + r.mult).sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Serif)
        Text("+${"%,d".format(r.honor)} Honor!", color = color, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun RankingsDialog(rows: List<DonorRank>, onLoad: (RankPeriod) -> Unit, onDismiss: () -> Unit) {
    var period by remember { mutableStateOf(RankPeriod.DAILY) }
    LaunchedEffect(period) { onLoad(period) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(TBg).statusBarsPadding().navigationBarsPadding().testTag("atech_rankings_page")) {
            ReportTitleBar("Donation Rankings", onBack = onDismiss)
            TabRow(selectedTabIndex = period.ordinal, containerColor = TBg, contentColor = TGold) {
                RankPeriod.entries.forEach { p ->
                    Tab(selected = period == p, onClick = { period = p }, text = { Text(p.title, color = if (period == p) TGold else TDim) })
                }
            }
            Text(when (period) { RankPeriod.DAILY -> "Resets 00:00 UTC"; RankPeriod.WEEKLY -> "Resets Monday 00:00 UTC"; else -> "Since joining this alliance" },
                color = TDim, fontSize = 11.sp, modifier = Modifier.padding(12.dp, 6.dp))
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (rows.isEmpty()) item { Text("No donations yet.", color = TDim, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(top = 40.dp), textAlign = TextAlign.Center) }
                itemsIndexed(rows, key = { _, r -> r.playerId }) { i, r ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(TCard).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(when (i) { 0 -> "🥇"; 1 -> "🥈"; 2 -> "🥉"; else -> "${i + 1}" }, color = TGold, fontSize = 16.sp, modifier = Modifier.width(36.dp))
                        Text(r.name, color = TText, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text("%,d".format(r.points), color = TGold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
