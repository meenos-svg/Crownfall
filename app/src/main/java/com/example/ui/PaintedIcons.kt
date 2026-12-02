package com.example.ui

import android.annotation.SuppressLint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forest
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.TrapType

/** Painted resource icons (part 90) wherever the four resource vector icons were used; any other icon draws as before. */
@Composable
fun ResourceIcon(icon: ImageVector, tint: Color, contentDescription: String?, modifier: Modifier = Modifier) {
    val res = when (icon) {
        Icons.Filled.Grass -> R.drawable.ic_res_food
        Icons.Filled.Forest -> R.drawable.ic_res_wood
        Icons.Filled.Landscape -> R.drawable.ic_res_stone
        Icons.Filled.MonetizationOn -> R.drawable.ic_res_gold
        else -> 0
    }
    if (res != 0) Image(painterResource(res), contentDescription, modifier = modifier)
    else Icon(icon, contentDescription, tint = tint, modifier = modifier)
}

/** Painted trap art: res/drawable/trap_<name>.webp (trap_spike_stakes…). 0 when not painted yet. */
@SuppressLint("DiscouragedApi")
@Composable
fun trapArt(t: TrapType): Int {
    val ctx = LocalContext.current
    return remember(t) { ctx.resources.getIdentifier("trap_${t.name.lowercase()}", "drawable", ctx.packageName) }
}

/** Painted item icon (part 91) for a Gem Shop / VIP Store key, or 0 to keep the emoji. */
fun itemArtRes(key: String): Int = when {
    key.startsWith("SHIELD_") -> R.drawable.item_shield
    key.startsWith("CLOAK") -> R.drawable.item_cloak
    key.startsWith("WAR_HORN") -> R.drawable.item_war_horn
    key.startsWith("IRON_WARD") -> R.drawable.item_iron_ward
    key == "TELEPORT_RANDOM" -> R.drawable.item_teleport_random
    key == "TELEPORT_TERRITORY" -> R.drawable.item_teleport_territory
    key == "TELEPORT_PRECISE" -> R.drawable.item_teleport_precise
    key == "MARCH_RECALL" -> R.drawable.item_march_recall
    key.startsWith("SPEEDUP_") || key.startsWith("HOURGLASS") -> R.drawable.item_speedup
    key.startsWith("BUILD_SPEEDUP") -> R.drawable.item_build_speedup
    key.startsWith("RESEARCH_SPEEDUP") -> R.drawable.item_research_speedup
    key.startsWith("TRAIN_SPEEDUP") -> R.drawable.item_train_speedup
    key.startsWith("HEAL_SPEEDUP") -> R.drawable.item_heal_speedup
    key == "FIELD_SURGEON" -> R.drawable.item_field_surgeon
    key == "RALLY_RECALL" -> R.drawable.item_rally_recall
    key == "RECRUITS" -> R.drawable.item_recruits
    key == "ELITE_RIDERS" -> R.drawable.item_elite_riders
    key.startsWith("FOOD_") -> R.drawable.item_crate_food
    key.startsWith("TIMBER_") -> R.drawable.item_crate_wood
    key.startsWith("STONE_") -> R.drawable.item_crate_stone
    key.startsWith("GOLD_") -> R.drawable.item_crate_gold
    key == "EXTINGUISH" -> R.drawable.item_extinguish
    key.startsWith("VIP_") -> R.drawable.item_vip
    key == "RATION_SEAL" -> R.drawable.item_ration_seal
    key == "BUILDER_HAMMER" -> R.drawable.item_builder_hammer
    key == "TALENT_RESET" -> R.drawable.item_talent_reset
    else -> 0
}

/** The painted icon for an item, or its emoji when there is none yet. */
@Composable
fun ItemIcon(key: String, emoji: String, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val res = itemArtRes(key)
    if (res != 0) Image(painterResource(res), null, modifier = modifier.then(Modifier.size(size)))
    else androidx.compose.material3.Text(emoji, fontSize = (size.value * 0.68f).sp, modifier = modifier)
}

/** Painted research branch icon (part 91): research_<branch>.webp. */
fun researchBranchRes(name: String): Int = when (name) {
    "DEVELOPMENT" -> R.drawable.research_development; "ECONOMY" -> R.drawable.research_economy
    "COMBAT" -> R.drawable.research_combat; "ARCANE" -> R.drawable.research_arcane
    "TRAPS" -> R.drawable.research_traps; "MASTERY" -> R.drawable.research_mastery
    else -> 0
}

/** Painted royal title / decree icon (part 91): royal_<name>.webp, 0 when none. */
@SuppressLint("DiscouragedApi")
@Composable
fun royalArt(name: String): Int {
    val ctx = LocalContext.current
    return remember(name) { ctx.resources.getIdentifier("royal_${name.lowercase()}", "drawable", ctx.packageName) }
}

/** Painted art by name (quest_<x>, event_<x>…), 0 when none (part 91). */
@SuppressLint("DiscouragedApi")
@Composable
fun namedArt(name: String): Int {
    val ctx = LocalContext.current
    return remember(name) { ctx.resources.getIdentifier(name, "drawable", ctx.packageName) }
}

/** An alliance's painted crest (part 93): crest_<colour>.webp, or a dot in the crest colour. */
@Composable
fun CrestBadge(crest: String, size: androidx.compose.ui.unit.Dp) {
    val art = namedArt("crest_${crest.lowercase()}")
    if (art != 0) Image(painterResource(art), crest, modifier = Modifier.size(size))
    else androidx.compose.foundation.layout.Box(Modifier.size(size * 0.45f).then(
        Modifier.background(crestColor(crest), androidx.compose.foundation.shape.CircleShape)))
}
