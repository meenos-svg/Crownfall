package com.example.data

/** A troop class in battle (part 52: Infantry, Cavalry, Ranged, Mage, Siege; pikemen fight as infantry). */
typealias TroopClass = TroopType

/**
 * The 5-class counter matrix (part 53), the same as cf_counter_bonus: damage x1.25 when the attacker
 * counters the target, x0.85 when the target counters the attacker, x1.0 otherwise.
 * Siege also hits walls and traps x1.25. Research and skills change damage on top of this
 * (Shock Charge, Armor Piercing, Spell Shatter, per-class attack...), not the matrix itself.
 */
object Counters {
    const val ADVANTAGE = 1.25
    const val NEUTRAL = 1.0
    const val DISADVANTAGE = 0.85

    private fun cls(t: TroopClass) = if (t == TroopType.PIKEMEN) TroopType.INFANTRY else t

    fun getCounterMultiplier(attacker: TroopClass, defender: TroopClass): Double = when (cls(attacker)) {
        TroopType.INFANTRY -> when (cls(defender)) { TroopType.CAVALRY -> ADVANTAGE; TroopType.ARCHERS -> DISADVANTAGE; else -> NEUTRAL }
        TroopType.CAVALRY -> when (cls(defender)) { TroopType.INFANTRY -> DISADVANTAGE; TroopType.ARCHERS, TroopType.MAGES -> ADVANTAGE; else -> NEUTRAL }
        TroopType.ARCHERS -> when (cls(defender)) { TroopType.INFANTRY -> ADVANTAGE; TroopType.CAVALRY -> DISADVANTAGE; else -> NEUTRAL }
        TroopType.MAGES -> when (cls(defender)) { TroopType.INFANTRY, TroopType.ARCHERS -> ADVANTAGE; else -> NEUTRAL }
        TroopType.SIEGE -> when (cls(defender)) { TroopType.CAVALRY -> DISADVANTAGE; TroopType.SIEGE -> ADVANTAGE; else -> NEUTRAL }
        TroopType.PIKEMEN -> NEUTRAL
    }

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
