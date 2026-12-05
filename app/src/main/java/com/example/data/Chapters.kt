package com.example.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** One chapter / 7-day task (cf_task_check, part 69). */
data class GuideTask(val key: String, val label: String, val have: Double, val need: Double, val done: Boolean, val claimed: Boolean = false,
                     /** Part 137: the chapter's Core quest (its Castle task) and what claiming this task pays. */
                     val core: Boolean = false, val reward: Map<String, Long> = emptyMap()) {
    val progress get() = if (need <= 0) 1f else (have / need).toFloat().coerceIn(0f, 1f)
}

private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.content
private fun JsonObject.d(k: String) = s(k)?.toDoubleOrNull()
private fun JsonObject.b(k: String) = s(k) == "true"
internal fun rewardOf(a: Any?): Map<String, Long> = (a as? JsonObject)?.mapNotNull { (k, v) ->
    (v as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong()?.let { k to it } }?.toMap().orEmpty()

private fun tasks(a: Any?) = (a as? JsonArray).orEmpty().mapNotNull { el ->
    val t = el as? JsonObject ?: return@mapNotNull null
    GuideTask(t.s("key").orEmpty(), t.s("label").orEmpty(), t.d("have") ?: 0.0, t.d("need") ?: 1.0, t.b("done"), t.b("claimed"),
        t.b("core"), rewardOf(t["reward"]))
}

/** Chapters 1-15 (my_chapter). Chapter 16 = all done. */
data class ChapterState(val chapter: Int = 1, val title: String = "", val reward: String = "", val tasks: List<GuideTask> = emptyList(), val ready: Boolean = false) {
    val finished get() = chapter > 15
    companion object {
        const val LAST = 15
        fun parse(o: JsonObject) = ChapterState(o.d("chapter")?.toInt() ?: 1, o.s("title").orEmpty(), o.s("reward").orEmpty(), tasks(o["tasks"]), o.b("ready"))
    }
}

data class RiseDay(val day: Int, val open: Boolean, val tasks: List<GuideTask>)
data class RiseMilestone(val at: Int, val claimed: Boolean)

/** Rise of the Citadel (my_rise): 7 days from your first day, open until day 10. 3 points a task. */
data class RiseState(val day: Int = 1, val open: Boolean = true, val closesAtMs: Long = 0, val points: Int = 0,
                     val milestones: List<RiseMilestone> = emptyList(), val days: List<RiseDay> = emptyList()) {
    companion object {
        const val PER_TASK = 3
        val THEMES = listOf("Base Foundation", "Academy & Recon", "Alliance & Rally", "Troops & Traps", "Monster Hunt & Blacksmith", "Hero Stars & Arena", "Power Milestone")
        val MILESTONE_REWARDS = mapOf(25 to "500 Gems + 3 × 15m speed-ups", 50 to "3★ Epic commander (64 Lyra Stormfeather shards)",
            75 to "Starter castle skin: +2% HP for every troop, forever", 100 to "3,000 Gems")
        fun parse(o: JsonObject) = RiseState(o.d("day")?.toInt() ?: 1, o.b("open"), o.s("closes_at").toEpochMs(), o.d("points")?.toInt() ?: 0,
            (o["milestones"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let { m -> RiseMilestone(m.d("at")?.toInt() ?: 0, m.b("claimed")) } },
            (o["days"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let { d -> RiseDay(d.d("day")?.toInt() ?: 0, d.b("open"), tasks(d["tasks"])) } })
    }
}

/** One Growth Quest track (my_growth, part 137): its next tier, or complete. */
data class GrowthQuest(
    val track: String, val cat: String, val tier: Int, val tiers: Int, val key: String = "", val label: String = "",
    val have: Double = 0.0, val need: Double = 1.0, val done: Boolean = false, val complete: Boolean = false,
    val reward: Map<String, Long> = emptyMap()
) {
    val progress get() = if (need <= 0) 1f else (have / need).toFloat().coerceIn(0f, 1f)
    companion object {
        fun parseList(a: JsonArray): List<GrowthQuest> = a.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            GrowthQuest(o.s("track").orEmpty(), o.s("cat").orEmpty(), o.d("tier")?.toInt() ?: 0, o.d("tiers")?.toInt() ?: 1, o.s("key").orEmpty(),
                o.s("label").orEmpty(), o.d("have") ?: 0.0, o.d("need") ?: 1.0, o.b("done"), o.b("complete"), rewardOf(o["reward"]))
        }
    }
}

/** Main and Growth Quests helpers: where Go takes you, readable names, reward lines (part 137). */
object Quests {
    val CATEGORIES = listOf("TROOPS" to "Troops & Combat", "ECONOMY" to "Economy", "HEROES" to "Power & Heroes", "ALLIANCE" to "Alliance")

    /** Where a task key's Go button leads. */
    fun action(key: String): QuickAction? {
        val a = key.split(":")
        fun troop(c: String) = TroopType.entries.firstOrNull { it.name.equals(c, true) } ?: TroopType.INFANTRY
        return when (a[0]) {
            "KEEP", "POWER" -> QuickAction.Building(BuildingType.KEEP)
            "BLD" -> a.getOrNull(1)?.let { BuildingType.fromRaw(it) }?.let { QuickAction.Building(it) }
            "TIER" -> QuickAction.Hall(troop(a.getOrElse(1) { "infantry" }))
            "RES", "SLOTS" -> QuickAction.Research
            "ALLIANCE" -> QuickAction.Alliance
            "CLASSES" -> QuickAction.Hall(TroopType.INFANTRY)
            "MONLV" -> QuickAction.Realm
            "GEAR" -> QuickAction.Building(BuildingType.FORGE)
            "TRAPT" -> QuickAction.Building(BuildingType.WALL)
            "HEROES", "STARS", "HEROLV" -> QuickAction.Heroes
            "LIFE" -> when (a.getOrNull(1)) {
                "TRAIN" -> QuickAction.Hall(TroopType.INFANTRY)
                "MONSTER", "GATHER", "SCOUT", "RALLY_BOSS", "BOSS_WIN" -> QuickAction.Realm
                "BUILD" -> QuickAction.Building(BuildingType.KEEP)
                "RESEARCH" -> QuickAction.Research
                "TRAPS" -> QuickAction.Building(BuildingType.WALL)
                "HELP", "DONATE" -> QuickAction.Alliance
                "ARENA" -> QuickAction.Arena
                "SUMMON" -> QuickAction.Tavern
                "FORGE" -> QuickAction.Building(BuildingType.FORGE)
                else -> null
            }
            else -> null
        }
    }

    /** A friendlier name for a growth tier ("Train 5,000 troops", "Defeat 20 monsters"). */
    fun growthLabel(q: GrowthQuest): String {
        val n = "%,d".format(q.need.toLong())
        return when (q.track) {
            "TRAIN" -> "Train $n troops"
            "MONSTER" -> "Defeat $n monsters"
            "MONLV" -> "Defeat a Lv ${q.need.toLong()} monster"
            "BOSS_WIN" -> "Win $n rally boss fights"
            "ARENA" -> "Fight $n Arena matches"
            "GATHER" -> "Gather $n resources on the map"
            "BUILD" -> "Start $n building upgrades"
            "RESEARCH" -> "Start $n research projects"
            "POWER" -> "Reach $n power"
            "HEROES" -> "Summon $n heroes"
            "STARS" -> "Raise a hero to ${q.need.toLong()}★"
            "HEROLV" -> "Raise a hero to Lv ${q.need.toLong()}"
            "GEAR" -> "Forge $n gear pieces"
            "SUMMON" -> "Make $n Tavern pulls"
            "HELP" -> "Help allies $n times"
            "DONATE" -> "Donate to alliance tech $n times"
            "RALLY" -> "Join $n rally boss fights"
            else -> q.label
        }
    }

    /** Reward entries in display order: (icon, amount). */
    fun rewardLine(r: Map<String, Long>): List<Pair<String, String>> = listOfNotNull(
        r["gems"]?.takeIf { it > 0 }?.let { "💎" to formatCompact(it) },
        r["food"]?.takeIf { it > 0 }?.let { "🌾" to formatCompact(it) },
        r["timber"]?.takeIf { it > 0 }?.let { "🪵" to formatCompact(it) },
        r["s15"]?.takeIf { it > 0 }?.let { "⏱15m" to "×$it" },
        r["s5"]?.takeIf { it > 0 }?.let { "⏱5m" to "×$it" }
    )

    /** The quest to feature on the city: a finished one to claim, else the next side quest, else the Core quest. */
    fun featured(ch: ChapterState?): GuideTask? {
        if (ch == null || ch.finished) return null
        return ch.tasks.firstOrNull { it.done && !it.claimed } ?: ch.tasks.firstOrNull { !it.done && !it.core } ?: ch.tasks.firstOrNull { !it.done }
    }

    /** How many Main + Growth rewards are ready to claim. */
    fun ready(ch: ChapterState?, growth: List<GrowthQuest>): Int =
        (ch?.tasks?.count { it.done && !it.claimed } ?: 0) + (if (ch?.ready == true) 1 else 0) + growth.count { it.done && !it.complete }
}
