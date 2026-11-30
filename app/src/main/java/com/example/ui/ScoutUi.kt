package com.example.ui

import androidx.compose.foundation.BorderStroke
import com.example.data.BuildingType
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ResourceType
import com.example.data.ScoutReport
import com.example.data.Scouting
import com.example.data.formatCompact
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ParchmentIvory

private val ScoutGold = Color(0xFFF1DFAE)
private val ScoutDim = Color(0xFFBDB3A0)
private val ScoutRed = Color(0xFFFF6B5E)
private val ScoutPanel = Color(0xFF221810)

private fun resIcon(r: ResourceType) = when (r) {
    ResourceType.FOOD -> "🌾"
    ResourceType.TIMBER -> "🪵"
    ResourceType.STONE -> "🪨"
    ResourceType.GOLD -> "🪙"
}

/** A full scout report on parchment. Sections the scout's Watchtower couldn't see show the intel level that unlocks them. */
@Composable
fun ScoutReportDialog(report: ScoutReport, myUid: String, nowEpochMs: Long, onDismiss: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val iWasScouted = report.targetId == myUid && report.scoutId != myUid
    val lv = report.intelLevel.toLong()
    val changes by com.example.data.Mail.changes.collectAsState()
    val starred = androidx.compose.runtime.remember(changes) { report.id in com.example.data.Mail.starred(ctx) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF14110F)).statusBarsPadding().navigationBarsPadding()) {
            ReportTitleBar("Scout Report", onBack = onDismiss)
            ParchmentPage {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (iWasScouted) "You Were Scouted" else "Scout Successful", color = if (iWasScouted) PaperRed else PaperInk,
                            fontSize = 24.sp, modifier = Modifier.weight(1f))
                        ReportActions(starred,
                            onDelete = { com.example.data.Mail.hide(ctx, report.id); onDismiss() },
                            onStar = { com.example.data.Mail.toggleStar(ctx, report.id) })
                    }
                    Text(reportStamp(report.createdAtMs) + "  •  Intel Lv $lv", color = PaperInk, fontSize = 14.sp,
                        modifier = Modifier.align(Alignment.End).padding(end = 18.dp))
                    Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp).height(1.dp).background(Color(0x44000000)))
                    ReportBanner("banner_scout", com.example.R.drawable.img_citadel_hero_1795493494089)
                    if (iWasScouted) {
                        Text("${report.scoutName} sent scouts into your castle. This is what they saw.", color = PaperRed, fontSize = 15.sp,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp))
                    }

                    // ---- target
                    TanHeader("Target")
                    PaperPanel {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                            Box(Modifier.size(64.dp).background(Color(0xFFD8CCB4), RoundedCornerShape(3.dp)), contentAlignment = Alignment.Center) {
                                Text("🏰", fontSize = 32.sp)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text((if (report.allianceTag.isNotBlank()) "(${report.allianceTag})" else "") + report.targetName,
                                    color = PaperInk, fontSize = 18.sp, maxLines = 1)
                                Text("X:${report.coordX} Y:${report.coordY}", color = PaperBlue, fontSize = 17.sp)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Keep Lv ${report.keepLevel}", color = PaperInk, fontSize = 14.sp)
                                Text("⚔ ${formatCompact(report.power)}", color = PaperRed, fontSize = 14.sp)
                            }
                        }
                    }

                    // ---- resources
                    val res = report.resources
                    TanHeader(if (res == null || report.exactResources) "Resources Available for Plunder" else "Resources (rough)",
                        if (res == null) "🔒" else null)
                    PaperPanel {
                        if (res == null) LockedNote("Watchtower intel Lv 3 shows their vaults.")
                        else {
                            val pre = if (report.exactResources) "" else "~"
                            ResourceType.entries.forEachIndexed { i, r ->
                                PaperRow(resIcon(r), r.displayName, pre + "%,d".format(res[r] ?: 0L), shaded = i % 2 == 1)
                            }
                        }
                    }

                    // ---- defences
                    val wall = report.buildings?.get(BuildingType.WALL)
                    TanHeader("City Defense", wall?.let { "Wall Lv $it" } ?: "🔒")
                    if (wall == null) PaperPanel { LockedNote("Watchtower intel Lv 16 shows building levels, including the wall.") }

                    // ---- troops
                    val troops = report.troops
                    val army = report.armySize
                    val pre = if (report.exactTroops) "" else "~"
                    TanHeader("Garrison", army?.let { pre + "%,d".format(it) } ?: "🔒")
                    PaperPanel {
                        when {
                            troops != null -> {
                                val home = troops.filter { it.value > 0 }
                                if (home.isEmpty()) Text("No troops at home.", color = PaperRed, fontSize = 15.sp, modifier = Modifier.fillMaxWidth().padding(14.dp), textAlign = TextAlign.Center)
                                home.entries.forEachIndexed { i, (t, n) -> PaperRow(troopEmblem(t), t.displayName, pre + "%,d".format(n), shaded = i % 2 == 1) }
                            }
                            army != null -> LockedNote("Watchtower intel Lv 10 shows troops by type.")
                            else -> LockedNote("Watchtower intel Lv 7 shows the size of their army.")
                        }
                    }

                    // ---- buildings
                    val buildings = report.buildings
                    TanHeader("Buildings", if (buildings == null) "🔒" else null)
                    PaperPanel {
                        if (buildings == null) LockedNote("Watchtower intel Lv 16 shows building levels.")
                        else buildings.entries.sortedByDescending { it.value }.forEachIndexed { i, (b, l) -> PaperRow("🏛", b.displayName, "Lv $l", shaded = i % 2 == 1, valueColor = PaperInk) }
                    }

                    // ---- research
                    val research = report.research
                    TanHeader("Research", if (research == null) "🔒" else null)
                    PaperPanel {
                        if (research == null) LockedNote("Watchtower intel Lv 19 shows research.")
                        else {
                            val done = research.filter { it.value > 0 }
                            if (done.isEmpty()) Text("No research yet.", color = PaperDim, fontSize = 15.sp, modifier = Modifier.padding(8.dp))
                            done.entries.forEachIndexed { i, (r, l) -> PaperRow(r.icon, r.title, "Lv $l (+${l * r.perLevel}%)", shaded = i % 2 == 1, valueColor = PaperInk) }
                        }
                    }

                    // ---- under way
                    val act = report.activity
                    TanHeader("Under Way", if (act == null) "🔒" else null)
                    PaperPanel {
                        if (act == null) LockedNote("Watchtower intel Lv 22 shows what they're working on.")
                        else {
                            PaperRow("🔨", "Building", act.building?.displayName ?: "Nothing", valueColor = PaperInk)
                            PaperRow("⚔", "Training", act.training?.let { "${formatCompact(act.trainingQty)} ${it.displayName}" } ?: "Nothing", shaded = true, valueColor = PaperInk)
                            PaperRow("📜", "Researching", act.research?.title ?: "Nothing", valueColor = PaperInk)
                            PaperRow("⌛", "Hourglasses", "${act.hourglasses}", shaded = true, valueColor = PaperInk)
                        }
                    }

                    if (!iWasScouted) {
                        val next = Scouting.nextTier(lv)
                        Text(next?.let { "Upgrade your Watchtower to see more. Next: ${it.label} at intel Lv ${it.level}." } ?: "Your Watchtower sees everything.",
                            color = PaperDim, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(16.dp))
                    } else Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun LockedNote(text: String) {
    Text("🔒  $text", color = PaperRed, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp))
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Surface(color = ScoutPanel, border = BorderStroke(1.dp, CrownGold.copy(alpha = 0.35f)), shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = ScoutGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.height(2.dp))
            content()
        }
    }
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = ScoutDim, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, color = ParchmentIvory, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@Composable
private fun Locked(what: String, level: Int) {
    Surface(color = Color(0xFF140E09), border = BorderStroke(1.dp, Color(0xFF4A4036)), shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Lock, null, tint = Color(0xFF8C8170), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(what, color = Color(0xFF8C8170), fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text("Intel Lv $level", color = Color(0xFF8C8170), fontSize = 12.sp)
        }
    }
}

/** The Watchtower's list of reports: castles you scouted, and lords who scouted you. */
@Composable
fun ScoutReportsScreen(
    reports: List<ScoutReport>,
    myUid: String,
    watchtowerLevel: Long,
    nowEpochMs: Long,
    onRefresh: () -> Unit,
    onOpen: (ScoutReport) -> Unit,
    onDismiss: () -> Unit
) {
    LaunchedEffect(Unit) { onRefresh() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A120B), Color(0xFF070504))))) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(Color(0xFF4A3520), Color(0x004A3520))))
                        .padding(start = 18.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("WATCHTOWER", color = ScoutGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 24.sp,
                        modifier = Modifier.weight(1f))
                    Text("Lv $watchtowerLevel", color = ScoutDim, fontFamily = FontFamily.Serif, fontSize = 15.sp)
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Close", tint = CrownGold, modifier = Modifier.size(30.dp)) }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tap an enemy castle on the Realm map and choose Scout. Reports land here.",
                        color = ScoutDim, fontSize = 13.sp)
                    if (reports.isEmpty()) {
                        Text("No scout reports yet.", color = ParchmentIvory, fontFamily = FontFamily.Serif, fontSize = 16.sp,
                            modifier = Modifier.padding(top = 20.dp).fillMaxWidth(), textAlign = TextAlign.Center)
                    }
                    reports.forEach { r ->
                        val incoming = r.targetId == myUid && r.scoutId != myUid
                        Surface(
                            color = ScoutPanel,
                            border = BorderStroke(1.dp, if (incoming) ScoutRed.copy(alpha = 0.6f) else CrownGold.copy(alpha = 0.4f)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().clickable { onOpen(r) }
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (incoming) "👁" else "🔭", fontSize = 26.sp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (incoming) "${r.scoutName} scouted you" else r.targetName,
                                        color = if (incoming) ScoutRed else ParchmentIvory,
                                        fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp
                                    )
                                    Text(
                                        if (incoming) "They saw intel Lv ${r.intelLevel}"
                                        else "Keep Lv ${r.keepLevel} • Power ${formatCompact(r.power)} • Intel Lv ${r.intelLevel}",
                                        color = ScoutDim, fontSize = 12.sp
                                    )
                                }
                                Text(agoText(r.createdAtMs, nowEpochMs), color = ScoutDim, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
