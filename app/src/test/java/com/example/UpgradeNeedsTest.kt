package com.example

import com.example.data.BuildingCurves
import com.example.data.BuildingType
import com.example.data.GameCatalog
import com.example.data.PlayerEmpire
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Go buttons on the upgrade page point at the buildings in the way. */
class UpgradeNeedsTest {
    @Test fun castleNeedsItsPrerequisites() {
        val e = PlayerEmpire(keepLevel = 4L)
        assertEquals(BuildingCurves.castleMissing(e, 5), GameCatalog.upgradeNeeds(e, BuildingType.KEEP))
        assertTrue(GameCatalog.upgradeNeeds(e, BuildingType.KEEP).all { (b, _) -> b != BuildingType.KEEP })
    }

    @Test fun buildingCappedByCastlePointsAtTheCastle() {
        val e = PlayerEmpire(keepLevel = 3L, barracksLevel = 3L)
        assertEquals(listOf(BuildingType.KEEP to 4L), GameCatalog.upgradeNeeds(e, BuildingType.BARRACKS))
        // nothing in the way once the castle is ahead
        assertTrue(GameCatalog.upgradeNeeds(e.copy(keepLevel = 5L), BuildingType.BARRACKS).isEmpty())
    }
}
