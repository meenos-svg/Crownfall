package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.PlayerEmpire
import com.example.data.Vip
import com.example.data.VipItem
import com.example.data.VipStore
import com.example.data.formatCompact
import com.example.data.formatCountdown
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WeatheredAsh

private val StoreGold = Color(0xFFF1D58A)

/**
 * The VIP Store: open only while VIP is running. Each item shows its price in Gold, how many you can
 * still buy today, and a lock if it needs a higher VIP level. Daily limits reset at midnight UTC.
 */
@Composable
fun VipStoreScreen(
    empire: PlayerEmpire,
    nowMs: Long,
    bought: Map<String, Int>,
    onBuy: (VipItem) -> Unit,
    onActivate: () -> Unit,
    onDismiss: () -> Unit
) {
    val active = Vip.active(empire, nowMs)
    val level = Vip.level(empire.vipPoints)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF221A10), Color(0xFF120E0A))))
            .statusBarsPadding().navigationBarsPadding()) {
            // ---- title
            Box(Modifier.fillMaxWidth().background(Color(0xFF0E0B08)).padding(vertical = 4.dp)) {
                IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterStart).testTag("vip_store_close")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = StoreGold)
                }
                Text("♛ VIP Store", color = StoreGold, fontSize = 24.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center))
            }
            // ---- status strip
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("VIP $level", color = StoreGold, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(if (active) "Open • VIP ${formatCountdown(empire.vipUntilMs - nowMs)} left" else "Closed • VIP inactive",
                        color = if (active) Color(0xFF7CE36A) else Color(0xFFE08A7A), fontSize = 12.sp)
                }
                Text("🪙 ${formatCompact(empire.gold)}", color = StoreGold, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Text("Limits reset every day at midnight UTC. Higher VIP levels unlock more.", color = WeatheredAsh, fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 14.dp))

            Box(Modifier.weight(1f).fillMaxWidth()) {
                LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize().padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(VipItem.entries.toList(), key = { it.key }) { item ->
                        StoreCard(item, level, bought[item.key] ?: 0, VipStore.blocker(empire, item, bought[item.key] ?: 0, nowMs)) { onBuy(item) }
                    }
                }
                if (!active) {
                    // closed sign over the shelves
                    Box(Modifier.fillMaxSize().background(Color(0xB3000000)), contentAlignment = Alignment.Center) {
                        Column(Modifier.padding(28.dp).background(Color(0xFF2A2014), RoundedCornerShape(12.dp))
                            .border(BorderStroke(1.5.dp, StoreGold), RoundedCornerShape(12.dp)).padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("🔒", fontSize = 40.sp)
                            Text("The VIP Store is closed", color = StoreGold, fontSize = 19.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
                            Spacer(Modifier.height(6.dp))
                            Text("Activate VIP to shop. Logging in every day also gives you a day of VIP.", color = ParchmentIvory,
                                fontSize = 14.sp, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(12.dp))
                            VipButton("Activate VIP", gold = false, modifier = Modifier.fillMaxWidth().testTag("vip_store_activate")) { onActivate() }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StoreCard(item: VipItem, level: Int, bought: Int, why: String?, onBuy: () -> Unit) {
    val locked = level < item.minLevel
    val daily = item.daily(level)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF3A2C18), Color(0xFF241A0E))))
            .border(BorderStroke(1.dp, if (why == null) StoreGold else Color(0xFF5A4A30)), RoundedCornerShape(10.dp))
            .padding(10.dp).testTag("vip_item_${item.key}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(58.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFF6A5020), Color(0xFF2A1E0C))))
            .border(BorderStroke(1.dp, StoreGold.copy(alpha = 0.6f)), CircleShape).alpha(if (locked) 0.45f else 1f),
            contentAlignment = Alignment.Center) { Text(item.icon, fontSize = 28.sp) }
        Spacer(Modifier.height(6.dp))
        Text(item.title, color = ParchmentIvory, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(item.blurb, color = WeatheredAsh, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.height(30.dp))
        Spacer(Modifier.height(4.dp))
        Text(if (locked) "🔒 VIP ${item.minLevel}" else "Today: ${(daily - bought).coerceAtLeast(0)} / $daily left",
            color = if (locked) Color(0xFFE08A7A) else StoreGold.copy(alpha = 0.85f), fontSize = 11.sp)
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                .background(if (why == null) Brush.verticalGradient(listOf(Color(0xFF5FA845), Color(0xFF2E6B22)))
                            else Brush.verticalGradient(listOf(Color(0xFF4A4238), Color(0xFF2E2820))))
                .clickable(enabled = why == null, onClick = onBuy).padding(vertical = 7.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
        ) {
            Text("🪙 ${formatCompact(item.gold)}", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            if (why != null && !locked) {
                Spacer(Modifier.width(6.dp))
                Text(why, color = Color(0xFFFFC2B5), fontSize = 10.sp, maxLines = 1)
            }
        }
    }
}
