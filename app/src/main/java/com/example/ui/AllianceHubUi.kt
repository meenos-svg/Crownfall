package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AllianceApplication
import com.example.data.AllianceMemberInfo
import com.example.data.AllianceOverview
import com.example.data.LeaderboardAlliance
import com.example.data.PlayerEmpire
import com.example.data.RealmKingdom
import com.example.data.formatCompact
import com.example.data.toEpochMs
import com.example.ui.theme.ArcaneEmerald
import com.example.ui.theme.BurnishedCharcoal
import com.example.ui.theme.CrownGold
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.EtchedSteel
import com.example.ui.theme.ForgedIron
import com.example.ui.theme.GildedHighlight
import com.example.ui.theme.MonoStatStyle
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.RoyalAzure
import com.example.ui.theme.WarCrimson
import com.example.ui.theme.WeatheredAsh

/** Crest colour key -> colour. */
fun crestColor(key: String): Color = when (key) {
    "GOLD" -> CrownGold
    "EMERALD" -> ArcaneEmerald
    "ROYAL" -> RoyalAzure
    "OBSIDIAN" -> Color(0xFF6E6A80)
    else -> WarCrimson
}

/** "just now", "5m ago", "3h ago", "2d ago". */
fun agoText(epochMs: Long, nowMs: Long): String {
    if (epochMs <= 0L) return "—"
    val mins = ((nowMs - epochMs) / 60_000L).coerceAtLeast(0L)
    return when {
        mins < 2 -> "just now"
        mins < 60 -> "${mins}m ago"
        mins < 60 * 24 -> "${mins / 60}h ago"
        else -> "${mins / (60 * 24)}d ago"
    }
}

/** R5 leader, R4 officer, R3-R1 members. */
@Composable
fun AllianceRankBadge(rank: Int) {
    val color = when (rank) {
        5 -> CrownGold
        4 -> GildedHighlight
        3 -> RoyalAzure
        else -> WeatheredAsh
    }
    Surface(color = BurnishedCharcoal, border = BorderStroke(1.dp, color), shape = RoundedCornerShape(6.dp)) {
        Text("R$rank", style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

// ------------------------------------------------------------------ Home

@Composable
fun AllianceHomePanel(
    overview: AllianceOverview?,
    myRank: Int,
    nowEpochMs: Long,
    onEditSettings: () -> Unit,
    onEditAnnouncement: () -> Unit,
    recommendedTech: com.example.data.TechNodeState? = null,
    onOpenTech: () -> Unit = {}
) {
    if (overview == null) {
        Box(Modifier.fillMaxSize().padding(24.dp)) {
            Text("Gathering the war council…", color = WeatheredAsh)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { AnnouncementCard(overview, canEdit = myRank >= 4, nowEpochMs = nowEpochMs, onEdit = onEditAnnouncement) }
        // Issue #181: the tech the leaders marked Recommended, so everyone knows what to donate to.
        recommendedTech?.let { n ->
            item {
                ObsidianCard(highlightBorder = CrownGold) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenTech).testTag("alliance_recommended_tech")) {
                        Text(n.def.icon, fontSize = 26.sp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("★ RECOMMENDED TECH", style = MaterialTheme.typography.labelMedium, color = CrownGold)
                            Text("${n.def.title} • Lv ${n.level}/${n.def.maxLevel}", style = MaterialTheme.typography.titleSmall, color = ParchmentIvory)
                            Text(when {
                                n.maxed -> "Maxed"
                                n.full -> "Full • waiting for a leader to research"
                                else -> "${(n.progress * 100).toInt()}% filled • tap to donate"
                            }, style = MaterialTheme.typography.bodySmall, color = WeatheredAsh)
                        }
                        Text("Donate ›", color = CrownGold, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        item {
            ObsidianCard(highlightBorder = crestColor(overview.crest)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CrestBadge(overview.crest, 32.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("[${overview.tag}] ${overview.name}", style = MaterialTheme.typography.titleMedium,
                        color = ParchmentIvory, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (myRank == 5) {
                        TextButton(onClick = onEditSettings) {
                            Text("Settings", color = CrownGold, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                if (overview.motto.isNotBlank()) {
                    Text("“${overview.motto}”", style = MaterialTheme.typography.bodyMedium, color = WeatheredAsh)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Led by ${overview.leader ?: "—"} • ${overview.realmName ?: ""} • " +
                        if (overview.openJoin) "Open to all" else "Ask to join",
                    style = MaterialTheme.typography.bodySmall, color = WeatheredAsh
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Power", formatCompact(overview.power), Modifier.weight(1f))
                StatTile("Lords", "${overview.members}/30", Modifier.weight(1f))
                StatTile("Rank", "#${overview.rankRealm} realm", Modifier.weight(1f), sub = "#${overview.rankGlobal} overall")
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Landmarks", "${overview.landmarks.size}", Modifier.weight(1f))
                StatTile("Strongholds", "${overview.strongholds}", Modifier.weight(1f))
                StatTile("Battles", "${overview.wins}W ${overview.losses}L", Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Dragons slain", "${overview.dragonKills}", Modifier.weight(1f))
                StatTile("Dragon damage", formatCompact(overview.dragonDamage), Modifier.weight(1f))
                StatTile("Tech", "${overview.tech.march + overview.tech.yield + overview.tech.attack + overview.tech.defense}",
                    Modifier.weight(1f), sub = "levels")
            }
        }
        if (overview.landmarks.isNotEmpty()) {
            item {
                ObsidianCard {
                    Text("TERRITORY", style = MaterialTheme.typography.labelMedium, color = CrownGold)
                    Text(overview.landmarks.joinToString(" • "), style = MaterialTheme.typography.bodyMedium, color = ParchmentIvory)
                }
            }
        }
        item { Text("RECENT BATTLES", style = MaterialTheme.typography.labelMedium, color = CrownGold) }
        if (overview.activity.isEmpty()) {
            item { Text("No battles yet. Sound a rally!", style = MaterialTheme.typography.bodySmall, color = WeatheredAsh) }
        }
        items(overview.activity) { a ->
            val good = a.good
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (good) ArcaneEmerald else EmberCrimson))
                Spacer(Modifier.width(8.dp))
                val line = when {
                    a.kind == "DRAGON" -> if (a.victory) "${a.attacker} slew ${a.defender}!" else "${a.attacker} struck ${a.defender}"
                    a.oursAttacking -> if (a.victory) "${a.attacker} defeated ${a.defender}" else "${a.attacker} was repelled by ${a.defender}"
                    else -> if (a.victory) "${a.attacker} broke ${a.defender}" else "${a.defender} held off ${a.attacker}"
                }
                Text(line, style = MaterialTheme.typography.bodySmall, color = ParchmentIvory, modifier = Modifier.weight(1f),
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(agoText(a.at.toEpochMs(), nowEpochMs), style = MonoStatStyle, color = WeatheredAsh)
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
fun AnnouncementCard(overview: AllianceOverview, canEdit: Boolean, nowEpochMs: Long, onEdit: () -> Unit) {
    if (overview.announcement.isBlank() && !canEdit) return
    ObsidianCard(highlightBorder = CrownGold) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Icon(Icons.Filled.PushPin, null, tint = CrownGold, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("ANNOUNCEMENT", style = MaterialTheme.typography.labelMedium, color = CrownGold, modifier = Modifier.weight(1f))
            if (canEdit) {
                TextButton(onClick = onEdit) {
                    Text(if (overview.announcement.isBlank()) "Pin one" else "Edit", color = CrownGold,
                        style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        if (overview.announcement.isBlank()) {
            Text("Nothing pinned. Pin orders for the whole alliance to see.", style = MaterialTheme.typography.bodySmall,
                color = WeatheredAsh)
        } else {
            Text(overview.announcement, style = MaterialTheme.typography.bodyLarge, color = ParchmentIvory)
            Text("— ${overview.announcementBy ?: "Council"}, ${agoText(overview.announcementAt.toEpochMs(), nowEpochMs)}",
                style = MaterialTheme.typography.bodySmall, color = WeatheredAsh)
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier, sub: String? = null) {
    Surface(color = ForgedIron, border = BorderStroke(1.dp, EtchedSteel), shape = RoundedCornerShape(10.dp), modifier = modifier) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = WeatheredAsh, maxLines = 1)
            Text(value, style = MaterialTheme.typography.titleMedium, color = GildedHighlight, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = MaterialTheme.typography.labelSmall, color = WeatheredAsh, maxLines = 1)
        }
    }
}

@Composable
fun AnnouncementDialog(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ForgedIron,
        title = { Text("Pinned announcement", color = CrownGold) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 300) text = it },
                    placeholder = { Text("Orders for the alliance…") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("${text.length}/300 • Everyone sees this at the top of Home and Chat.",
                    style = MaterialTheme.typography.bodySmall, color = WeatheredAsh)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text.trim()) }) { Text("Pin", color = CrownGold) } },
        dismissButton = {
            Row {
                if (current.isNotBlank()) {
                    TextButton(onClick = { onSave("") }) { Text("Remove", color = EmberCrimson) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel", color = WeatheredAsh) }
            }
        }
    )
}

@Composable
fun AllianceSettingsDialog(
    overview: AllianceOverview,
    onSave: (name: String, tag: String, motto: String, crest: String, openJoin: Boolean, minPower: Long) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(overview.name) }
    var tag by remember { mutableStateOf(overview.tag) }
    var motto by remember { mutableStateOf(overview.motto) }
    var crest by remember { mutableStateOf(overview.crest) }
    var open by remember { mutableStateOf(overview.openJoin) }
    var minPowerText by remember { mutableStateOf(if (overview.minPower > 0) overview.minPower.toString() else "") }
    val tagOk = tag.matches(Regex("[A-Z0-9]{2,5}"))
    val minPower = minPowerText.toLongOrNull() ?: 0L
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ForgedIron,
        title = { Text("[${overview.tag}] settings", color = CrownGold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(value = name, onValueChange = { if (it.length <= 32) name = it },
                    label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = tag,
                    onValueChange = { t -> tag = t.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(5) },
                    label = { Text("Tag (2-5 letters or numbers)") }, singleLine = true, isError = !tagOk,
                    modifier = Modifier.fillMaxWidth().testTag("alliance_settings_tag")
                )
                OutlinedTextField(value = motto, onValueChange = { if (it.length <= 120) motto = it },
                    label = { Text("Motto") }, modifier = Modifier.fillMaxWidth())
                Text("Crest colour", style = MaterialTheme.typography.labelMedium, color = WeatheredAsh)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("CRIMSON", "GOLD", "OBSIDIAN", "EMERALD", "ROYAL").forEach { c ->
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(crestColor(c))
                                .then(if (crest == c) Modifier.background(Color.White.copy(alpha = 0.25f)) else Modifier)
                                .clickable { crest = c },
                            contentAlignment = Alignment.Center
                        ) {
                            CrestBadge(c, 30.dp)
                            if (crest == c) Text("✓", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text("Who can join", style = MaterialTheme.typography.labelMedium, color = WeatheredAsh)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    JoinModeChoice("Open to all", open, Modifier.weight(1f).testTag("alliance_open")) { open = true }
                    JoinModeChoice("Ask to join", !open, Modifier.weight(1f).testTag("alliance_closed")) { open = false }
                }
                Text(if (open) "Anyone strong enough can join straight away." else "Lords send a request; R4/R5 approve it.",
                    style = MaterialTheme.typography.bodySmall, color = WeatheredAsh)
                OutlinedTextField(
                    value = minPowerText,
                    onValueChange = { t -> minPowerText = t.filter { it.isDigit() }.take(13) },
                    label = { Text("Power required to join") },
                    placeholder = { Text("0 = anyone") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    supportingText = {
                        Text(if (minPower > 0) "Lords under ${formatCompact(minPower)} power can't join or ask. Invites skip this."
                             else "No requirement.")
                    },
                    modifier = Modifier.fillMaxWidth().testTag("alliance_min_power")
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name.trim(), tag, motto.trim(), crest, open, minPower) },
                enabled = name.trim().length >= 3 && tagOk
            ) {
                Text("Save", color = CrownGold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = WeatheredAsh) } }
    )
}

@Composable
private fun JoinModeChoice(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        color = if (selected) WarCrimson else BurnishedCharcoal,
        border = BorderStroke(1.dp, if (selected) CrownGold else EtchedSteel),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Text(
            (if (selected) "✓ " else "") + label,
            color = if (selected) CrownGold else ParchmentIvory,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 10.dp)
        )
    }
}

// ------------------------------------------------------------------ Members

private enum class MemberSort(val label: String) { RANK("Rank"), POWER("Power"), ACTIVE("Active"), GIVEN("Given") }

@Composable
fun AllianceMembersPanel(
    empire: PlayerEmpire,
    members: List<AllianceMemberInfo>,
    applications: List<AllianceApplication>,
    kingdoms: List<RealmKingdom>,
    allianceTag: String,
    nowEpochMs: Long,
    onInviteLord: (RealmKingdom) -> Unit,
    onToggleOfficer: (String) -> Unit,
    onTransferLeadership: (String) -> Unit,
    onKickMember: (String, Long) -> Unit,
    onSetRank: (String, Int) -> Unit,
    onRespondApplication: (AllianceApplication, Boolean) -> Unit,
    onLeaveOrDisband: () -> Unit,
    onViewProfile: (String) -> Unit
) {
    val me = members.firstOrNull { it.id == empire.userId }
    val myRank = me?.rank ?: 1
    val canManage = myRank >= 4
    val isLeader = myRank == 5
    var sort by remember { mutableStateOf(MemberSort.RANK) }
    var expanded by remember { mutableStateOf<String?>(null) }
    var showInvite by remember { mutableStateOf(false) }

    val sorted = remember(members, sort) {
        when (sort) {
            MemberSort.RANK -> members.sortedWith(compareByDescending<AllianceMemberInfo> { it.rank }.thenByDescending { it.power })
            MemberSort.POWER -> members.sortedByDescending { it.power }
            MemberSort.ACTIVE -> members.sortedByDescending { it.lastSeenMs }
            MemberSort.GIVEN -> members.sortedByDescending { it.aidGiven + it.techGiven * 150L }
        }
    }
    val unaffiliated = remember(kingdoms, members) {
        val ids = members.map { it.id }.toSet()
        kingdoms.filter { it.ownerUid !in ids && it.allianceId.isBlank() && !it.isBot }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (canManage && applications.isNotEmpty()) {
            item { Text("JOIN REQUESTS (${applications.size})", style = MaterialTheme.typography.labelMedium, color = CrownGold) }
            items(applications, key = { "app-" + it.id }) { app ->
                val who = app.players
                ObsidianCard(highlightBorder = CrownGold.copy(alpha = 0.7f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onViewProfile(app.playerId) }) {
                        LordAvatar(avatar = who?.avatar ?: "crest:1", avatarUrl = who?.avatarUrl, size = 38.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(who?.username ?: "A lord", style = MaterialTheme.typography.titleSmall, color = ParchmentIvory)
                            Text("Keep Lv.${who?.keepLevel ?: 1} • PWR ${formatCompact(who?.power ?: 0)} • ${agoText(app.createdAt.toEpochMs(), nowEpochMs)}",
                                style = MaterialTheme.typography.bodySmall, color = WeatheredAsh)
                        }
                    }
                    if (app.message.isNotBlank()) {
                        Text("“${app.message}”", style = MaterialTheme.typography.bodySmall, color = ParchmentIvory)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GildedButton(text = "Accept", onClick = { onRespondApplication(app, true) }, modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = { onRespondApplication(app, false) }, border = BorderStroke(1.dp, EmberCrimson),
                            modifier = Modifier.weight(1f).height(44.dp)) {
                            Text("Decline", color = EmberCrimson)
                        }
                    }
                }
            }
        }

        if (canManage) {
            item {
                GildedButton(
                    text = "Invite Unaffiliated Lord (${unaffiliated.size})",
                    icon = Icons.Filled.PersonAdd,
                    enabled = unaffiliated.isNotEmpty(),
                    onClick = { showInvite = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${members.size}/30", style = MonoStatStyle, color = WeatheredAsh, modifier = Modifier.weight(1f))
                MemberSort.entries.forEach { s ->
                    val on = s == sort
                    Surface(
                        color = if (on) CrownGold else ForgedIron,
                        border = BorderStroke(1.dp, if (on) CrownGold else EtchedSteel),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.clickable { sort = s }
                    ) {
                        Text(s.label, style = MaterialTheme.typography.labelSmall,
                            color = if (on) com.example.ui.theme.DarkInkOnGold else ParchmentIvory,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                    }
                }
            }
        }

        items(sorted, key = { it.id }) { m ->
            val isMe = m.id == empire.userId
            val online = nowEpochMs - m.lastSeenMs < 10 * 60_000L
            ObsidianCard(highlightBorder = if (m.rank == 5) CrownGold else EtchedSteel) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { expanded = if (expanded == m.id) null else m.id }
                ) {
                    Box {
                        LordAvatar(avatar = m.avatar, avatarUrl = m.avatarUrl, size = 42.dp,
                            ringColor = if (m.rank == 5) CrownGold else EtchedSteel)
                        if (online && !m.isBot) {
                            Box(Modifier.align(Alignment.BottomEnd).size(11.dp).clip(CircleShape).background(ArcaneEmerald))
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AllianceRankBadge(m.rank)
                            Spacer(Modifier.width(6.dp))
                            Text(m.name + if (isMe) " (you)" else "", style = MaterialTheme.typography.titleSmall,
                                color = if (isMe) GildedHighlight else ParchmentIvory, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            "PWR ${formatCompact(m.power)} • Keep ${m.keepLevel} • " +
                                if (m.isBot) "AI lord" else if (online) "online" else "seen ${agoText(m.lastSeenMs, nowEpochMs)}",
                            style = MaterialTheme.typography.bodySmall, color = WeatheredAsh
                        )
                    }
                }
                if (expanded == m.id) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Aid given ${formatCompact(m.aidGiven)} • Research ${m.techGiven}× • Rallies ${m.rallies} • Dragon ${formatCompact(m.dragonDamage)}",
                        style = MonoStatStyle, color = ParchmentIvory
                    )
                    m.joinedAt?.let {
                        Text("Member since ${agoText(it.toEpochMs(), nowEpochMs)}", style = MaterialTheme.typography.bodySmall,
                            color = WeatheredAsh)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallAction("Profile", ParchmentIvory) { onViewProfile(m.id) }
                        if (canManage && !isMe && m.role == "MEMBER") {
                            (1..3).forEach { r ->
                                SmallAction("R$r", if (m.rank == r) CrownGold else WeatheredAsh) { if (m.rank != r) onSetRank(m.id, r) }
                            }
                        }
                    }
                    if (canManage && !isMe && m.rank < 5) {
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (isLeader) {
                                SmallAction(if (m.role == "OFFICER") "Demote R4" else "Make R4", CrownGold) { onToggleOfficer(m.id) }
                                SmallAction("Pass R5", ParchmentIvory) { onTransferLeadership(m.id) }
                            }
                            if (isLeader || m.rank < 4) {
                                SmallAction("Remove", EmberCrimson) { onKickMember(m.id, m.power) }
                            }
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onLeaveOrDisband,
                border = BorderStroke(1.dp, EmberCrimson),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(if (isLeader && members.size <= 1) "Disband Alliance" else "Leave Alliance",
                    color = EmberCrimson, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showInvite) {
        AlertDialog(
            onDismissRequest = { showInvite = false },
            containerColor = ForgedIron,
            title = { Text("Invite Lord to [$allianceTag]", color = CrownGold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (unaffiliated.isEmpty()) {
                        Text("Every lord in the realm is already sworn to an alliance.", color = WeatheredAsh)
                    }
                    unaffiliated.sortedByDescending { it.power }.take(8).forEach { lord ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) {
                                Text(lord.lordName, style = MaterialTheme.typography.titleSmall, color = ParchmentIvory)
                                Text("PWR ${formatCompact(lord.power)}", style = MaterialTheme.typography.bodySmall, color = WeatheredAsh)
                            }
                            GildedButton(text = "Invite", onClick = { onInviteLord(lord); showInvite = false })
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showInvite = false }) { Text("Close", color = WeatheredAsh) } }
        )
    }
}

@Composable
private fun SmallAction(label: String, color: Color, onClick: () -> Unit) {
    Surface(
        color = BurnishedCharcoal,
        border = BorderStroke(1.dp, color.copy(alpha = 0.7f)),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
    }
}

// ------------------------------------------------------------------ Rankings

@Composable
fun AllianceLeaderboardPanel(
    myAllianceId: String,
    myRealmId: String,
    onLoad: suspend (String?) -> List<LeaderboardAlliance>
) {
    var realmOnly by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf<List<LeaderboardAlliance>?>(null) }
    LaunchedEffect(realmOnly) {
        rows = null
        rows = onLoad(if (realmOnly) myRealmId else null)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(false to "All realms", true to "My realm").forEach { (v, label) ->
                    val on = realmOnly == v
                    Surface(
                        color = if (on) CrownGold else ForgedIron,
                        border = BorderStroke(1.dp, if (on) CrownGold else EtchedSteel),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.clickable { realmOnly = v }
                    ) {
                        Text(label, style = MaterialTheme.typography.labelLarge,
                            color = if (on) com.example.ui.theme.DarkInkOnGold else ParchmentIvory,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                    }
                }
            }
        }
        val list = rows
        if (list == null) {
            item { Text("Counting banners…", color = WeatheredAsh) }
        } else {
            items(list.withIndex().toList(), key = { it.value.id }) { (i, a) ->
                val mine = a.id == myAllianceId
                ObsidianCard(highlightBorder = if (mine) CrownGold else if (i < 3) GildedHighlight.copy(alpha = 0.5f) else EtchedSteel) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("#${i + 1}", style = MaterialTheme.typography.titleMedium,
                            color = if (i < 3) CrownGold else WeatheredAsh, modifier = Modifier.width(44.dp))
                        CrestBadge(a.crest, 26.dp)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text("[${a.tag}] ${a.name}", style = MaterialTheme.typography.titleSmall,
                                color = if (mine) GildedHighlight else ParchmentIvory, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${a.realmName} • ${a.members}/30 • ${a.landmarks} landmarks • ${a.dragonKills} dragons",
                                style = MaterialTheme.typography.bodySmall, color = WeatheredAsh, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(formatCompact(a.power), style = MonoStatStyle, color = GildedHighlight)
                    }
                }
            }
        }
    }
}
