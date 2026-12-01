package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.PlayerEmpire
import com.example.data.Vip
import com.example.data.VipPerk
import com.example.data.formatCountdown
import com.example.ui.theme.CrownGold
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WeatheredAsh

private val VipGold = Color(0xFFF1D58A)
private val CardBg = Color(0xFF1C2330)
private val CardDim = Color(0xFF12151B)
private val UpGreen = Color(0xFF7CE36A)

/** "VIP 7" badge for the top bar; tap opens the VIP screen. */
@Composable
fun VipBadge(e: PlayerEmpire, nowMs: Long, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val on = Vip.active(e, nowMs)
    Row(
        modifier.clip(RoundedCornerShape(6.dp))
            .background(Brush.horizontalGradient(if (on) listOf(Color(0xE65A4310), Color(0xCC2A1F08)) else listOf(Color(0xCC2A2622), Color(0x992A2622))))
            .border(BorderStroke(1.dp, if (on) VipGold else Color(0xFF6B635A)), RoundedCornerShape(6.dp))
            .clickable(onClick = onClick).padding(horizontal = 7.dp, vertical = 3.dp)
            .testTag("hud_vip"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("♛", color = if (on) VipGold else WeatheredAsh, fontSize = 12.sp)
        Text(" VIP ${Vip.level(e.vipPoints)}", color = if (on) VipGold else WeatheredAsh, fontSize = 13.sp,
            fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
    }
}

/**
 * The VIP screen: a red banner with your level, points, streak and what tomorrow's login brings;
 * the 1-10 track; progress to the next level; Activate VIP; then a "VIP n >>> VIP n+1" comparison
 * of every bonus, paged with the arrows.
 */
@Composable
fun VipScreen(
    empire: PlayerEmpire,
    nowMs: Long,
    onActivate: (days: Int, payWithGold: Boolean) -> Unit,
    onDismiss: () -> Unit,
    storeBuys: Map<String, Int> = emptyMap(),
    onOpenStore: () -> Unit = {},
    onBuy: (com.example.data.VipItem) -> Unit = {}
) {
    val level = Vip.level(empire.vipPoints)
    var storeOpen by remember { mutableStateOf(false) }
    val active = Vip.active(empire, nowMs)
    var page by remember { mutableIntStateOf(level.coerceAtMost(Vip.MAX_LEVEL - 1)) }   // compares page -> page+1
    var activateOpen by remember { mutableStateOf(false) }
    var earnOpen by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xFF15181E))) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                // ---- title
                Box(Modifier.fillMaxWidth().background(Color(0xFF0E1014)).padding(vertical = 4.dp)) {
                    IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterStart).testTag("vip_close")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = VipGold)
                    }
                    Text("VIP", color = ParchmentIvory, fontSize = 24.sp, fontFamily = FontFamily.Serif, modifier = Modifier.align(Alignment.Center))
                }

                // ---- red banner
                Box(Modifier.fillMaxWidth()) {
                    Canvas(Modifier.matchParentSize()) {
                        val w = size.width; val h = size.height
                        val p = Path().apply {
                            moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, h - 14f)
                            var x = w; val step = w / 24f; var down = true
                            while (x > 0f) { x -= step; lineTo(x.coerceAtLeast(0f), if (down) h else h - 14f); down = !down }
                            lineTo(0f, h - 14f); close()
                        }
                        drawPath(p, Brush.verticalGradient(listOf(Color(0xFF7A1E1E), Color(0xFF4A1010))))
                        drawLine(Color(0xFF3A0C0C), Offset(0f, 6f), Offset(w, 6f), strokeWidth = 6f)
                    }
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 26.dp)) {
                        Box(Modifier.size(78.dp).clip(RoundedCornerShape(6.dp)).border(BorderStroke(2.dp, VipGold), RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center) {
                            LordAvatar(avatar = empire.avatar, avatarUrl = empire.avatarUrl, size = 74.dp)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text("♛ VIP $level", color = VipGold, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
                                Spacer(Modifier.width(10.dp))
                                Text(if (active) "active ${formatCountdown(empire.vipUntilMs - nowMs)}" else "(inactive)",
                                    color = if (active) UpGreen else ParchmentIvory.copy(alpha = 0.8f), fontSize = 14.sp)
                            }
                            KV("Current Points", "%,d".format(empire.vipPoints))
                            KV("Login Streak", "${empire.vipStreak} day(s)")
                            KV("Log in tomorrow for", "${Vip.nextLoginPoints(empire)} VIP Points")
                        }
                    }
                }

                // ---- 1..10 track
                LevelTrack(level, Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp))
                // ---- progress to next
                val next = (level + 1).coerceAtMost(Vip.MAX_LEVEL)
                val from = Vip.THRESHOLDS[level - 1]; val to = Vip.THRESHOLDS[next - 1]
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Diamond("$level", true, 34)
                    Box(
                        Modifier.weight(1f).padding(horizontal = 6.dp).height(22.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF0E1014))
                            .border(BorderStroke(1.dp, Color(0xFF6B4A22)), RoundedCornerShape(4.dp))
                    ) {
                        val frac = if (level >= Vip.MAX_LEVEL) 1f else ((empire.vipPoints - from).toFloat() / (to - from)).coerceIn(0f, 1f)
                        Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(Brush.verticalGradient(listOf(Color(0xFFE0B04A), Color(0xFF9C6E1E)))))
                        Text(if (level >= Vip.MAX_LEVEL) "Highest VIP" else "%,d / %,d".format(empire.vipPoints, to),
                            color = Color.White, fontSize = 13.sp, modifier = Modifier.align(Alignment.Center))
                    }
                    Diamond("$next", level >= Vip.MAX_LEVEL, 34)
                }
                // ---- buttons
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    VipButton("Earn Points", gold = true, modifier = Modifier.weight(1f).testTag("vip_earn")) { earnOpen = true }
                    VipButton(if (active) "Extend VIP" else "Activate VIP", gold = false, modifier = Modifier.weight(1f).testTag("vip_activate")) { activateOpen = true }
                    VipButton(if (active) "♛ Store" else "🔒 Store", gold = true, modifier = Modifier.weight(1f).testTag("vip_store")) {
                        onOpenStore(); storeOpen = true
                    }
                }

                // ---- comparison header
                Row(
                    Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF3A2E1E), Color(0xFF241C12)))).padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("♛ VIP $page", color = VipGold, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
                    Text("»»»", color = Color(0xFFE0B04A), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("♛ VIP ${page + 1}", color = VipGold, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
                }
                // ---- bonus grid with side arrows
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 26.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        item { Spacer(Modifier.height(4.dp)) }
                        items(VipPerk.entries.filter { it.at(page + 1) > 0 }, key = { it.name }) { perk ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                PerkCard(perk, page, isNext = false, modifier = Modifier.weight(1f))
                                PerkCard(perk, page + 1, isNext = true, prev = perk.at(page), modifier = Modifier.weight(1f))
                            }
                        }
                        item { Spacer(Modifier.height(8.dp)) }
                    }
                    if (page > 0) SideArrow("‹", Modifier.align(Alignment.CenterStart)) { page-- }
                    if (page < Vip.MAX_LEVEL - 1) SideArrow("›", Modifier.align(Alignment.CenterEnd)) { page++ }
                }
                // ---- page dots
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center) {
                    for (i in 0 until Vip.MAX_LEVEL) {
                        Box(Modifier.padding(horizontal = 5.dp).size(9.dp).rotate(45f)
                            .background(if (i == page) Color(0xFF4FC3F7) else Color(0xFF3A3F48)).clickable { page = i })
                    }
                }
            }
        }

        if (storeOpen) VipStoreScreen(empire, nowMs, storeBuys, onBuy = onBuy,
                    onActivate = { storeOpen = false; activateOpen = true }, onDismiss = { storeOpen = false })
                if (activateOpen) ActivateDialog(empire, onPick = { d, g -> onActivate(d, g); activateOpen = false }, onDismiss = { activateOpen = false })
        if (earnOpen) EarnDialog(empire) { earnOpen = false }
    }
}

@Composable
private fun KV(k: String, v: String) {
    Row {
        Text("$k: ", color = ParchmentIvory, fontSize = 14.sp)
        Text(v, color = VipGold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Diamond(text: String, lit: Boolean, sizeDp: Int, ring: Boolean = false) {
    Box(contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(sizeDp.dp).rotate(45f).clip(RoundedCornerShape(4.dp))
                .background(Brush.linearGradient(if (lit) listOf(Color(0xFF6B5638), Color(0xFF2A2218)) else listOf(Color(0xFF3A3A3E), Color(0xFF1A1A1E))))
                .border(BorderStroke(if (ring) 2.5.dp else 1.5.dp, if (ring) Color(0xFFFFD54F) else if (lit) Color(0xFFC9A55C) else Color(0xFF5A5A60)), RoundedCornerShape(4.dp))
        )
        Text(text, color = if (lit) Color.White else WeatheredAsh, fontSize = (sizeDp * 0.45f).sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LevelTrack(level: Int, modifier: Modifier) {
    Box(modifier.height(44.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().height(8.dp).padding(horizontal = 14.dp)) {
            val w = size.width
            drawLine(Color(0xFF15100C), Offset(0f, size.height / 2), Offset(w, size.height / 2), strokeWidth = size.height)
            val frac = (level - 1) / (Vip.MAX_LEVEL - 1f)
            drawLine(Color(0xFFE0A030), Offset(0f, size.height / 2), Offset(w * frac, size.height / 2), strokeWidth = size.height)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (i in 1..Vip.MAX_LEVEL) Diamond("$i", i <= level, if (i == level) 32 else 26, ring = i == level)
        }
    }
}

@Composable
private fun PerkCard(perk: VipPerk, level: Int, isNext: Boolean, modifier: Modifier, prev: Int = 0) {
    val v = perk.at(level)
    val off = v == 0
    val up = isNext && v > prev
    Row(
        modifier.height(96.dp).background(if (off) CardDim else CardBg, RoundedCornerShape(4.dp))
            .border(BorderStroke(1.dp, Color(0xFF2A3446)), RoundedCornerShape(4.dp)).padding(8.dp)
    ) {
        Box(
            Modifier.size(64.dp).align(Alignment.CenterVertically).clip(RoundedCornerShape(4.dp))
                .background(Brush.radialGradient(listOf(Color(perk.tint).copy(alpha = if (off) 0.35f else 1f), Color(0xFF1A0E08))))
                .border(BorderStroke(1.dp, Color(0xFF3A3020)), RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center
        ) { Text(perk.icon, fontSize = 30.sp, color = if (off) Color.White.copy(alpha = 0.35f) else Color.White) }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
            Text(perk.title, color = if (off) WeatheredAsh else ParchmentIvory, fontSize = 13.sp, maxLines = 2)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (off) "+0" else perk.label(level),
                    color = when { off -> EmberCrimson; isNext -> UpGreen; else -> VipGold }, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                if (up) Text("  ⬆", color = UpGreen, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SideArrow(glyph: String, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.size(width = 26.dp, height = 64.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(glyph, color = Color(0xFFC9A55C), fontSize = 40.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun VipButton(text: String, gold: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(50.dp).clip(RoundedCornerShape(6.dp))
            .background(if (gold) Brush.verticalGradient(listOf(Color(0xFF8C6E40), Color(0xFF4E3A20))) else Brush.verticalGradient(listOf(Color(0xFF4A6FB5), Color(0xFF2B4478))))
            .border(BorderStroke(1.5.dp, Color(0xFFCDB27A)), RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = Color.White, fontSize = 17.sp) }
}

@Composable
private fun ActivateDialog(e: PlayerEmpire, onPick: (Int, Boolean) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1A16),
        title = { Text("VIP time", color = CrownGold, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Your VIP level's bonuses work while VIP time is running. Each daily login adds a free day.",
                    color = ParchmentIvory, fontSize = 13.sp)
                for (days in listOf(1, 7)) {
                    Text(if (days == 1) "1 day" else "7 days", color = VipGold, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val hg = Vip.HOURGLASS_PER_DAY * days; val gold = Vip.GOLD_PER_DAY * days
                        PayChip("⌛ $hg", e.speedups >= hg, Modifier.weight(1f).testTag("vip_buy_${days}_hg")) { onPick(days, false) }
                        PayChip("🪙 %,d".format(gold), e.gold >= gold, Modifier.weight(1f).testTag("vip_buy_${days}_gold")) { onPick(days, true) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = WeatheredAsh) } }
    )
}

@Composable
private fun PayChip(text: String, can: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(42.dp).clip(RoundedCornerShape(8.dp)).background(if (can) Color(0xFF2B4478) else Color(0xFF2A2622))
            .border(BorderStroke(1.dp, if (can) Color(0xFFCDB27A) else Color(0xFF4A4038)), RoundedCornerShape(8.dp))
            .clickable(enabled = can, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (can) Color.White else WeatheredAsh, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun EarnDialog(e: PlayerEmpire, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1A16),
        title = { Text("Earning VIP points", color = CrownGold, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Log in every day. Each day in a row is worth more, and each login also adds a free day of VIP time. " +
                    "Miss a day and the streak starts again.", color = ParchmentIvory, fontSize = 13.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf(1, 2, 3, 5, 8, 12, 16).forEach { d ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Day $d", color = if (d <= e.vipStreak) UpGreen else WeatheredAsh, fontSize = 10.sp)
                            Text("${Vip.loginPoints(d)}", color = VipGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text("Day 16 and every day after: ${Vip.loginPoints(16)} points.", color = WeatheredAsh, fontSize = 12.sp, textAlign = TextAlign.Start)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got it", color = CrownGold) } }
    )
}

