package com.example.data

import com.example.data.ISO_MAP_CONFIG.GRID_SIZE
import com.example.data.ISO_MAP_CONFIG.TILE_COUNT
import com.example.data.ISO_MAP_CONFIG.tileIndex
import kotlin.random.Random

/**
 * The realm map's per-tile state in flat primitive arrays (part 100): 300 x 300 = 90,000 cells, index = gy * 300 + gx.
 *  - [terrain]: terrain code per tile (assets/realms/<realm>/terrain.bin); 8 and up blocks spawning and building.
 *  - [occupancy]: the entity index standing on each tile, or -1. Every tile of an N x N footprint points at its
 *    entity, so a tap on any covered tile finds the castle or boss.
 *  - [territory]: the alliance slot owning each tile, or -1.
 */
class RealmTiles(val terrain: ByteArray = ByteArray(TILE_COUNT)) {
    init { require(terrain.size == TILE_COUNT) { "terrain must have $TILE_COUNT cells" } }

    val occupancy = IntArray(TILE_COUNT) { -1 }
    val territory = IntArray(TILE_COUNT) { -1 }

    fun terrainAt(gx: Int, gy: Int): Int = if (ISO_MAP_CONFIG.inGrid(gx, gy)) terrain[tileIndex(gx, gy)].toInt() else ISO_MAP_CONFIG.T_WATER
    fun isBlocked(gx: Int, gy: Int): Boolean = terrainAt(gx, gy) >= ISO_MAP_CONFIG.T_BLOCKED_FROM

    fun entityAt(gx: Int, gy: Int): Int = if (ISO_MAP_CONFIG.inGrid(gx, gy)) occupancy[tileIndex(gx, gy)] else -1
    fun ownerAt(gx: Int, gy: Int): Int = if (ISO_MAP_CONFIG.inGrid(gx, gy)) territory[tileIndex(gx, gy)] else -1

    /** True when every footprint tile (plus [ring] tiles around it) is on the grid, open ground and unoccupied. */
    fun isFree(gx: Int, gy: Int, size: Int, ring: Int = 0): Boolean {
        for (y in gy until gy + size) for (x in gx until gx + size) {
            if (!ISO_MAP_CONFIG.inGrid(x, y) || isBlocked(x, y)) return false
        }
        for (y in gy - ring until gy + size + ring) for (x in gx - ring until gx + size + ring) {
            if (entityAt(x, y) >= 0) return false
        }
        return true
    }

    /** Marks the footprint if it [isFree]; returns false (and marks nothing) otherwise. */
    fun place(id: Int, gx: Int, gy: Int, size: Int, ring: Int = 0): Boolean {
        if (!isFree(gx, gy, size, ring)) return false
        force(id, gx, gy, size); return true
    }

    /** Marks the footprint even over other entities (later calls win shared tiles). */
    fun force(id: Int, gx: Int, gy: Int, size: Int) {
        for (y in gy until gy + size) for (x in gx until gx + size) if (ISO_MAP_CONFIG.inGrid(x, y)) occupancy[tileIndex(x, y)] = id
    }

    fun clearOccupancy() = occupancy.fill(-1)
    fun clearTerritory() = territory.fill(-1)

    /** Claims a (2r+1)-square around (cx, cy) for [slot]; tiles someone else already owns stay theirs. */
    fun claim(slot: Int, cx: Int, cy: Int, r: Int) {
        for (y in (cy - r).coerceAtLeast(0)..(cy + r).coerceAtMost(GRID_SIZE - 1))
            for (x in (cx - r).coerceAtLeast(0)..(cx + r).coerceAtMost(GRID_SIZE - 1)) {
                val i = tileIndex(x, y); if (territory[i] < 0) territory[i] = slot
            }
    }

    /** The perimeter of [slot]'s land: for each owned tile, which of its 4 edges border someone else (bit flags). */
    fun edgeMask(gx: Int, gy: Int): Int {
        val o = ownerAt(gx, gy); if (o < 0) return 0
        var m = 0
        if (ownerAt(gx, gy - 1) != o) m = m or EDGE_TOP_RIGHT
        if (ownerAt(gx + 1, gy) != o) m = m or EDGE_BOTTOM_RIGHT
        if (ownerAt(gx, gy + 1) != o) m = m or EDGE_BOTTOM_LEFT
        if (ownerAt(gx - 1, gy) != o) m = m or EDGE_TOP_LEFT
        return m
    }

    companion object {
        const val EDGE_TOP_RIGHT = 1
        const val EDGE_BOTTOM_RIGHT = 2
        const val EDGE_BOTTOM_LEFT = 4
        const val EDGE_TOP_LEFT = 8

        /** Loads terrain.bin bytes, falling back to open grass with a sea edge when missing or the wrong size. */
        fun fromTerrain(bytes: ByteArray?): RealmTiles {
            if (bytes != null && bytes.size == TILE_COUNT) return RealmTiles(bytes)
            val t = ByteArray(TILE_COUNT)
            for (y in 0 until GRID_SIZE) for (x in 0 until GRID_SIZE) {
                val edge = x < 6 || y < 6 || x >= GRID_SIZE - 6 || y >= GRID_SIZE - 6
                t[tileIndex(x, y)] = (if (edge) ISO_MAP_CONFIG.T_WATER else ISO_MAP_CONFIG.T_GRASS).toByte()
            }
            return RealmTiles(t)
        }
    }
}

/** What stands on the map, with its footprint. */
enum class EntityKind(val footprint: ISO_MAP_CONFIG.Footprint) {
    RESOURCE(ISO_MAP_CONFIG.Footprint.RESOURCE),
    MONSTER(ISO_MAP_CONFIG.Footprint.MONSTER),
    CITY(ISO_MAP_CONFIG.Footprint.CITY),
    FORTRESS(ISO_MAP_CONFIG.Footprint.FORTRESS),
    CAMP(ISO_MAP_CONFIG.Footprint.FORTRESS),
    BOSS(ISO_MAP_CONFIG.Footprint.BOSS),
    DRAGON(ISO_MAP_CONFIG.Footprint.BOSS),
    LANDMARK(ISO_MAP_CONFIG.Footprint.LANDMARK),
    BASTION(ISO_MAP_CONFIG.Footprint.LANDMARK);

    val size: Int get() = footprint.size
    /** 1x1 things vanish in the strategic view. */
    val small: Boolean get() = size == 1
    /** Tie-break for shared tiles: bigger, more important things win taps. */
    val pickPriority: Int get() = ordinal
}

/**
 * The static entities of one realm view: anchors, footprints and a draw order pre-sorted by depth (front corner),
 * so the render loop never sorts or allocates. [ref] maps an entity back to the caller's own list.
 */
class RealmScene(val kinds: Array<EntityKind>, val gx: IntArray, val gy: IntArray, val ref: IntArray) {
    val count: Int get() = kinds.size
    val size = IntArray(kinds.size) { kinds[it].size }
    val depth = IntArray(kinds.size) { IsoMath.depthKey(gx[it], gy[it], size[it]) }

    /** Entity indices back-to-front (south corner ascending; ties: smaller first). */
    val drawOrder: IntArray = (0 until kinds.size).sortedWith(compareBy({ depth[it] }, { size[it] }, { gx[it] })).toIntArray()

    /** Writes every footprint into [grid]'s occupancy; important entities win shared tiles. */
    fun register(grid: RealmTiles) {
        grid.clearOccupancy()
        (0 until count).sortedBy { kinds[it].pickPriority }.forEach { i -> grid.force(i, gx[i], gy[i], size[i]) }
    }

    /** Index of the entity at (gx, gy) — or on one of the tiles just south of it, since tall bodies rise north. */
    fun pick(grid: RealmTiles, tx: Int, ty: Int): Int {
        for ((dx, dy) in PICK_PROBE) {
            val e = grid.entityAt(tx + dx, ty + dy); if (e >= 0) return e
        }
        return -1
    }

    companion object {
        /** The tapped tile first, then the tiles a tall body standing in front could cover. */
        private val PICK_PROBE = arrayOf(0 to 0, 1 to 1, 1 to 0, 0 to 1, 2 to 2, 2 to 1, 1 to 2)

        /** Build from (kind, square x, square y) triples; odd footprints are centred on the square, even ones start there. */
        fun of(items: List<Triple<EntityKind, Int, Int>>): RealmScene = RealmScene(
            kinds = Array(items.size) { items[it].first },
            gx = IntArray(items.size) { IsoMath.anchorFor(items[it].second, items[it].first.size) },
            gy = IntArray(items.size) { IsoMath.anchorFor(items[it].third, items[it].first.size) },
            ref = IntArray(items.size) { it }
        )
    }
}

/**
 * A realistic 300 x 300 demo realm for debug builds and the offline preview: three alliances with fortresses and
 * cities, a mountain pass, 3x3 bosses and sanctuaries, 1x1 mines and monsters, and a few marches.
 * Everything is placed with the same footprint rules as the server (part 100): open ground, no overlaps,
 * cities keep a 1-tile clearance ring.
 */
object RealmDemoSeeder {
    data class Placed(val kind: EntityKind, val x: Int, val y: Int, val owner: Int = -1, val level: Int = 1, val name: String = "")
    data class DemoMarch(val fromX: Int, val fromY: Int, val toX: Int, val toY: Int, val owner: Int, val progress: Float)
    class Demo(val grid: RealmTiles, val entities: List<Placed>, val marches: List<DemoMarch>, val allianceTags: List<String>)

    private val NAMES = listOf("Aldric", "Brienne", "Caspian", "Dagny", "Eamon", "Freya", "Gareth", "Hilde", "Ivo", "Jorun",
        "Kael", "Liora", "Magnus", "Nessa", "Osric", "Petra", "Quill", "Rowan", "Sigrid", "Tobin")

    fun seed(grid: RealmTiles = RealmTiles.fromTerrain(null), seed: Int = 100): Demo {
        val rnd = Random(seed)
        val out = ArrayList<Placed>()
        grid.clearOccupancy(); grid.clearTerritory()
        // a mountain range with one pass through it, if the realm is still blank there
        for (y in 40..260) for (x in 196..200) {
            if (y in 140..146) continue
            val i = tileIndex(x, y); if (grid.terrain[i] < ISO_MAP_CONFIG.T_BLOCKED_FROM) grid.terrain[i] = ISO_MAP_CONFIG.T_ROCK.toByte()
        }
        fun tryPlace(kind: EntityKind, x: Int, y: Int, owner: Int = -1, level: Int = 1, name: String = ""): Boolean {
            val s = kind.size; val ax = IsoMath.anchorFor(x, s); val ay = IsoMath.anchorFor(y, s)
            val ring = if (kind == EntityKind.CITY || kind == EntityKind.FORTRESS) ISO_MAP_CONFIG.CITY_CLEARANCE else 0
            if (!grid.place(out.size, ax, ay, s, ring)) return false
            out += Placed(kind, x, y, owner, level, name); return true
        }
        fun near(kind: EntityKind, cx: Int, cy: Int, spread: Int, owner: Int = -1, level: Int = 1, name: String = "") {
            repeat(60) {
                if (tryPlace(kind, cx + rnd.nextInt(-spread, spread + 1), cy + rnd.nextInt(-spread, spread + 1), owner, level, name)) return
            }
        }
        val tags = listOf("LION", "WOLF", "RAVN")
        val homes = listOf(80 to 90, 220 to 100, 120 to 220)
        // the pass's sanctuary and the realm's heart first: they're the landmarks everything else gives way to
        near(EntityKind.LANDMARK, 150, 150, 2, name = "Citadel")
        near(EntityKind.LANDMARK, 198, 143, 1, name = "Pass of Kings")
        homes.forEachIndexed { a, (hx, hy) ->
            near(EntityKind.FORTRESS, hx, hy, 3, owner = a, level = 3, name = "[${tags[a]}] Fortress")
            grid.claim(a, hx, hy, ISO_MAP_CONFIG.FORTRESS_TERRITORY_RADIUS)
            repeat(7) { near(EntityKind.CITY, hx, hy, 14, owner = a, level = 5 + rnd.nextInt(16), name = "[${tags[a]}] " + NAMES[rnd.nextInt(NAMES.size)]) }
        }
        repeat(6) { near(EntityKind.CITY, rnd.nextInt(30, 270), rnd.nextInt(30, 270), 10, level = 1 + rnd.nextInt(8), name = NAMES[rnd.nextInt(NAMES.size)]) }
        listOf(150 to 110, 100 to 160, 200 to 190).forEachIndexed { i, (x, y) -> near(EntityKind.BOSS, x, y, 6, level = 20 + i * 10, name = "Boss") }
        near(EntityKind.DRAGON, 160, 60, 8, level = 40, name = "Red Dragon")
        listOf(60 to 200, 240 to 230, 250 to 50, 40 to 40).forEach { (x, y) -> near(EntityKind.BASTION, x, y, 6, level = 10, name = "Bastion") }
        repeat(500) { tryPlace(EntityKind.RESOURCE, rnd.nextInt(8, 292), rnd.nextInt(8, 292), level = 1 + rnd.nextInt(6)) }
        repeat(700) { tryPlace(EntityKind.MONSTER, rnd.nextInt(8, 292), rnd.nextInt(8, 292), level = 1 + rnd.nextInt(30)) }
        val marches = ArrayList<DemoMarch>()
        val cities = out.filter { it.kind == EntityKind.CITY && it.owner >= 0 }
        val targets = out.filter { it.kind == EntityKind.MONSTER || it.kind == EntityKind.BOSS || it.kind == EntityKind.RESOURCE }
        repeat(8) {
            val c = cities[rnd.nextInt(cities.size)]
            val t = targets.minByOrNull { (it.x - c.x - rnd.nextInt(-30, 30)).let { d -> d * d } + (it.y - c.y).let { d -> d * d } } ?: return@repeat
            marches += DemoMarch(c.x, c.y, t.x, t.y, c.owner, rnd.nextFloat())
        }
        return Demo(grid, out, marches, tags)
    }
}
