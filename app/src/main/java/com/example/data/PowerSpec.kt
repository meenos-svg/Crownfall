package com.example.data

/**
 * Canonical power (part 62, the power spec lock). Mirrors cf_spec_troop_power, cf_spec_trap_power and
 * cf_bld_power in supabase/62_power_lock.sql.
 */
object PowerSpec {
    /** Per unit, Tier I..IV. Pikemen count as infantry. */
    private val TROOPS = mapOf(
        TroopType.INFANTRY to longArrayOf(17, 36, 74, 163),
        TroopType.PIKEMEN to longArrayOf(17, 36, 74, 163),
        TroopType.CAVALRY to longArrayOf(15, 30, 65, 143),
        TroopType.ARCHERS to longArrayOf(13, 26, 56, 122),
        TroopType.MAGES to longArrayOf(13, 26, 56, 123),
        TroopType.SIEGE to longArrayOf(18, 35, 72, 159)
    )

    fun troop(type: TroopType, tier: Int): Long = TROOPS[type]?.get(tier.coerceIn(1, 4) - 1) ?: 0L

    /** 2 / 4 / 8 / 16 per active trap by tier. Broken traps count 0. */
    fun trap(tier: Int): Long = 1L shl tier.coerceIn(1, 4)

    /** Castle power by level 1..25; every other building is this times its weight. */
    val CASTLE = longArrayOf(200, 320, 500, 800, 1300, 2000, 3100, 4800, 7400, 11000, 16000, 23000, 32000, 44000, 60000,
        80000, 102000, 125000, 148000, 170000, 185000, 198000, 208000, 217000, 225000)

    fun weight(type: BuildingType): Double = when (type) {
        BuildingType.KEEP -> 1.0
        BuildingType.WALL, BuildingType.ACADEMY -> 0.65
        BuildingType.ALLIANCE_HALL, BuildingType.EMBASSY -> 0.45
        BuildingType.BARRACKS, BuildingType.STABLES, BuildingType.ARCHERY, BuildingType.SIEGE, BuildingType.MAGE_SPIRE -> 0.42
        BuildingType.WATCHTOWER, BuildingType.STOREHOUSE, BuildingType.FORGE, BuildingType.SANCTUM -> 0.35
        BuildingType.HOSPITAL, BuildingType.DRILL -> 0.22
        BuildingType.FARM, BuildingType.LUMBER, BuildingType.QUARRY, BuildingType.MINT -> 0.14
    }

    fun building(type: BuildingType, level: Long): Long =
        if (level < 1) 0L else Math.round(CASTLE[(level.coerceAtMost(25L) - 1).toInt()] * weight(type))
}
