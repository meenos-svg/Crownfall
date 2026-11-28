package com.example.ui

import androidx.compose.foundation.BorderStroke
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

/** A full scout report. Sections the scout's Watchtower couldn't see show what level unlocks them. */
@Composable
fun ScoutReportDialog(report: ScoutReport, myUid: String, nowEpochMs: Long, onDismiss: () -> Unit) {
    val iWasScouted = report.targetId == myUid && report.scoutId != myUid
    val lv = report.intelLevel.toLong()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            color = Color(0xFF17100A), border = BorderStroke(2.dp, Color(0xFFB08A55)), shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(0.94f).heightIn(max = 640.dp)
        ) {
            Column {
                Row(
                    Modifier.fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(Color(0xFF4A3520), Color(0x004A3520))))
                        .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(if (iWasScouted) "YOU WERE SCOUTED" else "SCOUT REPORT", color = ScoutGold,
                            fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text(agoText(report.createdAtMs, nowEpochMs) + " • Intel Lv $lv", color = ScoutDim, fontSize = 12.sp)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Close", tint = CrownGold, modifier = Modifier.size(28.dp)) }
                }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (iWasScouted) {
                        Text("${report.scoutName} sent scouts into your castle. This is what they saw.",
                            color = ScoutRed, fontFamily = FontFamily.Serif, fontSize = 15.sp)
                    }
                    // who
                    Section("🏰  ${report.targetName}") {
                        val tag = if (report.allianceTag.isNotBlank()) "[${report.allianceTag}]  " else ""
                        Line("Alliance", tag.ifBlank { "None" }.trim())
                        Line("Keep", "Lv ${report.keepLevel}")
                        Line("Power", formatCompact(report.power))
                        Line("Location", "(${report.coordX}, ${report.coordY})")
                    }
                    val res = report.resources
                    if (res != null) Section(if (report.exactResources) "💰  Resources" else "💰  Resources (rough)") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            ResourceType.entries.forEach { r ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(resIcon(r), fontSize = 20.sp)
                                    Text((if (report.exactResources) "" else "~") + formatCompact(res[r] ?: 0L),
                                        color = ParchmentIvory, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            }
                        }
                    } else Locked("Resources", 3)

                    val troops = report.troops
                    val army = report.armySize
                    if (troops != null) Section(if (report.exactTroops) "⚔  Troops" else "⚔  Troops (rough)") {
                        val pre = if (report.exactTroops) "" else "~"
                        if (army != null) Line("Total", pre + formatCompact(army))
                        troops.filter { it.value > 0 }.forEach { (t, n) -> Line(t.displayName, pre + formatCompact(n)) }
                        if (troops.values.all { it == 0L }) Text("No troops at home.", color = ScoutDim, fontSize = 14.sp)
                    } else if (army != null) Section("⚔  Army") {
                        Line("Troops at home", "~" + formatCompact(army))
                        Text("Watchtower Lv 10 shows troops by type.", color = ScoutDim, fontSize = 12.sp)
                    } else Locked("Army size", 7)

                    val buildings = report.buildings
                    if (buildings != null) Section("🏛  Buildings") {
                        buildings.entries.sortedByDescending { it.value }.forEach { (b, l) -> Line(b.displayName, "Lv $l") }
                    } else Locked("Building levels", 16)

                    val research = report.research
                    if (research != null) Section("📜  Research") {
                        val done = research.filter { it.value > 0 }
                        if (done.isEmpty()) Text("No research yet.", color = ScoutDim, fontSize = 14.sp)
                        done.forEach { (r, l) -> Line("${r.icon} ${r.title}", "Lv $l  (+${l * r.perLevel}%)") }
                    } else Locked("Research levels", 19)

                    val act = report.activity
                    if (act != null) Section("🔨  Under way") {
                        Line("Building", act.building?.displayName ?: "Nothing")
                        Line("Training", act.training?.let { "${formatCompact(act.trainingQty)} ${it.displayName}" } ?: "Nothing")
                        Line("Researching", act.research?.title ?: "Nothing")
                        Line("Hourglasses", "${act.hourglasses}")
                    } else Locked("What they're working on", 22)

                    if (!iWasScouted) {
                        val next = Scouting.nextTier(lv)
                        Text(
                            next?.let { "Upgrade your Watchtower to see more. Next: ${it.label} at intel Lv ${it.level}." }
                                ?: "Your Watchtower sees everything.",
                            color = ScoutDim, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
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
