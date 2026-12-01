package com.example.data

/**
 * Several plots of one building (part 75): up to 4 Field Hospitals, 4 Drill Grounds and 4 of each resource plot.
 * Plot 1 is the building itself; plots 2-4 are keys like "FARM2", level 0 until built, same costs and times.
 * Plot 2 opens at Castle 10, plot 3 at 15, plot 4 at 20 (never before the first plot's own unlock). Same as cf_bld_unlock_castle.
 */
object Plots {
    val KINDS = listOf(BuildingType.HOSPITAL, BuildingType.DRILL, BuildingType.FARM, BuildingType.LUMBER, BuildingType.QUARRY, BuildingType.MINT)
    const val MAX = 4

    fun key(type: BuildingType, n: Int): String = if (n <= 1) type.name else "${type.name}$n"

    /** "FARM3" -> (FARM, 3); "FARM" -> (FARM, 1); anything else null. */
    fun parse(key: String): Pair<BuildingType, Int>? {
        BuildingType.fromRaw(key)?.let { return it to 1 }
        val n = key.lastOrNull()?.digitToIntOrNull() ?: return null
        val t = BuildingType.fromRaw(key.dropLast(1)) ?: return null
        return if (t in KINDS && n in 2..MAX) t to n else null
    }

    fun level(e: PlayerEmpire, type: BuildingType, n: Int): Long =
        if (n <= 1) e.buildingLevel(type) else e.plots[key(type, n)] ?: 0L

    /** Levels of plots 1..4 of [type] (just plot 1 for other buildings). */
    fun levels(e: PlayerEmpire, type: BuildingType): List<Long> =
        if (type in KINDS) (1..MAX).map { level(e, type, it) } else listOf(e.buildingLevel(type))

    /** Levels of the built extra plots (2..4). */
    fun extras(e: PlayerEmpire, type: BuildingType): List<Long> = levels(e, type).drop(1).filter { it >= 1 }

    fun atLeast(e: PlayerEmpire, type: BuildingType, min: Long): Int = levels(e, type).count { it >= min }

    fun unlockCastle(type: BuildingType, n: Int): Long =
        maxOf(BuildingCurves.unlockCastle(type), when (n) { 2 -> 10L; 3 -> 15L; 4 -> 20L; else -> 1L })

    /** "Farm 3", or the building's own name for plot 1 / other keys. */
    fun name(key: String): String = parse(key)?.let { (t, n) -> if (n > 1) "${t.displayName} $n" else t.displayName } ?: key

    /** Why plot [n] of [type] can't be built / upgraded now, or null. */
    fun blocker(e: PlayerEmpire, type: BuildingType, n: Int, nowMs: Long): String? {
        val lv = level(e, type, n)
        val k = key(type, n)
        val q1 = e.activeBuildKey.isNotBlank() && e.activeBuildEndsAtMs > nowMs
        val q2 = e.build2Key.isNotBlank() && e.build2EndsAtMs > nowMs
        val cost = GameCatalog.upgradeCost(type, lv)
        return when {
            lv >= 25 -> "Max level"
            e.keepLevel < unlockCastle(type, n) -> "Opens at Castle Lv ${unlockCastle(type, n)}"
            lv + 1 > e.keepLevel -> "Upgrade the Castle first"
            k == e.activeBuildKey && q1 || k == e.build2Key && q2 -> "Under construction"
            q1 && (q2 || !Builders.hasSecond(e, nowMs)) -> "Builders busy"
            !cost.canAfford(e) && !Bag.canUnpackFor(e, cost) -> "Not enough resources"
            else -> null
        }
    }
}
