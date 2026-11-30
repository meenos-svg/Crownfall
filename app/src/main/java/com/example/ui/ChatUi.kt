package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AllianceMessage
import com.example.data.ChatLine
import com.example.data.ChatPerson
import com.example.data.ChatRoom
import com.example.data.ChatRules
import com.example.data.ChatTab
import com.example.data.formatCompact
import com.example.viewmodel.CrownfallViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val Parchment = Brush.verticalGradient(listOf(Color(0xFFE9E3D6), Color(0xFFD9D1C0)))
private val Bubble = Color(0xFFEFCFA6)
private val BubbleMine = Color(0xFFD7E3C2)
private val BubbleBorder = Color(0xFFD9A06A)
private val Ink = Color(0xFF3A2A1E)
private val InkDim = Color(0xFF7A6A5A)
private val TabOn = Brush.verticalGradient(listOf(Color(0xFF2E4A66), Color(0xFF1C2E40)))
private val TabOff = Brush.verticalGradient(listOf(Color(0xFF242A32), Color(0xFF171B20)))
private val ChatGold = Color(0xFFF1D58A)

private fun AllianceMessage.toLine() = ChatLine(
    id = id, senderId = senderUid.ifBlank { null }, name = senderName, tag = null, avatar = "crest:1", vip = 0,
    body = body, system = messageType != "CHAT", atMs = createdAt?.toDate()?.time ?: 0L
)

/**
 * Chat: World, Kingdom, Alliance and Rooms (private group chats) on a parchment page, with an
 * options menu (≡) for friends, friend requests, blocking and opening new rooms.
 */
@Composable
fun ChatScreen(
    viewModel: CrownfallViewModel,
    startTab: ChatTab,
    inAlliance: Boolean,
    onViewProfile: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val myUid = viewModel.currentUserId
    var tab by remember { mutableStateOf(startTab) }
    var roomId by remember { mutableStateOf<String?>(null) }
    val rooms by viewModel.chatRooms.collectAsStateWithLifecycle()
    val social by viewModel.chatSocial.collectAsStateWithLifecycle()
    val allianceMsgs by viewModel.allianceMessages.collectAsStateWithLifecycle()
    var lines by remember { mutableStateOf<List<ChatLine>>(emptyList()) }
    var menuOpen by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<String?>(null) }   // FRIENDS, ADD, REQUESTS, BLOCKS, CREATE, ADD_MEMBERS
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val blocked = social.blocked.map { it.id }.toSet()
    val room = rooms.firstOrNull { it.id == roomId }

    LaunchedEffect(Unit) { viewModel.refreshChatRooms(); viewModel.refreshChatSocial() }
    // poll the open channel every 4 seconds (alliance chat already streams)
    LaunchedEffect(tab, roomId) {
        lines = emptyList()
        if (tab == ChatTab.ALLIANCE || (tab == ChatTab.ROOMS && roomId == null)) {
            if (tab == ChatTab.ROOMS) viewModel.refreshChatRooms()
            return@LaunchedEffect
        }
        while (true) {
            lines = viewModel.chatMessages(tab, roomId)
            if (roomId != null) viewModel.readChatRoom(roomId!!)
            delay(4_000)
        }
    }
    val shown = ChatRules.visible(if (tab == ChatTab.ALLIANCE) allianceMsgs.map { it.toLine() } else lines, blocked)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF14171C)).statusBarsPadding().navigationBarsPadding().imePadding()) {
            // ---- header
            Box(Modifier.fillMaxWidth().background(Color(0xFF0E1014)).padding(vertical = 2.dp)) {
                IconButton(onClick = { if (roomId != null) roomId = null else onDismiss() }, modifier = Modifier.align(Alignment.CenterStart).testTag("chat_close")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = ChatGold)
                }
                Text("Chat", color = ParchmentText, fontSize = 24.sp, modifier = Modifier.align(Alignment.Center))
                Box(Modifier.align(Alignment.CenterEnd)) {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.testTag("chat_menu")) {
                        Icon(Icons.Filled.Menu, "Chat options", tint = ChatGold)
                    }
                    if (social.incoming.isNotEmpty()) Dot(social.incoming.size, Modifier.align(Alignment.TopEnd))
                }
            }
            // ---- 2x2 tabs
            Column(Modifier.fillMaxWidth().padding(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (row in listOf(listOf(ChatTab.WORLD, ChatTab.KINGDOM), listOf(ChatTab.ALLIANCE, ChatTab.ROOMS))) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        row.forEach { t ->
                            val unread = if (t == ChatTab.ROOMS) rooms.sumOf { it.unread } else 0
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(3.dp)).background(if (t == tab) TabOn else TabOff)
                                    .border(BorderStroke(1.dp, if (t == tab) Color(0xFF4A6A8A) else Color(0xFF2A3038)), RoundedCornerShape(3.dp))
                                    .clickable { tab = t; roomId = null }.padding(vertical = 9.dp).testTag("chat_tab_${t.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(t.label, color = if (t == tab) Color.White else Color(0xFFB0B8C0), fontSize = 18.sp)
                                if (unread > 0) Dot(unread, Modifier.align(Alignment.TopEnd).padding(end = 8.dp))
                            }
                        }
                    }
                }
            }
            // ---- room header
            if (tab == ChatTab.ROOMS && room != null) {
                Row(Modifier.fillMaxWidth().background(Color(0xFF242018)).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(room.name, color = ChatGold, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
                        Text(room.members.joinToString(", ") { it.username }, color = Color(0xFFB0A898), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    SmallAction("＋ Add") { sheet = "ADD_MEMBERS" }
                    Spacer(Modifier.width(6.dp))
                    SmallAction("Leave") { viewModel.leaveChatRoom(room.id); roomId = null }
                }
            }
            // ---- parchment page
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp).clip(RoundedCornerShape(4.dp)).background(Parchment)) {
                when {
                    tab == ChatTab.ROOMS && roomId == null -> RoomList(rooms, onOpen = { roomId = it.id }, onCreate = { sheet = "CREATE" })
                    tab == ChatTab.ALLIANCE && !inAlliance -> CenterNote("Join an alliance to chat with your allies.")
                    shown.isEmpty() -> CenterNote(if (tab == ChatTab.ROOMS) "No messages yet. Say hello!" else "Be the first to speak, my lord.")
                    else -> MessageList(shown, myUid, onViewProfile)
                }
            }
            // ---- input
            val canType = when (tab) { ChatTab.ALLIANCE -> inAlliance; ChatTab.ROOMS -> roomId != null; else -> true }
            if (canType) {
                var text by remember(tab, roomId) { mutableStateOf("") }
                Row(Modifier.fillMaxWidth().background(Color(0xFF1C2026)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(4.dp)).background(Color(0xFFE6E0D4)).padding(horizontal = 12.dp, vertical = 11.dp)) {
                        if (text.isEmpty()) Text("Tap to chat", color = Color(0xFF9A9288), fontSize = 18.sp)
                        BasicTextField(text, { if (it.length <= ChatRules.MAX_BODY) text = it }, textStyle = TextStyle(color = Ink, fontSize = 18.sp),
                            cursorBrush = SolidColor(Ink), maxLines = 4, modifier = Modifier.fillMaxWidth().testTag("chat_input"))
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(20.dp)).background(Brush.verticalGradient(listOf(Color(0xFFF2F2F2), Color(0xFFBDBDBD))))
                            .border(BorderStroke(1.dp, Color(0xFF8A8A8A)), RoundedCornerShape(20.dp))
                            .clickable(enabled = text.isNotBlank()) {
                                val body = text.trim(); text = ""
                                scope.launch {
                                    if (tab == ChatTab.ALLIANCE) viewModel.sendAllianceMessage(body)
                                    else {
                                        error = viewModel.sendChat(tab, body, roomId)
                                        if (error == null) lines = viewModel.chatMessages(tab, roomId)
                                    }
                                }
                            }.padding(horizontal = 26.dp, vertical = 10.dp).testTag("chat_send")
                    ) { Text("Send", color = Color(0xFF2A2A2A), fontSize = 18.sp) }
                }
            }
        }

        if (menuOpen) OptionsDialog(social.incoming.size, onPick = { sheet = it; menuOpen = false; viewModel.refreshChatSocial() }, onDismiss = { menuOpen = false })
        when (sheet) {
            "FRIENDS" -> PeopleDialog("My Friends", social.friends, "No friends yet. Use Add Friend.", onDismiss = { sheet = null }) { p ->
                SmallAction("Profile") { sheet = null; onViewProfile(p.id) }
                Spacer(Modifier.width(4.dp)); SmallAction("Remove") { viewModel.removeFriend(p.id) }
            }
            "REQUESTS" -> RequestsDialog(social.incoming, social.outgoing, onRespond = viewModel::respondFriend, onDismiss = { sheet = null })
            "BLOCKS" -> BlocksDialog(social.blocked, onBlock = viewModel::blockUser, onUnblock = viewModel::unblockUser, onDismiss = { sheet = null })
            "ADD" -> NameDialog("Add a friend", "Lord's name", "Send request", onGo = { viewModel.friendRequest(it); sheet = null }, onDismiss = { sheet = null })
            "CREATE" -> MembersDialog("Create Chatroom", showName = true, friends = social.friends, onGo = { name, members ->
                viewModel.createChatRoom(name, members) { id -> tab = ChatTab.ROOMS; roomId = id }; sheet = null
            }, onDismiss = { sheet = null })
            "ADD_MEMBERS" -> MembersDialog("Add to ${room?.name ?: "room"}", showName = false,
                friends = social.friends.filter { f -> room?.members?.none { it.id == f.id } ?: true }, onGo = { _, members ->
                    room?.let { viewModel.addChatMembers(it.id, members) }; sheet = null
                }, onDismiss = { sheet = null })
        }
        error?.let { e -> AlertDialog(onDismissRequest = { error = null }, containerColor = Color(0xFF1E1A16),
            text = { Text(e, color = ParchmentText) }, confirmButton = { TextButton(onClick = { error = null }) { Text("OK", color = ChatGold) } }) }
    }
}

private val ParchmentText = Color(0xFFF2EADB)

@Composable
private fun Dot(n: Int, modifier: Modifier) {
    Box(modifier.size(18.dp).clip(CircleShape).background(Color(0xFFD7263D)), contentAlignment = Alignment.Center) {
        Text(if (n > 9) "9+" else "$n", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CenterNote(text: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, color = Ink, fontSize = 17.sp, textAlign = TextAlign.Center)
    }
}

private val dayFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd")
private val timeFmt = DateTimeFormatter.ofPattern("MM-dd HH:mm")
private fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(dayFmt)
private fun stamp(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(timeFmt)

@Composable
private fun MessageList(lines: List<ChatLine>, myUid: String, onViewProfile: (String) -> Unit) {
    val state = rememberLazyListState()
    LaunchedEffect(lines.size) { if (lines.isNotEmpty()) state.scrollToItem(lines.size - 1) }
    LazyColumn(state = state, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Spacer(Modifier.size(4.dp)) }
        lines.forEachIndexed { i, l ->
            if (i == 0 || day(lines[i - 1].atMs) != day(l.atMs)) item(key = "d${l.id}") {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Pill(day(l.atMs), wide = false) }
            }
            item(key = l.id) {
                if (l.system) Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) { Pill(l.body, wide = true) }
                else ChatBubble(l, mine = l.senderId == myUid, onViewProfile)
            }
        }
        item { Spacer(Modifier.size(6.dp)) }
    }
}

@Composable
private fun Pill(text: String, wide: Boolean) {
    Text(text, color = Color.White, fontSize = if (wide) 14.sp else 16.sp, textAlign = TextAlign.Center,
        modifier = Modifier.let { if (wide) it.fillMaxWidth() else it }.clip(RoundedCornerShape(16.dp)).background(Color(0xFF9A9080))
            .padding(horizontal = 18.dp, vertical = 5.dp))
}

@Composable
private fun ChatBubble(l: ChatLine, mine: Boolean, onViewProfile: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        if (!mine) { Avatar(l, onViewProfile); Spacer(Modifier.width(8.dp)) }
        Column(Modifier.weight(1f, fill = false), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (l.vip > 0) VipTag(l.vip)
                Text((l.tag?.let { "($it)" } ?: "") + l.name, color = Ink, fontSize = 15.sp, modifier = Modifier.padding(start = 4.dp))
            }
            Column(
                Modifier.padding(top = 2.dp).widthIn(max = 280.dp).background(if (mine) BubbleMine else Bubble, RoundedCornerShape(3.dp))
                    .border(BorderStroke(1.5.dp, BubbleBorder), RoundedCornerShape(3.dp)).padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(l.body, color = Ink, fontSize = 16.sp)
                if (l.atMs > 0) Text(stamp(l.atMs), color = InkDim, fontSize = 11.sp, modifier = Modifier.align(Alignment.End).padding(top = 4.dp))
            }
        }
        if (mine) { Spacer(Modifier.width(8.dp)); Avatar(l, onViewProfile) }
    }
}

@Composable
private fun Avatar(l: ChatLine, onViewProfile: (String) -> Unit) {
    Box(Modifier.size(46.dp).clip(RoundedCornerShape(3.dp)).clickable(enabled = l.senderId != null) { l.senderId?.let(onViewProfile) }) {
        LordAvatar(avatar = l.avatar, avatarUrl = null, size = 46.dp)
    }
}

@Composable
private fun VipTag(v: Int) {
    Column(
        Modifier.background(Brush.verticalGradient(listOf(Color(0xFFE0A030), Color(0xFF9C2A1E))), RoundedCornerShape(3.dp)).padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("$v", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, lineHeight = 11.sp)
        Text("VIP", color = Color(0xFFFFE6A0), fontSize = 8.sp, fontWeight = FontWeight.Bold, lineHeight = 8.sp)
    }
}

@Composable
private fun RoomList(rooms: List<ChatRoom>, onOpen: (ChatRoom) -> Unit, onCreate: () -> Unit) {
    if (rooms.isEmpty()) {
        Box(Modifier.fillMaxSize().clickable(onClick = onCreate).testTag("chat_create_empty"), contentAlignment = Alignment.Center) {
            Text("Tap to create a new chat", color = Ink, fontSize = 18.sp)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(rooms, key = { it.id }) { r ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Color(0x22000000)).clickable { onOpen(r) }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("⛺", fontSize = 28.sp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.name, color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
                    Text("${r.members.size} lords • " + (r.lastBody ?: "No messages yet"), color = InkDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (r.unread > 0) Dot(r.unread, Modifier)
            }
        }
        item {
            Box(Modifier.fillMaxWidth().clickable(onClick = onCreate).padding(14.dp), contentAlignment = Alignment.Center) {
                Text("＋ Create a new chat room", color = Ink, fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun SmallAction(text: String, onClick: () -> Unit) {
    Text(text, color = Color(0xFF2A1F14), fontSize = 13.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFFD8C08A)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 4.dp))
}

/** The ≡ panel: Friends (my friends, add, requests, blocked) and Chatroom (create). */
@Composable
private fun OptionsDialog(requests: Int, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Box {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Parchment).border(BorderStroke(3.dp, Color(0xFF3A3530)), RoundedCornerShape(6.dp))
                    .padding(vertical = 18.dp, horizontal = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SectionTitle("Friends")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    OptionTile("👥", "My Friends", "chat_opt_friends") { onPick("FRIENDS") }
                    OptionTile("➕", "Add Friend", "chat_opt_add") { onPick("ADD") }
                    OptionTile("📨", "Requests", "chat_opt_requests", badge = requests) { onPick("REQUESTS") }
                    OptionTile("🚫", "Block Users", "chat_opt_blocks") { onPick("BLOCKS") }
                }
                SectionTitle("Chatroom")
                OptionTile("⛺", "Create Chatroom", "chat_opt_create") { onPick("CREATE") }
            }
            Box(
                Modifier.align(Alignment.TopEnd).padding(4.dp).size(36.dp).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color(0xFFE05A3A), Color(0xFF8A1E12)))).clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) { Text("✕", color = Color(0xFFFFE6A0), fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun SectionTitle(t: String) {
    Text("— $t —", color = Color(0xFF8A3A2A), fontSize = 20.sp, fontFamily = FontFamily.Serif)
}

@Composable
private fun OptionTile(icon: String, label: String, tag: String, badge: Int = 0, onClick: () -> Unit) {
    Column(Modifier.width(76.dp).clickable(onClick = onClick).testTag(tag), horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Box(Modifier.size(62.dp).background(Color(0xFFA89A86), RoundedCornerShape(3.dp)), contentAlignment = Alignment.Center) { Text(icon, fontSize = 30.sp) }
            if (badge > 0) Dot(badge, Modifier.align(Alignment.TopEnd))
        }
        Text(label, color = Ink, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
private fun PersonRow(p: ChatPerson, actions: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        LordAvatar(avatar = p.avatar ?: "crest:1", avatarUrl = null, size = 36.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(p.username, color = ParchmentText, fontSize = 15.sp, maxLines = 1)
            Text("Power ${formatCompact(p.power)}", color = Color(0xFFA8A090), fontSize = 11.sp)
        }
        actions()
    }
}

@Composable
private fun PeopleDialog(title: String, people: List<ChatPerson>, empty: String, onDismiss: () -> Unit, actions: @Composable (ChatPerson) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Color(0xFF1E1A16),
        title = { Text(title, color = ChatGold, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (people.isEmpty()) Text(empty, color = Color(0xFFA8A090))
                people.forEach { p -> PersonRow(p) { actions(p) } }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = ChatGold) } }
    )
}

@Composable
private fun RequestsDialog(incoming: List<ChatPerson>, outgoing: List<ChatPerson>, onRespond: (String, Boolean) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Color(0xFF1E1A16),
        title = { Text("Friend requests", color = ChatGold, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text("To you", color = ChatGold, fontSize = 13.sp)
                if (incoming.isEmpty()) Text("None right now.", color = Color(0xFFA8A090), fontSize = 13.sp)
                incoming.forEach { p -> PersonRow(p) { SmallAction("Accept") { onRespond(p.id, true) }; Spacer(Modifier.width(4.dp)); SmallAction("No") { onRespond(p.id, false) } } }
                Spacer(Modifier.size(10.dp))
                Text("Sent by you", color = ChatGold, fontSize = 13.sp)
                if (outgoing.isEmpty()) Text("None waiting.", color = Color(0xFFA8A090), fontSize = 13.sp)
                outgoing.forEach { p -> PersonRow(p) { Text("waiting", color = Color(0xFFA8A090), fontSize = 12.sp) } }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = ChatGold) } }
    )
}

@Composable
private fun BlocksDialog(blocked: List<ChatPerson>, onBlock: (String) -> Unit, onUnblock: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Color(0xFF1E1A16),
        title = { Text("Blocked lords", color = ChatGold, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                Text("You won't see messages from blocked lords, and they can't add you to rooms or send friend requests.",
                    color = Color(0xFFA8A090), fontSize = 12.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(name, { name = it.take(28) }, label = { Text("Lord's name") }, singleLine = true, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(6.dp))
                    SmallAction("Block") { if (name.isNotBlank()) { onBlock(name); name = "" } }
                }
                Spacer(Modifier.size(6.dp))
                if (blocked.isEmpty()) Text("No one is blocked.", color = Color(0xFFA8A090), fontSize = 13.sp)
                blocked.forEach { p -> PersonRow(p) { SmallAction("Unblock") { onUnblock(p.id) } } }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = ChatGold) } }
    )
}

@Composable
private fun NameDialog(title: String, label: String, go: String, onGo: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Color(0xFF1E1A16),
        title = { Text(title, color = ChatGold, fontWeight = FontWeight.Bold) },
        text = { OutlinedTextField(name, { name = it.take(28) }, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { onGo(name) }, enabled = name.isNotBlank()) { Text(go, color = ChatGold, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Color(0xFFA8A090)) } }
    )
}

/** Pick room members: tick friends and/or type names separated by commas. */
@Composable
private fun MembersDialog(title: String, showName: Boolean, friends: List<ChatPerson>, onGo: (String, List<String>) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var typed by remember { mutableStateOf("") }
    val picked = remember { mutableStateListOf<String>() }
    val all = (picked + ChatRules.parseNames(typed)).distinctBy { it.lowercase() }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Color(0xFF1E1A16),
        title = { Text(title, color = ChatGold, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (showName) OutlinedTextField(name, { name = it.take(40) }, label = { Text("Room name") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("room_name"))
                if (friends.isNotEmpty()) Text("Friends", color = ChatGold, fontSize = 13.sp)
                friends.forEach { f ->
                    Row(Modifier.fillMaxWidth().clickable { if (f.username in picked) picked.remove(f.username) else picked.add(f.username) },
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = f.username in picked, onCheckedChange = { on -> if (on) picked.add(f.username) else picked.remove(f.username) },
                            colors = CheckboxDefaults.colors(checkedColor = ChatGold))
                        Text(f.username, color = ParchmentText)
                    }
                }
                OutlinedTextField(typed, { typed = it }, label = { Text("Or type names, separated by commas") },
                    modifier = Modifier.fillMaxWidth().testTag("room_members"))
                Text("${all.size} lord(s) • up to ${ChatRules.MAX_ROOM} per room", color = Color(0xFFA8A090), fontSize = 12.sp)
            }
        },
        confirmButton = {
            val ok = all.isNotEmpty() || (showName && name.isNotBlank())
            TextButton(onClick = { onGo(name, all) }, enabled = ok) {
                Text(if (showName) "Create" else "Add", color = if (ok) ChatGold else Color(0xFFA8A090), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Color(0xFFA8A090)) } }
    )
}
