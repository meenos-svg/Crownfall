package com.example.data

/** A troop class in battle (part 52: Infantry, Cavalry, Ranged, Mage, Siege; pikemen fight as infantry). */
typealias TroopClass = TroopType

/**
 * The counters (part 113: the battle engine's, cf_bq_counter / cf_counter_bonus), as damage dealt x.
 * Infantry x1.25 vs Cavalry; Cavalry x1.3 vs Mages & Ranged; Mages x1.35 vs Infantry; Ranged x1.25 vs Cavalry & Mages
 * (x1.4375 with their extra 15% focus); Siege x1.2 vs Mages, Ranged & Siege. The weak matchups: Infantry x0.8 vs Mages,
 * Cavalry x0.8 vs Infantry, Mages x0.8 vs Cavalry & Ranged, Ranged x0.85 vs Infantry, Siege x0.7 vs Infantry & Cavalry.
 * Pikemen fight as Infantry.
 */
object Counters {
    const val NEUTRAL = 1.0

    fun getCounterMultiplier(attacker: TroopClass, defender: TroopClass): Double {
        val a = cls(attacker); val d = cls(defender)
        return when (a) {
            TroopType.INFANTRY -> when (d) { TroopType.CAVALRY -> 1.25; TroopType.MAGES -> 0.80; else -> NEUTRAL }
            TroopType.CAVALRY -> when (d) { TroopType.MAGES, TroopType.ARCHERS -> 1.30; TroopType.INFANTRY -> 0.80; else -> NEUTRAL }
            TroopType.MAGES -> when (d) { TroopType.INFANTRY -> 1.35; TroopType.CAVALRY, TroopType.ARCHERS -> 0.80; else -> NEUTRAL }
            TroopType.ARCHERS -> when (d) { TroopType.CAVALRY, TroopType.MAGES -> 1.4375; TroopType.INFANTRY -> 0.85; else -> NEUTRAL }
            TroopType.SIEGE -> when (d) { TroopType.MAGES, TroopType.ARCHERS, TroopType.SIEGE -> 1.20; TroopType.INFANTRY, TroopType.CAVALRY -> 0.70; else -> NEUTRAL }
            else -> NEUTRAL
        }
    }

    private fun cls(t: TroopClass) = if (t == TroopType.PIKEMEN) TroopType.INFANTRY else t

    /** Battle row (part 108): 1 Infantry, 2 Cavalry, 3 Mages, 4 Ranged & Siege (siege stands at row 5). */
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
