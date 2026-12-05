package com.example.ui

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Shadow
import com.example.R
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
                HeroesHeader(st.medals, st.tomes, actions.onOpenTavern, onDismiss)
                Text("Leading ${st.march.size}/${st.slots} heroes", color = CrownGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("Leading heroes add their bonuses to every battle and march. Castle 10 and 20 open more slots.",
                    color = WeatheredAsh, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = actions.onOpenArena, border = BorderStroke(1.dp, CrownGold), modifier = Modifier.weight(1f).testTag("heroes_arena")) { Text("🏟 Arena", color = CrownGold) }
                    OutlinedButton(onClick = actions.onOpenExpedition, border = BorderStroke(1.dp, CrownGold), modifier = Modifier.weight(1f).testTag("heroes_expedition")) { Text("🗺 Expedition", color = CrownGold) }
                }
                Spacer(Modifier.height(8.dp))
                LazyVerticalGrid(columns = GridCells.Fixed(3), horizontalArrangement = Arrangement.spacedBy(6.dp),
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

// heroes_header.webp, 1767 x 582: medals and tomes plaques (left), Tavern and Close (right)
private const val HH_W = 1767f
private const val HH_H = 582f

/** The painted title bar: medals and XP tomes (live), Tavern and Close. */
@Composable
private fun HeroesHeader(medals: Long, tomes: Long, onTavern: () -> Unit, onClose: () -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(HH_W / HH_H)) {
        val w = maxWidth; val h = maxHeight
        fun bx(x0: Float, y0: Float, x1: Float, y1: Float) =
            Modifier.offset(x = w * (x0 / HH_W), y = h * (y0 / HH_H)).size(w * ((x1 - x0) / HH_W), h * ((y1 - y0) / HH_H))
        Image(painterResource(R.drawable.heroes_header), "Heroes", contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize())
        @Composable
        fun Num(v: Long, m: Modifier) = Box(m, contentAlignment = Alignment.CenterStart) {
            Text(formatCompact(v), color = Color(0xFFF2D272), fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, maxLines = 1,
                style = TextStyle(shadow = Shadow(Color.Black, blurRadius = 4f)))
        }
        Num(medals, bx(335f, 165f, 490f, 255f).testTag("heroes_medals"))
        Num(tomes, bx(345f, 322f, 490f, 410f).testTag("heroes_tomes"))
        Box(bx(1255f, 145f, 1590f, 290f).clickable(onClick = onTavern).testTag("heroes_tavern"))
        Box(bx(1255f, 310f, 1590f, 450f).clickable(onClick = onClose).testTag("heroes_close"))
    }
}

/** The painted card for each rarity (blue Rare, purple Epic, gold Legendary, red Sovereign). */
private fun cardArt(r: com.example.data.HeroRarity) = when (r) {
    com.example.data.HeroRarity.RARE -> R.drawable.hero_card_rare
    com.example.data.HeroRarity.EPIC -> R.drawable.hero_card_epic
    com.example.data.HeroRarity.LEGENDARY -> R.drawable.hero_card_legendary
    com.example.data.HeroRarity.SOVEREIGN -> R.drawable.hero_card_sovereign
}

// hero_card_*.webp, 300 x 450: the portrait window, five star centres, the level plaque
private const val HC_W = 300f
private const val HC_H = 450f
private val HC_STARS = floatArrayOf(91f, 120f, 150f, 179f, 208f)

@Composable
private fun HeroCard(d: HeroDef, h: OwnedHero, leading: Boolean, onClick: () -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxWidth().aspectRatio(HC_W / HC_H).clickable(onClick = onClick).testTag("hero_${d.key}")
    ) {
        val w = maxWidth; val ht = maxHeight
        fun bx(x0: Float, y0: Float, x1: Float, y1: Float) =
            Modifier.offset(x = w * (x0 / HC_W), y = ht * (y0 / HC_H)).size(w * ((x1 - x0) / HC_W), ht * ((y1 - y0) / HC_H))
        Image(painterResource(cardArt(d.rarity)), null, contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize())
        // the portrait fills the card's window
        val art = heroArt(d.key)
        Box(bx(46f, 66f, 256f, 276f).clip(RoundedCornerShape(3.dp)), contentAlignment = Alignment.Center) {
            if (art != 0) Image(painterResource(art), d.name, contentScale = ContentScale.Crop,
                colorFilter = if (h.summoned) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }),
                alpha = if (h.summoned) 1f else 0.55f, modifier = Modifier.fillMaxSize())
            else Text(d.icon, fontSize = 30.sp)
        }
        // name across the foot of the portrait
        Text(d.name.substringBefore(","), color = if (h.summoned) ParchmentIvory else WeatheredAsh, fontSize = 10.sp,
            fontWeight = FontWeight.Bold, maxLines = 1, textAlign = TextAlign.Center,
            modifier = bx(46f, 250f, 256f, 276f).background(Color(0xAA000000)).wrapContentHeight(Alignment.CenterVertically))
        // the painted stars: the ones not earned yet are darkened
        HC_STARS.forEachIndexed { i, cx ->
            if (i >= h.stars) Box(bx(cx - 12f, 296f, cx + 12f, 320f).clip(CircleShape).background(Color(0xB80B0806)))
        }
        Box(bx(70f, 322f, 232f, 352f), contentAlignment = Alignment.Center) {
            Text(
                if (h.summoned) "Lv. ${h.level} / ${d.rarity.maxLevel}" else "${h.shards}/${Heroes.starCost(d, 1)} shards",
                color = Color(0xFFF2E6C8), fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, maxLines = 1
            )
        }
        if (leading) Text("LEADING", color = Color(0xFF1A120B), fontSize = 8.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopStart).offset(x = w * (40f / HC_W), y = ht * (64f / HC_H))
                .background(CrownGold, RoundedCornerShape(3.dp)).padding(horizontal = 4.dp))
    }
}

// hero_detail_frame.webp, 962 x 1701: the portrait window, the lower panel, seven diamonds (the middle five are stars)
private const val HD_W = 962f
private const val HD_H = 1701f
private val HD_STARS = floatArrayOf(298f, 387f, 481f, 570f, 659f)

/** The hero in the painted frame: portrait in the window, name and rarity under it, level and XP, stars in the diamonds. */
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.HeroDetailCard(d: HeroDef, h: OwnedHero, st: HeroState) {
    val c = Color(d.rarity.color)
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxWidth(0.92f).align(Alignment.CenterHorizontally).aspectRatio(HD_W / HD_H).testTag("hero_portrait")
    ) {
        val w = maxWidth; val ht = maxHeight
        fun bx(x0: Float, y0: Float, x1: Float, y1: Float) =
            Modifier.offset(x = w * (x0 / HD_W), y = ht * (y0 / HD_H)).size(w * ((x1 - x0) / HD_W), ht * ((y1 - y0) / HD_H))
        Image(painterResource(R.drawable.hero_detail_frame), null, contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize())
        val art = heroArt(d.key)
        Box(bx(168f, 300f, 794f, 1030f).clip(RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp, bottomStart = 4.dp, bottomEnd = 4.dp)),
            contentAlignment = Alignment.Center) {
            if (art != 0) Image(painterResource(art), d.name, contentScale = ContentScale.Crop,
                colorFilter = if (h.summoned) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }),
                alpha = if (h.summoned) 1f else 0.6f, modifier = Modifier.fillMaxSize())
            else Text(d.icon, fontSize = 64.sp)
        }
        Column(bx(160f, 1130f, 802f, 1320f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(d.name, color = ParchmentIvory, fontSize = 19.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, maxLines = 1,
                style = TextStyle(shadow = Shadow(Color.Black, blurRadius = 4f)))
            Text("${d.rarity.title} • ${d.classLabel}", color = c, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            if (h.summoned) {
                Text("Lv ${h.level} / ${Heroes.levelCap(d, st.lordLevel)}  •  Power ${formatCompact(Heroes.power(d, h))}",
                    color = Color(0xFFF2E6C8), fontSize = 12.sp)
                if (h.level < 50) {
                    val lo = Heroes.xpFor(h.level); val hi = Heroes.xpFor(h.level + 1)
                    Box(Modifier.padding(top = 4.dp).fillMaxWidth(0.8f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xCC000000))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(((h.xp - lo).toFloat() / (hi - lo).coerceAtLeast(1)).coerceIn(0f, 1f)).background(c))
                    }
                }
            } else Text("${h.shards} / ${Heroes.starCost(d, 1)} shards to summon", color = WeatheredAsh, fontSize = 12.sp)
        }
        // stars: the middle five diamonds light up gold
        HD_STARS.forEachIndexed { i, cx ->
            if (i < h.stars) Box(bx(cx - 24f, 1352f, cx + 24f, 1400f), contentAlignment = Alignment.Center) {
                Text("★", color = Color(0xFFFFD45C), fontSize = 18.sp, style = TextStyle(shadow = Shadow(Color(0xFFFFA000), blurRadius = 10f)))
            }
        }
    }
}

@Composable
private fun HeroDetail(d: HeroDef, st: HeroState, a: HeroActions, onDismiss: () -> Unit) {
    val h = st.of(d.key)
    val c = Color(d.rarity.color)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = Color(0xFF0B0806), modifier = Modifier.fillMaxSize()) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                HeroDetailCard(d, h, st)   // part 137: the painted frame with portrait, name, level and stars
                Text("${d.title} • from ${d.source}", color = c, fontSize = 12.sp)
                if (!h.summoned) {
                    val cost = Heroes.starCost(d, 1)
                    Text("Shards ${h.shards} / $cost to summon.", color = WeatheredAsh, fontSize = 13.sp)
                    GildedButton("Summon", onClick = { a.onAscend(d.key) }, enabled = h.shards >= cost, modifier = Modifier.fillMaxWidth().testTag("hero_summon"))
                    Text("Shards drop from monsters, rally bosses and the daily chest.", color = WeatheredAsh, fontSize = 11.sp)
                } else {
                    val cap = Heroes.levelCap(d, st.lordLevel)
                    if (cap < d.rarity.maxLevel) Text("Your Lord level caps this hero at Lv $cap.", color = WeatheredAsh, fontSize = 11.sp)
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
