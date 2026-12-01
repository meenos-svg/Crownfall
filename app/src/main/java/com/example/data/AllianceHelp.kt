package com.example.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** One open alliance-help request (part 56). Mirrors a row of alliance_help_list(). */
data class HelpRequest(
    val id: String,
    val playerId: String,
    val playerName: String,
    val kind: String,          // BUILD, BUILD2 (2nd queue, part 73) or RESEARCH
    val target: String,        // building or research key
    val helps: Long,
    val maxHelps: Long,
    val helpedByMe: Boolean,
    val endsAtMs: Long
) {
    val full: Boolean get() = helps >= maxHelps

    /** "building the Castle" / "research Banner Command". */
    fun label(): String = when (kind) {
        "BUILD", "BUILD2" -> "building the " + (BuildingType.fromRaw(target)?.displayName ?: target)
        else -> "research " + (ResearchType.entries.firstOrNull { it.name == target }?.title ?: target)
    }

    companion object {
        private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.content ?: ""
        private fun JsonObject.num(k: String) = (this[k] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 0L

        fun parseList(a: JsonArray): List<HelpRequest> = a.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            HelpRequest(
                id = o.str("id"), playerId = o.str("player_id"), playerName = o.str("player_name"), kind = o.str("kind"),
                target = o.str("target"), helps = o.num("helps"), maxHelps = o.num("max_helps"),
                helpedByMe = o.str("helped_by_me") == "true",
                endsAtMs = runCatching { java.time.OffsetDateTime.parse(o.str("ends_at")).toInstant().toEpochMilli() }.getOrDefault(0L)
            )
        }
    }
}

/** Alliance help, handed to the citadel screens. */
data class AllianceHelpActions(
    val requests: List<HelpRequest> = emptyList(),
    val myId: String = "",
    val onLoad: () -> Unit = {},
    val onRequest: (kind: String) -> Unit = {},
    val onHelpAll: () -> Unit = {},
    /** Alliance chests from rally bosses waiting to be opened (part 57). */
    val chests: Long = 0L,
    val onOpenChests: () -> Unit = {}
) {
    /** Requests from allies I can still help. */
    val canHelp: List<HelpRequest> get() = requests.filter { it.playerId != myId && !it.helpedByMe && !it.full }
    /** My own open request of this kind for this target, if any. */
    fun mine(kind: String, target: String): HelpRequest? = requests.firstOrNull { it.playerId == myId && it.kind == kind && it.target == target }
}
