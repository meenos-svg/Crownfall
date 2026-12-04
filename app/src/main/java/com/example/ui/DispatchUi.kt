package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.Army
import com.example.data.Lord
import com.example.data.PlayerEmpire
import com.example.data.TierPicks
import com.example.data.TroopTiers
import com.example.data.TroopType
import com.example.data.formatCompact
import com.example.data.formatCountdown

private val FrontLine = listOf(TroopType.INFANTRY, TroopType.PIKEMEN)
private val Strikers = listOf(TroopType.CAVALRY, TroopType.ARCHERS, TroopType.MAGES, TroopType.SIEGE)
private val DGold = Color(0xFFF2C14E)

/**
 * Choose the troops for a march: your lord's banner and the target's on top, front-line and
 * damage-dealing troops each with a slider and number, total sent and carry capacity, then
 * Fast Pick (everyone) and Dispatch with the march time.
 */
@Composable
fun DispatchScreen(
    empire: PlayerEmpire,
    targetName: String,
    targetLine: String,
    targetAvatar: String?,
    gather: Boolean,
    travelMs: Long,
    onDispatch: (Army) -> Unit,
    onDismiss: () -> Unit,
    /** VIP 3 monster multi-hit (part 74): more than 1 shows the hits picker; [onHits] hears the pick before [onDispatch]. */
    maxHits: Int = 1,
    onHits: (Int) -> Unit = {},
    /** Heroes to lead this march (part 78); null hides the picker. [onHeroes] hears the pick before [onDispatch]. */
    heroes: com.example.data.HeroState? = null,
    onHeroes: (List<String>) -> Unit = {},
    /** Part 120: save the current pick as formation I-V. */
    onSaveFormation: (Int, String, Army) -> Unit = { _, _, _ -> },
    /** Gathering: what's left on the tile, so Fast Pick sends just enough troops to carry it all (null = unknown). */
    gatherNeed: Long? = null
) {
    var saving by remember { mutableStateOf(false) }
    var hits by remember { mutableStateOf(1) }
    var picked by remember(heroes) { mutableStateOf(heroes?.defaultMarch.orEmpty()) }
    val home = Army.of(empire)
    // Part 128: every pick stays within the march cap (the server refuses bigger marches), and gathering
    // sends just enough load for what's left on the tile.
    val cap = com.example.data.Research.marchCap(empire).coerceAtLeast(1L)
    val loadPct = com.example.data.Research.stat(empire, "load") + com.example.data.TalentTree.stat(empire, "load")   // + Caravan Load Capacity
    fun loadOf(a: Army): Long = Math.round(com.example.data.TroopRoster.armyLoad(empire, a) * (1 + loadPct / 100.0))
    fun fitCap(a: Army): Army = if (a.units <= cap) a else a.scaled(((cap - 6).coerceAtLeast(1L).toDouble() / a.units).toFloat())
    fun gatherPick(): Army {
        val full = fitCap(home)
        val need = gatherNeed?.takeIf { it > 0 } ?: return full
        val fullLoad = loadOf(full)
        if (fullLoad <= need) return full
        var a = full.scaled((need.toDouble() / fullLoad * 1.02).toFloat().coerceAtMost(1f))
        // rounding: top up until it carries everything
        var guard = 0
        while (loadOf(a) < need && a.units < full.units && guard++ < 20) a = full.scaled((a.units + maxOf(1L, full.units / 100)).toFloat() / full.units)
        return a
    }
    fun fastPick(): Army = when {
        gather -> gatherPick()
        home.tiers.isNotEmpty() -> TierPicks.highestFirst(home, cap)
        else -> fitCap(home)
    }
    var army by remember { mutableStateOf(if (gather) gatherPick() else fitCap(home.scaled(0.65f))) }
    var frontOpen by remember { mutableStateOf(true) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF14110F)).statusBarsPadding().navigationBarsPadding()) {
            ReportTitleBar("Dispatch", onBack = onDismiss)
            // ---- banners
            Box(Modifier.fillMaxWidth().height(190.dp)) {
                Image(painterResource(R.drawable.banner_battle), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Color(0x99000000)))
                Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Banner(Color(0xFF1F3A6B), "Lv. ${Lord.level(empire.honor)} ${empire.lordName}", empire.avatar, "Your army")
                    Column(Modifier.align(Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (gather) "⛏" else "⚔", fontSize = 40.sp)
                        Text(if (gather) "Gather" else "Attack", color = DGold, fontSize = 15.sp, fontFamily = FontFamily.Serif)
                    }
                    Banner(Color(0xFF6B1F1A), targetName, targetAvatar, targetLine)
                }
            }
            // ---- troops
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                GroupBar("Front Line Troops (${formatCompact(FrontLine.sumOf { army[it] })})", Color(0xFF243A4A), open = frontOpen) { frontOpen = !frontOpen }
                @Composable
                fun rows(t: TroopType, bg: Color) {
                    val tiers = home.tiersOf(t)
                    if (tiers.size > 1) tiers.forEach { tr ->   // part 109: one row per tier you own
                        val picked = if (army.tiers.containsKey(t)) army.tier(t, tr) else 0L
                        TroopRow(t, tr, home.tier(t, tr), picked, bg, tag = "${t.name.lowercase()}_t$tr") {
                            val base = if (army.tiers.containsKey(t)) army else army.with(t, 0L)
                            val room = (cap - (base.units - base.tier(t, tr))).coerceAtLeast(0L)
                            army = base.withTier(t, tr, it.coerceAtMost(room))
                        }
                    } else TroopRow(t, tiers.firstOrNull() ?: TroopTiers.tier(empire, t), home[t], army[t], bg) {
                        val room = (cap - (army.units - army[t])).coerceAtLeast(0L)
                        army = army.with(t, it.coerceAtMost(room))
                    }
                }
                if (frontOpen) FrontLine.forEach { t -> rows(t, Color(0xFF1C2E3A)) }
                GroupBar("Damage Dealing Troops (${formatCompact(Strikers.sumOf { army[it] })})", Color(0xFF5A2A1E), open = true, onClick = null)
                Strikers.forEach { t -> rows(t, Color(0xFF3E2018)) }
                Text(if (gather) "Gathering is safe: troops come back with the site's resources."
                    else "Front-line troops soak up the first blows; damage dealers win the fight. Mix them to counter the enemy.",
                    color = Color(0xFFA8A090), fontSize = 12.sp, modifier = Modifier.padding(12.dp))
            }
            // ---- quick fills by tier (part 109): lower tiers stand in front and soak the first blows
            if (!gather && TierPicks.mixed(home)) Row(Modifier.fillMaxWidth().background(Color(0xFF1C1A18)).padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val cap = com.example.data.Research.marchCap(empire)
                SmallPick("Highest first", Modifier.weight(1f).testTag("dispatch_highest")) { army = TierPicks.highestFirst(home, cap) }
                SmallPick("With meat shields", Modifier.weight(1f).testTag("dispatch_shields")) { army = TierPicks.withMeatShields(home, cap) }
            }
            // ---- formations I-V (part 120): tap to fill the march; 💾 then a slot saves this pick there
            Row(Modifier.fillMaxWidth().background(Color(0xFF1C1A18)).padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (saving) "Save to:" else "Formation", color = DGold, fontSize = 13.sp, modifier = Modifier.width(66.dp))
                val cap = com.example.data.Research.marchCap(empire)
                for (slot in 1..5) {
                    val f = empire.marchFormations[slot]
                    val on = f != null
                    Text(com.example.data.MarchFormation.label(slot), color = if (saving) Color.White else if (on) Color(0xFF2A1F0A) else Color(0xFF6A6258),
                        fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(6.dp))
                            .background(if (saving) Color(0xFF6B4A1A) else if (on) DGold else Color(0xFF2A2420))
                            .clickable(enabled = saving && !army.isEmpty || on) {
                                if (saving) { onSaveFormation(slot, f?.name ?: "", army); saving = false }
                                else if (f != null) army = f.fit(home, cap)
                            }.padding(vertical = 6.dp).testTag("dispatch_formation_$slot"))
                }
                Text(if (saving) "✕" else "💾", fontSize = 16.sp, color = Color.White,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFF2A2420))
                        .clickable(enabled = saving || !army.isEmpty) { saving = !saving }.padding(horizontal = 8.dp, vertical = 4.dp).testTag("dispatch_formation_save"))
            }
            TierPicks.smallLayerWarning(army)?.let {
                Text(it, color = Color(0xFFFFD9A0), fontSize = 13.sp, modifier = Modifier.fillMaxWidth().background(Color(0xFF3A2410))
                    .padding(horizontal = 14.dp, vertical = 6.dp).testTag("dispatch_small_layers"))
            }
            // ---- totals
            Row(Modifier.fillMaxWidth().background(Color(0xFF1C1A18)).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("🐎", fontSize = 26.sp)
                Spacer(Modifier.width(6.dp))
                Text("%,d/%,d".format(army.units, cap), color = if (army.units > cap) Color(0xFFFF6B5A) else DGold, fontSize = 17.sp,
                    modifier = Modifier.weight(1f).testTag("dispatch_count"))
                SquareBtn("✕") { army = Army() }
                Spacer(Modifier.width(16.dp))
                Text("🛒", fontSize = 24.sp)
                Spacer(Modifier.width(6.dp))
                val load = loadOf(army)
                val need = gatherNeed?.takeIf { gather && it > 0 }
                Text(if (need != null) "%,d/%,d".format(minOf(load, need), need) else "%,d".format(load),
                    color = if (need != null && load < need) Color(0xFFFFD9A0) else DGold, fontSize = 17.sp, modifier = Modifier.testTag("dispatch_load"))
            }
            if (heroes != null && heroes.owned.values.any { it.summoned }) Column(Modifier.fillMaxWidth().background(Color(0xFF1C1A18)).padding(horizontal = 14.dp, vertical = 6.dp)) {
                Text("🦸 Heroes leading this march (${picked.size}/${heroes.slots})", color = DGold, fontSize = 14.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    heroes.owned.values.filter { it.summoned }.forEach { h ->
                        val on = h.key in picked
                        val busy = h.key in heroes.busy
                        val name = com.example.data.Heroes.def(h.key)?.name?.substringBefore(" ") ?: h.key
                        Text((if (on) "✓ " else "") + name + if (busy) " (out)" else "",
                            color = if (on) Color.White else if (busy) Color(0xFF6A6258) else Color(0xFFBDB3A0), fontSize = 13.sp,
                            modifier = Modifier.background(if (on) Color(0xFF6B4A1A) else Color(0xFF2A2420), RoundedCornerShape(6.dp))
                                .clickable(enabled = !busy && (on || picked.size < heroes.slots)) { picked = if (on) picked - h.key else picked + h.key }
                                .padding(horizontal = 10.dp, vertical = 6.dp).testTag("dispatch_hero_${h.key}"))
                    }
                }
            }
            if (maxHits > 1) Row(Modifier.fillMaxWidth().background(Color(0xFF1C1A18)).padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("⚔ Multi-hit (VIP 3): $hits monster${if (hits == 1) "" else "s"} in a row, stamina each", color = DGold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                SquareBtn("−") { hits = (hits - 1).coerceAtLeast(1) }
                Spacer(Modifier.width(8.dp))
                SquareBtn("+") { hits = (hits + 1).coerceAtMost(maxHits) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                BigBtn("Fast Pick", gold = true, enabled = true, modifier = Modifier.weight(1f).testTag("dispatch_fast_pick")) { army = fastPick() }
                BigBtn("Dispatch\n⏱ ${formatCountdown(travelMs)}", gold = false, enabled = !army.isEmpty && army.units <= cap, modifier = Modifier.weight(1f).testTag("dispatch_go")) { onHits(hits); if (heroes != null) onHeroes(picked); onDispatch(army) }
            }
        }
    }
}

@Composable
private fun Banner(color: Color, title: String, avatar: String?, line: String) {
    Box(Modifier.width(128.dp).height(180.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            val p = Path().apply { moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, h * 0.86f); lineTo(w / 2, h); lineTo(0f, h * 0.86f); close() }
            drawPath(p, Brush.verticalGradient(listOf(color, color.copy(alpha = 0.75f))))
            for (i in 0..4) drawRect(color.copy(alpha = 0.9f), topLeft = androidx.compose.ui.geometry.Offset(w * (0.06f + i * 0.2f), -8f), size = androidx.compose.ui.geometry.Size(w * 0.1f, 14f))
        }
        Column(Modifier.fillMaxSize().padding(top = 10.dp, start = 6.dp, end = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Box(Modifier.size(78.dp).clip(CircleShape).border(BorderStroke(3.dp, Brush.linearGradient(listOf(Color(0xFFFFE6A0), Color(0xFF8A6D1F)))), CircleShape),
                contentAlignment = Alignment.Center) {
                if (avatar != null) LordAvatar(avatar = avatar, avatarUrl = null, size = 72.dp) else Text("🏯", fontSize = 40.sp)
            }
            Spacer(Modifier.height(4.dp))
            Text(line, color = DGold, fontSize = 12.sp, maxLines = 2, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun GroupBar(title: String, color: Color, open: Boolean, onClick: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp).background(Brush.horizontalGradient(listOf(color, color.copy(alpha = 0.8f), color)))
        .border(BorderStroke(1.dp, Color(0x55FFE6A0))).let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(vertical = 10.dp, horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.weight(1f))
        Text(title, color = DGold, fontSize = 17.sp)
        Spacer(Modifier.weight(1f))
        if (onClick != null) Text(if (open) "▲" else "▼", color = DGold, fontSize = 14.sp)
    }
}

@Composable
private fun TroopRow(t: TroopType, tier: Int, have: Long, n: Long, bg: Color, tag: String = t.name.lowercase(), onChange: (Long) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp).background(bg, RoundedCornerShape(3.dp))
        .border(BorderStroke(1.dp, Color(0x33FFFFFF)), RoundedCornerShape(3.dp)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(64.dp)) {
            Image(painterResource(troopArt(t, tier).takeIf { it != 0 } ?: troopRes(t)), null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp)))
            Text(TroopTiers.roman(tier), color = DGold, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif,
                modifier = Modifier.align(Alignment.BottomEnd).background(Color(0xAA000000), RoundedCornerShape(3.dp)).padding(horizontal = 3.dp))
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("T$tier ${t.displayName}", color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                var text by remember(n) { mutableStateOf(n.toString()) }
                BasicTextField(text, { v -> text = v.filter(Char::isDigit).take(9); onChange((text.toLongOrNull() ?: 0L).coerceIn(0L, have)) },
                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp), cursorBrush = SolidColor(Color.White), singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(70.dp).background(Color(0xFF0E0C0A)).padding(horizontal = 6.dp, vertical = 5.dp).testTag("dispatch_n_$tag"))
                Text("/${formatCompact(have)}", color = DGold, fontSize = 14.sp, modifier = Modifier.padding(start = 3.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                SquareBtn("−") { onChange((n - step(have)).coerceAtLeast(0L)) }
                Slider(value = if (have > 0) n.toFloat() / have else 0f, onValueChange = { onChange((it * have).toLong()) }, enabled = have > 0,
                    colors = SliderDefaults.colors(thumbColor = Color(0xFFCDA45A), activeTrackColor = Color(0xFF3B9AD8), inactiveTrackColor = Color(0xFF0E0C0A)),
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp))
                SquareBtn("+") { onChange((n + step(have)).coerceAtMost(have)) }
            }
        }
    }
}

private fun step(have: Long) = maxOf(1L, have / 20)

@Composable
private fun SmallPick(text: String, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.height(36.dp).clip(RoundedCornerShape(5.dp)).background(Brush.verticalGradient(listOf(Color(0xFF5A4A2E), Color(0xFF3A2E1C))))
        .border(BorderStroke(1.dp, Color(0xFFCDB27A)), RoundedCornerShape(5.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, color = Color.White, fontSize = 14.sp)
    }
}

private fun troopRes(t: TroopType) = when (t) {
    TroopType.INFANTRY -> R.drawable.troop_infantry_1; TroopType.CAVALRY -> R.drawable.troop_cavalry_1
    TroopType.ARCHERS -> R.drawable.troop_archers_1; TroopType.SIEGE -> R.drawable.troop_siege_1
    TroopType.PIKEMEN -> R.drawable.troop_pikemen_1; TroopType.MAGES -> R.drawable.troop_mages_1
}

@Composable
private fun SquareBtn(glyph: String, onClick: () -> Unit) {
    Box(Modifier.size(34.dp).background(Color(0xFF2A2A24), RoundedCornerShape(3.dp)).border(BorderStroke(1.dp, Color(0xFF6B6A5A)), RoundedCornerShape(3.dp))
        .clickable(onClick = onClick), contentAlignment = Alignment.Center) { Text(glyph, color = Color(0xFFE0E0D0), fontSize = 18.sp) }
}

@Composable
private fun BigBtn(text: String, gold: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.height(58.dp).clip(RoundedCornerShape(6.dp))
        .background(when { !enabled -> Brush.verticalGradient(listOf(Color(0xFF3A3530), Color(0xFF26221E)))
            gold -> Brush.verticalGradient(listOf(Color(0xFF8C6E40), Color(0xFF4E3A20)))
            else -> Brush.verticalGradient(listOf(Color(0xFF4A6FB5), Color(0xFF2B4478))) })
        .border(BorderStroke(1.5.dp, Color(0xFFCDB27A)), RoundedCornerShape(6.dp)).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Text(text, color = if (enabled) Color.White else Color(0xFF8A8A8A), fontSize = 17.sp, textAlign = TextAlign.Center, lineHeight = 19.sp)
    }
}

/** Parchment confirm before sending scouts: who, where, what it costs and how long it takes. */
@Composable
fun ScoutConfirmDialog(name: String, avatar: String?, x: Long, y: Long, cost: Long, haveGold: Long, timeMs: Long, onScout: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Box {
            Column(Modifier.fillMaxWidth().padding(top = 10.dp, end = 10.dp).clip(RoundedCornerShape(4.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFEDE8DE), Color(0xFFDCD5C6)))).border(BorderStroke(3.dp, Color(0xFF2A2420)), RoundedCornerShape(4.dp))
                .padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("— Scout —", color = Color(0xFF6A2A22), fontSize = 22.sp, fontFamily = FontFamily.Serif)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Box(Modifier.size(74.dp).clip(CircleShape).border(BorderStroke(3.dp, Color(0xFF9A9A9A)), CircleShape), contentAlignment = Alignment.Center) {
                        LordAvatar(avatar = avatar ?: "crest:1", avatarUrl = null, size = 68.dp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(name, color = PaperInk, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Coordinates: X:$x Y:$y", color = PaperInk, fontSize = 15.sp)
                    }
                }
                Column(Modifier.fillMaxWidth().background(Color(0x22000000)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row { Text("Scout Cost:", color = PaperInk, fontSize = 16.sp, modifier = Modifier.weight(1f)); Text("🪙 %,d".format(cost), color = if (haveGold >= cost) Color(0xFF8A4A1E) else PaperRed, fontSize = 16.sp) }
                    Row { Text("Scout Time:", color = PaperInk, fontSize = 16.sp, modifier = Modifier.weight(1f)); Text("⌛ ${formatCountdown(timeMs)}", color = Color(0xFF8A4A1E), fontSize = 16.sp) }
                }
                if (haveGold < cost) Text("Not enough gold.", color = PaperRed, fontSize = 13.sp)
                Box(Modifier.width(200.dp).height(48.dp).clip(RoundedCornerShape(6.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFFF7E3A8), Color(0xFFD9B35E)))).border(BorderStroke(1.dp, Color(0xFF9A7A3A)), RoundedCornerShape(6.dp))
                    .clickable(enabled = haveGold >= cost, onClick = onScout).testTag("scout_confirm"), contentAlignment = Alignment.Center) {
                    Text("Scout", color = Color(0xFF3A2A14), fontSize = 18.sp)
                }
            }
            Box(Modifier.align(Alignment.TopEnd).size(38.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFFE05A3A), Color(0xFF8A1E12))))
                .clickable(onClick = onDismiss), contentAlignment = Alignment.Center) { Text("✕", color = Color(0xFFFFE6A0), fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        }
    }
}
