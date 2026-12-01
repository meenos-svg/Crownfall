package com.example.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Tavern banners (tavern_summon, part 63). */
enum class Banner(val title: String, val icon: String, val gems1: Long, val gems10: Long, val pity: Int, val rates: String) {
    SILVER("Silver Key", "🗝", 100, 1_000, 0,
        "65% resource / speed-up crate · 25% 1–3 Rare shards · 9% 1–2 Epic shards · 1% a full Epic hero. 5 free a day, 5 min apart."),
    GOLD("Gold Key", "🔑", 300, 2_700, 30,
        "45% speed-up / medal / forge bundle · 32% 2–5 Epic shards · 18% 1–3 Legendary shards · 4% a full Legendary hero · 1% 1–2 Sovereign shards. 1 free a day; 10 Legendary shards every 30 pulls."),
    EMBER("Sovereign Ember", "🔥", 500, 5_000, 40,
        "55% bundle (2×60m speed-ups, 300 medals) · 30% 2–5 Legendary shards · 13% 1–2 Sovereign shards · 2% 5 Sovereign shards. 10 Sovereign shards every 40 pulls. Opens realm day 21 at Castle 20.");
}

data class TavernStatus(
    val silverKeys: Int = 0, val goldKeys: Int = 0, val emberKeys: Int = 0, val gems: Long = 0,
    val silverFreeLeft: Int = 0, val silverFreeAtMs: Long = 0, val goldFree: Boolean = false,
    val goldPityLeft: Int = 30, val emberPityLeft: Int = 40, val emberOpen: Boolean = false
) {
    fun keys(b: Banner) = when (b) { Banner.SILVER -> silverKeys; Banner.GOLD -> goldKeys; Banner.EMBER -> emberKeys }
    fun freeReady(b: Banner, nowMs: Long) = when (b) {
        Banner.SILVER -> silverFreeLeft > 0 && silverFreeAtMs <= nowMs
        Banner.GOLD -> goldFree
        Banner.EMBER -> false
    }
    /** What one pull costs right now: "Free", "1 key" or "💎 100". */
    fun oneCost(b: Banner, nowMs: Long) = when {
        freeReady(b, nowMs) -> "Free"
        keys(b) >= 1 -> "1 key"
        else -> "💎 ${b.gems1}"
    }
    fun tenCost(b: Banner) = if (keys(b) >= 10) "10 keys" else "💎 ${formatCompact(b.gems10)}"

    companion object {
        private fun JsonObject.n(k: String) = (this[k] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 0L
        fun parse(o: JsonObject) = TavernStatus(
            o.n("silver_keys").toInt(), o.n("gold_keys").toInt(), o.n("ember_keys").toInt(), o.n("gems"),
            o.n("silver_free_left").toInt(), (o["silver_free_at"] as? JsonPrimitive)?.content.toEpochMs(),
            (o["gold_free"] as? JsonPrimitive)?.content == "true", o.n("gold_pity").toInt(), o.n("ember_pity").toInt(),
            (o["ember_open"] as? JsonPrimitive)?.content == "true"
        )
    }
}

/** One summon result, ready to show. */
data class PullResult(val text: String, val rarity: Int = 0, val pity: Boolean = false) {
    companion object {
        private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.content
        fun parse(o: JsonObject): PullResult = when (o.s("kind")) {
            "shards" -> {
                val d = Heroes.def(o.s("hero").orEmpty())
                val n = o.s("shards")?.toIntOrNull() ?: 0
                PullResult("$n × ${d?.name ?: o.s("hero")} shard${if (n == 1) "" else "s"}", o.s("rarity")?.toIntOrNull() ?: 0, o.s("pity") == "true")
            }
            "crate" -> PullResult(listOf("food", "timber", "stone").firstNotNullOfOrNull { k -> o.s(k)?.let { "${formatCompact(it.toLong())} ${k.replace("timber", "wood")}" } }
                ?.let { "Crate: $it" } ?: "Crate")
            "speedup" -> PullResult("${o.s("minutes")}m of speed-ups")
            "medals" -> PullResult("${o.s("medals")} skill medals")
            "material" -> PullResult("A Rare forge material")
            "bundle" -> PullResult("Bundle: ${o.s("minutes")}m speed-ups + ${o.s("medals")} medals")
            else -> PullResult("Reward")
        }
        fun parseAll(o: JsonObject): List<PullResult> = (o["results"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::parse) }
    }
}
