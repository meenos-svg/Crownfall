package com.example

import com.example.data.Daily
import com.example.data.DailyQuest
import com.example.data.PlayerEmpire
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyQuestsTest {
    // 2026-11-30 15:00 UTC
    private val now = 1796050800000L
    private val today = Daily.today(now).toString()

    @Test
    fun `yesterday's progress doesn't count`() {
        val e = PlayerEmpire(dailyDay = "2026-11-28", dailyProgress = mapOf("COLLECT" to 3L))
        assertEquals(0L, Daily.progress(e, DailyQuest.COLLECT, now))
        assertFalse(Daily.canClaim(e, DailyQuest.COLLECT, now))
    }

    @Test
    fun `quests and chest`() {
        val e = PlayerEmpire(dailyDay = today, dailyProgress = mapOf("TRAIN" to 250L), dailyClaimed = listOf("A", "B", "C", "D", "E"))
        assertTrue(Daily.canClaim(e, DailyQuest.TRAIN, now))
        assertEquals(200L, Daily.progress(e, DailyQuest.TRAIN, now))
        assertTrue(Daily.canOpenChest(e, now))
        assertFalse(Daily.canOpenChest(e.copy(dailyClaimed = e.dailyClaimed + "CHEST"), now))
    }

    @Test
    fun `login streak follows the server`() {
        val yesterday = Daily.today(now).minusDays(1).toString()
        assertEquals(1, Daily.loginDay(PlayerEmpire(), now))
        assertEquals(4, Daily.loginDay(PlayerEmpire(loginStreak = 3, loginClaimedOn = yesterday), now))
        assertEquals(1, Daily.loginDay(PlayerEmpire(loginStreak = 7, loginClaimedOn = yesterday), now))
        assertFalse(Daily.canClaimLogin(PlayerEmpire(loginStreak = 2, loginClaimedOn = today), now))
        assertEquals(2, Daily.loginDay(PlayerEmpire(loginStreak = 2, loginClaimedOn = today), now))
    }
}
