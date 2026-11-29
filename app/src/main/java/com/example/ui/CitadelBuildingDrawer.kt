package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Agriculture
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Castle
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Hardware
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Forest
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hardware
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsMartialArts
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.Research
import com.example.data.ResearchType
import com.example.data.Alliance
import com.example.data.BuildingType
import com.example.data.GameCatalog
import com.example.data.PlayerEmpire
import com.example.data.ResourceCost
import com.example.data.ResourceType
import com.example.data.TroopType
import com.example.data.TroopTiers
import com.example.data.formatCompact
import com.example.data.formatCountdown
import com.example.ui.theme.ArcaneEmerald
import com.example.ui.theme.BasaltSlate
import com.example.ui.theme.BurnishedCharcoal
import com.example.ui.theme.CrownGold
import com.example.ui.theme.DarkInkOnGold
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.EtchedSteel
import com.example.ui.theme.FoodAmber
import com.example.ui.theme.ForgedIron
import com.example.ui.theme.GildedHighlight
import com.example.ui.theme.GoldCoin
import com.example.ui.theme.MonoStatStyle
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.StoneSilver
import com.example.ui.theme.SubtleSteelBorder
import com.example.ui.theme.TimberMoss
import com.example.ui.theme.WarCrimson
import com.example.ui.theme.WeatheredAsh
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CitadelBuildingDrawer(
    building: BuildingType,
    empire: PlayerEmpire,
    alliance: Alliance?,
    nowEpochMs: Long,
    perResourceLastHarvestMs: Map<ResourceType, Long>,
    onDismiss: () -> Unit,
    onUpgradeBuilding: (BuildingType) -> Unit,
    onSpeedupBuilding: () -> Unit,
    onTrainTroops: (TroopType, Long) -> Unit,
    onSpeedupTraining: () -> Unit,
    onCollectSingleResource: (ResourceType) -> Unit,
    onOpenResearch: () -> Unit = {},
    onOpenScoutReports: () -> Unit = {},
    onPromoteTroops: (TroopType) -> Unit = {},
    onForgeGear: (com.example.data.GearSlot) -> Unit = {},
    onHealWounded: () -> Unit = {},
    onBuildTraps: (com.example.data.TrapType, Long) -> Unit = { _, _ -> }
) {
    BackHandler(onBack = onDismiss)

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val level = empire.buildingLevel(building)
    val cost = GameCatalog.upgradeCost(building, level)
    val durationMs = GameCatalog.upgradeDurationMs(building, level, Research.bonusPct(empire, ResearchType.MASONRY))
    val isUpgradingThis = empire.activeBuildKey == building.name && empire.activeBuildEndsAtMs > nowEpochMs
    val otherBuildBusy = empire.activeBuildKey.isNotBlank() && empire.activeBuildKey != building.name
    val requiresKeep = building != BuildingType.KEEP && level >= empire.keepLevel + 2L
    val isMaxLevel = level >= 25L
    val canUpgrade = !isUpgradingThis && !otherBuildBusy && !requiresKeep && !isMaxLevel && cost.canAfford(empire)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BasaltSlate,
        contentColor = ParchmentIvory,
        scrimColor = ObsidianVoid.copy(alpha = 0.65f),
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(44.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(CrownGold.copy(alpha = 0.7f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Building Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(ForgedIron, BurnishedCharcoal)
                            )
                        )
                        .border(1.5.dp, CrownGold.copy(alpha = 0.75f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = buildingDrawerIcon(building),
                        contentDescription = building.displayName,
                        tint = CrownGold,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = building.displayName,
                            style = MaterialTheme.typography.headlineSmall,
                            color = ParchmentIvory
                        )
                        Surface(
                            color = CrownGold.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, CrownGold.copy(alpha = 0.7f)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Lv.$level",
                                style = MonoStatStyle,
                                color = GildedHighlight,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = building.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = WeatheredAsh
                    )
                }
            }

            // Active Construction Banner for this structure
            if (isUpgradingThis) {
                ActiveTimerRibbon(
                    title = "Upgrading to Level ${level + 1}",
                    subtitle = "Remaining",
                    remainingMs = empire.activeBuildEndsAtMs - nowEpochMs,
                    accentColor = CrownGold,
                    speedupLabel = if (empire.speedups > 0) "Speed Up" else "100 Gold",
                    onSpeedup = onSpeedupBuilding,
                    modifier = Modifier.testTag("drawer_speedup_build")
                )
            }

            // Contextual Section (Troop Training / Economy Harvest / Keep Garrison / Alliance Council)
            val troopTypes = GameCatalog.troopTypesFor(building)
            val resourceType = GameCatalog.resourceTypeFor(building)

            if (troopTypes.isNotEmpty()) {
                var picked by remember(building) {
                    // Open on whatever is training here, else the first unit.
                    mutableStateOf(troopTypes.firstOrNull { it.name == empire.activeTrainKey } ?: troopTypes.first())
                }
                if (troopTypes.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        troopTypes.forEach { t ->
                            val on = t == picked
                            Surface(
                                color = if (on) WarCrimson.copy(alpha = 0.25f) else BurnishedCharcoal,
                                border = BorderStroke(1.dp, if (on) CrownGold else SubtleSteelBorder),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable { picked = t }
                            ) {
                                Text(
                                    t.displayName + if (t.isUnlocked(empire)) "" else "  🔒",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (on) CrownGold else ParchmentIvory,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
                MilitaryTrainingSection(
                    troop = picked,
                    empire = empire,
                    nowEpochMs = nowEpochMs,
                    onTrainTroops = onTrainTroops,
                    onSpeedupTraining = onSpeedupTraining,
                    onPromote = onPromoteTroops
                )
            }

            when {
                troopTypes.isNotEmpty() && building != BuildingType.KEEP -> Unit

                resourceType != null -> {
                    EconomyProductionSection(
                        resourceType = resourceType,
                        empire = empire,
                        alliance = alliance,
                        nowEpochMs = nowEpochMs,
                        perResourceLastHarvestMs = perResourceLastHarvestMs,
                        onCollect = { onCollectSingleResource(resourceType) }
                    )
                }

                building == BuildingType.KEEP -> {
                    KeepDominionOverviewSection(empire = empire, nowEpochMs = nowEpochMs)
                }

                building == BuildingType.DRILL -> {
                    DrillGroundsSection(empire = empire)
                }

                building == BuildingType.ACADEMY -> {
                    GildedButton(
                        text = if (empire.activeResearchKey.isNotBlank()) "Open Research (in progress)" else "Open Research",
                        icon = Icons.Filled.School,
                        onClick = onOpenResearch,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                building == BuildingType.HOSPITAL -> HospitalSection(empire = empire, onHeal = onHealWounded)

                building == BuildingType.FORGE -> ForgeSection(empire = empire, onForge = onForgeGear)

                building == BuildingType.STOREHOUSE -> StorehouseSection(empire = empire)

                building == BuildingType.WALL -> WallSection(empire = empire, onBuild = onBuildTraps)

                building == BuildingType.WATCHTOWER -> {
                    WatchtowerSection(empire = empire)
                    GildedButton(
                        text = "Scout Reports",
                        icon = Icons.Filled.Visibility,
                        onClick = onOpenScoutReports,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                building == BuildingType.ALLIANCE_HALL -> {
                    AllianceHallOverviewSection(empire = empire, alliance = alliance)
                }
            }

            HorizontalDivider(color = SubtleSteelBorder)

            // Structure Upgrade Panel
            ObsidianCard(
                highlightBorder = if (canUpgrade) ArcaneEmerald.copy(alpha = 0.75f) else EtchedSteel
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Construction,
                            contentDescription = null,
                            tint = if (canUpgrade) ArcaneEmerald else CrownGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isMaxLevel) "Maximum Tier Reached" else "Upgrade to Level ${level + 1}",
                            style = MaterialTheme.typography.titleMedium,
                            color = ParchmentIvory
                        )
                    }
                    if (!isMaxLevel) {
                        Text(
                            text = formatCountdown(durationMs),
                            style = MonoStatStyle,
                            color = WeatheredAsh
                        )
                    }
                }

                if (!isMaxLevel) {
                    Spacer(Modifier.height(10.dp))
                    ResourceCostRow(cost = cost, empire = empire)
                    Spacer(Modifier.height(12.dp))

                    val helperReason = when {
                        isUpgradingThis -> "Construction is currently underway."
                        otherBuildBusy -> {
                            val activeName = BuildingType.fromRaw(empire.activeBuildKey)?.displayName ?: "Structure"
                            "Builder busy on $activeName."
                        }
                        requiresKeep -> "Requires Obsidian Keep Lv.${(level - 1).coerceAtLeast(1)}."
                        !cost.canAfford(empire) -> "Gather more resources to start construction."
                        else -> null
                    }
                    if (helperReason != null) {
                        Text(
                            text = helperReason,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (requiresKeep || !cost.canAfford(empire)) EmberCrimson else WeatheredAsh
                        )
                        Spacer(Modifier.height(8.dp))
                    }

                    GildedButton(
                        text = if (isUpgradingThis) "Upgrading…" else "Upgrade to Lv.${level + 1}",
                        onClick = { onUpgradeBuilding(building) },
                        enabled = canUpgrade,
                        icon = Icons.Filled.ArrowUpward,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_upgrade_button")
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun MilitaryTrainingSection(
    troop: TroopType,
    empire: PlayerEmpire,
    nowEpochMs: Long,
    onTrainTroops: (TroopType, Long) -> Unit,
    onSpeedupTraining: () -> Unit,
    onPromote: (TroopType) -> Unit = {}
) {
    var sliderValue by remember(troop) { mutableFloatStateOf(25f) }
    val batchCap = GameCatalog.trainBatchCap(empire)
    val qty = (sliderValue.roundToLong() / 5L * 5L).coerceIn(5L, batchCap)
    val cost = GameCatalog.trainingCost(troop, qty, TroopTiers.tier(empire, troop))
    val durationMs = GameCatalog.trainingDurationMs(troop, qty, empire.buildingLevel(troop.building), Research.bonusPct(empire, ResearchType.DRILL_DOCTRINE))
    val isTrainingThis = empire.activeTrainKey == troop.name && empire.activeTrainEndsAtMs > nowEpochMs
    val otherTrainingBusy = empire.activeTrainKey.isNotBlank() && empire.activeTrainKey != troop.name
    val unlocked = troop.isUnlocked(empire)
    val canTrain = unlocked && !isTrainingThis && !otherTrainingBusy && cost.canAfford(empire)

    ObsidianCard(highlightBorder = WarCrimson.copy(alpha = 0.65f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${troop.displayName}  •  T${TroopTiers.tier(empire, troop)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = ParchmentIvory
                )
                Text(
                    text = "${troop.counters} • ${"%.1f".format(TroopTiers.unitPower(empire, troop)).removeSuffix(".0")} PWR / unit",
                    style = MaterialTheme.typography.bodySmall,
                    color = WeatheredAsh
                )
            }
            Surface(
                color = BurnishedCharcoal,
                border = BorderStroke(1.dp, CrownGold.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "Garrison: ${formatCompact(empire.troopCount(troop))}",
                    style = MonoStatStyle,
                    color = GildedHighlight,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (isTrainingThis) {
            ActiveTimerRibbon(
                title = "Training ${empire.activeTrainQty} ${troop.displayName}",
                subtitle = "Ready in",
                remainingMs = empire.activeTrainEndsAtMs - nowEpochMs,
                accentColor = EmberCrimson,
                speedupLabel = if (empire.speedups > 0) "Speed Up" else "80 Gold",
                onSpeedup = onSpeedupTraining,
                modifier = Modifier.testTag("drawer_speedup_train")
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recruit Batch: $qty",
                    style = MaterialTheme.typography.labelLarge,
                    color = ParchmentIvory
                )
                Text(
                    text = formatCountdown(durationMs),
                    style = MonoStatStyle,
                    color = WeatheredAsh
                )
            }
            Slider(
                value = sliderValue,
                onValueChange = { sliderValue = it },
                valueRange = 5f..batchCap.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = CrownGold,
                    activeTrackColor = WarCrimson,
                    inactiveTrackColor = BurnishedCharcoal
                ),
                modifier = Modifier.testTag("drawer_train_slider")
            )
            ResourceCostRow(cost = cost, empire = empire)
            Spacer(Modifier.height(10.dp))
            if (!unlocked) {
                Text(
                    text = troop.unlockText,
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberCrimson
                )
                Spacer(Modifier.height(6.dp))
            }
            if (otherTrainingBusy) {
                val activeTroop = TroopType.fromRaw(empire.activeTrainKey)?.displayName ?: "Troops"
                Text(
                    text = "Barracks queue busy training $activeTroop.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WeatheredAsh
                )
                Spacer(Modifier.height(6.dp))
            }
            CrimsonButton(
                text = "Train $qty ${troop.displayName}",
                onClick = { onTrainTroops(troop, qty) },
                enabled = canTrain,
                icon = Icons.Filled.SportsMartialArts,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("drawer_train_button")
            )
        }
        if (unlocked) TierPromotionRow(troop = troop, empire = empire, onPromote = onPromote)
    }
}

/** Troop tier (from Iron Crown): current tier, what the next one gives, and the Promote button. */
@Composable
private fun TierPromotionRow(troop: TroopType, empire: PlayerEmpire, onPromote: (TroopType) -> Unit) {
    val cur = TroopTiers.tier(empire, troop)
    Spacer(Modifier.height(12.dp))
    Surface(color = Color(0x22000000), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tier ${TroopTiers.roman(cur)}", style = MaterialTheme.typography.titleSmall, color = GildedHighlight,
                    modifier = Modifier.weight(1f))
                Text("x${"%.2f".format(TroopTiers.mult(cur))} strength", style = MonoStatStyle, color = ParchmentIvory)
            }
            if (cur >= TroopTiers.MAX_TIER) {
                Text("Your ${troop.displayName} are at the highest tier.", style = MaterialTheme.typography.bodySmall, color = WeatheredAsh)
            } else {
                val next = cur + 1
                val c = TroopTiers.promoteCost(troop, next)
                val blocker = TroopTiers.promoteBlocker(empire, troop)
                Text(
                    "Tier ${TroopTiers.roman(next)}: x${"%.2f".format(TroopTiers.mult(next))} strength for every ${troop.displayName}, " +
                        "now and trained later. Training then costs ${((TroopTiers.costMult(next) - 1) * 100).toInt()}% more.",
                    style = MaterialTheme.typography.bodySmall, color = WeatheredAsh
                )
                ResourceCostRow(cost = c, empire = empire)
                if (blocker != null) Text(blocker, style = MaterialTheme.typography.bodySmall, color = EmberCrimson)
                GildedButton(
                    text = "Promote to Tier ${TroopTiers.roman(next)}",
                    icon = Icons.Filled.SportsMartialArts,
                    onClick = { onPromote(troop) },
                    enabled = blocker == null,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun DrillGroundsSection(empire: PlayerEmpire) {
    val now = GameCatalog.trainBatchCap(empire)
    val next = GameCatalog.trainBatchCap(empire.drillLevel + 1L)
    ObsidianCard(highlightBorder = WarCrimson.copy(alpha = 0.65f)) {
        Text("Training batch size", style = MaterialTheme.typography.titleMedium, color = ParchmentIvory)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Up to ${formatCompact(now)} troops per batch",
            style = MonoStatStyle,
            color = GildedHighlight
        )
        Text(
            text = if (empire.drillLevel < 25L) "Next level: ${formatCompact(next)} per batch" else "Maximum level reached",
            style = MaterialTheme.typography.bodySmall,
            color = WeatheredAsh
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Applies to every unit: Infantry, Cavalry, Archers, Siege, Pikemen and Mages.",
            style = MaterialTheme.typography.bodySmall,
            color = WeatheredAsh
        )
    }
}

@Composable
private fun EconomyProductionSection(
    resourceType: ResourceType,
    empire: PlayerEmpire,
    alliance: Alliance?,
    nowEpochMs: Long,
    perResourceLastHarvestMs: Map<ResourceType, Long>,
    onCollect: () -> Unit
) {
    val hourlyRate = GameCatalog.hourlyRateFor(empire, alliance, resourceType)
    val accrued = GameCatalog.accruedForResource(
        empire, alliance, resourceType, nowEpochMs, perResourceLastHarvestMs
    )
    val floor = when (resourceType) {
        ResourceType.FOOD -> 45L
        ResourceType.TIMBER -> 45L
        ResourceType.STONE -> 35L
        ResourceType.GOLD -> 25L
    }
    val collectAmount = accrued.coerceAtLeast(floor)
    val accent = resourceAccentColor(resourceType)
    val yieldBonusPct = (alliance?.techYieldLevel ?: 0L) * 8L

    ObsidianCard(highlightBorder = accent.copy(alpha = 0.7f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "${resourceType.displayName} Production",
                    style = MaterialTheme.typography.titleMedium,
                    color = ParchmentIvory
                )
                Text(
                    text = "+${formatCompact(hourlyRate)} / hr" +
                        if (yieldBonusPct > 0L) " (+$yieldBonusPct% Alliance)" else "",
                    style = MonoStatStyle,
                    color = accent
                )
            }
            Surface(
                color = accent.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = resourceIcon(resourceType),
                        contentDescription = resourceType.displayName,
                        tint = accent,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "+${formatCompact(collectAmount)}",
                        style = MonoStatStyle,
                        color = ParchmentIvory
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        GildedButton(
            text = "Collect +${formatCompact(collectAmount)} ${resourceType.displayName}",
            onClick = onCollect,
            icon = Icons.Filled.TrendingUp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("drawer_collect_resource")
        )
    }
}

@Composable
private fun KeepDominionOverviewSection(empire: PlayerEmpire, nowEpochMs: Long) {
    val shieldRemaining = (empire.shieldUntilEpochMs - nowEpochMs).coerceAtLeast(0L)
    ObsidianCard(highlightBorder = CrownGold.copy(alpha = 0.6f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Dominion Strength", style = MaterialTheme.typography.titleMedium, color = ParchmentIvory)
                Text(
                    text = "Unlocks buildings up to Lv.${(empire.keepLevel + 2L).coerceAtMost(25L)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = WeatheredAsh
                )
            }
            Text(
                text = "${formatCompact(empire.power)} PWR",
                style = MonoStatStyle,
                color = GildedHighlight
            )
        }

        if (shieldRemaining > 0L) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Shield, contentDescription = null, tint = ArcaneEmerald, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Peace Shield active • ${formatCountdown(shieldRemaining)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = ArcaneEmerald
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GarrisonMiniChip("Infantry", empire.infantry, Modifier.weight(1f))
            GarrisonMiniChip("Cavalry", empire.cavalry, Modifier.weight(1f))
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GarrisonMiniChip("Archers", empire.archers, Modifier.weight(1f))
            GarrisonMiniChip("Siege", empire.siege, Modifier.weight(1f))
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GarrisonMiniChip("Pikemen", empire.pikemen, Modifier.weight(1f))
            GarrisonMiniChip("Mages", empire.mages, Modifier.weight(1f))
        }
    }
}

@Composable
private fun GarrisonMiniChip(label: String, count: Long, modifier: Modifier = Modifier) {
    Surface(
        color = BurnishedCharcoal,
        border = BorderStroke(1.dp, SubtleSteelBorder),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = WeatheredAsh)
            Text(formatCompact(count), style = MonoStatStyle, color = ParchmentIvory)
        }
    }
}

@Composable
private fun AllianceHallOverviewSection(empire: PlayerEmpire, alliance: Alliance?) {
    ObsidianCard(highlightBorder = CrownGold.copy(alpha = 0.55f)) {
        if (alliance != null) {
            Text(
                text = "[${alliance.tag}] ${alliance.name}",
                style = MaterialTheme.typography.titleMedium,
                color = GildedHighlight
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${alliance.memberUids.size} Lords • Rally Capacity Tier ${empire.allianceHallLevel}",
                style = MaterialTheme.typography.bodySmall,
                color = WeatheredAsh
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TechMiniBadge("March +${alliance.techMarchLevel * 5}%", Modifier.weight(1f))
                TechMiniBadge("Yield +${alliance.techYieldLevel * 8}%", Modifier.weight(1f))
                TechMiniBadge("Atk +${alliance.techAttackLevel * 6}%", Modifier.weight(1f))
            }
        } else {
            Text(
                text = "No Alliance Sworn",
                style = MaterialTheme.typography.titleMedium,
                color = ParchmentIvory
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Visit the Alliance tab to found or join a war council, unlock shared Tech Buffs, and launch coordinated War Rallies.",
                style = MaterialTheme.typography.bodySmall,
                color = WeatheredAsh
            )
        }
    }
}

@Composable
private fun TechMiniBadge(text: String, modifier: Modifier = Modifier) {
    Surface(
        color = BurnishedCharcoal,
        border = BorderStroke(1.dp, EtchedSteel),
        shape = RoundedCornerShape(6.dp),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = GildedHighlight,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ResourceCostRow(cost: ResourceCost, empire: PlayerEmpire) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        CostChip(Icons.Filled.Grass, FoodAmber, cost.food, empire.food >= cost.food, Modifier.weight(1f))
        CostChip(Icons.Filled.Forest, TimberMoss, cost.timber, empire.timber >= cost.timber, Modifier.weight(1f))
        CostChip(Icons.Filled.Landscape, StoneSilver, cost.stone, empire.stone >= cost.stone, Modifier.weight(1f))
        CostChip(Icons.Filled.MonetizationOn, GoldCoin, cost.gold, empire.gold >= cost.gold, Modifier.weight(1f))
    }
}

@Composable
private fun CostChip(
    icon: ImageVector,
    tint: Color,
    amount: Long,
    affordable: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (affordable) BurnishedCharcoal else WarCrimson.copy(alpha = 0.22f),
        border = BorderStroke(1.dp, if (affordable) SubtleSteelBorder else EmberCrimson.copy(alpha = 0.7f)),
        shape = RoundedCornerShape(7.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(3.dp))
            Text(
                text = formatCompact(amount),
                style = MaterialTheme.typography.labelSmall,
                color = if (affordable) ParchmentIvory else EmberCrimson,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

internal fun buildingDrawerIcon(type: BuildingType): ImageVector = when (type) {
    BuildingType.KEEP -> Icons.Filled.Castle
    BuildingType.BARRACKS -> Icons.Filled.SportsMartialArts
    BuildingType.STABLES -> Icons.Filled.Shield
    BuildingType.ARCHERY -> Icons.Filled.MyLocation
    BuildingType.SIEGE -> Icons.Filled.LocalFireDepartment
    BuildingType.ALLIANCE_HALL -> Icons.Filled.Groups
    BuildingType.DRILL -> Icons.Filled.FitnessCenter
    BuildingType.ACADEMY -> Icons.Filled.School
    BuildingType.WATCHTOWER -> Icons.Filled.Visibility
    BuildingType.HOSPITAL -> Icons.Filled.LocalHospital
    BuildingType.WALL -> Icons.Filled.Shield
    BuildingType.FORGE -> Icons.Filled.Hardware
    BuildingType.STOREHOUSE -> Icons.Filled.Lock
    BuildingType.FARM -> Icons.Filled.Agriculture
    BuildingType.LUMBER -> Icons.Filled.Forest
    BuildingType.QUARRY -> Icons.Filled.Hardware
    BuildingType.MINT -> Icons.Filled.AccountBalance
}

internal fun resourceIcon(type: ResourceType): ImageVector = when (type) {
    ResourceType.FOOD -> Icons.Filled.Grass
    ResourceType.TIMBER -> Icons.Filled.Forest
    ResourceType.STONE -> Icons.Filled.Landscape
    ResourceType.GOLD -> Icons.Filled.MonetizationOn
}

internal fun resourceAccentColor(type: ResourceType): Color = when (type) {
    ResourceType.FOOD -> FoodAmber
    ResourceType.TIMBER -> TimberMoss
    ResourceType.STONE -> StoneSilver
    ResourceType.GOLD -> GoldCoin
}

/** What this lord's scouts can see at the current Watchtower level. */
@Composable
private fun WatchtowerSection(empire: PlayerEmpire) {
    val lv = empire.watchtowerLevel
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Your scouts can see:", style = MaterialTheme.typography.titleSmall, color = ParchmentIvory)
        com.example.data.Scouting.TIERS.forEach { t ->
            val open = lv >= t.level
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (open) "✓" else "🔒", color = if (open) ArcaneEmerald else WeatheredAsh, modifier = Modifier.width(26.dp))
                Text(t.label, style = MaterialTheme.typography.bodyMedium, color = if (open) ParchmentIvory else WeatheredAsh,
                    modifier = Modifier.weight(1f))
                if (!open) Text("Lv ${t.level}", style = MaterialTheme.typography.labelMedium, color = WeatheredAsh)
            }
        }
        Text("Scout enemy castles from the Realm map. A lord with a taller tower hides some of their secrets.",
            style = MaterialTheme.typography.bodySmall, color = WeatheredAsh)
    }
}

/** Field Hospital: beds in use, who is wounded, and the Heal button. */
@Composable
private fun HospitalSection(empire: PlayerEmpire, onHeal: () -> Unit) {
    val n = com.example.data.Fortifications.woundedTotal(empire)
    val beds = com.example.data.Fortifications.beds(empire)
    val food = com.example.data.Fortifications.healFood(n)
    val gold = com.example.data.Fortifications.healGold(n)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Beds: ${formatCompact(n)} / ${formatCompact(beds)}", style = MaterialTheme.typography.titleSmall, color = ParchmentIvory)
        if (n == 0L) {
            Text("No wounded. Troops lost in battle come here instead of dying, while beds are free.",
                style = MaterialTheme.typography.bodySmall, color = WeatheredAsh)
        } else {
            TroopType.entries.forEach { t ->
                val c = empire.wounded[t.firestoreField] ?: 0L
                if (c > 0) Row {
                    Text(t.displayName, style = MaterialTheme.typography.bodyMedium, color = WeatheredAsh, modifier = Modifier.weight(1f))
                    Text(formatCompact(c), style = MaterialTheme.typography.bodyMedium, color = ParchmentIvory)
                }
            }
        }
        GildedButton(
            text = if (n == 0L) "No wounded to heal" else "Heal all • ${formatCompact(food)} Food, ${formatCompact(gold)} Gold",
            icon = Icons.Filled.LocalHospital,
            onClick = onHeal,
            enabled = n > 0 && empire.food >= food && empire.gold >= gold,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** Castle Wall: defence, trap room, and building each kind of trap. */
@Composable
private fun WallSection(empire: PlayerEmpire, onBuild: (com.example.data.TrapType, Long) -> Unit) {
    val total = com.example.data.Fortifications.trapsTotal(empire)
    val cap = com.example.data.Fortifications.trapCapacity(empire.wallLevel)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Wall & trap defence: +${formatCompact(com.example.data.Fortifications.baseDefense(empire))}",
            style = MaterialTheme.typography.titleSmall, color = ParchmentIvory)
        Text("Traps: ${formatCompact(total)} / ${formatCompact(cap)}. Each kind hits 50% harder against the troops it counters. " +
            "Some traps break every time your castle is attacked.",
            style = MaterialTheme.typography.bodySmall, color = WeatheredAsh)
        com.example.data.TrapType.entries.forEach { t ->
            val locked = empire.wallLevel < t.unlockWall
            val have = com.example.data.Fortifications.traps(empire, t)
            val max = com.example.data.Fortifications.maxTraps(empire, t)
            Surface(color = Color(0x22000000), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t.icon, modifier = Modifier.width(28.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.title, style = MaterialTheme.typography.bodyMedium, color = if (locked) WeatheredAsh else ParchmentIvory)
                            Text(if (locked) "Unlocks at Wall Lv ${t.unlockWall}" else "+${t.defense} defence each • strong vs ${t.counters}",
                                style = MaterialTheme.typography.labelSmall, color = WeatheredAsh)
                        }
                        Text(formatCompact(have), style = MaterialTheme.typography.titleSmall, color = ParchmentIvory)
                    }
                    if (!locked) {
                        val cost = listOfNotNull(
                            t.food.takeIf { it > 0 }?.let { "$it F" }, t.timber.takeIf { it > 0 }?.let { "$it T" },
                            t.stone.takeIf { it > 0 }?.let { "$it S" }, t.gold.takeIf { it > 0 }?.let { "$it G" }
                        ).joinToString(" ")
                        Text("Each: $cost", style = MaterialTheme.typography.labelSmall, color = WeatheredAsh)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(10L, 50L).forEach { q ->
                                OutlinedButton(onClick = { onBuild(t, q) }, enabled = max >= q, modifier = Modifier.weight(1f)) { Text("+$q") }
                            }
                            OutlinedButton(onClick = { onBuild(t, max) }, enabled = max > 0, modifier = Modifier.weight(1f)) {
                                Text("Max ${formatCompact(max)}")
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The Forge (from Iron Crown): six gear slots, each forged up through the rarities. */
@Composable
private fun ForgeSection(empire: PlayerEmpire, onForge: (com.example.data.GearSlot) -> Unit) {
    val G = com.example.data.Gear
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Gear bonus: +${"%.1f".format(G.attackPct(empire))}% attack • +${"%.1f".format(G.defensePct(empire))}% defence" +
                (if (G.siegePct(empire) > 0) " • +${"%.1f".format(G.siegePct(empire))}% vs strongholds" else ""),
            style = MaterialTheme.typography.titleSmall, color = ParchmentIvory
        )
        com.example.data.GearSlot.entries.forEach { slot ->
            val r = G.rarity(empire, slot)
            val rc = Color(r.color)
            val maxed = r == com.example.data.GearRarity.SOVEREIGN
            val next = if (maxed) null else com.example.data.GearRarity.entries[r.ordinal + 1]
            Surface(
                color = Color(0x22000000), shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, rc.copy(alpha = 0.7f)), modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(slot.icon, modifier = Modifier.width(30.dp))
                        Column(Modifier.weight(1f)) {
                            Text(slot.itemName, style = MaterialTheme.typography.bodyMedium, color = ParchmentIvory)
                            Text(
                                if (r == com.example.data.GearRarity.UNFORGED) "${slot.title} • not forged yet" else "${slot.title} • ${G.describe(slot, r)}",
                                style = MaterialTheme.typography.labelSmall, color = WeatheredAsh
                            )
                        }
                        Text(r.title, style = MaterialTheme.typography.labelMedium, color = rc)
                    }
                    if (next != null) {
                        val blocker = G.forgeBlocker(empire, slot)
                        Text("${next.title}: ${G.describe(slot, next)}", style = MaterialTheme.typography.labelSmall, color = Color(next.color))
                        ResourceCostRow(cost = G.forgeCost(slot, next.ordinal), empire = empire)
                        if (blocker != null) Text(blocker, style = MaterialTheme.typography.bodySmall, color = EmberCrimson)
                        OutlinedButton(onClick = { onForge(slot) }, enabled = blocker == null, modifier = Modifier.fillMaxWidth()) {
                            Text(if (r == com.example.data.GearRarity.UNFORGED) "Forge ${next.title}" else "Refine to ${next.title}")
                        }
                    }
                }
            }
        }
    }
}

/** Storehouse (from Iron Crown): how much of each resource raiders can't take. */
@Composable
private fun StorehouseSection(empire: PlayerEmpire) {
    val safe = com.example.data.Fortifications.storehouseSafe(empire.storehouseLevel)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Safe from raids: ${formatCompact(safe)} of each resource", style = MaterialTheme.typography.titleSmall, color = ParchmentIvory)
        listOf("Food" to empire.food, "Timber" to empire.timber, "Stone" to empire.stone, "Gold" to empire.gold).forEach { (name, have) ->
            val exposed = (have - safe).coerceAtLeast(0L)
            Row {
                Text(name, style = MaterialTheme.typography.bodyMedium, color = WeatheredAsh, modifier = Modifier.weight(1f))
                Text(if (exposed == 0L) "All safe" else "${formatCompact(exposed)} at risk",
                    style = MaterialTheme.typography.bodyMedium, color = if (exposed == 0L) ArcaneEmerald else EmberCrimson)
            }
        }
        Text("A raid takes up to 15% of what's at risk (25% for a rally). Spend or upgrade to keep more safe.",
            style = MaterialTheme.typography.bodySmall, color = WeatheredAsh)
    }
}
