package com.example

import com.example.data.GearRarity
import com.example.data.GearSlot
import com.example.ui.gearArt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class GearArtTest {
    @Test
    fun `every piece has painted art at every rarity`() {
        for (r in GearRarity.entries) for (slot in GearSlot.entries) assertNotEquals(0, gearArt(slot, r))
        assertEquals(gearArt(GearSlot.ACCESSORY, GearRarity.COMMON), gearArt(GearSlot.ACCESSORY, GearRarity.UNFORGED))
        assertNotEquals(gearArt(GearSlot.HELMET, GearRarity.EPIC), gearArt(GearSlot.HELMET, GearRarity.LEGENDARY))
    }
}
