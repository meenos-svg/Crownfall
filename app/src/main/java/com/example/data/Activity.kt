package com.example.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Daily Activity tasks (part 68, cf_act_task). */
enum class ActivityTask(val title: String, val icon: String, val target: Long, val pts: Int, val alt: String? = null) {
    LOGIN("Log in", "🌅", 1, 10),
    COLLECT("Collect city plots 5 times", "🌾", 5, 10),
    BUILD("Upgrade a building or use a build speed-up", "🔨", 1, 10),
    RESEARCH("Start research or use a research speed-up", "📜", 1, 10),
    TRAIN("Train 200 troops", "⚔", 200, 15, "or build 100 traps"),
    GATHER("Gather 100,000 resources on the map", "⛏", 100_000, 15),
    MONSTER("Defeat 3 monsters", "🐺", 3, 15),
    RALLY_BOSS("Join or win a rally boss", "🐉", 1, 15),
    DONATE("Donate 5 times to alliance tech", "🏅", 5, 10),
    HELP("Send 10 alliance helps", "🤝", 10, 10),
    ARENA("Fight 3 Hero Arena matches", "🏟", 3, 15),
    FORGE("Fuse a forge material", "⚒", 1, 10, "or claim the Expedition idle chest");

    companion object { const val POOL = 145 }
}

data class ActivityChest(val pts: Int, val gems: Int, val vip: Int, val speedups: String, val drop: String, val crates: String)

object Activity {
    val CHESTS = listOf(
        ActivityChest(20, 30, 25, "2 × 5m", "1 Common forge material", "15K Food & Wood"),
        ActivityChest(40, 50, 50, "3 × 5m", "2 Rare hero shards", "25K Food & Wood, 10K Stone"),
        ActivityChest(60, 80, 75, "2 × 15m", "2 Epic hero shards, 10 stamina", "40K Food & Wood, 18K Stone"),
        ActivityChest(80, 120, 100, "3 × 15m", "1 Rare forge material, 25 medals", "60K Food & Wood, 28K Stone, 6K Gold"),
        ActivityChest(100, 220, 150, "1 × 60m", "1 Gold Key, 1 Legendary hero shard", "100K Food & Wood, 45K Stone, 12K Gold")
    )

    /** Crate multiplier by Castle bracket: 1-6 x1, 7-12 x3, 13-19 x8, 20-25 x18. */
    fun bracket(keep: Long) = when { keep >= 20 -> 18; keep >= 13 -> 8; keep >= 7 -> 3; else -> 1 }

    private fun today(nowMs: Long) = Daily.today(nowMs).toString()
    fun points(e: PlayerEmpire, nowMs: Long) = if (e.activityDay == today(nowMs)) e.activityPts else 0
    fun claimed(e: PlayerEmpire, nowMs: Long): List<Int> = if (e.activityDay == today(nowMs)) e.activityClaimed else emptyList()
    fun readyChests(e: PlayerEmpire, nowMs: Long) = CHESTS.count { it.pts <= points(e, nowMs) && it.pts !in claimed(e, nowMs) }
}

data class ActivityState(val pts: Int = 0, val claimed: List<Int> = emptyList(), val progress: Map<ActivityTask, Pair<Double, Boolean>> = emptyMap(),
                         val traps: Double = 0.0) {
    companion object {
        private fun JsonObject.d(k: String) = (this[k] as? JsonPrimitive)?.content?.toDoubleOrNull()
        fun parse(o: JsonObject) = ActivityState(
            o.d("pts")?.toInt() ?: 0,
            (o["claimed"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content?.toIntOrNull() },
            (o["tasks"] as? JsonArray).orEmpty().mapNotNull { el ->
                val t = el as? JsonObject ?: return@mapNotNull null
                val k = ActivityTask.entries.firstOrNull { it.name == (t["key"] as? JsonPrimitive)?.content } ?: return@mapNotNull null
                k to ((t.d("progress") ?: 0.0) to ((t["done"] as? JsonPrimitive)?.content == "true"))
            }.toMap(),
            (o["tasks"] as? JsonArray).orEmpty().firstNotNullOfOrNull { (it as? JsonObject)?.d("traps") } ?: 0.0
        )
    }
}
