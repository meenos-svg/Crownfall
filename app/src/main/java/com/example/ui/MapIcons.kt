package com.example.ui

import androidx.compose.ui.unit.dp

import kotlin.math.roundToInt

import androidx.compose.ui.unit.IntSize

import androidx.compose.ui.unit.IntOffset

import androidx.compose.ui.graphics.FilterQuality

import androidx.compose.ui.graphics.ImageBitmap

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.data.ResourceType

/*
 * Hand-drawn map markers for the realm map. Every shape is built from simple
 * paths so it stays crisp at any zoom level. `s` is the marker's half-width in pixels.
 */

private val StoneDark = Color(0xFF2A2830)
private val StoneMid = Color(0xFF4A4652)
private val StoneLight = Color(0xFF6E6878)
private val Outline = Color(0xFF0B0B0F)
private val GateDark = Color(0xFF120E0A)

private fun Path.rect(l: Float, t: Float, r: Float, b: Float) {
    moveTo(l, t); lineTo(r, t); lineTo(r, b); lineTo(l, b); close()
}

private fun DrawScope.groundShadow(c: Offset, s: Float) {
    drawOval(
        color = Color.Black.copy(alpha = 0.45f),
        topLeft = Offset(c.x - s * 1.25f, c.y + s * 0.35f),
        size = Size(s * 2.5f, s * 0.55f)
    )
}

/** A walled keep: two towers, a central hall with a banner, and a gate. */
fun DrawScope.drawCastle(
    c: Offset,
    s: Float,
    wallColor: Color,
    bannerColor: Color,
    shielded: Boolean
) {
    groundShadow(c, s)
    if (shielded) {
        drawCircle(Color(0xFF2E9E6B).copy(alpha = 0.18f), radius = s * 1.65f, center = c)
        drawCircle(Color(0xFF52D69A).copy(alpha = 0.55f), radius = s * 1.65f, center = c, style = Stroke(s * 0.09f))
    }

    val x = c.x
    val y = c.y
    val body = Path().apply {
        // curtain wall
        rect(x - 0.75f * s, y - 0.30f * s, x + 0.75f * s, y + 0.55f * s)
        // side towers
        rect(x - 1.05f * s, y - 0.90f * s, x - 0.55f * s, y + 0.55f * s)
        rect(x + 0.55f * s, y - 0.90f * s, x + 1.05f * s, y + 0.55f * s)
        // central hall
        rect(x - 0.32f * s, y - 0.75f * s, x + 0.32f * s, y - 0.25f * s)
        // battlements on the towers and the wall
        val m = 0.15f * s
        for (tx in floatArrayOf(-1.05f, -0.875f, -0.70f, 0.55f, 0.725f, 0.90f)) {
            rect(x + tx * s, y - 0.90f * s - m, x + (tx + 0.15f) * s, y - 0.90f * s)
        }
        var wx = -0.50f
        while (wx < 0.50f) {
            rect(x + wx * s, y - 0.30f * s - m, x + (wx + 0.13f) * s, y - 0.30f * s)
            wx += 0.26f
        }
    }
    drawPath(body, wallColor)
    drawPath(body, Outline, style = Stroke(width = (s * 0.08f).coerceAtLeast(1.2f)))

    // tower shading for depth
    drawRect(Color.Black.copy(alpha = 0.22f), Offset(x + 0.80f * s, y - 0.90f * s), Size(0.25f * s, 1.45f * s))
    drawRect(Color.Black.copy(alpha = 0.22f), Offset(x - 0.80f * s, y - 0.90f * s), Size(0.25f * s, 1.45f * s))

    // arched gate
    drawRect(GateDark, Offset(x - 0.18f * s, y + 0.12f * s), Size(0.36f * s, 0.43f * s))
    drawCircle(GateDark, radius = 0.18f * s, center = Offset(x, y + 0.12f * s))

    // tower windows
    drawRect(GateDark, Offset(x - 0.86f * s, y - 0.55f * s), Size(0.12f * s, 0.22f * s))
    drawRect(GateDark, Offset(x + 0.74f * s, y - 0.55f * s), Size(0.12f * s, 0.22f * s))

    // banner
    drawLine(Outline, Offset(x, y - 0.75f * s), Offset(x, y - 1.35f * s), strokeWidth = (s * 0.07f).coerceAtLeast(1.2f))
    val flag = Path().apply {
        moveTo(x, y - 1.35f * s)
        lineTo(x + 0.55f * s, y - 1.20f * s)
        lineTo(x, y - 1.05f * s)
        close()
    }
    drawPath(flag, bannerColor)
}

/** A dark watchtower with burning windows: an NPC Shadow Bastion. */
fun DrawScope.drawBastion(c: Offset, s: Float) {
    groundShadow(c, s * 0.85f)
    drawCircle(Color(0xFFE03A4A).copy(alpha = 0.16f), radius = s * 1.5f, center = c)

    val x = c.x
    val y = c.y
    val tower = Path().apply {
        moveTo(x - 0.45f * s, y + 0.55f * s)
        lineTo(x - 0.38f * s, y - 0.85f * s)
        lineTo(x - 0.60f * s, y - 0.95f * s)
        lineTo(x - 0.60f * s, y - 1.25f * s)
        lineTo(x + 0.60f * s, y - 1.25f * s)
        lineTo(x + 0.60f * s, y - 0.95f * s)
        lineTo(x + 0.38f * s, y - 0.85f * s)
        lineTo(x + 0.45f * s, y + 0.55f * s)
        close()
        val m = 0.17f * s
        rect(x - 0.60f * s, y - 1.25f * s - m, x - 0.42f * s, y - 1.25f * s)
        rect(x - 0.09f * s, y - 1.25f * s - m, x + 0.09f * s, y - 1.25f * s)
        rect(x + 0.42f * s, y - 1.25f * s - m, x + 0.60f * s, y - 1.25f * s)
    }
    drawPath(tower, StoneDark)
    drawRect(StoneMid, Offset(x - 0.38f * s, y - 0.85f * s), Size(0.30f * s, 1.38f * s))
    drawPath(tower, Outline, style = Stroke(width = (s * 0.08f).coerceAtLeast(1.2f)))

    val ember = Color(0xFFFF6A3D)
    drawRect(ember, Offset(x - 0.10f * s, y - 0.70f * s), Size(0.20f * s, 0.28f * s))
    drawRect(ember, Offset(x - 0.10f * s, y - 0.15f * s), Size(0.20f * s, 0.28f * s))
    drawCircle(ember.copy(alpha = 0.35f), radius = 0.3f * s, center = Offset(x, y - 0.56f * s))

    // tattered crimson banner
    drawLine(Outline, Offset(x + 0.45f * s, y - 1.42f * s), Offset(x + 0.45f * s, y - 2.0f * s), strokeWidth = (s * 0.07f).coerceAtLeast(1.2f))
    val flag = Path().apply {
        moveTo(x + 0.45f * s, y - 2.0f * s)
        lineTo(x + 1.0f * s, y - 1.88f * s)
        lineTo(x + 0.80f * s, y - 1.78f * s)
        lineTo(x + 1.0f * s, y - 1.66f * s)
        lineTo(x + 0.45f * s, y - 1.62f * s)
        close()
    }
    drawPath(flag, Color(0xFFB82534))
}

/**
 * An alliance stronghold: a star-shaped fortress with a great keep and the
 * alliance's banner. A red ring pulses while it is under siege, and a golden
 * beacon burns above it while it calls for aid. `walls` is 0..1 durability.
 */
fun DrawScope.drawStronghold(
    c: Offset,
    s: Float,
    wallColor: Color,
    bannerColor: Color,
    walls: Float,
    underSiege: Boolean,
    callForAid: Boolean,
    pulse: Float,
    body: Boolean = true
) {
    if (body) groundShadow(c, s * 1.2f)
    val x = c.x
    val y = c.y
    if (underSiege) {
        val r = s * (1.7f + 0.35f * pulse)
        drawCircle(Color(0xFFE03A4A).copy(alpha = 0.22f * (1f - pulse)), radius = r, center = c)
        drawCircle(Color(0xFFE03A4A).copy(alpha = 0.8f * (1f - pulse)), radius = r, center = c, style = Stroke(s * 0.08f))
    }

    if (body) {
        // star bastions: an eight-point wall around the keep
        val star = Path()
        for (i in 0 until 16) {
            val a = Math.PI * 2 * i / 16 - Math.PI / 2
            val rr = if (i % 2 == 0) 1.25f * s else 0.92f * s
            val px = x + (Math.cos(a) * rr).toFloat()
            val py = y + (Math.sin(a) * rr * 0.62f).toFloat() + 0.12f * s
            if (i == 0) star.moveTo(px, py) else star.lineTo(px, py)
        }
        star.close()
        drawPath(star, StoneMid)
        drawPath(star, Color.Black.copy(alpha = 0.25f))
        drawPath(star, Outline, style = Stroke(width = (s * 0.07f).coerceAtLeast(1.2f)))

        // great keep
        val keep = Path().apply {
            rect(x - 0.42f * s, y - 0.95f * s, x + 0.42f * s, y + 0.30f * s)
            rect(x - 0.62f * s, y - 0.55f * s, x - 0.36f * s, y + 0.30f * s)
            rect(x + 0.36f * s, y - 0.55f * s, x + 0.62f * s, y + 0.30f * s)
            val m = 0.14f * s
            var bx = -0.42f
            while (bx < 0.40f) {
                rect(x + bx * s, y - 0.95f * s - m, x + (bx + 0.14f) * s, y - 0.95f * s)
                bx += 0.28f
            }
        }
        drawPath(keep, wallColor)
        drawRect(Color.Black.copy(alpha = 0.22f), Offset(x + 0.18f * s, y - 0.95f * s), Size(0.24f * s, 1.25f * s))
        drawPath(keep, Outline, style = Stroke(width = (s * 0.08f).coerceAtLeast(1.2f)))
        drawRect(GateDark, Offset(x - 0.14f * s, y - 0.05f * s), Size(0.28f * s, 0.35f * s))
        drawCircle(GateDark, radius = 0.14f * s, center = Offset(x, y - 0.05f * s))

        // tall banner
        drawLine(Outline, Offset(x, y - 1.05f * s), Offset(x, y - 1.85f * s), strokeWidth = (s * 0.07f).coerceAtLeast(1.2f))
        val flag = Path().apply {
            moveTo(x, y - 1.85f * s)
            lineTo(x + 0.70f * s, y - 1.70f * s)
            lineTo(x + 0.50f * s, y - 1.58f * s)
            lineTo(x + 0.70f * s, y - 1.45f * s)
            lineTo(x, y - 1.40f * s)
            close()
        }
        drawPath(flag, bannerColor)
        drawPath(flag, Outline, style = Stroke(width = (s * 0.05f).coerceAtLeast(1f)))
    }

    if (callForAid) {
        val b = Offset(x - 0.55f * s, y - 1.75f * s)
        drawCircle(Color(0xFFFFC94A).copy(alpha = 0.25f + 0.25f * pulse), radius = s * (0.45f + 0.15f * pulse), center = b)
        drawCircle(Color(0xFFFFE08A), radius = s * 0.16f, center = b)
    }

    // wall strength bar
    val barW = 1.9f * s
    val barTop = y + 0.95f * s
    drawRoundRect(Color.Black.copy(alpha = 0.6f), Offset(x - barW / 2, barTop), Size(barW, 0.16f * s), CornerRadius(0.08f * s))
    drawRoundRect(
        if (walls > 0.5f) Color(0xFF52D69A) else if (walls > 0.25f) Color(0xFFFFC94A) else Color(0xFFE03A4A),
        Offset(x - barW / 2, barTop),
        Size(barW * walls.coerceIn(0f, 1f), 0.16f * s),
        CornerRadius(0.08f * s)
    )
}

/** A visitor camp: two canvas tents and a campfire. Faded while it is still travelling. */
fun DrawScope.drawCamp(c: Offset, s: Float, canvas: Color, flag: Color, arriving: Boolean, pulse: Float) {
    val alpha = if (arriving) 0.45f else 1f
    groundShadow(c, s * 0.9f)
    if (arriving) {
        drawCircle(Color(0xFF9B7BFF).copy(alpha = 0.35f * (1f - pulse)), radius = s * (1.2f + pulse), center = c,
            style = Stroke(s * 0.1f))
    }
    val x = c.x
    val y = c.y
    fun tent(cx: Float, w: Float, h: Float, color: Color) {
        val p = Path().apply {
            moveTo(cx, y - h)
            lineTo(cx + w, y + 0.45f * s)
            lineTo(cx - w, y + 0.45f * s)
            close()
        }
        drawPath(p, color.copy(alpha = alpha))
        drawPath(p, Outline.copy(alpha = alpha), style = Stroke((s * 0.07f).coerceAtLeast(1.1f)))
        val door = Path().apply {
            moveTo(cx, y - h * 0.15f)
            lineTo(cx + w * 0.3f, y + 0.45f * s)
            lineTo(cx - w * 0.3f, y + 0.45f * s)
            close()
        }
        drawPath(door, GateDark.copy(alpha = alpha))
    }
    tent(x + 0.42f * s, 0.55f * s, 0.55f * s, canvas.copy(red = canvas.red * 0.85f, green = canvas.green * 0.85f, blue = canvas.blue * 0.85f))
    tent(x - 0.25f * s, 0.75f * s, 0.95f * s, canvas)
    drawLine(Outline.copy(alpha = alpha), Offset(x - 0.25f * s, y - 0.95f * s), Offset(x - 0.25f * s, y - 1.5f * s),
        strokeWidth = (s * 0.06f).coerceAtLeast(1.1f))
    val f = Path().apply {
        moveTo(x - 0.25f * s, y - 1.5f * s)
        lineTo(x + 0.25f * s, y - 1.38f * s)
        lineTo(x - 0.25f * s, y - 1.26f * s)
        close()
    }
    drawPath(f, flag.copy(alpha = alpha))
    if (!arriving) {
        drawCircle(Color(0xFFFF8A3D).copy(alpha = 0.3f + 0.2f * pulse), radius = s * 0.28f, center = Offset(x + 0.95f * s, y + 0.35f * s))
        drawCircle(Color(0xFFFFC94A), radius = s * 0.1f, center = Offset(x + 0.95f * s, y + 0.35f * s))
    }
}

/**
 * A landmark (control point): a stone plinth with a picture of what it is, and a banner
 * in the holder's colour (none while it is still held by its guardians).
 */
fun DrawScope.drawLandmark(c: Offset, s: Float, kind: String, holder: Color?, id: String = "") {
    groundShadow(c, s * 1.05f)
    val x = c.x
    val y = c.y
    // plinth
    val plinth = Path().apply {
        moveTo(x - 1.0f * s, y + 0.55f * s)
        lineTo(x - 0.8f * s, y - 0.35f * s)
        lineTo(x + 0.8f * s, y - 0.35f * s)
        lineTo(x + 1.0f * s, y + 0.55f * s)
        close()
    }
    drawPath(plinth, StoneMid)
    drawRect(Color.Black.copy(alpha = 0.22f), Offset(x + 0.3f * s, y - 0.35f * s), Size(0.6f * s, 0.9f * s))
    drawPath(plinth, Outline, style = Stroke(width = (s * 0.07f).coerceAtLeast(1.1f)))

    when (kind) {
        "MINE" -> {
            drawCircle(GateDark, radius = 0.42f * s, center = Offset(x, y + 0.05f * s))
            drawRect(GateDark, Offset(x - 0.42f * s, y + 0.05f * s), Size(0.84f * s, 0.5f * s))
            drawRect(Color(0xFF6B4A2B), Offset(x - 0.5f * s, y - 0.4f * s), Size(0.12f * s, 0.95f * s))
            drawRect(Color(0xFF6B4A2B), Offset(x + 0.38f * s, y - 0.4f * s), Size(0.12f * s, 0.95f * s))
            drawRect(Color(0xFF6B4A2B), Offset(x - 0.55f * s, y - 0.45f * s), Size(1.1f * s, 0.12f * s))
            drawCircle(Color(0xFFFFC94A), radius = 0.1f * s, center = Offset(x - 0.12f * s, y + 0.38f * s))
            drawCircle(Color(0xFFFFC94A), radius = 0.08f * s, center = Offset(x + 0.12f * s, y + 0.42f * s))
        }
        "QUARRY" -> {
            drawRect(StoneLight, Offset(x - 0.65f * s, y - 0.05f * s), Size(0.6f * s, 0.5f * s))
            drawRect(StoneLight, Offset(x + 0.05f * s, y + 0.05f * s), Size(0.55f * s, 0.4f * s))
            drawRect(StoneLight, Offset(x - 0.35f * s, y - 0.55f * s), Size(0.55f * s, 0.45f * s))
            drawRect(Outline, Offset(x - 0.35f * s, y - 0.55f * s), Size(0.55f * s, 0.45f * s), style = Stroke(s * 0.05f))
            drawRect(Outline, Offset(x - 0.65f * s, y - 0.05f * s), Size(0.6f * s, 0.5f * s), style = Stroke(s * 0.05f))
        }
        "LUMBER" -> {
            val log = Color(0xFF8A5A33)
            for (i in 0..2) {
                val ly = y + 0.3f * s - i * 0.28f * s
                val lx = x - 0.6f * s + i * 0.15f * s
                drawRoundRect(log, Offset(lx, ly - 0.12f * s), Size(1.2f * s - i * 0.3f * s, 0.24f * s), CornerRadius(0.12f * s))
                drawCircle(Color(0xFFD8B07A), radius = 0.1f * s, center = Offset(lx + 0.06f * s, ly))
            }
        }
        "FARM" -> {
            drawRect(Color(0xFFC9A23A), Offset(x - 0.7f * s, y - 0.25f * s), Size(1.4f * s, 0.7f * s))
            for (i in 0..5) {
                val sx = x - 0.6f * s + i * 0.24f * s
                drawLine(Color(0xFF8A6A1F), Offset(sx, y + 0.42f * s), Offset(sx, y - 0.22f * s), strokeWidth = s * 0.05f)
            }
        }
        "CITADEL" -> { // the Sovereign Citadel: a gold-roofed keep on black soil
            drawCircle(Color(0xFF1A1410), radius = 1.1f * s, center = Offset(x, y + 0.1f * s))
            drawRect(StoneLight, Offset(x - 0.55f * s, y - 0.7f * s), Size(1.1f * s, 1.1f * s))
            drawRect(Outline, Offset(x - 0.55f * s, y - 0.7f * s), Size(1.1f * s, 1.1f * s), style = Stroke(s * 0.06f))
            val roof = Path().apply { moveTo(x - 0.7f * s, y - 0.7f * s); lineTo(x, y - 1.35f * s); lineTo(x + 0.7f * s, y - 0.7f * s); close() }
            drawPath(roof, Color(0xFFE2B44A)); drawPath(roof, Outline, style = Stroke(s * 0.06f))
            drawRect(GateDark, Offset(x - 0.18f * s, y - 0.05f * s), Size(0.36f * s, 0.45f * s))
        }
        "TURRET" -> { // an Elemental Turret: a slim tower with a coloured crystal
            val glow = when {
                id.endsWith(":fire") -> Color(0xFFFF6A3D)
                id.endsWith(":frost") -> Color(0xFF7FD6FF)
                id.endsWith(":storm") -> Color(0xFFB79CFF)
                else -> Color(0xFF3A3A44)
            }
            drawRect(StoneMid, Offset(x - 0.25f * s, y - 0.9f * s), Size(0.5f * s, 1.3f * s))
            drawRect(Outline, Offset(x - 0.25f * s, y - 0.9f * s), Size(0.5f * s, 1.3f * s), style = Stroke(s * 0.06f))
            drawCircle(glow.copy(alpha = 0.35f), radius = 0.45f * s, center = Offset(x, y - 1.1f * s))
            drawCircle(glow, radius = 0.2f * s, center = Offset(x, y - 1.1f * s))
        }
        else -> { // SHRINE: a glowing obelisk
            drawCircle(Color(0xFF9B7BFF).copy(alpha = 0.3f), radius = 0.6f * s, center = Offset(x, y - 0.4f * s))
            val ob = Path().apply {
                moveTo(x, y - 1.2f * s)
                lineTo(x + 0.22f * s, y - 0.95f * s)
                lineTo(x + 0.28f * s, y + 0.4f * s)
                lineTo(x - 0.28f * s, y + 0.4f * s)
                lineTo(x - 0.22f * s, y - 0.95f * s)
                close()
            }
            drawPath(ob, StoneLight)
            drawPath(ob, Outline, style = Stroke(s * 0.06f))
            drawCircle(Color(0xFFCDB8FF), radius = 0.1f * s, center = Offset(x, y - 0.55f * s))
        }
    }

    if (holder != null) {
        drawLine(Outline, Offset(x + 0.8f * s, y - 0.35f * s), Offset(x + 0.8f * s, y - 1.25f * s),
            strokeWidth = (s * 0.06f).coerceAtLeast(1.1f))
        val flag = Path().apply {
            moveTo(x + 0.8f * s, y - 1.25f * s)
            lineTo(x + 1.35f * s, y - 1.1f * s)
            lineTo(x + 0.8f * s, y - 0.95f * s)
            close()
        }
        drawPath(flag, holder)
    }
}

/**
 * Draws a painted map sprite with its base at [c]: [width] wide, and [anchorY] of the way down the
 * picture sits on the point (the rocky base reaches a little below it).
 */
fun DrawScope.drawMapSprite(image: ImageBitmap, c: Offset, width: Float, anchorY: Float = 0.72f, alpha: Float = 1f): Rect {
    val h = width * image.height / image.width
    val left = c.x - width / 2f
    val top = c.y - h * anchorY
    drawImage(
        image = image,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(image.width, image.height),
        dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
        dstSize = IntSize(width.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)),
        alpha = alpha,
        filterQuality = FilterQuality.Medium
    )
    return Rect(left, top, left + width, top + h)
}

/** A small coloured pennant on a pole, planted at [base] (used to show whose castle a sprite is). */
fun DrawScope.drawPennant(base: Offset, s: Float, color: Color) {
    val top = Offset(base.x, base.y - s * 1.3f)
    drawLine(Outline, base, top, strokeWidth = (s * 0.09f).coerceAtLeast(1.4f))
    val flag = Path().apply {
        moveTo(top.x, top.y)
        lineTo(top.x + s * 0.95f, top.y + s * 0.22f)
        lineTo(top.x + s * 0.62f, top.y + s * 0.38f)
        lineTo(top.x + s * 0.95f, top.y + s * 0.56f)
        lineTo(top.x, top.y + s * 0.6f)
        close()
    }
    drawPath(flag, color)
    drawPath(flag, Outline, style = Stroke(width = (s * 0.06f).coerceAtLeast(1f)))
}

/** The shimmering dome of a Peace Shield. */
fun DrawScope.drawShieldDome(c: Offset, r: Float) {
    drawCircle(Color(0xFF52D69A).copy(alpha = 0.16f), radius = r, center = c)
    drawCircle(Color(0xFF8CF0C4).copy(alpha = 0.75f), radius = r, center = c, style = Stroke(width = (r * 0.06f).coerceAtLeast(1.5f)))
}

/** A resource site: a round badge with a small picture of what it produces. */
fun DrawScope.drawResourceSite(c: Offset, s: Float, type: ResourceType?, accent: Color) {
    groundShadow(c, s * 0.8f)
    drawCircle(Color(0xFF14141B), radius = s, center = c)
    drawCircle(accent, radius = s, center = c, style = Stroke(width = (s * 0.14f).coerceAtLeast(1.5f)))

    val x = c.x
    val y = c.y
    when (type) {
        ResourceType.FOOD -> {
            // wheat sheaf
            val stalk = Color(0xFFE8C26A)
            for (dx in floatArrayOf(-0.30f, 0f, 0.30f)) {
                drawLine(stalk, Offset(x + dx * 0.4f * s, y + 0.55f * s), Offset(x + dx * s, y - 0.25f * s), strokeWidth = 0.09f * s)
                drawOval(stalk, Offset(x + dx * s - 0.12f * s, y - 0.62f * s), Size(0.24f * s, 0.42f * s))
            }
            drawLine(Color(0xFF8A6D23), Offset(x - 0.25f * s, y + 0.25f * s), Offset(x + 0.25f * s, y + 0.25f * s), strokeWidth = 0.1f * s)
        }
        ResourceType.TIMBER -> {
            // stacked logs
            val bark = Color(0xFF7A5534)
            val ring = Color(0xFFD9B27C)
            val logs = listOf(Offset(-0.30f, 0.25f), Offset(0.30f, 0.25f), Offset(0f, -0.22f))
            logs.forEach { o ->
                val p = Offset(x + o.x * s, y + o.y * s)
                drawCircle(bark, radius = 0.30f * s, center = p)
                drawCircle(ring, radius = 0.20f * s, center = p)
                drawCircle(bark, radius = 0.07f * s, center = p)
            }
        }
        ResourceType.STONE -> {
            // boulders
            val rock = Path().apply {
                moveTo(x - 0.60f * s, y + 0.45f * s)
                lineTo(x - 0.45f * s, y - 0.10f * s)
                lineTo(x - 0.05f * s, y - 0.45f * s)
                lineTo(x + 0.40f * s, y - 0.25f * s)
                lineTo(x + 0.62f * s, y + 0.45f * s)
                close()
            }
            drawPath(rock, StoneLight)
            drawLine(StoneDark, Offset(x - 0.05f * s, y - 0.45f * s), Offset(x + 0.05f * s, y + 0.45f * s), strokeWidth = 0.08f * s)
            drawPath(rock, Outline, style = Stroke(0.07f * s))
        }
        ResourceType.GOLD -> {
            // coin stack
            val coin = Color(0xFFF4C95D)
            val edge = Color(0xFF8A6D23)
            for (i in 0 until 3) {
                val cy = y + (0.35f - i * 0.25f) * s
                drawOval(edge, Offset(x - 0.48f * s, cy - 0.12f * s), Size(0.96f * s, 0.34f * s))
                drawOval(coin, Offset(x - 0.48f * s, cy - 0.20f * s), Size(0.96f * s, 0.34f * s))
            }
        }
        null -> drawCircle(accent, radius = 0.35f * s, center = c)
    }
}

/** A small name tag under a marker, only drawn when zoomed in enough to read. */
fun DrawScope.drawMapLabel(
    measurer: TextMeasurer,
    text: String,
    anchor: Offset,
    color: Color
) {
    val layout = measurer.measure(
        AnnotatedString(text),
        style = TextStyle(color = color, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    )
    val w = layout.size.width.toFloat()
    val h = layout.size.height.toFloat()
    val padX = 6f
    val padY = 2f
    val box = Rect(anchor.x - w / 2 - padX, anchor.y, anchor.x + w / 2 + padX, anchor.y + h + padY * 2)
    drawRoundRect(
        color = Color(0xCC0B0B0F),
        topLeft = box.topLeft,
        size = box.size,
        cornerRadius = CornerRadius(h / 2, h / 2)
    )
    drawText(layout, topLeft = Offset(anchor.x - w / 2, anchor.y + padY))
}

/**
 * A castle nameplate: a dark pill with a coloured edge (gold you, blue alliance, red others),
 * the lord's name and a Keep-level badge, centred under [anchor].
 */
fun DrawScope.drawCastlePlate(
    measurer: TextMeasurer,
    name: String,
    keepLevel: Long,
    accent: Color,
    anchor: Offset,
    emphasize: Boolean
) {
    val nameLayout = measurer.measure(
        AnnotatedString(name),
        style = TextStyle(color = Color(0xFFF3E9D2), fontSize = if (emphasize) 12.sp else 11.sp, fontWeight = FontWeight.Bold)
    )
    val lvLayout = measurer.measure(
        AnnotatedString("Lv$keepLevel"),
        style = TextStyle(color = Color(0xFF14110C), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
    )
    val padX = 7.dp.toPx()
    val padY = 3.dp.toPx()
    val gap = 5.dp.toPx()
    val badgeW = lvLayout.size.width + 8.dp.toPx()
    val h = nameLayout.size.height + padY * 2
    val totalW = padX + badgeW + gap + nameLayout.size.width + padX
    val left = anchor.x - totalW / 2
    val top = anchor.y
    drawRoundRect(Color(0xE60B0B0F), Offset(left, top), Size(totalW, h), CornerRadius(h / 2, h / 2))
    drawRoundRect(accent, Offset(left, top), Size(totalW, h), CornerRadius(h / 2, h / 2),
        style = Stroke(width = (if (emphasize) 2.dp else 1.5.dp).toPx()))
    val badgeH = lvLayout.size.height + 2.dp.toPx()
    val badgeTop = top + (h - badgeH) / 2
    drawRoundRect(accent, Offset(left + padX, badgeTop), Size(badgeW, badgeH), CornerRadius(badgeH / 2, badgeH / 2))
    drawText(lvLayout, topLeft = Offset(left + padX + (badgeW - lvLayout.size.width) / 2, badgeTop + 1.dp.toPx()))
    drawText(nameLayout, topLeft = Offset(left + padX + badgeW + gap, top + padY))
}


/**
 * The Red Dragon, drawn top-down with its wings spread. [flap] runs 0..1 and beats the wings,
 * [s] is roughly the wingspan's half-width.
 */
fun DrawScope.drawDragon(c: Offset, s: Float, flap: Float) {
    val beat = kotlin.math.sin(flap * 2f * Math.PI.toFloat())
    val span = s * (1f + 0.12f * beat)
    val crimson = Color(0xFFB3261E)
    val deep = Color(0xFF5E0B0B)
    val ember = Color(0xFFFF8A3D)

    // heat haze under it
    drawCircle(
        brush = androidx.compose.ui.graphics.Brush.radialGradient(
            listOf(ember.copy(alpha = 0.45f), Color.Transparent), center = c, radius = s * 1.5f
        ),
        radius = s * 1.5f, center = c
    )
    // shadow on the ground
    drawOval(Color.Black.copy(alpha = 0.35f), topLeft = Offset(c.x - span, c.y + s * 0.35f), size = Size(span * 2f, s * 0.5f))

    // wings: a leading edge and three scalloped fingers each side
    for (side in listOf(-1f, 1f)) {
        val wing = Path().apply {
            moveTo(c.x + side * s * 0.12f, c.y - s * 0.18f)
            lineTo(c.x + side * span * 0.55f, c.y - s * (0.72f + 0.12f * beat))
            lineTo(c.x + side * span, c.y - s * (0.35f + 0.1f * beat))
            quadraticTo(c.x + side * span * 0.82f, c.y - s * 0.02f, c.x + side * span * 0.86f, c.y + s * 0.18f)
            quadraticTo(c.x + side * span * 0.62f, c.y + s * 0.02f, c.x + side * span * 0.58f, c.y + s * 0.26f)
            quadraticTo(c.x + side * span * 0.38f, c.y + s * 0.08f, c.x + side * span * 0.3f, c.y + s * 0.3f)
            lineTo(c.x + side * s * 0.12f, c.y + s * 0.12f)
            close()
        }
        drawPath(wing, crimson)
        drawPath(wing, deep, style = Stroke(width = s * 0.05f))
        // wing bones
        val shoulder = Offset(c.x + side * s * 0.14f, c.y - s * 0.12f)
        val elbow = Offset(c.x + side * span * 0.55f, c.y - s * (0.72f + 0.12f * beat))
        drawLine(deep, shoulder, elbow, strokeWidth = s * 0.05f)
        listOf(0.86f to 0.18f, 0.58f to 0.26f, 0.3f to 0.3f).forEach { (fx, fy) ->
            drawLine(deep.copy(alpha = 0.8f), elbow, Offset(c.x + side * span * fx, c.y + s * fy), strokeWidth = s * 0.03f)
        }
    }

    // tail curling behind
    val tail = Path().apply {
        moveTo(c.x - s * 0.08f, c.y + s * 0.3f)
        quadraticTo(c.x - s * 0.1f, c.y + s * 0.85f, c.x + s * 0.35f, c.y + s * 0.95f)
        quadraticTo(c.x + s * 0.05f, c.y + s * 0.75f, c.x + s * 0.08f, c.y + s * 0.3f)
        close()
    }
    drawPath(tail, crimson)
    val barb = Path().apply {
        moveTo(c.x + s * 0.3f, c.y + s * 0.88f)
        lineTo(c.x + s * 0.5f, c.y + s * 0.9f)
        lineTo(c.x + s * 0.34f, c.y + s * 1.04f)
        close()
    }
    drawPath(barb, deep)

    // body and neck
    drawOval(crimson, topLeft = Offset(c.x - s * 0.17f, c.y - s * 0.3f), size = Size(s * 0.34f, s * 0.7f))
    drawOval(deep.copy(alpha = 0.55f), topLeft = Offset(c.x - s * 0.05f, c.y - s * 0.25f), size = Size(s * 0.1f, s * 0.58f))
    drawOval(crimson, topLeft = Offset(c.x - s * 0.09f, c.y - s * 0.58f), size = Size(s * 0.18f, s * 0.36f))

    // head with horns and glowing eyes
    val head = Offset(c.x, c.y - s * 0.66f)
    drawCircle(crimson, radius = s * 0.13f, center = head)
    drawCircle(deep, radius = s * 0.13f, center = head, style = Stroke(width = s * 0.03f))
    for (side in listOf(-1f, 1f)) {
        val horn = Path().apply {
            moveTo(head.x + side * s * 0.06f, head.y - s * 0.08f)
            lineTo(head.x + side * s * 0.2f, head.y - s * 0.26f)
            lineTo(head.x + side * s * 0.11f, head.y - s * 0.04f)
            close()
        }
        drawPath(horn, Color(0xFFE8D9B5))
        drawCircle(Color(0xFFFFD54F), radius = s * 0.028f, center = Offset(head.x + side * s * 0.055f, head.y - s * 0.02f))
    }
    // a lick of fire from the jaws
    val flame = Path().apply {
        moveTo(head.x - s * 0.05f, head.y - s * 0.11f)
        quadraticTo(head.x, head.y - s * (0.42f + 0.08f * beat), head.x + s * 0.05f, head.y - s * 0.11f)
        close()
    }
    drawPath(flame, ember.copy(alpha = 0.85f))
}

/** A health bar under a world boss. */
fun DrawScope.drawBossHealthBar(center: Offset, width: Float, fraction: Float) {
    val h = (width * 0.09f).coerceAtLeast(5f)
    val topLeft = Offset(center.x - width / 2f, center.y - h / 2f)
    drawRoundRect(Color.Black.copy(alpha = 0.7f), topLeft = topLeft - Offset(2f, 2f),
        size = Size(width + 4f, h + 4f), cornerRadius = CornerRadius(h, h))
    drawRoundRect(Color(0xFF3A0D0D), topLeft = topLeft, size = Size(width, h), cornerRadius = CornerRadius(h, h))
    if (fraction > 0f) {
        drawRoundRect(Color(0xFFE53935), topLeft = topLeft, size = Size(width * fraction.coerceIn(0f, 1f), h),
            cornerRadius = CornerRadius(h, h))
    }
}
