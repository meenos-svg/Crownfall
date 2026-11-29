package com.example.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName

/** Weekly event kinds (from Iron Crown). Mirrors supabase/30_events.sql. */
enum class EventKind(val title: String, val icon: String, val howToScore: String, val milestones: List<Long>) {
    TRAIN("Call to Arms", "⚔", "1 point for every troop you start training.", listOf(500, 2000, 6000)),
    BUILD("Master Builders", "🔨", "100 points per building upgrade, 150 per research started.", listOf(1000, 3000, 8000)),
    BLOOD("Blood and Glory", "🩸", "2 points per enemy troop you defeat, attacking or defending, and 200 per Campaign win.", listOf(1000, 5000, 15000)),
    HARVEST("Harvest Festival", "🌾", "1 point for every 100 resources you collect.", listOf(1000, 5000, 15000));

    companion object {
        fun fromRaw(raw: String?) = entries.firstOrNull { it.name == raw } ?: TRAIN
        /** Chest n (1..3): hourglasses, gold, honor. */
        /** Leaderboard prizes, paid once the week ends (cf_event_prize). */
        fun prize(rank: Int) = when (rank) {
            1 -> DailyReward(gold = 50000, hourglasses = 20, honor = 500)
            2 -> DailyReward(gold = 35000, hourglasses = 15, honor = 350)
            3 -> DailyReward(gold = 25000, hourglasses = 10, honor = 250)
            else -> DailyReward(gold = 10000, hourglasses = 5, honor = 100)
        }
        val chestRewards = listOf(DailyReward(gold = 2000, hourglasses = 2), DailyReward(gold = 6000, hourglasses = 4),
            DailyReward(gold = 15000, hourglasses = 8, honor = 200))
    }
}

@Serializable
data class EventEntry(val name: String = "", val points: Long = 0, val me: Boolean = false)

@Serializable
data class EventStatus(
    @SerialName("event_id") val eventId: String = "",
    val kind: String = "TRAIN",
    @SerialName("ends_at") val endsAt: String? = null,
    val points: Long = 0,
    val claimed: Int = 0,
    val rank: Long? = null,
    val top: List<EventEntry> = emptyList(),
    /** Last week's results: whether prizes were paid, the podium, and where you finished (1..10). */
    @SerialName("last_paid") val lastPaid: Boolean = false,
    @SerialName("last_top") val lastTop: List<EventEntry> = emptyList(),
    @SerialName("last_rank") val lastRank: Int? = null
) {
    val eventKind: EventKind get() = EventKind.fromRaw(kind)
    val endsAtMs: Long get() = endsAt.toEpochMs()
    /** The next chest (1..3) and whether it can be opened, or null when all are open. */
    fun nextChest(): Int? = (claimed + 1).takeIf { it <= 3 }
    fun canClaim(): Boolean = nextChest()?.let { points >= eventKind.milestones[it - 1] } == true
}
