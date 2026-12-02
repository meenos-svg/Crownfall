package com.example

import com.example.data.Heroes
import com.example.data.TroopTiers
import com.example.data.TroopType
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Part 87: painted troops (per tier), hero portraits, monsters and bosses are shipped. */
class PaintedArtTest {
    private fun drawable(name: String): File =
        listOf(File("src/main/res/drawable/$name.webp"), File("app/src/main/res/drawable/$name.webp")).firstOrNull { it.exists() }
            ?: File("src/main/res/drawable/$name.webp")

    @Test
    fun `every troop has a picture for every tier`() {
        for (t in TroopType.entries) for (n in 1..TroopTiers.MAX_TIER)
            assertTrue("troop_${t.firestoreField}_$n", drawable("troop_${t.firestoreField}_$n").exists())
    }

    @Test
    fun `every hero has a portrait`() {
        for (d in Heroes.ROSTER) assertTrue("hero_${d.key.lowercase()}", drawable("hero_${d.key.lowercase()}").exists())
    }

    @Test
    fun `monsters and bosses have art`() {
        for (n in 1..5) {
            assertTrue("monster_$n", drawable("monster_$n").exists())
            assertTrue("boss_$n", drawable("boss_$n").exists())
            // realm map markers (part 89)
            for (k in listOf("mon$n", "boss$n")) assertTrue(k, listOf(File("src/main/assets/mapsprites/$k.webp"), File("app/src/main/assets/mapsprites/$k.webp")).any { it.exists() })
        }
    }

    @Test
    fun `traps resource icons and realm sprites are painted`() {
        for (t in com.example.data.TrapType.entries) assertTrue("trap ${t.name}", drawable("trap_${t.name.lowercase()}").exists())
        for (r in listOf("food", "wood", "stone", "gold")) assertTrue("ic_res_$r", drawable("ic_res_$r").exists())
        assertTrue("dragon sprite", listOf(File("src/main/assets/mapsprites/dragon.webp"), File("app/src/main/assets/mapsprites/dragon.webp")).any { it.exists() })
    }

    @Test
    fun `item icons are shipped`() {
        for (n in listOf("shield", "cloak", "war_horn", "iron_ward", "teleport_random", "teleport_territory", "teleport_precise", "march_recall",
                "speedup", "build_speedup", "research_speedup", "train_speedup", "heal_speedup", "extinguish", "vip", "ration_seal",
                "builder_hammer", "talent_reset", "crate_food", "crate_wood", "crate_stone", "crate_gold",
                "rally_recall", "field_surgeon", "recruits", "elite_riders")) assertTrue("item_$n", drawable("item_$n").exists())
    }

    @Test
    fun `research branches have icons`() {
        for (b in com.example.data.ResearchBranch.entries) assertTrue("research_${b.name.lowercase()}", drawable("research_${b.name.lowercase()}").exists())
    }

    @Test
    fun `royal titles and decrees have icons`() {
        for (t in com.example.data.RoyalTitle.entries) assertTrue("royal_${t.name.lowercase()}", drawable("royal_${t.name.lowercase()}").exists())
        for (d in com.example.data.ServerDecree.entries) assertTrue("royal_${d.name.lowercase()}", drawable("royal_${d.name.lowercase()}").exists())
    }

    @Test
    fun `quests and events have icons`() {
        for (q in com.example.data.DailyQuest.entries) assertTrue("quest_${q.name.lowercase()}", drawable("quest_${q.name.lowercase()}").exists())
        for (e in com.example.data.EventKind.entries) assertTrue("event_${e.name.lowercase()}", drawable("event_${e.name.lowercase()}").exists())
    }

    @Test
    fun `vip perks have icons`() {
        for (v in com.example.data.VipPerk.entries) assertTrue("vip_${v.name.lowercase()}", drawable("vip_${v.name.lowercase()}").exists())
    }

    @Test
    fun `alliance tech tavern activity and nav have icons`() {
        for (n in com.example.data.AllianceNode.entries) assertTrue("tech_${n.name.lowercase()}", drawable("tech_${n.name.lowercase()}").exists())
        for (b in com.example.data.Banner.entries) assertTrue("tavern_${b.name.lowercase()}", drawable("tavern_${b.name.lowercase()}").exists())
        for (t in com.example.data.ActivityTask.entries) {
            val k = t.name.lowercase()
            assertTrue("activity_$k", drawable("activity_$k").exists() || drawable("quest_$k").exists())
        }
        for (k in listOf("nav_alliance", "nav_war_room", "nav_mail")) assertTrue(k, drawable(k).exists())
    }

    @Test
    fun `every event has a banner`() {
        for (e in com.example.data.EventKind.entries) assertTrue("event_banner_${e.name.lowercase()}", drawable("event_banner_${e.name.lowercase()}").exists())
    }

    @Test
    fun `every crest colour has a crest`() {
        for (c in listOf("crimson", "gold", "obsidian", "emerald", "royal")) assertTrue("crest_$c", drawable("crest_$c").exists())
    }

    @Test
    fun `realm 1 ships its 9 painted tiles`() {
        for (i in 0 until 9) assertTrue("realm-1/$i.jpg",
            listOf(File("src/main/assets/realms/realm-1/$i.jpg"), File("app/src/main/assets/realms/realm-1/$i.jpg")).any { it.exists() })
    }
}
