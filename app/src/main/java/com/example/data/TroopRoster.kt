package com.example.data

/**
 * The troop roster (part 52): five classes, each with its own stats at Tier I-IV. Promoting a class
 * raises every unit you own to the new tier. Mirrors cf_troop_stats; pikemen fight as infantry.
 */
data class TroopStat(
    val type: TroopType, val tier: Int, val name: String,
    val atk: Int, val def: Int, val hp: Int, val speed: Int, val load: Int, val secs: Int,
    val food: Long, val timber: Long, val stone: Long, val gold: Long
) {
    /** The locked per-unit power table (part 62), from round(ATK x 0.35 + DEF x 0.35 + HP x 0.30 + Load x 0.15). */
    val power: Long get() = PowerSpec.troop(type, tier)
    val cost: ResourceCost get() = ResourceCost(food = food, timber = timber, stone = stone, gold = gold)
}

object TroopRoster {
    val ALL: List<TroopStat> = listOf(
        TroopStat(TroopType.INFANTRY, 1, "Militia", 14, 16, 21, 120, 14, 4, 45L, 35L, 0L, 0L),
        TroopStat(TroopType.CAVALRY, 1, "Outrider", 16, 10, 14, 220, 12, 5, 55L, 40L, 0L, 0L),
        TroopStat(TroopType.ARCHERS, 1, "Archer", 15, 8, 12, 130, 10, 5, 40L, 50L, 0L, 0L),
        TroopStat(TroopType.MAGES, 1, "Apprentice", 17, 6, 11, 125, 9, 6, 45L, 45L, 10L, 0L),
        TroopStat(TroopType.SIEGE, 1, "Catapult", 14, 12, 25, 80, 28, 7, 50L, 60L, 20L, 0L),
        TroopStat(TroopType.INFANTRY, 2, "Heavy Infantry", 27, 34, 44, 125, 18, 8, 110L, 90L, 25L, 0L),
        TroopStat(TroopType.CAVALRY, 2, "Hussar", 32, 20, 30, 235, 16, 9, 130L, 100L, 25L, 0L),
        TroopStat(TroopType.ARCHERS, 2, "Longbowman", 31, 16, 25, 135, 13, 9, 100L, 125L, 25L, 0L),
        TroopStat(TroopType.MAGES, 2, "Hexweaver", 37, 12, 22, 130, 12, 10, 110L, 115L, 25L, 0L),
        TroopStat(TroopType.SIEGE, 2, "Trebuchet", 27, 25, 52, 85, 38, 12, 120L, 145L, 55L, 0L),
        TroopStat(TroopType.INFANTRY, 3, "Heavy Infantry", 60, 76, 97, 130, 24, 15, 280L, 230L, 85L, 25L),
        TroopStat(TroopType.CAVALRY, 3, "Lancers", 71, 44, 66, 250, 22, 17, 330L, 260L, 90L, 30L),
        TroopStat(TroopType.ARCHERS, 3, "Crossbowmen", 69, 35, 55, 140, 17, 17, 250L, 320L, 90L, 28L),
        TroopStat(TroopType.MAGES, 3, "Arcanist", 81, 26, 48, 135, 15, 18, 275L, 290L, 95L, 32L),
        TroopStat(TroopType.SIEGE, 3, "Bombardiers", 59, 55, 116, 90, 52, 22, 300L, 360L, 160L, 35L),
        TroopStat(TroopType.INFANTRY, 4, "Royal Guard", 132, 172, 220, 135, 32, 28, 720L, 600L, 240L, 85L),
        TroopStat(TroopType.CAVALRY, 4, "Dread Lancers", 162, 98, 147, 265, 30, 32, 850L, 680L, 250L, 100L),
        TroopStat(TroopType.ARCHERS, 4, "Marksmen", 156, 78, 122, 145, 23, 32, 650L, 820L, 250L, 95L),
        TroopStat(TroopType.MAGES, 4, "Archmage", 183, 58, 106, 140, 20, 34, 700L, 740L, 260L, 110L),
        TroopStat(TroopType.SIEGE, 4, "Leviathan Siege", 133, 124, 264, 95, 72, 40, 780L, 940L, 440L, 115L),
    )

    /** Stats of a class at a tier (1..4). Pikemen use the infantry's. */
    fun of(type: TroopType, tier: Int): TroopStat {
        val t = if (type == TroopType.PIKEMEN) TroopType.INFANTRY else type
        return ALL.first { it.type == t && it.tier == tier.coerceIn(1, TroopTiers.MAX_TIER) }
    }

    /** This lord's stats for a class (at their tier). */
    fun of(e: PlayerEmpire, type: TroopType): TroopStat = of(type, TroopTiers.tier(e, type))

    /** March speed of an army: its slowest unit (cf_army_speed). 120 is the old pace. */
    fun armySpeed(e: PlayerEmpire, army: Army): Int =
        TroopType.entries.filter { army[it] > 0 }.minOfOrNull { of(e, it).speed } ?: 120

    /** What an army can carry: the sum of its units' load (cf_army_load). */
    fun armyLoad(e: PlayerEmpire, army: Army): Long = TroopType.entries.sumOf { army[it] * of(e, it).load }

    /** Travel time once the slowest unit is taken into account (dispatch_march, part 52). */
    fun travelMs(baseMs: Long, e: PlayerEmpire, army: Army): Long = Math.round(baseMs * 120.0 / armySpeed(e, army))
}
