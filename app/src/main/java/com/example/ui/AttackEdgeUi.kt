package com.example.ui

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Gentle by design: one slow breath every [AttackEdge.PERIOD_MS], soft edges only, never a full-screen flash. */
object AttackEdge {
    /** 2.4 s a cycle (~0.4 per second), far under the 3-flashes-a-second seizure guideline. */
    const val PERIOD_MS = 2_400
    const val LOW = 0.18f
    const val HIGH = 0.55f
    /** After this long it settles into a steady glow so it isn't a constant pulse. */
    const val PULSE_FOR_MS = 12_000L

    /** Hostile marches that haven't landed yet. */
    fun active(list: List<com.example.data.IncomingMarch>, nowMs: Long) = list.any { !it.friendly && it.arrivesAtMs > nowMs }
}

/**
 * A red glow around the screen edges while an enemy march is on its way to you (part 121).
 * Doesn't take touches. Holds still when the phone's "Remove animations" is on.
 */
@Composable
fun AttackEdgeGlow(active: Boolean, modifier: Modifier = Modifier) {
    if (!active) return
    val ctx = LocalContext.current
    val noMotion = remember {
        runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
    var pulsing by remember { mutableStateOf(!noMotion) }
    LaunchedEffect(Unit) { delay(AttackEdge.PULSE_FOR_MS); pulsing = false }
    val t = rememberInfiniteTransition(label = "attack-edge")
    val breath by t.animateFloat(AttackEdge.LOW, AttackEdge.HIGH,
        infiniteRepeatable(tween(AttackEdge.PERIOD_MS / 2, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breath")
    val a = if (pulsing) breath else (AttackEdge.LOW + AttackEdge.HIGH) / 2 * 0.8f
    val red = Color(0xFFD32020)
    Canvas(modifier.fillMaxSize().testTag("attack_edge")) {
        val band = minOf(size.width, size.height) * 0.09f + 6.dp.toPx()
        val c = red.copy(alpha = a)
        // four soft bands fading inward; nothing in the middle of the screen
        drawRect(Brush.verticalGradient(listOf(c, Color.Transparent), startY = 0f, endY = band), Offset.Zero, Size(size.width, band))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, c), startY = size.height - band, endY = size.height),
            Offset(0f, size.height - band), Size(size.width, band))
        drawRect(Brush.horizontalGradient(listOf(c, Color.Transparent), startX = 0f, endX = band), Offset.Zero, Size(band, size.height))
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, c), startX = size.width - band, endX = size.width),
            Offset(size.width - band, 0f), Size(band, size.height))
    }
}
