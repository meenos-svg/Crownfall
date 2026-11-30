package com.example.data

import androidx.annotation.DrawableRes
import com.example.R

/** The painted lords a player can appear as on their profile. The server stores the key (players.lord_skin). */
enum class LordSkin(val title: String, val blurb: String, @DrawableRes val res: Int) {
    IRON_LORD("The Iron Lord", "Steel, fur and an oath sworn on the blade.", R.drawable.lord_hero);

    companion object {
        val DEFAULT = IRON_LORD
        /** Unknown keys (a lord this version of the app doesn't have yet) fall back to the Iron Lord. */
        fun of(key: String?): LordSkin = entries.firstOrNull { it.name == key } ?: DEFAULT
    }
}
