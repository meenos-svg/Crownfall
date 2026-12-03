package com.example.notify

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** On-screen settings, kept on the phone. The attack edge glow is on until the player turns it off. */
object DisplayPrefs {
    private const val FILE = "crownfall_display"
    private const val KEY_ATTACK_EDGE = "attack_edge"

    private val attackEdge = MutableStateFlow<Boolean?>(null)

    /** Live value for Compose: changes show at once everywhere. */
    fun attackEdge(ctx: Context): StateFlow<Boolean?> {
        if (attackEdge.value == null) attackEdge.value = prefs(ctx).getBoolean(KEY_ATTACK_EDGE, true)
        return attackEdge
    }

    fun setAttackEdge(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_ATTACK_EDGE, on).apply()
        attackEdge.value = on
    }

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
