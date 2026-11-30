package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PlayerEmpire
import com.example.data.QuickAction
import com.example.data.QuickFind
import com.example.data.QuickRow
import com.example.data.QuickSection
import com.example.data.QuickState
import com.example.data.WorldMarch
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val QfGold = Color(0xFFE8C474)
private val QfPanel = Color(0xF2141416)
private val QfRow = Color(0xFF1C1D21)
private val utcFmt = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneOffset.UTC)

/** The hexagon tab on the left edge that slides Quick Find out; shows how many things need you. */
@Composable
fun QuickFindHandle(todo: Int, open: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.size(width = 34.dp, height = 74.dp).clickable(onClick = onClick).testTag("quickfind_handle")) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            val p = Path().apply { moveTo(0f, 0f); lineTo(w * 0.62f, h * 0.12f); lineTo(w, h * 0.5f); lineTo(w * 0.62f, h * 0.88f); lineTo(0f, h); close() }
            drawPath(p, Brush.horizontalGradient(listOf(Color(0xE61E2024), Color(0xF0343840))))
            drawPath(p, QfGold.copy(alpha = 0.6f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5f))
        }
        Text(if (open) "«" else "»", color = QfGold, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center).padding(end = 6.dp))
        if (todo > 0 && !open) {
            Box(Modifier.align(Alignment.TopEnd).size(18.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFFD7263D)), contentAlignment = Alignment.Center) {
                Text(if (todo > 9) "9+" else "$todo", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Quick Find: a panel that slides in from the left with three tabs: Military, Daily Essentials
 * and a To-do list of everything idle or waiting. Every row has a Go button that takes you there.
 */
@Composable
fun BoxScope.QuickFindPanel(
    visible: Boolean,
    empire: PlayerEmpire,
    nowMs: Long,
    myMarches: List<WorldMarch>,
    onGo: (QuickAction) -> Unit,
    onClose: () -> Unit,
    topPad: androidx.compose.ui.unit.Dp,
    bottomPad: androidx.compose.ui.unit.Dp
) {
    var tab by rememberSaveable { mutableIntStateOf(1) }
    // a light scrim; tapping outside closes
    AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.matchParentSize()) {
        Box(Modifier.fillMaxSize().background(Color(0x66000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose))
    }
    AnimatedVisibility(
        visible, enter = slideInHorizontally { -it }, exit = slideOutHorizontally { -it },
        modifier = Modifier.align(Alignment.CenterStart).padding(top = topPad + 8.dp, bottom = bottomPad + 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.fillMaxHeight().width(330.dp).background(QfPanel, RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                    .border(BorderStroke(1.5.dp, Color(0xFF4A4A50)), RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
            ) {
                // title
                Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF3A4A58), Color(0xFF222A32)))).padding(vertical = 10.dp)) {
                    Text("Overview", color = Color.White, fontSize = 20.sp, modifier = Modifier.align(Alignment.Center))
                }
                // tabs
                Row(Modifier.fillMaxWidth().padding(6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("Military", "Daily", "To-do").forEachIndexed { i, t ->
                        val on = i == tab
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(3.dp))
                                .background(if (on) Brush.verticalGradient(listOf(Color(0xFFEDE3C8), Color(0xFFCDBF9A))) else Brush.verticalGradient(listOf(Color(0xFF2E3238), Color(0xFF1E2126))))
                                .border(BorderStroke(1.dp, if (on) Color(0xFFFFF2CC) else Color(0xFF3A3E46)), RoundedCornerShape(3.dp))
                                .clickable { tab = i }.padding(vertical = 9.dp).testTag("quickfind_tab_$i"),
                            contentAlignment = Alignment.Center
                        ) { Text(t, color = if (on) Color(0xFF2A2418) else Color(0xFFD0D4DA), fontSize = 15.sp) }
                    }
                }
                val (daily, military) = QuickFind.sections(empire, nowMs, myMarches)
                when (tab) {
                    0 -> SectionList(military, onGo)
                    1 -> SectionList(daily, onGo)
                    else -> {
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Current Time (UTC)", color = Color(0xFFE0E0E0), fontSize = 14.sp)
                            Text(utcFmt.format(Instant.ofEpochMilli(nowMs)), color = Color(0xFF6BE36B), fontSize = 18.sp)
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF4A4436)))
                        val todo = QuickFind.todo(empire, nowMs, myMarches)
                        if (todo.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No tasks pending", color = Color.White, fontSize = 18.sp)
                        } else LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            item { Spacer(Modifier.height(4.dp)) }
                            items(todo, key = { it.key }) { QfRowView(it, onGo) }
                        }
                    }
                }
            }
            // the handle travels with the panel so it can close it
            QuickFindHandle(0, open = true, onClick = onClose)
        }
    }
}

@Composable
private fun SectionList(sections: List<QuickSection>, onGo: (QuickAction) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
        sections.forEach { s ->
            item(key = "h_${s.title}") {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.icon, fontSize = 20.sp, modifier = Modifier.width(32.dp), textAlign = TextAlign.Center)
                    Text(s.title, color = QfGold, fontSize = 17.sp)
                }
            }
            items(s.rows, key = { it.key }) { QfRowView(it, onGo) }
            item(key = "d_${s.title}") { Box(Modifier.fillMaxWidth().padding(top = 8.dp).height(1.dp).background(Color(0xFF2E2C28))) }
        }
        item { Spacer(Modifier.height(10.dp)) }
    }
}

@Composable
private fun QfRowView(r: QuickRow, onGo: (QuickAction) -> Unit) {
    Row(Modifier.fillMaxWidth().background(QfRow, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(26.dp).rotate(45f).background(Color(0xFF2A2C30)).border(BorderStroke(1.dp, Color(0xFF8A8A90))))
            Text(r.icon, fontSize = 15.sp)
        }
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Text(r.title, color = Color(0xFFEDEDED), fontSize = 15.sp, maxLines = 1)
            Text(r.status, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = when (r.state) {
                QuickState.BUSY -> Color(0xFF7FC4FF)
                QuickState.IDLE -> Color(0xFFFFB35C)
                QuickState.READY -> Color(0xFF7CE36A)
                QuickState.INFO -> Color(0xFF9A9AA0)
            })
        }
        val a = r.action
        if (a != null) {
            val ready = r.state == QuickState.READY
            Box(
                Modifier.width(62.dp).clip(RoundedCornerShape(3.dp))
                    .background(if (ready) Brush.verticalGradient(listOf(Color(0xFF4F9A4A), Color(0xFF2E6A2A))) else Brush.verticalGradient(listOf(Color(0xFF5A7E9E), Color(0xFF3A5A78))))
                    .clickable { onGo(a) }.padding(vertical = 8.dp).testTag("quickfind_go_${r.key}"),
                contentAlignment = Alignment.Center
            ) { Text("Go", color = Color.White, fontSize = 15.sp) }
        }
    }
}

