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
import androidx.compose.ui.unit.sp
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
    onSpeedupBuild2: () -> Unit = {},
    onUnpackUpgrade: (BuildingType) -> Unit = {},
    onUpgradePlot: (BuildingType, Int) -> Unit = { _, _ -> },
    onTrainTroops: (TroopType, Long) -> Unit,
    onSpeedupTraining: () -> Unit,
    onCollectSingleResource: (ResourceType) -> Unit,
    onOpenResearch: () -> Unit = {},
    onOpenScoutReports: () -> Unit = {},
    onPromoteTroops: (TroopType) -> Unit = {},
    onOpenTrainingHall: (TroopType) -> Unit = {},
    armory: ArmoryActions = ArmoryActions(),
    onHealWounded: () -> Unit = {},
    onOpenHospital: () -> Unit = {},
    onOpenEmbassy: () -> Unit = {},
    help: com.example.data.AllianceHelpActions = com.example.data.AllianceHelpActions(),
    onOpenHeroes: () -> Unit = {},
    onRepairWall: () -> Unit = {},
    onReviveSanctuary: () -> Unit = {},
    onFinishTraps: () -> Unit = {},
    onRepairTraps: () -> Unit = {},
    onBuildTraps: (com.example.data.TrapType, Long) -> Unit = { _, _ -> }
) {
    BackHandler(onBack = onDismiss)

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val level = empire.buildingLevel(building)
    val cost = GameCatalog.upgradeCost(building, level)
    val durationMs = GameCatalog.upgradeDurationMs(building, level, Research.bonusPct(empire, ResearchType.MASONRY))
    val inQueue2 = empire.build2Key == building.name && empire.build2EndsAtMs > nowEpochMs   // the 2nd builder (part 61)
    val isUpgradingThis = (empire.activeBuildKey == building.name && empire.activeBuildEndsAtMs > nowEpochMs) || inQueue2
    val otherBuildBusy = !isUpgradingThis && !com.example.data.Builders.hasFreeQueue(empire, nowEpochMs)
    val isMaxLevel = level >= 25L
    val blocker = if (isMaxLevel) null else GameCatalog.upgradeBlocker(empire, building)   // Castle gate, prerequisites, unlock (part 56)
    val requiresKeep = blocker != null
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
                    remainingMs = (if (inQueue2) empire.build2EndsAtMs else empire.activeBuildEndsAtMs) - nowEpochMs,
                    accentColor = CrownGold,
                    speedupLabel = if (if (inQueue2) empire.build2EndsAtMs - nowEpochMs <= com.example.data.Vip.freeFinishMs(empire, nowEpochMs)
                                       else com.example.data.Vip.canFreeFinish(empire, nowEpochMs)) "Free"
                                   else if (com.example.data.Speedups.any(empire)) "Speed Up ⏱" else "No speed-ups",
                    onSpeedup = if (inQueue2) onSpeedupBuild2 else onSpeedupBuilding,
                    modifier = Modifier.testTag("drawer_speedup_build")
                )
                if (empire.allianceId.isNotBlank()) {
                    val helpKind = if (inQueue2) "BUILD2" else "BUILD"   // the 2nd queue asks too (part 73)
                    val asked = help.mine(helpKind, building.name)
                    OutlinedButton(
                        onClick = { help.onRequest(helpKind) },
                        enabled = asked == null,
                        border = BorderStroke(1.dp, CrownGold),
                        modifier = Modifier.fillMaxWidth().testTag("drawer_ask_help")
                    ) {
                        Text(if (asked == null) "Ask Alliance for Help (up to ${com.example.data.Embassy.maxHelps(empire)})"
                            else "Helps received: ${asked.helps}/${asked.maxHelps}", color = CrownGold)
                    }
                }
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
                TrainingHallEntry(
                    troop = picked,
                    empire = empire,
                    nowEpochMs = nowEpochMs,
                    onOpen = { onOpenTrainingHall(picked) },
                    onSpeedupTraining = onSpeedupTraining
                )
            }

            when {
                troopTypes.isNotEmpty() && building != BuildingType.KEEP && building != BuildingType.ACADEMY -> Unit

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
                    GildedButton(
                        text = "Heroes • ${com.example.data.BuildingCurves.heroSlots(empire.keepLevel)} march hero slot(s)",
                        onClick = onOpenHeroes,
                        modifier = Modifier.fillMaxWidth().testTag("open_heroes")
                    )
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

                building == BuildingType.HOSPITAL -> HospitalSection(empire = empire, nowEpochMs = nowEpochMs, onOpen = onOpenHospital, onRevive = onReviveSanctuary)

                building == BuildingType.FORGE -> ForgeSection(empire = empire, armory = armory)

                building == BuildingType.STOREHOUSE -> StorehouseSection(empire = empire)

                building == BuildingType.WALL -> WallSection(empire = empire, nowEpochMs = nowEpochMs, onBuild = onBuildTraps, onFinish = onFinishTraps, onRepair = onRepairTraps, onRepairWall = onRepairWall)

                building == BuildingType.WATCHTOWER -> {
                    WatchtowerSection(empire = empire)
                    GildedButton(
                        text = "Scout Reports",
                        icon = Icons.Filled.Visibility,
                        onClick = onOpenScoutReports,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                building == BuildingType.EMBASSY -> {
                    Text("Room for ${formatCompact(com.example.data.Embassy.cap(empire))} allied troops • " +
                        "${com.example.data.Embassy.maxHelps(empire)} helps per timer • ${help.canHelp.size} allies need help",
                        style = MaterialTheme.typography.bodyMedium, color = ParchmentIvory)
                    GildedButton(
                        text = "Open Embassy",
                        icon = Icons.Filled.Groups,
                        onClick = onOpenEmbassy,
                        modifier = Modifier.fillMaxWidth().testTag("open_embassy")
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
                            val activeName = listOf(empire.activeBuildKey, empire.build2Key).mapNotNull { BuildingType.fromRaw(it)?.displayName }
                                .joinToString(" and ").ifBlank { "Structure" }
                            "Builder busy on $activeName." + if (!com.example.data.Builders.hasSecond(empire, nowEpochMs)) " VIP 6 or a 2nd Builder Hammer adds a second." else ""
                        }
                        blocker != null -> "$blocker."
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

                    val unpack = !isUpgradingThis && !otherBuildBusy && !requiresKeep && com.example.data.Bag.canUnpackFor(empire, cost)
                    if (unpack) {   // auto-unpack (part 64): open just the missing crates, then build
                        val miss = com.example.data.Bag.missing(empire, cost).entries.joinToString(", ") { (r, n) -> "${formatCompact(n)} ${com.example.data.Bag.label(r)}" }
                        GildedButton(
                            text = "🎒 Open crates ($miss) & upgrade",
                            onClick = { onUnpackUpgrade(building) },
                            icon = Icons.Filled.ArrowUpward,
                            modifier = Modifier.fillMaxWidth().testTag("drawer_unpack_upgrade")
                        )
                    } else GildedButton(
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

            if (building in com.example.data.Plots.KINDS) PlotsCard(building, empire, nowEpochMs, onUpgradePlot)   // part 75

            Spacer(Modifier.height(8.dp))
        }
    }
}

/** Plots 2-4 of this building (part 75): each one builds and upgrades on its own, same costs and times. */
@Composable
private fun PlotsCard(building: BuildingType, empire: PlayerEmpire, nowEpochMs: Long, onUpgradePlot: (BuildingType, Int) -> Unit) {
    val P = com.example.data.Plots
    ObsidianCard {
        Text("More ${building.displayName} plots (${P.levels(empire, building).count { it >= 1 }}/${P.MAX})",
            color = CrownGold, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text("Each plot adds its own " + when (building) {
            BuildingType.HOSPITAL -> "beds"; BuildingType.DRILL -> "quarter batch to every hall"; else -> "output and Lv 25 bonus" } +
            ". Plot 2 opens at Castle 10, plot 3 at 15, plot 4 at 20.", color = WeatheredAsh, fontSize = 12.sp)
        (2..P.MAX).forEach { n ->
            val key = P.key(building, n)
            val lv = P.level(empire, building, n)
            val why = P.blocker(empire, building, n, nowEpochMs)
            val building0 = (empire.activeBuildKey == key && empire.activeBuildEndsAtMs > nowEpochMs) || (empire.build2Key == key && empire.build2EndsAtMs > nowEpochMs)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${P.name(key)}  " + if (lv == 0L) "not built" else "Lv $lv", color = ParchmentIvory, fontSize = 14.sp)
                    Text(why ?: GameCatalog.upgradeCost(building, lv).let { c ->
                        listOfNotNull(c.food.takeIf { it > 0 }?.let { "🌾${formatCompact(it)}" }, c.timber.takeIf { it > 0 }?.let { "🪵${formatCompact(it)}" },
                            c.stone.takeIf { it > 0 }?.let { "🪨${formatCompact(it)}" }, c.gold.takeIf { it > 0 }?.let { "🪙${formatCompact(it)}" }).joinToString(" ")
                    }, color = if (why == null || building0) WeatheredAsh else EmberCrimson, fontSize = 11.sp)
                }
                OutlinedButton(onClick = { onUpgradePlot(building, n) }, enabled = why == null, modifier = Modifier.testTag("plot_${key}")) {
                    Text(if (lv == 0L) "Build" else "Upgrade", color = if (why == null) CrownGold else WeatheredAsh)
                }
            }
        }
    }
}

/** In the building's panel: garrison, what's training, and the door to the Training Hall. */
@Composable
private fun TrainingHallEntry(
    troop: TroopType,
    empire: PlayerEmpire,
    nowEpochMs: Long,
    onOpen: () -> Unit,
    onSpeedupTraining: () -> Unit
) {
    val trainingThis = empire.activeTrainKey == troop.name && empire.activeTrainEndsAtMs > nowEpochMs
    ObsidianCard(highlightBorder = WarCrimson.copy(alpha = 0.65f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(troopEmblem(troop), fontSize = 30.sp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("${troop.displayName}  •  Tier ${TroopTiers.roman(TroopTiers.tier(empire, troop))}",
                    style = MaterialTheme.typography.titleMedium, color = ParchmentIvory)
                Text("Garrison: ${formatCompact(empire.troopCount(troop))}" + if (troop.isUnlocked(empire)) "" else "  •  ${troop.unlockText}",
                    style = MaterialTheme.typography.bodySmall, color = WeatheredAsh)
            }
        }
        Spacer(Modifier.height(10.dp))
        if (trainingThis) {
            ActiveTimerRibbon(
                title = "Training ${empire.activeTrainQty} ${troop.displayName}",
                subtitle = "Ready in",
                remainingMs = empire.activeTrainEndsAtMs - nowEpochMs,
                accentColor = EmberCrimson,
                speedupLabel = if (com.example.data.Speedups.any(empire)) "Speed Up ⏱" else "No speed-ups",
                onSpeedup = onSpeedupTraining,
                modifier = Modifier.testTag("drawer_speedup_train")
            )
            Spacer(Modifier.height(8.dp))
        }
        CrimsonButton(
            text = "Open Training Hall",
            onClick = onOpen,
            icon = Icons.Filled.SportsMartialArts,
            modifier = Modifier.fillMaxWidth().testTag("drawer_train_button")
        )
    }
}

@Composable
private fun DrillGroundsSection(empire: PlayerEmpire) {
    val now = GameCatalog.drillBonus(empire.drillLevel)
    val next = GameCatalog.drillBonus(empire.drillLevel + 1L)
    ObsidianCard(highlightBorder = WarCrimson.copy(alpha = 0.65f)) {
        Text("Bigger training batches", style = MaterialTheme.typography.titleMedium, color = ParchmentIvory)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "+${formatCompact(now)} troops per batch in every hall",
            style = MonoStatStyle,
            color = GildedHighlight
        )
        Text(
            text = if (empire.drillLevel < 25L) "Next level: +${formatCompact(next)} per batch" else "Maximum level reached",
            style = MaterialTheme.typography.bodySmall,
            color = WeatheredAsh
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Applies to every hall: Barracks, Stables, Archery Range, Siege Workshop and Mage Spire.",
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
    val collectAmount = accrued.coerceAtLeast(0L).let { if (it < floor) 0L else it }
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
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Collected automatically into your stores. Upgrade to produce more.",
            style = MaterialTheme.typography.bodySmall,
            color = WeatheredAsh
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
                    text = "Buildings can rise to Lv.${empire.keepLevel} • ${com.example.data.BuildingCurves.heroSlots(empire.keepLevel)} hero slot(s)",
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
                text = "${alliance.memberUids.size} Lords • Rally Capacity ${formatCompact(com.example.data.BuildingCurves.rallyBase(empire.allianceHallLevel))}",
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
            ResourceIcon(icon, tint, null, Modifier.size(15.dp))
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
    BuildingType.EMBASSY -> Icons.Filled.Groups
    BuildingType.MAGE_SPIRE -> Icons.Filled.School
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

/** Field Hospital: beds in use, who is healing, and the way into the heal screen. */
@Composable
private fun HospitalSection(empire: PlayerEmpire, nowEpochMs: Long, onOpen: () -> Unit, onRevive: () -> Unit = {}) {
    val F = com.example.data.Fortifications
    val n = F.woundedTotal(empire)
    val healing = F.isHealing(empire, nowEpochMs)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Beds: ${formatCompact(n + F.healingTotal(empire))} / ${formatCompact(F.beds(empire))}",
            style = MaterialTheme.typography.titleSmall, color = ParchmentIvory)
        if (healing) {
            Text("Healing ${formatCompact(F.healingTotal(empire))} troops • ${formatCountdown(empire.healEndsAtMs - nowEpochMs)} left",
                style = MaterialTheme.typography.bodyMedium, color = ArcaneEmerald)
        }
        if (n == 0L && !healing) {
            Text("No wounded. Troops lost in battle come here instead of dying, while beds are free.",
                style = MaterialTheme.typography.bodySmall, color = WeatheredAsh)
        } else if (n > 0L) {
            TroopType.entries.forEach { t ->
                val c = empire.wounded[t.firestoreField] ?: 0L
                if (c > 0) Row {
                    Text(t.displayName, style = MaterialTheme.typography.bodyMedium, color = WeatheredAsh, modifier = Modifier.weight(1f))
                    Text(formatCompact(c), style = MaterialTheme.typography.bodyMedium, color = ParchmentIvory)
                }
            }
        }
        GildedButton(
            text = when {
                healing -> "Open hospital"
                n == 0L -> "No wounded to heal"
                else -> "Heal wounded"
            },
            icon = Icons.Filled.LocalHospital,
            onClick = onOpen,
            enabled = n > 0 || healing,
            modifier = Modifier.fillMaxWidth()
        )
        // part 59: the Royal Sanctuary keeps half of the overflow dead from castle defences for 7 days
        val sanct = com.example.data.City.sanctuaryCount(empire, nowEpochMs)
        if (sanct > 0) {
            Text("Royal Sanctuary: ${formatCompact(sanct)} troops • ${formatCountdown(empire.sanctuaryUntilMs - nowEpochMs)} left. " +
                "Once a day, after 3 daily quests, revive up to ${formatCompact(com.example.data.City.reviveCount(empire, nowEpochMs))} for 30 Food + 30 Wood each.",
                style = MaterialTheme.typography.bodySmall, color = WeatheredAsh)
            OutlinedButton(onClick = onRevive, border = BorderStroke(1.dp, CrownGold), modifier = Modifier.fillMaxWidth().testTag("revive_sanctuary")) {
                Text("Revive from the Sanctuary", color = CrownGold)
            }
        }
    }
}

/** Castle Wall: defence, trap room, and building each kind of trap. */
@Composable
private fun WallSection(empire: PlayerEmpire, nowEpochMs: Long, onBuild: (com.example.data.TrapType, Long) -> Unit, onFinish: () -> Unit, onRepair: () -> Unit,
                        onRepairWall: () -> Unit = {}) {
    val F = com.example.data.Fortifications
    val total = F.trapsTotal(empire)
    val cap = F.trapCapacity(empire)
    val building = empire.trapKey.isNotBlank()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val C = com.example.data.City
        val hpNow = C.wallNow(empire, nowEpochMs)
        Text("Wall HP: ${formatCompact(hpNow)} / ${formatCompact(C.wallMax(empire))}",
            style = MaterialTheme.typography.titleSmall, color = if (hpNow < C.wallMax(empire)) EmberCrimson else ParchmentIvory)
        if (C.burning(empire, nowEpochMs)) {
            Text("🔥 The city is burning: -100 wall HP a minute for ${formatCountdown(empire.fireUntilMs - nowEpochMs)}. At 0 the castle is driven " +
                "to the Outer Borderlands.", style = MaterialTheme.typography.bodySmall, color = EmberCrimson)
        } else if (hpNow < C.wallMax(empire)) {
            val wait = C.repairIn(empire, nowEpochMs)
            OutlinedButton(onClick = onRepairWall, enabled = wait == 0L, border = BorderStroke(1.dp, CrownGold),
                modifier = Modifier.fillMaxWidth().testTag("repair_wall")) {
                Text(if (wait == 0L) "Repair 2,500 wall HP (free)" else "Next free repair in ${formatCountdown(wait)}", color = CrownGold)
            }
        }
        Text("Traps: ${formatCompact(total)} / ${formatCompact(cap)}. In a castle defence every trap " +
            "fires in rounds 1-5, 30% harder against the troops it counters. Only enemy siege destroys traps; broken ones can be repaired here.",
            style = MaterialTheme.typography.bodySmall, color = WeatheredAsh)
        if (building) {
            val t = com.example.data.TrapType.fromRaw(empire.trapKey)
            val left = (empire.trapEndsAtMs - nowEpochMs).coerceAtLeast(0L)
            val glasses = maxOf((left + 1_799_999L) / 1_800_000L, 1L)
            Surface(color = Color(0x332E66A8), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${t?.icon ?: "🔧"}  ${if (t == null) "Repairing" else "Building"} ${formatCompact(empire.trapQty)} ${t?.title ?: "traps"} • ${formatCountdown(left)}",
                        style = MaterialTheme.typography.bodyMedium, color = ParchmentIvory, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = onFinish, enabled = left > 0 && com.example.data.Speedups.any(empire)) { Text("Speed Up ⏱") }
                }
            }
        }
        val broken = F.brokenTotal(empire)
        if (broken > 0) {
            val (rc, rs) = F.repairQuote(empire)
            Surface(color = Color(0x33B03A30), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("🔧 ${formatCompact(broken)} broken traps: " + empire.brokenTraps.entries.filter { it.value > 0 }
                        .joinToString(", ") { (k, n) -> "${formatCompact(n)} ${com.example.data.TrapType.fromRaw(k)?.title ?: k}" },
                        style = MaterialTheme.typography.bodyMedium, color = ParchmentIvory)
                    Text("Repair: ${formatCompact(rc.food)} F ${formatCompact(rc.timber)} W ${formatCompact(rc.stone)} S ${formatCompact(rc.gold)} G • ${formatCountdown(rs * 1000L)}" +
                        " (${Math.round(F.repairMult(empire) * 100)}% of build cost, half the time)",
                        style = MaterialTheme.typography.labelSmall, color = WeatheredAsh)
                    OutlinedButton(onClick = onRepair, enabled = !building && rc.canAfford(empire), modifier = Modifier.fillMaxWidth()) { Text("Repair all") }
                }
            }
        }
        com.example.data.TrapType.entries.forEach { t ->
            val locked = empire.wallLevel < t.unlockWall || empire.siegeLevel < t.unlockWorkshop
            val have = F.traps(empire, t)
            val max = if (building) 0L else F.maxTraps(empire, t)
            Surface(color = Color(0x22000000), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val tArt = trapArt(t)
                        if (tArt != 0) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(tArt), t.title,
                            alpha = if (locked) 0.45f else 1f, modifier = Modifier.size(44.dp))
                        else Text(t.icon, modifier = Modifier.width(28.dp))
                        Spacer(Modifier.width(6.dp))
                        Column(Modifier.weight(1f)) {
                            Text("T${t.tier} ${t.title}", style = MaterialTheme.typography.bodyMedium, color = if (locked) WeatheredAsh else ParchmentIvory)
                            Text(if (locked) "Unlocks at Wall Lv ${t.unlockWall} and Workshop Lv ${t.unlockWorkshop}"
                                else "ATK ${t.atk} • HP ${t.hp} • power ${t.power} • extra vs ${t.counters}",
                                style = MaterialTheme.typography.labelSmall, color = WeatheredAsh)
                        }
                        Text(formatCompact(have), style = MaterialTheme.typography.titleSmall, color = ParchmentIvory)
                    }
                    if (!locked) {
                        val cost = listOfNotNull(
                            t.food.takeIf { it > 0 }?.let { "$it F" }, t.timber.takeIf { it > 0 }?.let { "$it W" },
                            t.stone.takeIf { it > 0 }?.let { "$it S" }, t.gold.takeIf { it > 0 }?.let { "$it G" }
                        ).joinToString(" ")
                        val cut = Math.round((1 - F.trapPriceMult(empire)) * 100)
                        Text("Each: $cost • ${t.secs}s" + if (cut > 0) " (−$cut% cost from research)" else "", style = MaterialTheme.typography.labelSmall, color = WeatheredAsh)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(10L, 50L).forEach { q ->
                                OutlinedButton(onClick = { onBuild(t, q) }, enabled = max >= q, modifier = Modifier.weight(1f)) { Text("+$q") }
                            }
                            OutlinedButton(onClick = { onBuild(t, max) }, enabled = max > 0, modifier = Modifier.weight(1f)) {
                                Text("Max ${formatCompact(max)} • ${formatCountdown(F.trapSeconds(empire, t, maxOf(max, 1L)) * 1000L)}")
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The Forge (part 55): opens the Armory; the Forge's level cuts forging gold (-2% a level, to -50%). */
@Composable
private fun ForgeSection(empire: PlayerEmpire, armory: ArmoryActions) {
    val G = com.example.data.Gear
    var armoryOpen by remember { mutableStateOf(false) }
    if (armoryOpen) ArmoryScreen(empire, armory, onDismiss = { armoryOpen = false })
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GildedButton(text = "Open the Armory", onClick = { armoryOpen = true }, modifier = Modifier.fillMaxWidth().testTag("open_armory"))
        Text("Gear power ${formatCompact(G.power(empire))} • forging gold -${empire.forgeLevel.coerceIn(1L, 25L)}%",
            style = MaterialTheme.typography.titleSmall, color = ParchmentIvory)
        com.example.data.GearSlot.entries.forEach { slot ->
            val r = G.rarity(empire, slot)
            Row(verticalAlignment = Alignment.CenterVertically) {
                GearArt(slot, r, 34.dp)
                Spacer(Modifier.width(8.dp))
                Text(slot.title, style = MaterialTheme.typography.bodyMedium, color = ParchmentIvory, modifier = Modifier.weight(1f))
                Text(r.title, style = MaterialTheme.typography.labelMedium, color = Color(r.color))
            }
        }
        Text("Materials: " + (1..5).joinToString(" • ") { "${com.example.data.GearRarity.of(it).title.take(4)} ${G.materials(empire, it)}" },
            style = MaterialTheme.typography.labelSmall, color = WeatheredAsh)
    }
}

/** Storehouse (from Iron Crown): how much of each resource raiders can't take. */
@Composable
private fun StorehouseSection(empire: PlayerEmpire) {
    val f = com.example.data.Fortifications
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Safe from raids (each resource has its own vault)", style = MaterialTheme.typography.titleSmall, color = ParchmentIvory)
        listOf(Triple("Food", empire.food, ResourceType.FOOD), Triple("Wood", empire.timber, ResourceType.TIMBER),
            Triple("Stone", empire.stone, ResourceType.STONE), Triple("Gold", empire.gold, ResourceType.GOLD)).forEach { (name, have, res) ->
            val safe = f.vaultSafe(empire, res)
            val exposed = (have - safe).coerceAtLeast(0L)
            Row {
                Text("$name (safe ${formatCompact(safe)})", style = MaterialTheme.typography.bodyMedium, color = WeatheredAsh, modifier = Modifier.weight(1f))
                Text(if (exposed == 0L) "All safe" else "${formatCompact(exposed)} at risk",
                    style = MaterialTheme.typography.bodyMedium, color = if (exposed == 0L) ArcaneEmerald else EmberCrimson)
            }
        }
        Text("A raid takes up to 15% of what's at risk (25% for a rally). Spend or upgrade to keep more safe.",
            style = MaterialTheme.typography.bodySmall, color = WeatheredAsh)
    }
}
