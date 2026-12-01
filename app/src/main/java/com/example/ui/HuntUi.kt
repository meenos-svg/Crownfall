package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.Alliance
import com.example.data.Bosses
import com.example.data.Monsters
import com.example.data.PlayerEmpire
import com.example.data.RealmGrid
import com.example.data.Stamina
import com.example.data.Tiles
import com.example.data.WorldSpawn
import com.example.data.formatCompact
import com.example.data.formatCountdown
import com.example.ui.theme.CrownGold
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.ForgedIron
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WeatheredAsh

/** What a monster, rally boss or resource tile is, and the button to hunt, rally or gather (part 57). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpawnSheet(
    spawn: WorldSpawn,
    empire: PlayerEmpire,
    alliance: Alliance?,
    nowEpochMs: Long,
    visiting: Boolean,
    onHunt: () -> Unit,
    onGather: () -> Unit,
    onRally: (tenMinutes: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val stamina = Stamina.now(empire, nowEpochMs)
    val gx = spawn.gridX.toLong(); val gy = spawn.gridY.toLong()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ForgedIron) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(spawn.name, style = MaterialTheme.typography.headlineSmall, color = ParchmentIvory)
            Text("Tile X:$gx Y:$gy • ${RealmGrid.zoneName(spawn.zone)} (Zone ${spawn.zone})", color = WeatheredAsh,
                style = MaterialTheme.typography.bodySmall)
            val staminaLine = "Stamina $stamina / ${Stamina.MAX}" +
                (Stamina.nextInSecs(empire, nowEpochMs).takeIf { it > 0 }?.let { " • +1 in ${formatCountdown(it * 1000)}" } ?: "")
            when {
                spawn.isMonster -> {
                    val lv = spawn.level
                    val weak = Monsters.weakness(lv)
                    val cost = Monsters.huntStamina(empire)
                    val unlocked = Monsters.unlocked(empire, lv)
                    Line("Power", formatCompact(spawn.power))
                    Line("Weak to", "${weak.displayName} (takes 1.25x from them)")
                    Line("Lord XP", formatCompact(Monsters.xp(lv)))
                    Line("Crate", "${formatCompact(Monsters.crate(lv) / 2)} Food + ${formatCompact(Monsters.crate(lv) - Monsters.crate(lv) / 2)} Wood")
                    Line("Speed-ups", "${Monsters.speedupCount(lv)}x ${Monsters.speedupMinutes(lv)}m")
                    Line("Materials", Monsters.materialsText(lv))
                    Text("Every fallen troop goes to the hospital. Costs $cost stamina. $staminaLine", color = WeatheredAsh,
                        style = MaterialTheme.typography.bodySmall)
                    val why = when {
                        visiting -> "Hunt from your home realm."
                        !unlocked -> "Beat a Level ${lv - 1} monster first (your best: Level ${empire.monsterLevel})."
                        stamina < cost -> "Not enough stamina."
                        else -> null
                    }
                    why?.let { Text(it, color = EmberCrimson, style = MaterialTheme.typography.bodySmall) }
                    CrimsonButton("Hunt (-$cost stamina)", onClick = onHunt, enabled = why == null, modifier = Modifier.fillMaxWidth().testTag("spawn_hunt"))
                }
                spawn.isBoss -> {
                    val b = Bosses.of(spawn.level)
                    Line("Boss tier", "${b.tier}")
                    Line("Power", formatCompact(b.power))
                    Line("Recommended", b.recommended)
                    Line("Each member's loot", "${formatCompact(b.res)} resources, ${b.speedCount}x ${b.speedMin}m, ${b.mats}")
                    Line("Lord XP", formatCompact(b.xp))
                    Line("Alliance chest", "${b.chest} chest to every member")
                    Text("Alliance rally only, at least 2 members. Leader ${Bosses.LEADER_STAMINA} stamina, joiners ${Bosses.JOINER_STAMINA} " +
                        "(back if it's called off). $staminaLine", color = WeatheredAsh, style = MaterialTheme.typography.bodySmall)
                    val why = when {
                        visiting -> "Rally from your home realm."
                        alliance == null -> "Join an alliance to rally."
                        stamina < Bosses.LEADER_STAMINA -> "Not enough stamina."
                        else -> null
                    }
                    why?.let { Text(it, color = EmberCrimson, style = MaterialTheme.typography.bodySmall) }
                    Row(Modifier.fillMaxWidth()) {
                        GildedButton("Rally • 5 min", onClick = { onRally(false) }, enabled = why == null, modifier = Modifier.weight(1f).testTag("spawn_rally5"))
                        Spacer(Modifier.width(8.dp))
                        GildedButton("Rally • 10 min", onClick = { onRally(true) }, enabled = why == null, modifier = Modifier.weight(1f).testTag("spawn_rally10"))
                    }
                }
                else -> {
                    val res = spawn.resourceType ?: com.example.data.ResourceType.FOOD
                    Line("Left", "${formatCompact(spawn.remaining)} / ${formatCompact(spawn.reserve)}")
                    Line("Gathering", "${formatCompact(Math.round(Tiles.ratePerSec(res) * 3600))} an hour before buffs")
                    Line("Full clear", formatCountdown(Tiles.gatherSecs(res, spawn.remaining, 0.0) * 1000))
                    Text("Your army brings home what it can carry. Emptying the tile gives +10% and a chance at a forge material; " +
                        "a half-gathered tile vanishes after 30 idle minutes.", color = WeatheredAsh, style = MaterialTheme.typography.bodySmall)
                    val why = when {
                        visiting -> "Gather from your home realm."
                        spawn.gatherer != null -> "Someone is already gathering here."
                        else -> null
                    }
                    why?.let { Text(it, color = EmberCrimson, style = MaterialTheme.typography.bodySmall) }
                    GildedButton("Gather", onClick = onGather, enabled = why == null, modifier = Modifier.fillMaxWidth().testTag("spawn_gather"))
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, color = WeatheredAsh, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.4f))
        Text(value, color = CrownGold, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.6f))
    }
}
