package com.example.data

import androidx.annotation.DrawableRes
import com.example.R

/** The painted lords a player can appear as on their profile. The server stores the key (players.lord_skin). */
enum class LordSkin(val title: String, val blurb: String, @DrawableRes val res: Int) {
    IRON_LORD("The Iron Lord", "Steel, fur and an oath sworn on the blade.", R.drawable.lord_hero),
    LADY_SOVEREIGN("The Lady Sovereign", "Silver plate, a royal braid and a crown she earned.", R.drawable.lord_lady_sovereign),
    SHADOW_KNIGHT("The Shadow Knight", "Black steel, a quiet voice, and no wasted words.", R.drawable.lord_shadow_knight),
    OLD_WARLORD("The Old Warlord", "Every scar a siege. Every siege a victory.", R.drawable.lord_old_warlord),
    THORN_WARDEN("The Thorn Warden", "Holds the line in the greenwood and never yields it.", R.drawable.lord_thorn_warden),
    NORTH_JARL("The Jarl of the North", "Wolf on her shoulders, frost in her stare.", R.drawable.lord_north_jarl),
    DESERT_EMIR("The Desert Emir", "Gold scales and patience as deep as the dunes.", R.drawable.lord_desert_emir),
    RANGER_LORD("The Ranger Lord", "Rules from the saddle and the treeline, bow in hand.", R.drawable.lord_ranger);

    companion object {
        val DEFAULT = IRON_LORD
        /** Unknown keys (a lord this version of the app doesn't have yet) fall back to the Iron Lord. */
        fun of(key: String?): LordSkin = entries.firstOrNull { it.name == key } ?: DEFAULT
    }
}
