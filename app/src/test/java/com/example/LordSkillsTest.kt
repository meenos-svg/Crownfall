package com.example

import com.example.data.LordSkillState
import com.example.data.LordSkills
import com.example.data.PlayerEmpire
import com.example.data.Research
import com.example.data.SkillCardState
import com.example.data.SkillDrawerCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mirrors part 134: cast_lord_skill's timers as the drawer shows them. */
class LordSkillsTest {
    private val now = 1_000_000_000_000L

    @Test fun tenSkillsInThreeCategories() {
        val slots = LordSkills.slots(PlayerEmpire(), now)
        assertEquals(10, slots.size)
        assertEquals(4, slots.count { it.category == SkillDrawerCategory.COMBAT })
        assertEquals(3, slots.count { it.category == SkillDrawerCategory.ECONOMY })
        assertEquals(3, slots.count { it.category == SkillDrawerCategory.SUPPORT })
        assertTrue(slots.all { it.state == SkillCardState.LOCKED })
        assertEquals(setOf("ACT_W01", "ACT_W03A", "ACT_W03B", "ACT_E03", "ACT_B03"), slots.filter { it.requiresConfirmation }.map { it.node.id }.toSet())
    }

    @Test fun readyActiveArmedAndCooldown() {
        val e = PlayerEmpire(
            talents = mapOf("ACT_W01" to 1L, "ACT_W02" to 1L, "ACT_W03A" to 1L, "ACT_E01" to 1L),
            skillState = mapOf(
                "ACT_W02" to LordSkillState(cdMs = now + 11 * 3600_000L, untilMs = now + 1800_000L),
                "ACT_W03A" to LordSkillState(cdMs = now + 20 * 3600_000L, armed = true),
                "ACT_E01" to LordSkillState(cdMs = now + 2 * 3600_000L)
            )
        )
        val byId = LordSkills.slots(e, now).associateBy { it.node.id }
        assertEquals(SkillCardState.READY, byId.getValue("ACT_W01").state)
        assertEquals(SkillCardState.ACTIVE, byId.getValue("ACT_W02").state)
        assertEquals(1800L, byId.getValue("ACT_W02").activeBuffRemainingSec)
        assertEquals(SkillCardState.ARMED, byId.getValue("ACT_W03A").state)
        assertEquals(SkillCardState.COOLDOWN, byId.getValue("ACT_E01").state)
        assertEquals(1, LordSkills.readyCount(e, now))
        assertTrue(LordSkills.anyActive(e, now))
        assertFalse(LordSkills.anyActive(PlayerEmpire(), now))
        assertEquals("7h 12m", LordSkills.duration(7 * 3600 + 12 * 60 + 5))
        assertEquals("54m 18s", LordSkills.duration(54 * 60 + 18))
    }

    @Test fun totalMobilizationAddsTenPercentMarchCap() {
        val base = PlayerEmpire(keepLevel = 5)
        val on = base.copy(skillState = mapOf("ACT_W02" to LordSkillState(untilMs = System.currentTimeMillis() + 600_000L)))
        assertEquals(Math.round(Research.marchCap(base) * 1.1), Research.marchCap(on))
    }
}

class CommandSanctumTest {
    @Test fun sanctumCutsCooldowns() {
        assertEquals(6L, com.example.data.BuildingCurves.unlockCastle(com.example.data.BuildingType.SANCTUM))
        assertEquals(0.0, LordSkills.cdrPct(PlayerEmpire()), 1e-9)
        assertEquals(10.0, LordSkills.cdrPct(PlayerEmpire(sanctumLevel = 25)), 1e-9)
        assertEquals(10.0, LordSkills.cdrPct(PlayerEmpire(sanctumLevel = 40)), 1e-9)
        val slot = LordSkills.slots(PlayerEmpire(sanctumLevel = 25), 0L).first { it.node.id == "ACT_E01" }
        assertEquals(43_200L, slot.baseCooldownSec)
        assertEquals(38_880L, slot.effectiveCooldownSec)   // 12h - 10%, same as cast_lord_skill
        assertEquals(Math.round(2000 * 0.35), com.example.data.PowerSpec.building(com.example.data.BuildingType.SANCTUM, 6))
        assertEquals(0L, com.example.data.PowerSpec.building(com.example.data.BuildingType.SANCTUM, 0))
    }
}
