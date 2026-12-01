package com.example.data

/** One line of a building's bonuses: what it gives now, and what the next level adds. */
data class BuildingBonus(val label: String, val now: String, val nextGain: String?)

/** Something a building opens up at a level. */
data class BuildingUnlock(val level: Long, val text: String, val icon: String)

/** What each building actually does at each level. Numbers match the server's rules. */
object BuildingStats {
    const val MAX_LEVEL = 25L

    fun description(type: BuildingType): String = when (type) {
        BuildingType.KEEP -> "The seat of your power. Each level gives the troops defending your castle +1% health, its level caps how high every " +
            "other building can rise, and at level 5 its mage towers begin training Emberveil Mages."
        BuildingType.BARRACKS -> "Trains Oathsworn Infantry, the backbone of any army, and from level 3 the Ironwall Pikemen who break " +
            "cavalry charges. Upgrade to train faster."
        BuildingType.STABLES -> "Trains Dread Lancers, fast cavalry that cut down archers and mages. Upgrade to train faster."
        BuildingType.ARCHERY -> "Trains Ashbowmen, who rain arrows on infantry and pikemen. Upgrade to train faster."
        BuildingType.SIEGE -> "Forges Iron Trebuchets that batter walls and wound the Red Dragon. Upgrade to build them faster."
        BuildingType.ALLIANCE_HALL -> "Where your banners meet your allies'. A grand hall adds to your power and standing in the realm."
        BuildingType.ACADEMY -> "Scholars study new methods of farming, building and war. Each level speeds research by 1% and opens " +
            "new research tiers: Tier II at level 6, Tier III at 13 and Tier IV at 21."
        BuildingType.WATCHTOWER -> "Lookouts watch the roads and your scouts slip into other lords' castles. The higher the tower, " +
            "the more a scout report reveals: resources, army size, troops by type, buildings, research and what they're working on. " +
            "A lord with a taller tower than yours hides some of it."
        BuildingType.HOSPITAL -> "Surgeons carry your fallen off the field. Most troops lost defending your castle, and half of those " +
            "lost on the attack, come back wounded instead of dying, as long as there are free beds. Heal them for a little Food and Gold."
        BuildingType.WALL -> "The great wall and its gate. Each level adds 1,500 wall HP and room for traps: spikes against cavalry, " +
            "boiling oil (Lv 4) against infantry and pikemen, and repeating crossbows (Lv 7) against archers, siege and mages. " +
            "While the wall stands your defenders take 8% less damage and the traps fire each round; enemy siege batters it down."
        BuildingType.FORGE -> "Master smiths forge your lord's gear: weapon, helm, armor, boots, ring and talisman. Each piece rises " +
            "from Common to Sovereign, adding attack to every army you send and defence to your castle. Higher rarities need a higher Forge."
        BuildingType.STOREHOUSE -> "Locked vaults beneath the castle. Raiders and rallies can't touch the first part of each resource " +
            "you hold, only what's above the safe amount. Upgrade to protect more."
        BuildingType.DRILL -> "Drill sergeants push recruits through in bigger groups. Upgrade to train more troops in one batch."
        BuildingType.FARM -> "Grows the Food that feeds your armies on the march. Upgrade to harvest more every hour."
        BuildingType.LUMBER -> "Fells darkwood Timber for buildings and siege engines. Upgrade to harvest more every hour."
        BuildingType.QUARRY -> "Cuts the Stone that raises walls and keeps. Upgrade to harvest more every hour."
        BuildingType.MINT -> "Strikes the Gold that pays for elite troops and research. Upgrade to harvest more every hour."
    }

    /** Power this building is worth at a level (same weights as the server's power formula). */
    fun power(type: BuildingType, level: Long): Long = level * when (type) {
        BuildingType.KEEP -> 450L
        BuildingType.FARM, BuildingType.LUMBER, BuildingType.QUARRY, BuildingType.MINT -> 110L
        else -> 160L
    }

    private fun trainSpeedPct(level: Long): Long = ((level - 1) * 4L).coerceIn(0L, 55L)

    private fun hourly(type: BuildingType, level: Long): Long = when (type) {
        BuildingType.FARM, BuildingType.LUMBER, BuildingType.QUARRY, BuildingType.MINT ->
            GameCatalog.yieldBase(GameCatalog.resourceTypeFor(type)!!, level)
        else -> 0L
    }

    /** Column names for the level table (Power is always added last). */
    fun columns(type: BuildingType): List<String> = when (type) {
        BuildingType.KEEP -> listOf("Defender Health", "Max Building Level")
        BuildingType.BARRACKS, BuildingType.STABLES, BuildingType.ARCHERY, BuildingType.SIEGE -> listOf("Training Speed")
        BuildingType.DRILL -> listOf("Troops per Batch")
        BuildingType.ACADEMY -> listOf("Research Speed")
        BuildingType.WATCHTOWER -> listOf("Intel Level")
        BuildingType.HOSPITAL -> listOf("Beds")
        BuildingType.FORGE -> listOf("Gear Slots Open")
        BuildingType.STOREHOUSE -> listOf("Safe per Resource")
        BuildingType.WALL -> listOf("Wall HP", "Trap Capacity")
        BuildingType.FARM, BuildingType.LUMBER, BuildingType.QUARRY, BuildingType.MINT -> listOf("Per Hour")
        BuildingType.ALLIANCE_HALL -> emptyList()
    }

    /** The raw numbers for each column at a level. */
    fun values(type: BuildingType, level: Long): List<Long> = when (type) {
        BuildingType.KEEP -> listOf(level, (level + 1L).coerceAtMost(MAX_LEVEL))
        BuildingType.BARRACKS, BuildingType.STABLES, BuildingType.ARCHERY, BuildingType.SIEGE -> listOf(trainSpeedPct(level))
        BuildingType.DRILL -> listOf(GameCatalog.trainBatchCap(level))
        BuildingType.ACADEMY -> listOf(level)
        BuildingType.WATCHTOWER -> listOf(level)
        BuildingType.HOSPITAL -> listOf(Fortifications.beds(level))
        BuildingType.FORGE -> listOf(GearSlot.entries.count { it.forgeReq <= level }.toLong())
        BuildingType.STOREHOUSE -> listOf(Fortifications.storehouseSafe(level))
        BuildingType.WALL -> listOf(Fortifications.wallHp(level), Fortifications.trapCapacity(level))
        BuildingType.FARM, BuildingType.LUMBER, BuildingType.QUARRY, BuildingType.MINT -> listOf(hourly(type, level))
        BuildingType.ALLIANCE_HALL -> emptyList()
    }

    fun format(type: BuildingType, column: Int, v: Long): String = when {
        type in setOf(BuildingType.BARRACKS, BuildingType.STABLES, BuildingType.ARCHERY, BuildingType.SIEGE) -> "+$v%"
        type == BuildingType.KEEP && column == 1 -> "$v"
        type == BuildingType.KEEP -> "+$v%"
        type == BuildingType.ACADEMY -> "+$v%"
        type == BuildingType.WATCHTOWER -> "$v"
        type == BuildingType.HOSPITAL || type == BuildingType.WALL -> "%,d".format(v)
        type == BuildingType.FORGE -> "$v / 6"
        type == BuildingType.STOREHOUSE -> "%,d".format(v)
        else -> "+" + "%,d".format(v)
    }

    /** Bonuses at the current level, each with what the next level adds. */
    fun bonuses(type: BuildingType, level: Long): List<BuildingBonus> {
        val cols = columns(type)
        val now = values(type, level)
        val next = if (level < MAX_LEVEL) values(type, level + 1) else null
        val list = cols.mapIndexed { i, name ->
            val gain = next?.let { it[i] - now[i] }?.takeIf { it > 0 }
            BuildingBonus(
                name,
                format(type, i, now[i]),
                gain?.let { if ((type == BuildingType.KEEP && i == 1) || type == BuildingType.WATCHTOWER ||
                    type == BuildingType.HOSPITAL || type == BuildingType.WALL) "+" + "%,d".format(it) else format(type, i, it) }
            )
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
            BuildingType.FORGE -> GearSlot.entries.forEach { slot ->
                (1..5).forEach { r ->
                    out += BuildingUnlock(Gear.forgeNeeded(slot, r), "${GearRarity.entries[r].title} ${slot.title}", slot.icon)
                }
            }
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
        }
        return "file:///android_asset/citadel/painted/${name}_$stage.webp"
    }
}
