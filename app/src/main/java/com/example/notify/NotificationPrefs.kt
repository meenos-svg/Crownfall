package com.example.notify

import android.content.Context
import java.time.Instant

/** The four kinds of alert a player can switch on or off. */
enum class AlertKind(val key: String, val label: String, val description: String, val channelId: String) {
    ATTACKS("attacks", "Under attack", "Your kingdom, camp or alliance stronghold is hit", "cf_attacks"),
    PROGRESS("progress", "Training & builds", "Troops finished training, upgrades finished", "cf_progress"),
    MARCHES("marches", "Marches & rallies", "Your army reached its target, your alliance calls a War Rally", "cf_marches"),
    DRAGON("dragon", "Red Dragon", "A dragon lands in your realm or is slain", "cf_dragon")
}

/** Notification settings, kept on the phone. Everything is on until the player turns it off. */
object NotificationPrefs {
    private const val FILE = "crownfall_notifications"
    private const val KEY_MASTER = "master"
    private const val KEY_SINCE = "watch_since"

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun isMasterOn(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_MASTER, true)

    fun setMaster(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_MASTER, on).apply()
    }

    fun isOn(ctx: Context, kind: AlertKind): Boolean =
        isMasterOn(ctx) && prefs(ctx).getBoolean(kind.key, true)

    fun isKindOn(ctx: Context, kind: AlertKind): Boolean = prefs(ctx).getBoolean(kind.key, true)

    fun setKind(ctx: Context, kind: AlertKind, on: Boolean) {
        prefs(ctx).edit().putBoolean(kind.key, on).apply()
    }

    /** The moment the background check last looked for news. First run starts from now, so old news isn't replayed. */
    fun watchSince(ctx: Context): Instant {
        val raw = prefs(ctx).getString(KEY_SINCE, null)
        return raw?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: Instant.now().also { setWatchSince(ctx, it) }
    }

    fun setWatchSince(ctx: Context, at: Instant) {
        prefs(ctx).edit().putString(KEY_SINCE, at.toString()).apply()
    }
}
