package com.example.data

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToLong

enum class ResourceType(val displayName: String, val shortLabel: String) {
    FOOD("Food", "FOOD"),
    TIMBER("Timber", "TIMBER"),
    STONE("Stone", "STONE"),
    GOLD("Gold", "GOLD");

    companion object {
        fun fromRaw(raw: String): ResourceType =
            entries.firstOrNull { it.name == raw } ?: FOOD
    }
}

enum class BuildingCategory(val label: String) {
    CORE_MILITARY("Core & Military"),
    ECONOMY("Economy & Tribute")
}

enum class BuildingType(
    val firestoreField: String,
    val displayName: String,
    val subtitle: String,
    val category: BuildingCategory,
    val baseFood: Long,
    val baseTimber: Long,
    val baseStone: Long,
    val baseGold: Long,
    val baseDurationSec: Long
) {
    KEEP(
        "keepLevel", "Castle", "Heart of your dominion. No building can pass its level; sets march size and hero slots.",
        BuildingCategory.CORE_MILITARY, 320, 320, 280, 150, 20
    ),
    BARRACKS(
        "barracksLevel", "Barracks", "Trains Infantry. +1% infantry training speed per level, bigger batches.",
        BuildingCategory.CORE_MILITARY, 240, 220, 180, 90, 15
    ),
    STABLES(
        "stablesLevel", "Stables", "Trains Cavalry. +1% cavalry training speed per level, bigger batches.",
        BuildingCategory.CORE_MILITARY, 260, 240, 160, 110, 16
    ),
    ARCHERY(
        "archeryLevel", "Archery Range", "Trains Ranged troops. +1% ranged training speed per level, bigger batches.",
        BuildingCategory.CORE_MILITARY, 220, 260, 160, 100, 15
    ),
    SIEGE(
        "siegeLevel", "Siege Workshop", "Builds Siege engines (from Lv 2) and traps. +1% siege training speed per level.",
        BuildingCategory.CORE_MILITARY, 240, 300, 260, 160, 22
    ),
    ALLIANCE_HALL(
        "allianceHallLevel", "Hall of War", "Sets how many troops your rallies can hold.",
        BuildingCategory.CORE_MILITARY, 200, 240, 220, 140, 18
    ),
    ACADEMY(
        "academyLevel", "Academy", "Research tiers open with its level; +1% research speed per level.",
        BuildingCategory.CORE_MILITARY, 240, 260, 240, 180, 18
    ),
    WATCHTOWER(
        "watchtowerLevel", "Watchtower", "Sends scouts to spy on other castles. Higher levels reveal more and guard against enemy scouts.",
        BuildingCategory.CORE_MILITARY, 200, 260, 280, 120, 16
    ),
    HOSPITAL(
        "hospitalLevel", "Field Hospital", "Troops lost in battle are carried here wounded instead of dying, up to its beds. Heal them to fight again.",
        BuildingCategory.CORE_MILITARY, 260, 240, 200, 100, 15
    ),
    WALL(
        "wallLevel", "City Wall", "Wall HP and trap capacity. Every Castle level needs the Wall one level below it.",
        BuildingCategory.CORE_MILITARY, 200, 300, 340, 120, 20
    ),
    FORGE(
        "forgeLevel", "Blacksmith Forge", "Smiths forge your lord's six pieces of gear. -1% forging gold per level.",
        BuildingCategory.CORE_MILITARY, 180, 280, 300, 160, 18
    ),
    STOREHOUSE(
        "storehouseLevel", "Storehouse", "Locked vaults that hide part of each resource from raiders.",
        BuildingCategory.CORE_MILITARY, 220, 300, 260, 80, 15
    ),
    DRILL(
        "drillLevel", "Drill Grounds", "Drills recruits in bigger batches: adds a quarter of its level's batch size to every hall.",
        BuildingCategory.CORE_MILITARY, 260, 240, 200, 120, 16
    ),
    EMBASSY(
        "embassyLevel", "Embassy", "Room for allied reinforcements, and how many alliance helps each timer can take.",
        BuildingCategory.CORE_MILITARY, 220, 240, 200, 120, 16
    ),
    MAGE_SPIRE(
        "mageSpireLevel", "Mage Spire", "Trains Mages. +1% mage training speed per level, bigger batches.",
        BuildingCategory.CORE_MILITARY, 240, 260, 240, 180, 18
    ),
    SANCTUM(   // part 135
        "sanctumLevel", "Command Sanctum", "Cuts Lord skill cooldowns: -0.4% per level (-10% at 25). Opens at Castle 6.",
        BuildingCategory.CORE_MILITARY, 240, 260, 240, 180, 18
    ),
    FARM(
        "farmLevel", "Farm", "Grows Food every hour (holds 10 hours of output).",
        BuildingCategory.ECONOMY, 120, 180, 120, 40, 12
    ),
    LUMBER(
        "lumberLevel", "Sawmill", "Cuts Wood every hour (holds 10 hours of output).",
        BuildingCategory.ECONOMY, 160, 120, 140, 40, 12
    ),
    QUARRY(
        "quarryLevel", "Quarry", "Cuts Stone (0.45x a Farm). Opens at Castle Lv 5.",
        BuildingCategory.ECONOMY, 180, 180, 120, 60, 14
    ),
    MINT(
        "mintLevel", "Gold Mine", "Mines Gold (0.12x a Farm). Opens at Castle Lv 12.",
        BuildingCategory.ECONOMY, 200, 200, 180, 80, 16
    );

    companion object {
        fun fromRaw(raw: String): BuildingType? =
            entries.firstOrNull { it.name == raw }
    }
}

enum class TroopType(
    val firestoreField: String,
    val displayName: String,
    val counters: String,
    val building: BuildingType,
    val power: Long,
    val foodCost: Long,
    val timberCost: Long,
    val stoneCost: Long,
    val goldCost: Long,
    val trainSecPerUnit: Long,
    /** Building (and level) needed before this unit can be trained; null = available from the start. */
    val unlockBuilding: BuildingType? = null,
    val unlockLevel: Long = 1L
) {
    // Costs, time and power below are Tier I; each tier's own numbers are in TroopRoster (part 52).
    // The counters text matches the battle engine (cf_bq_counter, part 108): ×damage dealt / taken.
    INFANTRY(
        "infantry", "Infantry", "Row 1 front line • strong vs Cavalry ×1.25 • weak to Mages ×1.35",
        BuildingType.BARRACKS, 17L, 45L, 35L, 0L, 0L, 4L
    ),
    CAVALRY(
        "cavalry", "Cavalry", "Row 2 • flank charge R1-3: +10%, ¼ of each hit strikes their mages or ranged • strong vs Mages & Ranged ×1.3 • weak to Ranged ×1.44 & Infantry ×1.25",
        BuildingType.STABLES, 15L, 55L, 40L, 0L, 0L, 5L
    ),
    ARCHERS(
        "archers", "Ranged", "Row 4 • hits the front stack • strong vs Cavalry & Mages ×1.44 • weak to Cavalry ×1.3 & Siege ×1.2",
        BuildingType.ARCHERY, 13L, 40L, 50L, 0L, 0L, 5L
    ),
    SIEGE(
        "siege", "Siege", "Row 5 • fires odd rounds, double strength • breaks walls • traps first ×1.5, then the back row • strong vs Mages, Ranged & Siege ×1.2 • weak to Siege ×1.2",
        BuildingType.SIEGE, 18L, 50L, 60L, 20L, 0L, 7L,
        unlockBuilding = BuildingType.SIEGE, unlockLevel = 2L
    ),
    /** Retired in part 52: pikemen joined the Infantry. Kept so old reports still read. */
    PIKEMEN(
        "pikemen", "Pikemen", "Joined the Infantry",
        BuildingType.BARRACKS, 17L, 45L, 35L, 0L, 0L, 4L,
        unlockBuilding = BuildingType.BARRACKS, unlockLevel = 99L
    ),
    MAGES(
        "mages", "Mages", "Row 3 • ignores 40% of DEF • cleaves 20% onto the stack behind • strong vs Infantry ×1.35 • weak to Ranged ×1.44, Cavalry ×1.3 & Siege ×1.2",
        BuildingType.MAGE_SPIRE, 13L, 45L, 45L, 10L, 0L, 6L
    );

    fun isUnlocked(empire: PlayerEmpire): Boolean =
        unlockBuilding == null || empire.buildingLevel(unlockBuilding) >= unlockLevel

    val unlockText: String
        get() = unlockBuilding?.let { "Unlocks at ${it.displayName} Lv $unlockLevel" } ?: ""


    companion object {
        fun fromRaw(raw: String): TroopType? =
            entries.firstOrNull { it.name == raw }
    }
}


data class ResourceCost(
    val food: Long = 0L,
    val timber: Long = 0L,
    val stone: Long = 0L,
    val gold: Long = 0L
) {
    fun canAfford(empire: PlayerEmpire): Boolean =
        empire.food >= food && empire.timber >= timber && empire.stone >= stone && empire.gold >= gold
}

data class WorldNpcNode(
    val id: String,
    val name: String,
    val targetType: String, // "BASTION" or "RESOURCE"
    val level: Int,
    val coordX: Long,
    val coordY: Long,
    val garrisonPower: Long,
    val resourceType: ResourceType? = null,
    val rewardFood: Long = 0L,
    val rewardTimber: Long = 0L,
    val rewardStone: Long = 0L,
    val rewardGold: Long = 0L
)

data class CombatOutcome(
    val victory: Boolean,
    val effectiveAttackerPower: Long,
    val defenderPower: Long,
    val troopsLost: Long,
    val lootFood: Long,
    val lootTimber: Long,
    val lootStone: Long,
    val lootGold: Long,
    val honorGained: Long
)

object GameCatalog {
    /** Cost of upgrading from [currentLevel] to the next level (part 56 level tables). */
    fun upgradeCost(type: BuildingType, currentLevel: Long): ResourceCost = BuildingCurves.cost(type, currentLevel + 1)

    /** Next level's base timer / (1 + construction speed %), like start_building_upgrade (part 56). */
    fun upgradeDurationMs(type: BuildingType, currentLevel: Long, masonryPct: Long = 0L): Long {
        val sec = maxOf(kotlin.math.ceil(BuildingCurves.baseSecs(type, currentLevel + 1) / (1.0 + maxOf(masonryPct, 0L) / 100.0) - 1e-9).toLong(), 1L)
        return sec * 1000L
    }

    /** Why this building can't go up a level right now (null = it can, resources aside). */
    fun upgradeBlocker(empire: PlayerEmpire, type: BuildingType): String? {
        val level = empire.buildingLevel(type)
        return when {
            level >= 25L -> "Max level"
            empire.keepLevel < BuildingCurves.unlockCastle(type) -> "Opens at Castle Lv ${BuildingCurves.unlockCastle(type)}"
            type != BuildingType.KEEP && level + 1 > empire.keepLevel -> "Upgrade your Castle first (Lv ${empire.keepLevel})"
            type == BuildingType.KEEP -> BuildingCurves.castleMissing(empire, level + 1).takeIf { it.isNotEmpty() }
                ?.joinToString(", ", prefix = "Needs ") { (b, n) -> "${b.displayName} Lv $n" }
            else -> null
        }
    }

    /** The buildings (and levels) standing in the way of upgrading [type], for the Go buttons on the upgrade page. */
    fun upgradeNeeds(empire: PlayerEmpire, type: BuildingType): List<Pair<BuildingType, Long>> {
        val level = empire.buildingLevel(type)
        val unlock = BuildingCurves.unlockCastle(type).toLong()
        return when {
            level >= 25L -> emptyList()
            empire.keepLevel < unlock -> listOf(BuildingType.KEEP to unlock)
            type != BuildingType.KEEP && level + 1 > empire.keepLevel -> listOf(BuildingType.KEEP to level + 1)
            type == BuildingType.KEEP -> BuildingCurves.castleMissing(empire, level + 1)
            else -> emptyList()
        }
    }

    /** Matches start_troop_training (part 52): each tier has its own unit cost. */
    fun trainingCost(type: TroopType, qty: Long, tier: Int = 1): ResourceCost {
        val s = TroopRoster.of(type, tier)
        return ResourceCost(food = s.food * qty, timber = s.timber * qty, stone = s.stone * qty, gold = s.gold * qty)
    }

    /** Matches start_troop_training (part 56): units x the tier's train time / (1 + hall level % + training speed %). */
    fun trainingDurationMs(type: TroopType, qty: Long, buildingLevel: Long, drillPct: Long = 0L, tier: Int = 1): Long {
        val speed = 1.0 + (buildingLevel + maxOf(drillPct, 0L)) / 100.0
        val rawSec = maxOf(kotlin.math.ceil(qty * TroopRoster.of(type, tier).secs / speed - 1e-9).toLong(), 1L)
        return rawSec * 1000L
    }

    /** Real per-hour production of one plot before bonuses (cf_yield_base, part 56). */
    fun yieldBase(resource: ResourceType, level: Long): Long = BuildingCurves.plotOutput(resource, level)

    /** The Quarry works from Castle Lv 5, the Gold Mine from Castle Lv 12. */
    fun plotWorks(empire: PlayerEmpire, resource: ResourceType): Boolean =
        empire.keepLevel >= BuildingCurves.unlockCastle(economyBuildingFor(resource))

    fun hourlyRates(empire: PlayerEmpire, alliance: Alliance?): ResourceCost {
        val y = 1.0   // the retired alliance techs no longer count (part 117)
        fun r(t: ResearchType) = y + Research.bonusPct(empire, t) / 100.0   // research adds on top, like the server
        // every plot of the kind counts (part 75, cf_plot_yield)
        fun base(res: ResourceType, b: BuildingType, lv: Long) = yieldBase(res, lv) + Plots.extras(empire, b).sumOf { yieldBase(res, it) }
        return ResourceCost(
            food = (base(ResourceType.FOOD, BuildingType.FARM, empire.farmLevel) * r(ResearchType.FOOD_YIELD)).roundToLong(),
            timber = (base(ResourceType.TIMBER, BuildingType.LUMBER, empire.lumberLevel) * r(ResearchType.TIMBER_YIELD)).roundToLong(),
            stone = if (!plotWorks(empire, ResourceType.STONE)) 0L else (base(ResourceType.STONE, BuildingType.QUARRY, empire.quarryLevel) * r(ResearchType.STONE_YIELD)).roundToLong(),
            gold = if (!plotWorks(empire, ResourceType.GOLD)) 0L else (base(ResourceType.GOLD, BuildingType.MINT, empire.mintLevel) * r(ResearchType.GOLD_YIELD)).roundToLong()
        )
    }

    fun resourceTypeFor(building: BuildingType): ResourceType? = when (building) {
        BuildingType.FARM -> ResourceType.FOOD
        BuildingType.LUMBER -> ResourceType.TIMBER
        BuildingType.QUARRY -> ResourceType.STONE
        BuildingType.MINT -> ResourceType.GOLD
        else -> null
    }

    /** Most troops one batch holds: the hall's row plus a quarter of the Drill Grounds' row. Same as cf_batch_cap. */
    fun trainBatchCap(empire: PlayerEmpire, troop: TroopType): Long =
        BuildingCurves.batchCap(empire.buildingLevel(troop.building)) + drillBonus(empire.drillLevel) +
            Plots.extras(empire, BuildingType.DRILL).sumOf { drillBonus(it) }   // every Drill Grounds (part 75)

    /** What the Drill Grounds add to every hall's batch. */
    fun drillBonus(drillLevel: Long): Long = Math.round(BuildingCurves.batchCap(drillLevel) * 0.25)

    fun economyBuildingFor(resourceType: ResourceType): BuildingType = when (resourceType) {
        ResourceType.FOOD -> BuildingType.FARM
        ResourceType.TIMBER -> BuildingType.LUMBER
        ResourceType.STONE -> BuildingType.QUARRY
        ResourceType.GOLD -> BuildingType.MINT
    }

    /** Every unit a building trains (mages: the Mage Spire). Pikemen are retired. */
    fun troopTypesFor(building: BuildingType): List<TroopType> =
        TroopType.entries.filter { it.building == building && it != TroopType.PIKEMEN }

    fun canUpgradeBuilding(empire: PlayerEmpire, type: BuildingType): Boolean {
        if (!Builders.hasFreeQueue(empire, System.currentTimeMillis())) return false
        if (type.name == empire.activeBuildKey || type.name == empire.build2Key) return false
        if (upgradeBlocker(empire, type) != null) return false
        return upgradeCost(type, empire.buildingLevel(type)).canAfford(empire)
    }

    fun hourlyRateFor(empire: PlayerEmpire, alliance: Alliance?, resourceType: ResourceType): Long {
        val rates = hourlyRates(empire, alliance)
        return when (resourceType) {
            ResourceType.FOOD -> rates.food
            ResourceType.TIMBER -> rates.timber
            ResourceType.STONE -> rates.stone
            ResourceType.GOLD -> rates.gold
        }
    }

    fun accruedForResource(
        empire: PlayerEmpire,
        alliance: Alliance?,
        resourceType: ResourceType,
        nowEpochMs: Long,
        perResourceLastHarvestMs: Map<ResourceType, Long> = emptyMap()
    ): Long {
        val baseLastMs = if (empire.lastHarvestEpochMs <= 0L) nowEpochMs else empire.lastHarvestEpochMs
        val overrideMs = perResourceLastHarvestMs[resourceType] ?: 0L
        val effectiveLastMs = max(baseLastMs, overrideMs)
        val elapsedSec = ((nowEpochMs - effectiveLastMs).coerceAtLeast(0L) / 1000.0).coerceAtMost(36_000.0)   // plots hold 10 hours (part 56)
        val hourlyRate = hourlyRateFor(empire, alliance, resourceType)
        val mult = elapsedSec / 3600.0   // rates are real per-hour figures (part 47)
        return (hourlyRate * mult).roundToLong()
    }

    fun accruedPendingResources(
        empire: PlayerEmpire,
        alliance: Alliance?,
        nowEpochMs: Long,
        perResourceLastHarvestMs: Map<ResourceType, Long> = emptyMap()
    ): ResourceCost = ResourceCost(
        food = accruedForResource(empire, alliance, ResourceType.FOOD, nowEpochMs, perResourceLastHarvestMs),
        timber = accruedForResource(empire, alliance, ResourceType.TIMBER, nowEpochMs, perResourceLastHarvestMs),
        stone = accruedForResource(empire, alliance, ResourceType.STONE, nowEpochMs, perResourceLastHarvestMs),
        gold = accruedForResource(empire, alliance, ResourceType.GOLD, nowEpochMs, perResourceLastHarvestMs)
    )

    fun marchDurationMs(
        fromX: Long,
        fromY: Long,
        toX: Long,
        toY: Long,
        alliance: Alliance?,
        cartographyPct: Long = 0L
    ): Long {
        val dist = hypot((toX - fromX).toDouble(), (toY - fromY).toDouble())
        // part 54: distance in tiles / (speed x (1 + march speed bonus) x 0.01), at speed 120 (TroopRoster.travelMs scales to the army)
        // part 57 / 96: the map is an 1800 x 1800 tile grid, 6 tiles to one map square
        val bonus = cartographyPct / 100.0   // alliance march speed comes from the server snapshot (part 117)
        val seconds = maxOf(kotlin.math.ceil(dist * TILES_PER_SQUARE / (240.0 * (1 + bonus) * 0.01) - 1e-9).toLong(), 3L)
        return seconds * 1000L
    }

    /** 6 grid tiles to a map square (1800 tiles across 300 squares since part 96). Marches cover 2.4 tiles a second. */
    const val TILES_PER_SQUARE = 6.0

    fun techUpgradeCostXp(currentLevel: Long): Long = 200L + currentLevel * 250L

    fun resolveCombat(
        attackerPower: Long,
        siegeSent: Long,
        defenderPower: Long,
        targetType: String,
        alliance: Alliance?,
        npcNode: WorldNpcNode? = null
    ): CombatOutcome {
        val attackBonus = 1.0
        val siegeBonus = if (targetType == "BASTION" || targetType == "KINGDOM") siegeSent * 12L else 0L
        val effectiveAttacker = ((attackerPower + siegeBonus) * attackBonus).roundToLong()

        if (targetType == "RESOURCE" && npcNode != null) {
            return CombatOutcome(
                victory = true,
                effectiveAttackerPower = effectiveAttacker,
                defenderPower = 0L,
                troopsLost = 0L,
                lootFood = npcNode.rewardFood,
                lootTimber = npcNode.rewardTimber,
                lootStone = npcNode.rewardStone,
                lootGold = npcNode.rewardGold,
                honorGained = 25L
            )
        }

        val victory = effectiveAttacker >= defenderPower
        val ratio = (defenderPower.toDouble() / max(1L, effectiveAttacker).toDouble()).coerceIn(0.08, 1.4)
        val totalUnitsApprox = max(10L, attackerPower / 14L)
        val lossRate = if (victory) (ratio * 0.14).coerceIn(0.03, 0.22) else (0.28 + ratio * 0.12).coerceAtMost(0.45)
        val troopsLost = (totalUnitsApprox * lossRate).roundToLong().coerceAtLeast(1L)

        return if (victory) {
            val baseFood = npcNode?.rewardFood ?: (350L + defenderPower / 5L)
            val baseTimber = npcNode?.rewardTimber ?: (300L + defenderPower / 6L)
            val baseStone = npcNode?.rewardStone ?: (220L + defenderPower / 7L)
            val baseGold = npcNode?.rewardGold ?: (160L + defenderPower / 8L)
            CombatOutcome(
                victory = true,
                effectiveAttackerPower = effectiveAttacker,
                defenderPower = defenderPower,
                troopsLost = troopsLost,
                lootFood = baseFood,
                lootTimber = baseTimber,
                lootStone = baseStone,
                lootGold = baseGold,
                honorGained = if (targetType == "BASTION") 80L + (npcNode?.level ?: 1) * 40L else 120L
            )
        } else {
            CombatOutcome(
                victory = false,
                effectiveAttackerPower = effectiveAttacker,
                defenderPower = defenderPower,
                troopsLost = troopsLost,
                lootFood = 0L,
                lootTimber = 0L,
                lootStone = 0L,
                lootGold = 0L,
                honorGained = 15L
            )
        }
    }

    fun spawnCoordinateForUid(uid: String): Pair<Long, Long> {
        val h1 = abs(uid.hashCode())
        val h2 = abs((uid + "_crownfall").hashCode())
        val x = 14L + (h1 % 72)
        val y = 14L + (h2 % 72)
        return x to y
    }

    val worldNpcNodes: List<WorldNpcNode> = listOf(
        // 8 Shadow Bastions (PvE Raids & Alliance Rallies)
        WorldNpcNode("bastion_1", "Ashen Watchtower", "BASTION", 1, 85, 103, 850, null, 600, 500, 400, 260),
        WorldNpcNode("bastion_2", "Ironfang Outpost", "BASTION", 2, 199, 79, 1650, null, 950, 820, 680, 420),
        WorldNpcNode("bastion_3", "Crimson Redoubt", "BASTION", 3, 131, 186, 2800, null, 1450, 1250, 1050, 680),
        WorldNpcNode("bastion_4", "Dreadspire Keep", "BASTION", 4, 223, 175, 4500, null, 2100, 1850, 1600, 1050),
        WorldNpcNode("bastion_5", "Obsidian Citadel", "BASTION", 5, 139, 163, 7200, null, 3200, 2800, 2500, 1800),
        WorldNpcNode("bastion_6", "Blighted Fortress", "BASTION", 2, 67, 217, 1800, null, 1000, 900, 740, 450),
        WorldNpcNode("bastion_7", "Gilded Bastion", "BASTION", 3, 241, 247, 3100, null, 1500, 1300, 1100, 950),
        WorldNpcNode("bastion_8", "Shattered Crown Fort", "BASTION", 4, 91, 55, 5200, null, 2400, 2100, 1900, 1300),

        // 12 Rich Realm Resource Nodes (Gathering Expeditions)
        WorldNpcNode("res_food_1", "Golden Grain Vale", "RESOURCE", 2, 109, 127, 0, ResourceType.FOOD, rewardFood = 950),
        WorldNpcNode("res_food_2", "Riverbend Pastures", "RESOURCE", 3, 175, 211, 0, ResourceType.FOOD, rewardFood = 1400),
        WorldNpcNode("res_food_3", "Sunfall Orchards", "RESOURCE", 1, 61, 145, 0, ResourceType.FOOD, rewardFood = 650),
        WorldNpcNode("res_timber_1", "Darkwood Glade", "RESOURCE", 2, 187, 94, 0, ResourceType.TIMBER, rewardTimber = 950),
        WorldNpcNode("res_timber_2", "Elder Pine Ridge", "RESOURCE", 3, 79, 169, 0, ResourceType.TIMBER, rewardTimber = 1400),
        WorldNpcNode("res_timber_3", "Thornbark Thicket", "RESOURCE", 1, 229, 109, 0, ResourceType.TIMBER, rewardTimber = 650),
        WorldNpcNode("res_stone_1", "Basalt Crag Vein", "RESOURCE", 2, 145, 85, 0, ResourceType.STONE, rewardStone = 850),
        WorldNpcNode("res_stone_2", "Obsidian Quarry", "RESOURCE", 3, 205, 199, 0, ResourceType.STONE, rewardStone = 1250),
        WorldNpcNode("res_stone_3", "Granite Chasm", "RESOURCE", 1, 103, 235, 0, ResourceType.STONE, rewardStone = 600),
        WorldNpcNode("res_gold_1", "Sovereign Gold Seam", "RESOURCE", 3, 121, 142, 0, ResourceType.GOLD, rewardGold = 750),
        WorldNpcNode("res_gold_2", "Ember Vault Mine", "RESOURCE", 2, 121, 61, 0, ResourceType.GOLD, rewardGold = 520),
        WorldNpcNode("res_gold_3", "Oathsworn Aureate Pit", "RESOURCE", 4, 247, 151, 0, ResourceType.GOLD, rewardGold = 1100)
    )
}

fun formatCompact(value: Long): String = when {
    value >= 1_000_000L -> String.format("%.1fM", value / 1_000_000.0)
    value >= 10_000L -> String.format("%.1fK", value / 1_000.0)
    value >= 1_000L -> String.format("%,d", value)
    else -> value.toString()
}

fun formatCountdown(remainingMs: Long): String {
    val totalSec = (remainingMs / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) String.format("%d:%02d:%02d", h, m, s)
    else String.format("%02d:%02d", m, s)
}
