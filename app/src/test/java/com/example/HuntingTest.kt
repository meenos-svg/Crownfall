package com.example

import com.example.data.Bosses
import com.example.data.GameCatalog
import com.example.data.Monsters
import com.example.data.PlayerEmpire
import com.example.data.RealmGrid
import com.example.data.ResourceType
import com.example.data.Speedups
import com.example.data.Stamina
import com.example.data.Tiles
import com.example.data.TroopType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mirrors part 57: cf_monster_row, cf_boss_row, cf_tile_reserve, cf_zone, stamina and speed-ups. */
class HuntingTest {
    @Test fun monsterTableHitsTheSpec() {
        assertEquals(2_500L, Monsters.power(1)); assertEquals(18_000L, Monsters.power(5))
        assertEquals(28_000L, Monsters.power(6)); assertEquals(6_500_000L, Monsters.power(25))
        assertEquals(350L, Monsters.xp(1)); assertEquals(32_000L, Monsters.xp(25))
        assertEquals(8_000L, Monsters.crate(1)); assertEquals(3_500_000L, Monsters.crate(25))
        assertEquals(5, Monsters.speedupMinutes(3)); assertEquals(60, Monsters.speedupMinutes(21))
        assertEquals(1, Monsters.speedupCount(1)); assertEquals(5, Monsters.speedupCount(10)); assertEquals(3, Monsters.speedupCount(25))
    }

    @Test fun weaknessRotatesEveryLevel() {
        assertEquals(TroopType.INFANTRY, Monsters.weakness(1)); assertEquals(TroopType.INFANTRY, Monsters.weakness(16))
        assertEquals(TroopType.CAVALRY, Monsters.weakness(7)); assertEquals(TroopType.ARCHERS, Monsters.weakness(13))
        assertEquals(TroopType.MAGES, Monsters.weakness(24)); assertEquals(TroopType.SIEGE, Monsters.weakness(25))
        assertEquals(125L, Monsters.attackPower(100, 100))       // all weak-class troops: 1.25x
        assertEquals(110L, Monsters.attackPower(100, 40))
    }

    @Test fun huntingRules() {
        assertTrue(Monsters.unlocked(PlayerEmpire(monsterLevel = 0), 1))
        assertFalse(Monsters.unlocked(PlayerEmpire(monsterLevel = 0), 2))
        assertTrue(Monsters.unlocked(PlayerEmpire(monsterLevel = 7), 8))
        assertEquals(10, Monsters.huntStamina(PlayerEmpire()))
        assertEquals(8, Monsters.huntStamina(PlayerEmpire(research = mapOf("MONSTER_TRACKING" to 5L))))
        assertEquals(20, Bosses.LEADER_STAMINA); assertEquals(15_000_000L, Bosses.of(5).power)
    }

    @Test fun stamina() {
        val e = PlayerEmpire(stamina = 40, staminaAtMs = 0L)
        assertEquals(40, Stamina.now(e, 0L))
        assertEquals(52, Stamina.now(e, 3_600_000L))                // 12 an hour
        assertEquals(100, Stamina.now(e, 100L * 3_600_000L))
        assertEquals(300L, Stamina.nextInSecs(e, 0L))
    }

    @Test fun tilesAndZones() {
        assertEquals(30_000L, Tiles.reserve(ResourceType.FOOD, 1)); assertEquals(2_800_000L, Tiles.reserve(ResourceType.TIMBER, 7))
        assertEquals(1_260_000L, Tiles.reserve(ResourceType.STONE, 7)); assertEquals(336_000L, Tiles.reserve(ResourceType.GOLD, 7))
        assertEquals(1800L, Tiles.gatherSecs(ResourceType.FOOD, 30_000, 0.0))     // 30 minutes
        // part 96: the grid is 1800 x 1800, centre (900, 900)
        assertEquals(4, RealmGrid.zone(900, 900)); assertEquals(3, RealmGrid.zone(900, 1140))
        assertEquals(2, RealmGrid.zone(900, 450)); assertEquals(1, RealmGrid.zone(10, 10))
        assertEquals(300L, RealmGrid.tileOf(700)); assertEquals(700L, RealmGrid.unitsOf(300))
    }

    @Test fun marchesCountTiles() {
        // 10 map squares = 60 tiles: 60 / 2.4 = 25 s at speed 240
        assertEquals(25_000L, GameCatalog.marchDurationMs(0, 0, 10, 0, null))   // part 96: 2.4 tiles a second
    }

    @Test fun speedupsCutLargestFirst() {
        val e = PlayerEmpire(speedups = 2, speedup15 = 1, speedup5 = 3)
        assertEquals(150L, Speedups.totalMinutes(e))
        assertEquals(9000L, Speedups.cutSecs(e, 3 * 3600L))         // 2 x 60 + 15 + 3 x 5
        assertEquals(300L, Speedups.cutSecs(e, 120L))                // a 5 for a short timer
        assertEquals("2h 30m", Speedups.short(e))
    }
}
