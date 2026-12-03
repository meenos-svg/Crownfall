package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.OutlinedTextField
import com.example.data.GemItem
import com.example.data.SERVER_MAP_SCALE
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.example.data.GemShop
import com.example.data.PlayerEmpire
import com.example.data.formatCompact
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WeatheredAsh

private val GemBlue = Color(0xFF7FD6FF)

/** "💎 1,250" pill for the top bar; tap opens the Gem Shop. */
@Composable
fun GemBadge(e: PlayerEmpire, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.background(Color(0xCC10202A), RoundedCornerShape(6.dp)).border(BorderStroke(1.dp, GemBlue.copy(alpha = 0.7f)), RoundedCornerShape(6.dp))
            .clickable(onClick = onClick).padding(horizontal = 7.dp, vertical = 3.dp).testTag("hud_gems"),
        verticalAlignment = Alignment.CenterVertically
    ) { Text("💎 ${formatCompact(e.gems)}", color = GemBlue, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
}

/** The Gem Shop (part 61): shields, war buffs, teleports, speed-ups and more, paid in Gems. */
@Composable
fun GemShopScreen(empire: PlayerEmpire, nowMs: Long, onBuy: (GemItem, JsonObject) -> Unit, onDismiss: () -> Unit, honor: Boolean = false,
                  onUse: (GemItem, JsonObject) -> Unit = { _, _ -> },
                  store: com.example.data.AllianceStoreState? = null, onStock: (GemItem, Int) -> Unit = { _, _ -> },
                  onBuyToBag: ((GemItem, Int) -> Unit)? = null) {
    var confirm by remember { mutableStateOf<GemItem?>(null) }
    var stockOf by remember { mutableStateOf<GemItem?>(null) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0E1A22), Color(0xFF06090C))))) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (honor) "ALLIANCE SHOP" else "GEM SHOP", color = GemBlue, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                        Text(if (honor) "🏅 %,d Honor Coins".format(empire.honorCoins) else "💎 %,d Gems".format(empire.gems), color = ParchmentIvory, fontSize = 14.sp)
                        if (honor && store != null) Text("💰 %,d Alliance Funds".format(store.funds), color = WeatheredAsh, fontSize = 12.sp)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Close", tint = CrownGold) }
                }
                GemShop.activeBuffs(empire, nowMs).takeIf { it.isNotEmpty() }?.let {
                    Text(it.joinToString("   "), color = Color(0xFF7CE36A), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 18.dp))
                }
                Text(if (honor) "Honor Coins come from alliance tech donations, helps (30) and joining rallies (500). " +
                        "Items come from the alliance's stock: R4/R5 restock with Alliance Funds."
                     else "Gems come from the daily chest (300), alliance chests and VIP. More sources are on the way.",
                    color = WeatheredAsh, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp))
                LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GemItem.SECTIONS.forEach { sec ->
                        item(key = "h_$sec") {
                            Text(sec.uppercase(), color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                                modifier = Modifier.padding(top = 8.dp, start = 4.dp))
                        }
                        items(GemItem.entries.filter { it.section == sec && (!honor || it.honor != null) }, key = { it.name }) { item ->
                            val owned = if (honor) 0L else (empire.items[item.name] ?: 0L)
                            val left = if (honor) store?.stock?.get(item.name) else null
                            val why0 = if (owned > 0 && item.direct) null else GemShop.blocker(empire, item, nowMs, honor)
                                ?: if (honor && store != null && (left ?: 0) <= 0) "Sold out: R4/R5 can restock it" else null
                            // part 128: something you can't use right now can still go into the bag
                            val bagOk = !honor && onBuyToBag != null && item.stockable && empire.gems >= item.gems
                            val why = if (why0 != null && bagOk) null else why0
                            Row(
                                Modifier.fillMaxWidth().background(Color(0x22FFFFFF), RoundedCornerShape(10.dp))
                                    .border(BorderStroke(1.dp, if (why == null) GemBlue.copy(alpha = 0.5f) else Color(0x22FFFFFF)), RoundedCornerShape(10.dp))
                                    .clickable(enabled = why == null) { confirm = item }.padding(10.dp).testTag("gem_${item.name}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ItemIcon(item.name, item.icon, 36.dp, Modifier.width(40.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(item.title, color = ParchmentIvory, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(item.blurb, color = WeatheredAsh, fontSize = 11.sp)
                                    if (why != null) Text(why, color = Color(0xFFE08A7A), fontSize = 11.sp)
                                    else if (why0 != null) Text("$why0 (you can still buy it for your bag)", color = Color(0xFFE0B87A), fontSize = 11.sp)
                                    if (owned > 0) Text("You own $owned: tap to use one free", color = Color(0xFF7CE36A), fontSize = 11.sp)
                                    if (honor && store != null) Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("In stock: ${left ?: 0}", color = if ((left ?: 0) > 0) Color(0xFF7CE36A) else Color(0xFFE08A7A), fontSize = 11.sp)
                                        if (store.canStock) Text("  + Restock", color = CrownGold, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                            modifier = Modifier.clickable { stockOf = item }.padding(horizontal = 6.dp, vertical = 2.dp).testTag("stock_${item.name}"))
                                    }
                                }
                                Text(if (honor) "🏅 ${formatCompact(item.honor ?: 0)}" else "💎 ${formatCompact(item.gems)}", color = if (why == null) GemBlue else WeatheredAsh, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        }
    }
    stockOf?.let { item ->
        val price = store?.fundPrice?.get(item.name) ?: (item.honor ?: 0L)
        AlertDialog(
            onDismissRequest = { stockOf = null },
            title = { Text("Restock ${item.title}") },
            text = { Text("Spend Alliance Funds to add stock members can buy with Honor Coins.\n\n💰 ${formatCompact(price)} each • you have 💰 ${formatCompact(store?.funds ?: 0L)}") },
            confirmButton = {
                Row {
                    listOf(1, 5, 10).forEach { q ->
                        TextButton(enabled = (store?.funds ?: 0L) >= price * q, onClick = { onStock(item, q); stockOf = null }) { Text("+$q") }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { stockOf = null }) { Text("Cancel") } }
        )
    }
    confirm?.let { item ->
        var x by remember(item) { mutableStateOf(empire.coordX.toString()) }
        var y by remember(item) { mutableStateOf(empire.coordY.toString()) }
        val precise = item == GemItem.TELEPORT_PRECISE
        val sx = x.toLongOrNull(); val sy = y.toLongOrNull()
        val spotOk = !precise || (sx != null && sy != null && sx in 0 until com.example.data.REALM_SQUARES.toInt() && sy in 0 until com.example.data.REALM_SQUARES.toInt())
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(item.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${item.blurb}\n\nSpend " + (if (honor) "🏅 ${formatCompact(item.honor ?: 0)}" else "💎 ${formatCompact(item.gems)}") + "?")
                    if (precise) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(x, { x = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f), label = { Text("X") }, singleLine = true)
                        OutlinedTextField(y, { y = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f), label = { Text("Y") }, singleLine = true)
                    }
                }
            },
            confirmButton = {
                val have = (empire.items[item.name] ?: 0L) > 0 && !honor
                val useBlock = if (have && item.direct) null else GemShop.blocker(empire, item, nowMs, honor)
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(enabled = spotOk && useBlock == null, onClick = {
                        val arg = if (precise) buildJsonObject {
                            put("x", (sx!! * SERVER_MAP_SCALE + SERVER_MAP_SCALE / 2).toInt()); put("y", (sy!! * SERVER_MAP_SCALE + SERVER_MAP_SCALE / 2).toInt())
                        } else JsonObject(emptyMap())
                        if (have) onUse(item, arg) else onBuy(item, arg); confirm = null
                    }, modifier = Modifier.testTag("gem_buy_use")) {
                        Text(if (have) "Use one" else if (!honor && !item.stockable) "Buy" else "Buy & use now")
                    }
                    if (!honor && onBuyToBag != null && item.stockable) {
                        TextButton(enabled = empire.gems >= item.gems, onClick = { onBuyToBag(item, 1); confirm = null },
                            modifier = Modifier.testTag("gem_buy_bag")) { Text("Buy 1 for my bag") }
                        if (empire.gems >= item.gems * 5) TextButton(onClick = { onBuyToBag(item, 5); confirm = null }) { Text("Buy 5 for my bag") }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } }
        )
    }
}
