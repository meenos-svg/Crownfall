package com.example.data

import java.time.LocalDate
import java.time.ZoneOffset

/** One VIP bonus row. Values mirror cf_vip_table in supabase/61_gems_vip.sql (index = VIP level 1..12, cumulative). */
enum class VipPerk(val title: String, val icon: String, val tint: Long, val values: IntArray, val unit: String) {
    BUILD("Free Build Finish", "⌛", 0xFFB07A1E, intArrayOf(5, 7, 9, 12, 15, 20, 25, 30, 40, 50, 60, 75), " min"),
    YIELD("Resource Output", "🌾", 0xFFB8641E, intArrayOf(5, 8, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10), "%"),
    GATHER("Gathering Speed", "⛏", 0xFF8A6A1E, intArrayOf(0, 5, 5, 5, 5, 10, 10, 15, 15, 15, 15, 25), "%"),
    BUILD_SPEED("Construction Speed", "🔨", 0xFF9A5A1E, intArrayOf(0, 0, 5, 5, 8, 10, 12, 15, 15, 18, 20, 25), "%"),
    RESEARCH("Research Speed", "📜", 0xFF3A6AB0, intArrayOf(0, 0, 0, 5, 8, 10, 12, 15, 15, 18, 20, 25), "%"),
    TRAIN("Training Speed", "🏹", 0xFF8A3A2A, intArrayOf(0, 0, 0, 0, 5, 5, 8, 8, 12, 12, 20, 25), "%"),
    MARCH("March Speed", "🥾", 0xFFB02A2A, intArrayOf(0, 0, 0, 0, 0, 5, 5, 5, 5, 5, 5, 5), "%"),
    HP("Troop HP", "❤", 0xFFB0304A, intArrayOf(0, 0, 0, 0, 0, 0, 5, 5, 8, 10, 12, 15), "%"),
    ATTACK("Troop Attack", "🗡", 0xFFC0501E, intArrayOf(0, 0, 0, 0, 0, 0, 0, 5, 8, 10, 12, 15), "%"),
    DEFENSE("Troop Defense", "🛡", 0xFF6A3AB0, intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 8, 10, 12, 15), "%"),
    BEDS("Hospital Capacity", "⛺", 0xFF8A2A2A, intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 15, 15, 15), "%"),
    STAMINA("Stamina Recovery", "⚡", 0xFF2A8A7A, intArrayOf(0, 0, 0, 10, 10, 10, 10, 10, 10, 10, 10, 10), "%"),
    MARCH_CAP("March Capacity", "🎖", 0xFF5A7A2A, intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 10, 10), "%"),
    HEAL("Triage (healing cost)", "💚", 0xFF1E8A3A, intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 5), "%"),
    BUILDERS("Builder Queues", "👷", 0xFFB08A1E, intArrayOf(0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1), ""),
    MARCHES("March Queues", "🚩", 0xFFB0501E, intArrayOf(0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1), "");

    fun at(level: Int): Int = if (level < 1) 0 else values[level.coerceAtMost(Vip.MAX_LEVEL) - 1]

    /** "+12%", "-5%" (healing cost goes down), "30 min", "+1". */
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
    const val MAX_LEVEL = 12
    /** Points needed for VIP 1..12 (cf_vip_level). Below 200 points you're VIP 0. */
    val THRESHOLDS = longArrayOf(200, 600, 1_500, 3_500, 7_500, 15_000, 30_000, 60_000, 110_000, 180_000, 280_000, 420_000)

    /** The headline unlock at each level (the spec's milestone perks). */
    val MILESTONES = listOf(
        "Auto-collect city plots", "Instant return gatherers (1/day)", "Monster multi-hit", "+10% stamina recovery",
        "Batch hospital quick-heal", "Permanent 2nd builder queue", "Daily Rare forge material chest", "+1 march queue (6th)",
        "Gear preset quick-swap (3 slots)", "Daily Legendary hero shard", "+10% march capacity", "Daily Sovereign Ember Chest + 5% triage"
    )

    fun level(points: Long): Int = THRESHOLDS.count { points >= it }.coerceIn(0, MAX_LEVEL)

    /** Points for logging in on day N of a streak (cf_vip_login_points): 100 on day 1 up to 300 from day 7. */
    fun loginPoints(streak: Int): Long = minOf(100L + Math.round(200.0 * (maxOf(streak, 1) - 1) / 6.0), 300L)

    /** VIP is always on (part 61); kept with [nowMs] so callers don't change. */
    @Suppress("UNUSED_PARAMETER")
    fun active(e: PlayerEmpire, nowMs: Long): Boolean = level(e.vipPoints) >= 1

    fun live(e: PlayerEmpire, perk: VipPerk, nowMs: Long): Int = perk.at(level(e.vipPoints))

    /** Points still needed for the next level, or 0 at VIP 12. */
    fun toNext(points: Long): Long = THRESHOLDS.firstOrNull { it > points }?.minus(points) ?: 0L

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

    /** The daily VIP chest (claim_vip_chest): from VIP 7, once a UTC day. */
    fun chestReady(e: PlayerEmpire, today: LocalDate = LocalDate.now(ZoneOffset.UTC)): Boolean =
        level(e.vipPoints) >= 7 && e.vipChestDay != today.toString()

    fun chestContents(level: Int): String = buildList {
        if (level >= 7) add("1 Rare forge material")
        if (level >= 10) add("1 Legendary hero shard")
        if (level >= 12) add("Sovereign Ember Chest: 1 Sovereign hero shard, 1 Legendary material, 60m speed-up")
    }.joinToString(" · ")
}

/** Construction queues: 1, plus a 2nd from VIP 6 or while a 2nd Builder Hammer runs (cf_has_builder2). */
object Builders {
    fun hasSecond(e: PlayerEmpire, nowMs: Long): Boolean = VipPerk.BUILDERS.at(Vip.level(e.vipPoints)) >= 1 || e.hammerUntilMs > nowMs

    fun busy(e: PlayerEmpire, nowMs: Long): Int =
        (if (e.activeBuildKey.isNotBlank()) 1 else 0) + (if (e.build2Key.isNotBlank()) 1 else 0)

    fun queues(e: PlayerEmpire, nowMs: Long): Int = if (hasSecond(e, nowMs)) 2 else 1

    fun hasFreeQueue(e: PlayerEmpire, nowMs: Long): Boolean =
        e.activeBuildKey.isBlank() || (hasSecond(e, nowMs) && e.build2Key.isBlank())

    fun isBuilding(e: PlayerEmpire, key: String): Boolean = key.isNotBlank() && (e.activeBuildKey == key || e.build2Key == key)
}
