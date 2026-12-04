package com.example.ui

import android.annotation.SuppressLint
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Forest
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.trainQueue
import com.example.data.trainingIn
import com.example.data.liveTrainQueues
import com.example.data.GameCatalog
import com.example.data.PlayerEmpire
import com.example.data.Research
import com.example.data.ResearchType
import com.example.data.ResourceCost
import com.example.data.TroopTiers
import com.example.data.TroopType
import com.example.data.formatCompact
import com.example.data.formatCountdown
import com.example.ui.theme.CrownGold
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.FoodAmber
import com.example.ui.theme.GoldCoin
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.StoneSilver
import com.example.ui.theme.TimberMoss
import com.example.ui.theme.WeatheredAsh
import kotlin.math.roundToLong

private val HallGold = Color(0xFFF1DFAE)
private val BannerSlate = Color(0xFF2E3A44)

/** A class emblem for each troop, shown on the banner (and big on the dais until the painted troop arrives). */
fun troopEmblem(t: TroopType): String = when (t) {
    TroopType.INFANTRY -> "🗡"
    TroopType.CAVALRY -> "🐎"
    TroopType.ARCHERS -> "🏹"
    TroopType.SIEGE -> "🪨"
    TroopType.PIKEMEN -> "🔱"
    TroopType.MAGES -> "🔥"
}

/** Painted troop art: res/drawable/troop_<field>_<tier>.webp (troop_infantry_1…4). 0 when not painted yet. */
@SuppressLint("DiscouragedApi")
@Composable
internal fun troopArt(t: TroopType, tier: Int = 1): Int {
    val ctx = LocalContext.current
    return remember(t, tier) {
        // part 87: one squad picture per tier (troop_infantry_1..4), the old single picture as a fallback
        ctx.resources.getIdentifier("troop_${t.firestoreField}_${tier.coerceIn(1, 4)}", "drawable", ctx.packageName).takeIf { it != 0 }
            ?: ctx.resources.getIdentifier("troop_${t.firestoreField}", "drawable", ctx.packageName)
    }
}

/**
 * The Training Hall: one troop at a time standing on a stone dais, its banner of stats on the right,
 * its five tiers along the bottom, then the cost, a batch slider and Train / Quick Train.
 * Arrows (or the tier strip's sides) step through every troop type.
 */
@Composable
fun TrainingHallScreen(
    empire: PlayerEmpire,
    nowEpochMs: Long,
    start: TroopType,
    onTrain: (TroopType, Long, Int) -> Unit,
    onQuickTrain: (TroopType, Long, Int) -> Unit,
    onSpeedup: (TroopType) -> Unit,
    onPromote: (TroopType) -> Unit,
    onDismiss: () -> Unit,
    /** Part 109: lift some troops from one tier to a higher unlocked one (type, from, to, how many). */
    onUpgrade: (TroopType, Int, Int, Long) -> Unit = { _, _, _, _ -> }
) {
    // The arrows step through this troop's tiers; the building's other troops (Barracks: Infantry / Pikemen) are tabs.
    val siblings = remember(start) { GameCatalog.troopTypesFor(start.building).ifEmpty { listOf(start) } }
    var troop by remember { mutableStateOf(start) }
    val tier = TroopTiers.tier(empire, troop)
    var viewTier by remember(troop) { mutableIntStateOf(tier) }
    val viewing = viewTier <= tier   // part 109: any unlocked tier can be trained
    val unlocked = troop.isUnlocked(empire)
    val cap = GameCatalog.trainBatchCap(empire, troop)
    val unitCost = GameCatalog.trainingCost(troop, 1, viewTier)
    val affordable = maxAffordable(empire, unitCost).coerceAtMost(cap)
    var qtyF by remember(troop) { mutableFloatStateOf(affordable.coerceAtLeast(1L).toFloat().coerceAtMost(cap.toFloat())) }
    val qty = qtyF.roundToLong().coerceIn(1L, cap)
    val cost = GameCatalog.trainingCost(troop, qty, viewTier)
    val duration = GameCatalog.trainingDurationMs(troop, qty, empire.buildingLevel(troop.building), Research.bonusPct(empire, ResearchType.DRILL_DOCTRINE), viewTier)
    val queue = empire.trainQueue(troop)?.takeIf { it.endsAtMs > nowEpochMs }   // part 130: every building trains at once
    val trainingThis = queue != null
    val busyOther = false
    val unpack = com.example.data.Bag.canUnpackFor(empire, cost)   // auto-unpack the missing crates (part 73)
    val canTrain = unlocked && !trainingThis && !busyOther && (cost.canAfford(empire) || unpack)
    var promoteOpen by remember { mutableStateOf(false) }
    var upgradeOpen by remember { mutableStateOf(false) }
    val ownedHere = TroopTiers.stacks(empire, troop)[viewTier] ?: 0L

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xFF14110F))) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                // ---- top: back + resources
                Row(
                    Modifier.fillMaxWidth().background(Color(0xFF0E0C0A)).padding(end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("hall_close")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = HallGold)
                    }
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        HallRes(Icons.Filled.Grass, FoodAmber, empire.food)
                        HallRes(Icons.Filled.Forest, TimberMoss, empire.timber)
                        HallRes(Icons.Filled.Landscape, StoneSilver, empire.stone)
                        HallRes(Icons.Filled.MonetizationOn, GoldCoin, empire.gold)
                    }
                }

                if (siblings.size > 1) {
                    Row(Modifier.fillMaxWidth().background(Color(0xFF0E0C0A)).padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        siblings.forEach { t ->
                            val on = t == troop
                            Text("${troopEmblem(t)} ${t.displayName.substringAfter(" ")}", color = if (on) Color(0xFF2A1F0A) else HallGold,
                                fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(14.dp))
                                    .background(if (on) Brush.verticalGradient(listOf(Color(0xFFFFE08A), Color(0xFFC9A04A))) else Brush.verticalGradient(listOf(Color(0xFF2A2420), Color(0xFF1A1612))))
                                    .border(BorderStroke(1.dp, CrownGold.copy(alpha = 0.6f)), RoundedCornerShape(14.dp))
                                    .clickable { troop = t }.padding(horizontal = 14.dp, vertical = 6.dp).testTag("hall_tab_${t.name}"))
                        }
                    }
                }

                // ---- the hall: troop on the dais, owned + matchups on the left, banner on the right
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    Image(painterResource(R.drawable.img_auth_throne_1795493494572), null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xCC14110F), Color(0x6614110F), Color(0xF214110F)))))
                    StoneDais(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.30f))
                    val art = troopArt(troop, viewTier)
                    val grey = if (unlocked && viewTier <= tier) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
                    if (art != 0) {
                        Image(painterResource(art), troop.displayName, contentScale = ContentScale.Fit, alignment = Alignment.BottomCenter,
                            colorFilter = grey,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = maxHeight * 0.07f).fillMaxWidth(0.82f).fillMaxHeight(0.86f))
                    } else {
                        Text(troopEmblem(troop), fontSize = 130.sp, color = if (unlocked) Color.White else Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.align(Alignment.Center).offset(y = 20.dp))
                    }

                    // left: owned and matchups
                    Column(Modifier.align(Alignment.TopStart).padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(
                            Modifier.background(Brush.horizontalGradient(listOf(Color(0xE60E0C0A), Color(0x000E0C0A))))
                                .padding(start = 14.dp, end = 30.dp, top = 6.dp, bottom = 6.dp)
                        ) {
                            Text("👥 Owned:", color = CrownGold, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("%,d".format(empire.troopCount(troop)), color = ParchmentIvory, fontSize = 17.sp)
                            // part 107: how many at each tier
                            val byTier = TroopTiers.stacks(empire, troop)
                            if (byTier.size > 1) Text(TroopTiers.breakdown(empire, troop), color = Color(0xFFBFB5A0), fontSize = 12.sp)
                        }
                        Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Battle", color = CrownGold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            troop.counters.split("•").map { it.trim() }.filter { it.isNotBlank() }.forEach { line ->
                                val weak = line.startsWith("weak", ignoreCase = true)
                                val strong = line.startsWith("strong", ignoreCase = true)   // other lines: row and abilities
                                Text(
                                    (if (weak) "▼ " else if (strong) "▲ " else "◆ ") + line.replaceFirstChar { it.uppercase() },
                                    color = if (weak) Color(0xFFFF8A80) else if (strong) Color(0xFFA5D6A7) else Color(0xFFE8D8A8), fontSize = 12.sp,
                                    modifier = Modifier.width(130.dp).background(Color(0xB30E0C0A), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    // right: hanging banner with the stats
                    TroopBanner(troop, viewTier, Modifier.align(Alignment.TopEnd).padding(end = 8.dp).width(158.dp).fillMaxHeight(0.66f))

                    if (!unlocked) {
                        Text("🔒 ${troop.unlockText}", color = HallGold, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.Center).background(Color(0xCC000000), RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                }

                // ---- tiers along the bottom, with arrows to step through the troops
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    HallArrow("◀", "hall_prev", enabled = viewTier > 1) { viewTier = (viewTier - 1).coerceAtLeast(1) }
                    Box(Modifier.weight(1f)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                            for (t in 1..TroopTiers.MAX_TIER) TierMedal(troop, t, tier, unlocked, selected = t == viewTier) { viewTier = t }
                        }
                        if (unlocked && tier < TroopTiers.MAX_TIER) {
                            val ready = TroopTiers.promoteBlocker(empire, troop) == null
                            Box(
                                Modifier.align(Alignment.TopStart).offset(x = (-2).dp, y = (-6).dp).size(34.dp).clip(CircleShape)
                                    .background(if (ready) Brush.radialGradient(listOf(Color(0xFFFFE08A), Color(0xFF8A6D1F))) else Brush.radialGradient(listOf(Color(0xFF4A3F33), Color(0xFF1F1A15))))
                                    .border(BorderStroke(1.5.dp, CrownGold), CircleShape)
                                    .clickable { promoteOpen = true }.testTag("hall_promote"),
                                contentAlignment = Alignment.Center
                            ) { Text("⇧", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (ready) Color(0xFF2A1F0A) else HallGold) }
                        }
                    }
                    HallArrow("▶", "hall_next", enabled = viewTier < TroopTiers.MAX_TIER) { viewTier = (viewTier + 1).coerceAtMost(TroopTiers.MAX_TIER) }
                }
                Text("${com.example.data.TroopRoster.of(troop, viewTier).name} • ${troop.displayName} T${TroopTiers.roman(viewTier)}", color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally))

                // ---- cost grid
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CostCell(Icons.Filled.Grass, FoodAmber, cost.food, empire.food, Modifier.weight(1f))
                        CostCell(Icons.Filled.Forest, TimberMoss, cost.timber, empire.timber, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CostCell(Icons.Filled.Landscape, StoneSilver, cost.stone, empire.stone, Modifier.weight(1f))
                        CostCell(Icons.Filled.MonetizationOn, GoldCoin, cost.gold, empire.gold, Modifier.weight(1f))
                    }
                }

                if (!viewing && unlocked) {
                    // ---- looking at another tier: what it takes, or a way back to the tier you train
                    TierPreview(troop, viewTier, tier, empire, onBack = { viewTier = tier }, onPromote = { promoteOpen = true })
                } else if (trainingThis) {
                    // ---- in training: timer + speed up
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Training ${queue?.qty ?: 0}", color = ParchmentIvory, fontSize = 14.sp)
                            Text(formatCountdown((queue?.endsAtMs ?: nowEpochMs) - nowEpochMs), color = HallGold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        }
                        HallButton(if (com.example.data.Speedups.any(empire)) "Speed Up ⏱" else "No speed-ups", gold = true, modifier = Modifier.weight(1f).testTag("hall_speedup")) { onSpeedup(troop) }
                    }
                } else {
                    // ---- batch slider
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        RoundKnob("⊘", "Fewest") { qtyF = 1f }
                        RoundKnob("−", "Less") { qtyF = (qty - stepFor(cap)).coerceAtLeast(1L).toFloat() }
                        Slider(
                            value = qtyF.coerceIn(1f, cap.toFloat()), onValueChange = { qtyF = it }, valueRange = 1f..cap.toFloat(),
                            colors = SliderDefaults.colors(thumbColor = HallGold, activeTrackColor = Color(0xFF3B82F6), inactiveTrackColor = Color(0xFF2A2420)),
                            modifier = Modifier.weight(1f).testTag("hall_slider")
                        )
                        RoundKnob("+", "More") { qtyF = (qty + stepFor(cap)).coerceAtMost(cap).toFloat() }
                        Text("%,d".format(qty), color = ParchmentIvory, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                            modifier = Modifier.width(58.dp).background(Color(0xFF0E0C0A), RoundedCornerShape(6.dp)).padding(vertical = 6.dp))
                        RoundKnob("⇈", "Most I can afford") { qtyF = affordable.coerceAtLeast(1L).toFloat() }
                    }
                    val why = when {
                        !unlocked -> troop.unlockText
                        busyOther -> "Your barracks are busy training ${TroopType.fromRaw(empire.activeTrainKey)?.displayName ?: "troops"}."
                        unpack -> "🎒 Opens " + com.example.data.Bag.missing(empire, cost).entries.joinToString(", ") { (r, n) -> "${formatCompact(n)} ${com.example.data.Bag.label(r)}" } + " from your bag first."
                        !cost.canAfford(empire) -> "Not enough resources for $qty."
                        else -> null
                    }
                    if (why != null) Text(why, color = if (unpack && unlocked && !busyOther) ParchmentIvory else EmberCrimson, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        HallButton("Train + Speed Up ⏱", gold = true, enabled = canTrain,
                            modifier = Modifier.weight(1f).testTag("hall_quick_train")) { onQuickTrain(troop, qty, viewTier) }
                        TutorialSpot(active = com.example.data.Tutorial.focus.value == com.example.data.TutorialStep.TRAIN && canTrain,
                            modifier = Modifier.weight(1f)) {
                            HallButton("Train T$viewTier  ⏱ ${formatCountdown(duration)}", gold = false, enabled = canTrain,
                                modifier = Modifier.fillMaxWidth().testTag("hall_train")) { onTrain(troop, qty, viewTier) }
                        }
                    }
                    if (unlocked && viewTier < tier && ownedHere > 0) {
                        Text("⇧ Upgrade your ${"%,d".format(ownedHere)} T$viewTier troops", color = HallGold, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(8.dp)).clickable { upgradeOpen = true }
                                .padding(horizontal = 12.dp, vertical = 6.dp).testTag("hall_upgrade"))
                    }
                }
            }
        }

        if (promoteOpen) PromoteDialog(troop, empire, onPromote = { onPromote(troop); promoteOpen = false }, onDismiss = { promoteOpen = false })
        if (upgradeOpen) UpgradeDialog(troop, empire, from = viewTier, top = tier, owned = ownedHere,
            onUpgrade = { to, n -> onUpgrade(troop, viewTier, to, n); upgradeOpen = false }, onDismiss = { upgradeOpen = false })
    }
}

private fun maxAffordable(e: PlayerEmpire, unit: ResourceCost): Long = listOfNotNull(
    if (unit.food > 0) e.food / unit.food else null,
    if (unit.timber > 0) e.timber / unit.timber else null,
    if (unit.stone > 0) e.stone / unit.stone else null,
    if (unit.gold > 0) e.gold / unit.gold else null
).minOrNull() ?: 0L

private fun stepFor(cap: Long): Long = when { cap >= 1000 -> 50L; cap >= 300 -> 10L; else -> 5L }

@Composable
private fun HallRes(icon: ImageVector, tint: Color, v: Long) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ResourceIcon(icon, tint, null, Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(formatCompact(v), color = ParchmentIvory, fontSize = 14.sp)
    }
}

/** The stone dais the troop stands on: rings of paving, lit from above. */
@Composable
private fun StoneDais(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val c = Offset(w / 2f, h * 0.45f)
        fun ring(rw: Float, rh: Float, col: Color) =
            drawOval(col, topLeft = Offset(c.x - rw / 2f, c.y - rh / 2f), size = Size(rw, rh))
        ring(w * 1.15f, h * 0.95f, Color(0xFF2B2622))
        ring(w * 1.02f, h * 0.80f, Color(0xFF6B635A))
        ring(w * 0.98f, h * 0.74f, Color(0xFF8A8176))
        ring(w * 0.70f, h * 0.52f, Color(0xFF7A7268))
        ring(w * 0.66f, h * 0.48f, Color(0xFF948B80))
        ring(w * 0.34f, h * 0.25f, Color(0xFF857D72))
        drawOval(Brush.radialGradient(listOf(Color(0x55FFF1D0), Color.Transparent), center = c, radius = w * 0.45f),
            topLeft = Offset(c.x - w * 0.5f, c.y - h * 0.4f), size = Size(w, h * 0.8f))
    }
}

/** The hanging banner on the right: class emblem, name, tier stars, and stat bars. */
@Composable
private fun TroopBanner(t: TroopType, tier: Int, modifier: Modifier) {
    val st = com.example.data.TroopRoster.of(t, tier)
    val all = com.example.data.TroopRoster.ALL
    Box(modifier) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width; val h = size.height
            val cloth = Path().apply { moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, h * 0.9f); lineTo(w / 2f, h); lineTo(0f, h * 0.9f); close() }
            drawPath(cloth, Brush.verticalGradient(listOf(BannerSlate.copy(alpha = 0.95f), BannerSlate.copy(alpha = 0.80f))))
            val trim = Path().apply { moveTo(6f, 0f); lineTo(6f, h * 0.89f - 4f); lineTo(w / 2f, h - 10f); lineTo(w - 6f, h * 0.89f - 4f); lineTo(w - 6f, 0f) }
            drawPath(trim, CrownGold.copy(alpha = 0.45f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f))
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(troopEmblem(t), fontSize = 38.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t.displayName, color = CrownGold, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text("  ★$tier", color = Color(0xFFFFD54F), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            StatBar("⚔", "${st.atk}", st.atk.toFloat() / all.maxOf { it.atk }, Color(0xFFE05252))
            StatBar("🛡", "${st.def}", st.def.toFloat() / all.maxOf { it.def }, Color(0xFF66BB6A))
            StatBar("❤", "${st.hp}", st.hp.toFloat() / all.maxOf { it.hp }, Color(0xFFEC407A))
            StatBar("🐎", "${st.speed}", st.speed.toFloat() / all.maxOf { it.speed }, Color(0xFF4FC3F7))
            StatBar("🎒", "${st.load}", st.load.toFloat() / all.maxOf { it.load }, Color(0xFFFFB74D))
            Text("${st.name} • power ${st.power} • ${st.secs}s each", color = WeatheredAsh, fontSize = 9.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun StatBar(icon: String, value: String, frac: Float, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(icon, fontSize = 14.sp, color = HallGold, modifier = Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(value, color = ParchmentIvory, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF15100C))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(frac.coerceIn(0.03f, 1f)).background(color))
            }
        }
    }
}

/** One tier on the strip: done (bright), current (gold ring), or still locked (grey with a padlock). */
@Composable
private fun TierMedal(t: TroopType, n: Int, current: Int, unlocked: Boolean, selected: Boolean, onClick: () -> Unit) {
    val isCur = selected
    val reached = n <= current && unlocked
    val size = if (isCur) 70.dp else 52.dp
    val art = troopArt(t, n)
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick).testTag("hall_tier_$n")) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(size).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(if (reached) Color(0xFF3A4A58) else Color(0xFF2A2622), Color(0xFF0E0C0A))))
                    .border(BorderStroke(if (isCur) 3.dp else 1.5.dp, if (isCur) Color(0xFFFFC94D) else Color(0xFF5A5048)), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (art != 0) {
                    Image(painterResource(art), null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
                        colorFilter = if (reached) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }),
                        modifier = Modifier.matchParentSize())
                } else {
                    Text(troopEmblem(t), fontSize = if (isCur) 30.sp else 22.sp, color = if (reached) Color.White else Color.White.copy(alpha = 0.3f))
                }
            }
            Text(TroopTiers.roman(n), color = if (reached) HallGold else WeatheredAsh, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                fontSize = if (isCur) 18.sp else 14.sp, modifier = Modifier.align(Alignment.BottomCenter).offset(y = 6.dp))
            if (!reached) Text("🔒", fontSize = 12.sp, modifier = Modifier.align(Alignment.TopEnd))
        }
        Spacer(Modifier.height(8.dp))
        Text(if (n == current && unlocked) "Yours" else "Tier ${TroopTiers.roman(n)}", color = if (isCur) Color(0xFFFFC94D) else WeatheredAsh, fontSize = 11.sp)
    }
}

@Composable
private fun HallArrow(glyph: String, tag: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.size(width = 30.dp, height = 60.dp).clickable(enabled = enabled, onClick = onClick).testTag(tag), contentAlignment = Alignment.Center) {
        Text(glyph, color = if (enabled) HallGold else HallGold.copy(alpha = 0.25f), fontSize = 22.sp)
    }
}

@Composable
internal fun RoundKnob(glyph: String, desc: String, onClick: () -> Unit) {
    Box(
        Modifier.padding(horizontal = 2.dp).size(36.dp).clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFF4A3F33), Color(0xFF1F1A15))))
            .border(BorderStroke(1.dp, Color(0xFF8A6D3B)), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(glyph, color = HallGold, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun CostCell(icon: ImageVector, tint: Color, need: Long, have: Long, modifier: Modifier) {
    Row(
        modifier.background(Brush.horizontalGradient(listOf(Color(0xFF2A2420), Color(0x002A2420))), RoundedCornerShape(4.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ResourceIcon(icon, tint, null, Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text("%,d".format(need), color = if (have >= need) ParchmentIvory else Color(0xFFFF6B5E), fontSize = 16.sp)
    }
}

@Composable
internal fun HallButton(text: String, gold: Boolean, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val bg = when {
        !enabled -> Brush.verticalGradient(listOf(Color(0xFF3A3530), Color(0xFF26221E)))
        gold -> Brush.verticalGradient(listOf(Color(0xFF9C7A45), Color(0xFF5E4526)))
        else -> Brush.verticalGradient(listOf(Color(0xFF4A6FB5), Color(0xFF2B4478)))
    }
    Box(
        modifier.height(52.dp).clip(RoundedCornerShape(6.dp)).background(bg)
            .border(BorderStroke(1.5.dp, if (enabled) Color(0xFFCDB27A) else Color(0xFF5A5048)), RoundedCornerShape(6.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (enabled) Color.White else WeatheredAsh, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
}

@Composable
private fun PromoteDialog(t: TroopType, e: PlayerEmpire, onPromote: () -> Unit, onDismiss: () -> Unit) {
    val cur = TroopTiers.tier(e, t)
    val next = cur + 1
    val c = TroopTiers.promoteCost(t, next)
    val blocker = TroopTiers.promoteBlocker(e, t)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1A16),
        title = { Text("Unlock Tier ${TroopTiers.roman(next)}", color = CrownGold, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val a = com.example.data.TroopRoster.of(t, cur); val b = com.example.data.TroopRoster.of(t, next)
                Text("You can train ${b.name} from now on. The ${a.name} you own stay as they are: keep them as a cheap front line, or upgrade them here.\n" +
                    "ATK ${a.atk}→${b.atk} • DEF ${a.def}→${b.def} • HP ${a.hp}→${b.hp} • Speed ${a.speed}→${b.speed} • Load ${a.load}→${b.load}\n" +
                    "Each one then costs ${formatCompact(b.food)} Food, ${formatCompact(b.timber)} Wood, ${formatCompact(b.stone)} Stone, ${formatCompact(b.gold)} Gold and ${b.secs}s.",
                    color = ParchmentIvory, fontSize = 14.sp)
                ResourceCostRow(cost = c, empire = e)
                if (blocker != null) Text(blocker, color = EmberCrimson, fontSize = 13.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = onPromote, enabled = blocker == null) {
                Text("Unlock", color = if (blocker == null) CrownGold else WeatheredAsh, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = WeatheredAsh) } }
    )
}


/** Shown instead of the Train buttons while you look at a tier you don't train right now. */
@Composable
private fun TierPreview(t: TroopType, view: Int, current: Int, e: PlayerEmpire, onBack: () -> Unit, onPromote: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val need = TroopTiers.unlockLevel(view, t)
        val msg = when {
            e.buildingLevel(t.building) < need -> "Tier ${TroopTiers.roman(view)} unlocks at ${t.building.displayName} Lv $need " +
                "(yours is Lv ${e.buildingLevel(t.building)}). Then unlock it to train it."
            !com.example.data.Research.tierResearched(e, t.firestoreField, view) -> "Tier ${TroopTiers.roman(view)} needs its drills researched in the Academy (Combat or Arcane book)."
            view == current + 1 -> "Tier ${TroopTiers.roman(view)} is ready to unlock. Then train new ones at this tier or upgrade the ones you own."
            else -> "Unlock Tier ${TroopTiers.roman(view - 1)} first."
        }
        Text(msg, color = ParchmentIvory, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HallButton("◀ Tier ${TroopTiers.roman(current)}", gold = false, modifier = Modifier.weight(1f).testTag("hall_back_tier")) { onBack() }
            if (view == current + 1) {
                HallButton("Unlock ⇧", gold = true, enabled = e.buildingLevel(t.building) >= need,
                    modifier = Modifier.weight(1f).testTag("hall_preview_promote")) { onPromote() }
            }
        }
    }
}


/** Part 109: pay the cost difference to lift some troops to a higher tier you've unlocked. */
@Composable
internal fun UpgradeDialog(t: TroopType, e: PlayerEmpire, from: Int, top: Int, owned: Long, onUpgrade: (Int, Long) -> Unit, onDismiss: () -> Unit) {
    var to by remember { mutableIntStateOf(top) }
    val unit = TroopTiers.upgradeCost(t, from, to, 1)
    val most = maxAffordable(e, unit).coerceIn(0L, owned)
    var nF by remember(to) { mutableFloatStateOf(most.coerceAtLeast(1L).toFloat()) }
    val n = nF.roundToLong().coerceIn(1L, owned.coerceAtLeast(1L))
    val cost = TroopTiers.upgradeCost(t, from, to, n)
    val a = com.example.data.TroopRoster.of(t, from); val b = com.example.data.TroopRoster.of(t, to)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1A16),
        title = { Text("Upgrade ${a.name} → ${b.name}", color = CrownGold, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (top - from > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (x in (from + 1)..top) {
                        val on = x == to
                        Text("T$x", color = if (on) Color(0xFF2A1F0A) else HallGold, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (on) HallGold else Color(0xFF2A2420))
                                .clickable { to = x }.padding(horizontal = 12.dp, vertical = 5.dp))
                    }
                }
                Text("ATK ${a.atk}→${b.atk} • DEF ${a.def}→${b.def} • HP ${a.hp}→${b.hp}", color = ParchmentIvory, fontSize = 13.sp)
                Slider(value = nF.coerceIn(1f, owned.coerceAtLeast(1L).toFloat()), onValueChange = { nF = it },
                    valueRange = 1f..owned.coerceAtLeast(2L).toFloat(),
                    colors = SliderDefaults.colors(thumbColor = HallGold, activeTrackColor = Color(0xFF3B82F6), inactiveTrackColor = Color(0xFF2A2420)),
                    modifier = Modifier.testTag("upgrade_slider"))
                Text("${"%,d".format(n)} of ${"%,d".format(owned)}", color = ParchmentIvory, fontSize = 14.sp)
                ResourceCostRow(cost = cost, empire = e)
                if (!cost.canAfford(e)) Text("Not enough resources.", color = EmberCrimson, fontSize = 13.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = { onUpgrade(to, n) }, enabled = cost.canAfford(e) && owned > 0, modifier = Modifier.testTag("upgrade_go")) {
                Text("Upgrade", color = if (cost.canAfford(e)) CrownGold else WeatheredAsh, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = WeatheredAsh) } }
    )
}
