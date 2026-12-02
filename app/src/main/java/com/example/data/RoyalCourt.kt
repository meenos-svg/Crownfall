package com.example.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Royal titles granted by the High Sovereign (part 60: Sovereign Throne War). Mirrors cf_title_pct in
 * supabase/60_throne_war.sql. SOVEREIGN is the crown itself and cannot be granted.
 */
enum class RoyalTitle(val title: String, val icon: String, val effect: String, val debuff: Boolean, val grantable: Boolean = true) {
    SOVEREIGN("High Sovereign", "👑", "+15% attack, defence and HP, +25,000 march size", false, false),
    QUEEN("Queen / Regent", "👸", "+10% defence and HP, +15% production", false),
    MARSHAL("Grand Marshal", "⚔", "+12% attack, +10% rally size", false),
    ARCHITECT("Prime Architect", "🏗", "+15% build speed, +10% production", false),
    SCHOLAR("High Scholar", "📜", "+15% research speed", false),
    MASTER_OF_ARMS("Master of Arms", "🛡", "+15% training speed, +10% healing", false),
    JESTER("Court Jester", "🃏", "-8% training speed, -5% march speed", true),
    TRAITOR("Branded Traitor", "🗡", "-8% attack, -10% gathering", true);

    /** Ally titles go to your own alliance; debuffs only to rivals. */
    val allyOnly get() = this == QUEEN || this == MARSHAL

    companion object { fun fromRaw(raw: String?) = entries.firstOrNull { it.name == raw } }
}

/** The weekly Server Decree: 24 hours, whole server. */
enum class ServerDecree(val title: String, val icon: String, val effect: String) {
    BUILDER("Builder's Decree", "🔨", "+15% build and research speed"),
    HARVEST("Harvest Decree", "🌾", "+25% gathering speed"),
    MOBILIZATION("Mobilization Decree", "🎺", "+15% training speed");

    companion object { fun fromRaw(raw: String?) = entries.firstOrNull { it.name == raw } }
}

@Serializable
data class CourtKing(val id: String = "", val name: String = "", val tag: String? = null)

@Serializable
data class CourtTitle(val title: String = "", @SerialName("player_id") val playerId: String = "", val name: String = "")

@Serializable
data class ThroneWar(
    @SerialName("ends_at") val endsAt: String = "",
    val holder: String? = null,
    /** Alliance tag → seconds held so far. 3 hours wins at once. */
    val holds: JsonObject = JsonObject(emptyMap())
) {
    fun heldSeconds(): Map<String, Long> = holds.mapValues { it.value.jsonPrimitive.longOrNull ?: 0L }
    fun leader(): Pair<String, Long>? = heldSeconds().maxByOrNull { it.value }?.toPair()

    companion object {
        const val WIN_SECONDS = 3 * 3600L
        fun progress(seconds: Long) = (seconds.toFloat() / WIN_SECONDS).coerceIn(0f, 1f)
    }
}

/** A Throne War's board (part 77): alliances by war points (kills + 100 a minute held) and the 10 best lords. */
@Serializable
data class WarBoard(
    val status: String = "",
    @SerialName("ends_at") val endsAt: String = "",
    val winner: String? = null,
    val alliances: List<WarAlliance> = emptyList(),
    val lords: List<WarLord> = emptyList()
) {
    val done get() = status == "DONE"

    companion object {
        /** What each finishing place's members get, and the top lords' personal prizes (cf_throne_rewards). */
        fun chest(rank: Int): String = when (rank) {
            1 -> "1,500 Gems, 2 × 60m speed-ups, a Legendary material"
            2 -> "1,000 Gems, a 60m speed-up, an Epic material"
            3 -> "600 Gems, 3 × 15m speed-ups"
            else -> "200 Gems"
        }
        fun lordPrize(place: Int): Long = when { place == 1 -> 1_000L; place <= 3 -> 600L; place <= 10 -> 300L; else -> 0L }
    }
}

@Serializable
data class WarAlliance(val rank: Int = 0, val tag: String? = null, val kills: Long = 0, val held: Long = 0, val points: Long = 0)

@Serializable
data class WarLord(val name: String = "", val tag: String? = null, val points: Long = 0)

@Serializable
data class DecreeState(val kind: String = "", val until: String = "")

@Serializable
data class RoyalCourt(
    @SerialName("realm_id") val realmId: String = "",
    val king: CourtKing? = null,
    @SerialName("reign_until") val reignUntil: String? = null,
    @SerialName("is_king") val isKing: Boolean = false,
    val titles: List<CourtTitle> = emptyList(),
    @SerialName("my_title") val myTitle: String? = null,
    val war: ThroneWar? = null,
    @SerialName("next_war") val nextWar: String? = null,
    val ranking: WarBoard? = null,
    val decree: DecreeState? = null,
    @SerialName("decree_ready") val decreeReady: Boolean? = null
) {
    fun holder(t: RoyalTitle): CourtTitle? = titles.firstOrNull { it.title == t.name }
    val activeDecree get() = ServerDecree.fromRaw(decree?.kind)
    val canDecree get() = isKing && decreeReady == true
}

/**
 * The Black Soil: the no-man's-land marsh round the Sovereign Citadel, squares 137-165 (map units 1918..2323, cf_in_black_soil,
 * part 103). No castles, shields, banners or spawns.
 */
object BlackSoil {
    const val FIRST_SQUARE = 137
    const val LAST_SQUARE = 165
    fun contains(x: Double, y: Double) = x in 1918.0..2323.999 && y in 1918.0..2323.999
    fun containsSquare(x: Int, y: Int) = x in FIRST_SQUARE..LAST_SQUARE && y in FIRST_SQUARE..LAST_SQUARE
    const val GARRISON_CAP = 1_000_000L
}
