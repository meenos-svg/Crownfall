package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.BuildingStats
import com.example.data.BuildingType
import com.example.data.PlayerEmpire
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ParchmentIvory

private val InfoGreen = Color(0xFF5BE38F)
private val Parchment = Color(0xFFE6D0A4)
private val ParchmentDark = Color(0xFFD6BB8A)
private val ParchmentHeader = Color(0xFF8C6334)
private val Ink = Color(0xFF3B2A16)

/** Full-screen building info: art, what it does, and its bonuses at the current level. */
@Composable
fun BuildingInfoScreen(building: BuildingType, empire: PlayerEmpire, onDismiss: () -> Unit) {
    BackHandler(onBack = onDismiss)
    val level = empire.buildingLevel(building)
    var showTable by remember(building) { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xF00E0B08), Color(0xF5160F09), Color(0xFA0B0806))))
        ) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                // title bar
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(Color(0xFF4A3520), Color(0x004A3520))))
                        .padding(start = 18.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(building.displayName.uppercase(), color = Color(0xFFF1DFAE), fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold, fontSize = 24.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Close", tint = CrownGold, modifier = Modifier.size(30.dp)) }
                }

                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AsyncImage(
                        model = BuildingStats.spriteAsset(building, level),
                        contentDescription = building.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth(0.82f).heightIn(max = 240.dp).padding(top = 6.dp)
                    )
                    // level bar
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                        Box(Modifier.width(60.dp).height(1.dp).background(CrownGold.copy(alpha = 0.6f)))
                        Text("  Lv.  ", color = Color(0xFFBDB3A0), fontFamily = FontFamily.Serif, fontSize = 20.sp)
                        Text("$level/${BuildingStats.MAX_LEVEL}", color = ParchmentIvory, fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        Text("  ", fontSize = 20.sp)
                        Box(Modifier.width(60.dp).height(1.dp).background(CrownGold.copy(alpha = 0.6f)))
                    }
                    Text(
                        BuildingStats.description(building),
                        color = Color(0xFFEDE3CF), fontFamily = FontFamily.Serif, fontSize = 16.sp, lineHeight = 22.sp,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    )
                    Spacer(Modifier.height(16.dp))
                    Text("BONUSES", color = ParchmentIvory, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                        fontSize = 20.sp, modifier = Modifier.fillMaxWidth())
                    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(CrownGold.copy(alpha = 0.45f)))
                    BuildingStats.bonuses(building, level).forEach { bonus ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(34.dp).background(Color(0x33D4AF37), RoundedCornerShape(50)),
                                contentAlignment = Alignment.Center
                            ) { Text("✦", color = CrownGold, fontSize = 16.sp) }
                            Spacer(Modifier.width(12.dp))
                            Text(bonus.label, color = ParchmentIvory, fontFamily = FontFamily.Serif, fontSize = 17.sp, modifier = Modifier.weight(1f))
                            Text(bonus.now, color = Color(0xFFF2E3B6), fontFamily = FontFamily.Serif, fontSize = 17.sp)
                            if (bonus.nextGain != null) {
                                Text(" " + bonus.nextGain, color = InfoGreen, fontFamily = FontFamily.Serif, fontSize = 17.sp)
                            }
                        }
                    }
                    val unlocks = BuildingStats.unlocks(building)
                    if (unlocks.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text("UNLOCKS", color = ParchmentIvory, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                            fontSize = 20.sp, modifier = Modifier.fillMaxWidth())
                        Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(CrownGold.copy(alpha = 0.45f)))
                        unlocks.forEach { u ->
                            val open = level >= u.level
                            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Lv ${u.level}", color = if (open) CrownGold else Color(0xFF9C927F), fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.width(56.dp))
                                Text(u.icon, fontSize = 16.sp, modifier = Modifier.width(28.dp))
                                Text(u.text, color = if (open) ParchmentIvory else Color(0xFF9C927F), fontFamily = FontFamily.Serif,
                                    fontSize = 15.sp, modifier = Modifier.weight(1f))
                                Text(if (open) "✓" else "🔒", color = InfoGreen, fontSize = 15.sp)
                            }
                        }
                    }
                    if (level < BuildingStats.MAX_LEVEL) {
                        Text("Green shows what the next level adds. MORE INFO shows every level.", color = Color(0xFF9C927F), fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                }

                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    Surface(
                        color = Color(0xFF2F6FC9),
                        border = BorderStroke(2.dp, Color(0xFF9CC6FF)),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.clickable { showTable = true }
                    ) {
                        Text("MORE INFO", color = Color.White, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                            fontSize = 20.sp, modifier = Modifier.padding(horizontal = 34.dp, vertical = 10.dp))
                    }
                }
            }
        }
    }

    if (showTable) BuildingLevelTable(building, level) { showTable = false }
}

/** Parchment chart of every level's bonuses, with the current level highlighted. */
@Composable
private fun BuildingLevelTable(building: BuildingType, current: Long, onDismiss: () -> Unit) {
    val cols = BuildingStats.columns(building) + "Power"
    val hasUnlocks = BuildingStats.unlocks(building).isNotEmpty()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = (current - 3).coerceAtLeast(0).toInt())
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            color = Parchment,
            border = BorderStroke(3.dp, Color(0xFFB08A55)),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier.fillMaxWidth(0.94f).heightIn(max = 640.dp)
        ) {
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${building.displayName} Lv. $current", color = Ink, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                        fontSize = 22.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    Box(
                        Modifier.size(36.dp).background(Color(0xFFA3262A), RoundedCornerShape(4.dp)).clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Filled.Close, "Close", tint = Color(0xFFF1DFAE)) }
                }
                Text(BuildingStats.description(building), color = Ink, fontFamily = FontFamily.Serif, fontSize = 13.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
                Row(Modifier.fillMaxWidth().background(ParchmentHeader).padding(vertical = 8.dp)) {
                    TableCell("Level", Color(0xFFF7EBD0), bold = true, weight = 0.7f)
                    if (hasUnlocks) TableCell("Unlocks", Color(0xFFF7EBD0), bold = true, weight = 1.9f)
                    cols.forEach { TableCell(it, Color(0xFFF7EBD0), bold = true) }
                }
                LazyColumn(state = listState) {
                    items((1L..BuildingStats.MAX_LEVEL).toList()) { lv ->
                        val vals = BuildingStats.values(building, lv)
                        val isNow = lv == current
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(if (isNow) Color(0xFFF2D27A) else if (lv % 2 == 0L) ParchmentDark else Parchment)
                                .padding(vertical = 8.dp)
                        ) {
                            TableCell("$lv", Ink, bold = isNow, weight = 0.7f)
                            if (hasUnlocks) {
                                val u = BuildingStats.unlocksAt(building, lv)
                                TableCell(u, Color(0xFF7A2E12), bold = true, weight = 1.9f, start = true)
                            }
                            vals.forEachIndexed { i, v -> TableCell(BuildingStats.format(building, i, v), Ink, bold = isNow) }
                            TableCell("%,d".format(BuildingStats.power(building, lv)), Ink, bold = isNow)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.TableCell(text: String, color: Color, bold: Boolean = false, weight: Float = 1f, start: Boolean = false) {
    Text(
        text, color = color, fontFamily = FontFamily.Serif, fontSize = if (start) 12.sp else 14.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, textAlign = if (start) TextAlign.Start else TextAlign.Center,
        modifier = Modifier.weight(weight)
    )
}
