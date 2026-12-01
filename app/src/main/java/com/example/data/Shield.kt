package com.example.data

/** One Peace Shield you can buy. Shields stack on top of each other, up to [Shield.MAX_HOURS]. */
data class ShieldOption(val hours: Int, val gold: Long, val hourglasses: Long, val label: String)

/** Stackable Peace Shields (supabase part 48, activate_shield). */
object Shield {
    const val MAX_HOURS = 30 * 24L

    val OPTIONS = listOf(
        ShieldOption(8, gold = 10_000, hourglasses = 0, label = "8 hours"),
        ShieldOption(24, gold = 25_000, hourglasses = 0, label = "24 hours"),
        ShieldOption(72, gold = 0, hourglasses = 3, label = "3 days")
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
        e.gold < o.gold -> "Need ${formatCompact(o.gold)} Gold"
        e.speedups < o.hourglasses -> "Need ${o.hourglasses} hourglasses"
        else -> null
    }
}
