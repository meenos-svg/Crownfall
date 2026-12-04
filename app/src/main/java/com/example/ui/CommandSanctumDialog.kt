package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.BuildingType
import com.example.data.GameCatalog
import com.example.data.LordSkills
import com.example.data.PlayerEmpire
import com.example.data.TalentNodeDef
import com.example.data.TalentTree
import com.example.data.Vip

// The Command Sanctum (part 135): the city building for Lord skills. Cast grid, cooldown cut, presets and the Skill Book.

private val SObsidian = Color(0xFF12141A)
private val SSlate = Color(0xFF1E222D)
private val SGold = Color(0xFFD4AF37)
private val SBright = Color(0xFFFFD54F)
private val SMuted = Color(0xFF9AA0AA)
private val SSilver = Color(0xFFCFD8DC)
private val SGreen = Color(0xFF69F0AE)
private val SMage = Color(0xFFB388FF)

private enum class SanctumTab(val title: String) { SKILLS("Skills"), BOOK("Skill Book") }
private enum class BookFilter { ALL, ACTIVE, PASSIVE, MAGE }

/** The Mage nodes, for the Skill Book's "Mage Skills" filter. */
private fun isMage(n: TalentNodeDef) = n.stats.keys.any { it.endsWith("_mages") } || n.id == "ACT_W03B"

@Composable
fun CommandSanctumDialog(
    empire: PlayerEmpire,
    onDismiss: () -> Unit,
    onCast: (String) -> Unit,
    onOpenTalents: (focusNodeId: String?) -> Unit,
    onUpgrade: () -> Unit,
    savedPresets: Set<String> = emptySet(),
    activePreset: String = "",
    onApplyPreset: (String) -> Unit = {}
) {
    var tab by rememberSaveable { mutableStateOf(SanctumTab.SKILLS) }
    val level = empire.sanctumLevel
    val cdr = LordSkills.cdrPct(empire)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(SObsidian).statusBarsPadding().navigationBarsPadding().testTag("sanctum_dialog")) {
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Command Sanctum", color = SBright, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Text("Level $level / 25", color = SMuted, fontSize = 12.sp)
                }
                TextButton(onClick = onDismiss) { Text("✕", color = SSilver, fontSize = 18.sp) }
            }
            // level, cooldown cut and the next level
            Surface(color = SSlate, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, SGold.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Skill cooldowns: -${"%.1f".format(cdr)}%", color = SBright, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(if (level < 25) "Next level: -${"%.1f".format((level + 1).coerceAtMost(25) * 0.4)}%" else "At its highest level (-10%)",
                            color = SGreen, fontSize = 12.sp)
                    }
                    val blocker = GameCatalog.upgradeBlocker(empire, BuildingType.SANCTUM)
                    val busy = empire.activeBuildKey == BuildingType.SANCTUM.name || empire.build2Key == BuildingType.SANCTUM.name
                    if (level < 25) Button(onClick = onUpgrade, enabled = blocker == null && !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = SGold, contentColor = SObsidian), modifier = Modifier.testTag("sanctum_upgrade")) {
                        Text(if (busy) "Upgrading" else "Upgrade", fontWeight = FontWeight.Bold)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { onOpenTalents(null) }, border = BorderStroke(1.dp, SGold), modifier = Modifier.weight(1f).testTag("sanctum_open_talents")) {
                    Text("Open Lord Talent Trees", color = SBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
            // preset pages 1/2/3
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(Triple("WAR", "Page 1", 0), Triple("ECONOMY", "Page 2", 0), Triple("CUSTOM", "Page 3", 9)).forEach { (key, label, vip) ->
                    val locked = Vip.level(empire.vipPoints) < vip
                    val saved = key in savedPresets
                    val on = activePreset == key
                    Surface(color = if (on) SGold.copy(alpha = 0.22f) else SSlate, shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, if (on) SBright else Color(0xFF3A3F4B)),
                        modifier = Modifier.weight(1f).clickable(enabled = !locked && saved && !on) { onApplyPreset(key) }.testTag("sanctum_page_$key")) {
                        Text((if (locked) "🔒 " else if (on) "✓ " else "") + label + if (!saved && !locked) " (empty)" else "",
                            color = if (locked || !saved) SMuted else if (on) SBright else SSilver, fontSize = 11.sp, maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp).fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
                SanctumTab.entries.forEach { t ->
                    val on = t == tab
                    Column(Modifier.weight(1f).clickable { tab = t }.padding(vertical = 8.dp).testTag("sanctum_tab_${t.name}"), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(t.title, color = if (on) Color.White else SMuted, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, fontSize = 14.sp)
                        Spacer(Modifier.height(4.dp))
                        Box(Modifier.fillMaxWidth(0.6f).height(3.dp).background(if (on) SGold else Color.Transparent))
                    }
                }
            }
            Box(Modifier.weight(1f)) {
                when (tab) {
                    SanctumTab.SKILLS -> SkillGrid(empire, onCast = onCast, onOpenTalents = onOpenTalents)
                    SanctumTab.BOOK -> SkillBook(empire, onJump = { onOpenTalents(it) })
                }
            }
        }
    }
}

/** The Lord's Skill Book: every node, what you have of it, and the passives added up. */
@Composable
private fun SkillBook(empire: PlayerEmpire, onJump: (String) -> Unit) {
    var filter by remember { mutableStateOf(BookFilter.ALL) }
    val all = TalentTree.nodes
    val shown = all.filter {
        when (filter) {
            BookFilter.ALL -> true
            BookFilter.ACTIVE -> it.isActiveSkill
            BookFilter.PASSIVE -> !it.isActiveSkill
            BookFilter.MAGE -> isMage(it)
        }
    }
    // the passive stats you have, added up over every node
    val summary = remember(empire.talents) {
        all.filter { !it.isActiveSkill }.flatMap { n -> TalentTree.shownStats(n).keys }.distinct()
            .map { k -> k to TalentTree.stat(empire, k) }.filter { it.second != 0.0 }
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(BookFilter.ALL to "All [${all.size}]", BookFilter.ACTIVE to "Offensive & Active [${all.count { it.isActiveSkill }}]",
                    BookFilter.PASSIVE to "Passive [${all.count { !it.isActiveSkill }}]", BookFilter.MAGE to "Mage Skills [${all.count { isMage(it) }}]").forEach { (f, label) ->
                    val on = filter == f
                    Surface(color = if (on) SGold.copy(alpha = 0.25f) else SSlate, shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, if (on) SBright else Color(0xFF3A3F4B)),
                        modifier = Modifier.clickable { filter = f }.testTag("book_filter_${f.name}")) {
                        Text(label, color = if (on) SBright else SSilver, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp))
                    }
                }
            }
        }
        item {
            Surface(color = SSlate, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, SGold.copy(alpha = 0.5f)), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("YOUR PASSIVE BONUSES", color = SBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    if (summary.isEmpty()) Text("None yet. Spend talent points to add them up here.", color = SMuted, fontSize = 12.sp)
                    summary.chunked(2).forEach { pair ->
                        Row { pair.forEach { (k, v) -> Text(TalentTree.statText(k, v), color = SSilver, fontSize = 12.sp, modifier = Modifier.weight(1f)) }
                            if (pair.size == 1) Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        items(shown, key = { it.id }) { n -> BookEntry(empire, n, onJump) }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun BookEntry(empire: PlayerEmpire, n: TalentNodeDef, onJump: (String) -> Unit) {
    val rank = TalentTree.rank(empire, n.id)
    val accent = n.tree.lineColor()
    Surface(color = SSlate, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, if (rank >= n.maxRank) SBright else if (rank > 0) accent else Color(0xFF2E3340)),
        modifier = Modifier.fillMaxWidth().testTag("book_${n.id}")) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(if (n.isActiveSkill) CutCornerShape(30) else CircleShape).background(SObsidian)
                .border(1.5.dp, accent, if (n.isActiveSkill) CutCornerShape(30) else CircleShape), contentAlignment = Alignment.Center) {
                Text(n.tree.icon, fontSize = 16.sp, color = Color.White.copy(alpha = if (rank > 0) 1f else 0.5f))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(n.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                    if (isMage(n)) Text("  ✦ Mage", color = SMage, fontSize = 10.sp)
                }
                Text("${n.tree.title} • ${n.kind.label} • Row ${n.row + 1}", color = SMuted, fontSize = 10.sp)
                if (n.isActiveSkill) {
                    Text(n.codex, color = SSilver, fontSize = 11.sp, lineHeight = 13.sp)
                    Text(listOfNotNull(n.cooldownSeconds?.let { "CD ${LordSkills.duration(Math.round(it * (1 - LordSkills.cdrPct(empire) / 100)))}" },
                        n.durationSeconds?.let { "lasts ${LordSkills.duration(it)}" }).joinToString(" • "), color = SMuted, fontSize = 10.sp)
                } else {
                    Text("Now: " + (if (rank > 0) TalentTree.effectText(n, rank) else "—"), color = SSilver, fontSize = 11.sp, lineHeight = 13.sp)
                    Text("Max: " + TalentTree.effectText(n, n.maxRank), color = SMuted, fontSize = 11.sp, lineHeight = 13.sp)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("$rank/${n.maxRank}", color = if (rank >= n.maxRank) SBright else SSilver, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("Jump ›", color = SBright, fontSize = 11.sp, modifier = Modifier.clickable { onJump(n.id) }.padding(top = 4.dp).testTag("book_jump_${n.id}"))
            }
        }
    }
}
