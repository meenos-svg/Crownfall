package com.example.ui

import androidx.compose.ui.res.imageResource
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R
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
            // part 137: the painted frame (stretched by its edges), painted title, tabs, rows and Go buttons
            Box(Modifier.fillMaxHeight().width(350.dp)) {
            QfFrame(Modifier.matchParentSize())
            Column(Modifier.fillMaxSize().padding(start = 22.dp, end = 22.dp, top = 44.dp, bottom = 46.dp)) {
                Image(painterResource(R.drawable.qf_title), "Overview", contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth(0.7f).height(40.dp).align(Alignment.CenterHorizontally))
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    listOf(R.drawable.qf_tab_military to "Military", R.drawable.qf_tab_daily to "Daily", R.drawable.qf_tab_todo to "To-do")
                        .forEachIndexed { i, (art, label) ->
                            val on = i == tab
                            Image(painterResource(art), label, contentScale = ContentScale.Fit,
                                colorFilter = if (on) null else androidx.compose.ui.graphics.ColorFilter.tint(Color(0x99000000), androidx.compose.ui.graphics.BlendMode.SrcAtop),
                                modifier = Modifier.weight(1f).height(54.dp).clickable { tab = i }.testTag("quickfind_tab_$i"))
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
                Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.title, color = QfGold, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif)
                }
            }
            items(s.rows, key = { it.key }) { QfRowView(it, onGo) }
            item(key = "d_${s.title}") { Box(Modifier.fillMaxWidth().padding(top = 8.dp).height(1.dp).background(Color(0xFF2E2C28))) }
        }
        item { Spacer(Modifier.height(10.dp)) }
    }
}

/** The painted row icon for a Quick Find row. */
private fun qfIcon(key: String): Int = when {
    key == "build" -> R.drawable.qf_icon_mountain
    key.startsWith("train") || key.startsWith("promo") -> R.drawable.qf_icon_horn
    key == "research" || key == "talents" -> R.drawable.qf_icon_tree
    key == "heal" || key == "walls" || key == "traps" -> R.drawable.qf_icon_skull
    key.startsWith("march") || key == "campaign" -> R.drawable.qf_icon_compass
    else -> R.drawable.qf_icon_dragon
}

/** The tall painted frame, drawn nine-slice so its corners and borders keep their shape at any panel size. */
@Composable
private fun QfFrame(modifier: Modifier) {
    val img = androidx.compose.ui.graphics.ImageBitmap.imageResource(R.drawable.qf_frame)
    val d = androidx.compose.ui.platform.LocalDensity.current
    Canvas(modifier) {
        val sw = img.width; val sh = img.height
        // source borders (qf_frame.webp 600 x 1067, the thin frame): left 51, right 51, top 248, bottom 161
        val sl = 51; val sr = 51; val st = 248; val sb = 161
        val dl = with(d) { 22.dp.toPx() }.toInt(); val dr = (dl * sr / sl.toFloat()).toInt()
        val dt = (dl * st / sl.toFloat()).toInt(); val db = (dl * sb / sl.toFloat()).toInt()
        val w = size.width.toInt(); val h = size.height.toInt()
        val xs = intArrayOf(0, sl, sw - sr, sw); val ys = intArrayOf(0, st, sh - sb, sh)
        val xd = intArrayOf(0, dl, w - dr, w); val yd = intArrayOf(0, dt, h - db, h)
        for (r in 0..2) for (c in 0..2) {
            drawImage(img,
                srcOffset = androidx.compose.ui.unit.IntOffset(xs[c], ys[r]),
                srcSize = androidx.compose.ui.unit.IntSize(xs[c + 1] - xs[c], ys[r + 1] - ys[r]),
                dstOffset = androidx.compose.ui.unit.IntOffset(xd[c], yd[r]),
                dstSize = androidx.compose.ui.unit.IntSize((xd[c + 1] - xd[c]).coerceAtLeast(0), (yd[r + 1] - yd[r]).coerceAtLeast(0)))
        }
    }
}

@Composable
private fun QfRowView(r: QuickRow, onGo: (QuickAction) -> Unit) {
    Row(Modifier.fillMaxWidth().height(50.dp).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(qfIcon(r.key)), null, modifier = Modifier.size(44.dp))
        Box(Modifier.weight(1f).fillMaxHeight()) {
            Image(painterResource(R.drawable.qf_bar), null, contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize())
            Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 10.dp)) {
                Text(r.title, color = Color(0xFFF2E6C8), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(r.status, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = when (r.state) {
                    QuickState.BUSY -> Color(0xFF7FC4FF)
                    QuickState.IDLE -> Color(0xFFFFB35C)
                    QuickState.READY -> Color(0xFF7CE36A)
                    QuickState.INFO -> Color(0xFFA8A49A)
                })
            }
        }
        val a = r.action
        if (a != null) {
            Box(Modifier.width(56.dp).fillMaxHeight().clickable { onGo(a) }.testTag("quickfind_go_${r.key}")) {
                Image(painterResource(R.drawable.qf_go), "Go", contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize(),
                )
                if (r.state == QuickState.READY) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF7CE36A)))
            }
        } else Spacer(Modifier.width(56.dp))
    }
}
