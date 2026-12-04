package com.example

import com.example.data.TrainQueue
import com.example.data.BuildingType
import com.example.data.PlayerEmpire
import com.example.data.QuickAction
import com.example.data.QuickFind
import com.example.data.QuickState
import com.example.data.WorldMarch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickFindTest {
    private val now = 1_000_000_000L

    @Test fun idleConstructionPointsAtABuilding() {
        val row = QuickFind.construction(PlayerEmpire(food = 1_000_000, timber = 1_000_000, stone = 1_000_000, gold = 1_000_000), now)
        assertEquals(QuickState.IDLE, row.state)
        assertTrue(row.action is QuickAction.Building)
    }

    @Test fun busyConstructionShowsTheBuilding() {
        val row = QuickFind.construction(PlayerEmpire(activeBuildKey = "FARM", activeBuildEndsAtMs = now + 90_000), now)
        assertEquals(QuickState.BUSY, row.state)
        assertEquals(QuickAction.Building(BuildingType.FARM), row.action)
        assertTrue(row.status.startsWith(BuildingType.FARM.displayName))
    }

    @Test fun eachBuildingTrainsOnItsOwn() {
        // part 130: a queue in the Barracks doesn't hold up the other buildings
        val q = TrainQueue(com.example.data.TroopType.INFANTRY, 50, 1, now + 60_000)
        val rows = QuickFind.training(PlayerEmpire(trainQueues = listOf(q)), now)
        assertEquals(1, rows.count { it.state == QuickState.BUSY })
        assertTrue(rows.first { it.state == QuickState.BUSY }.key.endsWith(BuildingType.BARRACKS.name))
        assertTrue(rows.none { it.status.startsWith("Waiting") })
    }

    @Test fun tavernIsInQuickFind() {
        // issue #178: the Tavern was hard to find
        val (daily, _) = QuickFind.sections(PlayerEmpire(), now, emptyList())
        val row = daily.flatMap { it.rows }.first { it.key == "tavern" }
        assertEquals(QuickAction.Tavern, row.action)
    }

    @Test fun threeMarchSlots() {
        // 1 slot to start, +1 per Signal Runners (part 51)
        val m = WorldMarch(id = "m", ownerUid = "me", targetName = "Bastion", status = "MARCHING", arrivesAtEpochMs = now + 30_000)
        assertEquals(1, QuickFind.sections(PlayerEmpire(), now, listOf(m)).second.first { it.title == "Dispatches" }.rows.size)
        val e = PlayerEmpire(research = mapOf("SIGNAL_RUNNERS" to 1L, "SIGNAL_RUNNERS_II" to 1L))
        val (_, military) = QuickFind.sections(e, now, listOf(m))
        val slots = military.first { it.title == "Dispatches" }.rows
        assertEquals(3, slots.size)
        assertEquals(QuickState.BUSY, slots[0].state); assertEquals(QuickState.IDLE, slots[1].state)
    }

    @Test fun todoListsOnlyThingsToDo() {
        val todo = QuickFind.todo(PlayerEmpire(), now, emptyList())
        assertTrue(todo.all { it.state == QuickState.READY || it.state == QuickState.IDLE })
        assertTrue(todo.any { it.key == "build" })
    }
}
