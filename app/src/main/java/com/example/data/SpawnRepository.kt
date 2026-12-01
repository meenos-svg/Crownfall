package com.example.data

import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Unopened alliance chests and similar hunting state (my_hunting, part 57). */
data class HuntingState(val chests: Long = 0L)

/** Monsters, rally bosses and resource tiles on a realm's map (part 57). */
class SpawnRepository {
    private val client get() = SupabaseProvider.client

    fun observeSpawns(realmId: String): Flow<List<WorldSpawn>> = pollingFlow(TAG, 20_000L) {
        client.from("world_spawns").select {
            filter { eq("realm_id", realmId) }
            limit(1000)
        }.decodeList<WorldSpawn>()
    }

    fun observeHunting(): Flow<HuntingState> = pollingFlow(TAG, 30_000L) {
        val o = client.postgrest.rpc("my_hunting").decodeAs<JsonObject>()
        HuntingState(chests = (o["chests"] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L)
    }

    /** Opens every waiting alliance chest; returns how many. */
    suspend fun openChests(): Result<Long> = supabaseResult {
        val o = client.postgrest.rpc("open_alliance_chests").decodeAs<JsonObject>()
        GameSignals.poke()
        (o["chests"] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L
    }

    private companion object { const val TAG = "SpawnRepository" }
}
