package com.example.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/** Puts The Final Oath alerts in the phone's notification shade. */
object Notifier {
    /** Set by MainActivity: while the game is on screen we don't pop alerts the player can already see. */
    @Volatile
    var appInForeground: Boolean = false

    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val channels = listOf(
            NotificationChannel(AlertKind.ATTACKS.channelId, "Under attack", NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(AlertKind.PROGRESS.channelId, "Training & builds", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(AlertKind.MARCHES.channelId, "Marches & rallies", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(AlertKind.DRAGON.channelId, "Red Dragon", NotificationManager.IMPORTANCE_DEFAULT)
        )
        nm.createNotificationChannels(channels)
    }

    fun hasPermission(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Shows one alert if the player wants this kind and the game isn't open. */
    fun show(ctx: Context, kind: AlertKind, tag: String, title: String, text: String) {
        if (appInForeground || !NotificationPrefs.isOn(ctx, kind) || !hasPermission(ctx)) return
        ensureChannels(ctx)
        val open = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, kind.channelId)
            .setSmallIcon(R.drawable.ic_stat_crownfall)
            .setColor(0xFFD4A537.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(if (kind == AlertKind.ATTACKS) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(tag, 0, n)
        } catch (_: SecurityException) {
            // permission was withdrawn between the check and now
        }
    }
}
