package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import android.annotation.SuppressLint
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.HeroDef
import com.example.data.HeroState
import com.example.data.Heroes
import com.example.data.OwnedHero
import com.example.data.formatCompact
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ForgedIron
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WeatheredAsh

/** Everything a lord's heroes need: summon & stars, XP Tomes, skills, and who leads the marches (part 58). */
data class HeroActions(
    val state: HeroState = HeroState(),
    val onLoad: () -> Unit = {},
    val onAscend: (String) -> Unit = {},
    val onTomes: (String, Int) -> Unit = { _, _ -> },
    val onSkill: (String, Int) -> Unit = { _, _ -> },
    val onSetMarch: (List<String>) -> Unit = {},
    val onOpenTavern: () -> Unit = {},
    val onOpenArena: () -> Unit = {},
    val onOpenExpedition: () -> Unit = {}
)

@Composable
fun HeroesScreen(actions: HeroActions, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { actions.onLoad() }
    val st = actions.state
    var open by remember { mutableStateOf<String?>(null) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = ForgedIron, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Heroes", color = CrownGold, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = actions.onOpenTavern, border = BorderStroke(1.dp, CrownGold), modifier = Modifier.testTag("heroes_tavern")) { Text("🍺 Tavern", color = CrownGold) }
                    Spacer(Modifier.width(6.dp))
                    OutlinedButton(onClick = onDismiss, border = BorderStroke(1.dp, CrownGold)) { Text("Close", color = CrownGold) }
                }
                Text("🎖 ${formatCompact(st.medals)} medals • 📘 ${formatCompact(st.tomes)} XP tomes • leading ${st.march.size}/${st.slots}",
                    color = WeatheredAsh, fontSize = 12.sp)
                Text("Leading heroes add their bonuses to every battle and march. Castle 10 and 20 open more slots.",
                    color = WeatheredAsh, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = actions.onOpenArena, border = BorderStroke(1.dp, CrownGold), modifier = Modifier.weight(1f).testTag("heroes_arena")) { Text("🏟 Arena", color = CrownGold) }
                    OutlinedButton(onClick = actions.onOpenExpedition, border = BorderStroke(1.dp, CrownGold), modifier = Modifier.weight(1f).testTag("heroes_expedition")) { Text("🗺 Expedition", color = CrownGold) }
                }
                Spacer(Modifier.height(8.dp))
                LazyVerticalGrid(columns = GridCells.Fixed(3), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(Heroes.ROSTER, key = { it.key }) { d ->
                        HeroCard(d, st.of(d.key), leading = d.key in st.march) { open = d.key }
                    }
                }
            }
        }
    }
    open?.let { key -> Heroes.def(key)?.let { d -> HeroDetail(d, st, actions, onDismiss = { open = null }) } }
}

@Composable
private fun HeroCard(d: HeroDef, h: OwnedHero, leading: Boolean, onClick: () -> Unit) {
    val c = Color(d.rarity.color)
    Column(Modifier.background(Color(0xFF1E1A24), RoundedCornerShape(10.dp)).border(2.dp, if (leading) CrownGold else c.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
        .clickable(onClick = onClick).padding(8.dp).testTag("hero_${d.key}"), horizontalAlignment = Alignment.CenterHorizontally) {
        val art = heroArt(d.key)
        if (art != 0) {
            Image(painterResource(art), d.name, contentScale = ContentScale.Crop,
                colorFilter = if (h.summoned) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }),
                alpha = if (h.summoned) 1f else 0.6f,
                modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)).border(1.dp, c.copy(alpha = 0.8f), RoundedCornerShape(8.dp)))
        } else {
            Box(Modifier.size(48.dp).background(c.copy(alpha = if (h.summoned) 0.35f else 0.12f), RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
                Text(d.icon, fontSize = 24.sp)
            }
        }
        Text(d.name.substringBefore(","), color = if (h.summoned) ParchmentIvory else WeatheredAsh, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2)
        Text(if (h.summoned) "★".repeat(h.stars) + " Lv ${h.level}" else "${h.shards}/${Heroes.starCost(d, 1)} shards",
            color = c, fontSize = 10.sp)
        if (leading) Text("LEADING", color = CrownGold, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun HeroDetail(d: HeroDef, st: HeroState, a: HeroActions, onDismiss: () -> Unit) {
    val h = st.of(d.key)
    val c = Color(d.rarity.color)
    Dialog(onDismissRequest = onDismiss) {
        Surface(color = ForgedIron, border = BorderStroke(2.dp, c), shape = RoundedCornerShape(12.dp)) {
            Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val art = heroArt(d.key)
                if (art != 0) Image(painterResource(art), d.name, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp)).border(2.dp, c, RoundedCornerShape(10.dp)).testTag("hero_portrait"))
                Text("${d.icon} ${d.name}", color = ParchmentIvory, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("${d.rarity.title} • ${d.title} • from ${d.source}", color = c, fontSize = 12.sp)
                if (!h.summoned) {
                    val cost = Heroes.starCost(d, 1)
                    Text("Shards ${h.shards} / $cost to summon.", color = WeatheredAsh, fontSize = 13.sp)
                    GildedButton("Summon", onClick = { a.onAscend(d.key) }, enabled = h.shards >= cost, modifier = Modifier.fillMaxWidth().testTag("hero_summon"))
                    Text("Shards drop from monsters, rally bosses and the daily chest.", color = WeatheredAsh, fontSize = 11.sp)
                } else {
                    Text("★".repeat(h.stars) + "☆".repeat(5 - h.stars), color = CrownGold, fontSize = 20.sp)
                    val cap = Heroes.levelCap(d, st.lordLevel)
                    Text("Level ${h.level} / $cap" + if (cap < d.rarity.maxLevel) " (your Lord level caps it)" else "", color = ParchmentIvory, fontSize = 13.sp)
                    if (h.level < 50) {
                        val lo = Heroes.xpFor(h.level); val hi = Heroes.xpFor(h.level + 1)
                        LinearProgressIndicator(progress = { ((h.xp - lo).toFloat() / (hi - lo).coerceAtLeast(1)).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(), color = c)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { a.onTomes(d.key, 1) }, enabled = st.tomes > 0 && h.level < cap) { Text("📘 +1", color = CrownGold) }
                        OutlinedButton(onClick = { a.onTomes(d.key, 10) }, enabled = st.tomes > 0 && h.level < cap) { Text("📘 +10", color = CrownGold) }
                        OutlinedButton(onClick = { a.onTomes(d.key, 9999) }, enabled = st.tomes > 0 && h.level < cap) { Text("📘 Max", color = CrownGold) }
                    }
                    Text(Heroes.passiveText(d, h) +
                        " • March +${formatCompact(Heroes.marchCap(d, h))} • Power ${formatCompact(Heroes.power(d, h))}",
                        color = WeatheredAsh, fontSize = 12.sp)
                    if (h.stars < 5) {
                        val cost = Heroes.starCost(d, h.stars + 1)
                        GildedButton("Ascend to ${h.stars + 1}★ (${h.shards}/$cost shards)", onClick = { a.onAscend(d.key) },
                            enabled = h.shards >= cost, modifier = Modifier.fillMaxWidth().testTag("hero_ascend"))
                    }
                    Text("SKILLS (medals: ${formatCompact(st.medals)})", color = CrownGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    d.skills.forEachIndexed { i, name ->
                        val idx = i + 1
                        val lv = h.skills.getOrElse(i) { 0 }
                        val openSk = Heroes.skillOpen(d, h.stars, idx)
                        val cap2 = Heroes.skillCap(h.stars)
                        val what = when (idx) {
                            1 -> "Every 4th round +${"%.0f".format(Heroes.skillFactor(d, h) * 0.2)}% damage (factor ${"%.0f".format(Heroes.skillFactor(d, h))}%)"
                            2 -> "Passive: " + d.passive.keys.joinToString(", ") { Heroes.passiveLabel(it) }
                            3 -> "March capacity +${formatCompact(Heroes.marchCap(d, h))}"
                            else -> "+${"%.1f".format(0.5 * lv)}% class damage"
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("$name  Lv $lv/${if (openSk) cap2 else 10}", color = if (openSk) ParchmentIvory else WeatheredAsh, fontSize = 13.sp)
                                Text(if (openSk) what else "Unlocks at ${if (idx == 4) 5 else idx}★", color = WeatheredAsh, fontSize = 11.sp)
                            }
                            if (openSk && lv < cap2) {
                                val cost = Heroes.medalCost(d, lv + 1)
                                OutlinedButton(onClick = { a.onSkill(d.key, idx) }, enabled = st.medals >= cost) { Text("🎖 ${formatCompact(cost)}", color = CrownGold, fontSize = 12.sp) }
                            }
                        }
                    }
                    val leading = d.key in st.march
                    GildedButton(if (leading) "Stop leading" else "Lead marches", onClick = {
                        a.onSetMarch(if (leading) st.march - d.key else (st.march + d.key).takeLast(st.slots))
                    }, modifier = Modifier.fillMaxWidth().testTag("hero_lead"))
                }
                Spacer(Modifier.width(4.dp))
                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Back", color = CrownGold) }
            }
        }
    }
}

/** Painted hero portrait: res/drawable/hero_<key>.webp (hero_kaelor…), part 87. 0 when not painted yet. */
@SuppressLint("DiscouragedApi")
@Composable
internal fun heroArt(key: String): Int {
    val ctx = LocalContext.current
    return remember(key) { ctx.resources.getIdentifier("hero_${key.lowercase()}", "drawable", ctx.packageName) }
}
