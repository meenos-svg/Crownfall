package com.example.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.data.DecalSet
import com.example.data.EntityKind
import com.example.data.RealmDecals
import com.example.data.ISO_MAP_CONFIG
import com.example.data.IsoCamera
import com.example.data.IsoMath
import com.example.data.LodTier
import com.example.data.RealmTiles
import com.example.data.RealmScene

/** How one entity looks, precomputed when the data changes (never in the draw loop). */
class EntityVisual(
    val main: Color,
    val accent: Color = main,
    /** Name plate (cities, fortresses, bosses, landmarks); null = none. */
    val label: String? = null,
    /** Small "Lv X" pill (monsters, resources). */
    val pill: String? = null,
    val level: Int = 1,
    /** 0..1 for an HP / walls bar, or -1 for none. */
    val hp: Float = -1f,
    /** Shown in the strategic view; null = hidden there. */
    val pin: PinGlyph? = null,
    /** City tier 1-3, landmark spire height, etc. */
    val n1: Int = 1,
    val flags: Int = 0,
    /** Painted sprite (assets/mapsprites/<name>.webp), its width in world units and ground anchor (part 101). */
    val sprite: String? = null,
    val spriteW: Float = 0f,
    val anchorY: Float = 0.72f,
    /** Level shield + name under it, like "14 Orc" (monsters, resource fields, bosses). */
    val tag: String? = null,
    val tagColor: Color = Color(0xFFF2B33D)
) {
    fun has(f: Int) = flags and f != 0
    companion object {
        const val MINE = 1; const val ALLY = 2; const val SHIELD = 4; const val LOCKED = 8
        const val BESIEGED = 16; const val ARRIVING = 32; const val DEPLETED = 64; const val MAJOR = 128
    }
}

/** A march (or scout) on the map: grid points of its two ends and its timing. */
class MarchVisual(
    val fromGx: Float, val fromGy: Float, val toGx: Float, val toGy: Float,
    val color: Color, val startMs: Long, val endMs: Long,
    /** "MM:SS" timer is drawn in the tactical view for these. */
    val timed: Boolean, val avatar: Boolean = true
)

/** Everything the realm canvas needs for one frame. */
class RealmFrame(
    val grid: RealmTiles,
    /** Whole-realm ground: painted (part 101) or the flat fallback. */
    val ground: ImageBitmap?,
    /** Close-zoom painted ground chunks; null = no textures, use [ground] / vector tiles. */
    val chunks: GroundChunkCache?,
    val decals: DecalSet?,
    val decalArt: Array<ImageBitmap?>,
    val sprites: Map<String, ImageBitmap>,
    val scene: RealmScene,
    val visuals: Array<EntityVisual>,
    val territory: TerritoryPaths?,
    val territoryColors: Array<Color>,
    val marches: List<MarchVisual>,
    val selected: Int,
    /** Teleport placement (part 129): the see-through castle and its green / red footprint squares. */
    val ghost: TeleportGhost? = null
)

/** A castle being placed: top-left square [gx], [gy] of an [n] x [n] footprint; [ok] per square, row by row. */
class TeleportGhost(val gx: Int, val gy: Int, val n: Int, val ok: BooleanArray, val sprite: String?, val spriteW: Float, val anchorY: Float)

/** Green / red diamonds under the footprint, then the castle at half strength. World space. */
fun DrawScope.drawTeleportGhost(frame: RealmFrame, g: TeleportGhost, px: Float, pulse: Float) {
    val good = Color(0xFF3FD07A); val bad = Color(0xFFE0402A)
    for (dy in 0 until g.n) for (dx in 0 until g.n) {
        val x = (g.gx + dx).toFloat(); val y = (g.gy + dy).toFloat()
        val path = Path().apply {
            moveTo(IsoMath.worldX(x, y), IsoMath.worldY(x, y))
            lineTo(IsoMath.worldX(x + 1, y), IsoMath.worldY(x + 1, y))
            lineTo(IsoMath.worldX(x + 1, y + 1), IsoMath.worldY(x + 1, y + 1))
            lineTo(IsoMath.worldX(x, y + 1), IsoMath.worldY(x, y + 1))
            close()
        }
        val c = if (g.ok.getOrElse(dy * g.n + dx) { false }) good else bad
        drawPath(path, c.copy(alpha = 0.38f + 0.12f * pulse))
        drawPath(path, c, style = Stroke(2.5f * px * 2f))
    }
    val cx = footCx(g.gx, g.gy, g.n); val cy = footCy(g.gx, g.gy, g.n)
    val art = g.sprite?.let { frame.sprites[it] } ?: return
    val dw = g.spriteW; val dh = dw * art.height / art.width
    drawImage(art, IntOffset.Zero, IntSize(art.width, art.height), IntOffset((cx - dw / 2).toInt(), (cy - dh * g.anchorY).toInt()),
        IntSize(dw.toInt(), dh.toInt()), alpha = 0.55f, filterQuality = FilterQuality.Low)
}

/** Vector ground (and grid) from this zoom up; the baked bitmap below it. */
private const val VECTOR_GROUND_ZOOM = 0.5f
/** Painted ground chunks from this zoom up; the whole-realm painting below it. */
private const val CHUNK_ZOOM = 0.32f

/**
 * Draws the realm in the spec's 7 layers. 1–5 in world space under one camera transform:
 * terrain, territory, ground decals and march lines, Y-sorted entities (with marching avatars), [fog: later part].
 * 6–7 in screen space so they stay crisp: strategic pins, then labels / HP bars / timers.
 */
fun DrawScope.drawRealmIso(painter: IsoPainter, frame: RealmFrame, camera: IsoCamera, density: Float, nowMs: Long,
                           measurer: TextMeasurer) {
    val w = size.width; val h = size.height
    val s = camera.scale(density)
    val ox = w / 2f - camera.centerX * s; val oy = h / 2f - camera.centerY * s
    val tier = LodTier.of(camera.zoom)
    val win = camera.visibleGrid(w, h, density, painter.window)
    val x0 = win[0]; val x1 = win[1]; val y0 = win[2]; val y1 = win[3]
    val grid = frame.grid; val scene = frame.scene; val vis = frame.visuals
    val p = painter.path
    val pulse = (nowMs % 1600L) / 1600f
    val bob = kotlin.math.sin(nowMs / 300.0).toFloat() * 4f
    val px = 1f / s                                     // one screen pixel in world units

    drawRect(Color(0xFF14283C))                         // the sea beyond the realm

    withTransform({ translate(ox, oy); scale(s, s, Offset.Zero) }) {
        // 1. terrain: the painted far map underneath, sharp chunks on top when close enough
        val g = frame.ground
        val painted = frame.chunks != null
        if (g != null && (painted || camera.zoom < VECTOR_GROUND_ZOOM)) {
            val n = ISO_MAP_CONFIG.GRID_SIZE
            drawImage(g, IntOffset.Zero, IntSize(g.width, g.height),
                dstOffset = IntOffset((-n * ISO_MAP_CONFIG.HALF_W).toInt(), 0),
                dstSize = IntSize((n * ISO_MAP_CONFIG.TILE_WIDTH).toInt(), (n * ISO_MAP_CONFIG.TILE_HEIGHT).toInt()),
                filterQuality = FilterQuality.Medium)
        }
        if (painted && camera.zoom >= CHUNK_ZOOM) {
            val cache = frame.chunks!!
            val c0x = (x0 / GroundBaker.CHUNK).coerceAtLeast(0); val c1x = (x1 / GroundBaker.CHUNK).coerceAtMost(GroundBaker.CHUNKS - 1)
            val c0y = (y0 / GroundBaker.CHUNK).coerceAtLeast(0); val c1y = (y1 / GroundBaker.CHUNK).coerceAtMost(GroundBaker.CHUNKS - 1)
            val vl = -ox / s; val vt = -oy / s; val vr = (w - ox) / s; val vb = (h - oy) / s
            for (cy in c0y..c1y) for (cx in c0x..c1x) {
                val bx = GroundBaker.chunkX(cx, cy); val by = GroundBaker.chunkY(cx, cy)
                if (bx > vr || by > vb || bx + GroundBaker.CHUNK_W < vl || by + GroundBaker.CHUNK_H < vt) continue
                val img = cache.get(cx, cy) ?: continue
                drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset(bx.toInt(), by.toInt()),
                    IntSize(GroundBaker.CHUNK_W.toInt(), GroundBaker.CHUNK_H.toInt()), filterQuality = FilterQuality.Low)
            }
        } else if (!painted && camera.zoom >= VECTOR_GROUND_ZOOM) {
            drawIsoGround(painter, grid, x0, x1, y0, y1, gridLines = tier == LodTier.TACTICAL, lineWorld = px)
            if (tier == LodTier.TACTICAL) drawIsoTerrainRelief(painter, grid, x0, x1, y0, y1)
        }

        // 2. territory: fills + perimeter-only borders
        frame.territory?.let {
            val a = if (tier == LodTier.STRATEGIC) ISO_MAP_CONFIG.TERRITORY_FILL_ALPHA_STRATEGIC else ISO_MAP_CONFIG.TERRITORY_FILL_ALPHA
            drawTerritory(it, frame.territoryColors, a, (ISO_MAP_CONFIG.TERRITORY_EDGE_DP * density * px * 1.6f).coerceAtLeast(3f))
        }

        // 3. ground decals: selection ring, march lines
        if (frame.selected in 0 until scene.count) {
            val i = frame.selected; val n = scene.size[i]
            drawIsoRing(footCx(scene.gx[i], scene.gy[i], n), footCy(scene.gx[i], scene.gy[i], n), n * ISO_MAP_CONFIG.HALF_W * 1.3f,
                Color(0xFFF2C14E).copy(alpha = 0.6f + 0.4f * pulse), 2.5f * density * px)
        }
        val dash = PathEffect.dashPathEffect(floatArrayOf(14f * density * px, 10f * density * px), -(nowMs % 1000L) / 1000f * 24f * density * px)
        var marchCount = 0
        frame.marches.forEachIndexed { mi, m ->
            val t = ((nowMs - m.startMs).toFloat() / (m.endMs - m.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
            val ax = IsoMath.worldX(m.fromGx, m.fromGy); val ay = IsoMath.worldY(m.fromGx, m.fromGy)
            val bx = IsoMath.worldX(m.toGx, m.toGy); val by = IsoMath.worldY(m.toGx, m.toGy)
            val cx = ax + (bx - ax) * t; val cy = ay + (by - ay) * t
            drawLine(m.color.copy(alpha = 0.35f), Offset(ax, ay), Offset(cx, cy), 4f * density * px)
            drawLine(m.color.copy(alpha = 0.9f), Offset(cx, cy), Offset(bx, by), 3f * density * px, pathEffect = dash)
            if (m.avatar && tier != LodTier.STRATEGIC && marchCount < IsoPainter.MAX_MARCHES) {
                // insertion-sort by depth into the painter's scratch arrays
                val d = IsoMath.gridXOf(cx, cy) + IsoMath.gridYOf(cx, cy) + 0.5f
                var k = marchCount++
                while (k > 0 && painter.marchDepth[k - 1] > d) { painter.marchDepth[k] = painter.marchDepth[k - 1]; painter.marchIdx[k] = painter.marchIdx[k - 1]; k-- }
                painter.marchDepth[k] = d; painter.marchIdx[k] = mi
            }
        }

        // 4. Y-sorted entities (pre-sorted by depth), with marching avatars merged in by depth
        var nextMarch = 0
        fun drawMarchesUpTo(depth: Float) {
            while (nextMarch < marchCount && painter.marchDepth[nextMarch] <= depth) {
                val m = frame.marches[painter.marchIdx[nextMarch++]]
                val t = ((nowMs - m.startMs).toFloat() / (m.endMs - m.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
                val ax = IsoMath.worldX(m.fromGx, m.fromGy); val ay = IsoMath.worldY(m.fromGx, m.fromGy)
                val bx = IsoMath.worldX(m.toGx, m.toGy); val by = IsoMath.worldY(m.toGx, m.toGy)
                drawIsoMarchAvatar(p, ax + (bx - ax) * t, ay + (by - ay) * t, bx - ax, by - ay, m.color)
            }
        }
        val dec = frame.decals
        var nextDecal = 0
        fun drawDecalsUpTo(depth: Float) {
            if (dec == null) return
            val order = dec.drawOrder
            while (nextDecal < order.size && dec.depth(order[nextDecal]) + 0.5f <= depth) {
                val i = order[nextDecal++]
                val dx = dec.gx[i]; val dy = dec.gy[i]
                if (dx < x0 - 2 || dx > x1 + 6 || dy < y0 - 2 || dy > y1 + 6) continue
                val art = frame.decalArt.getOrNull(dec.sprite[i]) ?: continue
                val dw = dec.width[i]; val dh = dw * art.height / art.width
                val ay = RealmDecals.anchorY(dec.sprite[i])
                val wx = IsoMath.worldX(dx, dy); val wy = IsoMath.worldY(dx, dy)
                drawImage(art, IntOffset.Zero, IntSize(art.width, art.height), IntOffset((wx - dw / 2).toInt(), (wy - dh * ay).toInt()),
                    IntSize(dw.toInt(), dh.toInt()), filterQuality = FilterQuality.Low)
            }
        }
        if (tier != LodTier.STRATEGIC) {
            val order = scene.drawOrder
            for (oi in order.indices) {
                val i = order[oi]
                val gx = scene.gx[i]; val gy = scene.gy[i]; val n = scene.size[i]
                drawDecalsUpTo(scene.depth[i].toFloat())
                drawMarchesUpTo(scene.depth[i].toFloat())
                if (gx + n < x0 || gx > x1 || gy + n < y0 || gy > y1) continue
                val v = vis[i]
                val art = v.sprite?.let { frame.sprites[it] }
                if (art != null) { drawEntitySprite(painter, art, scene.kinds[i], gx, gy, n, v, pulse); continue }
                when (scene.kinds[i]) {
                    EntityKind.RESOURCE -> drawIsoMine(p, gx, gy, v.main, v.has(EntityVisual.DEPLETED))
                    EntityKind.MONSTER -> drawIsoMonster(p, gx, gy, v.main, bob)
                    EntityKind.CITY -> drawIsoCity(p, gx, gy, v.main, v.accent, v.n1, v.has(EntityVisual.SHIELD), v.has(EntityVisual.MINE))
                    EntityKind.FORTRESS -> drawIsoFortress(p, gx, gy, v.main, if (v.hp < 0f) 1f else v.hp, v.has(EntityVisual.BESIEGED), pulse)
                    EntityKind.CAMP -> drawIsoCamp(p, gx, gy, v.main, v.has(EntityVisual.ARRIVING))
                    EntityKind.BOSS, EntityKind.DRAGON -> drawIsoBoss(painter, gx, gy, v.main, v.accent, pulse, aggro = true)
                    EntityKind.LANDMARK, EntityKind.BASTION, EntityKind.CITADEL ->
                        drawIsoLandmark(p, gx, gy, v.main, v.accent, v.n1.toFloat(), if (v.has(EntityVisual.ALLY) || v.has(EntityVisual.MINE)) v.accent else null)
                }
            }
            drawDecalsUpTo(Float.MAX_VALUE)
        }
        drawMarchesUpTo(Float.MAX_VALUE)
        frame.ghost?.let { drawTeleportGhost(frame, it, px, pulse) }
        // 5. fog of war: a later part
    }

    // 6. strategic pins (fixed dp, screen space)
    if (tier == LodTier.STRATEGIC) {
        for (i in scene.drawOrder) {
            val v = vis[i]; val glyph = v.pin ?: continue
            val n = scene.size[i]
            val sx = footCx(scene.gx[i], scene.gy[i], n) * s + ox; val sy = footCy(scene.gx[i], scene.gy[i], n) * s + oy
            if (sx < -60f || sy < -60f || sx > w + 60f || sy > h + 90f) continue
            val dp = when { glyph == PinGlyph.THRONE -> ISO_MAP_CONFIG.PIN_THRONE_DP; v.has(EntityVisual.MINE) -> ISO_MAP_CONFIG.PIN_BIG_DP; glyph == PinGlyph.CITY -> ISO_MAP_CONFIG.PIN_SMALL_DP; else -> ISO_MAP_CONFIG.PIN_DP }
            drawStrategicPin(p, Offset(sx, sy), dp * density, v.main, glyph, highlight = i == frame.selected || v.has(EntityVisual.MINE))
        }
        frame.marches.forEach { m ->
            val t = ((nowMs - m.startMs).toFloat() / (m.endMs - m.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
            val gxF = m.fromGx + (m.toGx - m.fromGx) * t; val gyF = m.fromGy + (m.toGy - m.fromGy) * t
            val sx = IsoMath.worldX(gxF, gyF) * s + ox; val sy = IsoMath.worldY(gxF, gyF) * s + oy
            drawMarchTriangle(p, Offset(sx, sy), IsoMath.worldX(m.toGx - m.fromGx, m.toGy - m.fromGy), IsoMath.worldY(m.toGx - m.fromGx, m.toGy - m.fromGy),
                7f * density, m.color)
        }
    }

    // 7. labels, HP bars and timers (screen space, crisp)
    for (i in scene.drawOrder) {
        val v = vis[i]; val kind = scene.kinds[i]
        val show = when (tier) {
            LodTier.TACTICAL -> true
            LodTier.FIELD -> kind != EntityKind.RESOURCE
            LodTier.STRATEGIC -> v.has(EntityVisual.MAJOR) || v.has(EntityVisual.MINE)
        }
        if (!show) continue
        val n = scene.size[i]; val gx = scene.gx[i]; val gy = scene.gy[i]
        // under the footprint's front (south) vertex
        val sx = IsoMath.worldX((gx + n).toFloat(), (gy + n).toFloat()) * s + ox
        val sy = IsoMath.worldY((gx + n).toFloat(), (gy + n).toFloat()) * s + oy
        if (sx < -120f || sy < -60f || sx > w + 120f || sy > h + 40f) continue
        val below = if (tier == LodTier.STRATEGIC) 4f * density else -6f * density
        when {
            kind == EntityKind.CITY && v.label != null ->
                drawCastlePlate(measurer, v.label, v.level.toLong(), v.main, Offset(sx, sy + below), emphasize = v.has(EntityVisual.MINE))
            v.label != null -> {
                drawMapLabel(measurer, v.label, Offset(sx, sy + below), if (v.has(EntityVisual.MINE)) Color(0xFFF2C14E) else Color(0xFFF3E9D2))
                if (tier == LodTier.TACTICAL && v.hp >= 0f) {
                    val bw = n * ISO_MAP_CONFIG.HALF_W * s * 1.1f
                    val top = IsoMath.worldY(gx.toFloat(), gy.toFloat()) * s + oy
                    drawSegmentedBar(Offset(sx, top - 14f * density), bw.coerceAtLeast(60f * density), v.hp, kind == EntityKind.FORTRESS)
                }
            }
            v.tag != null && tier != LodTier.STRATEGIC -> {
                drawLevelTag(p, measurer, v.level, v.tag, Offset(sx, sy + below), if (v.has(EntityVisual.LOCKED)) Color(0xFF9A948A) else v.tagColor)
                if (tier == LodTier.TACTICAL && v.hp >= 0f) {
                    val bw = n * ISO_MAP_CONFIG.HALF_W * s * 1.1f
                    val top = IsoMath.worldY(gx.toFloat(), gy.toFloat()) * s + oy
                    drawSegmentedBar(Offset(sx, top - 14f * density), bw.coerceAtLeast(60f * density), v.hp, false)
                }
            }
            v.pill != null && tier != LodTier.STRATEGIC ->
                drawMapLabel(measurer, v.pill, Offset(sx, sy + below), if (v.has(EntityVisual.LOCKED)) Color(0xFF8C8578) else Color(0xFFF3E9D2))
        }
    }
    if (tier == LodTier.TACTICAL) frame.marches.forEach { m ->
        if (!m.timed) return@forEach
        val left = ((m.endMs - nowMs) / 1000L).coerceAtLeast(0L)
        val t = ((nowMs - m.startMs).toFloat() / (m.endMs - m.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
        val gxF = m.fromGx + (m.toGx - m.fromGx) * t; val gyF = m.fromGy + (m.toGy - m.fromGy) * t
        val sx = IsoMath.worldX(gxF, gyF) * s + ox; val sy = IsoMath.worldY(gxF, gyF) * s + oy
        drawMapLabel(measurer, mmss(left), Offset(sx, sy - 52f * density), m.color)
    }
}

/** MM:SS for march timers. */
fun mmss(seconds: Long): String {
    val m = seconds / 60; val s = seconds % 60
    return (if (m < 10) "0$m" else "$m") + ":" + (if (s < 10) "0$s" else "$s")
}

/** A wide HP bar split into 10 segments (bosses), or a walls bar (fortresses). */
fun DrawScope.drawSegmentedBar(center: Offset, width: Float, fraction: Float, walls: Boolean) {
    val h = (width * 0.07f).coerceIn(5f, 12f)
    val left = center.x - width / 2f; val top = center.y - h / 2f
    drawRect(Color(0xCC000000), Offset(left - 2f, top - 2f), androidx.compose.ui.geometry.Size(width + 4f, h + 4f))
    drawRect(Color(0xFF3A0D0D), Offset(left, top), androidx.compose.ui.geometry.Size(width, h))
    val f = fraction.coerceIn(0f, 1f)
    if (f > 0f) drawRect(if (walls) Color(0xFFB8B2A6) else Color(0xFFE53935), Offset(left, top), androidx.compose.ui.geometry.Size(width * f, h))
    if (!walls) for (k in 1 until 10) {
        val x = left + width * k / 10f
        drawLine(Color(0xAA000000), Offset(x, top), Offset(x, top + h), 1.5f)
    }
    drawRect(Color(0xFFF2C14E).copy(alpha = 0.7f), Offset(left, top), androidx.compose.ui.geometry.Size(width, h), style = Stroke(1f))
}

/** Screen anchor of entity [i]'s strategic pin point (the footprint centre). */
fun pinPoint(scene: RealmScene, i: Int, camera: IsoCamera, w: Float, h: Float, density: Float): Offset {
    val n = scene.size[i]
    return Offset(camera.screenX(footCx(scene.gx[i], scene.gy[i], n), w, density), camera.screenY(footCy(scene.gx[i], scene.gy[i], n), h, density))
}

/** Which entity a tap at (tx, ty) hits: the tile's footprint at close zoom, the nearest pin within reach when strategic. */
fun pickEntity(frame: RealmFrame, camera: IsoCamera, w: Float, h: Float, density: Float, tx: Float, ty: Float): Int {
    if (LodTier.of(camera.zoom) == LodTier.STRATEGIC) {
        var best = -1; var bestD = Float.MAX_VALUE
        val reach = 30f * density
        for (i in 0 until frame.scene.count) {
            if (frame.visuals[i].pin == null) continue
            val pt = pinPoint(frame.scene, i, camera, w, h, density)
            val dx = pt.x - tx; val dy = pt.y - ISO_MAP_CONFIG.PIN_DP * density * 0.85f - ty
            val d = dx * dx + dy * dy
            if (d < bestD) { bestD = d; best = i }
        }
        return if (bestD <= reach * reach) best else -1
    }
    val wp = camera.screenToWorld(tx, ty, w, h, density)
    val (gx, gy) = IsoMath.worldToGrid(wp.x, wp.y)
    return frame.scene.pick(frame.grid, gx, gy)
}

/**
 * A painted entity standing on its footprint: a soft ground shadow, the art with its ground point at the footprint's
 * centre, and the touches that say whose it is (your ring, an ally ring, a shield, a pennant, a siege glow).
 */
fun DrawScope.drawEntitySprite(painter: IsoPainter, art: ImageBitmap, kind: EntityKind, gx: Int, gy: Int, n: Int, v: EntityVisual, pulse: Float) {
    val cx = footCx(gx, gy, n); val cy = footCy(gx, gy, n)
    val r = n * ISO_MAP_CONFIG.HALF_W
    if (v.has(EntityVisual.MINE)) drawIsoRing(cx, cy, r * 1.25f, Color(0x55F2C14E))
    else if (kind == EntityKind.CITY && v.has(EntityVisual.ALLY)) drawIsoRing(cx, cy, r * 1.2f, Color(0x4D3D6FD9))
    if (kind == EntityKind.BOSS || kind == EntityKind.DRAGON) {
        drawIsoRing(cx, cy, r * (1.05f + 0.08f * pulse), v.main.copy(alpha = 0.16f))
        drawIsoRing(cx, cy, r * (1.05f + 0.08f * pulse), v.accent.copy(alpha = 0.8f - 0.4f * pulse), 5f, painter.runeDash)
    }
    if (v.has(EntityVisual.BESIEGED)) drawIsoRing(cx, cy, r * (1.2f + pulse * 0.3f), Color(0xFFE0402A).copy(alpha = 0.6f * (1f - pulse)), 4f)
    drawIsoRing(cx, cy + 4f, v.spriteW * 0.36f, Color(0x2E000000))
    val dw = v.spriteW; val dh = dw * art.height / art.width
    val left = cx - dw / 2; val top = cy - dh * v.anchorY
    val alpha = when { v.has(EntityVisual.LOCKED) -> 0.6f; v.has(EntityVisual.ARRIVING) -> 0.55f; else -> 1f }
    drawImage(art, IntOffset.Zero, IntSize(art.width, art.height), IntOffset(left.toInt(), top.toInt()), IntSize(dw.toInt(), dh.toInt()),
        alpha = alpha, filterQuality = FilterQuality.Low)
    when (kind) {
        EntityKind.CITY, EntityKind.FORTRESS, EntityKind.CAMP ->
            drawPennant(Offset(cx + dw * 0.08f, top + dh * 0.16f), dw * 0.16f, if (kind == EntityKind.CITY && !v.has(EntityVisual.MINE)) v.main else v.main)
        EntityKind.LANDMARK, EntityKind.CITADEL -> if (v.has(EntityVisual.ALLY)) drawPennant(Offset(cx + dw * 0.3f, top + dh * 0.3f), dw * 0.14f, v.accent)
        else -> {}
    }
    if (v.has(EntityVisual.SHIELD)) {
        val sr = dw * 0.55f
        drawOval(Color(0x3363B8FF), Offset(cx - sr, cy - sr * 1.15f), Size(sr * 2f, sr * 1.45f))
        drawOval(Color(0xAA9AD4FF), Offset(cx - sr, cy - sr * 1.15f), Size(sr * 2f, sr * 1.45f), style = Stroke(4f))
    }
}

/** "[shield 14] Orc": a steel level shield and the name in gold with a dark outline (screen px). */
fun DrawScope.drawLevelTag(p: Path, measurer: TextMeasurer, level: Int, name: String, anchor: Offset, nameColor: Color) {
    val d = density
    val lv = measurer.measure(androidx.compose.ui.text.AnnotatedString(level.toString()),
        androidx.compose.ui.text.TextStyle(color = Color(0xFFEDEFF2), fontSize = 10.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
    val nm = measurer.measure(androidx.compose.ui.text.AnnotatedString(name),
        androidx.compose.ui.text.TextStyle(color = nameColor, fontSize = 11.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            shadow = androidx.compose.ui.graphics.Shadow(Color.Black, Offset(0f, 1f * d), 3f * d)))
    val sh = 22f * d; val sw = 20f * d
    val total = sw + 3f * d + nm.size.width
    val left = anchor.x - total / 2; val top = anchor.y
    // shield: flat top, pointed bottom, steel blue with a light rim
    p.reset()
    p.moveTo(left, top); p.lineTo(left + sw, top); p.lineTo(left + sw, top + sh * 0.62f); p.lineTo(left + sw / 2, top + sh); p.lineTo(left, top + sh * 0.62f); p.close()
    drawPath(p, Color(0xFF2E3B52))
    drawPath(p, Color(0xFF9FB0C8), style = Stroke(1.5f * d))
    drawText(lv, topLeft = Offset(left + (sw - lv.size.width) / 2, top + (sh * 0.8f - lv.size.height) / 2))
    drawText(nm, topLeft = Offset(left + sw + 3f * d, top + (sh * 0.8f - nm.size.height) / 2))
}
