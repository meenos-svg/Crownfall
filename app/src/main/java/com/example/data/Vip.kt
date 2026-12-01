package com.example.data

import java.time.LocalDate
import java.time.ZoneOffset

/** One VIP bonus row. Values mirror cf_vip_table in supabase/39_vip.sql (index = VIP level 1..10). */
enum class VipPerk(val title: String, val icon: String, val tint: Long, val values: IntArray, val unit: String) {
    YIELD("Resource Yield", "🌾", 0xFFB8641E, intArrayOf(5, 6, 7, 8, 10, 12, 15, 18, 22, 30), "%"),
    BUILD("Free Build Finish", "⌛", 0xFFB07A1E, intArrayOf(5, 8, 10, 12, 15, 20, 30, 45, 60, 90), " min"),
    TRAIN("Training Speed", "🏹", 0xFF8A3A2A, intArrayOf(0, 0, 5, 5, 8, 10, 12, 15, 18, 20), "%"),
    MARCH("March Speed", "🥾", 0xFFB02A2A, intArrayOf(0, 0, 0, 0, 5, 6, 7, 8, 10, 15), "%"),
    BEDS("Hospital Beds", "⛺", 0xFF8A2A2A, intArrayOf(0, 5, 10, 10, 15, 20, 20, 25, 30, 40), "%"),
    HEAL("Healing Cost", "💚", 0xFF1E8A3A, intArrayOf(0, 5, 5, 10, 10, 15, 15, 20, 20, 25), "%"),
    ATTACK("Troop Attack", "🗡", 0xFFC0501E, intArrayOf(0, 0, 0, 0, 0, 0, 0, 5, 10, 15), "%"),
    DEFENSE("Troop Defense", "🛡", 0xFF6A3AB0, intArrayOf(0, 0, 0, 0, 0, 0, 5, 8, 10, 15), "%");

    fun at(level: Int): Int = if (level < 1) 0 else values[level.coerceAtMost(10) - 1]

    /** "+12%", "-15%" (healing cost goes down), "30 min". */
    fun label(level: Int): String {
        val v = at(level)
        return when (this) {
            BUILD -> "$v$unit"
            HEAL -> "-$v$unit"
            else -> "+$v$unit"
        }
    }
}

object Vip {
    const val MAX_LEVEL = 10
    /** Points needed for VIP 1..10 (cf_vip_level). */
    val THRESHOLDS = longArrayOf(0, 500, 1500, 4000, 9000, 18000, 32000, 50000, 75000, 110000)

    const val HOURGLASS_PER_DAY = 5
    const val GOLD_PER_DAY = 400

    fun level(points: Long): Int = THRESHOLDS.count { points >= it }.coerceIn(1, MAX_LEVEL)

    /** Points for logging in on day N of a streak (cf_vip_login_points): 100, 120 … 400. */
    fun loginPoints(streak: Int): Long = minOf(100L + 20L * (maxOf(streak, 1) - 1), 400L)

    fun active(e: PlayerEmpire, nowMs: Long): Boolean = e.vipUntilMs > nowMs

    /** Bonus that's working right now (0 when VIP time has run out). */
    fun live(e: PlayerEmpire, perk: VipPerk, nowMs: Long): Int = if (active(e, nowMs)) perk.at(level(e.vipPoints)) else 0

    /** What tomorrow's login gives: the next streak day if you logged in today, else today's claim. */
    fun nextLoginPoints(e: PlayerEmpire, today: LocalDate = LocalDate.now(ZoneOffset.UTC)): Long {
        val last = runCatching { LocalDate.parse(e.vipLastLogin) }.getOrNull()
        val streakTomorrow = when (last) {
            today -> e.vipStreak.toInt() + 1
            else -> 1
        }
        return loginPoints(streakTomorrow)
    }

    /** Free-finish window: 5 minutes for everyone, plus the VIP build minutes (cf_free_finish_secs, part 56). */
    fun freeFinishMs(e: PlayerEmpire, nowMs: Long): Long = (BuildingCurves.FREE_FINISH_SECS + live(e, VipPerk.BUILD, nowMs) * 60L) * 1000L

    /** True when the current build can be finished for free right now. */
    fun canFreeFinish(e: PlayerEmpire, nowMs: Long): Boolean {
        if (e.activeBuildKey.isBlank() || e.activeBuildEndsAtMs <= nowMs) return false
        return e.activeBuildEndsAtMs - nowMs <= freeFinishMs(e, nowMs)
    }
}
