package com.example.notify

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.example.data.BuildingType
import com.example.data.PlayerEmpire
import com.example.data.TroopType
import com.example.data.WorldMarch

/**
 * Keeps the phone's timed alerts in step with the game: training done, upgrade done, army arrived.
 * Lives inside the main screen; WorkManager fires the alerts even after the app is closed.
 */
@Composable
fun AlertTimers(empire: PlayerEmpire?, marches: List<WorldMarch>, myUid: String) {
    val ctx = LocalContext.current.applicationContext

    LaunchedEffect(Unit) {
        Notifier.ensureChannels(ctx)
        if (NotificationPrefs.isMasterOn(ctx)) AlertScheduler.startWatching(ctx)
    }

    if (empire == null) return

    // part 130: one alert per training building
    val queues = empire.trainQueues
    LaunchedEffect(queues) {
        AlertScheduler.cancel(ctx, "train")   // the old single-queue alert
        val now = System.currentTimeMillis()
        TroopType.entries.forEach { troop ->
            val q = queues.firstOrNull { it.troop == troop }
            if (q != null && q.endsAtMs > now) {
                AlertScheduler.scheduleTimer(
                    ctx, "train_${troop.name}", q.endsAtMs, AlertKind.PROGRESS,
                    "Troops ready",
                    "${q.qty} ${troop.displayName} have finished training. Muster them in.",
                )
            } else AlertScheduler.cancel(ctx, "train_${troop.name}")
        }
    }

    val buildKey = empire.activeBuildKey
    val buildEnds = empire.activeBuildEndsAtMs
    LaunchedEffect(buildKey, buildEnds) {
        val building = BuildingType.entries.firstOrNull { it.name == buildKey }
        if (building != null && buildEnds > System.currentTimeMillis()) {
            AlertScheduler.scheduleTimer(
                ctx, "build", buildEnds, AlertKind.PROGRESS,
                "Upgrade complete",
                "${building.displayName} reached level ${empire.buildingLevel(building) + 1}.",
            )
        } else {
            AlertScheduler.cancel(ctx, "build")
        }
    }

    val mine = marches.filter { it.ownerUid == myUid && it.status == "MARCHING" && it.arrivesAtEpochMs > 0L }
    LaunchedEffect(mine.joinToString { "${it.id}:${it.arrivesAtEpochMs}" }) {
        mine.forEach { m ->
            // A little after arrival, so the server has fought the battle and the alert can say how it went.
            AlertScheduler.scheduleTimer(
                ctx, "march-${m.id}", m.arrivesAtEpochMs + 40_000L, AlertKind.MARCHES,
                "Your army reached ${m.targetName.ifBlank { "its target" }}",
                "Open The Final Oath for the battle report.",
                marchId = m.id
            )
        }
    }
}
