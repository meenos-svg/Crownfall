package com.example.data

import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The four chat tabs. Rooms are private group chats. */
enum class ChatTab(val label: String) { WORLD("World"), KINGDOM("Kingdom"), ALLIANCE("Alliance"), ROOMS("Rooms") }

@Serializable
data class ChatMessageRow(
    val id: String = "",
    val channel: String = "WORLD",
    @SerialName("realm_id") val realmId: String? = null,
    @SerialName("room_id") val roomId: String? = null,
    @SerialName("sender_id") val senderId: String? = null,
    @SerialName("sender_name") val senderName: String = "",
    @SerialName("sender_tag") val senderTag: String? = null,
    @SerialName("sender_avatar") val senderAvatar: String? = null,
    @SerialName("sender_vip") val senderVip: Int = 0,
    val kind: String = "CHAT",
    val body: String = "",
    @SerialName("created_at") val createdAt: String? = null
)

/** One line in any chat tab (alliance messages are converted to this too). */
data class ChatLine(
    val id: String,
    val senderId: String?,
    val name: String,
    val tag: String?,
    val avatar: String,
    val vip: Int,
    val body: String,
    val system: Boolean,
    val atMs: Long
)

fun ChatMessageRow.toLine() = ChatLine(id, senderId, senderName, senderTag, senderAvatar ?: "crest:1", senderVip, body, kind == "SYSTEM", createdAt.toEpochMs())

@Serializable
data class ChatPerson(
    val id: String = "",
    val username: String = "",
    val avatar: String? = null,
    val power: Long = 0,
    @SerialName("last_seen_at") val lastSeenAt: String? = null
)

@Serializable
data class ChatRoom(
    val id: String = "",
    val name: String = "",
    @SerialName("owner_id") val ownerId: String? = null,
    val members: List<ChatPerson> = emptyList(),
    @SerialName("last_body") val lastBody: String? = null,
    @SerialName("last_at") val lastAt: String? = null,
    val unread: Int = 0
)

@Serializable
data class ChatSocial(
    val friends: List<ChatPerson> = emptyList(),
    val incoming: List<ChatPerson> = emptyList(),
    val outgoing: List<ChatPerson> = emptyList(),
    val blocked: List<ChatPerson> = emptyList()
)

object ChatRules {
    const val MAX_BODY = 300
    const val MAX_ROOM = 30

    /** Names typed as "Ann, Bo,  Cy" → [Ann, Bo, Cy] (no blanks, no repeats, case-insensitive). */
    fun parseNames(text: String): List<String> =
        text.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

    /** Lines without anything from lords you've blocked. */
    fun visible(lines: List<ChatLine>, blocked: Set<String>): List<ChatLine> =
        if (blocked.isEmpty()) lines else lines.filter { it.senderId == null || it.senderId !in blocked }
}

class ChatRepository {
    private val client get() = SupabaseProvider.client

    /** Newest 80 lines of a channel, oldest first. */
    suspend fun messages(tab: ChatTab, realmId: String, roomId: String?): Result<List<ChatLine>> = supabaseResult {
        client.from("chat_messages").select {
            filter {
                when (tab) {
                    ChatTab.WORLD -> eq("channel", "WORLD")
                    ChatTab.KINGDOM -> { eq("channel", "REALM"); eq("realm_id", realmId) }
                    else -> { eq("channel", "ROOM"); eq("room_id", roomId ?: "") }
                }
            }
            order("created_at", Order.DESCENDING)
            limit(80)
        }.decodeList<ChatMessageRow>().reversed().map { it.toLine() }
    }

    suspend fun send(tab: ChatTab, body: String, roomId: String?): Result<Unit> = supabaseResult {
        client.postgrest.rpc("send_chat", buildJsonObject {
            put("p_channel", when (tab) { ChatTab.WORLD -> "WORLD"; ChatTab.KINGDOM -> "REALM"; else -> "ROOM" })
            put("p_body", body.trim())
            if (roomId != null) put("p_room", roomId)
        }); Unit
    }

    suspend fun rooms(): Result<List<ChatRoom>> = supabaseResult { client.postgrest.rpc("my_chat_rooms").decodeAs<List<ChatRoom>>() }

    suspend fun createRoom(name: String, members: List<String>): Result<String> = supabaseResult {
        client.postgrest.rpc("create_chat_room", buildJsonObject {
            put("p_name", name.trim())
            put("p_members", buildJsonArray { members.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
        }).decodeAs<String>()
    }

    suspend fun addMembers(roomId: String, members: List<String>): Result<Int> = supabaseResult {
        client.postgrest.rpc("add_chat_members", buildJsonObject {
            put("p_room", roomId)
            put("p_members", buildJsonArray { members.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
        }).decodeAs<Int>()
    }

    suspend fun leaveRoom(roomId: String): Result<Unit> = supabaseResult {
        client.postgrest.rpc("leave_chat_room", buildJsonObject { put("p_room", roomId) }); Unit
    }

    suspend fun readRoom(roomId: String): Result<Unit> = supabaseResult {
        client.postgrest.rpc("read_chat_room", buildJsonObject { put("p_room", roomId) }); Unit
    }

    suspend fun social(): Result<ChatSocial> = supabaseResult { client.postgrest.rpc("my_social").decodeAs<ChatSocial>() }

    suspend fun friendRequest(name: String): Result<String> = supabaseResult {
        client.postgrest.rpc("friend_request", buildJsonObject { put("p_name", name.trim()) }).decodeAs<String>()
    }

    suspend fun respondFriend(fromId: String, accept: Boolean): Result<Unit> = supabaseResult {
        client.postgrest.rpc("respond_friend", buildJsonObject { put("p_from", fromId); put("p_accept", accept) }); Unit
    }

    suspend fun removeFriend(otherId: String): Result<Unit> = supabaseResult {
        client.postgrest.rpc("remove_friend", buildJsonObject { put("p_other", otherId) }); Unit
    }

    suspend fun block(name: String): Result<String> = supabaseResult {
        client.postgrest.rpc("block_user", buildJsonObject { put("p_name", name.trim()) }).decodeAs<String>()
    }

    suspend fun unblock(otherId: String): Result<Unit> = supabaseResult {
        client.postgrest.rpc("unblock_user", buildJsonObject { put("p_other", otherId) }); Unit
    }
}
