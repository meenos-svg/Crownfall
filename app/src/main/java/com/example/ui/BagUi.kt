package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.Bag
import com.example.data.PlayerEmpire
import com.example.data.formatCompact
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ForgedIron
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WeatheredAsh

/** The bag (part 64): resource crates, safe from upkeep and plunder until opened. */
@Composable
fun BagScreen(empire: PlayerEmpire, upkeepPerHour: Double?, onLoad: () -> Unit, onOpen: (String, Long, Int?) -> Unit, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { onLoad() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = ForgedIron, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.padding(14.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🎒 Bag", color = CrownGold, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = onDismiss, border = BorderStroke(1.dp, CrownGold)) { Text("Close", color = CrownGold) }
                }
                Text("Crates can't be eaten by your army or plundered until you open them. Starting a build with too little opens just what's missing.",
                    color = WeatheredAsh, fontSize = 12.sp)
                upkeepPerHour?.let {
                    Text("Your army eats ${formatCompact(Math.round(it))} Food an hour. Loose Food stops at 0: nobody starves.",
                        color = ParchmentIvory, fontSize = 13.sp)
                }
                Bag.RESOURCES.forEach { res ->
                    val owned = Bag.sizes(res).filter { Bag.count(empire, res, it) > 0 }
                    Text("${Bag.icon(res)} ${Bag.label(res)} • ${formatCompact(Bag.total(empire, res))} in crates", color = CrownGold,
                        fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                    if (owned.isEmpty()) Text("No crates", color = WeatheredAsh, fontSize = 12.sp)
                    owned.forEach { size ->
                        val n = Bag.count(empire, res, size)
                        Row(Modifier.fillMaxWidth().background(Color(0x22FFFFFF), RoundedCornerShape(8.dp)).padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("${formatCompact(size)} ${Bag.label(res)} × $n", color = ParchmentIvory, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            OutlinedButton(onClick = { onOpen(res, size, 1) }, modifier = Modifier.testTag("bag_open_${res}_$size")) { Text("Open 1") }
                            Spacer(Modifier.width(6.dp))
                            if (n > 1) OutlinedButton(onClick = { onOpen(res, size, null) }) { Text("All") }
                        }
                    }
                }
            }
        }
    }
}
