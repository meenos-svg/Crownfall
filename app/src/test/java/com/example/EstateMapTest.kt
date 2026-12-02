package com.example

import com.example.data.BuildingType
import com.example.data.Plots
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Part 85: the painted city map has a pad for every building and every extra plot. */
class EstateMapTest {
    private fun asset(path: String): File =
        listOf(File("src/main/assets/citadel/$path"), File("app/src/main/assets/citadel/$path")).firstOrNull { it.exists() }
            ?: File("src/main/assets/citadel/$path")

    private val js by lazy { asset("painted.js").readText() }
    private val pads by lazy { js.substringAfter("var PADS = {").substringBefore("};") }

    private fun spots(key: String): List<Pair<Int, Int>> {
        val body = Regex("""\b$key: (\[\[.*?]]|\[\d+, \d+])""", RegexOption.DOT_MATCHES_ALL).find(pads)?.groupValues?.get(1) ?: return emptyList()
        return Regex("""\[(\d+), (\d+)]""").findAll(body).map { it.groupValues[1].toInt() to it.groupValues[2].toInt() }.toList()
    }

    @Test
    fun `the city picture is shipped`() {
        for (f in listOf("painted.html", "painted.js", "painted/city.jpg")) assertTrue("missing $f", asset(f).exists())
        assertTrue(asset("painted.html").readText().contains("painted/city.jpg"))
        for (n in 1..4) assertTrue(asset("painted/obsidian_keep_$n.webp").exists())
    }

    @Test
    fun `every multi-plot building has four pads in its district`() {
        for (kind in Plots.KINDS) {
            val s = spots(kind.name)
            assertEquals("$kind needs ${Plots.MAX} pads", Plots.MAX, s.size)
            for ((x, y) in s) assertTrue("$kind pad ($x, $y) is off the map", x in 0..2048 && y in 0..2048)
        }
    }

    @Test
    fun `every other building has a pad`() {
        val inTown = BuildingType.entries.filter { it !in Plots.KINDS && it != BuildingType.WALL }
        for (b in inTown) assertEquals("$b needs one pad", 1, spots(b.name).size)
        val all = (inTown.map { spots(it.name).first() } + Plots.KINDS.flatMap { spots(it.name) })
        assertEquals("pads overlap", all.size, all.toSet().size)
    }

    @Test
    fun `lock levels match the server`() {
        val unlock = js.substringAfter("var PLOT_UNLOCK = [").substringBefore("]").split(",").map { it.trim().toLong() }
        for (n in 2..Plots.MAX) assertEquals(Plots.unlockCastle(BuildingType.FARM, n), unlock[n])
    }

    @Test
    fun `plot keys round trip for the diorama bridge`() {
        for (kind in Plots.KINDS) for (n in 1..Plots.MAX) assertEquals(kind to n, Plots.parse(Plots.key(kind, n)))
    }
}
