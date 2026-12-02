package com.example.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.data.ISO_MAP_CONFIG
import com.example.data.ISO_MAP_CONFIG.HALF_H
import com.example.data.ISO_MAP_CONFIG.HALF_W
import com.example.data.IsoMath
import com.example.data.RealmTiles

/**
 * Procedural isometric art for the realm map (part 100): shaded prisms, flat 2:1 rings and diamonds. No bitmaps.
 *
 * Everything inside the world transform is drawn in world units. [IsoPainter] owns the only Path the draw loop
 * uses ([path], reset before each shape), so a frame allocates nothing.
 */
class IsoPainter {
    val path = Path()
    /** One path per terrain code for the vector ground at close zoom; reset every frame. */
    val terrainPaths = Array(ISO_MAP_CONFIG.T_LAVA + 1) { Path() }
    /** Visible-window scratch (minGx, maxGx, minGy, maxGy). */
    val window = IntArray(4)
    /** Marching avatars this frame: index and depth, sorted by insertion (few at a time). */
    val marchIdx = IntArray(MAX_MARCHES)
    val marchDepth = FloatArray(MAX_MARCHES)
    /** Rally-boss / dash phase animation. */
    val runeDash = PathEffect.dashPathEffect(floatArrayOf(26f, 14f), 0f)

    companion object { const val MAX_MARCHES = 96 }
}

/** Multiply a colour's RGB by [k] (alpha kept). Colour is a value class: no allocation. */
fun Color.shade(k: Float): Color = Color((red * k).coerceIn(0f, 1f), (green * k).coerceIn(0f, 1f), (blue * k).coerceIn(0f, 1f), alpha)

/** Ground centre of an N x N footprint, world units. */
fun footCx(gx: Int, gy: Int, n: Int): Float = IsoMath.worldX(gx + n / 2f, gy + n / 2f)
fun footCy(gx: Int, gy: Int, n: Int): Float = IsoMath.worldY(gx + n / 2f, gy + n / 2f)

/** A flat diamond centred at (cx, cy) with half extents (hw, hh), lifted by [lift]. */
fun DrawScope.drawIsoDiamond(p: Path, cx: Float, cy: Float, hw: Float, hh: Float, color: Color, lift: Float = 0f,
                             strokeWorld: Float = 0f) {
    p.reset()
    p.moveTo(cx, cy - hh - lift); p.lineTo(cx + hw, cy - lift); p.lineTo(cx, cy + hh - lift); p.lineTo(cx - hw, cy - lift); p.close()
    if (strokeWorld > 0f) drawPath(p, color, style = Stroke(strokeWorld)) else drawPath(p, color, style = Fill)
}

/** Diamond covering an N x N footprint scaled by [k] around its centre. */
fun DrawScope.drawFootDiamond(p: Path, gx: Int, gy: Int, n: Int, k: Float, color: Color, strokeWorld: Float = 0f) =
    drawIsoDiamond(p, footCx(gx, gy, n), footCy(gx, gy, n), n * HALF_W * k, n * HALF_H * k, color, 0f, strokeWorld)

/**
 * A shaded box standing on the diamond centred at (cx, cy) (half extents hw, hh), [height] tall, its base lifted by
 * [lift]: top 100%, left face 80%, right face 62%.
 */
fun DrawScope.drawIsoPrism(p: Path, cx: Float, cy: Float, hw: Float, hh: Float, height: Float, color: Color, lift: Float = 0f) {
    val base = cy - lift; val top = base - height
    // left face: west vertex → south vertex, up to the top
    p.reset(); p.moveTo(cx - hw, base); p.lineTo(cx, base + hh); p.lineTo(cx, top + hh); p.lineTo(cx - hw, top); p.close()
    drawPath(p, color.shade(ISO_MAP_CONFIG.FACE_LEFT))
    // right face: south vertex → east vertex
    p.reset(); p.moveTo(cx, base + hh); p.lineTo(cx + hw, base); p.lineTo(cx + hw, top); p.lineTo(cx, top + hh); p.close()
    drawPath(p, color.shade(ISO_MAP_CONFIG.FACE_RIGHT))
    drawIsoDiamond(p, cx, top, hw, hh, color.shade(ISO_MAP_CONFIG.FACE_TOP))
}

/** A four-sided pyramid (roofs, tents, peaks) on the diamond at (cx, cy). */
fun DrawScope.drawIsoPyramid(p: Path, cx: Float, cy: Float, hw: Float, hh: Float, height: Float, color: Color, lift: Float = 0f) {
    val base = cy - lift; val apexY = base - height
    p.reset(); p.moveTo(cx - hw, base); p.lineTo(cx, base + hh); p.lineTo(cx, apexY); p.close()
    drawPath(p, color.shade(ISO_MAP_CONFIG.FACE_LEFT))
    p.reset(); p.moveTo(cx, base + hh); p.lineTo(cx + hw, base); p.lineTo(cx, apexY); p.close()
    drawPath(p, color.shade(ISO_MAP_CONFIG.FACE_RIGHT))
}

/** A footprint-sized prism: N x N at (gx, gy), [k] of the footprint wide. */
fun DrawScope.drawFootPrism(p: Path, gx: Int, gy: Int, n: Int, k: Float, height: Float, color: Color, lift: Float = 0f) =
    drawIsoPrism(p, footCx(gx, gy, n), footCy(gx, gy, n), n * HALF_W * k, n * HALF_H * k, height, color, lift)

/** A ring lying flat on the ground: height = width / 2. */
fun DrawScope.drawIsoRing(cx: Float, cy: Float, rx: Float, color: Color, strokeWorld: Float = 0f, effect: PathEffect? = null) {
    val tl = Offset(cx - rx, cy - rx / 2f); val sz = Size(rx * 2f, rx)
    if (strokeWorld > 0f) drawOval(color, tl, sz, style = Stroke(strokeWorld, pathEffect = effect)) else drawOval(color, tl, sz)
}

// ---------------------------------------------------------------- entity silhouettes (world units)

/** Resource mine (1x1): coloured patch + 3 small prisms (h 20). */
fun DrawScope.drawIsoMine(p: Path, gx: Int, gy: Int, color: Color, depleted: Boolean = false) {
    val cx = footCx(gx, gy, 1); val cy = footCy(gx, gy, 1)
    drawIsoDiamond(p, cx, cy, HALF_W * 0.86f, HALF_H * 0.86f, color.copy(alpha = 0.45f))
    val c = if (depleted) color.shade(0.55f) else color
    val h = ISO_MAP_CONFIG.Footprint.RESOURCE.height
    drawIsoPrism(p, cx - 20f, cy - 4f, 14f, 7f, h * 0.8f, c)
    drawIsoPrism(p, cx + 18f, cy - 2f, 12f, 6f, h * 0.65f, c)
    drawIsoPrism(p, cx, cy + 8f, 16f, 8f, h, c)
}

/** Roaming monster (1x1): dark 2:1 shadow + prism at 78% (h 36) + floating threat diamond. */
fun DrawScope.drawIsoMonster(p: Path, gx: Int, gy: Int, color: Color, bob: Float) {
    val f = ISO_MAP_CONFIG.Footprint.MONSTER
    val cx = footCx(gx, gy, 1); val cy = footCy(gx, gy, 1)
    drawIsoRing(cx, cy + 4f, HALF_W * 0.62f, Color(0x88000000))
    drawIsoPrism(p, cx, cy, HALF_W * f.bodyScale * 0.62f, HALF_H * f.bodyScale * 0.62f, f.height, color)
    drawIsoPyramid(p, cx, cy, HALF_W * f.bodyScale * 0.62f, HALF_H * f.bodyScale * 0.62f, 16f, color.shade(1.15f), lift = f.height)
    drawIsoDiamond(p, cx, cy - f.height - 34f - bob, 9f, 13f, Color(0xFFFFC34D))
}

/** Player city (2x2): stepped castle, outer wall (h 22, 90%) + central keep (h 56, 45%) in the alliance colour. */
fun DrawScope.drawIsoCity(p: Path, gx: Int, gy: Int, wall: Color, keep: Color, tier: Int, shielded: Boolean, mine: Boolean) {
    val f = ISO_MAP_CONFIG.Footprint.CITY; val n = f.size
    val cx = footCx(gx, gy, n); val cy = footCy(gx, gy, n)
    if (mine) drawIsoRing(cx, cy, n * HALF_W * 1.25f, Color(0x66F2C14E))
    drawIsoDiamond(p, cx, cy, n * HALF_W * 0.98f, n * HALF_H * 0.98f, Color(0x55000000))
    drawFootPrism(p, gx, gy, n, f.bodyScale, f.height, wall)
    // corner towers grow with the keep's tier
    if (tier >= 2) {
        val hw = n * HALF_W * f.bodyScale; val hh = n * HALF_H * f.bodyScale; val th = f.height + 10f * tier
        drawIsoPrism(p, cx - hw + 10f, cy, 10f, 5f, th, wall)
        drawIsoPrism(p, cx + hw - 10f, cy, 10f, 5f, th, wall)
        drawIsoPrism(p, cx, cy + hh - 5f, 10f, 5f, th, wall)
    }
    drawFootPrism(p, gx, gy, n, ISO_MAP_CONFIG.KEEP_SCALE, ISO_MAP_CONFIG.KEEP_HEIGHT + 8f * tier, keep, lift = f.height * 0.5f)
    drawIsoPyramid(p, cx, cy, n * HALF_W * ISO_MAP_CONFIG.KEEP_SCALE, n * HALF_H * ISO_MAP_CONFIG.KEEP_SCALE, 26f,
        keep.shade(0.7f), lift = f.height * 0.5f + ISO_MAP_CONFIG.KEEP_HEIGHT + 8f * tier)
    if (shielded) {
        val r = n * HALF_W * 0.95f
        drawOval(Color(0x3363B8FF), Offset(cx - r, cy - r * 1.05f), Size(r * 2f, r * 1.4f))
        drawOval(Color(0xAA9AD4FF), Offset(cx - r, cy - r * 1.05f), Size(r * 2f, r * 1.4f), style = Stroke(3f))
    }
}

/** Alliance fortress (2x2): thick wall in the alliance colour, a squat keep and a banner pole. */
fun DrawScope.drawIsoFortress(p: Path, gx: Int, gy: Int, color: Color, walls: Float, besieged: Boolean, pulse: Float) {
    val f = ISO_MAP_CONFIG.Footprint.FORTRESS; val n = f.size
    val cx = footCx(gx, gy, n); val cy = footCy(gx, gy, n)
    if (besieged) drawIsoRing(cx, cy, n * HALF_W * (1.2f + pulse * 0.3f), Color(0xFFE0402A).copy(alpha = 0.6f * (1f - pulse)), 4f)
    drawFootPrism(p, gx, gy, n, f.bodyScale, f.height, Color(0xFF4A4540))
    drawFootPrism(p, gx, gy, n, f.bodyScale * 0.82f, 4f, color, lift = f.height)
    drawFootPrism(p, gx, gy, n, 0.5f, 34f * (0.5f + walls * 0.5f), Color(0xFF5B544C), lift = f.height)
    val topY = cy - f.height - 34f - 50f
    drawLine(Color(0xFF2A2520), Offset(cx, cy - f.height - 30f), Offset(cx, topY), 4f)
    p.reset(); p.moveTo(cx, topY); p.lineTo(cx + 34f, topY + 9f); p.lineTo(cx, topY + 18f); p.close()
    drawPath(p, color)
}

/** Visitor camp (2x2): three tents around a fire. */
fun DrawScope.drawIsoCamp(p: Path, gx: Int, gy: Int, color: Color, arriving: Boolean) {
    val n = 2; val cx = footCx(gx, gy, n); val cy = footCy(gx, gy, n)
    val cloth = if (arriving) Color(0x99D8C9A8) else Color(0xFFD8C9A8)
    drawIsoDiamond(p, cx, cy, n * HALF_W * 0.8f, n * HALF_H * 0.8f, Color(0x55302010))
    drawIsoPyramid(p, cx - 34f, cy - 6f, 26f, 13f, 40f, cloth)
    drawIsoPyramid(p, cx + 34f, cy - 6f, 26f, 13f, 40f, cloth)
    drawIsoPyramid(p, cx, cy + 16f, 30f, 15f, 48f, color)
}

/** World boss / dragon (3x3): pulsing dashed rune ring + monolith (h 96) with a gold cap. */
fun DrawScope.drawIsoBoss(painter: IsoPainter, gx: Int, gy: Int, body: Color, cap: Color, pulse: Float, aggro: Boolean) {
    val p = painter.path
    val f = ISO_MAP_CONFIG.Footprint.BOSS; val n = f.size
    val cx = footCx(gx, gy, n); val cy = footCy(gx, gy, n)
    if (aggro) {
        val r = n * HALF_W * (1.05f + 0.08f * pulse)
        drawIsoRing(cx, cy, r, body.copy(alpha = 0.18f))
        drawIsoRing(cx, cy, r, cap.copy(alpha = 0.85f - 0.4f * pulse), 5f, painter.runeDash)
    }
    drawFootPrism(p, gx, gy, n, 0.86f, 12f, Color(0xFF26222C))
    drawFootPrism(p, gx, gy, n, f.bodyScale * 0.5f, f.height, body, lift = 12f)
    drawFootPrism(p, gx, gy, n, f.bodyScale * 0.36f, 18f, cap, lift = 12f + f.height)
    drawIsoPyramid(p, cx, cy, n * HALF_W * f.bodyScale * 0.36f, n * HALF_H * f.bodyScale * 0.36f, 30f, cap.shade(1.1f), lift = 30f + f.height)
}

/** Sanctuary / pass / citadel / bastion (3x3): stepped platform + a structure in the [accent] colour. */
fun DrawScope.drawIsoLandmark(p: Path, gx: Int, gy: Int, base: Color, accent: Color, spire: Float, holder: Color?) {
    val f = ISO_MAP_CONFIG.Footprint.LANDMARK; val n = f.size
    val cx = footCx(gx, gy, n); val cy = footCy(gx, gy, n)
    drawFootPrism(p, gx, gy, n, f.bodyScale, f.height, base)
    drawFootPrism(p, gx, gy, n, f.bodyScale * 0.7f, f.height, base.shade(1.12f), lift = f.height)
    drawFootPrism(p, gx, gy, n, 0.28f, spire, accent, lift = f.height * 2)
    drawIsoPyramid(p, cx, cy, n * HALF_W * 0.28f, n * HALF_H * 0.28f, 34f, accent.shade(1.15f), lift = f.height * 2 + spire)
    if (holder != null) {
        val topY = cy - f.height * 2 - spire - 34f - 40f
        drawLine(Color(0xFF2A2520), Offset(cx + 40f, cy - f.height * 2), Offset(cx + 40f, topY), 4f)
        p.reset(); p.moveTo(cx + 40f, topY); p.lineTo(cx + 72f, topY + 9f); p.lineTo(cx + 40f, topY + 18f); p.close()
        drawPath(p, holder)
    }
}

/** A marching army: a chevron prism pointing along its heading (world dx, dy). */
fun DrawScope.drawIsoMarchAvatar(p: Path, wx: Float, wy: Float, dirX: Float, dirY: Float, color: Color) {
    val len = kotlin.math.sqrt(dirX * dirX + dirY * dirY).coerceAtLeast(0.001f)
    val ux = dirX / len; val uy = dirY / len
    drawIsoRing(wx, wy + 4f, 30f, Color(0x77000000))
    val lift = 14f
    val tipX = wx + ux * 34f; val tipY = wy + uy * 34f - lift
    val bx = wx - ux * 20f; val by = wy - uy * 20f - lift
    val px = -uy * 22f; val py = ux * 22f
    p.reset(); p.moveTo(tipX, tipY); p.lineTo(bx + px, by + py); p.lineTo(wx - ux * 6f, wy - uy * 6f - lift); p.lineTo(bx - px, by - py); p.close()
    // a little thickness: draw the dark side a few units lower first
    p.translate(Offset(0f, 8f)); drawPath(p, color.shade(0.6f)); p.translate(Offset(0f, -8f))
    drawPath(p, color)
}

// ---------------------------------------------------------------- territory

/** Owned tiles of each alliance slot as one fill path and one perimeter path, in world units. Built once per change. */
class TerritoryPaths(val fill: Array<Path>, val edges: Array<Path>)

fun buildTerritoryPaths(grid: RealmTiles, slots: Int): TerritoryPaths {
    val fill = Array(slots) { Path() }; val edges = Array(slots) { Path() }
    if (slots == 0) return TerritoryPaths(fill, edges)
    val n = ISO_MAP_CONFIG.GRID_SIZE
    for (gy in 0 until n) for (gx in 0 until n) {
        val o = grid.territory[ISO_MAP_CONFIG.tileIndex(gx, gy)]
        if (o < 0 || o >= slots) continue
        // centre of the tile
        val cx = IsoMath.worldX(gx + 0.5f, gy + 0.5f); val cy = IsoMath.worldY(gx + 0.5f, gy + 0.5f)
        val f = fill[o]
        f.moveTo(cx, cy - HALF_H); f.lineTo(cx + HALF_W, cy); f.lineTo(cx, cy + HALF_H); f.lineTo(cx - HALF_W, cy); f.close()
        val m = grid.edgeMask(gx, gy); if (m == 0) continue
        val e = edges[o]
        if (m and RealmTiles.EDGE_TOP_RIGHT != 0) { e.moveTo(cx, cy - HALF_H); e.lineTo(cx + HALF_W, cy) }
        if (m and RealmTiles.EDGE_BOTTOM_RIGHT != 0) { e.moveTo(cx + HALF_W, cy); e.lineTo(cx, cy + HALF_H) }
        if (m and RealmTiles.EDGE_BOTTOM_LEFT != 0) { e.moveTo(cx, cy + HALF_H); e.lineTo(cx - HALF_W, cy) }
        if (m and RealmTiles.EDGE_TOP_LEFT != 0) { e.moveTo(cx - HALF_W, cy); e.lineTo(cx, cy - HALF_H) }
    }
    return TerritoryPaths(fill, edges)
}

fun DrawScope.drawTerritory(t: TerritoryPaths, colors: Array<Color>, fillAlpha: Float, edgeWorld: Float) {
    for (i in t.fill.indices) {
        val c = colors.getOrElse(i) { Color.Gray }
        drawPath(t.fill[i], c.copy(alpha = fillAlpha))
        drawPath(t.edges[i], c.copy(alpha = ISO_MAP_CONFIG.TERRITORY_EDGE_ALPHA), style = Stroke(edgeWorld, cap = StrokeCap.Round))
    }
}

// ---------------------------------------------------------------- terrain

/** The vector ground for the visible window (close zoom): one diamond per tile, batched into one path per terrain. */
fun DrawScope.drawIsoGround(painter: IsoPainter, grid: RealmTiles, x0: Int, x1: Int, y0: Int, y1: Int, gridLines: Boolean, lineWorld: Float) {
    val paths = painter.terrainPaths
    for (pth in paths) pth.reset()
    for (gy in y0..y1) for (gx in x0..x1) {
        val t = grid.terrain[ISO_MAP_CONFIG.tileIndex(gx, gy)].toInt().coerceIn(0, paths.size - 1)
        val pth = paths[t]
        val tx = IsoMath.worldX(gx.toFloat(), gy.toFloat()); val ty = IsoMath.worldY(gx.toFloat(), gy.toFloat())
        pth.moveTo(tx, ty); pth.lineTo(tx + HALF_W, ty + HALF_H); pth.lineTo(tx, ty + 2 * HALF_H); pth.lineTo(tx - HALF_W, ty + HALF_H); pth.close()
    }
    for (t in paths.indices) {
        val argb = ISO_MAP_CONFIG.TERRAIN_COLORS[t] ?: continue
        drawPath(paths[t], Color(argb))
        if (gridLines && t < ISO_MAP_CONFIG.T_BLOCKED_FROM) drawPath(paths[t], Color(0x22000000), style = Stroke(lineWorld))
    }
}

/** Mountains as stacked prisms, forest as little cones, water as a lighter inset (tactical zoom only). */
fun DrawScope.drawIsoTerrainRelief(painter: IsoPainter, grid: RealmTiles, x0: Int, x1: Int, y0: Int, y1: Int) {
    val p = painter.path
    for (gy in y0..y1) for (gx in x0..x1) {
        val t = grid.terrain[ISO_MAP_CONFIG.tileIndex(gx, gy)].toInt()
        if (t != ISO_MAP_CONFIG.T_ROCK && t != ISO_MAP_CONFIG.T_FOREST && t != ISO_MAP_CONFIG.T_WATER) continue
        val h = ((gx * 73856093) xor (gy * 19349663)).let { (it ushr 3) and 0xFF } / 255f
        val cx = IsoMath.worldX(gx + 0.5f, gy + 0.5f); val cy = IsoMath.worldY(gx + 0.5f, gy + 0.5f)
        when (t) {
            ISO_MAP_CONFIG.T_ROCK -> {
                val c = Color(ISO_MAP_CONFIG.TERRAIN_COLORS.getValue(t))
                drawIsoPrism(p, cx, cy, HALF_W * 0.92f, HALF_H * 0.92f, 16f + h * 26f, c)
                drawIsoPyramid(p, cx, cy, HALF_W * 0.6f, HALF_H * 0.6f, 20f + h * 30f, c.shade(1.15f), lift = 16f + h * 26f)
            }
            ISO_MAP_CONFIG.T_FOREST -> {
                val c = Color(0xFF244A2A)
                drawIsoPyramid(p, cx - 20f, cy - 3f, 16f, 8f, 34f + h * 12f, c)
                drawIsoPyramid(p, cx + 18f, cy + 5f, 18f, 9f, 40f + h * 10f, c.shade(1.1f))
            }
            else -> if (h > 0.7f) drawIsoDiamond(p, cx + (h - 0.85f) * 60f, cy, 18f, 3f, Color(0x55BFE3FF))
        }
    }
}

/**
 * The whole realm's ground as one bitmap for far zoom (8 x 4 px per tile, 2400 x 1200), filled pixel by pixel from the
 * terrain array: tiles keep their exact diamonds and a faint edge. Built once per realm off the main thread.
 */
fun bakeGroundBitmap(grid: RealmTiles, pxPerTile: Int = 8): ImageBitmap {
    val n = ISO_MAP_CONFIG.GRID_SIZE
    val w = n * pxPerTile; val h = n * pxPerTile / 2
    val unit = ISO_MAP_CONFIG.TILE_WIDTH / pxPerTile                 // world units per bitmap px
    val pixels = IntArray(w * h)
    val sea = 0xFF1B3550.toInt()
    val colors = IntArray(16) { (ISO_MAP_CONFIG.TERRAIN_COLORS[it] ?: 0xFF55763A).toInt() }
    for (py in 0 until h) {
        val wy = (py + 0.5f) * unit
        for (px in 0 until w) {
            val wx = (px + 0.5f) * unit - n * HALF_W
            val gxF = IsoMath.gridXOf(wx, wy); val gyF = IsoMath.gridYOf(wx, wy)
            val gx = gxF.toInt(); val gy = gyF.toInt()
            if (gxF < 0f || gyF < 0f || gx >= n || gy >= n) { pixels[py * w + px] = sea; continue }
            var c = colors[grid.terrain[ISO_MAP_CONFIG.tileIndex(gx, gy)].toInt().coerceIn(0, 15)]
            val fx = gxF - gx; val fy = gyF - gy
            if (fx < 0.08f || fy < 0.08f) c = darken(c, 0.9f)                       // the tile's north edges
            else if (((gx * 31 + gy * 17) and 7) == 0) c = darken(c, 1.06f)          // a little variation
            pixels[py * w + px] = c
        }
    }
    val bmp = android.graphics.Bitmap.createBitmap(pixels, w, h, android.graphics.Bitmap.Config.ARGB_8888)
    return bmp.asImageBitmap()
}

private fun darken(c: Int, k: Float): Int {
    val r = ((c shr 16 and 0xFF) * k).toInt().coerceIn(0, 255)
    val g = ((c shr 8 and 0xFF) * k).toInt().coerceIn(0, 255)
    val b = ((c and 0xFF) * k).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

// ---------------------------------------------------------------- strategic pins (screen space)

enum class PinGlyph { CITY, FORTRESS, BOSS, LANDMARK, DRAGON, THRONE }

/** A fixed-size map pin (screen px): a teardrop in [color] with a white glyph; its point sits on [at]. */
fun DrawScope.drawStrategicPin(p: Path, at: Offset, sizePx: Float, color: Color, glyph: PinGlyph, highlight: Boolean = false) {
    val r = sizePx / 2f; val c = Offset(at.x, at.y - sizePx * 0.85f)
    p.reset(); p.moveTo(at.x, at.y); p.lineTo(c.x - r * 0.62f, c.y + r * 0.6f); p.lineTo(c.x + r * 0.62f, c.y + r * 0.6f); p.close()
    drawPath(p, Color(0xFF15121A))
    drawCircle(Color(0xFF15121A), r + 2f, c)
    drawCircle(color, r, c)
    if (highlight) drawCircle(Color(0xFFF2C14E), r + 4f, c, style = Stroke(3f))
    val g = Color(0xFFF7F1E3); val k = r * 0.5f
    when (glyph) {
        PinGlyph.CITY -> {   // a tower with merlons
            drawRect(g, Offset(c.x - k * 0.7f, c.y - k * 0.4f), Size(k * 1.4f, k * 1.2f))
            for (i in 0..2) drawRect(g, Offset(c.x - k * 0.7f + i * k * 0.55f, c.y - k * 0.8f), Size(k * 0.3f, k * 0.4f))
        }
        PinGlyph.FORTRESS -> {   // a shield
            p.reset(); p.moveTo(c.x - k * 0.8f, c.y - k * 0.8f); p.lineTo(c.x + k * 0.8f, c.y - k * 0.8f)
            p.lineTo(c.x + k * 0.7f, c.y + k * 0.2f); p.lineTo(c.x, c.y + k * 0.95f); p.lineTo(c.x - k * 0.7f, c.y + k * 0.2f); p.close()
            drawPath(p, g)
        }
        PinGlyph.BOSS, PinGlyph.DRAGON -> {   // crossed blades
            drawLine(g, Offset(c.x - k * 0.75f, c.y - k * 0.75f), Offset(c.x + k * 0.75f, c.y + k * 0.75f), k * 0.32f, StrokeCap.Round)
            drawLine(g, Offset(c.x + k * 0.75f, c.y - k * 0.75f), Offset(c.x - k * 0.75f, c.y + k * 0.75f), k * 0.32f, StrokeCap.Round)
        }
        PinGlyph.THRONE -> {   // a crown
            p.reset(); p.moveTo(c.x - k * 0.9f, c.y + k * 0.6f); p.lineTo(c.x - k * 0.9f, c.y - k * 0.5f); p.lineTo(c.x - k * 0.45f, c.y)
            p.lineTo(c.x, c.y - k * 0.85f); p.lineTo(c.x + k * 0.45f, c.y); p.lineTo(c.x + k * 0.9f, c.y - k * 0.5f); p.lineTo(c.x + k * 0.9f, c.y + k * 0.6f); p.close()
            drawPath(p, g)
        }
        PinGlyph.LANDMARK -> {   // a star-diamond
            p.reset(); p.moveTo(c.x, c.y - k); p.lineTo(c.x + k * 0.45f, c.y); p.lineTo(c.x, c.y + k); p.lineTo(c.x - k * 0.45f, c.y); p.close()
            drawPath(p, g)
        }
    }
}

/** A march direction triangle (screen px) for the strategic view. */
fun DrawScope.drawMarchTriangle(p: Path, at: Offset, dirX: Float, dirY: Float, sizePx: Float, color: Color) {
    val len = kotlin.math.sqrt(dirX * dirX + dirY * dirY).coerceAtLeast(0.001f)
    val ux = dirX / len; val uy = dirY / len
    p.reset()
    p.moveTo(at.x + ux * sizePx, at.y + uy * sizePx)
    p.lineTo(at.x - ux * sizePx * 0.6f - uy * sizePx * 0.7f, at.y - uy * sizePx * 0.6f + ux * sizePx * 0.7f)
    p.lineTo(at.x - ux * sizePx * 0.6f + uy * sizePx * 0.7f, at.y - uy * sizePx * 0.6f - ux * sizePx * 0.7f)
    p.close()
    drawPath(p, Color(0xFF15121A), style = Stroke(4f))
    drawPath(p, color)
}
