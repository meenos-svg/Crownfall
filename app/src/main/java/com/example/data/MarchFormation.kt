package com.example.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** How the server keeps one formation (players.march_formations, part 120). */
@Serializable
data class FormationRow(val name: String = "", val army: JsonObject = JsonObject(emptyMap()))

/** A saved march layout, I-V (part 120). */
data class MarchFormation(val slot: Int, val name: String, val army: Army) {
    /**
     * This formation out of what is home now: each type and tier capped by what you have
     * (a type saved without tiers takes your highest tiers first), then scaled down to the march cap.
     */
    fun fit(home: Army, cap: Long?): Army {
        var out = Army()
        TroopType.entries.forEach { t ->
            val want = army.tiers[t]
            if (!want.isNullOrEmpty()) {
                want.forEach { (tier, n) ->
                    val have = if (home.tiers.containsKey(t)) home.tier(t, tier) else if (tier == (home.tiersOf(t).firstOrNull() ?: tier)) home[t] else 0L
                    val take = minOf(n, have)
                    if (take > 0) out = out.withTier(t, tier, take)
                }
            } else if (army[t] > 0) {
                var left = minOf(army[t], home[t])
                val tiers = home.tiersOf(t)
                if (tiers.isEmpty()) { if (left > 0) out = out.with(t, left) }
                else tiers.forEach { tier -> val take = minOf(left, home.tier(t, tier)); if (take > 0) { out = out.withTier(t, tier, take); left -= take } }
            }
        }
        if (cap != null && cap > 0 && out.units > cap) out = out.scaled(((cap - 6).coerceAtLeast(1L).toDouble() / out.units).toFloat())   // rounding stays under the cap
        return out
    }

    companion object {
        val ROMAN = listOf("I", "II", "III", "IV", "V")
        fun label(slot: Int) = ROMAN.getOrElse(slot - 1) { slot.toString() }
    }
}
