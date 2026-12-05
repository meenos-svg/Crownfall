package com.example.ui

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.aspectRatio
import com.example.R
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.imageResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.border
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.draw.clip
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

private fun reportFolders() = listOf(MailFolder.WAR, MailFolder.SCOUT, MailFolder.ALLIANCE, MailFolder.DRAGON, MailFolder.HARVEST)

/** Unread counts for the Mail tab's badge on the bottom bar. */
fun mailUnreadTotal(
    ctx: android.content.Context, myUid: String, mail: List<MailItem>, battleLogs: List<BattleLog>,
    scoutReports: List<ScoutReport>, allianceNotices: List<AllianceMessage>
): Int {
    val hidden = Mail.hidden(ctx)
    fun logs(f: MailFolder) = battleLogs.filter { Mail.folderOf(it) == f && it.id !in hidden && Mail.isMine(it, myUid) }.map { it.createdAt.ms() }
    return mail.count { it.isUnreadFor(myUid) } +
        Mail.unseen(logs(MailFolder.WAR), Mail.seenAt(ctx, MailFolder.WAR)) +
        Mail.unseen(logs(MailFolder.DRAGON), Mail.seenAt(ctx, MailFolder.DRAGON)) +
        Mail.unseen(scoutReports.filter { it.scoutId != myUid && it.id !in hidden }.map { it.createdAtMs }, Mail.seenAt(ctx, MailFolder.SCOUT)) +
        Mail.unseen(allianceNotices.filter { Mail.isAllianceNotice(it.messageType) }.map { it.createdAt.ms() }, Mail.seenAt(ctx, MailFolder.ALLIANCE))
}

/**
 * The Mail tab: a parchment page listing every folder with its unread count (Message, Alliance,
 * Battle Report, Scout Report, Events, System, and a Reports section for dragon fights and harvests).
 * Tap a folder to open it; tap a report for the full report.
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
    onComposeConsumed: () -> Unit = {},
    onClose: () -> Unit = {}
) {
    val ctx = LocalContext.current
    var folderName by rememberSaveable { mutableStateOf<String?>(null) }
    val folder = folderName?.let { n -> MailFolder.entries.firstOrNull { it.name == n } }
    var open by remember { mutableStateOf<MailItem?>(null) }
    var battle by remember { mutableStateOf<BattleLog?>(null) }
    var compose by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    val changes by Mail.changes.collectAsState()
    val hidden = remember(changes) { Mail.hidden(ctx) }
    val starred = remember(changes) { Mail.starred(ctx) }
    // when each report folder was last looked at (the phone remembers; kept in state so counts update)
    val seen = remember { mutableStateMapOf<MailFolder, Long>().apply { MailFolder.entries.forEach { put(it, Mail.seenAt(ctx, it)) } } }

    LaunchedEffect(Unit) { onRefresh() }
    LaunchedEffect(composeTo) {
        if (!composeTo.isNullOrBlank()) { folderName = MailFolder.MESSAGES.name; compose = Triple(composeTo, "", ""); onComposeConsumed() }
    }
    BackHandler(enabled = folder != null) { folderName = null }

    val playerMail = Mail.playerMail(mail)
    val systemMail = Mail.systemMail(mail)
    val eventMail = Mail.eventMail(mail)
    val notices = allianceMessages.filter { Mail.isAllianceNotice(it.messageType) }.sortedByDescending { it.createdAt.ms() }
    // part 105: War reports split into your own battles and your alliance's (the old War tab's list)
    var warAlliance by rememberSaveable { mutableStateOf(false) }
    fun logs(f: MailFolder) = battleLogs.filter {
        Mail.folderOf(it) == f && it.id !in hidden && when (f) {
            MailFolder.WAR -> Mail.isMine(it, myUid) != warAlliance
            MailFolder.HARVEST -> Mail.isMine(it, myUid)   // issue #180: your gathering is your own business
            else -> true
        }
    }
        .sortedWith(compareByDescending<BattleLog> { it.id in starred }.thenByDescending { it.createdAt.ms() })
    val scouts = scoutReports.filter { it.id !in hidden }
        .sortedWith(compareByDescending<ScoutReport> { it.id in starred }.thenByDescending { it.createdAtMs })
    val unread = mapOf(
        MailFolder.MESSAGES to playerMail.count { it.isUnreadFor(myUid) },
        MailFolder.ALLIANCE to Mail.unseen(notices.map { it.createdAt.ms() }, seen[MailFolder.ALLIANCE] ?: 0L),
        MailFolder.WAR to Mail.unseen(logs(MailFolder.WAR).map { it.createdAt.ms() }, seen[MailFolder.WAR] ?: 0L),
        MailFolder.SCOUT to Mail.unseen(scouts.filter { it.scoutId != myUid }.map { it.createdAtMs }, seen[MailFolder.SCOUT] ?: 0L),
        MailFolder.EVENTS to eventMail.count { it.isUnreadFor(myUid) },
        MailFolder.SYSTEM to systemMail.count { it.isUnreadFor(myUid) },
        MailFolder.DRAGON to Mail.unseen(logs(MailFolder.DRAGON).map { it.createdAt.ms() }, seen[MailFolder.DRAGON] ?: 0L),
        MailFolder.HARVEST to Mail.unseen(logs(MailFolder.HARVEST).map { it.createdAt.ms() }, seen[MailFolder.HARVEST] ?: 0L)
    )
    // opening a report folder marks it seen
    LaunchedEffect(folder) {
        if (folder != null && folder in reportFolders()) {
            kotlinx.coroutines.delay(600)
            Mail.markSeen(ctx, folder, nowEpochMs); seen[folder] = nowEpochMs
        }
    }

    if (folder == null) {   // part 137: the painted folder board
        MailBoard(unread, onOpen = { folderName = it.name }, onCompose = { compose = Triple("", "", "") }, onClose = onClose)
    } else
    Column(Modifier.fillMaxSize().background(Color(0xFF14110F))) {
        ReportTitleBar(folder?.label ?: "Mail", onBack = if (folder != null) ({ folderName = null }) else null) {
            IconButton(onClick = { compose = Triple("", "", "") }, modifier = Modifier.testTag("mail_compose")) {
                Icon(Icons.Filled.Edit, "Write a letter", tint = Color(0xFFD9B26A))
            }
        }
        ParchmentPage {
            if (folder == null) {
                // ---- folder list
                LazyColumn(Modifier.fillMaxSize()) {
                    items(MailFolder.entries.filter { it.section == 0 }, key = { it.name }) { f ->
                        FolderRow(f, unread[f] ?: 0) { folderName = f.name }
                    }
                    item {
                        Text("◇ Reports", color = PaperDim, fontSize = 17.sp,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).background(Color(0x33000000)).padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                    items(MailFolder.entries.filter { it.section == 1 }, key = { it.name }) { f ->
                        FolderRow(f, unread[f] ?: 0) { folderName = f.name }
                    }
                }
            } else {
                // ---- one folder
                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { Spacer(Modifier.height(6.dp)) }
                    when (folder) {
                        MailFolder.MESSAGES, MailFolder.EVENTS, MailFolder.SYSTEM -> {
                            val list = when (folder) { MailFolder.MESSAGES -> playerMail; MailFolder.EVENTS -> eventMail; else -> systemMail }
                            if (list.isEmpty()) item { EmptyNote(if (folder == MailFolder.MESSAGES) "No letters yet. Tap ✎ to write to another lord." else "Nothing here yet.") }
                            items(list, key = { it.id }) { m ->
                                val sent = m.sentBy(myUid)
                                PaperListRow(
                                    icon = when { m.isSystem -> folder.icon; sent -> "📤"; m.isUnreadFor(myUid) -> "✉"; else -> "📭" },
                                    title = if (sent) "To ${m.recipientName}: ${m.subject}" else "${m.senderName}: ${m.subject}",
                                    line = m.body.replace('\n', ' '), time = agoText(m.createdAtMs, nowEpochMs),
                                    bold = m.isUnreadFor(myUid)
                                ) { open = m; onRead(m) }
                            }
                        }
                        MailFolder.ALLIANCE -> {
                            if (!inAlliance) item { EmptyNote("Join an alliance to receive rally calls, aid and alliance news here.") }
                            else if (notices.isEmpty()) item { EmptyNote("No alliance news yet. Chat stays in Chat.") }
                            items(notices, key = { it.id }) { m ->
                                val (icon, title) = when (m.messageType) {
                                    "RALLY" -> "🚩" to "Rally call from ${m.senderName}"
                                    "AID" -> "🤝" to "Aid from ${m.senderName}"
                                    else -> "🛡" to "Alliance notice"
                                }
                                PaperListRow(icon, title, m.body, agoText(m.createdAt.ms(), nowEpochMs), bold = false, maxLines = 4, onClick = null)
                            }
                        }
                        MailFolder.SCOUT -> {
                            if (scouts.isEmpty()) item { EmptyNote("No scout reports yet. Tap an enemy castle on the Realm map and choose Scout.") }
                            items(scouts, key = { it.id }) { r ->
                                val incoming = r.targetId == myUid && r.scoutId != myUid
                                PaperListRow(
                                    icon = if (incoming) "👁" else "🔭",
                                    title = (if (r.id in starred) "★ " else "") + if (incoming) "${r.scoutName} scouted you" else "Scouted ${r.targetName}",
                                    line = if (incoming) "They saw intel Lv ${r.intelLevel}" else "Keep Lv ${r.keepLevel} • Power ${formatCompact(r.power)} • X:${r.coordX} Y:${r.coordY}",
                                    time = agoText(r.createdAtMs, nowEpochMs),
                                    bold = incoming && r.createdAtMs > (seen[MailFolder.SCOUT] ?: 0L)
                                ) { onOpenScoutReport(r) }
                            }
                        }
                        else -> {
                            if (folder == MailFolder.WAR) item {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(false to "My battles", true to "Alliance").forEach { (ally, label) ->
                                        val on = warAlliance == ally
                                        Text(label, color = if (on) Color(0xFF2A1A0A) else Color(0xFF5A4630), fontWeight = FontWeight.Bold,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                                                .background(if (on) Color(0xFFD9B45A) else Color(0x33D9B45A))
                                                .clickable { warAlliance = ally }.padding(vertical = 8.dp)
                                                .testTag(if (ally) "mail_war_alliance" else "mail_war_mine"))
                                    }
                                }
                            }
                            if (folder == MailFolder.WAR && com.example.BuildConfig.DEBUG) item {
                                // debug builds only (part 110): the tactical report on a 200k layered mage march
                                Text("🧪 Sample battle report (debug)", color = Color(0xFF5A4630), fontWeight = FontWeight.Bold,
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        runCatching { ctx.assets.open("fixtures/layered_mage_march.json").bufferedReader().use { it.readText() } }
                                            .getOrNull()?.let { battle = com.example.data.BattleFixtures.sampleLog(it) }
                                    }.padding(8.dp).testTag("mail_sample_report"))
                            }
                            val list = logs(folder)
                            if (list.isEmpty()) item { EmptyNote(when (folder) {
                                MailFolder.DRAGON -> "No dragon fights yet."
                                MailFolder.HARVEST -> "No harvest expeditions yet."
                                else -> "No battles yet. Raids, rallies and attacks on your walls are reported here."
                            }) }
                            items(list, key = { it.id }) { log ->
                                val won = Mail.iWon(log, myUid)
                                val wyrmHit = log.defenderTag == "WYRM"   // part 116: a strike, not a win or a loss
                                PaperListRow(
                                    icon = if (folder == MailFolder.HARVEST) "🌾" else if (wyrmHit) "🐲" else if (won) "🏆" else "💀",
                                    title = (if (log.id in starred) "★ " else "") + "${log.attackerName} vs ${log.defenderName}",
                                    line = (if (folder == MailFolder.HARVEST) "Harvest" else if (wyrmHit) (if (won) "Slain! ${formatCompact(log.defenderLosses)} damage" else "Strike • ${formatCompact(log.defenderLosses)} damage") else if (won) "Victory" else "Defeat") +
                                        " • losses ${formatCompact(log.troopsLost)}" +
                                        (log.lootFood + log.lootTimber + log.lootStone + log.lootGold).let { if (it > 0) " • plunder ${formatCompact(it)}" else "" },
                                    time = agoText(log.createdAt.ms(), nowEpochMs),
                                    bold = log.createdAt.ms() > (seen[folder] ?: 0L),
                                    titleColor = if (folder == MailFolder.HARVEST) PaperInk else if (won) Color(0xFF2E7A32) else PaperRed
                                ) { battle = log }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(10.dp)) }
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
    battle?.let { log ->
        BattleReportScreen(
            log = log, myUid = myUid, starred = log.id in starred,
            onStar = { Mail.toggleStar(ctx, log.id) },
            onDelete = { Mail.hide(ctx, log.id); battle = null },
            onDismiss = { battle = null }
        )
    }
    compose?.let { (to, subject, body) ->
        ComposeDialog(to, subject, body, onSend = { t, s, b -> onSend(t, s, b, { compose = null }) }, onDismiss = { compose = null })
    }
}

/** Each folder's painted row (its colour and emblem). */
private fun mailRowArt(f: MailFolder) = when (f) {
    MailFolder.MESSAGES -> R.drawable.mail_row_envelope
    MailFolder.ALLIANCE -> R.drawable.mail_row_shield
    MailFolder.WAR -> R.drawable.mail_row_war
    MailFolder.SCOUT -> R.drawable.mail_row_scout
    MailFolder.EVENTS -> R.drawable.mail_row_trophy
    MailFolder.SYSTEM -> R.drawable.mail_row_star
    MailFolder.DRAGON -> R.drawable.mail_row_dragon
    MailFolder.HARVEST -> R.drawable.mail_row_harvest
}

private fun mailTitleColor(f: MailFolder) = when (f) {
    MailFolder.WAR -> Color(0xFFE07A6E); MailFolder.SCOUT, MailFolder.MESSAGES -> Color(0xFF8FB4E8)
    MailFolder.EVENTS -> Color(0xFFE8C474); MailFolder.SYSTEM -> Color(0xFFC6A2E8)
    else -> Color(0xFFA8D08A)
}

// mail_board.webp 720 x 1280 (from 1008 x 1792): nine-slice borders and the header band
private const val MB_L = 79; private const val MB_R = 79; private const val MB_T = 246; private const val MB_B = 171

/** The Mail folder board: the painted panel, MAIL in its header, close and write buttons, one painted row per folder. */
@Composable
private fun MailBoard(unread: Map<MailFolder, Int>, onOpen: (MailFolder) -> Unit, onCompose: () -> Unit, onClose: () -> Unit) {
    val img = androidx.compose.ui.graphics.ImageBitmap.imageResource(R.drawable.mail_board)
    val dens = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF0B0806))) {
        val sc = with(dens) { maxWidth.toPx() } / img.width   // borders scale with the screen width
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            val sw = img.width; val sh = img.height
            val dl = (MB_L * sc).toInt(); val dr = (MB_R * sc).toInt(); val dt = (MB_T * sc).toInt(); val db = (MB_B * sc).toInt()
            val w = size.width.toInt(); val h = size.height.toInt()
            val xs = intArrayOf(0, MB_L, sw - MB_R, sw); val ys = intArrayOf(0, MB_T, sh - MB_B, sh)
            val xd = intArrayOf(0, dl, w - dr, w); val yd = intArrayOf(0, dt, h - db, h)
            for (r in 0..2) for (c in 0..2) drawImage(img,
                srcOffset = androidx.compose.ui.unit.IntOffset(xs[c], ys[r]),
                srcSize = androidx.compose.ui.unit.IntSize(xs[c + 1] - xs[c], ys[r + 1] - ys[r]),
                dstOffset = androidx.compose.ui.unit.IntOffset(xd[c], yd[r]),
                dstSize = androidx.compose.ui.unit.IntSize((xd[c + 1] - xd[c]).coerceAtLeast(0), (yd[r + 1] - yd[r]).coerceAtLeast(0)))
        }
        val unit = maxWidth / 720f
        Text("MAIL", color = Color(0xFFE8D3A0), fontSize = 40.sp, fontWeight = FontWeight.Bold,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, letterSpacing = 4.sp,
            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 8f)),
            modifier = Modifier.align(Alignment.TopCenter).offset(y = unit * 92f))
        // the painted X (top right) closes; a quill at top left writes a letter
        Box(Modifier.align(Alignment.TopEnd).offset(x = -(unit * 20f), y = unit * 30f).size(unit * 90f).clip(CircleShape)
            .clickable(onClick = onClose).testTag("mail_close"))
        Box(Modifier.align(Alignment.TopStart).offset(x = unit * 24f, y = unit * 34f).size(unit * 80f).clip(CircleShape)
            .background(Color(0x99000000)).border(1.5.dp, Color(0xFFB8924A), CircleShape).clickable(onClick = onCompose).testTag("mail_compose"),
            contentAlignment = Alignment.Center) { Icon(Icons.Filled.Edit, "Write a letter", tint = Color(0xFFE8C474)) }
        LazyColumn(
            Modifier.fillMaxSize().padding(start = unit * 70f, end = unit * 70f, top = unit * 250f, bottom = unit * 150f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(MailFolder.entries.toList(), key = { it.name }) { f -> PaintedFolderRow(f, unread[f] ?: 0) { onOpen(f) } }
        }
    }
}

// mail_row_*.webp 900 x ~108 (from 1375 x 165): text area x 255..1000, count box 1040..1245 (source px)
@Composable
private fun PaintedFolderRow(f: MailFolder, unread: Int, onClick: () -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxWidth().aspectRatio(1375f / 165f).clickable(onClick = onClick).testTag("mail_folder_${f.name.lowercase()}")
    ) {
        val w = maxWidth; val h = maxHeight
        androidx.compose.foundation.Image(painterResource(mailRowArt(f)), null, contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
            modifier = Modifier.matchParentSize())
        Text(f.label, color = mailTitleColor(f), fontSize = 16.sp, fontWeight = FontWeight.Bold,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, maxLines = 1,
            modifier = Modifier.align(Alignment.CenterStart).offset(x = w * (275f / 1375f)))
        if (unread > 0) Box(
            Modifier.align(Alignment.CenterStart).offset(x = w * (1060f / 1375f)).size(h * 0.42f).clip(CircleShape)
                .background(Color(0xFFD7263D)).border(1.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center
        ) { Text(if (unread > 99) "99" else "$unread", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun FolderRow(f: MailFolder, unread: Int, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("mail_folder_${f.name.lowercase()}")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            FolderTile(f.icon, f.tint)
            Spacer(Modifier.width(14.dp))
            Text(f.label, color = PaperInk, fontSize = 20.sp, modifier = Modifier.weight(1f))
            if (unread > 0) Text("$unread", color = PaperInk, fontSize = 20.sp, modifier = Modifier.padding(end = 10.dp))
            Text("›", color = PaperBlue, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(Color(0x33000000)))
    }
}

@Composable
private fun PaperListRow(
    icon: String, title: String, line: String, time: String, bold: Boolean, maxLines: Int = 1,
    titleColor: Color = PaperInk, onClick: (() -> Unit)?
) {
    Row(
        Modifier.fillMaxWidth().background(Color(0xFFF2EFE9), RoundedCornerShape(3.dp))
            .border(BorderStroke(1.dp, if (bold) Color(0xFFC4AE84) else Color(0xFFD2CCC0)), RoundedCornerShape(3.dp))
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(icon, fontSize = 24.sp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = titleColor, fontSize = 15.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(line, color = PaperDim, fontSize = 12.sp, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(6.dp))
        Text(time, color = PaperDim, fontSize = 11.sp)
    }
}

@Composable
private fun EmptyNote(text: String) {
    Text(text, color = PaperDim, fontSize = 15.sp, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 60.dp, start = 20.dp, end = 20.dp))
}

private val reportTime = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
fun reportStamp(ms: Long): String = if (ms <= 0) "" else java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).format(reportTime)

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
