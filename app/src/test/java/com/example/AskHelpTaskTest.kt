package com.example

import com.example.data.AllianceHelpActions
import com.example.data.HelpRequest
import com.example.data.PlayerEmpire
import com.example.ui.askHelpTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Issue #198: the Help bubble follows the request for *this* building, not any old one of the same queue. */
class AskHelpTaskTest {
    private val now = 1_000_000L
    private val building = PlayerEmpire(allianceId = "a1", activeBuildKey = "BARRACKS", activeBuildEndsAtMs = now + 600_000L)

    private fun req(kind: String, target: String) =
        HelpRequest("r", "me", "Me", kind, target, 0, 5, false, now + 600_000L)

    @Test fun showsWhileBuildingInAnAlliance() {
        assertEquals("ASKHELP_BUILD", askHelpTask(building, "BARRACKS", AllianceHelpActions(myId = "me"), now)?.action)
    }

    @Test fun anOldRequestForAnotherBuildingDoesNotHideIt() {
        val help = AllianceHelpActions(requests = listOf(req("BUILD", "FARM")), myId = "me")
        assertEquals("ASKHELP_BUILD", askHelpTask(building, "BARRACKS", help, now)?.action)
    }

    @Test fun hiddenOnceAskedForThisBuilding() {
        val help = AllianceHelpActions(requests = listOf(req("BUILD", "BARRACKS")), myId = "me")
        assertNull(askHelpTask(building, "BARRACKS", help, now))
    }

    @Test fun noAllianceNoBubble() {
        assertNull(askHelpTask(building.copy(allianceId = ""), "BARRACKS", AllianceHelpActions(myId = "me"), now))
    }
}
