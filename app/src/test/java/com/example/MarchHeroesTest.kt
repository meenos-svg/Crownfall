package com.example

import com.example.data.HeroState
import com.example.data.OwnedHero
import org.junit.Assert.assertEquals
import org.junit.Test

/** Part 78: heroes per march. */
class MarchHeroesTest {
    private val st = HeroState(march = listOf("VULKAN", "VAELEN", "BRAM"), slots = 2,
        owned = mapOf("VULKAN" to OwnedHero("VULKAN", stars = 2), "VAELEN" to OwnedHero("VAELEN", stars = 1),
                      "BRAM" to OwnedHero("BRAM", stars = 1), "MIRA" to OwnedHero("MIRA", stars = 0)))

    @Test fun defaultTakesFreeLeadingHeroes() {
        assertEquals(listOf("VULKAN", "VAELEN"), st.defaultMarch)
        assertEquals(listOf("VAELEN"), st.copy(busy = listOf("VULKAN")).defaultMarch)
    }

    @Test fun freeHeroesAreSummonedAndHome() {
        assertEquals(setOf("VAELEN", "BRAM"), st.copy(busy = listOf("VULKAN")).free.toSet())
    }
}
