package com.example.data

import java.time.LocalDate
import java.time.ZoneOffset

/** What a quest, chest or login day pays. */
data class DailyReward(
    val food: Long = 0, val timber: Long = 0, val stone: Long = 0, val gold: Long = 0,
    val hourglasses: Long = 0, val honor: Long = 0
) {
    fun scaled(m: Double) = copy(
        food = Math.round(food * m), timber = Math.round(timber * m),
        stone = Math.round(stone * m), gold = Math.round(gold * m)
    )

    /** Short list like "1.5K Food • 1 Hourglass". */
    fun describe(): String = buildList {
        if (food > 0) add("${formatCompact(food)} Food")
        if (timber > 0) add("${formatCompact(timber)} Timber")
        if (stone > 0) add("${formatCompact(stone)} Stone")
        if (gold > 0) add("${formatCompact(gold)} Gold")
        if (hourglasses > 0) add("$hourglasses Hourglass" + if (hourglasses > 1) "es" else "")
        if (honor > 0) add("$honor Honor")
    }.joinToString(" • ")
}

/** Today's quests. Mirrors cf_daily_quest in supabase/24_daily_quests.sql. */
enum class DailyQuest(val title: String, val hint: String, val icon: String, val target: Long, val reward: DailyReward) {
    TRAPS("Fortify the walls", "Build 20 wall traps at the Castle Wall", "🗡", 20, DailyReward(food = 1500, timber = 1500, honor = 5)),
    BUILD("Master builder", "Start 2 building upgrades", "🔨", 2, DailyReward(stone = 1500, gold = 800, honor = 5)),
    TRAIN("Swell the ranks", "Train 200 troops", "⚔", 200, DailyReward(food = 2000, timber = 1000, honor = 5)),
    RESEARCH("Pursue knowledge", "Start 1 research at the Academy", "📜", 1, DailyReward(hourglasses = 1, honor = 5)),
    MARCH("Ride out", "Send 2 marches from the Realm map", "🐎", 2, DailyReward(gold = 1000, honor = 5)),
    SCOUT("Eyes abroad", "Scout 1 enemy castle", "🔭", 1, DailyReward(gold = 600, honor = 5)),
    CHAT("Rally the banners", "Send a message in alliance chat", "💬", 1, DailyReward(food = 500, timber = 500, honor = 5));
}

object Daily {
    const val CHEST = "CHEST"
    const val CHEST_NEEDS = 5
    val chestReward = DailyReward(gold = 2000, hourglasses = 3, honor = 50)

    /** Login calendar, day 1..7. Mirrors cf_login_reward. */
    val loginRewards = listOf(
        DailyReward(food = 2000, timber = 2000),
        DailyReward(stone = 2000, gold = 1000),
        DailyReward(hourglasses = 2),
        DailyReward(food = 4000, timber = 4000, stone = 3000),
        DailyReward(gold = 3000),
        DailyReward(hourglasses = 3),
        DailyReward(gold = 5000, hourglasses = 5, honor = 100)
    )

    fun today(nowMs: Long = System.currentTimeMillis()): LocalDate =
        java.time.Instant.ofEpochMilli(nowMs).atZone(ZoneOffset.UTC).toLocalDate()

    /** Millis until the next UTC midnight, when quests reset. */
    fun msUntilReset(nowMs: Long): Long {
        val next = today(nowMs).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        return (next - nowMs).coerceAtLeast(0)
    }

    private fun isToday(e: PlayerEmpire, nowMs: Long) = e.dailyDay == today(nowMs).toString()

    fun multiplier(e: PlayerEmpire) = 1.0 + e.keepLevel / 10.0

    fun progress(e: PlayerEmpire, q: DailyQuest, nowMs: Long): Long =
        if (isToday(e, nowMs)) (e.dailyProgress[q.name] ?: 0L).coerceAtMost(q.target) else 0L

    fun claimed(e: PlayerEmpire, key: String, nowMs: Long): Boolean = isToday(e, nowMs) && key in e.dailyClaimed

    fun canClaim(e: PlayerEmpire, q: DailyQuest, nowMs: Long) = progress(e, q, nowMs) >= q.target && !claimed(e, q.name, nowMs)

    fun questsClaimed(e: PlayerEmpire, nowMs: Long): Int =
        if (isToday(e, nowMs)) e.dailyClaimed.count { it != CHEST } else 0

    fun canOpenChest(e: PlayerEmpire, nowMs: Long) = questsClaimed(e, nowMs) >= CHEST_NEEDS && !claimed(e, CHEST, nowMs)

    fun canClaimLogin(e: PlayerEmpire, nowMs: Long) = e.loginClaimedOn != today(nowMs).toString()

    /** The calendar day the next claim pays (or the day claimed today). */
    fun loginDay(e: PlayerEmpire, nowMs: Long): Int {
        val t = today(nowMs)
        return when (e.loginClaimedOn) {
            t.toString() -> e.loginStreak.toInt().coerceIn(1, 7)
            t.minusDays(1).toString() -> (e.loginStreak.toInt() % 7) + 1
            else -> 1
        }
    }

    /** Red-dot count for the Quests button. */
    fun badge(e: PlayerEmpire, nowMs: Long): Int =
        DailyQuest.entries.count { canClaim(e, it, nowMs) } +
            (if (canOpenChest(e, nowMs)) 1 else 0) + (if (canClaimLogin(e, nowMs)) 1 else 0)
}
