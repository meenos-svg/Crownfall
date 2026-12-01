package com.example

import com.example.data.Fortifications
import com.example.data.Lord
import com.example.data.LordTalent
import com.example.data.PlayerEmpire
import com.example.data.Research
import com.example.data.ResearchType
import org.junit.Assert.assertEquals
import org.junit.Test

class TalentsTest {
    @Test
    fun `lord level matches the server`() {
        // server: 99 -> 1, 100 -> 2, 224 -> 2, 225 -> 3, 1000 -> 6, 34000 -> 20, 1000000 -> 36, level 40 at 2407012
        assertEquals(1, Lord.level(99)); assertEquals(2, Lord.level(100)); assertEquals(2, Lord.level(224))
        assertEquals(3, Lord.level(225)); assertEquals(6, Lord.level(1000)); assertEquals(20, Lord.level(34000))
        assertEquals(36, Lord.level(1_000_000)); assertEquals(2_407_012L, Lord.honorForLevel(40))
    }

    @Test
    fun `talents stack onto research and beds`() {
        val e = PlayerEmpire(honor = 1000, talents = mapOf("MASONS" to 2L, "SURGEONS" to 3L), research = mapOf("MASONRY" to 1L))
        assertEquals(12L, Lord.pointsEarned(e)); assertEquals(7L, Lord.pointsFree(e))
        assertEquals(3L + 6L + 1L, Research.bonusPct(e, ResearchType.MASONRY))   // + Academy Lv 1 passive
        assertEquals(400L * 2 * 115 / 100, Fortifications.beds(e.copy(hospitalLevel = 2)))
        assertEquals(0L, Lord.pct(e, LordTalent.WARLORD))
    }
}
