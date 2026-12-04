package com.example.data

/** One line of a building's bonuses: what it gives now, and what the next level adds. */
data class BuildingBonus(val label: String, val now: String, val nextGain: String?)

/** Something a building opens up at a level. */
data class BuildingUnlock(val level: Long, val text: String, val icon: String)

/** What each building actually does at each level. Numbers match the server's rules. */
object BuildingStats {
    const val MAX_LEVEL = 25L

    fun description(type: BuildingType): String = when (type) {
        BuildingType.KEEP -> "The seat of your power. No other building can rise above the Castle's level, and each Castle level needs " +
            "the City Wall one level below it (milestone levels need more). It sets how many troops one march holds and opens " +
            "March Hero slots at levels 1, 10 and 20."
        BuildingType.BARRACKS -> "Trains Infantry, the front line. Each level adds 1% infantry training speed and a bigger batch."
        BuildingType.STABLES -> "Trains Cavalry that flank archers and mages. Each level adds 1% cavalry training speed and a bigger batch."
        BuildingType.ARCHERY -> "Trains Ranged troops who rain arrows on infantry. Each level adds 1% ranged training speed and a bigger batch."
        BuildingType.SIEGE -> "Builds Siege engines (from level 2) and wall traps. Each level adds 1% siege training speed and a bigger batch."
        BuildingType.MAGE_SPIRE -> "Trains Mages, fragile spell-casters who burn infantry and ranged lines. Each level adds 1% mage training " +
            "speed and a bigger batch."
        BuildingType.ALLIANCE_HALL -> "The Hall of War sets how many troops your rallies can hold (25,000 at level 1, 400,000 at 25), before " +
            "War Standards research."
        BuildingType.EMBASSY -> "Houses your allies' reinforcements (10,000 troops at level 1, 200,000 at 25, plus Allied Garrisoning) and " +
            "sets how many alliance helps each of your timers can take: 10 at level 1, 30 at 25. Each help cuts 1% of the time left, at least 1 minute."
        BuildingType.ACADEMY -> "Scholars study new methods of farming, building and war. Each level speeds research by 1% and opens " +
            "new research tiers: Tier II at level 6, Tier III at 13 and Tier IV at 21."
        BuildingType.WATCHTOWER -> "Lookouts watch the roads and your scouts slip into other lords' castles. The higher the tower, " +
            "the more a scout report reveals: resources, army size, troops by type, buildings, research and what they're working on. " +
            "A lord with a taller tower than yours hides some of it."
        BuildingType.HOSPITAL -> "Surgeons carry your fallen off the field. Troops lost in battle come back wounded instead of dying, " +
            "as long as there are free beds (1,500 at level 1, 45,000 at 25). Heal them for a little Food and Gold."
        BuildingType.WALL -> "The great wall and its gate: wall HP (2,000 at level 1, 500,000 at 25) and room for traps (500 to 45,000). " +
            "While the wall stands your defenders take less damage and the traps fire each round; enemy siege batters it down."
        BuildingType.FORGE -> "Master smiths forge your lord's six pieces of gear, from Common to Sovereign. Each level takes 1% off " +
            "the forging gold (25% at level 25)."
        BuildingType.STOREHOUSE -> "Locked vaults beneath the castle. Raiders can't touch the first part of each resource you hold: " +
            "50,000 Food & Wood at level 1, 2.5M at 25 (Stone 40% of that, Gold 10%). Vault research protects more."
        BuildingType.DRILL -> "Drill sergeants push recruits through in bigger groups: every training hall's batch grows by a quarter of " +
            "this level's batch size."
        BuildingType.FARM -> "Grows Food every hour and holds up to 10 hours of it. At level 25 your army's upkeep drops 2% (each Farm counts; up to 4 Farms)."
        BuildingType.LUMBER -> "Cuts Wood every hour and holds up to 10 hours of it. At level 25: +1.5% Ranged & Siege DEF."
        BuildingType.QUARRY -> "Cuts Stone at 0.45x a Farm's rate. Works from Castle level 5. At level 25: +1.5% Infantry & trap HP."
        BuildingType.MINT -> "Mines Gold at 0.12x a Farm's rate. Works from Castle level 12. At level 25: +1.5% Cavalry & Mage ATK."
        BuildingType.SANCTUM -> "The war council of your Lord. Each level cuts every Lord skill's cooldown by 0.4% (10% at level 25). " +
            "Cast skills, open the talent trees and read the Skill Book from here. Opens at Castle level 6."
    }

    /** Power this building is worth at a level (cf_bld_power, part 56). */
    fun power(type: BuildingType, level: Long): Long = BuildingCurves.power(type, level)

    private val HALLS = setOf(BuildingType.BARRACKS, BuildingType.STABLES, BuildingType.ARCHERY, BuildingType.SIEGE, BuildingType.MAGE_SPIRE)
    private val PLOTS = setOf(BuildingType.FARM, BuildingType.LUMBER, BuildingType.QUARRY, BuildingType.MINT)

    private fun hourly(type: BuildingType, level: Long): Long =
        GameCatalog.resourceTypeFor(type)?.let { GameCatalog.yieldBase(it, level) } ?: 0L

    /** Column names for the level table (Power is always added last). */
    fun columns(type: BuildingType): List<String> = when (type) {
        BuildingType.KEEP -> listOf("March Capacity", "Hero Slots", "Max Building Level")
        in HALLS -> listOf("Training Speed", "Troops per Batch")
        BuildingType.DRILL -> listOf("Batch Bonus (every hall)")
        BuildingType.ACADEMY -> listOf("Research Speed")
        BuildingType.WATCHTOWER -> listOf("Intel Level")
        BuildingType.HOSPITAL -> listOf("Beds")
        BuildingType.FORGE -> listOf("Forging Gold Discount")
        BuildingType.STOREHOUSE -> listOf("Safe Food & Wood", "Safe Stone", "Safe Gold")
        BuildingType.WALL -> listOf("Wall HP", "Trap Capacity")
        in PLOTS -> listOf("Per Hour", "Holds (10 h)")
        BuildingType.ALLIANCE_HALL -> listOf("Rally Capacity")
        BuildingType.EMBASSY -> listOf("Reinforcements", "Alliance Helps")
        else -> emptyList()
    }

    /** The raw numbers for each column at a level. */
    fun values(type: BuildingType, level: Long): List<Long> = when (type) {
        BuildingType.KEEP -> listOf(BuildingCurves.marchBase(level), BuildingCurves.heroSlots(level), level)
        in HALLS -> listOf(level, BuildingCurves.batchCap(level))
        BuildingType.DRILL -> listOf(GameCatalog.drillBonus(level))
        BuildingType.ACADEMY -> listOf(level)
        BuildingType.WATCHTOWER -> listOf(level)
        BuildingType.HOSPITAL -> listOf(Fortifications.beds(level))
        BuildingType.FORGE -> listOf(level.coerceIn(0L, 25L))
        BuildingType.STOREHOUSE -> listOf(BuildingCurves.vault(level, ResourceType.FOOD), BuildingCurves.vault(level, ResourceType.STONE),
            BuildingCurves.vault(level, ResourceType.GOLD))
        BuildingType.WALL -> listOf(Fortifications.wallHp(level), Fortifications.trapCapacity(level))
        in PLOTS -> listOf(hourly(type, level), hourly(type, level) * 10L)
        BuildingType.ALLIANCE_HALL -> listOf(BuildingCurves.rallyBase(level))
        BuildingType.EMBASSY -> listOf(BuildingCurves.reinforceBase(level), BuildingCurves.maxHelps(level))
        else -> emptyList()
    }

    private fun isPct(type: BuildingType, column: Int) =
        (type in HALLS && column == 0) || type == BuildingType.ACADEMY || type == BuildingType.FORGE

    fun format(type: BuildingType, column: Int, v: Long): String = when {
        type == BuildingType.FORGE -> "-$v%"
        isPct(type, column) -> "+$v%"
        else -> "%,d".format(v)
    }

    private fun formatGain(type: BuildingType, column: Int, v: Long): String =
        if (isPct(type, column)) format(type, column, v) else "+" + "%,d".format(v)

    /** Bonuses at the current level, each with what the next level adds. */
    fun bonuses(type: BuildingType, level: Long): List<BuildingBonus> {
        val cols = columns(type)
        val now = values(type, level)
        val next = if (level < MAX_LEVEL) values(type, level + 1) else null
        val list = cols.mapIndexed { i, name ->
            val gain = next?.let { it[i] - now[i] }?.takeIf { it > 0 }
            BuildingBonus(name, format(type, i, now[i]), gain?.let { formatGain(type, i, it) })
        }.toMutableList()
        nextUnlock(type, level)?.let { u -> list += BuildingBonus("Next unlock", "Lv ${u.level}: ${u.text}", null) }
        val p = power(type, level)
        list += BuildingBonus("Power", "%,d".format(p), if (level < MAX_LEVEL) "+" + "%,d".format(power(type, level + 1) - p) else null)
        return list
    }

    /** Everything this building opens up, level by level (troops, tiers, traps, gear, scout intel, research). */
    fun unlocks(type: BuildingType): List<BuildingUnlock> {
        val out = mutableListOf<BuildingUnlock>()
        TroopType.entries.filter { it.building == type && it != TroopType.PIKEMEN }.forEach { t ->
            out += BuildingUnlock(if (t.unlockBuilding == type) t.unlockLevel else 1L, "Train ${TroopRoster.of(t, 1).name} (${t.displayName})", "⚔")
            for (tier in 2..TroopTiers.MAX_TIER) {
                val at = maxOf(TroopTiers.unlockLevel(tier, t), if (t.unlockBuilding == type) t.unlockLevel else 1L)
                out += BuildingUnlock(at, "Tier ${TroopTiers.roman(tier)} ${TroopRoster.of(t, tier).name} (with Academy drills)", "⭐")
            }
        }
        when (type) {
            BuildingType.ACADEMY -> ResearchTier.entries.forEach { tier ->
                val n = ResearchType.entries.count { !it.isLegacy && it.tier == tier }
                out += BuildingUnlock(tier.reqAcademy, "${tier.label} ($n studies)", "📚")
            }
            BuildingType.WATCHTOWER -> Scouting.TIERS.forEach { out += BuildingUnlock(it.level, "Scouts see: ${it.label}", "👁") }
            BuildingType.WALL -> TrapType.entries.forEach { out += BuildingUnlock(it.unlockWall, it.title, it.icon) }
            BuildingType.FORGE -> Unit   // gear grades unlock with the Lord's level (part 55), the Forge cuts the gold
            BuildingType.KEEP -> {
                out += BuildingUnlock(5L, "Quarry starts producing", "🪨")
                out += BuildingUnlock(10L, "2nd March Hero slot", "🦸")
                out += BuildingUnlock(12L, "Gold Mine starts producing", "🪙")
                out += BuildingUnlock(20L, "3rd March Hero slot", "🦸")
            }
            BuildingType.FARM -> out += BuildingUnlock(25L, "-2% army upkeep", "🌾")
            BuildingType.LUMBER -> out += BuildingUnlock(25L, "+1.5% Ranged & Siege DEF", "🛡")
            BuildingType.QUARRY -> out += BuildingUnlock(25L, "+1.5% Infantry & trap HP", "❤")
            BuildingType.MINT -> out += BuildingUnlock(25L, "+1.5% Cavalry & Mage ATK", "⚔")
            else -> Unit
        }
        return out.filter { it.level in 1L..MAX_LEVEL }.sortedBy { it.level }
    }

    /** What reaching exactly this level unlocks, joined for the level table ("" when nothing new). */
    fun unlocksAt(type: BuildingType, level: Long): String =
        unlocks(type).filter { it.level == level }.joinToString(", ") { it.text }

    fun nextUnlock(type: BuildingType, level: Long): BuildingUnlock? = unlocks(type).firstOrNull { it.level > level }

    /** Picture used for the building at its current look (stage 1..4 like the citadel map). */
    fun spriteAsset(type: BuildingType, level: Long): String {
        val stage = when {
            level >= 15 -> 4
            level >= 10 -> 3
            level >= 5 -> 2
            else -> 1
        }
        val name = when (type) {
            BuildingType.KEEP -> "castle"
            BuildingType.ALLIANCE_HALL -> "hall"
            BuildingType.BARRACKS -> "barracks"
            BuildingType.ARCHERY -> "archery"
            BuildingType.SIEGE -> "siege"
            BuildingType.STABLES -> "stables"
            BuildingType.FARM -> "farm"
            BuildingType.LUMBER -> "lumber"
            BuildingType.QUARRY -> "quarry"
            BuildingType.DRILL -> "drill"
            BuildingType.ACADEMY -> "academy"
            BuildingType.WATCHTOWER -> return "file:///android_asset/citadel/painted/watchtower.webp"
            BuildingType.WALL -> return "file:///android_asset/citadel/painted/wall.webp"
            BuildingType.HOSPITAL -> "hospital"
            BuildingType.FORGE -> "forge"
            BuildingType.STOREHOUSE -> "storehouse"
            BuildingType.MINT -> "mint"
            BuildingType.EMBASSY -> "embassy"
            BuildingType.MAGE_SPIRE -> "spire"
            BuildingType.SANCTUM -> "sanctum"
        }
        return "file:///android_asset/citadel/painted/${name}_$stage.webp"
    }
}
