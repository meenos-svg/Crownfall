package com.example.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** One chapter / 7-day task (cf_task_check, part 69). */
data class GuideTask(val key: String, val label: String, val have: Double, val need: Double, val done: Boolean, val claimed: Boolean = false) {
    val progress get() = if (need <= 0) 1f else (have / need).toFloat().coerceIn(0f, 1f)
}

private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.content
private fun JsonObject.d(k: String) = s(k)?.toDoubleOrNull()
private fun JsonObject.b(k: String) = s(k) == "true"
private fun tasks(a: Any?) = (a as? JsonArray).orEmpty().mapNotNull { el ->
    val t = el as? JsonObject ?: return@mapNotNull null
    GuideTask(t.s("key").orEmpty(), t.s("label").orEmpty(), t.d("have") ?: 0.0, t.d("need") ?: 1.0, t.b("done"), t.b("claimed"))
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
