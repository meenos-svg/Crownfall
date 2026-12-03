package com.example.data

import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

@Serializable
private data class MarchOwner(
    val username: String = "",
    @SerialName("alliance_id") val allianceId: String? = null
)

@Serializable
private data class MarchRow(
    val id: String = "",
    @SerialName("player_id") val playerId: String = "",
    @SerialName("realm_id") val realmId: String = "",
    @SerialName("march_type") val marchType: String = "RAID",
    @SerialName("target_type") val targetType: String = "BASTION",
    @SerialName("target_id") val targetId: String? = null,
    @SerialName("rally_id") val rallyId: String? = null,
    @SerialName("start_x") val startX: Int = 0,
    @SerialName("start_y") val startY: Int = 0,
    @SerialName("target_x") val targetX: Int = 0,
    @SerialName("target_y") val targetY: Int = 0,
    @SerialName("departed_at") val departedAt: String? = null,
    @SerialName("arrives_at") val arrivesAt: String? = null,
    @SerialName("troops_json") val troops: JsonObject? = null,
    @SerialName("troop_power") val troopPower: Long = 0,
    val status: String = "MARCHING",
    val players: MarchOwner? = null
)

@Serializable
private data class IdName(val id: String = "", val username: String = "")

@Serializable
private data class IdOnly(val id: String = "")

/** The phone's clock said the army had arrived, but the server hasn't reached that moment yet. */
class MarchStillMarching : Exception("Army still on the way")

@Serializable
private data class TagOnly(val tag: String = "")

@Serializable
private data class BattleRow(
    val id: String = "",
    @SerialName("realm_id") val realmId: String = "",
    @SerialName("battle_type") val battleType: String = "RAID",
    @SerialName("attacker_id") val attackerId: String? = null,
    @SerialName("attacker_name") val attackerName: String = "",
    @SerialName("attacker_alliance_id") val attackerAllianceId: String? = null,
    @SerialName("defender_id") val defenderId: String? = null,
    @SerialName("defender_name") val defenderName: String = "",
    @SerialName("defender_kind") val defenderKind: String = "PLAYER",
    val victory: Boolean = false,
    @SerialName("attacker_power") val attackerPower: Long = 0,
    @SerialName("defender_power") val defenderPower: Long = 0,
    @SerialName("attacker_losses") val attackerLosses: Long = 0,
    @SerialName("defender_losses") val defenderLosses: Long = 0,
    @SerialName("loot_food") val lootFood: Long = 0,
    @SerialName("loot_timber") val lootTimber: Long = 0,
    @SerialName("loot_stone") val lootStone: Long = 0,
    @SerialName("loot_gold") val lootGold: Long = 0,
    @SerialName("counter_pct") val counterPct: Int = 0,
    @SerialName("attacker_wounded") val attackerWounded: Long = 0,
    @SerialName("defender_wounded") val defenderWounded: Long = 0,
    @SerialName("traps_lost") val trapsLost: Long = 0,
    val details: kotlinx.serialization.json.JsonObject = kotlinx.serialization.json.JsonObject(emptyMap()),
    @SerialName("created_at") val createdAt: String? = null,
    val att: TagOnly? = null,
    val def: TagOnly? = null
)

private const val BATTLE_COLUMNS =
    "*, att:alliances!battle_logs_attacker_alliance_id_fkey(tag), def:alliances!battle_logs_defender_alliance_id_fkey(tag)"

/**
 * Marches, raids and battles live in Supabase. The server takes troops when an
 * army leaves, fights the battle when it arrives and brings survivors and loot
 * home. Any player's app asks the server to settle battles that are due, so a
 * raid still lands while the attacker is offline.
 */
class WorldWarRepository(
    @Suppress("unused") private val db: Any? = null,
    @Suppress("unused") private val auth: Any? = null
) {
    private val client get() = SupabaseProvider.client
    private val myUid: String get() = client.auth.currentUserOrNull()?.id.orEmpty()

    /** Marches on the move. Only what changed since the last check (part 84); everything the first time. */
    fun observeActiveMarches(): Flow<List<WorldMarch>> = pollingFlowOf(TAG, 5_000L) {
        var since: String? = null
        val cache = LinkedHashMap<String, MarchRow>()
        val names = HashMap<String, String>()
        suspend {
            runCatching { client.postgrest.rpc("resolve_due_battles") }
            val o = client.postgrest.rpc("marches_since", buildJsonObject { since?.let { put("p_since", it) } }).decodeAs<JsonObject>()
            if ((o["full"] as? kotlinx.serialization.json.JsonPrimitive)?.content == "true") cache.clear()
            (o["rows"] as? kotlinx.serialization.json.JsonArray).orEmpty().forEach { el ->
                runCatching { deltaJson.decodeFromJsonElement(MarchRow.serializer(), el) }.getOrNull()?.let { cache[it.id] = it }
            }
            (o["ended"] as? kotlinx.serialization.json.JsonArray).orEmpty().forEach { el -> cache.remove((el as? kotlinx.serialization.json.JsonPrimitive)?.content) }
            (o["now"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.let { since = it }
            val rows = cache.values.filter { it.status == "MARCHING" }.sortedBy { it.arrivesAt.orEmpty() }

            val missing = rows.filter { it.targetType == "KINGDOM" }.mapNotNull { it.targetId }.distinct().filter { it !in names }
            if (missing.isNotEmpty())
                client.from("players").select(Columns.list("id", "username")) {
                    filter { isIn("id", missing) }
                }.decodeList<IdName>().forEach { names[it.id] = it.username }
            val kingdomNames: Map<String, String> = names
        rows.map { m ->
            val targetId = m.targetId.orEmpty()
            val targetName = when (m.targetType) {
                "KINGDOM" -> kingdomNames[targetId] ?: "Rival Kingdom"
                else -> GameCatalog.worldNpcNodes.firstOrNull { it.id == targetId }?.name ?: "Unknown"
            }
            WorldMarch(
                id = m.id,
                ownerUid = m.playerId,
                realmId = m.realmId,
                ownerName = m.players?.username.orEmpty(),
                allianceId = m.players?.allianceId.orEmpty(),
                allianceTag = "",
                marchType = m.marchType,
                targetType = m.targetType,
                targetId = targetId,
                targetName = targetName,
                fromX = (m.startX / SERVER_MAP_SCALE).toLong(),
                fromY = (m.startY / SERVER_MAP_SCALE).toLong(),
                toX = (m.targetX / SERVER_MAP_SCALE).toLong(),
                toY = (m.targetY / SERVER_MAP_SCALE).toLong(),
                troopPower = m.troopPower,
                infantrySent = m.troops.count("infantry"),
                cavalrySent = m.troops.count("cavalry"),
                archersSent = m.troops.count("archers"),
                siegeSent = m.troops.count("siege"),
                departedAtEpochMs = m.departedAt.toEpochMs(),
                arrivesAtEpochMs = m.arrivesAt.toEpochMs(),
                status = m.status
            )
        }
        }
    }

    /** The 50 newest reports; after the first load only newer ones are fetched (part 84), with a full refresh every 5 minutes. */
    fun observeBattleLogs(): Flow<List<BattleLog>> = pollingFlowOf(TAG, 10_000L) {
        val cache = LinkedHashMap<String, BattleRow>()
        var polls = 0
        suspend {
            val me = myUid
            val newest = cache.values.mapNotNull { it.createdAt }.maxOrNull()
            val full = newest == null || polls++ % 30 == 0
            val fresh = client.from("battle_logs").select(Columns.raw(BATTLE_COLUMNS)) {
                if (!full) filter { gt("created_at", isoMinus(newest!!, 30)) }
                order("created_at", Order.DESCENDING)
                limit(50)
            }.decodeList<BattleRow>()
            if (full) cache.clear()
            fresh.forEach { cache[it.id] = it }
            val keep = cache.values.sortedByDescending { it.createdAt.orEmpty() }.take(50)
            cache.keys.retainAll(keep.map { it.id }.toSet())
            keep.map { it.toBattleLog(me) }
        }
    }

    suspend fun dispatchMarch(
        empire: PlayerEmpire,
        alliance: Alliance?,
        marchType: String,
        targetType: String,
        targetId: String,
        targetName: String,
        toX: Long,
        toY: Long,
        army: Army,
        fromCamp: Boolean = false,
        hits: Int = 1,
        heroes: List<String>? = null
    ): Result<Unit> = supabaseResult {
        val id = client.postgrest.rpc("dispatch_march", buildJsonObject {
            put("p_type", marchType)
            put("p_target_type", targetType)
            put("p_target_id", targetId)
            put("p_troops", army.toJson())
            put("p_from_camp", fromCamp)
        }).decodeAs<String>()
        if (hits > 1 && targetType == "MONSTER" && id.isNotBlank())   // VIP 3 multi-hit (part 74)
            client.postgrest.rpc("set_march_hits", buildJsonObject { put("p_march", id); put("p_hits", hits) })
        if (heroes != null && id.isNotBlank())   // heroes picked on the Dispatch screen (part 78)
            client.postgrest.rpc("assign_march_heroes", buildJsonObject {
                put("p_march", id); put("p_heroes", kotlinx.serialization.json.JsonArray(heroes.map { kotlinx.serialization.json.JsonPrimitive(it) }))
            })
        GameSignals.poke()
    }

    /** VIP 2: a tile gatherer comes home now with its share of the load (part 74). Returns that share in %. */
    suspend fun instantReturn(march: WorldMarch): Result<Int> = supabaseResult {
        val r = client.postgrest.rpc("vip_instant_return", buildJsonObject { put("p_march", march.id) }).decodeAs<kotlinx.serialization.json.JsonObject>()
        GameSignals.poke()
        (r["share"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.toInt() ?: 0
    }

    suspend fun recallMarch(empire: PlayerEmpire, march: WorldMarch): Result<Unit> = supabaseResult {
        client.postgrest.rpc("recall_march", buildJsonObject { put("p_march", march.id) })
        GameSignals.poke()
    }

    /** Hurry a marching army: FAST cuts 25% of the time left, FASTER 50%. Paid with a Pace item, 60m speed-ups or Gems (part 119). */
    suspend fun speedupMarch(march: WorldMarch, pace: String): Result<Unit> = supabaseResult {
        client.postgrest.rpc("speedup_march", buildJsonObject { put("p_march", march.id); put("p_pace", pace) })
        GameSignals.poke()
    }

    /** Asks the server to settle anything due, then returns this march's battle report. */
    suspend fun resolveMarch(
        empire: PlayerEmpire,
        alliance: Alliance?,
        march: WorldMarch,
        targetKingdom: RealmKingdom?
    ): Result<BattleLog> = supabaseResult {
        client.postgrest.rpc("resolve_due_battles")
        GameSignals.poke()
        val row = client.from("battle_logs").select(Columns.raw(BATTLE_COLUMNS)) {
            filter { eq("march_id", march.id) }
            limit(1)
        }.decodeList<BattleRow>().firstOrNull()
        if (row == null) {
            val stillMarching = client.from("marches").select(Columns.list("id")) {
                filter {
                    eq("id", march.id)
                    eq("status", "MARCHING")
                }
            }.decodeList<IdOnly>().isNotEmpty()
            if (stillMarching) throw MarchStillMarching()
            error("Your army reached ${march.targetName} but turned back.")
        }
        row.toBattleLog(myUid)
    }

    private companion object {
        const val TAG = "WorldWarRepository"
    }
}

private fun JsonObject?.count(key: String): Long =
    this?.get(key)?.jsonPrimitive?.longOrNull ?: 0L

/** Reports are written from the attacker's side; a defender sees the battle flipped. */
private fun BattleRow.toBattleLog(me: String): BattleLog {
    val iDefended = me.isNotBlank() && defenderId == me && attackerId != me
    val defenderTag = def?.tag ?: when (defenderKind) {
        "BASTION" -> "NPC"
        "RESOURCE" -> "NODE"
        "DRAGON" -> "DRAGON"
        "WYRM" -> "WYRM"
        else -> ""
    }
    return BattleLog(
        id = id,
        realmId = realmId,
        attackerUid = attackerId.orEmpty(),
        attackerName = attackerName,
        attackerTag = att?.tag.orEmpty(),
        defenderUid = defenderId.orEmpty(),
        defenderName = defenderName,
        defenderTag = defenderTag,
        battleType = if (iDefended) "DEFENSE" else battleType,
        victory = if (iDefended) !victory else victory,
        attackerPower = attackerPower,
        defenderPower = defenderPower,
        troopsLost = if (iDefended) defenderLosses else attackerLosses,
        lootFood = if (iDefended) 0L else lootFood,
        lootTimber = if (iDefended) 0L else lootTimber,
        lootStone = if (iDefended) 0L else lootStone,
        lootGold = if (iDefended) 0L else lootGold,
        counterPct = if (iDefended) -counterPct else counterPct,
        troopsWounded = if (iDefended) defenderWounded else attackerWounded,
        trapsLost = trapsLost,
        allianceId = attackerAllianceId.orEmpty(),
        createdAt = createdAt.toTimestamp(),
        attackerWon = victory,
        attackerLosses = attackerLosses,
        defenderLosses = defenderLosses,
        attackerWounded = attackerWounded,
        defenderWounded = defenderWounded,
        details = details
    )
}
