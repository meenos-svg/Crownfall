package com.example.ui

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.Bag
import com.example.data.GemItem
import com.example.data.PlayerEmpire
import com.example.data.Speedups
import com.example.data.formatCompact
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WeatheredAsh
import kotlinx.serialization.json.JsonObject

/** Rarity backgrounds, lowest to highest (grey, green, blue, purple, orange, gold). */
private val RarityBg = listOf(
    listOf(Color(0xFF6B6B6B), Color(0xFF2A2A2A)), listOf(Color(0xFF3FAE45), Color(0xFF14361A)),
    listOf(Color(0xFF3A7BE0), Color(0xFF0F2346)), listOf(Color(0xFF9B4FE0), Color(0xFF2E1248)),
    listOf(Color(0xFFE88A1F), Color(0xFF4A2408)), listOf(Color(0xFFF0C419), Color(0xFF4E3A05))
)

enum class ItemTab(val title: String, val icon: String) { ALL("All", "🎒"), RESOURCES("Resources", "🌾"), SPEEDUP("Speed up", "⏩"), WAR("War", "⚔"), OTHERS("Others", "❔") }

/** One stack in My Items (part 99). */
private data class BagStack(
    val key: String, val title: String, val blurb: String, val count: Long, val art: Int, val emoji: String,
    val rarity: Int, val tab: ItemTab,
    /** Crate: (resource, size). Gem item: the item. Speed-ups have neither (they're used from a timer). */
    val crate: Pair<String, Long>? = null, val gem: GemItem? = null
)

private val WarItems = setOf("SHIELD", "CLOAK", "WAR_HORN", "IRON_WARD", "TELEPORT", "MARCH_RECALL", "RALLY_RECALL", "EXTINGUISH")

private fun stacks(e: PlayerEmpire): List<BagStack> = buildList {
    val crateArt = mapOf("food" to R.drawable.item_crate_food, "timber" to R.drawable.item_crate_wood,
        "stone" to R.drawable.item_crate_stone, "gold" to R.drawable.item_crate_gold)
    Bag.RESOURCES.forEach { res ->
        Bag.sizes(res).forEachIndexed { i, size ->
            val n = Bag.count(e, res, size)
            if (n > 0) add(BagStack("crate:$res:$size", "${formatCompact(size)} ${Bag.label(res)}",
                "A sealed crate. Crated resources can't be plundered or eaten by your army until you open them.",
                n, crateArt.getValue(res), Bag.icon(res), i, ItemTab.RESOURCES, crate = res to size))
        }
    }
    listOf(5L to e.speedup5, 15L to e.speedup15, 60L to e.speedups).forEachIndexed { i, (m, n) ->
        if (n > 0) add(BagStack("speedup:$m", "${m}m Speed-up", "Cuts any timer. Use it from the timer's Speed Up button.",
            n, R.drawable.item_speedup, "⏱", 1 + i, ItemTab.SPEEDUP))
    }
    Speedups.KINDS.forEach { kind ->
        Speedups.TYPED_MINUTES.forEachIndexed { i, m ->
            val n = e.typedSpeedups["$kind:$m"] ?: 0L
            val art = when (kind) { "BUILD" -> R.drawable.item_build_speedup; "RESEARCH" -> R.drawable.item_research_speedup
                "TRAIN" -> R.drawable.item_train_speedup; else -> R.drawable.item_heal_speedup }
            val word = when (kind) { "BUILD" -> "Build"; "RESEARCH" -> "Research"; "TRAIN" -> "Training"; else -> "Heal" }
            if (n > 0) add(BagStack("typed:$kind:$m", "${if (m >= 60) "${m / 60}h" else "${m}m"} $word Speed-up",
                "Only for ${word.lowercase()} timers. Use it from the timer's Speed Up button.",
                n, art, "⏱", 1 + i, ItemTab.SPEEDUP))
        }
    }
    e.items.filterValues { it > 0 }.forEach { (key, n) ->
        val g = GemItem.entries.firstOrNull { it.name == key } ?: return@forEach
        val tab = when {
            WarItems.any { key.startsWith(it) } -> ItemTab.WAR
            key.contains("SPEEDUP") -> ItemTab.SPEEDUP
            else -> ItemTab.OTHERS
        }
        val rarity = when { g.gems >= 1_500 -> 4; g.gems >= 500 -> 3; g.gems >= 100 -> 2; else -> 1 }
        add(BagStack("gem:$key", g.title, g.blurb, n, itemArtRes(key), g.icon, rarity, tab, gem = g))
    }
}

/**
 * The bag (part 99): My Items as a grid by category, each with its rarity colour and count; tap one to open,
 * use or read it. Store opens the Gem Shop.
 */
@Composable
fun ItemsScreen(
    empire: PlayerEmpire,
    upkeepPerHour: Double?,
    onLoad: () -> Unit,
    onOpenCrate: (String, Long, Int?) -> Unit,
    onUseItem: (GemItem, JsonObject) -> Unit,
    onOpenStore: () -> Unit,
    onDismiss: () -> Unit,
    lootLog: List<com.example.data.LootLogEntry>? = null,
    onLoadLootLog: () -> Unit = {}
) {
    LaunchedEffect(Unit) { onLoad() }
    var logOpen by remember { mutableStateOf(false) }
    if (logOpen) LootLogSheet(lootLog, onLoadLootLog) { logOpen = false }
    var tab by remember { mutableStateOf(ItemTab.ALL) }
    var picked by remember { mutableStateOf<String?>(null) }
    val all = stacks(empire)
    val shown = if (tab == ItemTab.ALL) all else all.filter { it.tab == tab }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF111418), Color(0xFF0A0C0F))))
            .statusBarsPadding().navigationBarsPadding()) {
            // part 137: gold serif title, back chevron and the painted close medallion
            Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text("‹", color = ItemsGold, fontSize = 36.sp, modifier = Modifier.align(Alignment.CenterStart).clickable(onClick = onDismiss)
                    .padding(horizontal = 10.dp).testTag("items_back"))
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("ITEMS", color = Color(0xFFEBD3A0), fontSize = 28.sp, fontFamily = FontFamily.Serif, letterSpacing = 3.sp, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(60.dp).height(1.dp).background(ItemsGold)); Text(" ◆ ", color = ItemsGold, fontSize = 8.sp)
                        Box(Modifier.width(60.dp).height(1.dp).background(ItemsGold))
                    }
                }
                Image(painterResource(R.drawable.items_close), "Close", modifier = Modifier.align(Alignment.CenterEnd).size(44.dp)
                    .clip(CircleShape).clickable(onClick = onDismiss).testTag("items_close"))
            }
            // My Items / Store on the dark gold-rimmed bar
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).itemsPanel().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(0 to "My Items", 1 to "Store", 2 to "Loot Log").forEachIndexed { i, (which, label) ->
                    val mine = which == 0
                    if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight(0.6f).background(ItemsGold.copy(alpha = 0.5f)))
                    Column(Modifier.weight(1f).fillMaxHeight().clickable { when (which) { 1 -> onOpenStore(); 2 -> logOpen = true } }
                        .testTag(when (which) { 0 -> "items_mine"; 1 -> "items_store"; else -> "items_loot_log" }),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text(label, color = if (mine) ItemsGold else Color(0xFFD8D2C4), fontSize = 19.sp, fontFamily = FontFamily.Serif)
                        if (mine) GoldUnderline(110.dp)
                    }
                }
            }
            // category tabs: the painted gold icons; the chosen one gets a gold frame
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).itemsPanel().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                ItemTab.entries.forEachIndexed { i, t ->
                    if (i > 0) Box(Modifier.width(1.dp).height(50.dp).background(ItemsGold.copy(alpha = 0.4f)))
                    val on = t == tab
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                        .let { if (on) it.background(Color(0xFF221C12)).border(1.dp, ItemsGold, RoundedCornerShape(8.dp)) else it }
                        .clickable { tab = t }.padding(vertical = 6.dp).testTag("items_tab_${t.name}"),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                            val art = when (t) { ItemTab.RESOURCES -> R.drawable.items_ic_res; ItemTab.SPEEDUP -> R.drawable.items_ic_speed
                                ItemTab.WAR -> R.drawable.items_ic_war; ItemTab.OTHERS -> R.drawable.items_ic_dots; else -> 0 }
                            if (art != 0) Image(painterResource(art), null, modifier = Modifier.fillMaxSize(),
                                alpha = if (on) 1f else 0.6f)
                            else androidx.compose.foundation.Canvas(Modifier.size(22.dp)) {   // "All": four gold squares
                                val g = size.width * 0.12f; val c = (size.width - g) / 2
                                for (x in 0..1) for (y in 0..1) drawRoundRect(ItemsGold.copy(alpha = if (on) 1f else 0.6f),
                                    topLeft = androidx.compose.ui.geometry.Offset(x * (c + g), y * (c + g)), size = androidx.compose.ui.geometry.Size(c, c),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(c * 0.2f))
                            }
                        }
                        Text(t.title, color = if (on) ItemsGold else Color(0xFFB8B2A4), fontSize = 11.sp, fontFamily = FontFamily.Serif, maxLines = 1)
                    }
                }
            }
            upkeepPerHour?.takeIf { tab == ItemTab.ALL || tab == ItemTab.RESOURCES }?.let {
                Text("Your army eats ${formatCompact(Math.round(it))} Food an hour. Crated food is safe until opened.",
                    color = WeatheredAsh, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
            }
            if (shown.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text("Nothing here yet. Crates, speed-ups and spells you win or buy land in your bag.", color = WeatheredAsh,
                        fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(32.dp))
                }
            } else {
                LazyVerticalGrid(GridCells.Fixed(4), Modifier.fillMaxWidth().weight(1f).padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(shown, key = { it.key }) { s -> ItemCell(s) { picked = s.key } }
                }
            }
        }
        // details of the tapped stack
        all.firstOrNull { it.key == picked }?.let { s ->
            Dialog(onDismissRequest = { picked = null }) {
                Column(Modifier.background(Color(0xFF1E1B18), RoundedCornerShape(12.dp)).border(1.dp, CrownGold.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(96.dp)) { ItemCell(s) {} }
                    Text(s.title, color = CrownGold, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("Owned: ${formatCompact(s.count)}", color = ParchmentIvory, fontSize = 14.sp)
                    Text(s.blurb, color = WeatheredAsh, fontSize = 13.sp, textAlign = TextAlign.Center)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        s.crate?.let { (res, size) ->
                            ItemButton("Open 1", "item_open_one") { onOpenCrate(res, size, 1); if (s.count <= 1) picked = null }
                            if (s.count > 1) ItemButton("Open all", "item_open_all") { onOpenCrate(res, size, null); picked = null }
                        }
                        s.gem?.let { g ->
                            if (g == GemItem.TELEPORT_PRECISE) Text("Use it from the map: tap open ground, then Teleport.", color = WeatheredAsh, fontSize = 12.sp, textAlign = TextAlign.Center)
                            else if (g.direct) ItemButton("Use", "item_use") { onUseItem(g, JsonObject(emptyMap())); picked = null }
                            else Text(g.usedFrom ?: "", color = WeatheredAsh, fontSize = 12.sp, textAlign = TextAlign.Center)
                        }
                        ItemButton("Close", "item_close", gold = false) { picked = null }
                    }
                }
            }
        }
    }
}

private val ItemsGold = Color(0xFFE2BC6A)

/** The dark panel with a thin gold rim and clipped corners (the painted bars' look). */
private fun Modifier.itemsPanel() = this
    .clip(androidx.compose.foundation.shape.CutCornerShape(10.dp))
    .background(Brush.verticalGradient(listOf(Color(0xFF1E1D20), Color(0xFF151417))))
    .border(1.dp, ItemsGold.copy(alpha = 0.7f), androidx.compose.foundation.shape.CutCornerShape(10.dp))

@Composable
private fun GoldUnderline(width: androidx.compose.ui.unit.Dp) {
    Box(Modifier.padding(top = 3.dp).width(width).height(2.dp)
        .background(Brush.horizontalGradient(listOf(Color.Transparent, ItemsGold, Color(0xFFFFF0B0), ItemsGold, Color.Transparent))))
}

/** One stack in its painted slot frame: a soft glow in its rarity colour, the item, the count in a gold-rimmed tag. */
@Composable
private fun ItemCell(s: BagStack, onClick: () -> Unit) {
    val bg = RarityBg[s.rarity.coerceIn(0, RarityBg.size - 1)]
    Box(Modifier.aspectRatio(1f).clickable(onClick = onClick).testTag("item_${s.key}")) {
        Box(Modifier.fillMaxSize().padding(7.dp).background(Brush.radialGradient(listOf(bg[0].copy(alpha = 0.55f), Color.Transparent))))
        Image(painterResource(R.drawable.items_slot), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        if (s.art != 0) Image(painterResource(s.art), s.title, modifier = Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 16.dp))
        else Text(s.emoji, fontSize = 30.sp, modifier = Modifier.align(Alignment.Center))
        Text(formatCompact(s.count), color = Color(0xFFF2E6C8), fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 6.dp, bottom = 6.dp)
                .background(Color(0xE6121014), RoundedCornerShape(6.dp)).border(1.dp, ItemsGold.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 1.dp))
    }
}

@Composable
private fun ItemButton(label: String, tag: String, gold: Boolean = true, onClick: () -> Unit) {
    Text(label, color = if (gold) Color(0xFF14110F) else CrownGold, fontSize = 15.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (gold) CrownGold else Color(0x33FFFFFF))
            .clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 8.dp).testTag(tag))
}
