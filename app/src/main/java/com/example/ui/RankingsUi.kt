package com.example.ui

import androidx.compose.foundation.background
import com.example.ui.theme.BurnishedCharcoal
import com.example.ui.theme.StoneSilver
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.Alliance
import com.example.data.PlayerEmpire
import com.example.data.RealmKingdom
import com.example.data.formatCompact
import com.example.ui.theme.CrownGold
import com.example.ui.theme.DarkInkOnGold
import com.example.ui.theme.EtchedSteel
import com.example.ui.theme.ForgedIron
import com.example.ui.theme.GildedHighlight
import com.example.ui.theme.MonoStatStyle
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WarCrimson
import com.example.ui.theme.WeatheredAsh

/**
 * Realm rankings (part 102): Top Lords by power and Top Alliances, opened from your profile (tap your avatar),
 * like other 4X games. Tap a lord to see their profile.
 */
@Composable
fun RankingsDialog(
    empire: PlayerEmpire,
    kingdoms: List<RealmKingdom>,
    alliances: List<Alliance>,
    onViewProfile: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 = Top Lords, 1 = Top Alliances
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(ObsidianVoid).statusBarsPadding().navigationBarsPadding().testTag("rankings_dialog")) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("🏆  Rankings", color = CrownGold, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("✕", color = WeatheredAsh, fontSize = 22.sp, modifier = Modifier.clickable(onClick = onDismiss).padding(6.dp).testTag("rankings_close"))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = tab == 0, onClick = { tab = 0 }, label = { Text("Top Lords") },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CrownGold, selectedLabelColor = DarkInkOnGold,
                        containerColor = ForgedIron, labelColor = ParchmentIvory),
                    modifier = Modifier.weight(1f).height(44.dp).testTag("rankings_lords")
                )
                FilterChip(
                    selected = tab == 1, onClick = { tab = 1 }, label = { Text("Top Alliances") },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = WarCrimson, selectedLabelColor = ParchmentIvory,
                        containerColor = ForgedIron, labelColor = ParchmentIvory),
                    modifier = Modifier.weight(1f).height(44.dp).testTag("rankings_alliances")
                )
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (tab == 0) {
                    if (kingdoms.isEmpty()) item { ObsidianCard { Text("No lords recorded in this realm yet.", style = MaterialTheme.typography.bodyMedium, color = WeatheredAsh) } }
                    itemsIndexed(kingdoms, key = { _, k -> k.ownerUid }) { index, k ->
                        val isMe = k.ownerUid == empire.userId
                        ObsidianCard(highlightBorder = if (isMe) CrownGold else EtchedSteel) {
                            Row(Modifier.fillMaxWidth().clickable { onViewProfile(k.ownerUid) }, verticalAlignment = Alignment.CenterVertically) {
                                RankBadge(index + 1)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text((if (k.allianceTag.isNotBlank()) "[${k.allianceTag}] " else "") + k.lordName,
                                        style = MaterialTheme.typography.titleSmall, color = if (isMe) GildedHighlight else ParchmentIvory,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("Keep Lv.${k.keepLevel} • (${k.coordX}, ${k.coordY})", style = MaterialTheme.typography.bodySmall, color = WeatheredAsh)
                                }
                                Text(formatCompact(k.power), style = MonoStatStyle, color = CrownGold)
                            }
                        }
                    }
                } else {
                    if (alliances.isEmpty()) item {
                        ObsidianCard { Text("No alliances have been forged yet. Found the first banner in the Alliance tab!",
                            style = MaterialTheme.typography.bodyMedium, color = WeatheredAsh) }
                    }
                    itemsIndexed(alliances, key = { _, a -> a.id }) { index, a ->
                        ObsidianCard(highlightBorder = if (a.id == empire.allianceId) CrownGold else EtchedSteel) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                RankBadge(index + 1)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("[${a.tag}] ${a.name}", style = MaterialTheme.typography.titleSmall, color = ParchmentIvory,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${a.memberCount}/30 Lords • ${a.motto}", style = MaterialTheme.typography.bodySmall, color = WeatheredAsh,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(formatCompact(a.totalPower), style = MonoStatStyle, color = CrownGold)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** #1 gold, #2 silver, #3 bronze, then plain (moved here from the old War Room, part 105). */
@Composable
internal fun RankBadge(rank: Int) {
    val color = when (rank) {
        1 -> CrownGold
        2 -> StoneSilver
        3 -> Color(0xFFCD7F32)
        else -> BurnishedCharcoal
    }
    val textColor = if (rank <= 3) DarkInkOnGold else ParchmentIvory
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center
    ) {
        Text("#$rank", style = MaterialTheme.typography.labelMedium, color = textColor, fontWeight = FontWeight.Bold)
    }
}
