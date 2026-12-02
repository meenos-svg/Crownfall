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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.Fortifications
import com.example.data.PlayerEmpire
import com.example.data.TroopTiers
import com.example.data.TroopType
import com.example.data.formatCompact
import com.example.data.formatCountdown
import kotlin.math.roundToLong

/**
 * Field Hospital heal screen: one row per wounded troop with its portrait and tier, an amount box,
 * and a slider. The bottom shows what it costs, then Cancel, Heal Now (hourglasses) and Heal (timed).
 */
@Composable
fun HospitalHealScreen(
    empire: PlayerEmpire,
    nowEpochMs: Long,
    onHeal: (Map<String, Long>) -> Unit,
    onHealNow: (Map<String, Long>) -> Unit,
    onSpeedup: () -> Unit,
    onDismiss: () -> Unit,
    onQuickHealAll: ((Map<String, Long>) -> Unit)? = null
) {
    val wounded = TroopType.entries.filter { (empire.wounded[it.firestoreField] ?: 0L) > 0 }
    // Start with every wounded troop picked, like the reference.
    val pick = remember { mutableStateMapOf<String, Long>().apply { empire.wounded.forEach { (k, v) -> if (v > 0) put(k, v) } } }
    val plan = Fortifications.healPlan(empire, pick, nowEpochMs)
    val healing = Fortifications.isHealing(empire, nowEpochMs)
    val beds = Fortifications.beds(empire)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF14110F)).statusBarsPadding().navigationBarsPadding()) {
            ReportTitleBar("Field Hospital  Lv ${empire.hospitalLevel}", onBack = onDismiss)
            ParchmentPage(Modifier.weight(1f)) {
                // ---- beds and what's healing now
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("⛺", fontSize = 26.sp)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Wounded: ${"%,d".format(Fortifications.woundedTotal(empire))} / ${"%,d".format(beds)}",
                            color = PaperInk, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("Wounded troops can't fight until they're healed.", color = PaperDim, fontSize = 12.sp)
                    }
                }
                if (healing) HealingBanner(empire, nowEpochMs, onSpeedup)

                if (wounded.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(if (healing) "Everyone else is on their feet." else "No wounded. Troops lost in battle come here instead of dying, while beds are free.",
                            color = PaperDim, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(24.dp))
                    }
                } else {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.End) {
                        PaperLink("Select all", "heal_all") { empire.wounded.forEach { (k, v) -> if (v > 0) pick[k] = v } }
                        Spacer(Modifier.width(16.dp))
                        PaperLink("Most I can afford", "heal_afford") { pick.clear(); pick.putAll(Fortifications.maxAffordablePick(empire, nowEpochMs)) }
                        Spacer(Modifier.width(16.dp))
                        PaperLink("Clear", "heal_clear") { pick.keys.toList().forEach { pick[it] = 0L } }
                    }
                    LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(wounded, key = { it.name }) { t ->
                            val max = empire.wounded[t.firestoreField] ?: 0L
                            val byTier = TroopTiers.woundedStacks(empire, t)   // part 109: wounded keep their tier
                            Column {
                                WoundedRow(t, byTier.keys.maxOrNull() ?: TroopTiers.tier(empire, t), (pick[t.firestoreField] ?: 0L).coerceIn(0L, max), max) {
                                    pick[t.firestoreField] = it.coerceIn(0L, max)
                                }
                                if (byTier.size > 1) Text(byTier.entries.sortedByDescending { it.key }.joinToString(" · ") { (tr, n) -> "T$tr ${"%,d".format(n)}" } +
                                    "  (highest tiers heal first)", color = PaperInk, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }

                // ---- cost line
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp).background(Color(0xFFE8DCC4), RoundedCornerShape(6.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CostNeed("🌾", plan.food, empire.food, Modifier.weight(1f))
                    CostNeed("🪙", plan.gold, empire.gold, Modifier.weight(1f))
                    Text("⏱ ${formatCountdown(plan.seconds * 1000)}", color = PaperInk, fontSize = 14.sp)
                }
            }

            val why = when {
                healing -> "The hospital is already healing a group."
                plan.troops == 0L -> "Choose how many to heal."
                !plan.affordable(empire) -> "Not enough Food or Gold."
                else -> null
            }
            if (why != null) Text(why, color = Color(0xFFFF8A80), fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            if (onQuickHealAll != null && com.example.data.Vip.level(empire.vipPoints) >= 5) {   // VIP 5 batch quick-heal (part 74)
                val all = Fortifications.maxAffordablePick(empire, nowEpochMs)
                HallButton("⚡ Quick-heal all I can afford (${formatCompact(all.values.sum())})", gold = true,
                    enabled = !healing && all.isNotEmpty() && com.example.data.Speedups.any(empire, "HEAL"),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp).testTag("heal_quick_all")) { onQuickHealAll(all) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HallButton("Cancel", gold = false, modifier = Modifier.weight(0.8f).testTag("heal_cancel")) { onDismiss() }
                val canNow = why == null && com.example.data.Speedups.any(empire)
                HallButton("Heal + Speed Up\n⏱ ${com.example.data.Speedups.short(empire)}", gold = true, enabled = canNow,
                    modifier = Modifier.weight(1f).testTag("heal_now")) { onHealNow(plan.pick) }
                HallButton("Heal\n⏱ ${formatCountdown(plan.seconds * 1000)}", gold = false, enabled = why == null,
                    modifier = Modifier.weight(1f).testTag("heal_start")) { onHeal(plan.pick) }
            }
        }
    }
}

/** "Healing… 337  10:41" with a Speed Up button, while a group is in the beds. */
@Composable
private fun HealingBanner(empire: PlayerEmpire, nowMs: Long, onSpeedup: () -> Unit) {
    val left = (empire.healEndsAtMs - nowMs).coerceAtLeast(0L)
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)
        .background(Brush.horizontalGradient(listOf(Color(0xFF2E4A2E), Color(0xFF1E331E))), RoundedCornerShape(8.dp))
        .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Healing… ${"%,d".format(Fortifications.healingTotal(empire))}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(TroopType.entries.mapNotNull { t -> empire.healTroops[t.firestoreField]?.takeIf { it > 0 }?.let { "${t.displayName} ${formatCompact(it)}" } }
                .joinToString(" • "), color = Color(0xFFCFE8CF), fontSize = 11.sp)
            Text(formatCountdown(left), color = Color(0xFF8CF0AE), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        HallButton("Speed Up\n⏱ ${com.example.data.Speedups.short(empire)}", gold = true, enabled = com.example.data.Speedups.any(empire),
            modifier = Modifier.width(110.dp).testTag("heal_speedup")) { onSpeedup() }
    }
}

/** One wounded troop: portrait with tier numeral, the amount box "/max", and a slider with − / +. */
@Composable
private fun WoundedRow(t: TroopType, tier: Int, value: Long, max: Long, onChange: (Long) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Color(0xFFF2EFE9), RoundedCornerShape(6.dp))
        .border(BorderStroke(1.dp, Color(0xFFD2CCC0)), RoundedCornerShape(6.dp)).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(6.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF5B6B7A), Color(0xFF2E3A44))))) {
            val art = troopArt(t, tier)   // the picture of the tier being healed
            if (art != 0) Image(painterResource(art), t.displayName, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize())
            else Text(troopEmblem(t), fontSize = 34.sp, modifier = Modifier.align(Alignment.Center))
            Text(TroopTiers.roman(tier), color = Color(0xFFF1DFAE), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopStart).background(Color(0xCC000000), RoundedCornerShape(bottomEnd = 6.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t.displayName, color = PaperInk, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                AmountBox(value, onChange, Modifier.testTag("heal_box_${t.name}"))
                Text(" /${"%,d".format(max)}", color = PaperDim, fontSize = 14.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                PaperKnob("−") { onChange(value - step(max)) }
                Slider(
                    value = value.toFloat(), onValueChange = { onChange(it.roundToLong()) }, valueRange = 0f..max.toFloat().coerceAtLeast(1f),
                    colors = SliderDefaults.colors(thumbColor = Color(0xFFF4F1EA), activeTrackColor = PaperBlue, inactiveTrackColor = Color(0xFFCFC6B6)),
                    modifier = Modifier.weight(1f).height(36.dp).testTag("heal_slider_${t.name}")
                )
                PaperKnob("+") { onChange(value + step(max)) }
            }
        }
    }
}

private fun step(max: Long): Long = when { max >= 2000 -> 100L; max >= 400 -> 10L; else -> 1L }

@Composable
private fun AmountBox(value: Long, onChange: (Long) -> Unit, modifier: Modifier) {
    BasicTextField(
        value = value.toString(),
        onValueChange = { s -> onChange(s.filter(Char::isDigit).take(9).toLongOrNull() ?: 0L) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        textStyle = TextStyle(color = PaperInk, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
        modifier = modifier.width(70.dp).background(Color.White, RoundedCornerShape(4.dp))
            .border(BorderStroke(1.dp, Color(0xFFB8AE9C)), RoundedCornerShape(4.dp)).padding(vertical = 5.dp)
    )
}

@Composable
private fun PaperKnob(glyph: String, onClick: () -> Unit) {
    Box(Modifier.size(30.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(Color(0xFF6FA8DC), PaperBlue)))
        .border(BorderStroke(1.dp, Color(0xFF2A5E8C)), CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center) { Text(glyph, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun PaperLink(text: String, tag: String, onClick: () -> Unit) {
    Text(text, color = PaperBlue, fontSize = 13.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.clickable(onClick = onClick).padding(vertical = 4.dp).testTag(tag))
}

@Composable
private fun CostNeed(icon: String, need: Long, have: Long, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(icon, fontSize = 16.sp)
        Spacer(Modifier.width(4.dp))
        Text(formatCompact(need), color = if (have >= need) PaperInk else PaperRed, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(" / ${formatCompact(have)}", color = PaperDim, fontSize = 12.sp)
    }
}
