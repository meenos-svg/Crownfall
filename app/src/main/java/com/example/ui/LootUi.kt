package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Loot
import com.example.data.LootChance
import com.example.data.LootDrop
import com.example.data.LootLogEntry
import com.example.data.formatCompact
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ForgedIron
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WeatheredAsh

/** Part 138: one drop line: rarity gem, icon, name, amount, and the chance per kill on the right. */
@Composable
private fun DropLine(icon: String, label: String, amount: String, rarity: Int, right: String?, modifier: Modifier = Modifier) {
    val c = Color(Loot.rarityColor(rarity))
    Row(modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(26.dp).background(c.copy(alpha = 0.18f), RoundedCornerShape(6.dp)).border(1.dp, c.copy(alpha = 0.8f), RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center) { Text(icon, fontSize = 14.sp) }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = if (rarity >= 3) c else ParchmentIvory, fontSize = 14.sp, fontWeight = if (rarity >= 4) FontWeight.Bold else FontWeight.Normal)
            if (rarity >= 3) Text(Loot.rarityName(rarity), color = c.copy(alpha = 0.8f), fontSize = 10.sp)
        }
        Text(amount, color = CrownGold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        right?.let { Text(it, color = WeatheredAsh, fontSize = 12.sp, modifier = Modifier.width(58.dp).padding(start = 8.dp)) }
    }
}

/**
 * "Possible drops" for a monster, boss or tile (loot_preview). First-kill lines sit in their own gold box on top,
 * the MVP's extras in their own box below; guaranteed drops come before chance drops.
 */
@Composable
fun PossibleDrops(list: List<LootChance>?, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().testTag("possible_drops")) {
        Text("Possible drops", color = CrownGold, fontSize = 15.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
        if (list == null) { Text("Reading the drop table…", color = WeatheredAsh, fontSize = 12.sp); return@Column }
        val first = list.filter { it.first }
        val mvp = list.filter { it.mvp }
        val main = list.filter { !it.first && !it.mvp }
        if (first.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)
            .border(1.dp, CrownGold.copy(alpha = 0.7f), RoundedCornerShape(8.dp)).background(Color(0x22E0A040), RoundedCornerShape(8.dp))
            .padding(8.dp).testTag("drops_first")) {
            Text("★ First kill bonus (once)", color = CrownGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            first.forEach { DropLine(Loot.icon(it.item), it.label, Loot.amountText(it.lo, it.hi), it.rarity, null) }
        }
        main.forEach { c ->
            DropLine(Loot.icon(c.item), c.label, Loot.amountText(c.lo, c.hi), c.rarity,
                Loot.chanceText(c.chance) + if (c.pity != null) "*" else "")
        }
        if (mvp.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)
            .border(1.dp, Color(0x88B06BF5), RoundedCornerShape(8.dp)).padding(8.dp)) {
            Text("MVP extras (the rally's strongest member)", color = Color(0xFFB06BF5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            mvp.forEach { DropLine(Loot.icon(it.item), it.label, Loot.amountText(it.lo, it.hi), it.rarity, null) }
        }
        if (main.any { it.pity != null }) Text("* never more than a few kills dry: bad-luck protection guarantees it.",
            color = WeatheredAsh, fontSize = 10.sp)
    }
}

/** What actually dropped (battle reports, Loot Log). */
@Composable
fun DropList(drops: List<LootDrop>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        drops.forEach { d -> DropLine(Loot.icon(d.item), d.label, "×" + formatCompact(d.qty), d.rarity, null) }
    }
}

/** Items → Loot Log: the last 50 drops, newest first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LootLogSheet(entries: List<LootLogEntry>?, onLoad: () -> Unit, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { onLoad() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = ForgedIron) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).testTag("loot_log")) {
            Text("Loot Log", color = CrownGold, fontSize = 22.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
            Text("Your last 50 drops from monsters, bosses and tiles.", color = WeatheredAsh, fontSize = 12.sp)
            Spacer(Modifier.size(8.dp))
            when {
                entries == null -> Text("Loading…", color = WeatheredAsh, fontSize = 13.sp)
                entries.isEmpty() -> Text("Nothing yet. Hunt a monster!", color = WeatheredAsh, fontSize = 13.sp)
                else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(entries, key = { it.id }) { e ->
                        val c = Color(Loot.rarityColor(e.best))
                        Column(Modifier.fillMaxWidth().border(1.dp, c.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .background(Color(0x22000000), RoundedCornerShape(8.dp)).padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(e.label.ifEmpty { e.source }, color = c, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Text(agoText(e.atMs), color = WeatheredAsh, fontSize = 11.sp)
                            }
                            DropList(e.items)
                        }
                    }
                }
            }
            Spacer(Modifier.size(16.dp))
        }
    }
}

private fun agoText(ms: Long): String {
    if (ms <= 0) return ""
    val m = (System.currentTimeMillis() - ms) / 60_000
    return when { m < 1 -> "just now"; m < 60 -> "${m}m ago"; m < 1440 -> "${m / 60}h ago"; else -> "${m / 1440}d ago" }
}
