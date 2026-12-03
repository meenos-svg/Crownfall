package com.example.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Daily quest tasks (part 123, cf_act_task): a card each, worth 10-30 points. `art` is a drawable name, `icon` the fallback. */
enum class ActivityTask(val title: String, val hint: String, val art: String, val icon: String, val target: Long, val pts: Int) {
    LOGIN("Daily Log-in", "Log in today", "activity_login", "🌅", 1, 20),
    COLLECT("Collect Resources", "Collect from your city plots 5 times", "activity_collect", "🌾", 5, 10),
    BUILD("Building Upgrade", "Start an upgrade, or speed one up", "quest_build", "🔨", 1, 30),
    RESEARCH("Technology Research", "Start research, or speed it up", "quest_research", "📜", 1, 30),
    TRAIN_INF("Infantry Training", "Train 100 infantry or pikemen", "troop_infantry_2", "⚔", 100, 20),
    TRAIN_RNG("Archer Training", "Train 100 archers or mages", "troop_archers_2", "🏹", 100, 20),
    TRAIN_CAV("Cavalry Training", "Train 100 cavalry", "troop_cavalry_2", "🐎", 100, 20),
    TRAIN_SIEGE("Siege Training", "Train 50 siege engines", "troop_siege_2", "🪨", 50, 20),
    TRAPS("Trap Building", "Build 100 traps", "quest_traps", "🪤", 100, 15),
    HEAL("Heal the Wounded", "Heal 50 wounded troops", "item_heal_speedup", "🩹", 50, 30),
    GATHER("Resource Gathering", "Gather 100K resources on the map", "activity_gather", "⛏", 100_000, 15),
    MONSTER("Kill Monsters", "Defeat 5 monsters", "activity_monster", "🐺", 5, 30),
    RALLY_BOSS("Join a Rally", "Join or lead a rally on a boss", "activity_rally_boss", "📯", 1, 20),
    WYRM("Wyrm's Challenge", "Strike the Ancient Wyrm", "", "🐉", 1, 10),
    DONATE("Alliance Donation", "Donate 10 times to alliance tech", "activity_donate", "🏅", 10, 20),
    HELP("Alliance Help", "Send 10 alliance helps", "activity_help", "🤝", 10, 10),
    ARENA("Hero Arena", "Fight 3 Hero Arena matches", "activity_arena", "🏟", 3, 20),
    SUMMON("Hero Summons", "Summon in the Tavern", "tavern_gold", "🎴", 1, 25),
    FORGE("Forge or Expedition", "Fuse a forge material, or claim the Expedition chest", "activity_forge", "⚒", 1, 10),
    SCOUT("Scout", "Scout another lord", "quest_scout", "🔭", 1, 10),
    SPEEDUP("Use Speed-ups", "Use 60 minutes of speed-ups", "item_speedup", "⏩", 60, 15),
    GEMS("Gem Consumption", "Spend 100 gems", "", "💎", 100, 15);

    companion object { val POOL = entries.sumOf { it.pts } }
}

/** A chest and what's in it. Crate lines grow with the Castle bracket (shown as ×m). */
data class ActivityChest(val key: Int, val name: String, val rewards: List<String>, val crates: List<String> = emptyList())

object Activity {
    const val DAY_MAX = 300
    const val WEEK_STEP = 600

    val CHESTS = listOf(
        ActivityChest(20, "20-point chest", listOf("💎 20 Gems", "♛ 25 VIP points", "⏩ 2 × 5-min speed-up"), listOf("10K Food", "10K Wood")),
        ActivityChest(60, "60-point chest", listOf("💎 40 Gems", "♛ 50 VIP points", "⏩ 4 × 5-min speed-up", "2 Rare hero shards"),
            listOf("20K Food", "20K Wood", "8K Stone")),
        ActivityChest(120, "120-point chest", listOf("💎 60 Gems", "♛ 75 VIP points", "⏩ 2 × 15-min speed-up", "2 Common forge materials", "10 Stamina"),
            listOf("30K Food", "30K Wood", "12K Stone")),
        ActivityChest(170, "170-point chest", listOf("💎 80 Gems", "♛ 100 VIP points", "⏩ 3 × 15-min speed-up", "2 Epic hero shards"),
            listOf("40K Food", "40K Wood", "18K Stone", "4K Gold")),
        ActivityChest(220, "220-point chest", listOf("💎 100 Gems", "♛ 125 VIP points", "⏩ 1 × 60-min speed-up", "1 Rare forge material", "25 Hero medals"),
            listOf("60K Food", "60K Wood", "25K Stone", "6K Gold")),
        ActivityChest(300, "300-point chest", listOf("💎 200 Gems", "♛ 150 VIP points", "🗝 1 Gold Key", "⏩ 2 × 60-min speed-up", "1 Legendary hero shard"),
            listOf("100K Food", "100K Wood", "45K Stone", "12K Gold"))
    )

    /** Bronze, Silver and Gold: active VIP 1+ only. */
    val EXQUISITE = listOf(
        ActivityChest(100, "Bronze Chest", listOf("💎 50 Gems", "⏩ 3 × 15-min speed-up", "1 Rare forge material"), listOf("30K Food", "30K Wood")),
        ActivityChest(200, "Silver Chest", listOf("💎 100 Gems", "⏩ 2 × 60-min speed-up", "3 Epic hero shards"), listOf("50K Food", "50K Wood", "20K Stone")),
        ActivityChest(300, "Gold Chest", listOf("💎 200 Gems", "🗝 1 Gold Key", "⏩ 3 × 60-min speed-up", "1 Epic forge material", "1 Legendary hero shard"))
    )

    /** The weekly chest, levels 1-3 at 600 / 1200 / 1800 points. */
    val WEEKLY = listOf(
        ActivityChest(1, "Weekly chest Lv. 1", listOf("💎 300 Gems", "🗝 1 Gold Key", "⏩ 4 × 60-min speed-up", "2 Rare forge materials")),
        ActivityChest(2, "Weekly chest Lv. 2", listOf("💎 500 Gems", "🗝 2 Gold Keys", "⏩ 6 × 60-min speed-up", "1 Epic forge material", "2 Legendary hero shards")),
        ActivityChest(3, "Weekly chest Lv. 3", listOf("💎 800 Gems", "🗝 3 Gold Keys", "⏩ 10 × 60-min speed-up", "1 Legendary forge material", "3 Legendary hero shards"))
    )

    /** Crate multiplier by Castle bracket: 1-6 x1, 7-12 x3, 13-19 x8, 20-25 x18. */
    fun bracket(keep: Long) = when { keep >= 20 -> 18; keep >= 13 -> 8; keep >= 7 -> 3; else -> 1 }

    private fun today(nowMs: Long) = Daily.today(nowMs).toString()
    fun points(e: PlayerEmpire, nowMs: Long) = if (e.activityDay == today(nowMs)) e.activityPts else 0
    fun claimed(e: PlayerEmpire, nowMs: Long): List<Int> = if (e.activityDay == today(nowMs)) e.activityClaimed else emptyList()
    fun readyChests(e: PlayerEmpire, nowMs: Long) = CHESTS.count { it.key <= points(e, nowMs) && it.key !in claimed(e, nowMs) }

    /** Millis until the weekly reset (Monday 00:00 UTC). */
    fun msUntilWeekReset(nowMs: Long): Long {
        val d = Daily.today(nowMs)
        val next = d.plusDays((8 - d.dayOfWeek.value).toLong()).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        return (next - nowMs).coerceAtLeast(0)
    }
}

data class ActivityState(
    val pts: Int = 0,
    val claimed: List<Int> = emptyList(),
    val progress: Map<ActivityTask, Pair<Double, Boolean>> = emptyMap(),
    val exquisite: List<Int> = emptyList(),
    val weekPts: Int = 0,
    val weekClaimed: List<Int> = emptyList(),
    val vip: Boolean = false,
    val vipLevel: Int = 0,
    val bracket: Int = 1
) {
    /** Weekly chest levels reached (0-3). */
    val weekLevel: Int get() = (weekPts / Activity.WEEK_STEP).coerceIn(0, Activity.WEEKLY.size)

    companion object {
        private fun JsonObject.d(k: String) = (this[k] as? JsonPrimitive)?.content?.toDoubleOrNull()
        private fun JsonObject.ints(k: String) = (this[k] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content?.toIntOrNull() }
        fun parse(o: JsonObject) = ActivityState(
            pts = o.d("pts")?.toInt() ?: 0,
            claimed = o.ints("claimed"),
            progress = (o["tasks"] as? JsonArray).orEmpty().mapNotNull { el ->
                val t = el as? JsonObject ?: return@mapNotNull null
                val k = ActivityTask.entries.firstOrNull { it.name == (t["key"] as? JsonPrimitive)?.content } ?: return@mapNotNull null
                k to ((t.d("progress") ?: 0.0) to ((t["done"] as? JsonPrimitive)?.content == "true"))
            }.toMap(),
            exquisite = o.ints("ex"),
            weekPts = o.d("wpts")?.toInt() ?: 0,
            weekClaimed = o.ints("wclaimed"),
            vip = (o["vip"] as? JsonPrimitive)?.content == "true",
            vipLevel = o.d("vip_level")?.toInt() ?: 0,
            bracket = o.d("bracket")?.toInt() ?: 1
        )
    }
}
