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
        "keepLevel", "Obsidian Keep", "Heart of your dominion. Unlocks higher structure tiers & garrison strength.",
        BuildingCategory.CORE_MILITARY, 320, 320, 280, 150, 20
    ),
    BARRACKS(
        "barracksLevel", "War Barracks", "Trains Oathsworn Infantry who counter Cavalry charges.",
        BuildingCategory.CORE_MILITARY, 240, 220, 180, 90, 15
    ),
    STABLES(
        "stablesLevel", "Dread Stables", "Trains Dread Lancers who devastate Archer lines.",
        BuildingCategory.CORE_MILITARY, 260, 240, 160, 110, 16
    ),
    ARCHERY(
        "archeryLevel", "Ashbow Range", "Trains Ashbowmen who rain arrows upon Infantry.",
        BuildingCategory.CORE_MILITARY, 220, 260, 160, 100, 15
    ),
    SIEGE(
        "siegeLevel", "Siege Foundry", "Forges Iron Trebuchets that shatter Keep fortifications.",
        BuildingCategory.CORE_MILITARY, 240, 300, 260, 160, 22
    ),
    ALLIANCE_HALL(
        "allianceHallLevel", "Alliance Hall", "Expands rally capacity and war council diplomacy.",
        BuildingCategory.CORE_MILITARY, 200, 240, 220, 140, 18
    ),
    ACADEMY(
        "academyLevel", "Research Academy", "Scholars research permanent boosts for your estate and armies.",
        BuildingCategory.CORE_MILITARY, 240, 260, 240, 180, 18
    ),
    WATCHTOWER(
        "watchtowerLevel", "Watchtower", "Sends scouts to spy on other castles. Higher levels reveal more in scout reports.",
        BuildingCategory.CORE_MILITARY, 200, 260, 280, 120, 16
    ),
    HOSPITAL(
        "hospitalLevel", "Field Hospital", "Troops lost in battle are carried here wounded instead of dying, up to its beds. Heal them to fight again.",
        BuildingCategory.CORE_MILITARY, 260, 240, 200, 100, 15
    ),
    WALL(
        "wallLevel", "Castle Wall", "Strengthens your defences and holds traps that strike attackers at the gate.",
        BuildingCategory.CORE_MILITARY, 200, 300, 340, 120, 20
    ),
    FORGE(
        "forgeLevel", "Forge", "Smiths forge and refine your lord's six pieces of gear, from Common up to Sovereign.",
        BuildingCategory.CORE_MILITARY, 180, 280, 300, 160, 18
    ),
    STOREHOUSE(
        "storehouseLevel", "Storehouse", "Locked vaults that hide part of each resource from raiders.",
        BuildingCategory.CORE_MILITARY, 220, 300, 260, 80, 15
    ),
    DRILL(
        "drillLevel", "Drill Grounds", "Drills recruits in bigger batches: +50 troops per training batch each level.",
        BuildingCategory.CORE_MILITARY, 260, 240, 200, 120, 16
    ),
    FARM(
        "farmLevel", "Ashen Farmstead", "Produces hourly Food rations to sustain marches and armies.",
        BuildingCategory.ECONOMY, 120, 180, 120, 40, 12
    ),
    LUMBER(
        "lumberLevel", "Timber Mill", "Harvests darkwood Timber for siegecraft and towers.",
        BuildingCategory.ECONOMY, 160, 120, 140, 40, 12
    ),
    QUARRY(
        "quarryLevel", "Basalt Quarry", "Extracts obsidian Stone for fortresses and walls.",
        BuildingCategory.ECONOMY, 180, 180, 120, 60, 14
    ),
    MINT(
        "mintLevel", "Royal Gold Mint", "Smelts Crown Gold for elite troops and alliance tech.",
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
    INFANTRY(
        "infantry", "Infantry", "Lane 1 front line • strong vs Cavalry • weak to Ranged, Mages & Cavalry flanks",
        BuildingType.BARRACKS, 17L, 45L, 35L, 0L, 0L, 4L
    ),
    CAVALRY(
        "cavalry", "Cavalry", "Lane 2 • charges rounds 1-3 • strong vs Ranged & Mages • weak to Infantry, Ranged & Siege",
        BuildingType.STABLES, 15L, 55L, 40L, 0L, 0L, 5L
    ),
    ARCHERS(
        "archers", "Ranged", "Lane 4 • strong vs Infantry • weak to Cavalry & Mages",
        BuildingType.ARCHERY, 13L, 40L, 50L, 0L, 0L, 5L
    ),
    SIEGE(
        "siege", "Siege", "Lane 4 • batters walls, traps & siege • weak to Cavalry",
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
        "mages", "Mages", "Lane 3 • strong vs Infantry & Ranged • fragile, weak to Cavalry",
        BuildingType.ACADEMY, 13L, 45L, 45L, 10L, 0L, 6L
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

enum class AllianceTechType(
    val firestoreField: String,
    val displayName: String,
    val description: String,
    val bonusPerLevelPercent: Int
) {
    MARCH_SPEED(
        "techMarchLevel", "Warhorn Logistics",
        "Reduces army march travel time across the realm by 5% per level.", 5
    ),
    RESOURCE_YIELD(
        "techYieldLevel", "Imperial Harvest",
        "Boosts Citadel passive resource production by 8% per level.", 8
    ),
    RALLY_ATTACK(
        "techAttackLevel", "Crimson Vanguard",
        "Increases Raid & Alliance Rally combat power by 6% per level.", 6
    ),
    CITADEL_DEFENSE(
        "techDefenseLevel", "Obsidian Ramparts",
        "Fortifies Citadel garrison defense power by 6% per level.", 6
    )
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
    fun upgradeCost(type: BuildingType, currentLevel: Long): ResourceCost {
        val factor = 1.0 + (currentLevel - 1) * 0.55
        return ResourceCost(
            food = (type.baseFood * factor).roundToLong(),
            timber = (type.baseTimber * factor).roundToLong(),
            stone = (type.baseStone * factor).roundToLong(),
            gold = (type.baseGold * factor).roundToLong()
        )
    }

    fun upgradeDurationMs(type: BuildingType, currentLevel: Long, masonryPct: Long = 0L): Long {
        val sec = (type.baseDurationSec * (1.0 + (currentLevel - 1) * 0.45) * (1.0 - masonryPct / 100.0)).roundToLong()
            .coerceIn(10L, 180L)
        return sec * 1000L
    }

    /** Matches start_troop_training (part 52): each tier has its own unit cost. */
    fun trainingCost(type: TroopType, qty: Long, tier: Int = 1): ResourceCost {
        val s = TroopRoster.of(type, tier)
        return ResourceCost(food = s.food * qty, timber = s.timber * qty, stone = s.stone * qty, gold = s.gold * qty)
    }

    /** Matches start_troop_training (part 52): units x the tier's train time, -4% per building level (to -55%), less research. */
    fun trainingDurationMs(type: TroopType, qty: Long, buildingLevel: Long, drillPct: Long = 0L, tier: Int = 1): Long {
        val speedFactor = (1.0 - (buildingLevel - 1) * 0.04).coerceAtLeast(0.45) * (1.0 - drillPct.coerceAtMost(90L) / 100.0)
        val rawSec = maxOf(kotlin.math.ceil(qty * TroopRoster.of(type, tier).secs * speedFactor - 1e-9).toLong(), 1L)
        return rawSec * 1000L
    }

    /** Real per-hour production of one farm or mine before bonuses (cf_yield_base, part 47). */
    fun yieldBase(resource: ResourceType, level: Long): Long = when (resource) {
        ResourceType.FOOD -> 6000L + level * 5000L
        ResourceType.TIMBER -> 5600L + level * 4800L
        ResourceType.STONE -> 4600L + level * 4200L
        ResourceType.GOLD -> 3000L + level * 3000L
    }

    fun hourlyRates(empire: PlayerEmpire, alliance: Alliance?): ResourceCost {
        val y = 1.0 + ((alliance?.techYieldLevel ?: 0L) * 0.08)
        fun r(t: ResearchType) = y + Research.bonusPct(empire, t) / 100.0   // research adds on top, like the server
        return ResourceCost(
            food = (yieldBase(ResourceType.FOOD, empire.farmLevel) * r(ResearchType.FOOD_YIELD)).roundToLong(),
            timber = (yieldBase(ResourceType.TIMBER, empire.lumberLevel) * r(ResearchType.TIMBER_YIELD)).roundToLong(),
            stone = (yieldBase(ResourceType.STONE, empire.quarryLevel) * r(ResearchType.STONE_YIELD)).roundToLong(),
            gold = (yieldBase(ResourceType.GOLD, empire.mintLevel) * r(ResearchType.GOLD_YIELD)).roundToLong()
        )
    }

    fun resourceTypeFor(building: BuildingType): ResourceType? = when (building) {
        BuildingType.FARM -> ResourceType.FOOD
        BuildingType.LUMBER -> ResourceType.TIMBER
        BuildingType.QUARRY -> ResourceType.STONE
        BuildingType.MINT -> ResourceType.GOLD
        else -> null
    }

    /** Most troops one training batch can hold; grows with the Drill Grounds. Same as cf_train_batch_cap. */
    fun trainBatchCap(empire: PlayerEmpire): Long = trainBatchCap(empire.drillLevel)

    fun trainBatchCap(drillLevel: Long): Long = 200L + 50L * drillLevel.coerceAtLeast(1L)

    fun economyBuildingFor(resourceType: ResourceType): BuildingType = when (resourceType) {
        ResourceType.FOOD -> BuildingType.FARM
        ResourceType.TIMBER -> BuildingType.LUMBER
        ResourceType.STONE -> BuildingType.QUARRY
        ResourceType.GOLD -> BuildingType.MINT
    }

    /** Every unit a building trains (the Academy trains Mages, standing in for the Mage Spire). Pikemen are retired. */
    fun troopTypesFor(building: BuildingType): List<TroopType> =
        TroopType.entries.filter { it.building == building && it != TroopType.PIKEMEN }

    fun canUpgradeBuilding(empire: PlayerEmpire, type: BuildingType): Boolean {
        if (empire.activeBuildKey.isNotBlank()) return false
        val level = empire.buildingLevel(type)
        if (level >= 25L) return false
        if (type != BuildingType.KEEP && level >= empire.keepLevel + 2L) return false
        return upgradeCost(type, level).canAfford(empire)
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
        val elapsedSec = (nowEpochMs - effectiveLastMs).coerceAtLeast(0L) / 1000.0   // no cap on time away (part 47)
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
        val bonus = ((alliance?.techMarchLevel ?: 0L) * 5L + cartographyPct) / 100.0
        val seconds = maxOf(kotlin.math.ceil(dist / (120.0 * (1 + bonus) * 0.01) - 1e-9).toLong(), 3L)
        return seconds * 1000L
    }

    fun techUpgradeCostXp(currentLevel: Long): Long = 200L + currentLevel * 250L

    fun resolveCombat(
        attackerPower: Long,
        siegeSent: Long,
        defenderPower: Long,
        targetType: String,
        alliance: Alliance?,
        npcNode: WorldNpcNode? = null
    ): CombatOutcome {
        val attackBonus = 1.0 + ((alliance?.techAttackLevel ?: 0L) * 0.06)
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
        WorldNpcNode("bastion_1", "Ashen Watchtower", "BASTION", 1, 28, 34, 850, null, 600, 500, 400, 260),
        WorldNpcNode("bastion_2", "Ironfang Outpost", "BASTION", 2, 66, 26, 1650, null, 950, 820, 680, 420),
        WorldNpcNode("bastion_3", "Crimson Redoubt", "BASTION", 3, 44, 62, 2800, null, 1450, 1250, 1050, 680),
        WorldNpcNode("bastion_4", "Dreadspire Keep", "BASTION", 4, 74, 58, 4500, null, 2100, 1850, 1600, 1050),
        WorldNpcNode("bastion_5", "Obsidian Citadel", "BASTION", 5, 46, 54, 7200, null, 3200, 2800, 2500, 1800),
        WorldNpcNode("bastion_6", "Blighted Fortress", "BASTION", 2, 22, 72, 1800, null, 1000, 900, 740, 450),
        WorldNpcNode("bastion_7", "Gilded Bastion", "BASTION", 3, 80, 82, 3100, null, 1500, 1300, 1100, 950),
        WorldNpcNode("bastion_8", "Shattered Crown Fort", "BASTION", 4, 30, 18, 5200, null, 2400, 2100, 1900, 1300),

        // 12 Rich Realm Resource Nodes (Gathering Expeditions)
        WorldNpcNode("res_food_1", "Golden Grain Vale", "RESOURCE", 2, 36, 42, 0, ResourceType.FOOD, rewardFood = 950),
        WorldNpcNode("res_food_2", "Riverbend Pastures", "RESOURCE", 3, 58, 70, 0, ResourceType.FOOD, rewardFood = 1400),
        WorldNpcNode("res_food_3", "Sunfall Orchards", "RESOURCE", 1, 20, 48, 0, ResourceType.FOOD, rewardFood = 650),
        WorldNpcNode("res_timber_1", "Darkwood Glade", "RESOURCE", 2, 62, 31, 0, ResourceType.TIMBER, rewardTimber = 950),
        WorldNpcNode("res_timber_2", "Elder Pine Ridge", "RESOURCE", 3, 26, 56, 0, ResourceType.TIMBER, rewardTimber = 1400),
        WorldNpcNode("res_timber_3", "Thornbark Thicket", "RESOURCE", 1, 76, 36, 0, ResourceType.TIMBER, rewardTimber = 650),
        WorldNpcNode("res_stone_1", "Basalt Crag Vein", "RESOURCE", 2, 48, 28, 0, ResourceType.STONE, rewardStone = 850),
        WorldNpcNode("res_stone_2", "Obsidian Quarry", "RESOURCE", 3, 68, 66, 0, ResourceType.STONE, rewardStone = 1250),
        WorldNpcNode("res_stone_3", "Granite Chasm", "RESOURCE", 1, 34, 78, 0, ResourceType.STONE, rewardStone = 600),
        WorldNpcNode("res_gold_1", "Sovereign Gold Seam", "RESOURCE", 3, 40, 47, 0, ResourceType.GOLD, rewardGold = 750),
        WorldNpcNode("res_gold_2", "Ember Vault Mine", "RESOURCE", 2, 40, 20, 0, ResourceType.GOLD, rewardGold = 520),
        WorldNpcNode("res_gold_3", "Crownfall Aureate Pit", "RESOURCE", 4, 82, 50, 0, ResourceType.GOLD, rewardGold = 1100)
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
