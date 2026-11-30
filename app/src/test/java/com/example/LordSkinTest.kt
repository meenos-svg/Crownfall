package com.example

import com.example.data.LordSkin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LordSkinTest {
    @Test fun unknownKeysFallBack() {
        assertEquals(LordSkin.IRON_LORD, LordSkin.of(null))
        assertEquals(LordSkin.IRON_LORD, LordSkin.of("A_LORD_FROM_THE_FUTURE"))
        assertEquals(LordSkin.IRON_LORD, LordSkin.of("IRON_LORD"))
    }

    @Test fun keysFitTheServerRule() {
        // set_lord_skin accepts ^[A-Z_]{2,24}$
        assertTrue(LordSkin.entries.all { Regex("^[A-Z_]{2,24}$").matches(it.name) })
    }
}
