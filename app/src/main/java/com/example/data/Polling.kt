package com.example.data

import android.util.Log
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull

/** Asks every polling flow (alliances, chat, marches, battles, own empire) to refresh now. */
object GameSignals {
    val refresh = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    fun poke() { refresh.tryEmit(Unit) }
}

/** Fetch immediately, then again every [intervalMs] or whenever something pokes [GameSignals]. */
fun <T> pollingFlow(tag: String, intervalMs: Long, fetch: suspend () -> T): Flow<T> = channelFlow {
    while (isActive) {
        runCatching { fetch() }
            .onSuccess { send(it) }
            .onFailure { Log.w(tag, "Refresh failed", it) }
        withTimeoutOrNull(intervalMs) { GameSignals.refresh.first() }
    }
}

/**
 * Like [pollingFlow], but each collector gets its own fetch from [makeFetch], so the fetch can keep state between
 * polls (part 84: "only what changed since my last check").
 */
fun <T> pollingFlowOf(tag: String, intervalMs: Long, makeFetch: () -> (suspend () -> T)): Flow<T> = channelFlow {
    val fetch = makeFetch()
    while (isActive) {
        runCatching { fetch() }
            .onSuccess { send(it) }
            .onFailure { Log.w(tag, "Refresh failed", it) }
        withTimeoutOrNull(intervalMs) { GameSignals.refresh.first() }
    }
}

/** Lenient JSON for rows that come back inside RPC results (part 84). */
val deltaJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; coerceInputValues = true }

/** An ISO time [secs] seconds before [iso] (overlap so rows committed a little late are not missed). */
fun isoMinus(iso: String, secs: Long): String = runCatching {
    java.time.OffsetDateTime.parse(iso).minusSeconds(secs).toString()
}.getOrElse { iso }
