package com.example.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.Gear
import com.example.data.GearItem
import com.example.data.GearState
import com.example.data.Lord
import com.example.data.formatCompact
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import com.example.data.GearRarity
import com.example.data.GearSlot
import com.example.data.PlayerEmpire
import com.example.ui.theme.CrownGold
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WeatheredAsh

/** Painted art for a gear piece at a grade (empty slots show the Common picture, greyed by [GearArt]). */
@DrawableRes
fun gearArt(slot: GearSlot, rarity: GearRarity): Int {
    val r = if (rarity == GearRarity.UNFORGED) GearRarity.COMMON else rarity
    fun pick(c: Int, ra: Int, e: Int, l: Int, s: Int) = when (r) {
        GearRarity.COMMON -> c; GearRarity.RARE -> ra; GearRarity.EPIC -> e; GearRarity.LEGENDARY -> l; else -> s
    }
    return when (slot) {
        GearSlot.OFF_HAND -> pick(R.drawable.gear_talisman_common, R.drawable.gear_talisman_rare, R.drawable.gear_talisman_epic,
            R.drawable.gear_talisman_legendary, R.drawable.gear_talisman_sovereign)
        GearSlot.ACCESSORY -> pick(R.drawable.gear_ring_common, R.drawable.gear_ring_rare, R.drawable.gear_ring_epic,
            R.drawable.gear_ring_legendary, R.drawable.gear_ring_sovereign)
        GearSlot.BOOTS -> pick(R.drawable.gear_boots_common, R.drawable.gear_boots_rare, R.drawable.gear_boots_epic,
            R.drawable.gear_boots_legendary, R.drawable.gear_boots_sovereign)
        GearSlot.CHEST -> pick(R.drawable.gear_armor_common, R.drawable.gear_armor_rare, R.drawable.gear_armor_epic,
            R.drawable.gear_armor_legendary, R.drawable.gear_armor_sovereign)
        GearSlot.MAIN_HAND -> pick(R.drawable.gear_weapon_common, R.drawable.gear_weapon_rare, R.drawable.gear_weapon_epic,
            R.drawable.gear_weapon_legendary, R.drawable.gear_weapon_sovereign)
        GearSlot.HELMET -> pick(R.drawable.gear_helm_common, R.drawable.gear_helm_rare, R.drawable.gear_helm_epic,
            R.drawable.gear_helm_legendary, R.drawable.gear_helm_sovereign)
    }
}

/** A gear picture. Empty slots are shown greyed and faded. */
@Composable
fun GearArt(slot: GearSlot, rarity: GearRarity, size: Dp, modifier: Modifier = Modifier) {
    val art = gearArt(slot, rarity)
    val empty = rarity == GearRarity.UNFORGED
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Image(
            painterResource(art), contentDescription = slot.itemName, contentScale = ContentScale.Fit,
            colorFilter = if (empty) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null,
            modifier = Modifier.fillMaxSize().alpha(if (empty) 0.35f else 1f)
        )
    }
}

/** What the Armory can do: the server state and the actions (part 55). */
data class ArmoryActions(
    val state: GearState = GearState(),
    val onLoad: () -> Unit = {},
    val onForge: (GearSlot, Int, String) -> Unit = { _, _, _ -> },
    val onEquip: (GearItem) -> Unit = {},
    val onUnequip: (GearSlot) -> Unit = {},
    val onDismantle: (GearItem) -> Unit = {},
    val onFuse: (Int, Int) -> Unit = { _, _ -> },
    /** Collect a finished fusion, or speed it up (part 73). */
    val onFinishFuse: (Boolean) -> Unit = {},
    val onSavePreset: (String) -> Unit = {},
    val onApplyPreset: (String) -> Unit = {}
)

private enum class ArmoryTab(val title: String) { WORN("Worn"), PIECES("Pieces"), FORGE("Forge"), MATERIALS("Materials"), PRESETS("Presets") }

/**
 * The Armory (part 55): six slots (Main-Hand, Off-Hand, Helmet, Chest, Boots, Accessory), every forged piece,
 * the forge (grade by Lord level, War or Economy focus), materials with 4:1 fusion, and War / Economy presets
 * that swap gear and talents together.
 */
@Composable
fun ArmoryScreen(empire: PlayerEmpire, armory: ArmoryActions, onDismiss: () -> Unit) {
    var tab by remember { mutableStateOf(ArmoryTab.WORN) }
    androidx.compose.runtime.LaunchedEffect(Unit) { armory.onLoad() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xFF0E0B09))) {
            Image(painterResource(R.drawable.armory_bg), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x880E0B09), Color(0xCC0E0B09), Color(0xF00E0B09)))))
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Box(Modifier.fillMaxWidth().aspectRatio(3.6f)) {
                    Image(painterResource(R.drawable.banner_forge), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x33000000), Color(0xAA000000)))))
                    IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopStart).testTag("armory_close")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = CrownGold)
                    }
                    Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("The Armory", color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 26.sp)
                        Text("Lord Lv ${Lord.level(empire.honor)} • gear power ${formatCompact(Gear.power(empire))}" +
                            (if (empire.activePreset.isNotBlank()) " • ${empire.activePreset.lowercase().replaceFirstChar { it.uppercase() }} preset" else ""),
                            color = ParchmentIvory, fontSize = 12.sp)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ArmoryTab.entries.forEach { t ->
                        val on = t == tab
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).background(if (on) Color(0xFF9C5A1A) else Color(0xCC2A2016))
                            .clickable { tab = t }.padding(vertical = 7.dp).testTag("armory_tab_${t.name.lowercase()}"), contentAlignment = Alignment.Center) {
                            Text(t.title, color = if (on) Color.White else ParchmentIvory, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (tab) {
                        ArmoryTab.WORN -> WornTab(empire, armory)
                        ArmoryTab.PIECES -> PiecesTab(empire, armory)
                        ArmoryTab.FORGE -> ForgeTab(empire, armory)
                        ArmoryTab.MATERIALS -> MaterialsTab(empire, armory)
                        ArmoryTab.PRESETS -> PresetsTab(empire, armory)
                    }
                }
            }
        }
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xE61E150D))
        .border(BorderStroke(1.dp, CrownGold.copy(alpha = 0.4f)), RoundedCornerShape(10.dp)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
}

@Composable
private fun ActionChip(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(if (enabled) Color(0xFF9C5A1A) else Color(0xFF3A332B))
        .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp)) {
        Text(text, color = if (enabled) Color.White else WeatheredAsh, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PieceRow(item: GearItem, trailing: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        GearArt(item.slot, item.rarity, 48.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text("${item.rarity.title} ${item.slot.title}" + (if (item.focus == "ECONOMY") " • Economy" else "") + if (item.equipped) "  ✓ worn" else "",
                color = Color(item.rarity.color), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(Gear.describe(item.stats), color = ParchmentIvory, fontSize = 11.sp)
            Text("Power ${formatCompact(item.power)}", color = WeatheredAsh, fontSize = 10.sp)
        }
        trailing()
    }
}

/** Worn: the six slots and the summed stats (set bonus at 4+ Sovereign). */
@Composable
private fun WornTab(e: PlayerEmpire, a: ArmoryActions) {
    GearSlot.entries.forEach { slot ->
        val worn = a.state.items.firstOrNull { it.slot == slot && it.equipped }
        Panel {
            if (worn == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GearArt(slot, GearRarity.UNFORGED, 48.dp)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${slot.title} • empty", color = WeatheredAsh, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(slot.rolls, color = WeatheredAsh, fontSize = 11.sp)
                    }
                }
            } else PieceRow(worn) { ActionChip("Take off") { a.onUnequip(slot) } }
        }
    }
    Panel {
        Text("Worn gear totals", color = CrownGold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        val totals = e.gearStats.filterKeys { it != "power" && it != "set_bonus" }
        Text(if (totals.isEmpty()) "Nothing worn yet." else Gear.describe(totals), color = ParchmentIvory, fontSize = 12.sp)
        Text("Sovereign pieces worn: ${Gear.sovereignWorn(e)} / 4 for the set bonus (+15% ATK, DEF and HP)" +
            if ((e.gearStats["set_bonus"] ?: 0.0) > 0) "  ✓ active" else "", color = WeatheredAsh, fontSize = 11.sp)
    }
}

/** Pieces: everything forged, newest and best first. */
@Composable
private fun PiecesTab(e: PlayerEmpire, a: ArmoryActions) {
    Text("${a.state.items.size} / 60 pieces", color = WeatheredAsh, fontSize = 12.sp)
    if (a.state.items.isEmpty()) Text("No pieces yet. Forge one in the Forge tab.", color = ParchmentIvory, fontSize = 13.sp)
    a.state.items.forEach { item ->
        val canWear = Lord.level(e.honor) >= item.rarity.lordLevel
        Panel {
            PieceRow(item) {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!item.equipped) ActionChip(if (canWear) "Wear" else "Lv ${item.rarity.lordLevel}", enabled = canWear) { a.onEquip(item) }
                    ActionChip("Dismantle") { a.onDismantle(item) }
                }
            }
        }
    }
}

/** Forge: choose slot, grade and focus; 6 materials of the grade + gold. */
@Composable
private fun ForgeTab(e: PlayerEmpire, a: ArmoryActions) {
    var slot by remember { mutableStateOf(GearSlot.MAIN_HAND) }
    var grade by remember { mutableStateOf(maxOf(Gear.bestForgeable(e), 1)) }
    var focus by remember { mutableStateOf("WAR") }
    Panel {
        Text("Slot", color = CrownGold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            GearSlot.entries.forEach { s ->
                Box(Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).background(if (s == slot) Color(0xFF9C5A1A) else Color(0xFF2A2016))
                    .clickable { slot = s }.padding(4.dp), contentAlignment = Alignment.Center) {
                    GearArt(s, GearRarity.of(grade), 36.dp)
                }
            }
        }
        Text("${slot.title}: ${slot.rolls}", color = ParchmentIvory, fontSize = 11.sp)
    }
    Panel {
        Text("Grade", color = CrownGold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (1..5).forEach { g ->
                val r = GearRarity.of(g)
                Box(Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).background(if (g == grade) Color(r.color).copy(alpha = 0.55f) else Color(0xFF2A2016))
                    .clickable { grade = g }.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                    Text(r.title.take(4), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        val r = GearRarity.of(grade)
        Text("Needs Lord Lv ${r.lordLevel} • primary +${r.pLo}–${r.pHi}% • secondary +${r.sLo}–${r.sHi}% • speeds +${r.uLo}–${r.uHi}% • power ${formatCompact(r.power)}",
            color = ParchmentIvory, fontSize = 11.sp)
    }
    Panel {
        Text("Focus", color = CrownGold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("WAR" to "⚔ War", "ECONOMY" to "🔨 Economy").forEach { (k, label) ->
                Box(Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).background(if (k == focus) Color(0xFF9C5A1A) else Color(0xFF2A2016))
                    .clickable { focus = k }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                    Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Text("Economy pieces roll construction, research, training and gathering where the slot allows.", color = WeatheredAsh, fontSize = 11.sp)
    }
    val blocker = Gear.forgeBlocker(e, grade, a.state.items.size, slot)
    Panel {
        Text("Cost: ${Gear.MATERIALS_PER_FORGE} grade-$grade materials (have ${Gear.materials(e, grade)}) + ${"%,d".format(Gear.forgeGold(e, grade))} Gold" +
            " (Forge Lv ${e.forgeLevel}: -${e.forgeLevel.coerceIn(1L, 25L)}%)", color = ParchmentIvory, fontSize = 12.sp)
        val fam = com.example.data.Loot.slotFamily(slot)
        val famNeed = com.example.data.Loot.familyCost(grade)
        if (famNeed > 0) Text("+ $famNeed ${fam.icon} ${fam.title} (have ${com.example.data.Loot.have(e, fam.key)}) from ${fam.monster} monsters",
            color = ParchmentIvory, fontSize = 12.sp)
        if (grade >= 5) Text("+ 1 👑 Sovereign Sigil (have ${com.example.data.Loot.have(e, com.example.data.Loot.SIGIL)}) from the Sovereign Behemoth",
            color = ParchmentIvory, fontSize = 12.sp)
        blocker?.let { Text(it, color = EmberCrimson, fontSize = 12.sp) }
        Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(8.dp))
            .background(if (blocker == null) Brush.verticalGradient(listOf(Color(0xFFE0A040), Color(0xFF9C5A1A))) else Brush.verticalGradient(listOf(Color(0xFF4A4238), Color(0xFF2E2820))))
            .clickable(enabled = blocker == null) { a.onForge(slot, grade, focus) }.testTag("armory_forge"), contentAlignment = Alignment.Center) {
            Text("🔨 Forge ${GearRarity.of(grade).title} ${slot.title}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Materials: counts by grade and 4:1 fusion. */
@Composable
private fun MaterialsTab(e: PlayerEmpire, a: ArmoryActions) {
    Text("Materials drop from monster hunts (bastions): stronger monsters drop better grades. Fuse 4 into 1 of the next grade.",
        color = ParchmentIvory, fontSize = 12.sp)
    // part 138: each monster family drops its own material; forging grade 2+ needs the slot's one
    Panel {
        Text("Family materials", color = CrownGold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        com.example.data.Loot.FAMILIES.forEach { f ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${f.icon} ${f.title}", color = ParchmentIvory, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(formatCompact(com.example.data.Loot.have(e, f.key)), color = CrownGold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Text("From ${f.monster} • for " + com.example.data.GearSlot.entries.filter { com.example.data.Loot.slotFamily(it) == f }.joinToString { it.title },
                color = WeatheredAsh, fontSize = 10.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("👑 Sovereign Sigil", color = Color(0xFFE8534A), fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(formatCompact(com.example.data.Loot.have(e, com.example.data.Loot.SIGIL)), color = CrownGold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Text("Sovereign Behemoth only • needed for every Sovereign piece", color = WeatheredAsh, fontSize = 10.sp)
    }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    androidx.compose.runtime.LaunchedEffect(e.fuseEndsAtMs) { while (true) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) } }
    val fusing = e.fuseGrade > 0
    if (fusing) Panel {   // fusion timer (part 73)
        val left = e.fuseEndsAtMs - now
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("◆", color = Color(GearRarity.of(e.fuseGrade).color), fontSize = 22.sp)
            Spacer(Modifier.width(8.dp))
            Text(if (left > 0) "Fusing ${e.fuseQty} ${GearRarity.of(e.fuseGrade).title}: ${com.example.data.formatCountdown(left)}"
                 else "${e.fuseQty} ${GearRarity.of(e.fuseGrade).title} ready", color = ParchmentIvory, fontSize = 14.sp, modifier = Modifier.weight(1f))
            if (left > 0) ActionChip("Speed Up", enabled = com.example.data.Speedups.any(e)) { a.onFinishFuse(true) }
            else ActionChip("Collect", enabled = true) { a.onFinishFuse(false) }
        }
    }
    Text("Fusing takes time: 5 min per Rare, 20 min per Epic, 1 h per Legendary, 4 h per Sovereign. Forge Lv ${e.forgeLevel}: " +
        "-${com.example.data.Gear.fuseCutPct(e)}%. One fusion at a time.", color = WeatheredAsh, fontSize = 11.sp)
    (1..5).forEach { g ->
        val r = GearRarity.of(g)
        val have = Gear.materials(e, g)
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("◆", color = Color(r.color), fontSize = 22.sp)
                Spacer(Modifier.width(8.dp))
                Text("${r.title} materials: ${formatCompact(have)}", color = ParchmentIvory, fontSize = 14.sp, modifier = Modifier.weight(1f))
                if (g < 5) {
                    ActionChip("Fuse 4→1", enabled = have >= 4 && !fusing) { a.onFuse(g, 1) }
                    Spacer(Modifier.width(4.dp))
                    ActionChip("All", enabled = have >= 8 && !fusing) { a.onFuse(g, (have / 4).toInt()) }
                }
            }
        }
    }
}

/** Presets: save the worn gear + talents as War or Economy and swap for free. */
@Composable
private fun PresetsTab(e: PlayerEmpire, a: ArmoryActions) {
    Text("A preset remembers what you wear and your talents. Swap between War (battles) and Economy (building, research, training) any time, free.",
        color = ParchmentIvory, fontSize = 12.sp)
    val vip9 = com.example.data.Vip.level(e.vipPoints) >= 9   // a third preset at VIP 9 (part 74)
    listOf("WAR" to "⚔ War", "ECONOMY" to "🔨 Economy", "CUSTOM" to "⭐ Custom").forEach { (k, label) ->
        val saved = k in a.state.presets
        val locked = k == "CUSTOM" && !vip9
        if (locked) Panel {
            Text("$label  🔒 VIP 9", color = WeatheredAsh, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("A third preset slot unlocks at VIP 9.", color = WeatheredAsh, fontSize = 11.sp)
        } else Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(label + if (e.activePreset == k) "  ✓ on" else "", color = CrownGold, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(if (saved) "Saved" else "Not saved yet", color = WeatheredAsh, fontSize = 11.sp)
                }
                ActionChip("Save current") { a.onSavePreset(k) }
                Spacer(Modifier.width(6.dp))
                ActionChip("Use", enabled = saved && e.activePreset != k) { a.onApplyPreset(k) }
            }
        }
    }
    Panel {
        Text("Lord stat sheet", color = CrownGold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        com.example.data.StatSnapshot.of(e).lines().forEach { (label, value) ->
            Row { Text(label, color = WeatheredAsh, fontSize = 12.sp, modifier = Modifier.weight(1f)); Text(value, color = ParchmentIvory, fontSize = 12.sp) }
        }
    }
}
