package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.Army
import com.example.data.TroopType
import com.example.data.formatCompact
import com.example.ui.theme.BurnishedCharcoal
import com.example.ui.theme.CrownGold
import com.example.ui.theme.GildedHighlight
import com.example.ui.theme.MonoStatStyle
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WarCrimson
import com.example.ui.theme.WeatheredAsh
import kotlin.math.roundToLong

/** Short name for tight rows: "Ironwall Pikemen" -> "Pikemen". */
val TroopType.shortName: String get() = displayName.substringAfterLast(' ')

/**
 * Pick how many of each unit to send. One slider per troop type you have, plus All / Half / None.
 * Army mix matters in battle (see TroopType.counters), so each type is chosen on its own.
 */
@Composable
fun ArmyPicker(
    home: Army,
    army: Army,
    onChange: (Army) -> Unit,
    accent: Color = WarCrimson,
    modifier: Modifier = Modifier,
    cap: Long? = null
) {
    // March capacity (Banner Command research raises it): never pick more than one march holds.
    fun fit(a: Army): Army {
        if (cap == null || a.units <= cap) return a
        var left = cap
        var out = Army()
        TroopType.entries.forEach { t ->
            val n = minOf(left, (a[t].toDouble() * cap / a.units).toLong())
            out = out.with(t, n); left -= n
        }
        return out
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Troops to send", style = MaterialTheme.typography.titleSmall, color = ParchmentIvory,
                modifier = Modifier.weight(1f))
            Text("PWR ${formatCompact(army.power)}", style = MonoStatStyle, color = GildedHighlight)
        }
        if (cap != null) {
            Text("March capacity ${formatCompact(army.units)} / ${formatCompact(cap)}", style = MonoStatStyle,
                color = if (army.units >= cap) CrownGold else WeatheredAsh)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 2.dp)) {
            QuickChip("All") { onChange(fit(home)) }
            QuickChip("Half") { onChange(fit(home.scaled(0.5f))) }
            QuickChip("None") { onChange(Army()) }
        }
        val owned = TroopType.entries.filter { home[it] > 0L }
        if (owned.isEmpty()) {
            Text("No troops here.", style = MaterialTheme.typography.bodySmall, color = WeatheredAsh)
        }
        owned.forEach { type ->
            val max = home[type]
            val value = army[type].coerceIn(0L, max)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(36.dp)) {
                Text(type.shortName, style = MaterialTheme.typography.bodySmall, color = ParchmentIvory,
                    modifier = Modifier.width(78.dp))
                Slider(
                    value = value.toFloat(),
                    onValueChange = {
                        val room = if (cap == null) max else (cap - (army.units - army[type])).coerceIn(0L, max)
                        onChange(army.with(type, it.roundToLong().coerceIn(0L, room)))
                    },
                    valueRange = 0f..max.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = CrownGold,
                        activeTrackColor = accent,
                        inactiveTrackColor = BurnishedCharcoal
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text("${formatCompact(value)}/${formatCompact(max)}", style = MonoStatStyle, color = WeatheredAsh,
                    modifier = Modifier.width(84.dp).padding(start = 6.dp))
            }
        }
    }
}

@Composable
private fun QuickChip(label: String, onClick: () -> Unit) {
    Surface(
        color = BurnishedCharcoal,
        border = BorderStroke(1.dp, CrownGold.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = CrownGold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp))
    }
}

/** A copy with one troop type changed. */
fun Army.with(type: TroopType, count: Long): Army = when (type) {
    TroopType.INFANTRY -> copy(infantry = count)
    TroopType.CAVALRY -> copy(cavalry = count)
    TroopType.ARCHERS -> copy(archers = count)
    TroopType.SIEGE -> copy(siege = count)
    TroopType.PIKEMEN -> copy(pikemen = count)
    TroopType.MAGES -> copy(mages = count)
}
