package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.Gear
import com.example.data.GearRarity
import com.example.data.GearSlot
import com.example.data.Lord
import com.example.data.LordProfile
import com.example.data.LordSkin
import com.example.data.PlayerEmpire
import com.example.data.formatCompact
import com.example.data.lordTitle
import com.example.data.nextTitleAt
import com.example.ui.theme.BurnishedCharcoal
import com.example.ui.theme.CrownGold
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.EtchedSteel
import com.example.ui.theme.ForgedIron
import com.example.ui.theme.GildedHighlight
import com.example.ui.theme.MonoStatStyle
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.RoyalAzure
import com.example.ui.theme.WeatheredAsh
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val BannerRed = Color(0xFF5A1A17)
private val BannerRedDark = Color(0xFF3A100E)
private val ProfileGold = Color(0xFFF1DFAE)

/** Gear slots down each side of the lord: main-hand, helmet, chest on the left; off-hand, boots, accessory on the right. */
private val LeftSlots = listOf(GearSlot.MAIN_HAND, GearSlot.HELMET, GearSlot.CHEST)
private val RightSlots = listOf(GearSlot.OFF_HAND, GearSlot.BOOTS, GearSlot.ACCESSORY)

/**
 * A lord's profile, full screen: the painted lord in the great hall with their gear down both sides,
 * power and rank under them, and a red banner with level, title progress and motto.
 * Opens for yourself (tap your avatar) with edit buttons, or for any other lord (from their castle,
 * the alliance roster) with Mail and Invite.
 */
@Composable
fun LordProfileSheet(
    playerId: String,
    isMe: Boolean,
    myAllianceId: String,
    reloadKey: Any?,
    loadProfile: suspend (String) -> Result<LordProfile>,
    canInvite: Boolean,
    onInvite: () -> Unit,
    onChangeAvatar: () -> Unit,
    onRename: (String) -> Unit,
    onSetMotto: (String) -> Unit,
    onDismiss: () -> Unit,
    onOpenTalents: () -> Unit = {},
    onOpenHeroes: () -> Unit = {},
    myEmpire: PlayerEmpire? = null,
    armory: ArmoryActions = ArmoryActions(),
    onMail: (String) -> Unit = {},
    onSetLordSkin: (LordSkin) -> Unit = {},
    onOpenRankings: () -> Unit = {},
    onSignOut: () -> Unit = {}
) {
    val result by produceState<Result<LordProfile>?>(initialValue = null, playerId, reloadKey) {
        value = loadProfile(playerId)
    }
    var mottoOverride by remember(playerId) { mutableStateOf<String?>(null) }
    var editMotto by remember { mutableStateOf(false) }
    var editName by remember { mutableStateOf(false) }
    var gearOpen by remember { mutableStateOf<GearSlot?>(null) }
    var armoryOpen by remember { mutableStateOf(false) }
    var recordOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var skinOverride by remember(playerId) { mutableStateOf<LordSkin?>(null) }
    var pickerOpen by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xFF0B0806))) {
            val profile = result?.getOrNull()
            when {
                result == null -> CircularProgressIndicator(color = CrownGold, modifier = Modifier.align(Alignment.Center))
                profile == null -> Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(result?.exceptionOrNull()?.localizedMessage ?: "This lord's records are lost.",
                        color = WeatheredAsh, textAlign = TextAlign.Center)
                    TextButton(onClick = onDismiss) { Text("Close", color = CrownGold) }
                }
                else -> ProfileBody(
                    profile = profile,
                    motto = mottoOverride ?: profile.motto,
                    skin = skinOverride ?: LordSkin.of(profile.lordSkin),
                    onLord = { if (isMe) pickerOpen = true },
                    isMe = isMe,
                    myAllianceId = myAllianceId,
                    empire = if (isMe) myEmpire else null,
                    canInvite = canInvite && profile.allianceTag.isNullOrBlank() && !profile.isBot,
                    onClose = onDismiss,
                    onRename = { editName = true },
                    onEditMotto = { editMotto = true },
                    onGear = { gearOpen = it },
                    onRecord = { recordOpen = true },
                    onTalents = onOpenTalents,
                    onHeroes = onOpenHeroes,
                    onRankings = onOpenRankings,
                    onAvatar = onChangeAvatar,
                    onSettings = { settingsOpen = true },
                    onMail = { onMail(profile.username) },
                    onInvite = onInvite
                )
            }
        }

        // ---- small windows over the profile
        val profile = result?.getOrNull()
        gearOpen?.let { slot ->
            val emp = myEmpire
            if (emp != null) GearDialog(emp, slot, onOpenArmory = { gearOpen = null; armoryOpen = true }, onDismiss = { gearOpen = null })
        }
        if (armoryOpen && myEmpire != null) {
            ArmoryScreen(myEmpire, armory, onDismiss = { armoryOpen = false })
        }
        if (pickerOpen) LordPicker(
            current = skinOverride ?: LordSkin.of(profile?.lordSkin),
            onChoose = { skinOverride = it; onSetLordSkin(it); pickerOpen = false },
            onDismiss = { pickerOpen = false }
        )
        if (recordOpen && profile != null) WarRecordDialog(profile) { recordOpen = false }
        if (settingsOpen) AlertDialog(
            onDismissRequest = { settingsOpen = false },
            containerColor = ForgedIron,
            title = { Text("Settings", color = CrownGold, fontFamily = FontFamily.Serif) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    NotificationSettings()
                    // part 105: Sign out lives here now (the War tab is gone)
                    Spacer(Modifier.height(14.dp))
                    TextButton(onClick = { settingsOpen = false; onSignOut() }, modifier = Modifier.fillMaxWidth().testTag("sign_out_button")) {
                        Text("Sign out", color = EmberCrimson, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { settingsOpen = false }) { Text("Done", color = CrownGold) } }
        )
        if (editMotto) {
            var text by remember { mutableStateOf(mottoOverride ?: profile?.motto.orEmpty()) }
            AlertDialog(
                onDismissRequest = { editMotto = false },
                containerColor = ForgedIron,
                title = { Text("Your house motto", color = CrownGold) },
                text = {
                    Column {
                        OutlinedTextField(value = text, onValueChange = { text = it.take(120) }, singleLine = false,
                            modifier = Modifier.fillMaxWidth())
                        Text("${text.length}/120", style = MaterialTheme.typography.labelSmall, color = WeatheredAsh)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { onSetMotto(text.trim()); mottoOverride = text.trim(); editMotto = false }) {
                        Text("Proclaim", color = CrownGold)
                    }
                },
                dismissButton = { TextButton(onClick = { editMotto = false }) { Text("Cancel", color = WeatheredAsh) } }
            )
        }
        if (editName) {
            var text by remember { mutableStateOf(profile?.username.orEmpty()) }
            AlertDialog(
                onDismissRequest = { editName = false },
                containerColor = ForgedIron,
                title = { Text("Rename your lord", color = CrownGold) },
                text = {
                    OutlinedTextField(value = text, onValueChange = { text = it.take(28) }, singleLine = true,
                        modifier = Modifier.fillMaxWidth())
                },
                confirmButton = {
                    TextButton(onClick = { onRename(text.trim()); editName = false }, enabled = text.trim().length >= 2) {
                        Text("Proclaim", color = CrownGold)
                    }
                },
                dismissButton = { TextButton(onClick = { editName = false }) { Text("Cancel", color = WeatheredAsh) } }
            )
        }
    }
}

@Composable
private fun ProfileBody(
    profile: LordProfile,
    motto: String,
    skin: LordSkin,
    onLord: () -> Unit,
    isMe: Boolean,
    myAllianceId: String,
    empire: PlayerEmpire?,
    canInvite: Boolean,
    onClose: () -> Unit,
    onRename: () -> Unit,
    onEditMotto: () -> Unit,
    onGear: (GearSlot) -> Unit,
    onRecord: () -> Unit,
    onTalents: () -> Unit,
    onHeroes: () -> Unit = {},
    onRankings: () -> Unit = {},
    onAvatar: () -> Unit,
    onSettings: () -> Unit,
    onMail: () -> Unit,
    onInvite: () -> Unit
) {
    val ally = myAllianceId.isNotBlank() && profile.allianceId == myAllianceId
    val nameColor = when { isMe -> CrownGold; ally -> RoyalAzure; else -> ParchmentIvory }

    // The great hall behind everything
    Image(painterResource(R.drawable.img_auth_throne_1795493494572), null, contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize())
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x99000000), Color(0x22000000), Color(0xCC0B0806)))))

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        // ---- top bar: close, name, rename
        Row(
            Modifier.fillMaxWidth().background(Color(0xAA0B0806)).padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose, modifier = Modifier.testTag("profile_close")) {
                Icon(Icons.Filled.Close, "Close", tint = CrownGold, modifier = Modifier.size(28.dp))
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                if (!profile.allianceTag.isNullOrBlank()) {
                    Text("[${profile.allianceTag}] ", color = if (ally || isMe) RoyalAzure else EmberCrimson,
                        fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(profile.username, color = nameColor, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                        fontSize = 21.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    // part 115: an earned title, e.g. Wyrmslayer
                    com.example.data.Cosmetics.titleName(profile.cosmeticTitle)?.let { t ->
                        Text("🐲 $t", color = Color(0xFF3FBF7F), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("profile_title"))
                    }
                }
            }
            if (isMe) IconButton(onClick = onRename) { Icon(Icons.Filled.Edit, "Rename", tint = WeatheredAsh) }
            else Spacer(Modifier.width(48.dp))
        }

        // ---- the lord, banner and gear
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            AllianceBanner(
                tag = profile.allianceTag,
                color = if (ally || isMe) Color(0xFF1F3A6B) else BannerRed,
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(0.42f).fillMaxHeight(0.62f)
            )
            Image(painterResource(skin.res), "Lord ${profile.username}", contentScale = ContentScale.Fit,
                alignment = Alignment.BottomCenter,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.86f).fillMaxHeight(0.94f)
                    .let { if (isMe) it.clickable(onClick = onLord) else it }.testTag("profile_lord"))
            if (isMe) {
                Text("⇄ Change lord", color = ProfileGold, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 56.dp)
                        .background(Color(0xCC1A120B), RoundedCornerShape(12.dp))
                        .border(BorderStroke(1.dp, CrownGold.copy(alpha = 0.6f)), RoundedCornerShape(12.dp))
                        .clickable(onClick = onLord).padding(horizontal = 10.dp, vertical = 4.dp))
            }
            if (profile.isBot) {
                Text("AI LORD", color = WeatheredAsh, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp)
                        .background(Color(0xAA000000), RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
            }
            val tile = (maxHeight * 0.17f).coerceAtMost(86.dp).coerceAtLeast(56.dp)
            if (empire != null) {
                GearColumn(LeftSlots, empire, tile, onGear, Modifier.align(Alignment.CenterStart).padding(start = 10.dp))
                GearColumn(RightSlots, empire, tile, onGear, Modifier.align(Alignment.CenterEnd).padding(end = 10.dp))
            } else {
                // another lord: their face in a small frame, war record at a glance
                Column(Modifier.align(Alignment.TopStart).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    LordAvatar(profile.avatar, profile.avatarUrl, 64.dp, ringColor = nameColor)
                    Text("Keep ${profile.keepLevel}", color = ProfileGold, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                }
                Column(Modifier.align(Alignment.TopEnd).padding(12.dp), horizontalAlignment = Alignment.End) {
                    MiniStat("Win rate", if (profile.battles == 0L) "—" else "${profile.winRatePercent}%")
                    MiniStat("Slain", formatCompact(profile.troopsSlain))
                    MiniStat("Rallies", "${profile.ralliesJoined}")
                }
            }
            // power ribbon across the lord's knees
            PowerRibbon(profile.power, Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp))
        }

        // ---- red banner: rank, level, title progress, id, motto
        RankBanner(profile, motto, isMe, onEditMotto, if (isMe) empire else null)

        // ---- bottom row
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            RoundAction("⚔", "War Record", onClick = onRecord)
            if (isMe) {
                val free = empire?.let { Lord.pointsFree(it) } ?: 0L
                RoundAction("✦", if (free > 0) "Talents: $free" else "Talents", highlight = free > 0, onClick = onTalents)
                RoundAction("🏆", "Rankings", onClick = onRankings)   // part 102: Heroes is on the bottom bar now
                RoundAction("🎭", "Avatar", onClick = onAvatar)
                RoundAction("⚙", "Settings", onClick = onSettings)
            } else {
                if (!profile.isBot) RoundAction("✉", "Mail", onClick = onMail)
                if (canInvite) RoundAction("🤝", "Invite", onClick = onInvite)
            }
        }
    }
}

/** A tall swallow-tailed banner hanging behind the lord, with the alliance tag stitched on. */
@Composable
private fun AllianceBanner(tag: String?, color: Color, modifier: Modifier) {
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            val cloth = Path().apply {
                moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, h); lineTo(w / 2f, h * 0.86f); lineTo(0f, h); close()
            }
            drawPath(cloth, Brush.verticalGradient(listOf(color.copy(alpha = 0.95f), color.copy(alpha = 0.55f)), endY = h))
            val trim = Path().apply {
                moveTo(w * 0.06f, 0f); lineTo(w * 0.06f, h * 0.93f); lineTo(w / 2f, h * 0.80f); lineTo(w * 0.94f, h * 0.93f); lineTo(w * 0.94f, 0f)
            }
            drawPath(trim, CrownGold.copy(alpha = 0.7f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f))
            drawLine(Color(0xFF6B4A22), Offset(-w * 0.08f, 4f), Offset(w * 1.08f, 4f), strokeWidth = 10f) // pole
        }
        Text(
            if (tag.isNullOrBlank()) "♛" else tag,
            color = CrownGold.copy(alpha = 0.85f), fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
            fontSize = if (tag.isNullOrBlank()) 40.sp else 26.sp,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 28.dp)
        )
    }
}

@Composable
private fun GearColumn(slots: List<GearSlot>, e: PlayerEmpire, tile: androidx.compose.ui.unit.Dp, onGear: (GearSlot) -> Unit, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        slots.forEach { GearTile(it, e, tile) { onGear(it) } }
    }
}

/** One worn piece: grade colour and name; empty slots are greyed. */
@Composable
private fun GearTile(slot: GearSlot, e: PlayerEmpire, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val r = Gear.rarity(e, slot)
    val empty = r == GearRarity.UNFORGED
    val c = Color(r.color)
    Box(Modifier.size(size).testTag("gear_${slot.name.lowercase()}")) {
        Box(
            Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))
                .background(
                    if (empty) Brush.verticalGradient(listOf(Color(0xEE1A1612), Color(0xEE0E0B09)))
                    else Brush.radialGradient(listOf(c.copy(alpha = 0.55f), Color(0xEE15100C)))
                )
                .border(BorderStroke(2.dp, if (empty) EtchedSteel else c), RoundedCornerShape(8.dp))
                .border(BorderStroke(1.dp, CrownGold.copy(alpha = 0.35f)), RoundedCornerShape(5.dp))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            GearArt(slot, r, size * 0.82f, Modifier.padding(bottom = 8.dp))
            Text(
                if (empty) slot.title else r.title,
                color = if (empty) WeatheredAsh else ProfileGold, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xAA000000)).padding(vertical = 1.dp),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PowerRibbon(power: Long, modifier: Modifier) {
    Row(
        modifier.background(
            Brush.horizontalGradient(listOf(Color.Transparent, BannerRedDark.copy(alpha = 0.95f), BannerRed, BannerRedDark.copy(alpha = 0.95f), Color.Transparent))
        ).padding(horizontal = 40.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("⚔", color = ProfileGold, fontSize = 18.sp)
        Spacer(Modifier.width(8.dp))
        Text("Power", color = CrownGold, fontFamily = FontFamily.Serif, fontSize = 17.sp)
        Spacer(Modifier.width(8.dp))
        Text("%,d".format(power), color = ProfileGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp)
    }
}

@Composable
private fun RankBanner(profile: LordProfile, motto: String, isMe: Boolean, onEditMotto: () -> Unit, empire: PlayerEmpire? = null) {
    val level = Lord.level(profile.honor)
    val atMax = level >= Lord.MAX_LEVEL
    val lvFrom = Lord.honorForLevel(level)
    val lvTo = if (atMax) lvFrom else Lord.honorForLevel(level + 1)
    val nextTitle = nextTitleAt(profile.honor)
    val clipboard = LocalClipboardManager.current
    Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
        Column(
            Modifier.fillMaxWidth().padding(top = 16.dp)
                .background(Brush.verticalGradient(listOf(BannerRed, BannerRedDark)), RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp))
                .border(BorderStroke(1.dp, CrownGold.copy(alpha = 0.5f)), RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp))
                .padding(start = 14.dp, end = 14.dp, top = 22.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BarRow(
                badge = "Lv $level", badgeColor = Color(0xFF2E6BD6),
                progress = if (atMax) 1f else ((profile.honor - lvFrom).toFloat() / (lvTo - lvFrom).coerceAtLeast(1)).coerceIn(0f, 1f),
                barColor = Color(0xFF3B82F6),
                label = if (atMax) "Highest level" else "${formatCompact(profile.honor - lvFrom)} / ${formatCompact(lvTo - lvFrom)} honor to Lv ${level + 1}"
            )
            BarRow(
                badge = "✦", badgeColor = Color(0xFF8A6D1F),
                progress = if (nextTitle == null) 1f else (profile.honor.toFloat() / nextTitle).coerceIn(0f, 1f),
                barColor = CrownGold,
                label = if (nextTitle == null) "Highest title reached" else "${lordTitle(nextTitle)} at ${formatCompact(nextTitle)} honor"
            )
            // Stamina (issue #189), on your own profile only.
            if (empire != null) {
                var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
                LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000); now = System.currentTimeMillis() } }
                val st = com.example.data.Stamina.now(empire, now)
                val full = com.example.data.Stamina.fullInSecs(empire, now)
                val regen = com.example.data.Stamina.regenPct(empire, now)
                BarRow(
                    badge = "⚡", badgeColor = Color(0xFF1F8A70),
                    progress = (st.toFloat() / com.example.data.Stamina.MAX).coerceIn(0f, 1f),
                    barColor = Color(0xFF2BB58F),
                    label = "Stamina $st / ${com.example.data.Stamina.MAX}" +
                        (if (full > 0) " • full in ${com.example.data.formatCountdown(full * 1000)}" else "") +
                        (if (regen > 0) " • +${if (regen % 1.0 == 0.0) regen.toLong().toString() else String.format(Locale.ROOT, "%.1f", regen)}% recovery" else "")
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                val shortId = profile.id.take(8).uppercase(Locale.ROOT)
                Text("ID: $shortId", color = ParchmentIvory.copy(alpha = 0.8f), fontSize = 13.sp)
                Text("  ⧉", color = CrownGold, fontSize = 15.sp,
                    modifier = Modifier.clickable { clipboard.setText(AnnotatedString(profile.id)) })
                sinceText(profile.createdAt)?.let { Text("   •   $it", color = ParchmentIvory.copy(alpha = 0.6f), fontSize = 12.sp) }
            }
            // the motto, stitched along the hem
            Row(
                Modifier.fillMaxWidth().let { if (isMe) it.clickable(onClick = onEditMotto) else it },
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    when {
                        motto.isNotBlank() -> "“$motto”"
                        isMe -> "Tap to stitch a motto for your house…"
                        else -> "This lord keeps their own counsel."
                    },
                    color = if (motto.isBlank()) ParchmentIvory.copy(alpha = 0.5f) else ProfileGold,
                    fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, fontSize = 14.sp, textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                )
                if (isMe) Icon(Icons.Filled.Edit, "Edit motto", tint = CrownGold.copy(alpha = 0.7f), modifier = Modifier.padding(start = 6.dp).size(14.dp))
            }
        }
        // rank plaque on the banner's pole
        Surface(
            color = Color(0xFF2A211A), border = BorderStroke(1.5.dp, CrownGold), shape = RoundedCornerShape(10.dp),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Text(profile.title, color = ProfileGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 17.sp,
                modifier = Modifier.padding(horizontal = 26.dp, vertical = 4.dp))
        }
    }
}

@Composable
private fun BarRow(badge: String, badgeColor: Color, progress: Float, barColor: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(40.dp).background(Brush.radialGradient(listOf(badgeColor, Color(0xFF15100C))), CircleShape)
                .border(BorderStroke(1.5.dp, CrownGold), CircleShape),
            contentAlignment = Alignment.Center
        ) { Text(badge, color = ProfileGold, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.weight(1f).height(22.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF15100C))
                .border(BorderStroke(1.dp, Color(0xFF6B4A22)), RoundedCornerShape(4.dp))
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(Brush.verticalGradient(listOf(barColor, barColor.copy(alpha = 0.6f)))))
            Text(label, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 6.dp))
        }
    }
}

@Composable
private fun RoundAction(icon: String, label: String, highlight: Boolean = false, onClick: () -> Unit) {
    Column(Modifier.width(78.dp).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(54.dp).background(Brush.radialGradient(listOf(Color(0xFF3A2C1E), Color(0xFF120D09))), CircleShape)
                .border(BorderStroke(2.dp, if (highlight) CrownGold else Color(0xFF8A6D3B)), CircleShape),
            contentAlignment = Alignment.Center
        ) { Text(icon, fontSize = 24.sp, color = ProfileGold) }
        Text(label, color = if (highlight) CrownGold else ParchmentIvory, fontSize = 12.sp, maxLines = 1,
            modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
private fun MiniStat(label: String, value: String) {
    Column(
        Modifier.padding(bottom = 6.dp).background(Color(0xAA0B0806), RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
        horizontalAlignment = Alignment.End
    ) {
        Text(label, color = WeatheredAsh, fontSize = 10.sp)
        Text(value, color = ProfileGold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun GearDialog(e: PlayerEmpire, slot: GearSlot, onOpenArmory: () -> Unit, onDismiss: () -> Unit) {
    val r = Gear.rarity(e, slot)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ForgedIron,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GearArt(slot, r, 56.dp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(slot.itemName, color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
                    Text("${slot.title} • ${r.title}", color = Color(r.color), fontSize = 13.sp)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(slot.rolls, color = WeatheredAsh, fontSize = 12.sp)
                Text("All worn gear: " + Gear.describe(e.gearStats.filterKeys { it != "power" && it != "set_bonus" }).ifEmpty { "nothing yet" },
                    color = ParchmentIvory, fontSize = 13.sp)
            }
        },
        confirmButton = { TextButton(onClick = onOpenArmory) { Text("Open the Armory", color = CrownGold, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = WeatheredAsh) } }
    )
}

@Composable
private fun WarRecordDialog(profile: LordProfile, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ForgedIron,
        title = { Text("War Record", color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StatRow("Power" to formatCompact(profile.power), "Win rate" to (if (profile.battles == 0L) "—" else "${profile.winRatePercent}%"))
                StatRow("Attacks won" to "${profile.attacksWon} / ${profile.attacksWon + profile.attacksLost}",
                    "Defenses held" to "${profile.defensesWon} / ${profile.defensesWon + profile.defensesLost}")
                StatRow("Troops slain" to formatCompact(profile.troopsSlain), "Troops lost" to formatCompact(profile.troopsLost))
                StatRow("Rallies joined" to "${profile.ralliesJoined}", "Expeditions" to "${profile.gathers}")
                Text("${profile.realmName ?: profile.realmId} • (${profile.x}, ${profile.y}) • Keep Lv.${profile.keepLevel}",
                    style = MonoStatStyle, color = WeatheredAsh)
                if (!profile.allianceTag.isNullOrBlank()) {
                    Text("[${profile.allianceTag}] ${profile.allianceName.orEmpty()} • ${roleName(profile.allianceRole)}",
                        color = ParchmentIvory, fontSize = 13.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = CrownGold) } }
    )
}

@Composable
private fun StatRow(left: Pair<String, String>, right: Pair<String, String>) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatTile(left.first, left.second, Modifier.weight(1f))
        StatTile(right.first, right.second, Modifier.weight(1f))
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    Surface(color = BurnishedCharcoal, border = BorderStroke(1.dp, EtchedSteel), shape = RoundedCornerShape(10.dp), modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = WeatheredAsh)
            Text(value, style = MonoStatStyle, color = GildedHighlight)
        }
    }
}

private fun roleName(role: String) = when (role) {
    "LEADER" -> "Leader (R5)"
    "OFFICER" -> "Officer (R4)"
    "MEMBER" -> "Member"
    else -> ""
}

private fun sinceText(createdAt: String?): String? = runCatching {
    val t = OffsetDateTime.parse(createdAt)
    "Lord since " + t.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH))
}.getOrNull()

/** Choose which painted lord you appear as. Everyone who opens your profile sees this lord. */
@Composable
private fun LordPicker(current: LordSkin, onChoose: (LordSkin) -> Unit, onDismiss: () -> Unit) {
    var sel by remember { mutableStateOf(current) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize()) {
            Image(painterResource(R.drawable.img_auth_throne_1795493494572), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xCC000000), Color(0x33000000), Color(0xEE0B0806)))))
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Close", tint = CrownGold, modifier = Modifier.size(28.dp)) }
                    Text("CHOOSE YOUR LORD", color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp,
                        modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                    Spacer(Modifier.width(48.dp))
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Image(painterResource(sel.res), sel.title, contentScale = ContentScale.Fit, alignment = Alignment.BottomCenter,
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.9f).fillMaxHeight(0.96f))
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(sel.title, color = ProfileGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                    Text(sel.blurb, color = ParchmentIvory.copy(alpha = 0.8f), fontStyle = FontStyle.Italic, fontSize = 14.sp, textAlign = TextAlign.Center)
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                ) {
                    LordSkin.entries.forEach { s ->
                        val on = s == sel
                        Box(
                            Modifier.size(width = 72.dp, height = 96.dp).clip(RoundedCornerShape(10.dp))
                                .background(Brush.verticalGradient(listOf(Color(0xFF3A2C1E), Color(0xFF120D09))))
                                .border(BorderStroke(if (on) 2.5.dp else 1.dp, if (on) CrownGold else Color(0xFF6B4A22)), RoundedCornerShape(10.dp))
                                .clickable { sel = s }
                        ) {
                            Image(painterResource(s.res), s.title, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
                                modifier = Modifier.fillMaxSize())
                            if (s == current) Text("✓", color = CrownGold, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).background(Color(0xCC000000), CircleShape).padding(horizontal = 5.dp))
                        }
                    }
                }
                if (LordSkin.entries.size < 4) {
                    Text("More lords are on their way to the hall.", color = WeatheredAsh, fontSize = 12.sp,
                        modifier = Modifier.align(Alignment.CenterHorizontally))
                }
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    GildedButton(
                        text = if (sel == current) "This is your lord" else "Become ${sel.title}",
                        onClick = { onChoose(sel) }, enabled = sel != current,
                        modifier = Modifier.fillMaxWidth().testTag("lord_choose")
                    )
                }
            }
        }
    }
}
