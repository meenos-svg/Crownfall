package com.example

import com.example.data.Builders
import com.example.data.GemItem
import com.example.data.GemShop
import com.example.data.PlayerEmpire
import com.example.data.Vip
import com.example.data.VipPerk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Mirrors supabase/61_gems_vip.sql (cf_vip_level, cf_vip_login_points, cf_vip_table, gem prices). */
class VipTest {
    @Test fun levelsMatchServer() {
        assertEquals(0, Vip.level(0)); assertEquals(0, Vip.level(199)); assertEquals(1, Vip.level(200))
        assertEquals(6, Vip.level(15_000)); assertEquals(8, Vip.level(60_000)); assertEquals(12, Vip.level(420_000)); assertEquals(12, Vip.level(9_999_999))
        assertEquals(400, Vip.toNext(200)); assertEquals(0, Vip.toNext(500_000))
    }

    @Test fun loginPointsMatchServer() {
        assertEquals(100, Vip.loginPoints(1)); assertEquals(200, Vip.loginPoints(4)); assertEquals(300, Vip.loginPoints(7)); assertEquals(300, Vip.loginPoints(30))
    }

    @Test fun tableMatchesServer() {
        assertEquals(10, VipPerk.YIELD.at(4)); assertEquals(0, VipPerk.YIELD.at(0))
        assertEquals(15, VipPerk.ATTACK.at(12)); assertEquals(0, VipPerk.DEFENSE.at(8)); assertEquals(8, VipPerk.DEFENSE.at(9))
        assertEquals(75, VipPerk.BUILD.at(12)); assertEquals("-5%", VipPerk.HEAL.label(12)); assertEquals("30 min", VipPerk.BUILD.label(8))
        assertEquals(1, VipPerk.BUILDERS.at(6)); assertEquals(0, VipPerk.BUILDERS.at(5)); assertEquals(1, VipPerk.MARCHES.at(8)); assertEquals(0, VipPerk.MARCHES.at(7))
        assertEquals(12, Vip.MILESTONES.size)
    }

    @Test fun vipIsAlwaysOn() {
        val e = PlayerEmpire(vipPoints = 40_000, vipUntilMs = 0)
        assertTrue(Vip.active(e, 0)); assertEquals(10, Vip.live(e, VipPerk.YIELD, 0))
        assertFalse(Vip.active(PlayerEmpire(vipPoints = 100), 0))
    }

    @Test fun freeFinishWithinVipMinutes() {
        val now = 1_000_000_000L
        val e = PlayerEmpire(vipPoints = 200, activeBuildKey = "FARM", activeBuildEndsAtMs = now + 9 * 60_000)
        assertTrue(Vip.canFreeFinish(e, now))                                            // 5 free minutes + VIP 1's 5
        assertFalse(Vip.canFreeFinish(e.copy(activeBuildEndsAtMs = now + 11 * 60_000), now))
        assertFalse(Vip.canFreeFinish(e.copy(vipPoints = 0, activeBuildEndsAtMs = now + 6 * 60_000), now))
    }

    @Test fun tomorrowsLoginPoints() {
        val today = LocalDate.of(2026, 11, 30)
        assertEquals(200, Vip.nextLoginPoints(PlayerEmpire(vipStreak = 3, vipLastLogin = "2026-11-30"), today))
        assertEquals(100, Vip.nextLoginPoints(PlayerEmpire(vipStreak = 9, vipLastLogin = "2026-11-20"), today))
    }

    @Test fun dailyChestFromVip7() {
        val today = LocalDate.of(2026, 12, 1)
        assertFalse(Vip.chestReady(PlayerEmpire(vipPoints = 15_000), today))
        assertTrue(Vip.chestReady(PlayerEmpire(vipPoints = 30_000), today))
        assertFalse(Vip.chestReady(PlayerEmpire(vipPoints = 30_000, vipChestDay = "2026-12-01"), today))
        assertTrue(Vip.chestContents(12).contains("Sovereign Ember"))
    }

    @Test fun secondBuilderQueue() {
        val now = 1_000_000L
        val busy = PlayerEmpire(vipPoints = 0, activeBuildKey = "FARM")
        assertFalse(Builders.hasFreeQueue(busy, now))
        assertTrue(Builders.hasFreeQueue(busy.copy(vipPoints = 15_000), now))             // VIP 6
        assertTrue(Builders.hasFreeQueue(busy.copy(hammerUntilMs = now + 1), now))         // 2nd Builder Hammer
        assertFalse(Builders.hasFreeQueue(busy.copy(vipPoints = 15_000, build2Key = "LUMBER"), now))
        assertTrue(Builders.isBuilding(busy.copy(build2Key = "LUMBER"), "LUMBER"))
    }

    @Test fun gemShopPricesAndBlockers() {
        val now = 1_000_000L
        assertEquals(43, GemItem.entries.size)   // + 16 typed speed-ups and the Ration Seal (part 73), + 4 boosts (part 139)
        assertEquals(1_400, GemItem.SPEEDUP_8H.gems); assertEquals(1_500, GemItem.TELEPORT_PRECISE.gems)
        val rich = PlayerEmpire(gems = 5_000)
        assertNull(GemShop.blocker(rich, GemItem.WAR_HORN_4H, now))
        assertEquals("Need 300 Gems", GemShop.blocker(PlayerEmpire(gems = 10), GemItem.WAR_HORN_4H, now))
        assertTrue(GemShop.blocker(rich.copy(hornUntilMs = now + 60_000), GemItem.WAR_HORN_12H, now)!!.startsWith("War Horn running"))
        assertEquals("VIP 6 gives a permanent 2nd builder", GemShop.blocker(rich.copy(vipPoints = 15_000), GemItem.BUILDER_HAMMER, now))
        assertEquals(GemItem.MARCH_RECALL.usedFrom, GemShop.blocker(rich, GemItem.MARCH_RECALL, now))
    }
}
