package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.Daily
import com.example.data.DailyQuest
import com.example.data.PlayerEmpire
import com.example.data.formatCountdown
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ParchmentIvory

private val QGold = Color(0xFFF1DFAE)
private val QDim = Color(0xFFBDB3A0)
private val QPanel = Color(0xFF221810)
private val QGreen = Color(0xFF5BD17A)

/** Daily quests, the daily chest and the 7-day login calendar. */
@Composable
fun DailyQuestsScreen(
    empire: PlayerEmpire,
    nowEpochMs: Long,
    onClaimQuest: (DailyQuest) -> Unit = {},
    onClaimChest: () -> Unit = {},
    onClaimLogin: () -> Unit,
    onDismiss: () -> Unit,
    activity: com.example.data.ActivityState? = null,
    onLoadActivity: () -> Unit = {},
    onClaimActivity: (Int) -> Unit = {},
    chapter: com.example.data.ChapterState? = null,
    onLoadChapter: () -> Unit = {},
    onClaimChapter: () -> Unit = {},
    onOpenRise: (() -> Unit)? = null
) {
    androidx.compose.runtime.LaunchedEffect(Unit) { onLoadActivity(); onLoadChapter() }
    val m = Daily.multiplier(empire)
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
                        Text("DAILY ACTIVITY", color = QGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                        Text("Resets in ${formatCountdown(Daily.msUntilReset(nowEpochMs))}", color = QDim, fontSize = 12.sp)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Close", tint = CrownGold, modifier = Modifier.size(30.dp)) }
                }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LoginCalendar(empire, nowEpochMs, onClaimLogin)
                    ChapterCard(chapter, onClaimChapter, onOpenRise)
                    ActivityPanel(empire, activity ?: com.example.data.ActivityState(), onClaimActivity)
                    Text(
                        "Reach 100 of the 145 points a day. Crate sizes grow with your Castle (×1 / ×3 / ×8 / ×18). Resets at midnight UTC.",
                        color = QDim, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun LoginCalendar(empire: PlayerEmpire, nowEpochMs: Long, onClaim: () -> Unit) {
    val canClaim = Daily.canClaimLogin(empire, nowEpochMs)
    val day = Daily.loginDay(empire, nowEpochMs)
    Surface(color = QPanel, border = BorderStroke(1.dp, CrownGold.copy(alpha = 0.5f)), shape = RoundedCornerShape(10.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("📅  Login Rewards", color = QGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Daily.loginRewards.forEachIndexed { i, r ->
                    val d = i + 1
                    val done = d < day || (d == day && !canClaim)
                    val today = d == day && canClaim
                    val icon = when {
                        r.hourglasses > 0 && d == 7 -> "👑"
                        r.hourglasses > 0 -> "⌛"
                        r.gold > 0 && r.food == 0L -> "🪙"
                        r.stone > 0 && r.food == 0L -> "🪨"
                        else -> "🌾"
                    }
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                            .background(if (today) Color(0xFF5A4318) else Color(0xFF15100B))
                            .border(1.dp, if (today) CrownGold else Color(0xFF3A2E22), RoundedCornerShape(8.dp))
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Day $d", color = if (today) QGold else QDim, fontSize = 10.sp)
                        Text(if (done) "✅" else icon, fontSize = 20.sp)
                    }
                }
            }
            val r = Daily.loginRewards[day - 1]
            Text(
                (if (canClaim) "Day $day: " else "Collected today: ") + r.describe(),
                color = ParchmentIvory, fontSize = 13.sp
            )
            Button(
                onClick = onClaim, enabled = canClaim, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = CrownGold, contentColor = Color(0xFF2A1A08))
            ) { Text(if (canClaim) "Collect Day $day" else "Come back tomorrow", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun ChestCard(empire: PlayerEmpire, nowEpochMs: Long, m: Double, onClaim: () -> Unit) {
    val done = Daily.questsClaimed(empire, nowEpochMs)
    val opened = Daily.claimed(empire, Daily.CHEST, nowEpochMs)
    val ready = Daily.canOpenChest(empire, nowEpochMs)
    Surface(color = QPanel, border = BorderStroke(1.dp, if (ready) CrownGold else CrownGold.copy(alpha = 0.3f)), shape = RoundedCornerShape(10.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (opened) "📭" else "🎁", fontSize = 34.sp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Daily Chest", color = QGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(Daily.chestReward.scaled(m).describe(), color = QDim, fontSize = 12.sp)
                LinearProgressIndicator(
                    progress = { (done.toFloat() / Daily.CHEST_NEEDS).coerceAtMost(1f) },
                    color = CrownGold, trackColor = Color(0xFF3A2E22),
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                )
                Text("${done.coerceAtMost(Daily.CHEST_NEEDS)} / ${Daily.CHEST_NEEDS} quests claimed", color = QDim, fontSize = 11.sp)
            }
            Spacer(Modifier.width(8.dp))
            ClaimButton(ready = ready, claimed = opened, label = "Open", onClick = onClaim)
        }
    }
}

@Composable
private fun QuestRow(q: DailyQuest, empire: PlayerEmpire, nowEpochMs: Long, m: Double, onClaim: (DailyQuest) -> Unit) {
    val p = Daily.progress(empire, q, nowEpochMs)
    val claimed = Daily.claimed(empire, q.name, nowEpochMs)
    val ready = Daily.canClaim(empire, q, nowEpochMs)
    Surface(
        color = if (claimed) Color(0xFF15100B) else QPanel,
        border = BorderStroke(1.dp, if (ready) QGreen else CrownGold.copy(alpha = 0.25f)),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0xFF3A2A18)), contentAlignment = Alignment.Center) {
                val qArt = namedArt("quest_${q.name.lowercase()}")
                if (qArt != 0) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(qArt), q.title, modifier = Modifier.size(36.dp))
                else Text(q.icon, fontSize = 22.sp)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(q.title, color = if (claimed) QDim else ParchmentIvory, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(q.hint, color = QDim, fontSize = 12.sp)
                LinearProgressIndicator(
                    progress = { p.toFloat() / q.target },
                    color = if (p >= q.target) QGreen else CrownGold, trackColor = Color(0xFF3A2E22),
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                )
                Row {
                    Text("$p / ${q.target}", color = QDim, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Text(q.reward.scaled(m).describe(), color = QGold, fontSize = 11.sp)
                }
            }
            Spacer(Modifier.width(8.dp))
            ClaimButton(ready = ready, claimed = claimed, label = "Claim", onClick = { onClaim(q) })
        }
    }
}

@Composable
private fun ClaimButton(ready: Boolean, claimed: Boolean, label: String, onClick: () -> Unit) {
    if (claimed) {
        Text("✅", fontSize = 22.sp, modifier = Modifier.width(64.dp), textAlign = TextAlign.Center)
    } else {
        Button(
            onClick = onClick, enabled = ready,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = QGreen, contentColor = Color(0xFF0B2A12),
                disabledContainerColor = Color(0xFF2E261E), disabledContentColor = Color(0xFF7A6E60)
            ),
            modifier = Modifier.width(72.dp)
        ) { Text(label, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
    }
}

/** The round Quests button on the Citadel, with a red count of things to collect. */
@Composable
fun QuestsButton(badge: Int, onClick: () -> Unit, modifier: Modifier = Modifier, icon: String = "📜", label: String? = null) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Surface(
                onClick = onClick, shape = CircleShape, color = Color(0xCC1A120B),
                border = BorderStroke(2.dp, Brush.linearGradient(listOf(Color(0xFFFFE6A0), CrownGold, Color(0xFF7A5A20)))),
                shadowElevation = 6.dp, modifier = Modifier.size(58.dp)
            ) {
                Box(contentAlignment = Alignment.Center) { Text(icon, fontSize = 28.sp) }
            }
            if (badge > 0) {
                Box(
                    Modifier.align(Alignment.TopEnd).size(22.dp).clip(CircleShape).background(Color(0xFFD7263D))
                        .border(1.5.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) { Text("$badge", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            }
        }
        if (label != null) {
            Text(label, color = Color(0xFFF7EBD0), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 6f)),
                modifier = Modifier.padding(top = 2.dp).background(Color(0x99000000), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 1.dp))
        }
    }
}

@Composable
private fun ActivityPanel(empire: PlayerEmpire, st: com.example.data.ActivityState, onClaim: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().background(QPanel, RoundedCornerShape(12.dp)).border(BorderStroke(1.dp, CrownGold.copy(alpha = 0.6f)), RoundedCornerShape(12.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("${st.pts} / 100 points", color = QGold, fontWeight = FontWeight.Bold, fontSize = 18.sp, fontFamily = FontFamily.Serif)
        androidx.compose.material3.LinearProgressIndicator(progress = { (st.pts / 100f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), color = CrownGold)
        val m = com.example.data.Activity.bracket(empire.keepLevel)
        com.example.data.Activity.CHESTS.forEach { c ->
            val ready = st.pts >= c.pts && c.pts !in st.claimed
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("🎁 ${c.pts} pts • 💎 ${c.gems} • ♛ ${c.vip} VIP • ${c.speedups}", color = ParchmentIvory, fontSize = 13.sp)
                    Text("${c.drop} • crates: ${c.crates}" + if (m > 1) " ×$m" else "", color = QDim, fontSize = 11.sp)
                }
                ClaimButton(ready = ready, claimed = c.pts in st.claimed, label = "Open") { onClaim(c.pts) }
            }
        }
    }
    com.example.data.ActivityTask.entries.sortedBy { if (st.progress[it]?.second == true) 1 else 0 }.forEach { t ->
        val (prog, done) = st.progress[t] ?: (0.0 to false)
        Row(Modifier.fillMaxWidth().background(QPanel, RoundedCornerShape(10.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            val aArt = namedArt("activity_${t.name.lowercase()}").takeIf { it != 0 } ?: namedArt("quest_${t.name.lowercase()}")
            if (aArt != 0) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(aArt), null, modifier = Modifier.size(34.dp))
            else Text(t.icon, fontSize = 22.sp, modifier = Modifier.width(34.dp))
            Column(Modifier.weight(1f)) {
                Text(t.title + (t.alt?.let { " ($it)" } ?: ""), color = if (done) QDim else ParchmentIvory, fontSize = 13.sp)
                Text(if (done) "Done" else "${com.example.data.formatCompact(prog.toLong().coerceAtMost(t.target))} / ${com.example.data.formatCompact(t.target)}" +
                    (if (t == com.example.data.ActivityTask.TRAIN && st.traps > 0) " • traps ${st.traps.toLong()}/100" else ""),
                    color = if (done) QGreen else QDim, fontSize = 11.sp)
            }
            Text("+${t.pts}", color = if (done) QGreen else QGold, fontWeight = FontWeight.Bold)
        }
    }
}
