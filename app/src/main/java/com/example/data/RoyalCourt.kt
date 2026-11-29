package com.example.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Royal titles (from Iron Crown's Throne War). Mirrors supabase/32_throne.sql. */
enum class RoyalTitle(val title: String, val icon: String, val effect: String, val debuff: Boolean) {
    MARSHAL("Grand Marshal", "⚔", "+15% attack", false),
    WARDEN("High Warden", "🛡", "+15% castle defence", false),
    ARCHITECT("Royal Architect", "🏗", "+20% build speed and production", false),
    TRAITOR("Exiled Traitor", "🗡", "-15% attack", true),
    FOOL("Branded Fool", "🃏", "-15% castle defence", true),
    TAXED("Taxed Vassal", "💸", "-20% build speed and production", true);

    companion object { fun fromRaw(raw: String?) = entries.firstOrNull { it.name == raw } }
}

@Serializable
data class CourtKing(val id: String = "", val name: String = "", val tag: String? = null)

@Serializable
data class CourtTitle(val title: String = "", @SerialName("player_id") val playerId: String = "", val name: String = "")

@Serializable
data class RoyalCourt(
    @SerialName("realm_id") val realmId: String = "",
    val king: CourtKing? = null,
    @SerialName("is_king") val isKing: Boolean = false,
    val titles: List<CourtTitle> = emptyList(),
    @SerialName("my_title") val myTitle: String? = null
) {
    fun holder(t: RoyalTitle): CourtTitle? = titles.firstOrNull { it.title == t.name }
}
