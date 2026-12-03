package com.example.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.formatCountdown
import kotlin.math.roundToInt

private val RingGold = Color(0xFFE8C474)

/** A scout rider on their way; the server scouts the castle when they arrive. */
data class ScoutRun(val targetId: String, val name: String, val fromX: Long, val fromY: Long, val toX: Long, val toY: Long, val startMs: Long, val endMs: Long)

/** Fire and smoke over a castle where a battle was just fought. */
data class BattleFlash(val x: Long, val y: Long, val untilMs: Long)

/** One action on the ring around a tapped castle. */
data class RingAction(val icon: String, val label: String, val tag: String, val onClick: () -> Unit)

/**
 * The ring that opens around a tapped castle or site: up to four round actions around it
 * (top-left, top-right, left, right), and the name and coordinates underneath.
 */
@Composable
fun CastleRing(center: Offset, title: String, coords: String, actions: List<RingAction>, onDismiss: () -> Unit) {
    val ring: Dp = 230.dp
    val ringPx = with(androidx.compose.ui.platform.LocalDensity.current) { ring.toPx() }
    Box(Modifier.fillMaxSize().clickable(interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onDismiss)) {
        Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((center.x - ringPx / 2).roundToInt(), (center.y - ringPx / 2).roundToInt()) }.size(ring)) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(Brush.radialGradient(listOf(Color(0x33FFFFFF), Color(0x22000000), Color(0x00000000))), radius = size.minDimension / 2f)
                drawCircle(Color(0x66000000), radius = size.minDimension * 0.36f, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 18f))
            }
            val spots = listOf(Alignment.TopStart, Alignment.TopEnd, Alignment.CenterStart, Alignment.CenterEnd)
            val offs = listOf(Offset(18f, 0f), Offset(-18f, 0f), Offset(-26f, 26f), Offset(26f, 26f))
            actions.take(4).forEachIndexed { i, a ->
                RingButton(a, Modifier.align(spots[i]).offset(offs[i].x.dp, offs[i].y.dp))
            }
        }
        // name + coordinates strip below the castle
        Column(
            Modifier.offset { androidx.compose.ui.unit.IntOffset(0, (center.y + ringPx * 0.42f).roundToInt()) }.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                Modifier.background(Brush.horizontalGradient(listOf(Color(0x00000000), Color(0xCC000000), Color(0xCC000000), Color(0x00000000))))
                    .padding(horizontal = 46.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(title, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(coords, color = RingGold, fontSize = 20.sp, fontFamily = FontFamily.Serif)
            }
        }
    }
}

@Composable
private fun RingButton(a: RingAction, modifier: Modifier) {
    Column(modifier.clickable(onClick = a.onClick).testTag(a.tag), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(62.dp).clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFF4A3F33), Color(0xFF15100C))))
                .border(BorderStroke(2.dp, Brush.linearGradient(listOf(Color(0xFFFFE6A0), RingGold, Color(0xFF7A5A20)))), CircleShape),
            contentAlignment = Alignment.Center
        ) { Text(a.icon, fontSize = 30.sp) }
        Text(a.label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            modifier = Modifier.offset(y = (-6).dp).background(Color(0xCC15100C), RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 1.dp))
    }
}

/** The little rider walking along a march line. */
@Composable
fun MarchRider(pos: Offset, scout: Boolean, faceLeft: Boolean = false) {
    val sizeDp = if (scout) 38.dp else 46.dp
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { sizeDp.toPx() }
    val gait = rememberInfiniteTransition(label = "gait")
    // armies: the 8-frame knight gallop (90 ms a frame); scouts: the archer bobbing along
    val frame by gait.animateFloat(0f, GallopFrames.size.toFloat(),
        infiniteRepeatable(tween(GallopFrames.size * 90, easing = LinearEasing)), label = "frame")
    val dy by gait.animateFloat(0f, -5f, infiniteRepeatable(tween(220, easing = LinearEasing), RepeatMode.Reverse), label = "dy")
    Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((pos.x - px / 2).roundToInt(), (pos.y - px).roundToInt()) }.size(sizeDp)) {
        Canvas(Modifier.fillMaxSize()) {   // shadow and dust under the hooves
            drawOval(Color(0x55000000), topLeft = Offset(size.width * 0.18f, size.height * 0.86f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.64f, size.height * 0.12f))
        }
        Image(
            painterResource(if (scout) R.drawable.troop_archers_1 else GallopFrames[frame.toInt().coerceIn(0, GallopFrames.size - 1)]),
            null, contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                if (scout) translationY = dy * density
                scaleX = if (faceLeft) -1f else 1f
            }
        )
    }
}

/** The knight gallop, frame by frame (cut from the sprite sheet). */
private val GallopFrames = listOf(
    R.drawable.march_cav_0, R.drawable.march_cav_1, R.drawable.march_cav_2, R.drawable.march_cav_3,
    R.drawable.march_cav_4, R.drawable.march_cav_5, R.drawable.march_cav_6, R.drawable.march_cav_7
)

/** Fire, smoke and clashing swords over a castle for a few seconds after a battle. */
@Composable
fun BattleFire(pos: Offset) {
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { 90.dp.toPx() }
    val t = rememberInfiniteTransition(label = "fire")
    val flick by t.animateFloat(0.85f, 1.15f, infiniteRepeatable(tween(180), RepeatMode.Reverse), label = "flick")
    val rise by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "rise")
    Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((pos.x - px / 2).roundToInt(), (pos.y - px * 0.8f).roundToInt()) }.size(90.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height * 0.62f)
            // smoke
            for (i in 0..2) {
                val p = (rise + i / 3f) % 1f
                drawCircle(Color(0xFF3A3530).copy(alpha = 0.55f * (1 - p)), radius = size.width * (0.16f + 0.18f * p),
                    center = Offset(c.x + (i - 1) * 6f, c.y - size.height * 0.55f * p))
            }
            // fire
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF3B0), Color(0xFFFFA62B), Color(0x00FF5A1F)), center = c, radius = size.width * 0.38f * flick),
                radius = size.width * 0.38f * flick, center = c)
            drawCircle(Color(0xFFFFE08A).copy(alpha = 0.9f), radius = size.width * 0.09f * flick, center = c)
        }
        Text("⚔", fontSize = 24.sp, color = Color.White, modifier = Modifier.align(Alignment.TopCenter))
    }
}

/** The timer pill for one army on the move: where to, time left, progress, and Speed up. */
@Composable
fun MarchPill(title: String, leftMs: Long, progress: Float, scout: Boolean, onSpeedup: (() -> Unit)?, tag: String) {
    Row(
        Modifier.width(276.dp).height(46.dp).clip(RoundedCornerShape(topEnd = 6.dp, bottomEnd = 6.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xE61A120B), Color(0xCC3A1E14)))).testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.padding(start = 4.dp).size(36.dp).clip(CircleShape).background(Color(0xFF2A2420)).border(BorderStroke(1.dp, RingGold), CircleShape),
            contentAlignment = Alignment.Center) { Text(if (scout) "🔭" else "⚔", fontSize = 18.sp) }
        Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(if (leftMs > 0) formatCountdown(leftMs) else "Arriving", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.padding(top = 3.dp).fillMaxWidth().height(5.dp).background(Color(0xFF15100C))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(Color(0xFFFF8A2B)))
            }
        }
        if (onSpeedup != null) {
            Box(
                Modifier.fillMaxHeight().width(88.dp).background(Brush.verticalGradient(listOf(Color(0xFF2E8BC0), Color(0xFF1C5E8A))))
                    .clickable(onClick = onSpeedup).testTag("${tag}_speedup"),
                contentAlignment = Alignment.Center
            ) { Text("Speed up", color = Color.White, fontSize = 15.sp) }
        } else Spacer(Modifier.width(8.dp))
    }
}

/** Speed up / recall a marching army. */
@Composable
fun MarchSpeedupDialog(leftMs: Long, progress: Float, empire: com.example.data.PlayerEmpire, onPace: (faster: Boolean) -> Unit, onRecall: () -> Unit, onDismiss: () -> Unit,
                       onInstantReturn: (() -> Unit)? = null) {
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color(0xFF1E2126)).border(BorderStroke(1.dp, Color(0xFF4A4A50)), RoundedCornerShape(6.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("March: ${if (leftMs > 0) formatCountdown(leftMs) else "arriving"}", color = Color.White, fontSize = 18.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally))
            Box(Modifier.fillMaxWidth().height(8.dp).background(Color(0xFF0E1014))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(Color(0xFF3B9AD8)))
            }
            PaceRow("🐎", "Faster Pace", "Cut the march time left by 50%.", empire, faster = true) { onPace(true) }
            PaceRow("🐴", "Fast Pace", "Cut the march time left by 25%.", empire, faster = false) { onPace(false) }
            onInstantReturn?.let { go ->   // VIP 2 (part 74)
                Text("⚡ Return now with ${(progress.coerceIn(0f, 1f) * 100).toInt()}% of the load • VIP 2, once a day", color = RingGold, fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth().background(Color(0xFF15181C), RoundedCornerShape(4.dp)).clickable(onClick = go).padding(12.dp).testTag("march_instant_return"))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Recall army", color = Color(0xFFFF8A80), fontSize = 15.sp, modifier = Modifier.clickable(onClick = onRecall).padding(8.dp).testTag("march_recall"))
                Text("Close", color = RingGold, fontSize = 15.sp, modifier = Modifier.clickable(onClick = onDismiss).padding(8.dp))
            }
        }
    }
}

@Composable
private fun PaceRow(icon: String, title: String, text: String, empire: com.example.data.PlayerEmpire, faster: Boolean, onUse: () -> Unit) {
    // part 119: a Pace item, else 60m speed-ups, else Gems
    val pay = com.example.data.MarchPace.pay(empire, faster)
    val can = pay != null
    val cost = if (faster) 2 else 1
    Row(Modifier.fillMaxWidth().background(Color(0xFF15181C), RoundedCornerShape(4.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(54.dp).background(Brush.radialGradient(listOf(Color(0xFFE08A2B), Color(0xFF7A2A10))), RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center) { Text(icon, fontSize = 28.sp) }
            Text(com.example.data.MarchPace.owned(empire, faster), color = RingGold, fontSize = 13.sp)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = RingGold, fontSize = 17.sp)
            Text(text, color = Color(0xFFD0D0D0), fontSize = 13.sp)
        }
        Box(
            Modifier.clip(RoundedCornerShape(4.dp)).background(if (can) Brush.verticalGradient(listOf(Color(0xFF4A6FB5), Color(0xFF2B4478))) else Brush.verticalGradient(listOf(Color(0xFF3A3530), Color(0xFF26221E))))
                .clickable(enabled = can, onClick = onUse).padding(horizontal = 22.dp, vertical = 10.dp).testTag("pace_$cost"),
            contentAlignment = Alignment.Center
        ) { Text(pay?.label ?: "💎 ${if (faster) com.example.data.MarchPace.FASTER_GEMS else com.example.data.MarchPace.FAST_GEMS}",
                color = if (can) Color.White else Color(0xFF8A8A8A), fontSize = 15.sp) }
    }
}

/** The "My troops attacked …" notice that slides in on the left. */
@Composable
fun BattleNotice(text: String, modifier: Modifier) {
    Row(modifier.background(Brush.horizontalGradient(listOf(Color(0xE6151313), Color(0x99151313), Color(0x00151313)))).padding(end = 40.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).background(Color(0xFF2A2C30)), contentAlignment = Alignment.Center) { Text("⚔", fontSize = 24.sp, color = Color.White) }
        Spacer(Modifier.width(8.dp))
        Text(text, color = Color(0xFFF2C14E), fontSize = 14.sp, maxLines = 2, modifier = Modifier.width(220.dp))
    }
}
