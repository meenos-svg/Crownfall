package com.example.ui

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.data.DecalSet
import com.example.data.ISO_MAP_CONFIG
import com.example.data.IsoMath
import com.example.data.RealmDecals
import com.example.data.RealmTiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.math.floor

/**
 * The painted realm ground (part 101): tileable textures (assets/mapground) blended per pixel by terrain, with wavy
 * organic edges and sandy shores. Baked off the main thread into 15 x 15-tile chunks for close zoom and one whole-realm
 * bitmap (scenery painted in) for far zoom.
 */
class GroundTextures(val size: Int, val px: Array<IntArray>) {
    companion object {
        const val DIRT = 0; const val SAND = 1; const val WATER = 2; const val LAVA = 3; const val SAVANNA = 4; const val GRASS = 5
        private val NAMES = listOf("dirt", "sand", "water", "lava", "savanna", "grass")

        fun load(assets: AssetManager, size: Int = 512): GroundTextures? = runCatching {
            GroundTextures(size, Array(NAMES.size) { i ->
                val src = assets.open("mapground/tex_${NAMES[i]}.webp").use { BitmapFactory.decodeStream(it) }!!
                val b = if (src.width == size) src else Bitmap.createScaledBitmap(src, size, size, true)
                IntArray(size * size).also { b.getPixels(it, 0, size, 0, 0, size, size) }
            })
        }.getOrNull()
    }

    /** A smaller copy for the far-zoom bake (less shimmer). */
    fun scaled(to: Int): GroundTextures = GroundTextures(to, Array(px.size) { i ->
        val b = Bitmap.createBitmap(px[i], size, size, Bitmap.Config.ARGB_8888)
        val s = Bitmap.createScaledBitmap(b, to, to, true)
        IntArray(to * to).also { s.getPixels(it, 0, to, 0, 0, to, to) }
    })
}

object GroundBaker {
    /** World units one texture repeat covers (4 tiles wide). */
    const val TEX_WORLD = 512f
    /** Chunk: 15 x 15 tiles; its bounding box is 1920 x 960 world units. */
    const val CHUNK = 15
    const val CHUNK_W = CHUNK * ISO_MAP_CONFIG.TILE_WIDTH
    const val CHUNK_H = CHUNK * ISO_MAP_CONFIG.TILE_HEIGHT
    /** Chunk bitmap px per world unit (48 px a tile). */
    const val CHUNK_PX = 0.375f
    /** Whole-realm bitmap px per world unit (10 px a tile). */
    const val FAR_PX = 10f / ISO_MAP_CONFIG.TILE_WIDTH
    const val CHUNKS = ISO_MAP_CONFIG.GRID_SIZE / CHUNK

    private fun texOf(t: Int): Int = when (t) {
        ISO_MAP_CONFIG.T_GRASS -> GroundTextures.SAVANNA
        ISO_MAP_CONFIG.T_MEADOW, ISO_MAP_CONFIG.T_FOREST -> GroundTextures.GRASS
        ISO_MAP_CONFIG.T_DIRT, ISO_MAP_CONFIG.T_ROCK -> GroundTextures.DIRT
        ISO_MAP_CONFIG.T_SNOW -> GroundTextures.SAND
        ISO_MAP_CONFIG.T_WATER -> GroundTextures.WATER
        ISO_MAP_CONFIG.T_LAVA -> GroundTextures.LAVA
        ISO_MAP_CONFIG.T_MARSH -> GroundTextures.DIRT
        else -> GroundTextures.SAVANNA
    }
    /** Brightness per terrain (forest floor darker, rock greyer, snow lighter), x256. */
    private fun tintOf(t: Int): Int = when (t) {
        ISO_MAP_CONFIG.T_FOREST -> 205; ISO_MAP_CONFIG.T_ROCK -> 215; ISO_MAP_CONFIG.T_SNOW -> 290
        ISO_MAP_CONFIG.T_MARSH -> 92            // the Black Soil: dark, dead earth
        else -> 256
    }

    private fun hash(x: Int, y: Int): Int {
        var h = x * 374761393 + y * 668265263
        h = (h xor (h ushr 13)) * 1274126177
        return h xor (h ushr 16)
    }
    /** Smooth value noise 0..1. */
    private fun noise(x: Float, y: Float): Float {
        val xi = floor(x).toInt(); val yi = floor(y).toInt()
        val fx = x - xi; val fy = y - yi
        val u = fx * fx * (3 - 2 * fx); val v = fy * fy * (3 - 2 * fy)
        fun h(a: Int, b: Int) = (hash(a, b) and 0xffff) / 65535f
        val a = h(xi, yi) + (h(xi + 1, yi) - h(xi, yi)) * u
        val b = h(xi, yi + 1) + (h(xi + 1, yi + 1) - h(xi, yi + 1)) * u
        return a + (b - a) * v
    }

    /**
     * Fill [out] (w x h, row by row) with the ground for the world rectangle starting at (x0, y0), [unitsPerPx] world
     * units a pixel. The 4 nearest tile centres are blended (weights sharpened, centres wobbled by noise), so edges
     * between terrains are soft and wavy, never diamond steps. Land touching water turns to sand.
     */
    fun bake(tiles: RealmTiles, tex: GroundTextures, x0: Float, y0: Float, unitsPerPx: Float, w: Int, h: Int, out: IntArray) {
        val n = ISO_MAP_CONFIG.GRID_SIZE; val ts = tex.size; val texK = ts / TEX_WORLD
        val ct = IntArray(4); val wt = FloatArray(4)
        for (py in 0 until h) {
            val wy = y0 + (py + 0.5f) * unitsPerPx
            for (px in 0 until w) {
                val wx = x0 + (px + 0.5f) * unitsPerPx
                val gxF = IsoMath.gridXOf(wx, wy); val gyF = IsoMath.gridYOf(wx, wy)
                // texture coordinates: the ground plane seen at the map's angle (squashed 2:1)
                var tu = ((wx * texK).toInt() % ts); if (tu < 0) tu += ts
                var tv = ((wy * 2f * texK).toInt() % ts); if (tv < 0) tv += ts
                val ti = tv * ts + tu
                if (gxF < 0f || gyF < 0f || gxF >= n || gyF >= n) { out[py * w + px] = shade(tex.px[GroundTextures.WATER][ti], 170); continue }
                val u = gxF - 0.5f + (noise(gxF * 0.9f, gyF * 0.9f) - 0.5f) * 0.7f
                val v = gyF - 0.5f + (noise(gxF * 0.9f + 31.7f, gyF * 0.9f + 17.3f) - 0.5f) * 0.7f
                val i0 = floor(u).toInt(); val j0 = floor(v).toInt(); val fu = u - i0; val fv = v - j0
                var water = false; var land = false
                for (k in 0 until 4) {
                    val t = tiles.terrainAt(i0 + (k and 1), j0 + (k shr 1)); ct[k] = t
                    if (t == ISO_MAP_CONFIG.T_WATER) water = true else land = true
                    val a = if (k and 1 == 0) 1 - fu else fu; val b = if (k shr 1 == 0) 1 - fv else fv
                    val ww = a * b; wt[k] = ww * ww * ww
                }
                var r = 0f; var g = 0f; var b = 0f; var sum = 0f
                for (k in 0 until 4) {
                    var t = ct[k]
                    val texId = if (water && land && t != ISO_MAP_CONFIG.T_WATER && t != ISO_MAP_CONFIG.T_LAVA && t != ISO_MAP_CONFIG.T_ROCK)
                        GroundTextures.SAND else texOf(t)
                    val c = tex.px[texId][ti]; val tint = tintOf(t) / 256f; val ww = wt[k]
                    r += ((c shr 16) and 0xFF) * tint * ww; g += ((c shr 8) and 0xFF) * tint * ww; b += (c and 0xFF) * tint * ww; sum += ww
                }
                if (sum <= 0f) sum = 1f
                out[py * w + px] = (0xFF shl 24) or (clamp(r / sum) shl 16) or (clamp(g / sum) shl 8) or clamp(b / sum)
            }
        }
    }
    private fun clamp(v: Float): Int = v.toInt().coerceIn(0, 255)
    private fun shade(c: Int, k: Int): Int = (0xFF shl 24) or
        ((((c shr 16) and 0xFF) * k shr 8) shl 16) or ((((c shr 8) and 0xFF) * k shr 8) shl 8) or (((c and 0xFF) * k) shr 8)

    /** World x / y of chunk (cx, cy)'s bounding box. */
    fun chunkX(cx: Int, cy: Int): Float = (cx - cy - 1) * CHUNK * ISO_MAP_CONFIG.HALF_W
    fun chunkY(cx: Int, cy: Int): Float = (cx + cy) * CHUNK * ISO_MAP_CONFIG.HALF_H

    fun bakeChunk(tiles: RealmTiles, tex: GroundTextures, cx: Int, cy: Int): ImageBitmap {
        val w = (CHUNK_W * CHUNK_PX).toInt(); val h = (CHUNK_H * CHUNK_PX).toInt()
        val px = IntArray(w * h)
        bake(tiles, tex, chunkX(cx, cy), chunkY(cx, cy), 1f / CHUNK_PX, w, h, px)
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.RGB_565).asImageBitmap()
    }

    /** The whole realm, 10 px a tile, with its mountains and woods painted in (far zoom). */
    fun bakeFar(tiles: RealmTiles, tex: GroundTextures, decals: DecalSet?, decalArt: Map<Int, Bitmap>): ImageBitmap {
        val n = ISO_MAP_CONFIG.GRID_SIZE
        val w = (n * ISO_MAP_CONFIG.TILE_WIDTH * FAR_PX).toInt(); val h = (n * ISO_MAP_CONFIG.TILE_HEIGHT * FAR_PX).toInt()
        val px = IntArray(w * h)
        bake(tiles, tex, -n * ISO_MAP_CONFIG.HALF_W, 0f, 1f / FAR_PX, w, h, px)
        // a mutable bitmap: the scenery is painted onto it below (createBitmap(int[]) gives an immutable one)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.setPixels(px, 0, w, 0, 0, w, h)
        if (decals != null) {
            val c = android.graphics.Canvas(bmp); val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
            val dst = android.graphics.RectF()
            for (i in decals.drawOrder) {
                val art = decalArt[decals.sprite[i]] ?: continue
                if (decals.sprite[i] >= 12) continue                // little plants don't show this far out
                val dw = decals.width[i] * FAR_PX; val dh = dw * art.height / art.width
                val x = (IsoMath.worldX(decals.gx[i], decals.gy[i]) + n * ISO_MAP_CONFIG.HALF_W) * FAR_PX
                val y = IsoMath.worldY(decals.gx[i], decals.gy[i]) * FAR_PX
                val ay = RealmDecals.anchorY(decals.sprite[i])
                dst.set(x - dw / 2, y - dh * ay, x + dw / 2, y + dh * (1 - ay))
                c.drawBitmap(art, null, dst, paint)
            }
        }
        return bmp.copy(Bitmap.Config.RGB_565, false).asImageBitmap()
    }
}

/**
 * Close-zoom ground chunks, baked on demand (two at a time) and kept in a small LRU. [version] ticks when a chunk
 * arrives so the map redraws.
 */
class GroundChunkCache(private val tiles: RealmTiles, private val tex: GroundTextures, private val scope: CoroutineScope,
                       private val capacity: Int = 48) {
    val version = mutableIntStateOf(0)
    private val ready = object : LinkedHashMap<Int, ImageBitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ImageBitmap>?) = size > capacity
    }
    private val pending = HashSet<Int>()
    private val gate = Semaphore(2)

    /** The chunk if baked; otherwise starts baking it and returns null (draw the far map under it meanwhile). */
    fun get(cx: Int, cy: Int): ImageBitmap? {
        val key = cy * GroundBaker.CHUNKS + cx
        synchronized(ready) { ready[key]?.let { return it } }
        synchronized(pending) { if (!pending.add(key)) return null }
        scope.launch(Dispatchers.Default) {
            // a chunk that fails to bake is simply left out: the far map shows under it
            val bmp = runCatching { gate.withPermit { GroundBaker.bakeChunk(tiles, tex, cx, cy) } }.getOrNull()
            if (bmp != null) synchronized(ready) { ready[key] = bmp }
            if (bmp != null) synchronized(pending) { pending.remove(key) }   // a failed one stays "pending": no retry every frame
            version.intValue++
        }
        return null
    }
}
