package com.example.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.content
private fun JsonObject.n(k: String) = s(k)?.toDoubleOrNull()?.toLong() ?: 0L

data class ArenaRival(val id: String, val name: String, val rating: Int, val power: Long, val npc: Boolean)
data class ArenaLog(val name: String, val victory: Boolean, val delta: Int)

/** Hero Vanguard Arena (part 71). */
data class ArenaState(
    val rating: Int = 1000, val tier: String = "BRONZE", val rank: Int = 0, val wins: Int = 0, val losses: Int = 0,
    val team: List<String> = emptyList(), val saved: Boolean = false, val power: Long = 0, val tickets: Int = 0, val bought: Int = 0,
    val coins: Long = 0, val dailyReady: Boolean = false, val weeklyReady: Boolean = false,
    val rivals: List<ArenaRival> = emptyList(), val log: List<ArenaLog> = emptyList()
) {
    companion object {
        const val TEAM = 5
        const val TICKET_GEMS = 50L
        const val MAX_BUY = 5
        const val SHOP_PRICE = 500L
        /** Daily coins / weekly prize by tier (Sovereign: 2,000+ and top 50). */
        val TIERS = listOf(
            Triple("BRONZE", "< 1,100", "100 coins a day • 50 Gems a week"),
            Triple("SILVER", "1,100+", "200 coins a day • 150 Gems a week"),
            Triple("GOLD", "1,400+", "350 coins a day • 350 Gems + 2 Epic shards a week"),
            Triple("DIAMOND", "1,700+", "550 coins a day • 750 Gems + 3 Legendary shards a week"),
            Triple("SOVEREIGN", "2,000+, top 50", "800-1,200 coins a day • 1,500-3,000 Gems + 5-10 Sovereign shards a week")
        )
        fun parse(o: JsonObject) = ArenaState(
            o.n("rating").toInt(), o.s("tier") ?: "BRONZE", o.n("rank").toInt(), o.n("wins").toInt(), o.n("losses").toInt(),
            (o["team"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content }, o.s("saved") == "true", o.n("power"),
            o.n("tickets").toInt(), o.n("bought").toInt(), o.n("coins"), o.s("daily_ready") == "true", o.s("weekly_ready") == "true",
            (o["rivals"] as? JsonArray).orEmpty().mapNotNull { el -> (el as? JsonObject)?.let { r ->
                ArenaRival(r.s("id").orEmpty(), r.s("name").orEmpty(), r.n("rating").toInt(), r.n("power"), r.s("npc") == "true") } },
            (o["log"] as? JsonArray).orEmpty().mapNotNull { el -> (el as? JsonObject)?.let { l -> ArenaLog(l.s("name").orEmpty(), l.s("victory") == "true", l.n("delta").toInt()) } }
        )
    }
}

/** Solo Expedition (part 71): stages 1-60 and the 24 h idle chest. */
data class ExpeditionState(val stage: Int = 0, val nextPower: Long = 0, val nextTier: Int = 1, val nextBoss: Boolean = false,
                           val nextArmy: Map<String, Long> = emptyMap(), val idleHours: Double = 0.0,
                           val xpRate: Long = 0, val medalRate: Long = 0, val goldRate: Long = 0, val marchCap: Long = 0) {
    val done get() = stage >= LAST
    companion object {
        const val LAST = 60
        val BOSS_PRIZES = listOf("200 Gems, 5 Epic shards, 50 medals", "350 Gems, 5 Legendary shards, 120 medals",
            "500 Gems, 8 Legendary shards, 1 Epic material", "1,000 Gems, 5 Sovereign shards, 1 Legendary material")
        fun bossPrize(stage: Int) = BOSS_PRIZES[((stage - 1) / 15).coerceIn(0, 3)]
        fun parse(o: JsonObject): ExpeditionState {
            val nx = o["next"] as? JsonObject; val rate = o["rate"] as? JsonObject
            return ExpeditionState(o.n("stage").toInt(), nx?.n("power") ?: 0, nx?.n("tier")?.toInt() ?: 1, nx?.s("boss") == "true",
                (nx?.get("army") as? JsonObject)?.mapValues { (it.value as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 0 } ?: emptyMap(),
                o.s("idle_hours")?.toDoubleOrNull() ?: 0.0, rate?.n("xp") ?: 0, rate?.n("medals") ?: 0, rate?.n("gold") ?: 0, o.n("march_cap"))
        }
    }
}
