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

/** The five folders across the top of the Mail window. */
enum class MailFolder(val label: String, val icon: String) {
    MESSAGES("Messages", "✉"),
    WAR("War", "⚔"),
    SCOUT("Scout", "🔭"),
    ALLIANCE("Alliance", "🛡"),
    SYSTEM("System", "📜")
}

object Mail {
    const val SUBJECT_MAX = 80
    const val BODY_MAX = 2000

    /** Alliance news that belongs in Mail: rallies, aid and alliance notices (not chat). */
    fun isAllianceNotice(type: String): Boolean = type == "SYSTEM" || type == "RALLY" || type == "AID"

    fun playerMail(all: List<MailItem>) = all.filter { !it.isSystem }
    fun systemMail(all: List<MailItem>) = all.filter { it.isSystem }

    /** "Re: Truce?" (never "Re: Re: Truce?"). */
    fun replySubject(subject: String): String =
        (if (subject.startsWith("Re:", ignoreCase = true)) subject else "Re: $subject").take(SUBJECT_MAX)

    /** Counts newer than [seenMs] (reports have no read flag on the server, so the phone remembers). */
    fun unseen(times: List<Long>, seenMs: Long): Int = times.count { it > seenMs }

    private const val PREFS = "crownfall_mail"
    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun seenAt(c: Context, folder: MailFolder): Long = prefs(c).getLong(folder.name, 0L)
    fun markSeen(c: Context, folder: MailFolder, ms: Long) = prefs(c).edit().putLong(folder.name, ms).apply()
}
