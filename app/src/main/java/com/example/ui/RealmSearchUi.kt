package com.example.ui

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ResourceType

/** What the map search looks for (part 101). */
enum class MapSearchKind(val label: String, val sprite: String, val hint: String, val maxLevel: Int, val resource: ResourceType?) {
    FARM("Farm", "res_food", "Send troops to gather Food from farms.", 7, ResourceType.FOOD),
    LUMBER("Lumber Mill", "res_timber", "Send troops to gather Wood from lumber mills.", 7, ResourceType.TIMBER),
    QUARRY("Quarry", "res_stone", "Send troops to gather Stone from quarries.", 7, ResourceType.STONE),
    GOLD("Gold Mine", "res_gold", "Gold mines are rare: gather Gold while you can.", 7, ResourceType.GOLD),
    MONSTER("Monster", "mon1", "Kill higher level monsters to earn more rewards.", 25, null)
}

/**
 * The map search panel: pick a field or monsters and a level, then Search jumps the map to the nearest one.
 * [unlockedMonster] is the highest monster level you can attack (beyond it the slider still goes, the hint warns).
 */
@Composable
fun MapSearchPanel(
    sprites: Map<String, ImageBitmap>,
    unlockedMonster: Int,
    onSearch: (MapSearchKind, Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    /** Part 116: where the last search was set (from the server), so it opens there. */
    remembered: com.example.data.MapSearchPrefs = com.example.data.MapSearchPrefs()
) {
    var kindIdx by rememberSaveable {
        mutableIntStateOf(MapSearchKind.entries.indexOfFirst { it.name == remembered.kind }.coerceAtLeast(0))
    }
    val kind = MapSearchKind.entries[kindIdx]
    val levels = remember { IntArray(MapSearchKind.entries.size) { i -> (remembered.levels[MapSearchKind.entries[i].name] ?: 1).coerceIn(1, MapSearchKind.entries[i].maxLevel) } }
    var level by remember(kindIdx) { mutableIntStateOf(levels[kindIdx].coerceIn(1, kind.maxLevel)) }
    fun setLevel(l: Int) { level = l.coerceIn(1, kind.maxLevel); levels[kindIdx] = level }

    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
            .background(Brush.verticalGradient(listOf(Color(0xF22A2C31), Color(0xF7191A1E))))
            .border(BorderStroke(1.dp, Color(0xFF4A4D55)), RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
            .clickable(enabled = false) {}
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag("map_search_panel"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (kind == MapSearchKind.MONSTER && level > unlockedMonster) "Beat Lv $unlockedMonster monsters first to attack Lv $level."
                else kind.hint,
                color = Color(0xFFE6E2D8), fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
            )
            Text("✕", color = Color(0xFFA8A090), fontSize = 18.sp, modifier = Modifier.clickable(onClick = onDismiss).padding(6.dp).testTag("map_search_close"))
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            MapSearchKind.entries.forEachIndexed { i, k ->
                val on = i == kindIdx
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { kindIdx = i }.testTag("map_search_${k.name.lowercase()}")) {
                    Box(
                        Modifier.size(58.dp).clip(CircleShape)
                            .background(Brush.radialGradient(listOf(Color(0xFF3A3F48), Color(0xFF1C1E23))))
                            .border(BorderStroke(if (on) 2.5.dp else 1.dp, if (on) Color(0xFFE8C25A) else Color(0xFF555A63)), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        val art = sprites[k.sprite]
                        if (art != null) Image(art, k.label, Modifier.size(50.dp))
                        else Text(if (k == MapSearchKind.MONSTER) "👹" else "⛏", fontSize = 24.sp)
                    }
                    Text(k.label, color = if (on) Color(0xFFE8C25A) else Color(0xFFBDB8AE), fontSize = 11.sp,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.padding(top = 3.dp))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Level", color = Color(0xFF7FB3E8), fontSize = 13.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.background(Color(0xFF0E0F12), RoundedCornerShape(4.dp)).padding(horizontal = 10.dp, vertical = 3.dp)) {
                        Text("$level", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("map_search_level"))
                    }
                    Text(" /${kind.maxLevel}", color = Color(0xFFBDB8AE), fontSize = 13.sp)
                }
            }
            Spacer(Modifier.width(6.dp))
            RoundStep("−", "map_search_minus") { setLevel(level - 1) }
            Slider(
                value = level.toFloat(), onValueChange = { setLevel(Math.round(it)) },
                valueRange = 1f..kind.maxLevel.toFloat(), steps = (kind.maxLevel - 2).coerceAtLeast(0),
                colors = SliderDefaults.colors(thumbColor = Color(0xFFC9CCD2), activeTrackColor = Color(0xFFE8C25A), inactiveTrackColor = Color(0xFF2E3036)),
                modifier = Modifier.weight(1f)
            )
            RoundStep("+", "map_search_plus") { setLevel(level + 1) }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth(0.6f).clip(RoundedCornerShape(6.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF4F6FB5), Color(0xFF2B4380))))
                .border(BorderStroke(1.dp, Color(0xFF9DB4E8)), RoundedCornerShape(6.dp))
                .clickable { onSearch(kind, level) }
                .padding(vertical = 10.dp)
                .testTag("map_search_go"),
            contentAlignment = Alignment.Center
        ) { Text("Search", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun RoundStep(label: String, tag: String, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFF4A4436), Color(0xFF221F18))))
            .border(BorderStroke(1.dp, Color(0xFF8C7A4E)), CircleShape)
            .clickable(onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center
    ) { Text(label, color = Color(0xFFE8DDB8), fontSize = 20.sp, fontWeight = FontWeight.Bold) }
}
