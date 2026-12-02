package com.example.data

/** Troop tiers T1-T4. Each class has its own stats per tier (TroopRoster, part 52). */
object TroopTiers {
    const val MAX_TIER = 4

    private val ROMAN = arrayOf("I", "II", "III", "IV")

    fun tier(e: PlayerEmpire, t: TroopType): Int = (e.troopTiers[t.firestoreField] ?: 1L).toInt().coerceIn(1, MAX_TIER)
    /** How much stronger a tier is than T1, by power (for old power-based fights). */
    fun mult(tier: Int, t: TroopType = TroopType.INFANTRY): Double = TroopRoster.of(t, tier).power.toDouble() / TroopRoster.of(t, 1).power
    fun roman(tier: Int): String = ROMAN[tier.coerceIn(1, MAX_TIER) - 1]
    fun label(e: PlayerEmpire, t: TroopType): String = "T${tier(e, t)}"

    /**
     * How many of this type you own at each tier, T1..T4 (part 107). Falls back to "all at your current tier" for a
     * player row from before part 107.
     */
    fun stacks(e: PlayerEmpire, t: TroopType): Map<Int, Long> {
        val s = e.troopStacks[t.firestoreField]
        if (s.isNullOrEmpty()) return e.troopCount(t).takeIf { it > 0 }?.let { mapOf(tier(e, t) to it) } ?: emptyMap()
        return s.mapNotNull { (k, v) -> k.toIntOrNull()?.takeIf { it in 1..MAX_TIER && v > 0 }?.let { it to v } }.toMap().toSortedMap()
    }

    /** "T4 1,200 · T1 300", highest tier first; empty when you own none. */
    fun breakdown(e: PlayerEmpire, t: TroopType): String =
        stacks(e, t).entries.sortedByDescending { it.key }.joinToString(" · ") { (tier, n) -> "T$tier ${"%,d".format(n)}" }

    /** Building level needed for a tier (part 52): T2 at 6 (7 for ranged and siege), T3 at 13 (14 for ranged,
     *  mages and siege), T4 at 21 (22). Catapults need the Workshop at 2 even at T1. Same as cf_tier_unlock_level. */
    fun unlockLevel(tier: Int, field: String = "infantry"): Long = when {
        tier <= 1 -> if (field == "siege") 2L else 1L
        tier == 2 -> if (field in setOf("archers", "siege")) 7L else 6L
        tier == 3 -> if (field in setOf("infantry", "pikemen", "cavalry")) 13L else 14L
        else -> if (field in setOf("infantry", "pikemen", "cavalry")) 21L else 22L
    }
    fun unlockLevel(tier: Int, t: TroopType): Long = unlockLevel(tier, t.firestoreField)


    /** Unit power at this player's tier. */
    fun unitPower(e: PlayerEmpire, t: TroopType): Double = TroopRoster.of(t, tier(e, t)).power.toDouble()

    /** One-off cost to promote to the next tier: the T1 unit cost x 300 x tier². */
    fun promoteCost(t: TroopType, nextTier: Int): ResourceCost {
        val m = 300L * nextTier * nextTier
        return ResourceCost(food = t.foodCost * m, timber = t.timberCost * m, stone = t.stoneCost * m, gold = t.goldCost * m)
    }

    /** Why the next promotion can't happen now, or null. */
    fun promoteBlocker(e: PlayerEmpire, t: TroopType): String? {
        val cur = tier(e, t)
        if (t == TroopType.PIKEMEN) return "Pikemen have joined the Infantry"
        if (cur >= MAX_TIER) return "Highest tier reached"
        val next = cur + 1
        val need = unlockLevel(next, t)
        if (e.buildingLevel(t.building) < need) return "Tier $next needs ${t.building.displayName} Lv $need"
        if (!Research.tierResearched(e, t.firestoreField, next)) return "Tier $next needs its drills from the Academy"
        val c = promoteCost(t, next)
        if (e.food < c.food || e.timber < c.timber || e.stone < c.stone || e.gold < c.gold) return "Not enough resources"
        return null
    }
}
