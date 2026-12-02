package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.border
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.EventKind
import com.example.data.EventStatus
import com.example.data.formatCompact
import com.example.data.formatCountdown
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ParchmentIvory

private val EGold = Color(0xFFF1DFAE)
private val EDim = Color(0xFFBDB3A0)
private val EPanel = Color(0xFF221810)
private val EGreen = Color(0xFF6CC27A)

/** This week's event (from Iron Crown): how to score, milestone chests and the leaderboard. */
@Composable
fun EventsScreen(status: EventStatus?, nowEpochMs: Long, onRefresh: () -> Unit, onClaim: () -> Unit, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { onRefresh() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A120B), Color(0xFF070504))))) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(Color(0xFF4A3520), Color(0x004A3520))))
                        .padding(start = 18.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("WEEKLY EVENT", color = EGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                        if (status != null) Text("Ends in ${formatCountdown(status.endsAtMs - nowEpochMs)}", color = EDim, fontSize = 12.sp)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Close", tint = CrownGold, modifier = Modifier.size(30.dp)) }
                }
                if (status == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = CrownGold) }
                    return@Column
                }
                val k = status.eventKind
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val banner = namedArt("event_banner_${k.name.lowercase()}")   // part 93
                    if (banner != 0) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(banner), k.title,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(2.4f).clip(RoundedCornerShape(12.dp))
                            .border(BorderStroke(2.dp, CrownGold), RoundedCornerShape(12.dp)).testTag("event_banner"))
                    Surface(color = EPanel, border = BorderStroke(2.dp, CrownGold), shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.padding(14.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val eArt = namedArt("event_${k.name.lowercase()}")
                            androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                if (eArt != 0) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(eArt), null,
                                    modifier = Modifier.size(52.dp).padding(end = 8.dp))
                                Text((if (eArt != 0) "" else "${k.icon}  ") + k.title, color = EGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                            }
                            Text(k.howToScore, color = ParchmentIvory, fontSize = 13.sp)
                            Text("Your points: ${formatCompact(status.points)}" + (status.rank?.let { "  •  rank #$it" } ?: ""),
                                color = EGreen, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text("A new event starts every Sunday at 7 PM Eastern (Monday 00:00 UTC).", color = EDim, fontSize = 11.sp)
                        }
                    }
                    Text("CHESTS", color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    (1..3).forEach { n -> ChestRow(n, k, status, onClaim) }
                    if (status.lastPaid && status.lastTop.isNotEmpty()) {
                        Surface(color = EPanel, border = BorderStroke(1.dp, CrownGold.copy(alpha = 0.5f)), shape = RoundedCornerShape(10.dp)) {
                            Column(Modifier.padding(12.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("LAST WEEK", color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                status.lastTop.forEachIndexed { i, e ->
                                    Text("${listOf("🥇", "🥈", "🥉")[i]}  ${e.name} • ${formatCompact(e.points)}",
                                        color = if (e.me) EGreen else ParchmentIvory, fontSize = 14.sp)
                                }
                                status.lastRank?.let { r ->
                                    Text("You finished #$r and won ${EventKind.prize(r).describe()}!", color = EGreen,
                                        fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                    Text("PRIZES FOR THE TOP 10", color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        modifier = Modifier.padding(top = 6.dp))
                    listOf(1 to "🥇 1st", 2 to "🥈 2nd", 3 to "🥉 3rd", 4 to "4th to 10th").forEach { (r, label) ->
                        Row(Modifier.fillMaxWidth()) {
                            Text(label, color = ParchmentIvory, fontSize = 13.sp, modifier = Modifier.width(96.dp))
                            Text(EventKind.prize(r).describe(), color = EDim, fontSize = 12.sp)
                        }
                    }
                    Text("LEADERBOARD", color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        modifier = Modifier.padding(top = 6.dp))
                    if (status.top.isEmpty()) Text("No one has scored yet. Be the first!", color = EDim, fontSize = 13.sp)
                    status.top.forEachIndexed { i, e ->
                        Row(
                            Modifier.fillMaxWidth().background(if (e.me) Color(0x33F1DFAE) else Color.Transparent, RoundedCornerShape(6.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(when (i) { 0 -> "🥇"; 1 -> "🥈"; 2 -> "🥉"; else -> "#${i + 1}" }, color = EDim, modifier = Modifier.width(40.dp))
                            Text(e.name, color = ParchmentIvory, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Text(formatCompact(e.points), color = EGold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChestRow(n: Int, k: EventKind, s: EventStatus, onClaim: () -> Unit) {
    val need = k.milestones[n - 1]
    val opened = s.claimed >= n
    val ready = !opened && s.claimed == n - 1 && s.points >= need
    Surface(color = EPanel, border = BorderStroke(1.dp, if (ready) EGreen else CrownGold.copy(alpha = 0.3f)), shape = RoundedCornerShape(10.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (opened) "📭" else "🎁", fontSize = 30.sp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Chest $n • ${formatCompact(need)} points", color = ParchmentIvory, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(EventKind.chestRewards[n - 1].describe(), color = EDim, fontSize = 12.sp)
                LinearProgressIndicator(
                    progress = { (s.points.toFloat() / need).coerceIn(0f, 1f) },
                    color = if (s.points >= need) EGreen else CrownGold, trackColor = Color(0xFF3A2E22),
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                )
            }
            Spacer(Modifier.width(8.dp))
            if (opened) Text("✅", fontSize = 22.sp)
            else Button(
                onClick = onClaim, enabled = ready,
                colors = ButtonDefaults.buttonColors(containerColor = EGreen, contentColor = Color(0xFF0B2A12),
                    disabledContainerColor = Color(0xFF2E261E), disabledContentColor = Color(0xFF7A6E60))
            ) { Text("Open", fontWeight = FontWeight.Bold) }
        }
    }
}
