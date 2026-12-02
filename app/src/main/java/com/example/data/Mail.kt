package com.example.data

import android.content.Context
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One letter in the Mail tab: from another lord, or from the game itself. */
@Serializable
data class MailItem(
    val id: String = "",
    @SerialName("recipient_id") val recipientId: String = "",
    @SerialName("sender_id") val senderId: String? = null,
    @SerialName("sender_name") val senderName: String = "",
    @SerialName("recipient_name") val recipientName: String = "",
    val kind: String = "PLAYER",
    val subject: String = "",
    val body: String = "",
    @SerialName("read_at") val readAt: String? = null,
    @SerialName("created_at") val createdAt: String? = null
) {
    val createdAtMs: Long get() = createdAt.toEpochMs()
    val isSystem: Boolean get() = kind == "SYSTEM"
    fun isUnreadFor(uid: String): Boolean = recipientId == uid && readAt == null
    fun sentBy(uid: String): Boolean = senderId == uid
}

/** The folders on the Mail page, in order. [section] groups the lower "Reports" list. */
enum class MailFolder(val label: String, val icon: String, val tint: Long, val section: Int = 0) {
    MESSAGES("Message", "💬", 0xFF4A6E9A),
    ALLIANCE("Alliance", "🛡", 0xFF4A7A52),
    WAR("Battle Report", "⚔", 0xFF9A3A34),
    SCOUT("Scout Report", "🔭", 0xFF9A7A3A),
    EVENTS("Events", "🏆", 0xFF7A6E44),
    SYSTEM("System", "✉", 0xFF5E6266),
    DRAGON("Dragon & Wyrm", "🐉", 0xFF4A6E9A, section = 1),
    HARVEST("Harvest Report", "🌾", 0xFF4A7A52, section = 1)
}

object Mail {
    const val SUBJECT_MAX = 80
    const val BODY_MAX = 2000

    /** Alliance news that belongs in Mail: rallies, aid and alliance notices (not chat). */
    fun isAllianceNotice(type: String): Boolean = type == "SYSTEM" || type == "RALLY" || type == "AID"

    fun playerMail(all: List<MailItem>) = all.filter { !it.isSystem }
    /** Weekly event results go to Events; every other game letter to System. */
    fun isEventMail(m: MailItem) = m.isSystem && m.subject.startsWith("Weekly event", ignoreCase = true)
    fun eventMail(all: List<MailItem>) = all.filter { isEventMail(it) }
    fun systemMail(all: List<MailItem>) = all.filter { it.isSystem && !isEventMail(it) }

    /** Which report folder a battle belongs in. */
    /** One of your own battles (you attacked or were attacked), not just your alliance's. */
    fun isMine(log: BattleLog, myUid: String): Boolean = log.attackerUid == myUid || log.defenderUid == myUid

    fun folderOf(log: BattleLog): MailFolder = when {
        log.battleType == "GATHER" -> MailFolder.HARVEST
        log.defenderTag == "DRAGON" || log.defenderTag == "WYRM" -> MailFolder.DRAGON
        else -> MailFolder.WAR
    }

    /** Did I win this battle? (BattleLog.victory is already from your side.) */
    @Suppress("UNUSED_PARAMETER")
    fun iWon(log: BattleLog, myUid: String): Boolean = log.victory

    /** "Re: Truce?" (never "Re: Re: Truce?"). */
    fun replySubject(subject: String): String =
        (if (subject.startsWith("Re:", ignoreCase = true)) subject else "Re: $subject").take(SUBJECT_MAX)

    /** Counts newer than [seenMs] (reports have no read flag on the server, so the phone remembers). */
    fun unseen(times: List<Long>, seenMs: Long): Int = times.count { it > seenMs }

    private const val PREFS = "crownfall_mail"
    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun seenAt(c: Context, folder: MailFolder): Long = prefs(c).getLong(folder.name, 0L)
    fun markSeen(c: Context, folder: MailFolder, ms: Long) = prefs(c).edit().putLong(folder.name, ms).apply()

    // Reports are kept on the server for everyone involved, so deleting and starring them is per phone.
    fun hidden(c: Context): Set<String> = prefs(c).getStringSet("hidden", emptySet()).orEmpty()
    /** Bumped whenever a report is deleted or starred, so open lists refresh. */
    val changes = kotlinx.coroutines.flow.MutableStateFlow(0)
    fun hide(c: Context, id: String) { prefs(c).edit().putStringSet("hidden", hidden(c) + id).apply(); changes.value++ }
    fun starred(c: Context): Set<String> = prefs(c).getStringSet("starred", emptySet()).orEmpty()
    fun toggleStar(c: Context, id: String): Boolean {
        val now = starred(c); val on = id !in now
        prefs(c).edit().putStringSet("starred", if (on) now + id else now - id).apply()
        changes.value++
        return on
    }
}
