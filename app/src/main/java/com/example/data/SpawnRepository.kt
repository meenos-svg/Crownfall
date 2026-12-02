package com.example.data

import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Unopened alliance chests and similar hunting state (my_hunting, part 57). */
data class HuntingState(val chests: Long = 0L)

/** Monsters, rally bosses and resource tiles on a realm's map (part 57). */
class SpawnRepository {
    private val client get() = SupabaseProvider.client

    /** Only what changed since the last check (part 84); the whole realm the first time or after an hour away. */
    fun observeSpawns(realmId: String): Flow<List<WorldSpawn>> = pollingFlowOf(TAG, 20_000L) {
        var since: String? = null
        val cache = LinkedHashMap<String, WorldSpawn>()
        suspend {
            val o = client.postgrest.rpc("map_spawns_since", buildJsonObject {
                put("p_realm", realmId); since?.let { put("p_since", it) }
            }).decodeAs<JsonObject>()
            if ((o["full"] as? JsonPrimitive)?.content == "true") cache.clear()
            (o["rows"] as? kotlinx.serialization.json.JsonArray).orEmpty().forEach { el ->
                runCatching { deltaJson.decodeFromJsonElement(WorldSpawn.serializer(), el) }.getOrNull()?.let { cache[it.id] = it }
            }
            (o["gone"] as? kotlinx.serialization.json.JsonArray).orEmpty().forEach { el -> cache.remove((el as? JsonPrimitive)?.content) }
            (o["now"] as? JsonPrimitive)?.content?.let { since = it }
            cache.values.toList()
        }
    }

    /** Alliance banners of a realm (part 67). */
    fun observeBanners(realmId: String): Flow<List<TurfBanner>> = pollingFlow(TAG, 30_000L) {
        client.from("alliance_banners").select { filter { eq("realm_id", realmId) }; limit(2000) }.decodeList<TurfBanner>()
    }

    suspend fun plantBanner(squareX: Long, squareY: Long): Result<Unit> = supabaseResult {
        client.postgrest.rpc("plant_banner", buildJsonObject {
            put("p_x", (squareX * SERVER_MAP_SCALE + SERVER_MAP_SCALE / 2).toInt()); put("p_y", (squareY * SERVER_MAP_SCALE + SERVER_MAP_SCALE / 2).toInt())
        }); GameSignals.poke(); Unit
    }

    suspend fun removeBanner(id: String): Result<Unit> = supabaseResult {
        client.postgrest.rpc("remove_banner", buildJsonObject { put("p_banner", id) }); GameSignals.poke(); Unit
    }

    suspend fun buildMine(squareX: Long, squareY: Long, resource: String): Result<Unit> = supabaseResult {
        client.postgrest.rpc("build_alliance_mine", buildJsonObject {
            put("p_x", (squareX * SERVER_MAP_SCALE + SERVER_MAP_SCALE / 2).toInt()); put("p_y", (squareY * SERVER_MAP_SCALE + SERVER_MAP_SCALE / 2).toInt())
            put("p_resource", resource)
        }); GameSignals.poke(); Unit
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
