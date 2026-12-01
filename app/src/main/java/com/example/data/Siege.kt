package com.example.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** City siege rules (part 59): wall fires, free repairs, War Frenzy, plunder and the Royal Sanctuary. */
object City {
    const val BURN_PER_MIN = 100L
    const val FIRE_MINUTES = 30L
    const val REPAIR_HP = 2_500L
    const val REPAIR_EVERY_MS = 30 * 60_000L
    const val PLUNDER_BITE = 0.30
    const val WAR_TAX = 0.15

    fun wallMax(e: PlayerEmpire): Long = Fortifications.wallHp(e.wallLevel)

    /** Wall HP right now: the stored value minus 100 a minute while burning (cf_wall_now). */
    fun wallNow(e: PlayerEmpire, nowMs: Long): Long {
        val max = wallMax(e)
        val stored = e.wallHpCur ?: max
        val burnEnd = minOf(nowMs, e.fireUntilMs)
        val burn = if (e.fireUntilMs <= e.wallAtMs || burnEnd <= e.wallAtMs) 0L else BURN_PER_MIN * (burnEnd - e.wallAtMs) / 60_000L
        return (stored - burn).coerceIn(0L, max)
    }
    fun burning(e: PlayerEmpire, nowMs: Long) = e.fireUntilMs > nowMs
    fun frenzy(e: PlayerEmpire, nowMs: Long) = e.frenzyUntilMs > nowMs
    /** Ms until the next free repair (0 = ready). */
    fun repairIn(e: PlayerEmpire, nowMs: Long): Long = (e.wallRepairAtMs + REPAIR_EVERY_MS - nowMs).coerceAtLeast(0L)

    /** What a win takes from each resource: 30% above the Storehouse, scaled to the load; the attacker gets 85%. */
    fun plunder(above: Map<ResourceType, Long>, load: Long): Map<ResourceType, Long> {
        val bite = above.mapValues { it.value.coerceAtLeast(0L) * PLUNDER_BITE }
        val tot = bite.values.sum()
        val sc = if (tot <= 0) 0.0 else minOf(1.0, load / tot)
        return bite.mapValues { kotlin.math.floor(it.value * sc).toLong() }
    }
    fun received(taken: Long): Long = kotlin.math.floor(taken * (1 - WAR_TAX)).toLong()

    fun sanctuaryCount(e: PlayerEmpire, nowMs: Long): Long = if (e.sanctuaryUntilMs < nowMs) 0L else e.sanctuary.values.sum()
    /** Troops the next revive brings back: a quarter of the pool's size. */
    fun reviveCount(e: PlayerEmpire, nowMs: Long): Long =
        minOf(sanctuaryCount(e, nowMs), maxOf(kotlin.math.ceil(e.sanctuarySize * 0.25).toLong(), 1L))
}

/** Something heading for my castle (my_incoming). Null fields: my Watchtower is too low to see them. */
data class IncomingMarch(
    val id: String, val x: Long, val y: Long, val arrivesAtMs: Long, val towerLevel: Int,
    val lord: String? = null, val tag: String? = null, val kind: String? = null, val size: Long? = null,
    val heroes: List<String> = emptyList(), val classes: List<String> = emptyList(), val troops: Map<String, Long> = emptyMap(),
    val stats: String? = null
) {
    val friendly get() = kind == "REINFORCE"

    companion object {
        private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
        private fun JsonObject.n(k: String) = s(k)?.toDoubleOrNull()?.toLong()
        private fun JsonObject.list(k: String) = (this[k] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

        fun parseList(a: JsonArray): List<IncomingMarch> = a.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            IncomingMarch(
                id = o.s("id") ?: return@mapNotNull null, x = o.n("x") ?: 0, y = o.n("y") ?: 0,
                arrivesAtMs = o.s("arrives_at").toEpochMs(), towerLevel = (o.n("level") ?: 1).toInt(),
                lord = o.s("lord"), tag = o.s("tag"), kind = o.s("kind"), size = o.n("size"),
                heroes = o.list("heroes"), classes = o.list("classes"),
                troops = (o["troops"] as? JsonObject)?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.toLong()?.let { k to it } }
                    ?.toMap().orEmpty().filterValues { it > 0 },
                stats = (o["stats"] as? JsonObject)?.let { st -> "ATK ${st.s("atk")}% • DEF ${st.s("def")}% • HP ${st.s("hp")}%" }
            )
        }.sortedBy { it.arrivesAtMs }
    }
}
