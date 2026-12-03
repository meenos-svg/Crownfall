package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.Alliance
import com.example.data.AllianceMemberInfo
import com.example.data.AllianceOverview
import com.example.data.formatCompact
import com.example.data.toEpochMs
import com.example.ui.theme.ArcaneEmerald
import com.example.ui.theme.CrownGold
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WeatheredAsh

private val HallBg = Color(0xFF1A1F1E)
private val HallBar = Color(0xFF111413)
private val HallGoldText = Color(0xFFF1D58A)

/** Pages that open full screen from the hall, members list or manage plaza. */
enum class AlliancePage(val title: String) {
    HOME("View Alliance"), CHAT("Alliance Messages"), WAR("Rallies & War"), TECH("Alliance Help"),
    PACTS("Pacts"), RANKINGS("Other Alliances"), ACTIVITY("Alliance Log"), TERRITORY("Territory"), ROSTER("Members & Permissions"),
    /** Not a page: the Technology tile opens the Alliance Tech screen directly. */
    ALLIANCE_TECH("Alliance Tech")
}

/** Alliance level: every alliance tech level counts as one (4 techs x 10 levels = 40). */
object AllianceLevel {
    const val MAX = 40
    fun of(a: Alliance): Int = (a.techMarchLevel + a.techYieldLevel + a.techAttackLevel + a.techDefenseLevel).toInt().coerceIn(0, MAX)
}

/** The bottom bar: Alliance, Members, Manage. */
@Composable
fun AllianceBottomTabs(selected: Int, membersBadge: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().background(HallBar).height(58.dp)) {
        listOf("⚔" to "Alliance", "🛡" to "Members", "★" to "Manage").forEachIndexed { i, (icon, label) ->
            val on = i == selected
            Column(
                Modifier.weight(1f).fillMaxHeight()
                    .background(if (on) Brush.verticalGradient(listOf(Color(0xFFD9C79A), Color(0xFFB09A68))) else Brush.verticalGradient(listOf(HallBar, HallBar)))
                    .clickable { onSelect(i) }.testTag("alliance_bottom_$i"),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Box {
                    Text(icon, fontSize = 18.sp, color = if (on) Color(0xFF3A2A10) else WeatheredAsh)
                    if (i == 1 && membersBadge > 0) Text("$membersBadge", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.TopEnd).padding(start = 18.dp).background(EmberCrimson, CircleShape).padding(horizontal = 4.dp))
                }
                Text(label, fontSize = 14.sp, color = if (on) Color(0xFF3A2A10) else ParchmentIvory, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

/** Title bar with a back arrow, used by every full-screen alliance page. */
@Composable
fun AlliancePageBar(title: String, onBack: () -> Unit) {
    Box(Modifier.fillMaxWidth().background(HallBar).padding(vertical = 2.dp)) {
        IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart).testTag("alliance_page_back")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = CrownGold)
        }
        Text(title, color = ParchmentIvory, fontSize = 20.sp, fontFamily = FontFamily.Serif, modifier = Modifier.align(Alignment.Center))
    }
}

/** A hanging alliance banner in the crest colour, with a gold bar, swallowtail and a sun emblem bearing the tag. */
@Composable
fun AllianceCrestBanner(crest: String, tag: String, width: Dp, modifier: Modifier = Modifier) {
    val cloth = crestColor(crest)
    Box(modifier.size(width = width, height = width * 1.45f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            val gold = Brush.verticalGradient(listOf(Color(0xFFFFE08A), Color(0xFFB8862E), Color(0xFF7A5414)))
            // cloth with a swallowtail
            val clothPath = Path().apply {
                moveTo(w * 0.14f, h * 0.10f); lineTo(w * 0.86f, h * 0.10f); lineTo(w * 0.86f, h * 0.92f)
                lineTo(w * 0.5f, h * 0.78f); lineTo(w * 0.14f, h * 0.92f); close()
            }
            drawPath(clothPath, Brush.verticalGradient(listOf(cloth.copy(alpha = 0.95f), Color(0xFF0E0B09))))
            drawPath(clothPath, gold, style = Stroke(width = w * 0.035f))
            // gold bar with horns
            drawRoundRect(gold, topLeft = Offset(0f, h * 0.04f), size = androidx.compose.ui.geometry.Size(w, h * 0.08f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(h * 0.04f))
            drawCircle(gold, radius = w * 0.09f, center = Offset(w / 2, h * 0.06f))
            // sun emblem
            val c = Offset(w / 2, h * 0.43f); val r = w * 0.27f
            val star = Path()
            for (i in 0 until 16) {
                val ang = Math.toRadians(i * 22.5 - 90.0)
                val rr = if (i % 2 == 0) r else r * 0.55f
                val x = c.x + (rr * Math.cos(ang)).toFloat(); val y = c.y + (rr * Math.sin(ang)).toFloat()
                if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
            }
            star.close()
            drawPath(star, gold)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB04A), Color(0xFFB8300E)), center = c, radius = r * 0.5f), radius = r * 0.48f, center = c)
            drawCircle(Color(0xFF7A5414), radius = r * 0.48f, center = c, style = Stroke(width = w * 0.02f))
        }
        Text(tag.take(4), color = Color.White, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif,
            fontSize = (width.value * 0.15f).sp, modifier = Modifier.padding(bottom = width * 0.15f))
    }
}

// ------------------------------------------------------------------ Alliance tab (the hall)

@Composable
fun AllianceHallTab(
    alliance: Alliance,
    overview: AllianceOverview?,
    myRank: Int,
    nowEpochMs: Long,
    aidOpen: Int,
    activeRallies: Int,
    onOpen: (AlliancePage) -> Unit,
    onEditAnnouncement: () -> Unit
) {
    Column(Modifier.fillMaxSize().background(HallBg).verticalScroll(rememberScrollState())) {
        // ---- header over the alliance painting
        Box(Modifier.fillMaxWidth().height(250.dp)) {
            Image(painterResource(R.drawable.img_alliance_banner_1795493494497), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x66000000), Color(0xCC1A1F1E)))))
            Row(Modifier.fillMaxSize().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                AllianceCrestBanner(alliance.crestColor, alliance.tag, 120.dp)
                Spacer(Modifier.width(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("(${alliance.tag})${alliance.name}", color = HallGoldText, fontSize = 22.sp, fontFamily = FontFamily.Serif,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("👑 Lord: ${overview?.leader ?: "—"}", color = HallGoldText.copy(alpha = 0.9f), fontSize = 15.sp, maxLines = 1)
                    Box(Modifier.fillMaxWidth().height(1.dp).background(CrownGold.copy(alpha = 0.4f)))
                    Text("⚔ ${"%,d".format(overview?.power ?: alliance.totalPower)}", color = ParchmentIvory, fontSize = 16.sp)
                    Text("🛡 ${overview?.members ?: alliance.memberCount}/30", color = ParchmentIvory, fontSize = 16.sp)
                    if (!overview?.realmName.isNullOrBlank()) {
                        Text(overview!!.realmName!!, color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Color(0xFF2E5A2A), Color(0xFF4A7A3A), Color(0xFF2E5A2A))), RoundedCornerShape(4.dp))
                                .border(BorderStroke(1.dp, Color(0xFF8AB07A)), RoundedCornerShape(4.dp)).padding(vertical = 4.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HeaderChip(if (alliance.openJoin) "Open to all" else "Ask to join", Modifier.weight(1f))
                        HeaderChip(if ((overview?.rankRealm ?: 0) > 0) "Rank #${overview!!.rankRealm}" else "Unranked", Modifier.weight(1f))
                    }
                }
            }
        }

        // ---- alliance level
        val lvl = AllianceLevel.of(alliance)
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).background(Brush.radialGradient(listOf(Color(0xFF6A5020), Color(0xFF2A1E0C))), CircleShape)
                .border(BorderStroke(2.dp, CrownGold), CircleShape), contentAlignment = Alignment.Center) {
                Text("$lvl", color = HallGoldText, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row {
                    Text("Alliance Level", color = HallGoldText, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text("$lvl/${AllianceLevel.MAX} tech levels", color = ParchmentIvory, fontSize = 13.sp)
                }
                Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(12.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF0E1110))
                    .border(BorderStroke(1.dp, Color(0xFF3A4038)), RoundedCornerShape(3.dp))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth((lvl.toFloat() / AllianceLevel.MAX).coerceIn(0.02f, 1f))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF4A90C8), Color(0xFF9ED0F5)))))
                }
            }
        }

        // ---- herald's notice (announcement) on parchment
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(8.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFE6DCC6), Color(0xFFCFC2A4))))
                .border(BorderStroke(2.dp, Color(0xFF6B5A3A)), RoundedCornerShape(8.dp))
                .clickable(enabled = myRank >= 4, onClick = onEditAnnouncement).padding(10.dp).height(110.dp)
                .testTag("alliance_notice")
        ) {
            Column(Modifier.width(64.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("📜", fontSize = 34.sp)
                Text("Herald", color = Color(0xFF3A2E1E), fontSize = 13.sp)
            }
            Box(Modifier.width(1.dp).fillMaxHeight().background(Color(0xFF8A7A5A)))
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                val text = overview?.announcement.orEmpty()
                Text(if (text.isBlank()) "The leader hasn't posted a notice yet." + (if (myRank >= 4) " Tap to write one." else "") else text,
                    color = Color(0xFF2A2218), fontSize = 15.sp, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (text.isNotBlank()) Text("— ${overview?.announcementBy ?: "Council"}, ${agoText(overview?.announcementAt.toEpochMs(), nowEpochMs)}",
                    color = Color(0xFF6B5A3A), fontSize = 12.sp)
            }
        }

        // ---- picture tiles
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PictureTile("Alliance Chat", R.drawable.img_auth_throne_1795493494572, Modifier.weight(1f), "hall_chat") { onOpen(AlliancePage.CHAT) }
            PictureTile("Technology", R.drawable.armory_bg, Modifier.weight(1f), "hall_tech") { onOpen(AlliancePage.ALLIANCE_TECH) }
            PictureTile("Alliance Help", R.drawable.banner_harvest, Modifier.weight(1f), "hall_help", badge = aidOpen) { onOpen(AlliancePage.TECH) }
        }
        PictureTile("Rallies & War", R.drawable.banner_battle, Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp).height(64.dp),
            "hall_war", wide = true, badge = activeRallies) { onOpen(AlliancePage.WAR) }

        // ---- icon tiles
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconTile("🏰", "Territory", Modifier.weight(1f), "hall_territory") { onOpen(AlliancePage.TERRITORY) }
            IconTile("🔥", "Activity", Modifier.weight(1f), "hall_activity", count = overview?.activity?.size ?: 0) { onOpen(AlliancePage.ACTIVITY) }
            IconTile("🤝", "Pacts", Modifier.weight(1f), "hall_pacts") { onOpen(AlliancePage.PACTS) }
            IconTile("🏆", "Rankings", Modifier.weight(1f), "hall_rankings") { onOpen(AlliancePage.RANKINGS) }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun HeaderChip(text: String, modifier: Modifier) {
    Text(text, color = ParchmentIvory, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 1,
        modifier = modifier.background(Color(0xCC1A1F1E), RoundedCornerShape(4.dp)).border(BorderStroke(1.dp, Color(0xFF5A5A50)), RoundedCornerShape(4.dp))
            .padding(vertical = 5.dp))
}

@Composable
private fun PictureTile(label: String, art: Int, modifier: Modifier, tag: String, wide: Boolean = false, badge: Int = 0, onClick: () -> Unit) {
    Box(
        modifier.then(if (wide) Modifier else Modifier.height(96.dp)).clip(RoundedCornerShape(6.dp))
            .border(BorderStroke(2.dp, Color(0xFF6B5A3A)), RoundedCornerShape(6.dp)).clickable(onClick = onClick).testTag(tag)
    ) {
        Image(painterResource(art), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(
            if (wide) Brush.horizontalGradient(listOf(Color(0xE6000000), Color(0x33000000))) else Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))))
        Text(label, color = Color.White, fontSize = if (wide) 20.sp else 14.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.align(if (wide) Alignment.CenterStart else Alignment.BottomStart).padding(horizontal = 10.dp, vertical = 6.dp))
        if (badge > 0) Text("$badge", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).background(EmberCrimson, CircleShape).padding(horizontal = 6.dp, vertical = 1.dp))
    }
}

@Composable
private fun IconTile(icon: String, label: String, modifier: Modifier, tag: String, count: Int = -1, onClick: () -> Unit) {
    Column(
        modifier.height(84.dp).clip(RoundedCornerShape(6.dp)).background(Brush.verticalGradient(listOf(Color(0xFF242A28), Color(0xFF151817))))
            .border(BorderStroke(1.5.dp, Color(0xFF4A4A40)), RoundedCornerShape(6.dp)).clickable(onClick = onClick).testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(icon, fontSize = 28.sp)
            if (count >= 0) Text("$count", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Text(label, color = ParchmentIvory, fontSize = 13.sp, maxLines = 1)
    }
}

// ------------------------------------------------------------------ Members tab (grouped by rank)

@Composable
fun AllianceRanksTab(
    members: List<AllianceMemberInfo>,
    applications: Int,
    myRank: Int,
    nowEpochMs: Long,
    onViewProfile: (String) -> Unit,
    onManage: () -> Unit
) {
    var open by rememberSaveable { mutableStateOf(setOf(4)) }
    val leader = members.firstOrNull { it.rank >= 5 }
    LazyColumn(Modifier.fillMaxSize().background(HallBg)) {
        item {
            Row(Modifier.fillMaxWidth().height(200.dp).background(Brush.horizontalGradient(listOf(Color(0xFF2A2420), Color(0xFF3A3A44))))) {
                // red leader banner
                Column(
                    Modifier.padding(start = 14.dp).width(150.dp).fillMaxHeight()
                        .background(Brush.verticalGradient(listOf(Color(0xFF8A3A2E), Color(0xFF5A1E18))))
                        .border(BorderStroke(2.dp, Color(0xFFB8862E)))
                        .clickable(enabled = leader != null) { leader?.let { onViewProfile(it.id) } }.padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                ) {
                    Text("👑", fontSize = 40.sp)
                    Text("Alliance Leader", color = HallGoldText, fontSize = 13.sp)
                    Text(leader?.name ?: "—", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(6.dp))
                    Text("⚔ ${"%,d".format(leader?.power ?: 0)}", color = HallGoldText, fontSize = 15.sp)
                    Text("Keep Lv ${leader?.keepLevel ?: 1}", color = HallGoldText.copy(alpha = 0.85f), fontSize = 13.sp)
                }
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    if (leader != null) LordAvatar(avatar = leader.avatar, avatarUrl = leader.avatarUrl, size = 120.dp)
                    if (leader != null) Text(if (nowEpochMs - leader.lastSeenMs < 15 * 60_000L) "Online" else "Seen ${agoText(leader.lastSeenMs, nowEpochMs)}",
                        color = WeatheredAsh, fontSize = 12.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp))
                }
            }
        }
        if (myRank >= 4 && applications > 0) item {
            Text("📨 $applications request${if (applications == 1) "" else "s"} to join. Tap to answer.", color = Color.White, fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth().background(EmberCrimson.copy(alpha = 0.8f)).clickable(onClick = onManage).padding(12.dp).testTag("ranks_requests"))
        }
        listOf(4 to "Officers", 3 to "Alliance Rank 3", 2 to "Alliance Rank 2", 1 to "Alliance Rank 1").forEach { (r, title) ->
            val group = members.filter { it.rank == r }.sortedByDescending { it.power }
            item(key = "rank$r") {
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp).background(Brush.verticalGradient(listOf(Color(0xFF2E3432), Color(0xFF1E2221))))
                        .clickable { open = if (r in open) open - r else open + r }.padding(horizontal = 12.dp, vertical = 12.dp).testTag("rank_group_$r"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RankMedal(r)
                    Spacer(Modifier.width(12.dp))
                    Text(title, color = ParchmentIvory, fontSize = 18.sp, modifier = Modifier.weight(1f))
                    Text("${group.size}", color = ParchmentIvory, fontSize = 16.sp)
                    Text(if (r in open) "  ▲" else "  ▼", color = CrownGold, fontSize = 16.sp)
                }
            }
            if (r in open) {
                if (group.isEmpty()) item(key = "empty$r") {
                    Text("Nobody at this rank.", color = WeatheredAsh, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                }
                items(group, key = { "m${it.id}" }) { m ->
                    Row(Modifier.fillMaxWidth().clickable { onViewProfile(m.id) }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        LordAvatar(avatar = m.avatar, avatarUrl = m.avatarUrl, size = 40.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(m.name, color = ParchmentIvory, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Keep Lv ${m.keepLevel}" + if (m.isBot) " • bot" else "", color = WeatheredAsh, fontSize = 12.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("⚔ ${formatCompact(m.power)}", color = HallGoldText, fontSize = 14.sp)
                            Text(if (nowEpochMs - m.lastSeenMs < 15 * 60_000L) "Online" else agoText(m.lastSeenMs, nowEpochMs),
                                color = if (nowEpochMs - m.lastSeenMs < 15 * 60_000L) ArcaneEmerald else WeatheredAsh, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
        if (myRank >= 4) item {
            Text("Promote, demote, invite or remove members in Manage → Permissions.", color = WeatheredAsh, fontSize = 12.sp,
                modifier = Modifier.padding(16.dp).clickable(onClick = onManage))
        }
    }
}

@Composable
private fun RankMedal(r: Int) {
    val c = when (r) { 4 -> Color(0xFFC0C8D8); 3 -> Color(0xFFE0B04A); 2 -> Color(0xFF7FB4D8); else -> Color(0xFFC08A6A) }
    Box(Modifier.size(40.dp).background(Brush.radialGradient(listOf(c, Color(0xFF2A2A2A))), CircleShape).border(BorderStroke(1.5.dp, c), CircleShape),
        contentAlignment = Alignment.Center) {
        Text(if (r == 4) "⚜" else listOf("I", "II", "III")[r - 1], color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
    }
}

// ------------------------------------------------------------------ Manage tab (the plaza)

@Composable
fun AllianceManageTab(
    alliance: Alliance,
    myRank: Int,
    applications: Int,
    onOpen: (AlliancePage) -> Unit,
    onSettings: () -> Unit,
    onQuit: () -> Unit
) {
    var confirmQuit by remember { mutableStateOf(false) }
    val leaving = if (myRank >= 5) "Disband" else "Quit"
    if (confirmQuit) AlertDialog(
        onDismissRequest = { confirmQuit = false },
        title = { Text("$leaving the alliance?") },
        text = { Text(if (myRank >= 5) "As leader, leaving disbands [${alliance.tag}] unless you hand leadership to someone first." else "You'll lose alliance tech bonuses and help until you join another.") },
        confirmButton = { TextButton(onClick = { confirmQuit = false; onQuit() }) { Text(leaving, color = EmberCrimson) } },
        dismissButton = { TextButton(onClick = { confirmQuit = false }) { Text("Stay") } }
    )
    Box(Modifier.fillMaxSize().background(HallBg)) {
        Image(painterResource(R.drawable.img_citadel_hero_1795493494089), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x33000000), Color(0x991A1F1E), Color(0xF21A1F1E)))))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(30.dp))
            AllianceCrestBanner(alliance.crestColor, alliance.tag, 150.dp)
            Text("[${alliance.tag}] ${alliance.name}", color = HallGoldText, fontSize = 20.sp, fontFamily = FontFamily.Serif)
            if (alliance.motto.isNotBlank()) Text("“${alliance.motto}”", color = ParchmentIvory, fontSize = 13.sp)
            Spacer(Modifier.height(30.dp))
            val buttons = buildList {
                add(Triple("🔍", "View Alliance") { onOpen(AlliancePage.HOME) })
                add(Triple("🏳", "Other Alliances") { onOpen(AlliancePage.RANKINGS) })
                add(Triple("🪶", "Alliance Messages") { onOpen(AlliancePage.CHAT) })
                add(Triple("📖", "Alliance Log") { onOpen(AlliancePage.ACTIVITY) })
                add(Triple("🗝", if (applications > 0 && myRank >= 4) "Permissions ($applications)" else "Permissions") { onOpen(AlliancePage.ROSTER) })
                if (myRank >= 5) add(Triple("⚙", "Settings", onSettings))
                add(Triple("🚪", leaving) { confirmQuit = true })
            }
            buttons.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    row.forEach { (icon, label, action) -> PlazaButton(icon, label, action) }
                    repeat(3 - row.size) { Spacer(Modifier.width(100.dp)) }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PlazaButton(icon: String, label: String, onClick: () -> Unit) {
    Column(Modifier.width(100.dp).clickable(onClick = onClick).testTag("plaza_${label.substringBefore(" (").lowercase().replace(' ', '_')}"),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(78.dp).background(Brush.radialGradient(listOf(Color(0xFF3A3020), Color(0xFF15120E))), CircleShape)
            .border(BorderStroke(3.dp, Brush.verticalGradient(listOf(Color(0xFFE0C890), Color(0xFF7A6440)))), CircleShape),
            contentAlignment = Alignment.Center) { Text(icon, fontSize = 34.sp) }
        Spacer(Modifier.height(4.dp))
        Text(label, color = ParchmentIvory, fontSize = 14.sp, textAlign = TextAlign.Center, maxLines = 2)
    }
}

// ------------------------------------------------------------------ small pages

/** Alliance Log: the recent battles of every member. */
@Composable
fun AllianceLogPage(overview: AllianceOverview?, nowEpochMs: Long) {
    val acts = overview?.activity.orEmpty()
    LazyColumn(Modifier.fillMaxSize().background(HallBg).padding(horizontal = 14.dp)) {
        if (acts.isEmpty()) item { Text("No battles yet. Sound a rally!", color = WeatheredAsh, fontSize = 14.sp, modifier = Modifier.padding(vertical = 20.dp)) }
        items(acts) { a ->
            val line = when {
                a.kind == "DRAGON" -> if (a.victory) "${a.attacker} slew ${a.defender}!" else "${a.attacker} struck ${a.defender}"
                a.oursAttacking -> if (a.victory) "${a.attacker} defeated ${a.defender}" else "${a.attacker} was repelled by ${a.defender}"
                else -> if (a.victory) "${a.attacker} broke ${a.defender}" else "${a.defender} held off ${a.attacker}"
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(if (a.good) ArcaneEmerald else EmberCrimson, CircleShape))
                Spacer(Modifier.width(10.dp))
                Text(line, color = ParchmentIvory, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(agoText(a.at.toEpochMs(), nowEpochMs), color = WeatheredAsh, fontSize = 12.sp)
            }
        }
    }
}

/** Territory: landmarks and strongholds the alliance holds. */
@Composable
fun AllianceTerritoryPage(overview: AllianceOverview?) {
    Column(Modifier.fillMaxSize().background(HallBg).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("🏰 Strongholds held: ${overview?.strongholds ?: 0}", color = ParchmentIvory, fontSize = 17.sp)
        Text("⛰ Landmarks held: ${overview?.landmarks?.size ?: 0}", color = ParchmentIvory, fontSize = 17.sp)
        overview?.landmarks.orEmpty().forEach { Text("• $it", color = HallGoldText, fontSize = 15.sp) }
        if (overview?.landmarks.isNullOrEmpty() && (overview?.strongholds ?: 0) == 0)
            Text("Nothing held yet. Rally on a landmark or stronghold on the realm map to claim it.", color = WeatheredAsh, fontSize = 14.sp)
        Spacer(Modifier.height(6.dp))
        Text("🐉 Dragons slain: ${overview?.dragonKills ?: 0} • damage ${formatCompact(overview?.dragonDamage ?: 0)}", color = ParchmentIvory, fontSize = 15.sp)
        Text("⚔ Battles: ${overview?.wins ?: 0} won, ${overview?.losses ?: 0} lost", color = ParchmentIvory, fontSize = 15.sp)
    }
}
