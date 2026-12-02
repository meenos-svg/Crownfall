package com.example.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.Dragon
import com.example.data.Landmark
import com.example.data.REALM_CENTER
import com.example.data.REALM_SQUARES
import com.example.data.RealmKingdom
import com.example.data.SERVER_MAP_SCALE
import com.example.data.Stronghold
import com.example.data.Territory
import com.example.data.TurfBanner
import com.example.data.WorldSpawn
import com.example.ui.theme.CrownGold
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.RoyalAzure
import com.example.ui.theme.WeatheredAsh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.roundToInt

/** What the realm overview can show and jump to (part 98). Positions are map squares. */
private data class OverviewMark(val x: Float, val y: Float, val name: String, val detail: String)

private val TerritoryPalette = listOf(
    Color(0xFFD23CD2), Color(0xFF19B7C9), Color(0xFFE07A1F), Color(0xFF8E5CF0), Color(0xFF2FBF6C), Color(0xFFE04B6A), Color(0xFF5AA0FF)
)

/** One colour per alliance: yours gold, pact partners blue, everyone else from a fixed palette by alliance id. */
internal fun overviewAllianceColor(allianceId: String, mine: String, pacts: Set<String>): Color = when {
    allianceId.isBlank() -> WeatheredAsh
    allianceId == mine -> CrownGold
    allianceId in pacts -> RoyalAzure
    else -> TerritoryPalette[Math.floorMod(allianceId.hashCode(), TerritoryPalette.size)]
}


/**
 * The whole realm on one screen (part 98): the painted map with your castle, your alliance, every alliance's
 * territory, rally bosses and realm events (the dragon, the Sovereign Citadel and landmarks). Monsters and
 * resource tiles are left out. Tap anywhere for its coordinates and Go.
 */
@Composable
fun RealmOverview(
    realmId: String,
    realmName: String,
    myUid: String,
    myAllianceId: String,
    pactAllianceIds: Set<String>,
    kingdoms: List<RealmKingdom>,
    strongholds: List<Stronghold>,
    landmarks: List<Landmark>,
    banners: List<TurfBanner>,
    spawns: List<WorldSpawn>,
    dragon: Dragon?,
    view: Pair<Offset, Offset>?,
    onGo: (Long, Long) -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current.applicationContext
    val image by produceState<ImageBitmap?>(null, realmId) {
        value = withContext(Dispatchers.IO) {
            runCatching { ctx.assets.open("realms/$realmId.jpg").use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull()
        }
    }
    var showTerritory by remember { mutableStateOf(true) }
    var showZones by remember { mutableStateOf(false) }
    var showAlliance by remember { mutableStateOf(true) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var picked by remember { mutableStateOf<Pair<Offset, OverviewMark?>?>(null) }
    val measurer = rememberTextMeasurer()

    val me = kingdoms.firstOrNull { it.ownerUid == myUid }
    val bosses = spawns.filter { it.isBoss }
    val marks = remember(kingdoms, strongholds, landmarks, bosses, dragon) {
        buildList {
            me?.let { add(OverviewMark(it.coordX.toFloat(), it.coordY.toFloat(), "Your castle", "Castle Lv ${it.keepLevel}")) }
            kingdoms.filter { it.ownerUid != myUid && myAllianceId.isNotBlank() && it.allianceId == myAllianceId }.forEach {
                add(OverviewMark(it.coordX.toFloat(), it.coordY.toFloat(), it.lordName, "[${it.allianceTag}] · Castle Lv ${it.keepLevel}"))
            }
            strongholds.forEach { add(OverviewMark(it.coordX.toFloat(), it.coordY.toFloat(), it.displayName, "[${it.allianceTag}] stronghold Lv ${it.level}")) }
            landmarks.forEach {
                add(OverviewMark(it.coordX.toFloat(), it.coordY.toFloat(), it.name, if (it.isHeld) "Held by [${it.holderTag}]" else "Unclaimed"))
            }
            bosses.forEach {
                val b = com.example.data.Bosses.of(it.level)
                add(OverviewMark(it.posX / SERVER_MAP_SCALE.toFloat(), it.posY / SERVER_MAP_SCALE.toFloat(), b.name, "Rally boss · tier ${b.tier}"))
            }
            dragon?.takeIf { it.isAlive }?.let { add(OverviewMark(it.coordX.toFloat(), it.coordY.toFloat(), it.name, "The Red Dragon · Lv ${it.level}")) }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xFF0D0B10)).testTag("realm_overview")) {
            // square map that fits the screen, then the player's zoom and pan
            fun base(): Float = minOf(boxSize.width, boxSize.height).toFloat() * 0.98f
            fun toScreen(x: Float, y: Float): Offset {
                val b = base() * zoom; val s = b / REALM_SQUARES
                val ox = boxSize.width / 2f - b / 2f + pan.x; val oy = boxSize.height / 2f - b / 2f + pan.y
                return Offset(ox + x * s, oy + y * s)
            }
            fun toWorld(p: Offset): Offset {
                val b = base() * zoom; val s = b / REALM_SQUARES
                val ox = boxSize.width / 2f - b / 2f + pan.x; val oy = boxSize.height / 2f - b / 2f + pan.y
                return Offset((p.x - ox) / s, (p.y - oy) / s)
            }
            Canvas(
                Modifier.fillMaxSize().onSizeChanged { boxSize = it }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, p, z, _ ->
                            zoom = (zoom * z).coerceIn(1f, 5f)
                            val lim = base() * zoom / 2f
                            pan = Offset((pan.x + p.x).coerceIn(-lim, lim), (pan.y + p.y).coerceIn(-lim, lim))
                        }
                    }
                    .pointerInput(marks) {
                        detectTapGestures { tap ->
                            val w = toWorld(tap)
                            if (w.x < 0 || w.y < 0 || w.x > REALM_SQUARES || w.y > REALM_SQUARES) { picked = null; return@detectTapGestures }
                            val s = base() * zoom / REALM_SQUARES
                            val near = marks.minByOrNull { hypot((it.x - w.x).toDouble(), (it.y - w.y).toDouble()) }
                                ?.takeIf { hypot((it.x - w.x).toDouble(), (it.y - w.y).toDouble()) * s < 28 * density }
                            if (near != null) picked = Offset(near.x, near.y) to near
                            else {   // an empty spot: go straight there
                                onGo(w.x.roundToInt().toLong().coerceIn(0L, REALM_SQUARES), w.y.roundToInt().toLong().coerceIn(0L, REALM_SQUARES))
                                onDismiss()
                            }
                        }
                    }
            ) {
                val tl = toScreen(0f, 0f); val br = toScreen(REALM_SQUARES.toFloat(), REALM_SQUARES.toFloat())
                val sq = (br.x - tl.x) / REALM_SQUARES
                image?.let {
                    drawImage(it, IntOffset.Zero, IntSize(it.width, it.height), IntOffset(tl.x.roundToInt(), tl.y.roundToInt()),
                        IntSize((br.x - tl.x).roundToInt(), (br.y - tl.y).roundToInt()), filterQuality = FilterQuality.Medium)
                }
                drawRect(Color(0x33000000), tl, Size(br.x - tl.x, br.y - tl.y))

                if (showZones) {
                    val c = toScreen(REALM_CENTER.toFloat(), REALM_CENTER.toFloat())
                    listOf(100f to 0.10f, 55f to 0.16f, 20f to 0.24f).forEach { (r, a) ->
                        drawCircle(Color(0xFF7CE36A).copy(alpha = a), r * sq, c)
                        drawCircle(Color(0xFFB8F5A8).copy(alpha = 0.7f), r * sq, c, style = Stroke(1.5f * density))
                    }
                    listOf(Triple(118f, "Zone 1 · Tiles Lv 1-3", 0f), Triple(78f, "Zone 2 · Tiles Lv 2-5", 0f),
                        Triple(38f, "Zone 3 · Tiles Lv 4-6", 0f), Triple(10f, "Zone 4 · Tiles Lv 5-7", 0f)).forEach { (r, t, _) ->
                        label(measurer, t, toScreen(REALM_CENTER + r * 0.72f, REALM_CENTER - r * 0.72f), Color(0xFFE9FFD9), 11)
                    }
                }

                if (showTerritory) {
                    val side = Territory.SIDE_SQUARES * sq
                    banners.forEach { b ->
                        val col = overviewAllianceColor(b.allianceId, myAllianceId, pactAllianceIds)
                        val p = toScreen(b.squareX, b.squareY)
                        drawRect(col.copy(alpha = 0.55f), Offset(p.x - side / 2, p.y - side / 2), Size(side, side))
                    }
                    strongholds.forEach { s ->
                        val col = overviewAllianceColor(s.allianceId, myAllianceId, pactAllianceIds)
                        drawCircle(col.copy(alpha = 0.22f), 8f * sq, toScreen(s.coordX.toFloat(), s.coordY.toFloat()))
                    }
                    landmarks.filter { it.isHeld }.forEach { l ->
                        val col = overviewAllianceColor(l.holderAllianceId, myAllianceId, pactAllianceIds)
                        drawCircle(col.copy(alpha = 0.30f), 5f * sq, toScreen(l.coordX.toFloat(), l.coordY.toFloat()))
                    }
                }

                // realm events and sites
                landmarks.forEach { l ->
                    val p = toScreen(l.coordX.toFloat(), l.coordY.toFloat())
                    val big = l.kind == "CITADEL"
                    if (l.kind == "TURRET") return@forEach
                    diamond(p, if (big) 11f * density else 6.5f * density,
                        if (l.isHeld) overviewAllianceColor(l.holderAllianceId, myAllianceId, pactAllianceIds) else Color(0xFFE8DCC0))
                    if (big || zoom > 1.6f) label(measurer, if (l.isHeld) "${l.name} [${l.holderTag}]" else l.name,
                        Offset(p.x, p.y + 12f * density), Color(0xFFFFE9B0), if (big) 12 else 10)
                }
                bosses.forEach { b ->
                    val p = toScreen(b.posX / SERVER_MAP_SCALE.toFloat(), b.posY / SERVER_MAP_SCALE.toFloat())
                    drawCircle(Color(0xFF1A0A0A), 6.5f * density, p)
                    drawCircle(EmberCrimson, 6.5f * density, p, style = Stroke(2f * density))
                    label(measurer, "☠", Offset(p.x, p.y - 7f * density), Color(0xFFFF8A80), 10)
                }
                dragon?.takeIf { it.isAlive }?.let { d ->
                    val p = toScreen(d.coordX.toFloat(), d.coordY.toFloat())
                    drawCircle(Color(0xFFFF5A1F).copy(alpha = 0.35f), 13f * density, p)
                    label(measurer, "🐉 ${d.name}", Offset(p.x, p.y - 8f * density), Color(0xFFFF9A6A), 11)
                }

                // alliance members and strongholds
                if (showAlliance && myAllianceId.isNotBlank()) {
                    strongholds.filter { it.allianceId == myAllianceId }.forEach { s ->
                        val p = toScreen(s.coordX.toFloat(), s.coordY.toFloat())
                        drawCircle(CrownGold, 7f * density, p); drawCircle(Color.Black, 7f * density, p, style = Stroke(1.5f * density))
                        label(measurer, "[${s.allianceTag}]", Offset(p.x, p.y + 9f * density), CrownGold, 10)
                    }
                    kingdoms.filter { it.allianceId == myAllianceId && it.ownerUid != myUid }.forEach { k ->
                        val p = toScreen(k.coordX.toFloat(), k.coordY.toFloat())
                        drawCircle(Color(0xFF6FB7E0), 4f * density, p); drawCircle(Color.Black, 4f * density, p, style = Stroke(1f * density))
                        if (zoom > 2f) label(measurer, k.lordName, Offset(p.x, p.y + 5f * density), Color(0xFFCFE8FF), 9)
                    }
                }

                // you
                me?.let {
                    val p = toScreen(it.coordX.toFloat(), it.coordY.toFloat())
                    drawCircle(CrownGold.copy(alpha = 0.35f), 13f * density, p)
                    drawCircle(CrownGold, 6.5f * density, p); drawCircle(Color.Black, 6.5f * density, p, style = Stroke(1.5f * density))
                    label(measurer, "You", Offset(p.x, p.y + 9f * density), CrownGold, 12)
                }

                // what the main map is showing
                view?.let { (a, b) ->
                    val pa = toScreen(a.x, a.y); val pb = toScreen(b.x, b.y)
                    drawRect(Color.White, pa, Size(pb.x - pa.x, pb.y - pa.y), style = Stroke(2f * density))
                }

                picked?.let { (at, _) ->
                    val p = toScreen(at.x, at.y)
                    drawCircle(Color.White, 5f * density, p, style = Stroke(2f * density))
                }
            }

            // header
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(realmName.ifBlank { "Realm" }, color = CrownGold, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.background(Color(0xCC0D0B10), RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 6.dp))
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0xCC0D0B10)).border(1.dp, CrownGold, CircleShape)
                    .clickable(onClick = onDismiss).testTag("overview_close"), contentAlignment = Alignment.Center) {
                    Text("✕", color = CrownGold, fontSize = 18.sp)
                }
            }

            // tapped spot: coordinates, what's there, Go
            picked?.let { (at, mark) ->
                Column(Modifier.align(Alignment.Center).padding(24.dp).background(Color(0xEE1A1612), RoundedCornerShape(10.dp))
                    .border(1.dp, CrownGold.copy(alpha = 0.6f), RoundedCornerShape(10.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val x = at.x.roundToInt().coerceIn(0, REALM_SQUARES.toInt()); val y = at.y.roundToInt().coerceIn(0, REALM_SQUARES.toInt())
                    Text("📍 X: $x, Y: $y", color = ParchmentIvory, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    mark?.let {
                        Text(it.name, color = CrownGold, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(it.detail, color = WeatheredAsh, fontSize = 13.sp)
                    }
                    Text("Go", color = Color(0xFF14110F), fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(18.dp)).background(CrownGold)
                            .clickable { onGo(x.toLong(), y.toLong()); onDismiss() }.padding(horizontal = 36.dp, vertical = 8.dp).testTag("overview_go"))
                }
            }

            // layer toggles
            Column(Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(12.dp)
                .background(Color(0xDD1A1612), RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OverviewToggle("Alliance Territory", showTerritory, "overview_territory") { showTerritory = it }
                OverviewToggle("Show Resource Zones", showZones, "overview_zones") { showZones = it }
                OverviewToggle("Alliance Mark", showAlliance, "overview_alliance") { showAlliance = it }
            }
            // legend
            Column(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(12.dp)
                .background(Color(0xDD1A1612), RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LegendRow(CrownGold, "You / your stronghold")
                LegendRow(Color(0xFF6FB7E0), "Alliance members")
                LegendRow(EmberCrimson, "Rally bosses ☠")
                LegendRow(Color(0xFFE8DCC0), "Landmarks ◆")
            }
        }
    }
}

@Composable
private fun OverviewToggle(label: String, on: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onChange(!on) }.testTag(tag)) {
        Box(Modifier.size(24.dp).border(BorderStroke(1.5.dp, CrownGold.copy(alpha = 0.7f)), RoundedCornerShape(4.dp))
            .background(Color(0x55000000), RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) {
            if (on) Text("✓", color = Color(0xFF7CE36A), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(8.dp))
        Text(label, color = ParchmentIvory, fontSize = 14.sp)
    }
}

@Composable
private fun LegendRow(c: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(c))
        Spacer(Modifier.width(6.dp))
        Text(label, color = ParchmentIvory, fontSize = 11.sp)
    }
}

private fun DrawScope.diamond(c: Offset, r: Float, col: Color) {
    val p = Path().apply { moveTo(c.x, c.y - r); lineTo(c.x + r, c.y); lineTo(c.x, c.y + r); lineTo(c.x - r, c.y); close() }
    drawPath(p, col); drawPath(p, Color.Black, style = Stroke(1.5f * density))
}

private fun DrawScope.label(m: androidx.compose.ui.text.TextMeasurer, text: String, at: Offset, col: Color, sizeSp: Int) {
    val r = m.measure(text, TextStyle(color = col, fontSize = sizeSp.sp, fontWeight = FontWeight.Bold,
        shadow = androidx.compose.ui.graphics.Shadow(Color.Black, Offset(1f, 1f), 3f)))
    drawText(r, topLeft = Offset(at.x - r.size.width / 2f, at.y))
}
