package com.example

import com.example.data.BuildingType
import com.example.data.Plots
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Part 85: the estate ring around the painted town has a spot for every extra plot. */
class EstateMapTest {
    private fun asset(path: String): File =
        listOf(File("src/main/assets/citadel/$path"), File("app/src/main/assets/citadel/$path")).firstOrNull { it.exists() }
            ?: File("src/main/assets/citadel/$path")

    @Test
    fun `the estate pictures are shipped`() {
        for (f in listOf("painted.html", "painted.js", "painted/estate.jpg", "painted/inner.webp")) {
            assertTrue("missing $f", asset(f).exists())
        }
        val html = asset("painted.html").readText()
        assertTrue(html.contains("painted/estate.jpg"))
        assertTrue(html.contains("painted/inner.webp"))
    }

    @Test
    fun `every extra plot has three spots on the ring`() {
        val js = asset("painted.js").readText()
        val block = js.substringAfter("var PLOT_SPOTS = {").substringBefore("};")
        for (kind in Plots.KINDS) {
            val line = block.lines().firstOrNull { it.trim().startsWith("${kind.name}:") }
            assertTrue("no spots for $kind", line != null)
            val spots = Regex("""\[(\d+), (\d+)]""").findAll(line!!).map { it.groupValues[1].toInt() to it.groupValues[2].toInt() }.toList()
            assertEquals("$kind needs plots 2..${Plots.MAX}", Plots.MAX - 1, spots.size)
            for ((x, y) in spots) {
                assertTrue("$kind spot ($x, $y) is outside the world", x in 0..3072 && y in 0..3072)
                // not inside the town walls (roughly the middle of the painted 512..2560 square)
                assertTrue("$kind spot ($x, $y) is inside the town", x !in 760..2320 || y !in 760..2320)
            }
        }
    }

    @Test
    fun `lock levels match the server`() {
        val js = asset("painted.js").readText()
        val unlock = js.substringAfter("var PLOT_UNLOCK = [").substringBefore("]").split(",").map { it.trim().toLong() }
        for (n in 2..Plots.MAX) assertEquals(Plots.unlockCastle(BuildingType.FARM, n), unlock[n])
    }

    @Test
    fun `plot keys round trip for the diorama bridge`() {
        for (kind in Plots.KINDS) for (n in 1..Plots.MAX) assertEquals(kind to n, Plots.parse(Plots.key(kind, n)))
    }
}
