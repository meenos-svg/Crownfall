package com.example

import com.example.data.Bag
import com.example.data.PlayerEmpire
import com.example.data.ResourceCost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BagTest {
    private val e = PlayerEmpire(food = 5_000, timber = 0, stone = 0, gold = 0,
        bag = mapOf("food:10000" to 3L, "timber:50000" to 1L, "stone:500" to 4L))

    @Test fun totals() {
        assertEquals(30_000L, Bag.total(e, "food")); assertEquals(50_000L, Bag.total(e, "timber")); assertEquals(2_000L, Bag.total(e, "stone"))
        assertEquals(8L, Bag.crates(e))
        assertEquals(listOf(200L, 2_000L, 10_000L, 30_000L, 100_000L, 500_000L), Bag.sizes("gold"))
    }

    @Test fun autoUnpackOnlyWhenTheBagCoversIt() {
        val c = ResourceCost(food = 20_000, timber = 40_000, stone = 1_500, gold = 0)
        assertTrue(Bag.canUnpackFor(e, c))
        assertEquals(mapOf("food" to 15_000L, "timber" to 40_000L, "stone" to 1_500L), Bag.missing(e, c))
        assertFalse(Bag.canUnpackFor(e, c.copy(stone = 3_000)))
        assertFalse(Bag.canUnpackFor(e, ResourceCost(food = 100)))   // affordable already
    }
}
