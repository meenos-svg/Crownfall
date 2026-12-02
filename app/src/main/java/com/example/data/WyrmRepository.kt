package com.example.data

import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

/** The Ancient Wyrm (parts 114-116): a weekend world boss that rises from the Black Soil every Friday night. */
@Serializable
data class WyrmInfo(
    val id: String = "",
    val name: String = "",
    val level: Int = 1,
    val hp: Long = 0,
    @SerialName("max_hp") val maxHp: Long = 1,
    val phase: Int = 1,
    val status: String = "ALIVE",          // ALIVE, SLAIN, ESCAPED
    @SerialName("rises_at") val risesAt: String? = null,
    @SerialName("leaves_at") val leavesAt: String? = null,
    @SerialName("ended_at") val endedAt: String? = null,
    val x: Long = 0,                       // march units (14 a map square)
    val y: Long = 0,
    @SerialName("slain_by") val slainBy: String? = null
) {
    val isAlive: Boolean get() = status == "ALIVE"
    val hpFraction: Float get() = if (maxHp <= 0) 0f else (hp.toFloat() / maxHp).coerceIn(0f, 1f)
    /** Map squares, like every other map target. */
    val coordX: Long get() = x / 14
    val coordY: Long get() = y / 14
    val leavesAtMs: Long get() = leavesAt.toEpochMs()
}

@Serializable
data class WyrmMine(val damage: Long = 0, val hits: Int = 0, val scales: Long = 0, val rank: Int? = null)

@Serializable
data class WyrmLord(val name: String = "", val tag: String? = null, val damage: Long = 0, val hits: Int = 0)

@Serializable
data class WyrmAllianceRank(val tag: String = "", val name: String = "", val damage: Long = 0, val members: Int = 0)

@Serializable
data class WyrmState(
    @SerialName("next_rise") val nextRise: String? = null,
    val scales: Long = 0,
    val wyrm: WyrmInfo? = null,
    val mine: WyrmMine? = null,
    @SerialName("top_players") val topPlayers: List<WyrmLord> = emptyList(),
    @SerialName("top_alliances") val topAlliances: List<WyrmAllianceRank> = emptyList()
) {
    val nextRiseMs: Long get() = nextRise.toEpochMs()
    val alive: WyrmInfo? get() = wyrm?.takeIf { it.isAlive }
}

@Serializable
data class WyrmShopItem(val key: String = "", val title: String = "", val price: Int = 0, val weekly: Int = 0, val bought: Int = 0) {
    val left: Int get() = (weekly - bought).coerceAtLeast(0)
}

@Serializable
data class WyrmShop(
    val scales: Long = 0,
    val titles: List<String> = emptyList(),
    val frames: List<String> = emptyList(),
    val title: String? = null,
    val frame: String? = null,
    val items: List<WyrmShopItem> = emptyList()
)

/** The Wyrm's three phases (cf_wyrm_phase / cf_wyrm_mod, part 114). */
enum class WyrmPhase(val label: String, val icon: String, val rules: String) {
    SCALES("Scales", "🛡", "Ranged bounce off ×0.5 • Siege cracks scales ×1.2"),
    WINGS("Wings", "🪽", "No cavalry flank charge • fire breath scorches your front line • Ranged ×1.2 at the wings"),
    FURY("Fury", "🔥", "It hits 60% harder • Mages tear through it ×1.5");

    companion object {
        fun of(n: Int): WyrmPhase = entries[(n - 1).coerceIn(0, 2)]
        /** Same thresholds as the server: over 2/3 Scales, over 1/3 Wings, else Fury. */
        fun at(hp: Long, max: Long): WyrmPhase = when {
            hp * 3 > max * 2 -> SCALES
            hp * 3 > max -> WINGS
            else -> FURY
        }
    }
}

/** Rewards as part 115 pays them (before the +50% when it's slain). */
object WyrmRewards {
    val ranks = listOf(
        "1st" to "1,000 Gems • 2,000 Scales • Legendary material • 5 Legendary shards",
        "2nd–3rd" to "600 Gems • 1,200 Scales • 2 Epic materials • 3 Legendary shards",
        "4th–10th" to "300 Gems • 600 Scales • Epic material • a Legendary shard",
        "11th–50th" to "100 Gems • 250 Scales • 2 Rare materials",
        "Everyone" to "100 Scales • 3 × 15-min speed-ups • 50K Food + 50K Wood"
    )
    const val ALLIANCES = "Top 3 alliances: 500 / 300 / 150 Gems and Scales for every member who struck it"
    const val SLAIN = "Slain: everything +50%, and the Wyrmslayer title + Wyrmscale frame for the killing blow and the top 3"
}

/** Cosmetic titles and frames (part 115). */
object Cosmetics {
    fun titleName(key: String?): String? = when (key) {
        null, "" -> null
        "WYRMSLAYER" -> "Wyrmslayer"
        else -> key.lowercase().replaceFirstChar { it.uppercase() }
    }
    fun frameName(key: String?): String? = when (key) {
        null, "" -> null
        "WYRMSCALE" -> "Wyrmscale"
        else -> key.lowercase().replaceFirstChar { it.uppercase() }
    }
}

/** One strike on the Wyrm, read from its battle report (details.sim, part 114). */
data class WyrmStrike(
    val name: String, val level: Int, val damage: Long, val hpBefore: Long, val hpAfter: Long, val maxHp: Long,
    val phaseStart: WyrmPhase, val phaseEnd: WyrmPhase, val rounds: Int, val slain: Boolean, val wounded: Long,
    val sent: Long, val feed: List<Pair<Int, String>>, val stacks: List<SimStack>
) {
    companion object {
        fun from(log: BattleLog): WyrmStrike? {
            val d = BattleDetails(log.details)
            if (d.target != "WYRM") return null
            val s = log.details["sim"] as? JsonObject ?: return null
            fun l(o: JsonObject?, k: String) = (o?.get(k) as? JsonPrimitive)?.doubleOrNull?.toLong() ?: 0L
            val w = s["wyrm"] as? JsonObject
            val feed = mutableListOf<Pair<Int, String>>()
            (s["rounds"] as? JsonArray)?.forEach { r ->
                val o = r as? JsonObject ?: return@forEach
                val n = l(o, "r").toInt()
                feed += n to "Your army struck for ${formatTactical(l(o, "dmg"))}"
                (o["ev"] as? JsonArray)?.forEach { e ->
                    val v = e as? JsonObject ?: return@forEach
                    val line = when ((v["k"] as? JsonPrimitive)?.contentOrNull) {
                        "scales" -> "Arrows glanced off its scales (ranged ${formatTactical(l(v, "dmg"))}, halved)"
                        "melt" -> "Mages tore through its fury: ${formatTactical(l(v, "dmg"))}"
                        "breath" -> "Fire breath scorched your front line"
                        "fury" -> "It lashed out in fury"
                        "shield" -> "Your front layer soaked ${formatTactical(l(v, "soaked"))} overkill"
                        "phase" -> "It entered its ${WyrmPhase.of(l(v, "to").toInt()).label} phase!"
                        "slain" -> "The Wyrm is SLAIN!"
                        else -> null
                    }
                    if (line != null) feed += n to line
                }
            }
            return WyrmStrike(
                name = log.defenderName, level = l(w, "level").toInt().coerceAtLeast(1),
                damage = l(s, "damage"), hpBefore = l(w, "hp_before"), hpAfter = l(w, "hp_after"), maxHp = l(w, "max_hp").coerceAtLeast(1),
                phaseStart = WyrmPhase.of(l(s, "phase_start").toInt()), phaseEnd = WyrmPhase.of(l(s, "phase_end").toInt()),
                rounds = l(s, "rounds_fought").toInt(), slain = (s["slain"] as? JsonPrimitive)?.contentOrNull == "true",
                wounded = l(s, "att_hosp"), sent = d.attSent?.values?.sum() ?: 0L, feed = feed,
                stacks = d.sim?.stacks.orEmpty()
            )
        }
    }
}

class WyrmRepository {
    private val client get() = SupabaseProvider.client

    fun observe(): Flow<WyrmState?> = pollingFlow(TAG, 15_000L) {
        runCatching { client.postgrest.rpc("my_wyrm").decodeAs<WyrmState>() }.getOrNull()
    }

    suspend fun shop(): Result<WyrmShop> = supabaseResult { client.postgrest.rpc("wyrm_shop").decodeAs<WyrmShop>() }

    suspend fun buy(key: String, qty: Int): Result<WyrmShop> = supabaseResult {
        client.postgrest.rpc("buy_wyrm_item", buildJsonObject { put("p_key", key); put("p_qty", qty) }).decodeAs<WyrmShop>()
    }

    suspend fun setCosmetics(title: String?, frame: String?): Result<Unit> = supabaseResult {
        client.postgrest.rpc("set_cosmetics", buildJsonObject { put("p_title", title); put("p_frame", frame) }); Unit
    }

    private companion object { const val TAG = "WyrmRepository" }
}
