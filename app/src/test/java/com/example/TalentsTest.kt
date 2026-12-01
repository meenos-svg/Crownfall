package com.example

import com.example.data.Fortifications
import com.example.data.Lord
import com.example.data.LordTalent
import com.example.data.PlayerEmpire
import com.example.data.Research
import com.example.data.ResearchType
import org.junit.Assert.assertEquals
import org.junit.Test

/** Mirrors part 55: cf_lord_level_honor, cf_talent_points and the talent trees. */
class TalentsTest {
    @Test
    fun `lord xp curve matches the spectrum`() {
        assertEquals(500L, Lord.honorForLevel(2)); assertEquals(22_500L, Lord.honorForLevel(10))
        assertEquals(172_500L, Lord.honorForLevel(20)); assertEquals(797_500L, Lord.honorForLevel(30))
        assertEquals(2_747_500L, Lord.honorForLevel(40)); assertEquals(6_250_000L, Lord.honorForLevel(50))
        assertEquals(1, Lord.level(499)); assertEquals(2, Lord.level(500)); assertEquals(10, Lord.level(22_500)); assertEquals(50, Lord.level(9_999_999))
        assertEquals(listOf(0L, 27L, 67L, 107L, 157L, 215L), listOf(1, 10, 20, 30, 40, 50).map { Lord.pointsForLevel(it) })
        assertEquals(listOf(1, 10, 20, 32, 42), Lord.GRADE_LEVEL.toList())
        assertEquals(12_000L, Lord.questXp(45))
    }

    @Test
    fun `talent trees max out as designed`() {
        val war = LordTalent.entries.filter { it.branch == com.example.data.TalentBranch.WAR }
        assertEquals(122, war.sumOf { it.maxRank })
        val maxed = PlayerEmpire(talents = LordTalent.entries.associate { it.name to it.maxRank.toLong() })
        assertEquals(45.0, Lord.pct(maxed, LordTalent.WARLORD), 1e-9)
        assertEquals(40.0, Lord.pct(maxed, LordTalent.VITALITY), 1e-9)
        assertEquals(15_000.0, Lord.pct(maxed, LordTalent.MARSHAL), 1e-9)
        assertEquals(55.0, Lord.pct(maxed, LordTalent.SCHOLARS), 1e-9)
        assertEquals(60.0, Lord.pct(maxed, LordTalent.STEWARDS), 1e-9)
        assertEquals(227, LordTalent.entries.sumOf { it.maxRank })   // more than 215: pick a lean
    }

    @Test
    fun `talents stack onto research`() {
        val e = PlayerEmpire(honor = 22_500, talents = mapOf("MASONS" to 2L), research = mapOf("MASONRY" to 1L))
        assertEquals(27L, Lord.pointsEarned(e)); assertEquals(25L, Lord.pointsFree(e))
        assertEquals(Math.round(3 + 4.4 + 1), Research.bonusPct(e, ResearchType.MASONRY))   // research + Masons + Academy passive
        assertEquals(1900L, Fortifications.beds(e.copy(hospitalLevel = 2)))
        assertEquals(10_500L + 1_000L, Research.marchCap(PlayerEmpire(keepLevel = 5, talents = mapOf("MARSHAL" to 2L))))
    }
}
