package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.Banner
import com.example.data.HeroRarity
import com.example.data.PullResult
import com.example.data.TavernStatus
import com.example.data.formatCountdown
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ForgedIron
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WeatheredAsh

/** The Tavern (part 63): Silver, Gold and Sovereign Ember banners. */
@Composable
fun TavernScreen(
    status: TavernStatus?, results: List<PullResult>?, nowMs: Long,
    onLoad: () -> Unit, onSummon: (Banner, Int) -> Unit, onClearResults: () -> Unit, onDismiss: () -> Unit
) {
    LaunchedEffect(Unit) { onLoad() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = ForgedIron, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.padding(14.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row {
                    Text("Tavern", color = CrownGold, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = onDismiss, border = BorderStroke(1.dp, CrownGold)) { Text("Close", color = CrownGold) }
                }
                val st = status ?: TavernStatus()
                Text("💎 ${"%,d".format(st.gems)} • 🗝 ${st.silverKeys} • 🔑 ${st.goldKeys} • 🔥 ${st.emberKeys}", color = ParchmentIvory, fontSize = 14.sp)
                Banner.entries.forEach { b ->
                    val locked = b == Banner.EMBER && !st.emberOpen
                    Column(Modifier.fillMaxWidth().background(Color(0xFF221A14), RoundedCornerShape(12.dp))
                        .border(BorderStroke(1.dp, CrownGold.copy(alpha = 0.5f)), RoundedCornerShape(12.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val kArt = namedArt("tavern_${b.name.lowercase()}")
                        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            if (kArt != 0) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(kArt), null, modifier = Modifier.size(44.dp).padding(end = 6.dp))
                            Text((if (kArt != 0) "" else "${b.icon} ") + b.title, color = CrownGold, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
                        }
                        Text(b.rates, color = WeatheredAsh, fontSize = 11.sp)
                        when (b) {
                            Banner.SILVER -> Text(if (st.silverFreeLeft > 0) "${st.silverFreeLeft} free today" +
                                (if (st.silverFreeAtMs > nowMs) " • next in ${formatCountdown(st.silverFreeAtMs - nowMs)}" else "") else "No free pulls left today",
                                color = ParchmentIvory, fontSize = 12.sp)
                            Banner.GOLD -> Text((if (st.goldFree) "Free pull ready • " else "") + "Guarantee in ${st.goldPityLeft} pulls", color = ParchmentIvory, fontSize = 12.sp)
                            Banner.EMBER -> Text(if (locked) "Locked" else "Guarantee in ${st.emberPityLeft} pulls", color = ParchmentIvory, fontSize = 12.sp)
                        }
                        if (!locked) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onSummon(b, 1) }, border = BorderStroke(1.dp, CrownGold), modifier = Modifier.weight(1f).testTag("tavern_${b.name}_1")) {
                                Text("×1 • ${st.oneCost(b, nowMs)}", color = ParchmentIvory, fontSize = 13.sp)
                            }
                            OutlinedButton(onClick = { onSummon(b, 10) }, border = BorderStroke(1.dp, CrownGold), modifier = Modifier.weight(1f).testTag("tavern_${b.name}_10")) {
                                Text("×10 • ${st.tenCost(b)}", color = ParchmentIvory, fontSize = 13.sp)
                            }
                        }
                    }
                }
                Text("Daily quest chest: +2 Silver keys and +1 Gold key.", color = WeatheredAsh, fontSize = 11.sp)
            }
        }
    }
    results?.let { list ->
        AlertDialog(
            onDismissRequest = onClearResults,
            title = { Text("Summoned") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    list.forEach { r ->
                        Text((if (r.pity) "⭐ " else "") + r.text, fontSize = 14.sp,
                            color = if (r.rarity > 0) Color(HeroRarity.of(r.rarity).color) else ParchmentIvory)
                    }
                }
            },
            confirmButton = { TextButton(onClick = onClearResults) { Text("OK") } }
        )
    }
}
