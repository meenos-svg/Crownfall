package com.example.data

/** One Peace Shield you can buy. Shields stack on top of each other, up to [Shield.MAX_HOURS]. */
data class ShieldOption(val hours: Int, val gems: Long, val label: String)

/** Stackable Peace Shields (activate_shield; Gems since part 61). */
object Shield {
    const val MAX_HOURS = 30 * 24L

    val OPTIONS = listOf(
        ShieldOption(8, gems = 500, label = "8 hours"),
        ShieldOption(24, gems = 1_200, label = "24 hours"),
        ShieldOption(72, gems = 3_000, label = "3 days")
    )

    /** "4d 16h" for long shields, otherwise the usual 7:45:10 countdown. */
    fun format(ms: Long): String {
        val h = ms.coerceAtLeast(0L) / 3_600_000L
        return if (h >= 24) "${h / 24}d ${h % 24}h" else formatCountdown(ms)
    }

    fun remainingMs(e: PlayerEmpire, nowMs: Long): Long = (e.shieldUntilEpochMs - nowMs).coerceAtLeast(0L)

    /** When the shield would end if you bought [o] now: on top of what's left. */
    fun endAfter(e: PlayerEmpire, o: ShieldOption, nowMs: Long): Long = maxOf(e.shieldUntilEpochMs, nowMs) + o.hours * 3_600_000L

    /** Why [o] can't be bought right now, or null if it can. */
    fun blocker(e: PlayerEmpire, o: ShieldOption, nowMs: Long): String? = when {
        endAfter(e, o, nowMs) - nowMs > MAX_HOURS * 3_600_000L -> "Shields stack up to 30 days"
        e.frenzyUntilMs > nowMs -> "War Frenzy: wait ${formatCountdown(e.frenzyUntilMs - nowMs)}"
        BlackSoil.contains(e.coordX * SERVER_MAP_SCALE.toDouble(), e.coordY * SERVER_MAP_SCALE.toDouble()) -> "No shields on the Black Soil"
        e.gems < o.gems -> "Need ${formatCompact(o.gems)} Gems"
        else -> null
    }
}
