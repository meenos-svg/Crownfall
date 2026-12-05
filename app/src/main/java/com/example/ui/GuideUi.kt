package com.example.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.getValue
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ChapterState
import com.example.data.GuideTask
import com.example.data.RiseState
import com.example.data.formatCountdown
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ForgedIron
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WeatheredAsh

private val Done = Color(0xFF5BD17A)

@Composable
private fun TaskLine(t: GuideTask, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text((if (t.done) "✓ " else "• ") + t.label, color = if (t.done) Done else ParchmentIvory, fontSize = 13.sp)
            if (!t.done && t.need > 1) LinearProgressIndicator(progress = { t.progress }, modifier = Modifier.fillMaxWidth(), color = CrownGold)
        }
        trailing?.invoke()
    }
}

/** The current chapter (part 69): shown on the Daily Activity screen. */
@Composable
fun ChapterCard(st: ChapterState?, onClaim: () -> Unit, onOpenRise: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth().background(Color(0xFF221810), RoundedCornerShape(12.dp))
        .border(BorderStroke(1.dp, CrownGold.copy(alpha = 0.6f)), RoundedCornerShape(12.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (st == null) { Text("Loading chapter…", color = WeatheredAsh); return@Column }
        if (st.finished) { Text("📖 Every chapter is complete!", color = CrownGold, fontWeight = FontWeight.Bold) }
        else {
            Text("📖 Chapter ${st.chapter}/${ChapterState.LAST}: ${st.title}", color = CrownGold, fontWeight = FontWeight.Bold, fontSize = 16.sp, fontFamily = FontFamily.Serif)
            st.tasks.forEach { TaskLine(it) }
            Text("Reward: ${st.reward}", color = WeatheredAsh, fontSize = 12.sp)
            OutlinedButton(onClick = onClaim, enabled = st.ready, modifier = Modifier.fillMaxWidth().testTag("chapter_claim")) {
                Text(if (st.ready) "Complete chapter" else "Finish every task")
            }
        }
        onOpenRise?.let { OutlinedButton(onClick = it, modifier = Modifier.fillMaxWidth().testTag("open_rise")) { Text("🏰 Rise of the Citadel (7-day event)") } }
    }
}

/** Rise of the Citadel (part 69). */
@Composable
fun RiseScreen(st: RiseState?, nowMs: Long, onLoad: () -> Unit, onClaim: (Int, String) -> Unit, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { onLoad() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = ForgedIron, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.padding(14.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Rise of the Citadel", color = CrownGold, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = onDismiss, border = BorderStroke(1.dp, CrownGold)) { Text("Close", color = CrownGold) }
                }
                if (st == null) { Text("Loading…", color = WeatheredAsh); return@Column }
                Text(if (st.open) "Day ${st.day.coerceAtMost(7)} of 7 • closes in ${formatCountdown(st.closesAtMs - nowMs)}" else "The event has ended.",
                    color = ParchmentIvory, fontSize = 13.sp)
                Text("${st.points} points (${RiseState.PER_TASK} a task)", color = CrownGold, fontWeight = FontWeight.Bold)
                LinearProgressIndicator(progress = { (st.points / 100f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), color = CrownGold)
                st.milestones.forEach { m ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${m.at}: ${RiseState.MILESTONE_REWARDS[m.at]}", color = if (m.claimed) Done else ParchmentIvory, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = { onClaim(0, m.at.toString()) }, enabled = st.open && !m.claimed && st.points >= m.at) { Text(if (m.claimed) "✓" else "Claim") }
                    }
                }
                st.days.forEach { d ->
                    Text("Day ${d.day}: ${RiseState.THEMES.getOrElse(d.day - 1) { "" }}" + if (!d.open) " (opens later)" else "",
                        color = if (d.open) CrownGold else WeatheredAsh, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.padding(top = 6.dp))
                    if (d.open) d.tasks.forEach { t ->
                        TaskLine(t) {
                            OutlinedButton(onClick = { onClaim(d.day, t.key) }, enabled = st.open && t.done && !t.claimed) { Text(if (t.claimed) "✓" else "+3") }
                        }
                    }
                }
            }
        }
    }
}

/** Rewards waiting in Rise of the Citadel: finished-but-unclaimed tasks in open days, and reached milestones. */
fun riseClaimable(st: com.example.data.RiseState?): Int {
    if (st == null || !st.open) return 0
    val tasks = st.days.filter { it.open }.sumOf { d -> d.tasks.count { it.done && !it.claimed } }
    val miles = st.milestones.count { !it.claimed && st.points >= it.at }
    return tasks + miles
}

/** The floating Rise of the Citadel button on the main screen (part 138): castle medallion, day, countdown, red badge. */
@Composable
fun RiseFloatingButton(st: com.example.data.RiseState?, nowMs: Long, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val ready = riseClaimable(st)
    val pulse by androidx.compose.animation.core.rememberInfiniteTransition(label = "rise").animateFloat(
        1f, if (ready > 0) 1.08f else 1f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(700), androidx.compose.animation.core.RepeatMode.Reverse), label = "p")
    Column(modifier.clickable(onClick = onClick).testTag("rise_float"), horizontalAlignment = Alignment.CenterHorizontally) {
        androidx.compose.foundation.layout.Box(Modifier.size(58.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }) {
            androidx.compose.foundation.layout.Box(
                Modifier.matchParentSize().clip(CircleShape)
                    .border(2.5.dp, androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFFFFE8A0), CrownGold, Color(0xFF7A5A20))), CircleShape)
            ) {
                Image(painterResource(com.example.R.drawable.thumb_citadel), "Rise of the Citadel", contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize().padding(3.dp).clip(CircleShape))
            }
            if (ready > 0) androidx.compose.foundation.layout.Box(
                Modifier.align(Alignment.TopEnd).size(20.dp).clip(CircleShape).background(Color(0xFFD7263D)).border(1.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) { Text(if (ready > 9) "9+" else "$ready", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
        }
        Text("Rise", color = CrownGold, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif,
            modifier = Modifier.background(Color(0xCC0B0806), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp))
        if (st != null && st.open) Text("Day ${st.day.coerceAtMost(7)}/7 • ${formatCountdown(st.closesAtMs - nowMs)}", color = ParchmentIvory, fontSize = 9.sp,
            modifier = Modifier.background(Color(0xAA0B0806), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp))
    }
}
