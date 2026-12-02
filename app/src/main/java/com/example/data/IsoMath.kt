package com.example.data

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** A point in isometric world units. */
data class IsoPoint(val x: Float, val y: Float)

/** Pure 2:1 isometric math (part 100). */
object IsoMath {
    private const val HW = ISO_MAP_CONFIG.HALF_W
    private const val HH = ISO_MAP_CONFIG.HALF_H

    /** Grid → world: the top (north) vertex of tile (gx, gy); fractions move inside the tile. */
    fun worldX(gx: Float, gy: Float): Float = (gx - gy) * HW
    fun worldY(gx: Float, gy: Float): Float = (gx + gy) * HH
    fun gridToWorld(gx: Float, gy: Float): IsoPoint = IsoPoint(worldX(gx, gy), worldY(gx, gy))

    /** World → fractional grid (exact inverse of [gridToWorld]). */
    fun gridXOf(wx: Float, wy: Float): Float = (wx / HW + wy / HH) / 2f
    fun gridYOf(wx: Float, wy: Float): Float = (wy / HH - wx / HW) / 2f
    fun worldToGridF(wx: Float, wy: Float): Pair<Float, Float> = gridXOf(wx, wy) to gridYOf(wx, wy)

    /** World → the tile whose diamond contains the point (never a rectangular bounding box). */
    fun worldToGrid(wx: Float, wy: Float): Pair<Int, Int> = floor(gridXOf(wx, wy)).toInt() to floor(gridYOf(wx, wy)).toInt()

    /** All tiles an N x N entity anchored at its top tile (gx, gy) covers. */
    fun getFootprintTiles(gx: Int, gy: Int, size: Int): List<Pair<Int, Int>> =
        (0 until size).flatMap { dx -> (0 until size).map { dy -> (gx + dx) to (gy + dy) } }

    /** The footprint's south (front) vertex: where a body's front edge stands. */
    fun getEntityBottomWorldPos(gx: Int, gy: Int, size: Int): IsoPoint = gridToWorld((gx + size).toFloat(), (gy + size).toFloat())

    /** The footprint's centre on the ground. */
    fun getEntityCenterWorldPos(gx: Int, gy: Int, size: Int): IsoPoint = gridToWorld(gx + size / 2f, gy + size / 2f)

    /** Y-sort key: the footprint's front (south) corner, bottomWorldY = (gx + N + gy + N) * HALF_H. Bigger draws later. */
    fun depthKey(gx: Int, gy: Int, size: Int): Int = (gx + size) + (gy + size)
    fun bottomWorldY(gx: Int, gy: Int, size: Int): Float = depthKey(gx, gy, size) * HH

    /** Semi-axes (world units) of a flat ground ring of [radiusTiles]: 2:1, never 1:1. */
    fun groundEllipse(radiusTiles: Float): Pair<Float, Float> {
        val rx = radiusTiles * HW * 1.4142135f
        return rx to rx / 2f
    }

    /** Where an N x N footprint is anchored for an entity standing at square (x, y): odd sizes are centred on it. */
    fun anchorFor(x: Int, size: Int): Int = if (size % 2 == 1) x - size / 2 else x
}

/**
 * The camera: [centerX], [centerY] in world units at the middle of the screen, and [zoom].
 * Screen px = (world - center) * scale + screen centre, where scale = zoom * density * DP_PER_UNIT.
 */
data class IsoCamera(val centerX: Float, val centerY: Float, val zoom: Float = ISO_MAP_CONFIG.DEFAULT_ZOOM) {

    fun scale(density: Float): Float = zoom * density * ISO_MAP_CONFIG.DP_PER_UNIT

    /** Allocation-free projection for draw loops. */
    fun screenX(wx: Float, w: Float, density: Float): Float = (wx - centerX) * scale(density) + w / 2f
    fun screenY(wy: Float, h: Float, density: Float): Float = (wy - centerY) * scale(density) + h / 2f

    fun worldToScreen(wx: Float, wy: Float, w: Float, h: Float, density: Float): Pair<Float, Float> =
        screenX(wx, w, density) to screenY(wy, h, density)

    fun screenToWorld(sx: Float, sy: Float, w: Float, h: Float, density: Float): IsoPoint {
        val s = scale(density)
        return IsoPoint((sx - w / 2f) / s + centerX, (sy - h / 2f) / s + centerY)
    }

    /** Zoom by [factor] keeping the world point under (sx, sy) fixed: pinch-centred zoom. */
    fun zoomAround(factor: Float, sx: Float, sy: Float, w: Float, h: Float, density: Float): IsoCamera {
        val under = screenToWorld(sx, sy, w, h, density)
        val nz = (zoom * factor).coerceIn(ISO_MAP_CONFIG.MIN_ZOOM, ISO_MAP_CONFIG.MAX_ZOOM)
        val ns = nz * density * ISO_MAP_CONFIG.DP_PER_UNIT
        return IsoCamera(under.x - (sx - w / 2f) / ns, under.y - (sy - h / 2f) / ns, nz)
    }

    /** Move by a screen-pixel drag. */
    fun panBy(dx: Float, dy: Float, density: Float): IsoCamera {
        val s = scale(density)
        return copy(centerX = centerX - dx / s, centerY = centerY - dy / s)
    }

    /** Keep the centre inside the realm's diamond (plus a small margin), so you never pan into the void. */
    fun clamped(): IsoCamera {
        val m = ISO_MAP_CONFIG.PAN_MARGIN; val n = ISO_MAP_CONFIG.GRID_SIZE.toFloat()
        val gx = IsoMath.gridXOf(centerX, centerY).coerceIn(-m, n + m)
        val gy = IsoMath.gridYOf(centerX, centerY).coerceIn(-m, n + m)
        return copy(centerX = IsoMath.worldX(gx, gy), centerY = IsoMath.worldY(gx, gy))
    }

    /** The visible tile window [minGx, maxGx, minGy, maxGy], padded and clamped to the grid; writes into [out]. */
    fun visibleGrid(w: Float, h: Float, density: Float, out: IntArray = IntArray(4)): IntArray {
        val s = scale(density)
        var x0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
        for (i in 0 until 4) {
            val wx = ((if (i % 2 == 0) 0f else w) - w / 2f) / s + centerX
            val wy = ((if (i < 2) 0f else h) - h / 2f) / s + centerY
            val gx = IsoMath.gridXOf(wx, wy); val gy = IsoMath.gridYOf(wx, wy)
            x0 = min(x0, gx); x1 = max(x1, gx); y0 = min(y0, gy); y1 = max(y1, gy)
        }
        val pad = ISO_MAP_CONFIG.CULL_PADDING; val last = ISO_MAP_CONFIG.GRID_SIZE - 1
        out[0] = (floor(x0).toInt() - pad).coerceIn(0, last); out[1] = (floor(x1).toInt() + pad).coerceIn(0, last)
        out[2] = (floor(y0).toInt() - pad).coerceIn(0, last); out[3] = (floor(y1).toInt() + pad).coerceIn(0, last)
        return out
    }

    companion object {
        /** A camera looking at grid point (gx, gy). */
        fun lookingAt(gx: Float, gy: Float, zoom: Float = ISO_MAP_CONFIG.DEFAULT_ZOOM): IsoCamera =
            IsoCamera(IsoMath.worldX(gx, gy), IsoMath.worldY(gx, gy), zoom)
    }
}
