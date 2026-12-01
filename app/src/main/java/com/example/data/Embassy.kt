package com.example.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.floor

/** Troops one lord has in another's castle (part 51). */
data class EmbassyEntry(val playerId: String, val name: String, val count: Long, val troops: Map<String, Long>)

/** Your castle's Embassy: room, allies stationed with you, and where your own troops are stationed. Mirrors my_embassy(). */
data class EmbassyState(
    val cap: Long = 0L,
    val used: Long = 0L,
    val guests: List<EmbassyEntry> = emptyList(),
    val stationed: List<EmbassyEntry> = emptyList()
) {
    companion object {
        private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.content ?: ""
        private fun JsonObject.num(k: String) = (this[k] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 0L
        private fun entries(a: Any?, idKey: String): List<EmbassyEntry> = (a as? JsonArray).orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val troops = (o["troops"] as? JsonObject)?.mapValues { (it.value as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 0L }
                ?.filterValues { it > 0 }.orEmpty()
            EmbassyEntry(o.str(idKey), o.str("name"), o.num("count"), troops)
        }

        fun parse(o: JsonObject): EmbassyState = EmbassyState(
            cap = o.num("cap"), used = o.num("used"),
            guests = entries(o["guests"], "player_id"), stationed = entries(o["stationed"], "host_id")
        )
    }
}

/** Trade limits for today. Mirrors my_trade_status(). */
data class TradeStatus(val taxPct: Double = 20.0, val dailyCap: Long = 100_000L, val sentToday: Long = 0L) {
    val left: Long get() = (dailyCap - sentToday).coerceAtLeast(0L)
    /** What arrives after tax (floor per resource, like send_resources). */
    fun arrives(n: Long): Long = floor(n * (1 - taxPct / 100.0)).toLong()

    companion object {
        fun parse(o: JsonObject): TradeStatus = TradeStatus(
            taxPct = (o["tax_pct"] as? JsonPrimitive)?.content?.toDoubleOrNull() ?: 20.0,
            dailyCap = (o["daily_cap"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 100_000L,
            sentToday = (o["sent_today"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 0L
        )
    }
}

/** Embassy and trade rules (part 51). */
object Embassy {
    /** Allied troops your castle holds: the Embassy's row (10,000 -> 200,000) + Allied Garrisoning (part 56). */
    fun cap(e: PlayerEmpire): Long = BuildingCurves.reinforceBase(e.embassyLevel) + Research.stat(e, "reinforce_cap").toLong()
    /** Alliance helps one timer can take: 10 (Embassy Lv 1) .. 30 (Lv 25). */
    fun maxHelps(e: PlayerEmpire): Long = BuildingCurves.maxHelps(e.embassyLevel)
    /** What one help cuts: 1% of the time left, at least a minute (never more than what's left). */
    fun helpCutSecs(leftSecs: Long): Long = minOf(maxOf(60L, kotlin.math.ceil(leftSecs * 0.01).toLong()), leftSecs.coerceAtLeast(0L))
    /** Trade tax: 20%, less Guild Supply Lines. */
    fun tradeTax(e: PlayerEmpire): Double = (20.0 - Research.stat(e, "trade_tax")).coerceAtLeast(0.0)
    /** Resources you can send a day (before tax): 100,000 per Alliance Hall level. */
    fun tradeDailyCap(e: PlayerEmpire): Long = 100_000L * e.allianceHallLevel.coerceAtLeast(1L)
}
