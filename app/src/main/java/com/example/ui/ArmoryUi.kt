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
import com.example.data.GearRarity
import com.example.data.GearSlot
import com.example.data.PlayerEmpire
import com.example.ui.theme.CrownGold
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WeatheredAsh

/**
 * Painted art for a gear piece at a rarity (0 would fall back to the emoji).
 * Unforged pieces show the Common picture, greyed out by [GearArt].
 */
@DrawableRes
fun gearArt(slot: GearSlot, rarity: GearRarity): Int {
    val r = if (rarity == GearRarity.UNFORGED) GearRarity.COMMON else rarity
    return when (slot) {
        GearSlot.TALISMAN -> when (r) {
            GearRarity.COMMON -> R.drawable.gear_talisman_common; GearRarity.RARE -> R.drawable.gear_talisman_rare
            GearRarity.EPIC -> R.drawable.gear_talisman_epic; GearRarity.LEGENDARY -> R.drawable.gear_talisman_legendary
            else -> R.drawable.gear_talisman_sovereign
        }
        GearSlot.RING -> when (r) {
            GearRarity.COMMON -> R.drawable.gear_ring_common; GearRarity.RARE -> R.drawable.gear_ring_rare
            GearRarity.EPIC -> R.drawable.gear_ring_epic; GearRarity.LEGENDARY -> R.drawable.gear_ring_legendary
            else -> R.drawable.gear_ring_sovereign
        }
        GearSlot.BOOTS -> when (r) {
            GearRarity.COMMON -> R.drawable.gear_boots_common; GearRarity.RARE -> R.drawable.gear_boots_rare
            GearRarity.EPIC -> R.drawable.gear_boots_epic; GearRarity.LEGENDARY -> R.drawable.gear_boots_legendary
            else -> R.drawable.gear_boots_sovereign
        }
        GearSlot.ARMOR -> when (r) {
            GearRarity.COMMON -> R.drawable.gear_armor_common; GearRarity.RARE -> R.drawable.gear_armor_rare
            GearRarity.EPIC -> R.drawable.gear_armor_epic; GearRarity.LEGENDARY -> R.drawable.gear_armor_legendary
            else -> R.drawable.gear_armor_sovereign
        }
        GearSlot.WEAPON -> when (r) {
            GearRarity.COMMON -> R.drawable.gear_weapon_common; GearRarity.RARE -> R.drawable.gear_weapon_rare
            GearRarity.EPIC -> R.drawable.gear_weapon_epic; GearRarity.LEGENDARY -> R.drawable.gear_weapon_legendary
            else -> R.drawable.gear_weapon_sovereign
        }
        GearSlot.HELM -> when (r) {
            GearRarity.COMMON -> R.drawable.gear_helm_common; GearRarity.RARE -> R.drawable.gear_helm_rare
            GearRarity.EPIC -> R.drawable.gear_helm_epic; GearRarity.LEGENDARY -> R.drawable.gear_helm_legendary
            else -> R.drawable.gear_helm_sovereign
        }
    }
}

/** A gear picture (or its emoji until it's painted). Unforged pieces are shown greyed and faded. */
@Composable
fun GearArt(slot: GearSlot, rarity: GearRarity, size: Dp, modifier: Modifier = Modifier) {
    val art = gearArt(slot, rarity)
    val unforged = rarity == GearRarity.UNFORGED
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        if (art != 0) {
            Image(
                painterResource(art), contentDescription = slot.itemName, contentScale = ContentScale.Fit,
                colorFilter = if (unforged) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null,
                modifier = Modifier.fillMaxSize().alpha(if (unforged) 0.4f else 1f)
            )
        } else {
            Text(slot.icon, fontSize = (size.value * 0.55f).sp, color = Color.White.copy(alpha = if (unforged) 0.35f else 1f))
        }
    }
}

/**
 * The Armory: the forge banner across the top, the armoury behind, and your six gear pieces in their
 * rarity frames. Tap a piece to see what the next rarity gives and refine it.
 */
@Composable
fun ArmoryScreen(empire: PlayerEmpire, onForge: (GearSlot) -> Unit, onDismiss: () -> Unit) {
    var picked by remember { mutableStateOf(GearSlot.entries.firstOrNull { Gear.forgeBlocker(empire, it) == null } ?: GearSlot.WEAPON) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xFF0E0B09))) {
            Image(painterResource(R.drawable.armory_bg), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x660E0B09), Color(0x990E0B09), Color(0xEE0E0B09)))))
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                // ---- forge banner with the title
                Box(Modifier.fillMaxWidth().aspectRatio(3.6f)) {
                    Image(painterResource(R.drawable.banner_forge), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x33000000), Color(0xAA000000)))))
                    IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopStart).testTag("armory_close")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = CrownGold)
                    }
                    Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("The Armory", color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 26.sp)
                        Text("Forge Lv ${empire.forgeLevel} • +${"%.1f".format(Gear.attackPct(empire))}% attack • +${"%.1f".format(Gear.defensePct(empire))}% defence",
                            color = ParchmentIvory, fontSize = 12.sp)
                    }
                }
                // ---- six pieces
                LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(GearSlot.entries.toList(), key = { it.name }) { slot ->
                        ArmoryTile(empire, slot, selected = slot == picked) { picked = slot }
                    }
                }
                Spacer(Modifier.weight(1f))
                ArmoryDetail(empire, picked, onForge)
            }
        }
    }
}

@Composable
private fun ArmoryTile(e: PlayerEmpire, slot: GearSlot, selected: Boolean, onClick: () -> Unit) {
    val r = Gear.rarity(e, slot)
    val locked = r == GearRarity.UNFORGED && e.forgeLevel < slot.forgeReq
    val c = Color(r.color)
    val canForge = !locked && Gear.forgeBlocker(e, slot) == null
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(Brush.radialGradient(listOf(c.copy(alpha = if (locked) 0.1f else 0.45f), Color(0xE615100C))))
            .border(BorderStroke(if (selected) 2.5.dp else 1.5.dp, if (selected) CrownGold else c.copy(alpha = 0.8f)), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(6.dp).testTag("armory_${slot.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            GearArt(slot, r, 84.dp)
            if (locked) Text("🔒", fontSize = 26.sp, modifier = Modifier.align(Alignment.Center))
            if (canForge) Text("▲", color = Color(0xFF4FC3F7), fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.TopEnd))
        }
        Text(slot.title, color = ParchmentIvory, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(if (locked) "Forge Lv ${slot.forgeReq}" else r.title, color = if (locked) WeatheredAsh else c, fontSize = 11.sp)
    }
}

@Composable
private fun ArmoryDetail(e: PlayerEmpire, slot: GearSlot, onForge: (GearSlot) -> Unit) {
    val r = Gear.rarity(e, slot)
    val next = GearRarity.entries.getOrNull(r.ordinal + 1)
    val blocker = if (next == null) null else Gear.forgeBlocker(e, slot)
    Column(
        Modifier.fillMaxWidth().padding(10.dp).clip(RoundedCornerShape(12.dp))
            .background(Brush.verticalGradient(listOf(Color(0xF02A2016), Color(0xF0150F0A))))
            .border(BorderStroke(1.dp, CrownGold.copy(alpha = 0.6f)), RoundedCornerShape(12.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GearArt(slot, r, 64.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(slot.itemName, color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(if (r == GearRarity.UNFORGED) "Not forged yet" else "${r.title}: ${Gear.describe(slot, r)}", color = Color(r.color), fontSize = 13.sp)
            }
            if (next != null) {
                Text("➜", color = WeatheredAsh, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 4.dp))
                GearArt(slot, next, 64.dp)
            }
        }
        if (next == null) {
            Text("Fully forged. This is as strong as it gets.", color = ParchmentIvory, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        } else {
            Text("${next.title}: ${Gear.describe(slot, next)}", color = Color(next.color), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            ResourceCostRow(cost = Gear.forgeCost(slot, next.ordinal), empire = e)
            blocker?.let { Text(it, color = EmberCrimson, fontSize = 13.sp) }
            Box(
                Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(8.dp))
                    .background(if (blocker == null) Brush.verticalGradient(listOf(Color(0xFFE0A040), Color(0xFF9C5A1A)))
                                else Brush.verticalGradient(listOf(Color(0xFF4A4238), Color(0xFF2E2820))))
                    .clickable(enabled = blocker == null) { onForge(slot) }.testTag("armory_forge"),
                contentAlignment = Alignment.Center
            ) {
                Text(if (r == GearRarity.UNFORGED) "🔨 Forge ${next.title}" else "🔨 Refine to ${next.title}",
                    color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
