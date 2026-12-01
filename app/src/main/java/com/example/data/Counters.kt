package com.example.data

/** A troop class in battle (part 52: Infantry, Cavalry, Ranged, Mage, Siege; pikemen fight as infantry). */
typealias TroopClass = TroopType

/**
 * The counter wheel (part 81), the same as cf_counter_bonus. Three groups, each beats the next:
 * Foot (Infantry, Pikemen) beat Cavalry & Siege; Cavalry & Siege beat Ranged & Mages; Ranged & Mages beat Foot.
 * Strong = x1.25 damage (Pikemen x1.35 vs Cavalry and x1.15 vs Siege; Infantry x1.35 vs Siege and x1.15 vs Cavalry),
 * weak = x0.85, even otherwise. Siege also hits walls and traps x1.25.
 */
object Counters {
    const val ADVANTAGE = 1.25
    const val NEUTRAL = 1.0
    const val DISADVANTAGE = 0.85

    private val FOOT = setOf(TroopType.INFANTRY, TroopType.PIKEMEN)
    private val MOBILE = setOf(TroopType.CAVALRY, TroopType.SIEGE)
    private val RANGED = setOf(TroopType.ARCHERS, TroopType.MAGES)

    fun getCounterMultiplier(attacker: TroopClass, defender: TroopClass): Double = when {
        attacker == TroopType.PIKEMEN && defender == TroopType.CAVALRY -> 1.35
        attacker == TroopType.PIKEMEN && defender == TroopType.SIEGE -> 1.15
        attacker == TroopType.INFANTRY && defender == TroopType.SIEGE -> 1.35
        attacker == TroopType.INFANTRY && defender == TroopType.CAVALRY -> 1.15
        attacker in MOBILE && defender in RANGED || attacker in RANGED && defender in FOOT -> ADVANTAGE
        attacker in FOOT && defender in RANGED || attacker in MOBILE && defender in FOOT || attacker in RANGED && defender in MOBILE -> DISADVANTAGE
        else -> NEUTRAL
    }

    private fun cls(t: TroopClass) = if (t == TroopType.PIKEMEN) TroopType.INFANTRY else t

    /** Battle lane (part 53): 1 Infantry, 2 Cavalry, 3 Mages, 4 Ranged & Siege. */
    fun lane(t: TroopClass): Int = when (cls(t)) {
        TroopType.INFANTRY -> 1; TroopType.CAVALRY -> 2; TroopType.MAGES -> 3; else -> 4
    }

    /** Short "strong vs / weak to" line for a class, from the matrix. */
    fun summary(t: TroopClass): String {
        val main = TroopType.entries.filter { it != TroopType.PIKEMEN }
        val strong = main.filter { getCounterMultiplier(t, it) > 1.0 }.joinToString(" & ") { it.displayName }
        val weak = main.filter { getCounterMultiplier(it, t) > 1.0 }.joinToString(" & ") { it.displayName }
        return listOfNotNull(strong.takeIf { it.isNotEmpty() }?.let { "Strong vs $it" }, weak.takeIf { it.isNotEmpty() }?.let { "weak to $it" })
            .joinToString(" • ")
    }
}
