package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AllianceMessage
import com.example.data.BattleLog
import com.example.data.Mail
import com.example.data.MailFolder
import com.example.data.MailItem
import com.example.data.ScoutReport
import com.example.data.formatCompact
import com.example.ui.theme.BasaltSlate
import com.example.ui.theme.CrownGold
import com.example.ui.theme.DarkInkOnGold
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.EtchedSteel
import com.example.ui.theme.ForgedIron
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.RoyalAzure
import com.example.ui.theme.WeatheredAsh

private fun com.google.firebase.Timestamp?.ms(): Long = this?.toDate()?.time ?: 0L

/** Unread counts for the Mail tab's badge on the bottom bar. */
fun mailUnreadTotal(
    ctx: android.content.Context, myUid: String, mail: List<MailItem>, battleLogs: List<BattleLog>,
    scoutReports: List<ScoutReport>, allianceNotices: List<AllianceMessage>
): Int =
    mail.count { it.isUnreadFor(myUid) } +
        Mail.unseen(battleLogs.map { it.createdAt.ms() }, Mail.seenAt(ctx, MailFolder.WAR)) +
        Mail.unseen(scoutReports.filter { it.scoutId != myUid }.map { it.createdAtMs }, Mail.seenAt(ctx, MailFolder.SCOUT)) +
        Mail.unseen(allianceNotices.filter { Mail.isAllianceNotice(it.messageType) }.map { it.createdAt.ms() }, Mail.seenAt(ctx, MailFolder.ALLIANCE))

/**
 * The Mail tab: a row of folders across the top (Messages, War, Scout, Alliance, System)
 * and the chosen folder's letters below.
 */
@Composable
fun MailScreen(
    myUid: String,
    mail: List<MailItem>,
    battleLogs: List<BattleLog>,
    scoutReports: List<ScoutReport>,
    allianceMessages: List<AllianceMessage>,
    inAlliance: Boolean,
    nowEpochMs: Long,
    onRefresh: () -> Unit,
    onOpenScoutReport: (ScoutReport) -> Unit,
    onRead: (MailItem) -> Unit,
    onDelete: (MailItem) -> Unit,
    onSend: (to: String, subject: String, body: String, onSent: () -> Unit) -> Unit,
    composeTo: String? = null,
    onComposeConsumed: () -> Unit = {}
) {
    val ctx = LocalContext.current
    var folderIdx by rememberSaveable { mutableIntStateOf(0) }
    val folder = MailFolder.entries[folderIdx]
    var open by remember { mutableStateOf<MailItem?>(null) }
    var compose by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    // when each report folder was last looked at (the phone remembers; kept in state so badges update)
    val seen = remember { mutableStateMapOf<MailFolder, Long>().apply { MailFolder.entries.forEach { put(it, Mail.seenAt(ctx, it)) } } }

    LaunchedEffect(Unit) { onRefresh() }
    // opened from a lord's profile: start a letter to them
    LaunchedEffect(composeTo) {
        if (!composeTo.isNullOrBlank()) { folderIdx = 0; compose = Triple(composeTo, "", ""); onComposeConsumed() }
    }

    val playerMail = Mail.playerMail(mail)
    val systemMail = Mail.systemMail(mail)
    val notices = allianceMessages.filter { Mail.isAllianceNotice(it.messageType) }.sortedByDescending { it.createdAt.ms() }
    val incomingScouts = scoutReports.filter { it.scoutId != myUid }
    val unread = mapOf(
        MailFolder.MESSAGES to playerMail.count { it.isUnreadFor(myUid) },
        MailFolder.WAR to Mail.unseen(battleLogs.map { it.createdAt.ms() }, seen[MailFolder.WAR] ?: 0L),
        MailFolder.SCOUT to Mail.unseen(incomingScouts.map { it.createdAtMs }, seen[MailFolder.SCOUT] ?: 0L),
        MailFolder.ALLIANCE to Mail.unseen(notices.map { it.createdAt.ms() }, seen[MailFolder.ALLIANCE] ?: 0L),
        MailFolder.SYSTEM to systemMail.count { it.isUnreadFor(myUid) }
    )

    // opening a report folder marks it seen (after a moment, so the badge is noticed first)
    LaunchedEffect(folder, battleLogs.size, scoutReports.size, notices.size) {
        if (folder == MailFolder.WAR || folder == MailFolder.SCOUT || folder == MailFolder.ALLIANCE) {
            kotlinx.coroutines.delay(800)
            Mail.markSeen(ctx, folder, nowEpochMs)
            seen[folder] = nowEpochMs
        }
    }

    Column(Modifier.fillMaxSize().background(ObsidianVoid)) {
        // ---- header
        Row(
            Modifier.fillMaxWidth().background(BasaltSlate).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("MAIL", color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 24.sp,
                modifier = Modifier.weight(1f))
            IconButton(onClick = onRefresh) { Icon(Icons.Filled.Refresh, "Refresh", tint = WeatheredAsh) }
            IconButton(onClick = { compose = Triple("", "", "") }, modifier = Modifier.testTag("mail_compose")) {
                Icon(Icons.Filled.Edit, "Write a letter", tint = CrownGold)
            }
        }
        // ---- folders across the top
        Row(
            Modifier.fillMaxWidth().background(BasaltSlate).padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MailFolder.entries.forEachIndexed { i, f ->
                FolderTab(f, selected = i == folderIdx, unread = unread[f] ?: 0, modifier = Modifier.weight(1f)) { folderIdx = i }
            }
        }

        // ---- the folder's letters
        val pad = PaddingValues(12.dp)
        when (folder) {
            MailFolder.MESSAGES -> LetterList(
                items = playerMail, myUid = myUid, nowEpochMs = nowEpochMs, pad = pad,
                empty = "No letters yet. Tap ✎ to write to another lord by name.",
                onOpen = { open = it; onRead(it) }
            )
            MailFolder.SYSTEM -> LetterList(
                items = systemMail, myUid = myUid, nowEpochMs = nowEpochMs, pad = pad,
                empty = "No messages from the realm yet.",
                onOpen = { open = it; onRead(it) }
            )
            MailFolder.WAR -> LazyColumn(contentPadding = pad, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (battleLogs.isEmpty()) item { EmptyNote("No war reports yet. Raids, rallies and battles at your walls are reported here.") }
                items(battleLogs, key = { it.id }) { log ->
                    Column {
                        BattleLogCard(log = log)
                        Text(agoText(log.createdAt.ms(), nowEpochMs), color = WeatheredAsh, fontSize = 11.sp,
                            modifier = Modifier.align(Alignment.End).padding(top = 2.dp, end = 4.dp))
                    }
                }
            }
            MailFolder.SCOUT -> LazyColumn(contentPadding = pad, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (scoutReports.isEmpty()) item { EmptyNote("No scout reports yet. Tap an enemy castle on the Realm map and choose Scout.") }
                items(scoutReports, key = { it.id }) { r ->
                    val incoming = r.targetId == myUid && r.scoutId != myUid
                    MailRow(
                        icon = if (incoming) "👁" else "🔭",
                        title = if (incoming) "${r.scoutName} scouted you" else "Scouted ${r.targetName}",
                        line = if (incoming) "They saw intel Lv ${r.intelLevel}"
                               else "Keep Lv ${r.keepLevel} • Power ${formatCompact(r.power)} • Intel Lv ${r.intelLevel}",
                        time = agoText(r.createdAtMs, nowEpochMs),
                        accent = if (incoming) EmberCrimson else CrownGold,
                        bold = incoming && r.createdAtMs > (seen[MailFolder.SCOUT] ?: 0L),
                        onClick = { onOpenScoutReport(r) }
                    )
                }
            }
            MailFolder.ALLIANCE -> LazyColumn(contentPadding = pad, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!inAlliance) item { EmptyNote("Join an alliance to receive rally calls, aid and alliance news here.") }
                else if (notices.isEmpty()) item { EmptyNote("No alliance news yet. Rallies, aid and council notices appear here; chat stays in the Alliance tab.") }
                items(notices, key = { it.id }) { m ->
                    val (icon, title) = when (m.messageType) {
                        "RALLY" -> "🚩" to "Rally call from ${m.senderName}"
                        "AID" -> "🤝" to "Aid from ${m.senderName}"
                        else -> "🛡" to "Alliance notice"
                    }
                    MailRow(icon = icon, title = title, line = m.body, time = agoText(m.createdAt.ms(), nowEpochMs),
                        accent = RoyalAzure, bold = false, maxLines = 4, onClick = null)
                }
            }
        }
    }

    open?.let { item ->
        LetterDialog(
            item = item, myUid = myUid, nowEpochMs = nowEpochMs,
            onReply = { open = null; compose = Triple(item.senderName, Mail.replySubject(item.subject), "") },
            onDelete = { open = null; onDelete(item) },
            onDismiss = { open = null }
        )
    }
    compose?.let { (to, subject, body) ->
        ComposeDialog(to, subject, body, onSend = { t, s, b -> onSend(t, s, b, { compose = null }) }, onDismiss = { compose = null })
    }
}

@Composable
private fun FolderTab(f: MailFolder, selected: Boolean, unread: Int, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier) {
        Surface(
            color = if (selected) CrownGold else ForgedIron,
            border = BorderStroke(1.dp, if (selected) CrownGold else EtchedSteel),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("mail_folder_${f.name.lowercase()}")
        ) {
            Column(Modifier.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(f.icon, fontSize = 18.sp)
                Text(f.label, fontSize = 11.sp, maxLines = 1, color = if (selected) DarkInkOnGold else ParchmentIvory,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
            }
        }
        if (unread > 0) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(top = 1.dp, end = 1.dp).size(18.dp).background(EmberCrimson, CircleShape),
                contentAlignment = Alignment.Center
            ) { Text(if (unread > 9) "9+" else "$unread", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun LetterList(
    items: List<MailItem>, myUid: String, nowEpochMs: Long, pad: PaddingValues, empty: String, onOpen: (MailItem) -> Unit
) {
    LazyColumn(contentPadding = pad, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (items.isEmpty()) item { EmptyNote(empty) }
        items(items, key = { it.id }) { m ->
            val sent = m.sentBy(myUid)
            MailRow(
                icon = when { m.isSystem -> "📜"; sent -> "📤"; m.isUnreadFor(myUid) -> "✉"; else -> "📭" },
                title = if (sent) "To: ${m.recipientName}  •  ${m.subject}" else "${m.senderName}  •  ${m.subject}",
                line = m.body.replace('\n', ' '),
                time = agoText(m.createdAtMs, nowEpochMs),
                accent = if (m.isUnreadFor(myUid)) CrownGold else EtchedSteel,
                bold = m.isUnreadFor(myUid),
                onClick = { onOpen(m) }
            )
        }
    }
}

@Composable
private fun MailRow(
    icon: String, title: String, line: String, time: String, accent: Color, bold: Boolean,
    maxLines: Int = 1, onClick: (() -> Unit)?
) {
    Surface(
        color = ForgedIron,
        border = BorderStroke(1.dp, accent.copy(alpha = if (bold) 0.9f else 0.45f)),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(icon, fontSize = 24.sp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = ParchmentIvory, fontFamily = FontFamily.Serif, fontSize = 15.sp,
                    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(line, color = WeatheredAsh, fontSize = 12.sp, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(6.dp))
            Text(time, color = WeatheredAsh, fontSize = 11.sp)
        }
    }
}

@Composable
private fun EmptyNote(text: String) {
    Text(text, color = WeatheredAsh, fontSize = 14.sp, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 40.dp, start = 20.dp, end = 20.dp))
}

@Composable
private fun LetterDialog(item: MailItem, myUid: String, nowEpochMs: Long, onReply: () -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val canReply = !item.isSystem && !item.sentBy(myUid) && item.senderId != null
    val mine = item.recipientId == myUid
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ForgedIron,
        title = {
            Column {
                Text(item.subject, color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                Text((if (item.sentBy(myUid)) "To ${item.recipientName}" else "From ${item.senderName}") + " • " + agoText(item.createdAtMs, nowEpochMs),
                    color = WeatheredAsh, fontSize = 12.sp)
            }
        },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                Text(item.body, color = ParchmentIvory, fontSize = 15.sp, lineHeight = 21.sp)
            }
        },
        confirmButton = {
            if (canReply) TextButton(onClick = onReply) { Text("Reply", color = CrownGold, fontWeight = FontWeight.Bold) }
            else TextButton(onClick = onDismiss) { Text("Close", color = CrownGold) }
        },
        dismissButton = {
            Row {
                if (mine) TextButton(onClick = onDelete) { Text("Delete", color = EmberCrimson) }
                if (canReply) TextButton(onClick = onDismiss) { Text("Close", color = WeatheredAsh) }
            }
        }
    )
}

@Composable
private fun ComposeDialog(to0: String, subject0: String, body0: String, onSend: (String, String, String) -> Unit, onDismiss: () -> Unit) {
    var to by remember { mutableStateOf(to0) }
    var subject by remember { mutableStateOf(subject0) }
    var body by remember { mutableStateOf(body0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ForgedIron,
        title = { Text("Write a letter", color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(to, { if (it.length <= 28) to = it }, label = { Text("To (lord's name)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("mail_to"))
                OutlinedTextField(subject, { if (it.length <= Mail.SUBJECT_MAX) subject = it }, label = { Text("Subject") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(body, { if (it.length <= Mail.BODY_MAX) body = it }, label = { Text("Message") },
                    minLines = 4, maxLines = 8, modifier = Modifier.fillMaxWidth().testTag("mail_body"))
                Text("${body.length}/${Mail.BODY_MAX}", color = WeatheredAsh, fontSize = 11.sp, modifier = Modifier.align(Alignment.End))
            }
        },
        confirmButton = {
            TextButton(onClick = { onSend(to, subject, body) }, enabled = to.isNotBlank() && body.isNotBlank()) {
                Text("Send", color = if (to.isNotBlank() && body.isNotBlank()) CrownGold else WeatheredAsh, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = WeatheredAsh) } }
    )
}
