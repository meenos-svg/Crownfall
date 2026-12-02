package com.example

import com.example.data.ISO_MAP_CONFIG
import com.example.data.IsoCamera
import com.example.data.IsoMath
import com.example.data.LodTier
import com.example.data.BlackSoil
import com.example.data.EntityKind
import com.example.data.RealmDecals
import com.example.data.RealmDemoSeeder
import com.example.data.RealmTiles
import com.example.data.RealmScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Part 100: 2:1 isometric projection, picking, footprints, camera and occupancy. */
class IsoMapTest {
    private val eps = 1e-3f

    @Test fun `projection is strict 2 to 1`() {
        val a = IsoMath.gridToWorld(0f, 0f); val b = IsoMath.gridToWorld(1f, 0f); val c = IsoMath.gridToWorld(0f, 1f)
        assertEquals(64f, b.x - a.x, eps); assertEquals(32f, b.y - a.y, eps)
        assertEquals(-64f, c.x - a.x, eps); assertEquals(32f, c.y - a.y, eps)
        // the tile's diamond: 128 wide, 64 tall
        val s = IsoMath.gridToWorld(1f, 1f)
        assertEquals(ISO_MAP_CONFIG.TILE_HEIGHT, s.y - a.y, eps); assertEquals(ISO_MAP_CONFIG.TILE_WIDTH, b.x - c.x, eps)
    }

    @Test fun `world to grid inverts grid to world`() {
        for ((gx, gy) in listOf(0f to 0f, 12.5f to 7.25f, 299f to 1f, 150f to 150f)) {
            val w = IsoMath.gridToWorld(gx, gy); val (x, y) = IsoMath.worldToGridF(w.x, w.y)
            assertEquals(gx, x, eps); assertEquals(gy, y, eps)
        }
    }

    @Test fun `picking selects the diamond, not its bounding box`() {
        // the middle of tile (10, 20)
        val c = IsoMath.getEntityCenterWorldPos(10, 20, 1)
        assertEquals(10 to 20, IsoMath.worldToGrid(c.x, c.y))
        // just inside the left vertex is still (10, 20); just outside belongs to the neighbour (10, 21)
        val left = IsoMath.gridToWorld(10f, 21f)
        assertEquals(10 to 20, IsoMath.worldToGrid(left.x + 4f, left.y))
        // the bounding box's top-left corner is outside the diamond: it belongs to the tile up-left
        val top = IsoMath.gridToWorld(10f, 20f)
        assertEquals(9 to 20, IsoMath.worldToGrid(left.x + 4f, top.y + 2f))
        assertEquals(9 to 20, IsoMath.worldToGrid(top.x - 60f, top.y + 2f))
    }

    @Test fun `footprints and anchors`() {
        assertEquals(4, IsoMath.getFootprintTiles(5, 5, 2).size)
        assertEquals(listOf(5 to 5, 5 to 6, 6 to 5, 6 to 6), IsoMath.getFootprintTiles(5, 5, 2))
        val bottom = IsoMath.getEntityBottomWorldPos(5, 5, 2); val south = IsoMath.gridToWorld(7f, 7f)
        assertEquals(south.x, bottom.x, eps); assertEquals(south.y, bottom.y, eps)
        // a 3x3 boss sorts in front of a 1x1 monster on its back tile
        assertTrue(IsoMath.depthKey(10, 10, 3) > IsoMath.depthKey(10, 10, 1))
        assertEquals(3, ISO_MAP_CONFIG.Footprint.BOSS.size); assertEquals(2, ISO_MAP_CONFIG.Footprint.CITY.size)
        assertEquals(1, ISO_MAP_CONFIG.Footprint.MONSTER.size)
        val (rx, ry) = IsoMath.groundEllipse(2f); assertEquals(2f, rx / ry, eps)
    }

    @Test fun `camera zooms around the pinch point and stays in the realm`() {
        val cam = IsoCamera.lookingAt(150f, 150f)
        val before = cam.screenToWorld(300f, 500f, 1080f, 2000f, 2.75f)
        val after = cam.zoomAround(1.5f, 300f, 500f, 1080f, 2000f, 2.75f)
        val p = after.screenToWorld(300f, 500f, 1080f, 2000f, 2.75f)
        assertEquals(before.x, p.x, 0.01f); assertEquals(before.y, p.y, 0.01f)
        assertEquals(1.5f, after.zoom, eps)
        assertEquals(ISO_MAP_CONFIG.MAX_ZOOM, cam.zoomAround(10f, 0f, 0f, 1080f, 2000f, 2.75f).zoom, eps)
        assertEquals(ISO_MAP_CONFIG.MIN_ZOOM, cam.zoomAround(0.01f, 0f, 0f, 1080f, 2000f, 2.75f).zoom, eps)
        // far outside the diamond: pulled back to the edge (plus margin)
        val out = IsoCamera.lookingAt(-500f, 900f).clamped()
        val (gx, gy) = IsoMath.worldToGridF(out.centerX, out.centerY)
        assertEquals(-ISO_MAP_CONFIG.PAN_MARGIN, gx, 0.01f); assertEquals(ISO_MAP_CONFIG.GRID_SIZE + ISO_MAP_CONFIG.PAN_MARGIN, gy, 0.01f)
    }

    @Test fun `lod tiers`() {
        assertEquals(LodTier.TACTICAL, LodTier.of(1f)); assertEquals(LodTier.TACTICAL, LodTier.of(0.75f))
        assertEquals(LodTier.FIELD, LodTier.of(0.5f)); assertEquals(LodTier.STRATEGIC, LodTier.of(0.2f))
    }

    @Test fun `flat occupancy blocks overlap, water and the clearance ring`() {
        val g = RealmTiles.fromTerrain(null)
        assertEquals(ISO_MAP_CONFIG.TILE_COUNT, g.occupancy.size)
        assertEquals(10 * 300 + 7, ISO_MAP_CONFIG.tileIndex(7, 10))
        assertTrue(g.place(0, 100, 100, 3))
        assertEquals(0, g.entityAt(102, 102)); assertEquals(0, g.entityAt(100, 101))
        assertFalse(g.place(1, 101, 102, 2))                 // overlaps the boss
        assertEquals(-1, g.entityAt(103, 103))
        assertFalse(g.place(1, 103, 100, 2, ring = 1))       // a city's ring touches the boss
        assertTrue(g.place(1, 104, 100, 2, ring = 1))
        assertFalse(g.place(2, 2, 2, 1))                     // the realm's sea edge is blocked
        assertFalse(g.isFree(-1, 50, 1)); assertFalse(g.isFree(ISO_MAP_CONFIG.GRID_SIZE - 1, 50, 2))
        g.clearOccupancy(); assertEquals(-1, g.entityAt(100, 100))
    }

    @Test fun `terrain codes from 8 up are blocked`() {
        val t = ByteArray(ISO_MAP_CONFIG.TILE_COUNT)
        t[ISO_MAP_CONFIG.tileIndex(50, 60)] = ISO_MAP_CONFIG.T_ROCK.toByte()
        t[ISO_MAP_CONFIG.tileIndex(51, 60)] = ISO_MAP_CONFIG.T_FOREST.toByte()
        val g = RealmTiles.fromTerrain(t)
        assertTrue(g.isBlocked(50, 60)); assertFalse(g.isBlocked(51, 60)); assertTrue(g.isBlocked(-1, 0))
        assertFalse(g.place(0, 49, 59, 2)); assertTrue(g.place(0, 51, 59, 2))
    }

    @Test fun `scene draws back to front and taps anywhere on a footprint pick it`() {
        val scene = RealmScene.of(listOf(
            Triple(EntityKind.CITY, 120, 120),      // 2x2 from (120,120)
            Triple(EntityKind.BOSS, 100, 100),      // 3x3 centred: anchored at (99,99)
            Triple(EntityKind.MONSTER, 90, 90),
            Triple(EntityKind.MONSTER, 121, 121)    // under the city: the city wins the tile
        ))
        assertEquals(99, scene.gx[1]); assertEquals(99, scene.gy[1])
        val order = scene.drawOrder.toList()
        assertEquals(listOf(2, 1, 0), order.filter { it != 3 })
        val g = RealmTiles.fromTerrain(null); scene.register(g)
        assertEquals(1, scene.pick(g, 101, 99)); assertEquals(1, scene.pick(g, 99, 101))
        assertEquals(0, scene.pick(g, 121, 121)); assertEquals(0, scene.pick(g, 120, 121))
        assertEquals(2, scene.pick(g, 90, 90))
        assertEquals(1, scene.pick(g, 98, 98))      // the boss's body rises over the tile north of it
        assertEquals(-1, scene.pick(g, 60, 60))
    }

    @Test fun `territory outlines only its perimeter`() {
        val g = RealmTiles.fromTerrain(null)
        g.claim(0, 50, 50, 6)
        g.claim(1, 60, 50, 3)                       // overlaps: the first claim keeps its tiles
        assertEquals(0, g.ownerAt(56, 50)); assertEquals(1, g.ownerAt(57, 50)); assertEquals(-1, g.ownerAt(43, 50))
        assertEquals(0, g.edgeMask(50, 50))         // interior: no lines
        assertEquals(RealmTiles.EDGE_TOP_LEFT, g.edgeMask(44, 50))
        assertEquals(RealmTiles.EDGE_TOP_RIGHT or RealmTiles.EDGE_TOP_LEFT, g.edgeMask(44, 44))
        assertEquals(RealmTiles.EDGE_BOTTOM_RIGHT, g.edgeMask(56, 50))   // borders the other alliance
        assertEquals(RealmTiles.EDGE_BOTTOM_LEFT, g.edgeMask(50, 56))
    }

    @Test fun `visible window covers the screen and is clamped`() {
        val cam = IsoCamera.lookingAt(150f, 150f, 1f)
        val w = cam.visibleGrid(1080f, 2000f, 2.75f)
        for ((sx, sy) in listOf(0f to 0f, 1080f to 0f, 0f to 2000f, 1080f to 2000f, 540f to 1000f)) {
            val p = cam.screenToWorld(sx, sy, 1080f, 2000f, 2.75f)
            val (gx, gy) = IsoMath.worldToGrid(p.x, p.y)
            assertTrue(gx in w[0]..w[1] && gy in w[2]..w[3])
        }
        val far = IsoCamera.lookingAt(150f, 150f, ISO_MAP_CONFIG.MIN_ZOOM).visibleGrid(1080f, 2000f, 2.75f)
        assertTrue(far.all { it in 0 until ISO_MAP_CONFIG.GRID_SIZE })
    }

    @Test fun `demo realm follows the footprint rules`() {
        val demo = RealmDemoSeeder.seed()
        val kinds = demo.entities.groupingBy { it.kind }.eachCount()
        assertTrue((kinds[EntityKind.CITY] ?: 0) >= 15); assertTrue((kinds[EntityKind.BOSS] ?: 0) >= 3)
        assertTrue((kinds[EntityKind.MONSTER] ?: 0) > 100); assertTrue((kinds[EntityKind.RESOURCE] ?: 0) > 100)
        assertEquals(3, kinds[EntityKind.FORTRESS]); assertTrue(demo.marches.isNotEmpty())
        // no two footprints share a tile, and nothing stands on blocked ground
        val seen = HashSet<Int>()
        demo.entities.forEach { e ->
            val n = e.kind.size; val ax = IsoMath.anchorFor(e.x, n); val ay = IsoMath.anchorFor(e.y, n)
            for (dy in 0 until n) for (dx in 0 until n) {
                assertTrue(seen.add(ISO_MAP_CONFIG.tileIndex(ax + dx, ay + dy)))
                assertFalse(demo.grid.isBlocked(ax + dx, ay + dy))
            }
        }
        // the pass through the mountains is open, the range around it isn't
        assertTrue(demo.grid.isBlocked(198, 100)); assertFalse(demo.grid.isBlocked(197, 143) && demo.grid.isBlocked(199, 143))
    }

    @Test fun `scenery sits on its terrain and keeps clear of the map's things`() {
        val t = ByteArray(ISO_MAP_CONFIG.TILE_COUNT)
        for (y in 0 until 300) for (x in 0 until 300) {
            t[ISO_MAP_CONFIG.tileIndex(x, y)] = when {
                x < 6 || y < 6 || x >= 294 || y >= 294 -> ISO_MAP_CONFIG.T_WATER
                x in 30..44 && y in 30..44 -> ISO_MAP_CONFIG.T_ROCK
                x in 60..90 && y in 60..90 -> ISO_MAP_CONFIG.T_FOREST
                else -> ISO_MAP_CONFIG.T_GRASS
            }.toByte()
        }
        val g = RealmTiles.fromTerrain(t)
        val scene = RealmScene.of(listOf(Triple(EntityKind.CITY, 70, 70), Triple(EntityKind.BOSS, 150, 150)))
        scene.register(g)
        val d = RealmDecals.place(g)
        assertTrue(d.count > 100)
        val mtns = (0 until d.count).filter { d.sprite[it] < 4 }
        assertTrue(mtns.size >= 20)
        mtns.forEach { assertEquals(ISO_MAP_CONFIG.T_ROCK, g.terrainAt(d.gx[it].toInt(), d.gy[it].toInt())) }
        val trees = (0 until d.count).filter { d.sprite[it] in 4..11 && d.gx[it] in 60f..91f && d.gy[it] in 60f..91f }
        assertTrue(trees.size > 50)
        // nothing grows on the castle (70..71) or right next to it, or under the boss
        (0 until d.count).forEach {
            val x = d.gx[it]; val y = d.gy[it]
            assertFalse(x in 68.5f..73.5f && y in 68.5f..73.5f)
            assertFalse(x in 148.5f..152.5f && y in 148.5f..152.5f)
            assertFalse(g.terrainAt(x.toInt(), y.toInt()) == ISO_MAP_CONFIG.T_WATER)
        }
        // same realm, same scenery
        assertEquals(d.count, RealmDecals.place(g).count)
        // back to front
        for (k in 1 until d.count) assertTrue(d.depth(d.drawOrder[k - 1]) <= d.depth(d.drawOrder[k]))
    }

    @Test fun `the citadel is a 9x9 centrepiece and taps anywhere on it pick it`() {
        assertEquals(9, EntityKind.CITADEL.size)
        val scene = RealmScene.of(listOf(Triple(EntityKind.CITADEL, 151, 151), Triple(EntityKind.LANDMARK, 145, 145)))
        assertEquals(147, scene.gx[0]); assertEquals(147, scene.gy[0])
        val g = RealmTiles.fromTerrain(null); scene.register(g)
        assertEquals(0, scene.pick(g, 147, 147)); assertEquals(0, scene.pick(g, 155, 155)); assertEquals(0, scene.pick(g, 151, 148))
        assertEquals(1, scene.pick(g, 145, 145))   // the turret just outside keeps its own tiles
        assertEquals(-1, g.entityAt(156, 156))
        // drawn after (in front of) the turret north-west of it
        assertTrue(scene.drawOrder.indexOf(0) > scene.drawOrder.indexOf(1))
    }

    @Test fun `the black soil marsh rings the citadel and its turrets`() {
        val g = RealmTiles.withBlackSoil(RealmTiles.fromTerrain(null))
        assertEquals(ISO_MAP_CONFIG.T_MARSH, g.terrainAt(151, 151))
        assertEquals(ISO_MAP_CONFIG.T_MARSH, g.terrainAt(137, 165))
        assertEquals(ISO_MAP_CONFIG.T_GRASS, g.terrainAt(136, 151)); assertEquals(ISO_MAP_CONFIG.T_GRASS, g.terrainAt(151, 166))
        assertFalse(g.isBlocked(151, 151))                               // a marsh, not a wall: armies cross it
        for ((x, y) in listOf(145 to 145, 157 to 157, 145 to 157, 157 to 145)) assertTrue(BlackSoil.containsSquare(x, y))   // turrets inside
        assertTrue(BlackSoil.contains(137 * 14.0, 165 * 14.0 + 13)); assertFalse(BlackSoil.contains(136 * 14.0 + 13, 151 * 14.0))
        // only rocks and logs grow there
        val d = RealmDecals.place(g)
        (0 until d.count).filter { BlackSoil.containsSquare(d.gx[it].toInt(), d.gy[it].toInt()) }
            .forEach { assertTrue(d.sprite[it] == 17 || d.sprite[it] == 19) }
    }
}
