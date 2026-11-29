package com.example.notify

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.SupabaseProvider
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.util.concurrent.TimeUnit

private const val TAG = "CrownfallAlerts"

/** Schedules alerts. Timers (training, builds, march arrivals) fire at a set moment; the watch runs every ~15 minutes. */
object AlertScheduler {
    private const val WATCH = "crownfall-watch"

    fun scheduleTimer(
        ctx: Context, name: String, atEpochMs: Long, kind: AlertKind,
        title: String, text: String, marchId: String? = null
    ) {
        val delay = (atEpochMs - System.currentTimeMillis()).coerceAtLeast(0L)
        val req = OneTimeWorkRequestBuilder<TimerAlertWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf("kind" to kind.name, "title" to title, "text" to text, "march" to marchId, "tag" to name))
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, req)
    }

    fun cancel(ctx: Context, name: String) {
        WorkManager.getInstance(ctx).cancelUniqueWork(name)
    }

    fun startWatching(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<WatchWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(WATCH, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun stopWatching(ctx: Context) {
        WorkManager.getInstance(ctx).cancelUniqueWork(WATCH)
    }
}

/** Fires one timed alert. For a march, it first looks up how the battle went. */
class TimerAlertWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val kind = runCatching { AlertKind.valueOf(inputData.getString("kind").orEmpty()) }.getOrNull() ?: return Result.success()
        var title = inputData.getString("title").orEmpty()
        var text = inputData.getString("text").orEmpty()
        val tag = inputData.getString("tag") ?: "timer"
        val marchId = inputData.getString("march")
        if (marchId != null) {
            val outcome = runCatching { marchOutcome(marchId) }.onFailure { Log.w(TAG, "march lookup failed", it) }.getOrNull()
            when {
                outcome == null -> Unit                         // offline: send the plain "arrived" alert
                outcome.recalled -> return Result.success()     // player called it back; nothing to say
                outcome.title != null -> { title = outcome.title; text = outcome.text.orEmpty() }
            }
        }
        Notifier.show(applicationContext, kind, tag, title, text)
        return Result.success()
    }

    private class Outcome(val recalled: Boolean, val title: String? = null, val text: String? = null)

    private suspend fun marchOutcome(marchId: String): Outcome? {
        val client = SupabaseProvider.client
        client.auth.awaitInitialization()
        if (client.auth.currentUserOrNull() == null) return null
        val m = client.from("marches").select { filter { eq("id", marchId) } }.decodeSingleOrNull<MarchRow>() ?: return null
        if (m.status == "RECALLED") return Outcome(recalled = true)
        val log = client.from("battle_logs").select {
            filter { eq("march_id", marchId) }
            limit(1)
        }.decodeSingleOrNull<LogRow>() ?: return Outcome(false)
        val target = log.defenderName
        return when {
            m.marchType == "REINFORCE" -> Outcome(false, "Reinforcements arrived", "Your troops reached $target.")
            log.defenderKind == "DRAGON" -> Outcome(false,
                if (log.victory) "You slew $target!" else "You struck $target",
                if (log.victory) "Your army landed the killing blow. Claim your share of the hoard!"
                else "Your army dealt ${log.defenderLosses} damage. Some troops were burned.")
            log.victory -> Outcome(false, "Victory at $target", "Your army won. ${log.attackerLosses} troops lost.")
            else -> Outcome(false, "Defeat at $target", "Your army was beaten back. ${log.attackerLosses} troops lost.")
        }
    }
}

/** Every ~15 minutes: were you attacked, did your alliance call a rally, did a dragon land or fall? */
class WatchWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (!NotificationPrefs.isMasterOn(ctx)) return Result.success()
        return try {
            val client = SupabaseProvider.client
            client.auth.awaitInitialization()
            val me = client.auth.currentUserOrNull()?.id ?: return Result.success()
            val since = NotificationPrefs.watchSince(ctx)
            val checkedAt = Instant.now()
            val sinceIso = since.toString()

            val player = client.from("players").select(io.github.jan.supabase.postgrest.query.Columns.list("alliance_id", "home_realm_id")) { filter { eq("id", me) } }.decodeSingleOrNull<MeRow>()
                ?: return Result.success()

            // Attacks on you (kingdom or camp)
            val hits = client.from("battle_logs").select {
                filter { eq("defender_id", me); gt("created_at", sinceIso) }
                order("created_at", Order.DESCENDING)
                limit(20)
            }.decodeList<LogRow>().filter { it.attackerId != me }
            if (hits.isNotEmpty()) {
                val lost = hits.count { it.victory }   // victory is the attacker's
                val first = hits.first()
                val text = if (hits.size == 1) {
                    if (first.victory) "${first.attackerName} broke through your defences and looted your stores."
                    else "${first.attackerName} attacked, but your defenders held."
                } else {
                    "${hits.size} attacks since you last looked; $lost got through. Latest: ${first.attackerName}."
                }
                Notifier.show(ctx, AlertKind.ATTACKS, "attack", "Your kingdom is under attack!", text)
            }

            val ally = player.allianceId
            if (ally != null) {
                // Attacks on your alliance's strongholds
                val sieges = client.from("battle_logs").select {
                    filter {
                        eq("defender_alliance_id", ally); gt("created_at", sinceIso)
                    }
                    order("created_at", Order.DESCENDING)
                    limit(20)
                }.decodeList<LogRow>().filter { it.strongholdId != null && it.defenderId != me && it.attackerAllianceId != ally }
                sieges.firstOrNull()?.let {
                    Notifier.show(ctx, AlertKind.ATTACKS, "siege", "Stronghold under siege!",
                        "${it.attackerName} is attacking ${it.defenderName}. Send reinforcements!")
                }

                // War Rallies called by alliance mates
                val rallies = client.from("rallies").select {
                    filter { eq("alliance_id", ally); gt("created_at", sinceIso); neq("leader_id", me) }
                    order("created_at", Order.DESCENDING)
                    limit(5)
                }.decodeList<RallyRow>()
                rallies.firstOrNull()?.let {
                    val open = it.status == "GATHERING"
                    Notifier.show(ctx, AlertKind.MARCHES, "rally", "War Rally against ${it.targetName}!",
                        if (open) "Your alliance is gathering. Join before it marches!"
                        else "Your alliance rallied while you were away.")
                }
            }

            // The Red Dragon in your realm
            val realm = player.homeRealmId
            if (realm != null) {
                val landed = client.from("dragons").select {
                    filter { eq("realm_id", realm); gt("spawned_at", sinceIso) }
                    limit(1)
                }.decodeList<DragonRow>()
                landed.firstOrNull()?.let {
                    Notifier.show(ctx, AlertKind.DRAGON, "dragon", "The Red Dragon has landed!",
                        "${it.name} (level ${it.level}) is at (${it.mapX}, ${it.mapY}). Strike it for a share of its hoard.")
                }
                val slain = client.from("dragons").select {
                    filter { eq("realm_id", realm); eq("status", "SLAIN"); gt("ended_at", sinceIso) }
                    limit(1)
                }.decodeList<DragonRow>()
                slain.firstOrNull()?.let {
                    Notifier.show(ctx, AlertKind.DRAGON, "dragon-slain", "${it.name} has fallen",
                        "${it.slainByName ?: "A lord"} struck the killing blow. The hoard has been shared out.")
                }
            }

            NotificationPrefs.setWatchSince(ctx, checkedAt)
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "watch failed", e)
            Result.retry()
        }
    }
}

@Serializable
private data class MeRow(
    @SerialName("alliance_id") val allianceId: String? = null,
    @SerialName("home_realm_id") val homeRealmId: String? = null
)

@Serializable
private data class MarchRow(
    val status: String = "",
    @SerialName("march_type") val marchType: String = ""
)

@Serializable
private data class LogRow(
    @SerialName("attacker_id") val attackerId: String? = null,
    @SerialName("attacker_name") val attackerName: String = "A lord",
    @SerialName("attacker_alliance_id") val attackerAllianceId: String? = null,
    @SerialName("defender_id") val defenderId: String? = null,
    @SerialName("defender_name") val defenderName: String = "the target",
    @SerialName("defender_kind") val defenderKind: String? = null,
    @SerialName("stronghold_id") val strongholdId: String? = null,
    val victory: Boolean = false,
    @SerialName("attacker_losses") val attackerLosses: Long = 0,
    @SerialName("defender_losses") val defenderLosses: Long = 0
)

@Serializable
private data class RallyRow(
    @SerialName("target_name") val targetName: String = "",
    val status: String = ""
)

@Serializable
private data class DragonRow(
    val name: String = "The Red Dragon",
    val level: Int = 1,
    @SerialName("map_x") val mapX: Int = 0,
    @SerialName("map_y") val mapY: Int = 0,
    @SerialName("slain_by_name") val slainByName: String? = null
)
