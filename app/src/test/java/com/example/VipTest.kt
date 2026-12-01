package com.example

import com.example.data.PlayerEmpire
import com.example.data.Vip
import com.example.data.VipPerk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Mirrors supabase/39_vip.sql (cf_vip_level, cf_vip_login_points, cf_vip_table). */
class VipTest {
    @Test fun levelsMatchServer() {
        // server: 0 -> 1, 499 -> 1, 500 -> 2, 110000 -> 10
        assertEquals(1, Vip.level(0)); assertEquals(1, Vip.level(499)); assertEquals(2, Vip.level(500))
        assertEquals(7, Vip.level(40000)); assertEquals(10, Vip.level(110000)); assertEquals(10, Vip.level(9_999_999))
    }

    @Test fun loginPointsMatchServer() {
        assertEquals(100, Vip.loginPoints(1)); assertEquals(120, Vip.loginPoints(2)); assertEquals(400, Vip.loginPoints(20))
    }

    @Test fun tableMatchesServer() {
        assertEquals(30, VipPerk.YIELD.at(10)); assertEquals(0, VipPerk.YIELD.at(0))
        assertEquals(5, VipPerk.DEFENSE.at(7)); assertEquals(0, VipPerk.ATTACK.at(7))
        assertEquals(90, VipPerk.BUILD.at(10)); assertEquals("-25%", VipPerk.HEAL.label(10)); assertEquals("30 min", VipPerk.BUILD.label(7))
    }

    @Test fun bonusesOnlyWhileActive() {
        val now = 1_000_000_000L
        val e = PlayerEmpire(vipPoints = 40000, vipUntilMs = now + 1000)
        assertEquals(15, Vip.live(e, VipPerk.YIELD, now))
        assertEquals(0, Vip.live(e.copy(vipUntilMs = now - 1), VipPerk.YIELD, now))
    }

    @Test fun freeFinishWithinVipMinutes() {
        val now = 1_000_000_000L
        val e = PlayerEmpire(vipPoints = 0, vipUntilMs = now + 3_600_000, activeBuildKey = "FARM", activeBuildEndsAtMs = now + 4 * 60_000)
        assertTrue(Vip.canFreeFinish(e, now))                                           // 5 free minutes + VIP 1's 5
        assertTrue(Vip.canFreeFinish(e.copy(activeBuildEndsAtMs = now + 9 * 60_000), now))
        assertFalse(Vip.canFreeFinish(e.copy(activeBuildEndsAtMs = now + 11 * 60_000), now))
        assertTrue(Vip.canFreeFinish(e.copy(vipUntilMs = 0), now))                      // everyone gets 5 minutes (part 56)
        assertFalse(Vip.canFreeFinish(e.copy(vipUntilMs = 0, activeBuildEndsAtMs = now + 6 * 60_000), now))
    }

    @Test fun tomorrowsLoginPoints() {
        val today = LocalDate.of(2026, 11, 30)
        assertEquals(140, Vip.nextLoginPoints(PlayerEmpire(vipStreak = 2, vipLastLogin = "2026-11-30"), today))
        assertEquals(100, Vip.nextLoginPoints(PlayerEmpire(vipStreak = 9, vipLastLogin = "2026-11-20"), today))
    }
}
