package com.example.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The weekly 6-day Duel (part 70): Monday = day 1 .. Saturday = day 6, Sunday = results. */
object Duel {
    val THEMES = listOf("Base & Gather", "Academy & Forge", "Monster & Boss", "Hero Ascension", "Total Mobilization", "Kill Event (War)")
    val HOW = listOf(
        "+100 per 1m construction speed-up • +50 per building power • +10 per 1K Food/Wood gathered (+22 Stone, +80 Gold)",
        "+120 per 1m research speed-up • +60 per research power • +2,500 → 40,000 per forge material fused (Rare → Sovereign)",
        "+1,500 per stamina on monsters • +5,000 → 25,000 per rally boss 1-5 won • +3,000 per scout report",
        "+500 per XP tome • +2,000 / 6,000 / 18,000 / 35,000 per Rare / Epic / Legendary / Sovereign shard spent • +25 per skill medal",
        "+8 / 18 / 45 / 110 per T1-T4 troop trained • +6 / 14 / 35 / 85 per T1-T4 trap • +100 per 1m training speed-up",
        "+2 / 5 / 12 / 30 per T1-T4 enemy troop fallen • +1 / 2 / 5 / 12 per own troop healed • +15,000 per enemy banner burned"
    )
    val CHESTS = listOf(
        "50K Food & Wood, 3 × 5m, 100 Gems, 2 Epic shards",
        "250K Food & Wood, 100K Stone, 3 × 15m, 300 Gems, 2 Legendary shards",
        "1M Food & Wood, 450K Stone, 100K Gold, 2 × 60m, 800 Gems, 5 Legendary shards, Sovereign material"
    )
}

data class DuelDay(val day: Int, val points: Long, val chests: List<Int>, val goals: List<Long>, val ours: Long, val theirs: Long) {
    fun ready(chest: Int) = points >= goals.getOrElse(chest - 1) { Long.MAX_VALUE } && chest !in chests
}

data class DuelState(val day: Int = 1, val days: List<DuelDay> = emptyList(), val rivalName: String? = null, val rivalTag: String? = null,
                     val wins: Int = 0, val losses: Int = 0, val endsAtMs: Long = 0) {
    val resultsDay get() = day > 6
    companion object {
        private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.content
        private fun JsonObject.l(k: String) = s(k)?.toDoubleOrNull()?.toLong() ?: 0L
        fun parse(o: JsonObject): DuelState {
            val rival = o["rival"] as? JsonObject
            return DuelState(o.l("day").toInt(),
                (o["days"] as? JsonArray).orEmpty().mapNotNull { el ->
                    val d = el as? JsonObject ?: return@mapNotNull null
                    DuelDay(d.l("day").toInt(), d.l("points"),
                        (d["chests"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content?.toIntOrNull() },
                        (d["goals"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() },
                        d.l("ours"), d.l("theirs"))
                }, rival?.s("name"), rival?.s("tag"), o.l("wins").toInt(), o.l("losses").toInt(), o.s("ends_at").toEpochMs())
        }
    }
}
