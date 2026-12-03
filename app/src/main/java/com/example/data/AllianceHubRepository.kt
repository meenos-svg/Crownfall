package com.example.data

import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** One line of the alliance's recent battle feed. */
@Serializable
data class AllianceActivity(
    val at: String? = null,
    val type: String = "",
    val kind: String? = null,
    val attacker: String = "",
    val defender: String = "",
    val victory: Boolean = false,
    @SerialName("ours_attacking") val oursAttacking: Boolean = false
) {
    /** Did this go our way? */
    val good: Boolean get() = if (oursAttacking) victory else !victory
}

@Serializable
data class AllianceTechLevels(val march: Int = 0, val yield: Int = 0, val attack: Int = 0, val defense: Int = 0)

@Serializable
data class AllianceOverview(
    val id: String = "",
    val name: String = "",
    val tag: String = "",
    val motto: String = "",
    val crest: String = "CRIMSON",
    @SerialName("realm_name") val realmName: String? = null,
    @SerialName("open_join") val openJoin: Boolean = true,
    @SerialName("min_power") val minPower: Long = 0,
    @SerialName("created_at") val createdAt: String? = null,
    val announcement: String = "",
    @SerialName("announcement_by") val announcementBy: String? = null,
    @SerialName("announcement_at") val announcementAt: String? = null,
    val leader: String? = null,
    val members: Int = 0,
    val power: Long = 0,
    @SerialName("rank_global") val rankGlobal: Int = 0,
    @SerialName("rank_realm") val rankRealm: Int = 0,
    val landmarks: List<String> = emptyList(),
    val strongholds: Int = 0,
    @SerialName("dragon_damage") val dragonDamage: Long = 0,
    @SerialName("dragon_kills") val dragonKills: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val tech: AllianceTechLevels = AllianceTechLevels(),
    val activity: List<AllianceActivity> = emptyList()
)

/** An alliance teleport invite waiting for me (part 126). x, y are map squares. */
@Serializable
data class TeleportInvite(
    val id: String = "",
    val inviter: String = "",
    val x: Int = 0,
    val y: Int = 0,
    @SerialName("expires_at") val expiresAt: String? = null
)

@Serializable
data class AllianceMemberInfo(
    val id: String = "",
    val name: String = "",
    val avatar: String = "crest:1",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val role: String = "MEMBER",
    /** 5 = leader, 4 = officer, 3..1 = members. */
    val rank: Int = 1,
    val power: Long = 0,
    @SerialName("keep_level") val keepLevel: Int = 1,
    @SerialName("is_bot") val isBot: Boolean = false,
    @SerialName("last_seen_at") val lastSeenAt: String? = null,
    @SerialName("joined_at") val joinedAt: String? = null,
    @SerialName("aid_given") val aidGiven: Long = 0,
    @SerialName("tech_given") val techGiven: Int = 0,
    val rallies: Int = 0,
    @SerialName("dragon_damage") val dragonDamage: Long = 0
) {
    val lastSeenMs: Long get() = lastSeenAt.toEpochMs()
}

@Serializable
data class LeaderboardAlliance(
    val id: String = "",
    val name: String = "",
    val tag: String = "",
    val crest: String = "CRIMSON",
    @SerialName("realm_id") val realmId: String = "",
    @SerialName("realm_name") val realmName: String = "",
    val members: Int = 0,
    val power: Long = 0,
    @SerialName("open_join") val openJoin: Boolean = true,
    val landmarks: Int = 0,
    @SerialName("dragon_kills") val dragonKills: Int = 0
)

@Serializable
data class ApplicantInfo(
    val username: String = "",
    val power: Long = 0,
    val avatar: String = "crest:1",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("keep_level") val keepLevel: Int = 1
)

@Serializable
data class AllianceApplication(
    val id: String = "",
    @SerialName("alliance_id") val allianceId: String = "",
    @SerialName("player_id") val playerId: String = "",
    val message: String = "",
    val status: String = "PENDING",
    @SerialName("created_at") val createdAt: String? = null,
    val players: ApplicantInfo? = null
)

/** Alliance overview, member stats, rankings, ranks, settings and join requests. */
class AllianceHubRepository {
    private val client get() = SupabaseProvider.client

    private suspend fun rpc(name: String, params: kotlinx.serialization.json.JsonObject) =
        client.postgrest.rpc(name, params)

    fun observeOverview(allianceId: String): Flow<AllianceOverview?> = pollingFlow(TAG, 15_000L) {
        rpc("alliance_overview", buildJsonObject { put("p_alliance", allianceId) }).decodeAs<AllianceOverview?>()
    }

    fun observeMembers(allianceId: String): Flow<List<AllianceMemberInfo>> = pollingFlow(TAG, 15_000L) {
        rpc("alliance_members", buildJsonObject { put("p_alliance", allianceId) }).decodeAs<List<AllianceMemberInfo>>()
    }

    /** Pending join requests to your alliance (only R4/R5 can answer them). */
    fun observeApplications(allianceId: String): Flow<List<AllianceApplication>> = pollingFlow(TAG, 15_000L) {
        client.from("alliance_applications").select(
            Columns.raw("id, alliance_id, player_id, message, status, created_at, players(username, power, avatar, avatar_url, keep_level)")
        ) {
            filter { eq("alliance_id", allianceId); eq("status", "PENDING") }
            order("created_at", Order.ASCENDING)
        }.decodeList<AllianceApplication>()
    }

    /** Your own waiting requests, while you're not in an alliance. */
    fun observeMyApplications(userId: String): Flow<List<AllianceApplication>> = pollingFlow(TAG, 15_000L) {
        client.from("alliance_applications").select(
            Columns.raw("id, alliance_id, player_id, message, status, created_at")
        ) {
            filter { eq("player_id", userId); eq("status", "PENDING") }
        }.decodeList<AllianceApplication>()
    }

    suspend fun leaderboard(realmId: String?): Result<List<LeaderboardAlliance>> = supabaseResult {
        rpc("alliance_leaderboard", buildJsonObject { if (realmId != null) put("p_realm", realmId) })
            .decodeAs<List<LeaderboardAlliance>>()
    }

    /** Name, tag, motto, crest, Open to all / Ask to join and the power needed to join (part 122). */
    suspend fun updateAlliance(name: String, tag: String, motto: String, crest: String, openJoin: Boolean, minPower: Long): Result<Unit> = supabaseResult {
        rpc("update_alliance_settings", buildJsonObject {
            put("p_name", name); put("p_tag", tag); put("p_motto", motto); put("p_crest", crest)
            put("p_open", openJoin); put("p_min_power", minPower)
        })
        GameSignals.poke()
    }

    /** R4/R5: invite a member to the open square (x, y) (part 126). */
    suspend fun sendTeleportInvite(playerId: String, x: Long, y: Long): Result<Unit> = supabaseResult {
        rpc("send_teleport_invite", buildJsonObject { put("p_target", playerId); put("p_x", x); put("p_y", y) })
        Unit
    }

    suspend fun myTeleportInvites(): Result<List<TeleportInvite>> = supabaseResult {
        rpc("my_teleport_invites", buildJsonObject { }).decodeAs<List<TeleportInvite>>()
    }

    suspend fun setAnnouncement(text: String): Result<Unit> = supabaseResult {
        rpc("set_announcement", buildJsonObject { put("p_text", text) })
        GameSignals.poke()
    }

    suspend fun setMemberRank(playerId: String, rank: Int): Result<Unit> = supabaseResult {
        rpc("set_member_rank", buildJsonObject { put("p_target", playerId); put("p_rank", rank) })
        GameSignals.poke()
    }

    suspend fun apply(allianceId: String, message: String): Result<Unit> = supabaseResult {
        rpc("apply_to_alliance", buildJsonObject { put("p_alliance", allianceId); put("p_message", message) })
        GameSignals.poke()
    }

    suspend fun cancelApplication(applicationId: String): Result<Unit> = supabaseResult {
        rpc("cancel_application", buildJsonObject { put("p_application", applicationId) })
        GameSignals.poke()
    }

    suspend fun respond(applicationId: String, accept: Boolean): Result<Unit> = supabaseResult {
        rpc("respond_application", buildJsonObject { put("p_application", applicationId); put("p_accept", accept) })
        GameSignals.poke()
    }

    private companion object {
        const val TAG = "AllianceHub"
    }
}
