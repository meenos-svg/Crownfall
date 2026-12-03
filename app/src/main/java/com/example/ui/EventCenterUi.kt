package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.CalendarEvent
import com.example.data.CalendarRow
import com.example.data.EventCalendar
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private val Wood = Color(0xFF2A1C12)
private val Frame = Color(0xFFB8914E)
private val Cell = Color(0xFF7A5A36)
private val CellAlt = Color(0xFF6E5030)
private val BarLive = Color(0xFFE0A85A)
private val BarSoon = Color(0xFFB98A50)
private val Ink = Color(0xFF3B2A16)
private val Live = Color(0xFF3FCF5A)
private val HeadText = Color(0xFFE9DCC2)

private val COL: Dp = 64.dp
private val ROW: Dp = 92.dp
private val TILE: Dp = 96.dp
private const val DAY_MS = 86_400_000L

/**
 * The Event Center (part 118): every scheduled event on one calendar, today first, two weeks across.
 * Tap a row to open the event; [onOpen] gets the events that have their own screen.
 */
@Composable
fun EventCenterScreen(cal: EventCalendar?, nowMs: Long, onLoad: () -> Unit, onOpen: (CalendarEvent) -> Unit, onDismiss: () -> Unit, days: Int = 14) {
    LaunchedEffect(Unit) { onLoad() }
    var about by remember { mutableStateOf<CalendarRow?>(null) }
    val zone = remember { ZoneId.systemDefault() }
    val today = remember(nowMs / DAY_MS) { Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate() }
    val startMs = today.atStartOfDay(zone).toInstant().toEpochMilli()
    val dates = (0 until days).map { today.plusDays(it.toLong()) }
    val hScroll = rememberScrollState()
    // live and soonest first, always-on rows last
    val rows = (cal?.rows ?: emptyList()).sortedWith(compareBy<CalendarRow> { it.always }.thenBy { if (it.live(nowMs)) 0 else 1 }
        .thenBy { it.current(nowMs)?.startsMs ?: Long.MAX_VALUE })

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1E140C), Color(0xFF0E0906))))
            .statusBarsPadding().navigationBarsPadding().testTag("event_center")) {
            ReportTitleBar("Event Center", onBack = onDismiss)
            Column(Modifier.fillMaxWidth().weight(1f).padding(8.dp).clip(RoundedCornerShape(8.dp)).border(BorderStroke(3.dp, Frame), RoundedCornerShape(8.dp))
                .background(Wood)) {
                // dates across the top
                Row(Modifier.height(40.dp)) {
                    Box(Modifier.width(TILE).fillMaxHeight().background(Color(0xFF3A2616)), contentAlignment = Alignment.Center) {
                        Text("${today.monthValue}.${today.dayOfMonth}", color = HeadText, fontSize = 12.sp)
                    }
                    Row(Modifier.horizontalScroll(hScroll)) {
                        dates.forEachIndexed { i, d ->
                            val weekend = d.dayOfWeek.value >= 6
                            Box(Modifier.width(COL).fillMaxHeight().background(if (i == 0) Color(0xFFD9822B) else Color(0xFF5A2A1E))
                                .border(BorderStroke(0.5.dp, Color(0x55000000))), contentAlignment = Alignment.Center) {
                                Text("${d.monthValue}.${d.dayOfMonth}", color = if (i == 0) Color.White else if (weekend) Color(0xFFFF6A5A) else HeadText,
                                    fontSize = 16.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (cal == null) Text("Loading…", color = HeadText, modifier = Modifier.padding(20.dp))
                    rows.forEach { r ->
                        Row(Modifier.height(ROW).clickable { if (r.event.opens) onOpen(r.event) else about = r }.testTag("event_row_${r.event.key}")) {
                            EventTile(r, nowMs)
                            EventLane(r, nowMs, startMs, days, hScroll)
                        }
                    }
                }
            }
            Text("Tap an event to open it. Times are shown in your time zone.", color = Color(0xFFB59B74), fontSize = 12.sp,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
        }
    }
    about?.let { r ->
        AlertDialog(onDismissRequest = { about = null }, title = { Text("${r.event.icon} ${r.event.title}") },
            text = { Text(r.event.blurb + "\n\n" + r.status(nowMs)) },
            confirmButton = { TextButton(onClick = { about = null }) { Text("OK") } })
    }
}

@Composable
private fun EventTile(r: CalendarRow, nowMs: Long) {
    Box(Modifier.width(TILE).fillMaxHeight().background(Color(0xFF24170E)).border(BorderStroke(0.5.dp, Color(0x66000000))).padding(5.dp)) {
        Column(Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp))
            .background(Brush.verticalGradient(listOf(Color(r.event.color), Color(r.event.color).copy(alpha = 0.55f))))
            .border(BorderStroke(1.5.dp, Frame), RoundedCornerShape(6.dp)),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(r.event.icon, fontSize = 26.sp)
            Text(r.event.title, color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, lineHeight = 12.sp, maxLines = 2)
        }
        if (r.live(nowMs) && !r.always) Box(Modifier.align(Alignment.TopEnd).size(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFFE53935)))
    }
}

@Composable
private fun EventLane(r: CalendarRow, nowMs: Long, startMs: Long, days: Int, hScroll: ScrollState) {
    val endMs = startMs + days * DAY_MS
    Box(Modifier.horizontalScroll(hScroll)) {
        // the grid
        Row(Modifier.width(COL * days).height(ROW)) {
            repeat(days) { i -> Box(Modifier.width(COL).fillMaxHeight().background(if (i % 2 == 0) Cell else CellAlt).border(BorderStroke(0.5.dp, Color(0x33000000)))) }
        }
        if (r.always) {
            Bar(0.dp, COL * days, live = true) { BarText("Always open", r.status(nowMs), true) }
            return@Box
        }
        val shown = r.windows.filter { it.endsMs > startMs && it.startsMs < endMs }
        if (shown.isEmpty()) Text("Nothing in the next ${days} days", color = HeadText.copy(alpha = 0.6f), fontSize = 12.sp, modifier = Modifier.padding(10.dp))
        val first = r.current(nowMs)
        shown.forEach { w ->
            val x = COL * ((w.startsMs.coerceAtLeast(startMs) - startMs).toFloat() / DAY_MS)
            val wd = COL * ((w.endsMs.coerceAtMost(endMs) - w.startsMs.coerceAtLeast(startMs)).toFloat() / DAY_MS)
            val live = w.live(nowMs)
            Bar(x, wd, live) {
                BarText(range(w.startsMs, w.endsMs), if (w == first) r.status(nowMs) else "", live)
            }
        }
    }
}

@Composable
private fun Bar(x: Dp, w: Dp, live: Boolean, content: @Composable () -> Unit) {
    Box(Modifier.offset(x = x).width(w.coerceAtLeast(6.dp)).height(ROW).padding(vertical = 4.dp)
        .background(if (live) BarLive else BarSoon, RoundedCornerShape(3.dp))) {
        Box(Modifier.wrapContentWidth(unbounded = true, align = Alignment.Start).padding(start = 6.dp, top = 4.dp)) { content() }
    }
}

@Composable
private fun BarText(range: String, status: String, live: Boolean) {
    Column {
        Text(range, color = Ink, fontSize = 13.sp, fontFamily = FontFamily.Serif, softWrap = false)
        if (status.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(status, color = if (live) Color(0xFF1F8A2E) else Ink, fontSize = 14.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, softWrap = false)
        }
    }
}

/** "12.1-12.15" in local dates (same day: "12.5 20:00"). */
private fun range(s: Long, e: Long): String {
    val z = ZoneId.systemDefault()
    val a = Instant.ofEpochMilli(s).atZone(z); val b = Instant.ofEpochMilli(e - 1).atZone(z)
    fun d(x: LocalDate) = "${x.monthValue}.${x.dayOfMonth}"
    return if (a.toLocalDate() == b.toLocalDate()) "${d(a.toLocalDate())} %02d:%02d".format(a.hour, a.minute)
    else "${d(a.toLocalDate())}-${d(b.toLocalDate())}"
}
