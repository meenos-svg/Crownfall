package com.example.data

/** Troop tiers T1-T5 (from Iron Crown). Mirrors supabase/26_troop_tiers.sql. */
object TroopTiers {
    const val MAX_TIER = 5

    private val MULT = doubleArrayOf(1.00, 1.25, 1.55, 1.90, 2.30)
    private val ROMAN = arrayOf("I", "II", "III", "IV", "V")

    fun tier(e: PlayerEmpire, t: TroopType): Int = (e.troopTiers[t.firestoreField] ?: 1L).toInt().coerceIn(1, MAX_TIER)
    fun mult(tier: Int): Double = MULT[tier.coerceIn(1, MAX_TIER) - 1]
    fun roman(tier: Int): String = ROMAN[tier.coerceIn(1, MAX_TIER) - 1]
    fun label(e: PlayerEmpire, t: TroopType): String = "T${tier(e, t)}"

    /** Building level needed for a tier: T2 at 5, T3 at 10, T4 at 21 (22 for ranged, siege and mages), T5 at 25.
     *  Same as cf_tier_unlock_level (part 50). */
    fun unlockLevel(tier: Int, field: String = "infantry"): Long = when {
        tier <= 1 -> 1L
        tier == 2 -> 5L
        tier == 3 -> 10L
        tier == 4 -> if (field in setOf("archers", "mages", "siege")) 22L else 21L
        else -> 25L
    }
    fun unlockLevel(tier: Int, t: TroopType): Long = unlockLevel(tier, t.firestoreField)

    /** Training cost multiplier: +40% per tier above T1. */
    fun costMult(tier: Int): Double = 1.0 + 0.4 * (tier - 1)

    /** Unit power at this player's tier. */
    fun unitPower(e: PlayerEmpire, t: TroopType): Double = t.power * mult(tier(e, t))

    /** One-off cost to promote to the next tier: base unit cost x 300 x tier². */
    fun promoteCost(t: TroopType, nextTier: Int): ResourceCost {
        val m = 300L * nextTier * nextTier
        return ResourceCost(food = t.foodCost * m, timber = t.timberCost * m, stone = t.stoneCost * m, gold = t.goldCost * m)
    }

    /** Why the next promotion can't happen now, or null. */
    fun promoteBlocker(e: PlayerEmpire, t: TroopType): String? {
        val cur = tier(e, t)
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
