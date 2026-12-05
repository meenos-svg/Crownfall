package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PlayerEmpire
import com.example.data.Territory
import com.example.data.formatCompact
import com.example.data.TurfBanner
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ForgedIron
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WeatheredAsh

/** Long-press on the map: officers plant banners or build the Alliance Mine (part 67); any member can burn a rival banner (part 72). */
@Composable
fun BannerDialog(x: Long, y: Long, empire: PlayerEmpire, banners: List<TurfBanner>, onPlant: () -> Unit, onMine: (String) -> Unit, onDismiss: () -> Unit,
                 canPlant: Boolean = true, onBurn: (TurfBanner) -> Unit = {}, ownStrongholds: List<Pair<Long, Long>> = emptyList()) {
    val ours = banners.count { it.allianceId == empire.allianceId }
    val onTurf = canPlant && Territory.inTurf(banners, empire.allianceId, x, y, ownStrongholds)
    val touches = Territory.touchesLand(banners, empire.allianceId, x, y, ownStrongholds)
    val rivals = Territory.rivalsAt(banners, empire.allianceId, x, y)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ForgedIron,
        title = { Text("Alliance land at ($x, $y)", color = CrownGold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                rivals.forEach { b ->
                    Text("A rival banner holds this land. ${formatCompact(Territory.BANNER_GUARD)}+ militia guard it; burn it to free the land " +
                        "(${formatCompact(Territory.BURN_DUEL_POINTS)} points on Duel Day 6).", color = ParchmentIvory, fontSize = 13.sp)
                    OutlinedButton(onClick = { onBurn(b) }, modifier = Modifier.testTag("burn_banner")) { Text("🔥 Burn this banner") }
                }
                if (canPlant) {
                    Text("A banner claims the 5 × 5 squares around it for your alliance and must touch your land. You have $ours up (10, more with Banner Expansion).",
                        color = ParchmentIvory, fontSize = 13.sp)
                    Territory.PERKS.forEach { Text("• $it", color = WeatheredAsh, fontSize = 12.sp) }
                    if (!touches) Text("Too far: a new banner must touch your alliance's land.", color = WeatheredAsh, fontSize = 12.sp)
                    OutlinedButton(onClick = onPlant, enabled = touches && empire.stone >= Territory.BANNER_STONE, modifier = Modifier.testTag("plant_banner")) {
                        Text("🚩 Plant a banner • 25,000 Stone")
                    }
                }
                if (onTurf) {
                    Text("Build the Alliance Mine here (it moves if you already have one):", color = ParchmentIvory, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("FOOD" to "🌾", "TIMBER" to "🪵", "STONE" to "🪨", "GOLD" to "🪙").forEach { (r, icon) ->
                            OutlinedButton(onClick = { onMine(r) }, modifier = Modifier.weight(1f).testTag("mine_$r")) { Text(icon) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = WeatheredAsh) } }
    )
}
