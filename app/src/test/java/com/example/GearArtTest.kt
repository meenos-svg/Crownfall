package com.example

import com.example.data.GearRarity
import com.example.data.GearSlot
import com.example.ui.gearArt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class GearArtTest {
    @Test
    fun `painted pieces have art and the rest fall back to emoji`() {
        for (r in GearRarity.entries) {
            assertNotEquals(0, gearArt(GearSlot.TALISMAN, r))
            assertNotEquals(0, gearArt(GearSlot.RING, r))
            assertNotEquals(0, gearArt(GearSlot.BOOTS, r))
        }
        assertEquals(gearArt(GearSlot.RING, GearRarity.COMMON), gearArt(GearSlot.RING, GearRarity.UNFORGED))
        assertNotEquals(0, gearArt(GearSlot.ARMOR, GearRarity.EPIC))
        assertEquals(0, gearArt(GearSlot.ARMOR, GearRarity.RARE))
        assertEquals(0, gearArt(GearSlot.WEAPON, GearRarity.SOVEREIGN))
        assertEquals(0, gearArt(GearSlot.HELM, GearRarity.COMMON))
    }
}
