package com.example.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.Bag
import com.example.data.Builders
import com.example.data.BuildingStats
import com.example.data.BuildingType
import com.example.data.GameCatalog
import com.example.data.PlayerEmpire
import com.example.data.Plots
import com.example.data.Research
import com.example.data.ResearchType
import com.example.data.formatCompact
import com.example.data.formatCountdown

private val UGreen = Color(0xFF5BE38F)
private val URed = Color(0xFFE0786A)
private val UText = Color(0xFFEDE3CF)
private val UDim = Color(0xFFA79C88)
private val UGold = Color(0xFFD4AF37)

/**
 * The building's upgrade page, opened by its Upgrade bubble: current -> next level, what the next level adds,
 * requirements, the cost against what you hold, the time, and the Upgrade button.
 * [plot] > 1 upgrades that extra plot of the building (part 75).
 */
@Composable
fun BuildingUpgradeScreen(
    building: BuildingType, empire: PlayerEmpire, nowEpochMs: Long, plot: Int = 1,
    onUpgrade: () -> Unit, onUnpackUpgrade: () -> Unit, onSpeedup: () -> Unit, onDismiss: () -> Unit,
    onGoTo: ((BuildingType) -> Unit)? = null
) {
    BackHandler(onBack = onDismiss)
    val key = Plots.key(building, plot)
    val level = if (plot > 1) Plots.level(empire, building, plot) else empire.buildingLevel(building)
    val maxed = level >= BuildingStats.MAX_LEVEL
    val cost = GameCatalog.upgradeCost(building, level)
    val timeMs = GameCatalog.upgradeDurationMs(building, level, Research.bonusPct(empire, ResearchType.MASONRY))
    val q1 = empire.activeBuildKey == key && empire.activeBuildEndsAtMs > nowEpochMs
    val q2 = empire.build2Key == key && empire.build2EndsAtMs > nowEpochMs
    val upgrading = q1 || q2
    val builderFree = upgrading || Builders.hasFreeQueue(empire, nowEpochMs)
    val gate = when {
        maxed -> null
        plot > 1 -> Plots.blocker(empire, building, plot, nowEpochMs)?.takeIf { it != "Not enough resources" && it != "Builders busy" && it != "Under construction" }
        else -> GameCatalog.upgradeBlocker(empire, building)
    }
    val afford = cost.canAfford(empire)
    val unpack = !afford && Bag.canUnpackFor(empire, cost)
    val canGo = !maxed && !upgrading && builderFree && gate == null && (afford || unpack)
    val name = if (plot > 1) "${building.displayName} $plot" else building.displayName

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF15100B), Color(0xFF0B0806))))
            .statusBarsPadding().navigationBarsPadding().testTag("building_upgrade_screen")) {
            ReportTitleBar("Upgrade", onBack = onDismiss)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // the building now -> next
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(model = BuildingStats.spriteAsset(building, level), contentDescription = name, contentScale = ContentScale.Fit,
                        modifier = Modifier.weight(1f).heightIn(max = 140.dp))
                    if (!maxed) {
                        Text("➜", color = UGold, fontSize = 28.sp, modifier = Modifier.padding(horizontal = 6.dp))
                        AsyncImage(model = BuildingStats.spriteAsset(building, level + 1), contentDescription = null, contentScale = ContentScale.Fit,
                            modifier = Modifier.weight(1f).heightIn(max = 140.dp))
                    }
                }
                Text(name, color = UText, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp,
                    modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text(if (maxed) "Lv $level (max)" else "Lv $level  ➜  Lv ${level + 1}", color = UGold, fontFamily = FontFamily.Serif, fontSize = 18.sp,
                    modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)

                if (!maxed) {
                    Section("NEXT LEVEL")
                    BuildingStats.bonuses(building, level).forEach { b ->
                        Row(Modifier.fillMaxWidth()) {
                            Text(b.label, color = UText, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Text(b.now, color = UText, fontSize = 14.sp)
                            if (b.nextGain != null) Text("  ${b.nextGain}", color = UGreen, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Section("REQUIREMENTS")
                    val needs = if (plot > 1 || gate == null) emptyList() else GameCatalog.upgradeNeeds(empire, building)
                    if (needs.isNotEmpty() && onGoTo != null) needs.forEach { (b, lv) ->
                        // one line per building in the way, with a Go straight to its upgrade page
                        NeedLine("Needs ${b.displayName} Lv $lv (now ${empire.buildingLevel(b)})") { onGoTo(b) }
                    } else Check(gate == null, gate ?: "All buildings required are ready")
                    Check(builderFree, if (builderFree) "A builder is free" else "Builders busy" +
                        if (!Builders.hasSecond(empire, nowEpochMs)) " (VIP 6 or a 2nd Builder Hammer adds one)" else "")

                    Section("RESOURCES")
                    CostLine("🌾 Food", cost.food, empire.food)
                    CostLine("🪵 Wood", cost.timber, empire.timber)
                    CostLine("🪨 Stone", cost.stone, empire.stone)
                    CostLine("🪙 Gold", cost.gold, empire.gold)
                    if (unpack) Text("🎒 Crates in your bag cover the rest: ${Bag.missing(empire, cost).entries.joinToString(", ") { (r, n) -> "${formatCompact(n)} ${Bag.label(r)}" }}",
                        color = UDim, fontSize = 12.sp)

                    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Text("⏱ Time", color = UText, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text(formatCountdown(timeMs), color = UText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            Box(Modifier.fillMaxWidth().padding(16.dp)) {
                when {
                    maxed -> GildedButton(text = "Maximum level reached", onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth())
                    upgrading -> GildedButton(text = "Upgrading… Speed Up", onClick = onSpeedup, modifier = Modifier.fillMaxWidth().testTag("upgrade_screen_speedup"))
                    else -> TutorialSpot(active = com.example.data.Tutorial.focus.value == com.example.data.TutorialStep.BUILD && canGo) {
                        GildedButton(text = if (unpack) "🎒 Open crates & Upgrade" else "Upgrade", icon = Icons.Filled.ArrowUpward, enabled = canGo,
                            onClick = { if (unpack) onUnpackUpgrade() else onUpgrade(); onDismiss() },
                            modifier = Modifier.fillMaxWidth().testTag("upgrade_screen_go"))
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String) {
    Column(Modifier.padding(top = 8.dp)) {
        Text(title, color = UGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(1.dp).background(UGold.copy(alpha = 0.4f)))
    }
}

@Composable
private fun Check(ok: Boolean, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (ok) "✔" else "✖", color = if (ok) UGreen else URed, fontSize = 15.sp, modifier = Modifier.width(24.dp))
        Text(text, color = if (ok) UText else URed, fontSize = 14.sp)
    }
}

@Composable
private fun NeedLine(text: String, onGo: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("✖", color = URed, fontSize = 15.sp, modifier = Modifier.width(24.dp))
        Text(text, color = URed, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Box(Modifier.background(Brush.verticalGradient(listOf(Color(0xFFE8C766), Color(0xFFB8892E))), RoundedCornerShape(8.dp))
            .clickable(onClick = onGo).padding(horizontal = 14.dp, vertical = 6.dp).testTag("upgrade_need_go")) {
            Text("Go", color = Color(0xFF2A1D0C), fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CostLine(label: String, need: Long, have: Long) {
    if (need <= 0) return
    val ok = have >= need
    Row(Modifier.fillMaxWidth().background(Color(0x14FFFFFF), RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(if (ok) "✔" else "✖", color = if (ok) UGreen else URed, fontSize = 14.sp, modifier = Modifier.width(22.dp))
        Text(label, color = UText, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text("${formatCompact(have)} / ${formatCompact(need)}", color = if (ok) UText else URed, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}
