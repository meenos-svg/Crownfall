package com.example.data

/**
 * Every tunable number of the isometric realm map (part 100) in one place.
 *
 * Logical grid: (gx, gy) map squares 0..[GRID_SIZE]-1, the same squares the server stores (pos / 14).
 * World: isometric units; a 1x1 tile is a [TILE_WIDTH] x [TILE_HEIGHT] diamond (strict 2:1).
 * (gx, gy) as a point is a tile's top (north) vertex; the realm is one big diamond with (0, 0) at the top.
 */
object ISO_MAP_CONFIG {
    const val TILE_WIDTH = 128f
    const val TILE_HEIGHT = 64f
    const val HALF_W = TILE_WIDTH / 2f
    const val HALF_H = TILE_HEIGHT / 2f
    const val GRID_SIZE = 300
    const val TILE_COUNT = GRID_SIZE * GRID_SIZE

    /** Flat index of tile (gx, gy) in every per-tile array. */
    fun tileIndex(gx: Int, gy: Int): Int = gy * GRID_SIZE + gx
    fun inGrid(gx: Int, gy: Int): Boolean = gx in 0 until GRID_SIZE && gy in 0 until GRID_SIZE

    /**
     * Density-independent pixels per world unit at zoom 1.0, so phones and tablets show the same tactical area
     * (a tile is ~45 dp wide, a city ~90 dp).
     */
    const val DP_PER_UNIT = 0.35f

    const val MIN_ZOOM = 0.20f
    const val MAX_ZOOM = 1.75f
    const val DEFAULT_ZOOM = 1.0f

    /** Semantic zoom tiers (see [LodTier]). */
    const val TACTICAL_ZOOM = 0.75f
    const val STRATEGIC_ZOOM = 0.35f

    /** Strategic pins, in dp, whatever the zoom (spec: 28–36 dp). */
    const val PIN_DP = 32f
    const val PIN_SMALL_DP = 28f
    const val PIN_BIG_DP = 36f
    const val PIN_THRONE_DP = 46f

    /** Tiles of padding around the screen when culling. */
    const val CULL_PADDING = 3

    /** The camera may wander this many tiles past the realm's edge. */
    const val PAN_MARGIN = 6f

    /** Free tiles kept around a city's walls so nothing spawns flush against them. */
    const val CITY_CLEARANCE = 1

    /** Alliance fortress territory: a (2R+1) x (2R+1) square around the fortress. */
    const val FORTRESS_TERRITORY_RADIUS = 6
    /** A held sanctuary / landmark claims its 3x3 plus this ring. */
    const val LANDMARK_TERRITORY_RADIUS = 3
    /** The Citadel's 9x9 plus this ring, for the alliance that holds it. */
    const val CITADEL_TERRITORY_RADIUS = 9

    /** Territory fill alpha by tier, and the perimeter line. */
    const val TERRITORY_FILL_ALPHA = 0.14f
    const val TERRITORY_FILL_ALPHA_STRATEGIC = 0.45f
    const val TERRITORY_EDGE_ALPHA = 0.90f
    const val TERRITORY_EDGE_DP = 1.6f

    /** Prism face brightness: top, left, right. */
    const val FACE_TOP = 1.0f
    const val FACE_LEFT = 0.80f
    const val FACE_RIGHT = 0.62f

    /** Per-entity footprint (N x N tiles), its drawn scale inside the footprint, and prism height in world units. */
    enum class Footprint(val size: Int, val bodyScale: Float, val height: Float) {
        RESOURCE(1, 0.86f, 20f),     // mines and resource tiles; passable for marches, blocked for spawning
        MONSTER(1, 0.78f, 36f),      // roaming monsters: ~80% of a tile (~102 units wide) + a ground shadow
        CITY(2, 0.90f, 22f),         // player castles: 2x2 walls (h 22) + keep (h 56), 1-tile clearance ring
        FORTRESS(2, 0.90f, 26f),     // alliance strongholds and visitor camps
        BOSS(3, 0.70f, 96f),         // rally bosses and the dragon: monolith on a rune ring
        LANDMARK(3, 0.90f, 14f),     // sanctuaries, passes, bastions
        THRONE(9, 0.90f, 30f);       // the Sovereign Citadel at the realm's heart: the biggest thing on the map (part 103)

        val tiles: Int get() = size * size
    }

    const val KEEP_HEIGHT = 56f
    const val KEEP_SCALE = 0.45f

    /** Terrain codes in assets/realms/<realm>/terrain.bin (tools/realm/terrain_bin.py). 8 and up are blocked. */
    const val T_GRASS = 0
    const val T_MEADOW = 1
    const val T_FOREST = 2
    const val T_DIRT = 3
    const val T_SNOW = 4
    /** The Black Soil marsh round the Citadel (set at load from BlackSoil, not stored in terrain.bin). */
    const val T_MARSH = 5
    const val T_ROCK = 8
    const val T_WATER = 9
    const val T_LAVA = 10
    const val T_BLOCKED_FROM = 8

    /** Terrain colours (ARGB). */
    val TERRAIN_COLORS: Map<Int, Long> = mapOf(
        T_GRASS to 0xFF55763A, T_MEADOW to 0xFF6E8E43, T_FOREST to 0xFF2F5130, T_DIRT to 0xFF8F7A55,
        T_SNOW to 0xFFD9DCE0, T_MARSH to 0xFF2B2620, T_ROCK to 0xFF6B655E, T_WATER to 0xFF2D5477, T_LAVA to 0xFFA8401E
    )

    /** Alliance colours for rivals (own, pact and unaligned have fixed colours in the UI). */
    val RIVAL_COLORS: LongArray = longArrayOf(0xFFD9473A, 0xFF9B5DE5, 0xFFF08A24, 0xFF2EC4B6, 0xFFE0559B, 0xFFB8C33A)
}

/** Semantic zoom: what the map shows at each distance. */
enum class LodTier { TACTICAL, FIELD, STRATEGIC;
    companion object {
        fun of(zoom: Float): LodTier = when {
            zoom >= ISO_MAP_CONFIG.TACTICAL_ZOOM -> TACTICAL
            zoom >= ISO_MAP_CONFIG.STRATEGIC_ZOOM -> FIELD
            else -> STRATEGIC
        }
    }
}
