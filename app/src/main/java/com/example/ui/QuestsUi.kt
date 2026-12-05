package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ChapterState
import com.example.data.GrowthQuest
import com.example.data.GuideTask
import com.example.data.QuickAction
import com.example.data.Quests
import com.example.data.formatCompact

private val QzGold = Color(0xFFE6C47A)
private val QzIvory = Color(0xFFF2E6C8)
private val QzDim = Color(0xFFB0A898)
private val QzGreen = Color(0xFF5BD17A)
private val QzBlue = Color(0xFF3F7FD0)

/** Main / Growth / Daily tabs with red badges (part 137). */
@Composable
fun QuestTabs(tab: Int, mainBadge: Int, growthBadge: Int, dailyBadge: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("Main" to mainBadge, "Growth" to growthBadge, "Daily" to dailyBadge).forEachIndexed { i, (label, badge) ->
            val on = i == tab
            Box(Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(8.dp))
                .background(if (on) Brush.verticalGradient(listOf(Color(0xFF5A4126), Color(0xFF2E2014))) else Brush.verticalGradient(listOf(Color(0xFF1E1812), Color(0xFF120E0A))))
                .border(1.dp, if (on) QzGold else QzGold.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                .clickable { onSelect(i) }.testTag("quests_tab_$i"), contentAlignment = Alignment.Center) {
                Text(label.uppercase(), color = if (on) QzGold else QzDim, fontSize = 14.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
                if (badge > 0) Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(18.dp).clip(CircleShape).background(Color(0xFFD7263D)),
                    contentAlignment = Alignment.Center) { Text(if (badge > 9) "9+" else "$badge", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(title, color = QzIvory, fontSize = 17.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
        Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(listOf(QzGold, QzGold.copy(alpha = 0.1f)))))
    }
}

@Composable
private fun RewardChips(r: Map<String, Long>) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Quests.rewardLine(r).forEach { (icon, amt) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(icon, fontSize = 12.sp, color = QzGold)
                Text(" $amt", color = QzIvory, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** The Go / Claim button on the right of a quest. */
@Composable
private fun QuestButton(done: Boolean, claimed: Boolean, canGo: Boolean, tag: String, onClaim: () -> Unit, onGo: () -> Unit) {
    val (label, color, enabled) = when {
        claimed -> Triple("Claimed", Color(0xFF3A3430), false)
        done -> Triple("Claim", QzGreen, true)
        else -> Triple("Go", QzBlue, canGo)
    }
    Box(Modifier.width(84.dp).height(38.dp).clip(RoundedCornerShape(6.dp))
        .background(Brush.verticalGradient(listOf(color.copy(alpha = if (enabled) 1f else 0.5f), color.copy(alpha = if (enabled) 0.7f else 0.35f))))
        .clickable(enabled = enabled) { if (done) onClaim() else onGo() }.testTag(tag), contentAlignment = Alignment.Center) {
        Text(label, color = Color.White, fontSize = 15.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
    }
}

/** One quest row: label, progress, rewards, the Go / Claim button. */
@Composable
private fun QuestRow(label: String, have: Double, need: Double, done: Boolean, claimed: Boolean, reward: Map<String, Long>,
                     action: QuickAction?, tag: String, core: Boolean = false, onClaim: () -> Unit, onGo: (QuickAction) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
        .background(if (core) Brush.horizontalGradient(listOf(Color(0xFF3A2A16), Color(0xFF1E1610))) else Brush.horizontalGradient(listOf(Color(0xFF1E1812), Color(0xFF15110D))))
        .border(1.dp, if (core) QzGold else QzGold.copy(alpha = 0.25f), RoundedCornerShape(10.dp)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text((if (claimed) "✓ " else "") + label, color = if (claimed) QzGreen else QzIvory, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (need > 1 && !claimed) {
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xCC000000))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth((have / need).toFloat().coerceIn(0f, 1f))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF8A5A10), QzGold))))
                }
            }
            if (!claimed) RewardChips(reward)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (!claimed) Text("${formatCompact(minOf(have, need).toLong())}/${formatCompact(need.toLong())}", color = if (done) QzGreen else QzDim, fontSize = 12.sp)
            QuestButton(done, claimed, action != null, tag, onClaim) { action?.let(onGo) }
        }
    }
}

/** Main Quests: the current chapter like a story page: its Core quest, side quests, then the chapter reward. */
@Composable
fun MainQuestPanel(ch: ChapterState?, onClaimTask: (String) -> Unit, onClaimChapter: () -> Unit, onGo: (QuickAction) -> Unit) {
    if (ch == null) { Text("Loading…", color = QzDim); return }
    if (ch.finished) {
        Text("📖 Every chapter is complete. Growth Quests carry on from here.", color = QzGold, fontSize = 15.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(16.dp))
        return
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brush.verticalGradient(listOf(Color(0xFF3A2814), Color(0xFF1A120B))))
        .border(1.dp, QzGold.copy(alpha = 0.6f), RoundedCornerShape(12.dp)).padding(14.dp)) {
        Text("CHAPTER ${ch.chapter} / ${ChapterState.LAST}", color = QzDim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(ch.title, color = QzGold, fontSize = 24.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
    }
    val core = ch.tasks.firstOrNull { it.core }
    if (core != null) {
        SectionHeader("Core Quest")
        TaskRow(core, onClaimTask, onGo)
    }
    SectionHeader("Quests")
    ch.tasks.filter { !it.core }.forEach { TaskRow(it, onClaimTask, onGo) }
    // chapter reward
    val doneCount = ch.tasks.count { it.done }
    Column(Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1E1610))
        .border(1.dp, if (ch.ready) QzGreen else QzGold.copy(alpha = 0.4f), RoundedCornerShape(12.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Chapter Rewards", color = QzGold, fontSize = 16.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
        Text("Progress: $doneCount / ${ch.tasks.size}", color = QzIvory, fontSize = 13.sp)
        Text(ch.reward, color = QzDim, fontSize = 13.sp)
        Box(Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(8.dp))
            .background(if (ch.ready) Brush.verticalGradient(listOf(Color(0xFFE6C47A), Color(0xFF9A7228))) else Brush.verticalGradient(listOf(Color(0xFF3A3430), Color(0xFF26221E))))
            .clickable(enabled = ch.ready, onClick = onClaimChapter).testTag("chapter_claim"), contentAlignment = Alignment.Center) {
            Text(if (ch.ready) "Claim & open Chapter ${ch.chapter + 1}" else "Finish every quest to claim", color = if (ch.ready) Color(0xFF1A120B) else QzDim,
                fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
        }
    }
}

@Composable
private fun TaskRow(t: GuideTask, onClaim: (String) -> Unit, onGo: (QuickAction) -> Unit) {
    QuestRow(t.label, t.have, t.need, t.done, t.claimed, t.reward, Quests.action(t.key), "quest_${t.key}", core = t.core,
        onClaim = { onClaim(t.key) }, onGo = onGo)
}

/** Growth Quests: every track's next tier, by category; finished ones first. */
@Composable
fun GrowthQuestList(growth: List<GrowthQuest>, onClaim: (String) -> Unit, onGo: (QuickAction) -> Unit) {
    if (growth.isEmpty()) { Text("Loading…", color = QzDim); return }
    Quests.CATEGORIES.forEach { (cat, title) ->
        val list = growth.filter { it.cat == cat }.sortedWith(compareBy({ !(it.done && !it.complete) }, { it.complete }))
        if (list.isEmpty()) return@forEach
        SectionHeader(title)
        list.forEach { q ->
            if (q.complete) Text("✓ ${q.track.lowercase().replaceFirstChar { it.uppercase() }}: every tier done (${q.tiers}/${q.tiers})", color = QzGreen, fontSize = 13.sp)
            else QuestRow("${Quests.growthLabel(q)}  •  ${q.tier + 1}/${q.tiers}", q.have, q.need, q.done, false, q.reward, Quests.action(q.key),
                "growth_${q.track}", onClaim = { onClaim(q.track) }, onGo = onGo)
        }
    }
}

/** The current Main Quest, floating on the city (part 137): tap the text to open Quests, the button to Go or Claim. */
@Composable
fun QuestFloatBar(ch: ChapterState?, onClaim: (String) -> Unit, onGo: (QuickAction) -> Unit, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val t = Quests.featured(ch) ?: return
    Row(modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(10.dp))
        .background(Brush.horizontalGradient(listOf(Color(0xE61A120B), Color(0xCC2A1E12))))
        .border(1.dp, QzGold.copy(alpha = 0.7f), RoundedCornerShape(10.dp)).padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
        .testTag("quest_float"), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f, fill = false).clickable(onClick = onOpen)) {
            Text(if (t.core) "CORE QUEST" else "MAIN QUEST", color = QzGold, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Text(t.label, color = QzIvory, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (t.need > 1 && !t.done) Text("${formatCompact(t.have.toLong())} / ${formatCompact(t.need.toLong())}", color = QzDim, fontSize = 10.sp)
        }
        Spacer(Modifier.width(8.dp))
        val action = Quests.action(t.key)
        Box(Modifier.width(62.dp).height(32.dp).clip(RoundedCornerShape(6.dp))
            .background(if (t.done) QzGreen else QzBlue)
            .clickable { if (t.done) onClaim(t.key) else if (action != null) onGo(action) else onOpen() }.testTag("quest_float_go"),
            contentAlignment = Alignment.Center) {
            Text(if (t.done) "Claim" else "Go", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
        }
    }
}
