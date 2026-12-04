package com.example

import com.example.data.PlayerEmpire
import com.example.data.rallyArmy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RallyArmyTest {
    @Test fun rallyNeverSendsMoreThanTheCap() {
        // issue #182: a rally used to take every troop at home
        val e = PlayerEmpire(infantry = 50_000, cavalry = 30_000, archers = 20_000)
        val a = rallyArmy(e, 10_000)
        assertTrue(a.units in 1..10_000)
    }

    @Test fun smallArmyGoesWhole() {
        val e = PlayerEmpire(infantry = 500, cavalry = 300)
        val home = com.example.data.Army.of(e).units
        assertEquals(home, rallyArmy(e, home + 1_000).units)
    }
}
