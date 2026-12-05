package com.example.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.Army
import com.example.data.ArenaState
import com.example.data.ExpeditionState
import com.example.data.HeroState
import com.example.data.Heroes
import com.example.data.PlayerEmpire
import com.example.data.formatCompact

private val Win = Color(0xFF5BD17A)
private val Lose = Color(0xFFE0604F)
private val EaGold = Color(0xFFE6C47A)
private val EaIvory = Color(0xFFF2E6C8)
private val EaDim = Color(0xFFB0A898)

private val EaShadow = TextStyle(shadow = Shadow(Color.Black, blurRadius = 8f))

/** Gold serif text with a dark shadow, as on the painted plaques. */
@Composable
private fun Serif(text: String, size: TextUnit, color: Color = EaGold, modifier: Modifier = Modifier, bold: Boolean = true, align: TextAlign? = null) {
    Text(text, color = color, fontSize = size, fontFamily = FontFamily.Serif, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        style = EaShadow, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = align, modifier = modifier)
}

/** A painted frame stretched to the size of whatever is drawn on it. */
@Composable
private fun Framed(art: Int, modifier: Modifier, padding: androidx.compose.foundation.layout.PaddingValues, content: @Composable () -> Unit) {
    Box(modifier) {
        Image(painterResource(art), null, contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize())
        Box(Modifier.padding(padding)) { content() }
    }
}

@Composable
private fun RoundBack(onClick: () -> Unit, tag: String) {
    Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0xCC0B0806)).border(1.5.dp, EaGold, CircleShape).clickable(onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center) { Text("←", color = EaGold, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
}

/** A gold-rimmed pill with an icon and a value (tickets, coins, idle hours). */
@Composable
private fun ValuePill(icon: Int, value: String, modifier: Modifier = Modifier, plus: (() -> Unit)? = null) {
    Row(modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xD90B0806)).border(1.dp, EaGold.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
        .padding(start = 2.dp, end = 8.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(icon), null, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(4.dp))
        Text(value, color = EaIvory, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        if (plus != null) {
            Spacer(Modifier.width(6.dp))
            Box(Modifier.size(20.dp).border(1.dp, EaGold, RoundedCornerShape(4.dp)).clickable(onClick = plus).testTag("arena_buy_ticket"),
                contentAlignment = Alignment.Center) { Text("+", color = EaGold, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

/** A small dark gold-rimmed button with a label (secondary actions). */
@Composable
private fun EaButton(label: String, enabled: Boolean = true, modifier: Modifier = Modifier, tag: String = "", onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(Brush.verticalGradient(listOf(Color(0xFF2A221A), Color(0xFF14100C))))
        .border(1.dp, EaGold.copy(alpha = if (enabled) 0.9f else 0.3f), RoundedCornerShape(8.dp))
        .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 10.dp, vertical = 9.dp).let { if (tag.isNotEmpty()) it.testTag(tag) else it },
        contentAlignment = Alignment.Center) {
        Text(label, color = if (enabled) EaGold else EaDim.copy(alpha = 0.6f), fontSize = 13.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center)
    }
}

// ============================================================================================ Arena

/** Each tier's painted crest. */
private fun tierCrest(tier: String) = when (tier) {
    "SILVER" -> R.drawable.arena_crest_silver; "GOLD" -> R.drawable.arena_crest_gold
    "DIAMOND" -> R.drawable.arena_crest_diamond; "SOVEREIGN" -> R.drawable.arena_crest_sovereign
    else -> R.drawable.arena_crest_bronze
}

private fun tierColor(tier: String) = when (tier) {
    "BRONZE" -> Color(0xFFD49A62); "SILVER" -> Color(0xFFD8DEE8); "DIAMOND" -> Color(0xFF9FD4FF); "SOVEREIGN" -> Color(0xFFFF6A55)
    else -> EaGold
}

/** Rating where each tier starts (TIERS in Arena.kt). */
private val TierFloors = listOf(0, 1100, 1400, 1700, 2000)

/** Hero Vanguard Arena (part 71; painted in part 137). */
@Composable
fun ArenaScreen(
    st: ArenaState?, heroes: HeroState, onLoad: () -> Unit, onSetTeam: (List<String>) -> Unit, onFight: (String) -> Unit,
    onBuyTicket: () -> Unit, onClaim: (String) -> Unit, onShop: (String) -> Unit, onDismiss: () -> Unit
) {
    LaunchedEffect(Unit) { onLoad() }
    var picking by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf(listOf<String>()) }
    var sheet by remember { mutableStateOf<String?>(null) }   // SHOP, RULES, LOG
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xFF0B0806))) {
            Image(painterResource(R.drawable.arena_bg), null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0x99000000), Color(0x33000000), Color(0xB3000000)))))
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // ---- header
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundBack(onDismiss, "arena_close")
                    Spacer(Modifier.width(8.dp))
                    Serif("HERO ARENA", 24.sp, modifier = Modifier.weight(1f))
                    if (st != null) Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ValuePill(R.drawable.arena_coin, formatCompact(st.coins))
                        ValuePill(R.drawable.arena_ticket, "${st.tickets}",
                            plus = if (st.bought < ArenaState.MAX_BUY) onBuyTicket else null)
                    }
                }
                if (st == null) { Serif("Loading…", 16.sp, EaDim); return@Column }

                // ---- tier and rating, on the wide panel
                val ti = ArenaState.TIERS.indexOfFirst { it.first == st.tier }.coerceAtLeast(0)
                val floor = TierFloors.getOrElse(ti) { 0 }; val next = TierFloors.getOrNull(ti + 1)
                Framed(R.drawable.arena_panel_wide, Modifier.fillMaxWidth().aspectRatio(800f / 470f),
                    androidx.compose.foundation.layout.PaddingValues(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 18.dp)) {
                    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(0.9f)) {
                            Image(painterResource(tierCrest(st.tier)), st.tier,
                                modifier = Modifier.fillMaxWidth(0.95f).aspectRatio(420f / 512f).testTag("arena_crest"))
                            Serif(st.tier, 20.sp, tierColor(st.tier))
                        }
                        Column(Modifier.weight(1.1f).padding(start = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Serif("RATING", 12.sp, EaDim, bold = false)
                            Serif("%,d".format(st.rating), 28.sp, EaIvory)
                            Serif("RANK", 12.sp, EaDim, bold = false)
                            Serif(if (st.rank > 0) "#%,d".format(st.rank) else "—", 18.sp, EaGold)
                            Text("${st.wins}W  ${st.losses}L", color = EaDim, fontSize = 12.sp)
                            if (next != null) {
                                val frac = ((st.rating - floor).toFloat() / (next - floor)).coerceIn(0f, 1f)
                                Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xCC000000))
                                    .border(1.dp, EaGold.copy(alpha = 0.6f), RoundedCornerShape(5.dp))) {
                                    Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(Brush.horizontalGradient(listOf(Color(0xFF8A5A10), EaGold))))
                                }
                                Text("${st.rating - floor} / ${next - floor} to ${ArenaState.TIERS[ti + 1].first.lowercase().replaceFirstChar { it.uppercase() }}",
                                    color = EaDim, fontSize = 11.sp)
                            } else Text("Top tier", color = EaDim, fontSize = 11.sp)
                        }
                    }
                }

                // ---- your team: front 2, back 3
                Framed(R.drawable.arena_panel_wide, Modifier.fillMaxWidth(),
                    androidx.compose.foundation.layout.PaddingValues(horizontal = 22.dp, vertical = 20.dp)) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Serif("⚔  YOUR TEAM", 17.sp)
                        Text("FRONT 2 • BACK 3" + if (!st.saved) " • your best heroes" else "", color = EaDim, fontSize = 11.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { st.team.take(2).forEach { HeroCoin(it, heroes, 64.dp) } }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { st.team.drop(2).take(3).forEach { HeroCoin(it, heroes, 58.dp) } }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("TEAM POWER  ", color = EaDim, fontSize = 12.sp)
                            Serif(formatCompact(st.power), 18.sp, EaIvory)
                        }
                        EaButton("Change team", modifier = Modifier.fillMaxWidth(0.6f), tag = "arena_team") { picking = true; pick = st.team }
                    }
                }

                // ---- rivals
                Serif("⚔  RIVALS", 18.sp, modifier = Modifier.padding(top = 4.dp, start = 4.dp))
                st.rivals.forEach { r -> RivalRow(r.name + if (r.npc) " (ladder)" else "", r.rating, r.power, st.tickets > 0) { onFight(r.id) } }
                if (st.tickets == 0) Text(if (st.bought < ArenaState.MAX_BUY) "No tickets left. Tap + above for one (💎 ${ArenaState.TICKET_GEMS}, ${st.bought}/${ArenaState.MAX_BUY} today)."
                    else "No tickets left today.", color = EaDim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 6.dp))

                // ---- bottom actions
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EaButton("Daily\ncoins", st.dailyReady, Modifier.weight(1f), "arena_daily") { onClaim("DAILY") }
                    EaButton("Weekly\nprize", st.weeklyReady, Modifier.weight(1f), "arena_weekly") { onClaim("WEEKLY") }
                    EaButton("Shop", true, Modifier.weight(1f).height(56.dp), "arena_shop") { sheet = "SHOP" }
                    EaButton("Rules", true, Modifier.weight(1f).height(56.dp), "arena_rules") { sheet = "RULES" }
                }
                if (st.log.isNotEmpty()) {
                    Serif("RECENT", 15.sp, modifier = Modifier.padding(start = 4.dp))
                    st.log.forEach { l -> Text((if (l.victory) "Won vs " else "Lost vs ") + l.name + " (" + (if (l.delta >= 0) "+" else "") + l.delta + ")",
                        color = if (l.victory) Win else Lose, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp)) }
                }
                Spacer(Modifier.height(16.dp))
            }

            // ---- team picker
            if (picking) EaSheet("Choose your team", onDismiss = { picking = false }) {
                Text("Tap up to 5 heroes in order. The first 2 hold the front row.", color = EaIvory, fontSize = 14.sp)
                Heroes.ROSTER.filter { heroes.of(it.key).summoned }.forEach { d ->
                    val i = pick.indexOf(d.key)
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (i >= 0) Color(0x33E6C47A) else Color(0x22000000))
                        .clickable { pick = if (i >= 0) pick - d.key else if (pick.size < ArenaState.TEAM) pick + d.key else pick }.padding(6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        HeroCoin(d.key, heroes, 40.dp)
                        Spacer(Modifier.width(8.dp))
                        Text((if (i >= 0) "${i + 1}. " else "") + d.name, color = EaIvory, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text("★".repeat(heroes.of(d.key).stars), color = EaGold, fontSize = 12.sp)
                    }
                }
                EaButton("Save team", pick.isNotEmpty(), Modifier.fillMaxWidth(), "arena_save_team") { onSetTeam(pick); picking = false }
            }
            when (sheet) {
                "SHOP" -> EaSheet("Arena Shop", onDismiss = { sheet = null }) {
                    Text("${formatCompact(st?.coins ?: 0)} Arena Coins • each item costs ${ArenaState.SHOP_PRICE}", color = EaIvory, fontSize = 15.sp)
                    val can = (st?.coins ?: 0) >= ArenaState.SHOP_PRICE
                    EaButton("Legendary hero shard", can, Modifier.fillMaxWidth()) { onShop("LEG_SHARD") }
                    EaButton("Epic forge material", can, Modifier.fillMaxWidth()) { onShop("EPIC_MAT") }
                }
                "RULES" -> EaSheet("How the Arena works", onDismiss = { sheet = null }) {
                    Text("Five heroes fight, each leading 1,000 troops of its class (tier by stars). Nobody is wounded. A win takes rating from your rival.",
                        color = EaIvory, fontSize = 15.sp, lineHeight = 21.sp)
                    Serif("Tier rewards", 16.sp, modifier = Modifier.padding(top = 4.dp))
                    ArenaState.TIERS.forEach { (t, at, what) ->
                        val mine = t == st?.tier
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (mine) Color(0x33E6C47A) else Color(0x33000000))
                            .border(1.dp, if (mine) EaGold else Color(0x33E6C47A), RoundedCornerShape(8.dp)).padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Image(painterResource(tierCrest(t)), null, modifier = Modifier.size(40.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(t.lowercase().replaceFirstChar { it.uppercase() }, color = tierColor(t), fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Serif)
                                    Text("  rating $at" + if (mine) "  • you" else "", color = EaDim, fontSize = 12.sp)
                                }
                                Text(what, color = EaIvory, fontSize = 14.sp, lineHeight = 19.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A hero's round portrait in a gold ring, with its stars under it. */
@Composable
private fun HeroCoin(key: String, heroes: HeroState, size: Dp) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size).clip(CircleShape).background(Color(0xFF1A1410)).border(2.dp, EaGold, CircleShape), contentAlignment = Alignment.Center) {
            val art = heroArt(key)
            if (art != 0) Image(painterResource(art), Heroes.def(key)?.name ?: key, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Text(Heroes.def(key)?.icon ?: "?", fontSize = 22.sp)
        }
        Text("★".repeat(heroes.of(key).stars), color = EaGold, fontSize = 9.sp)
    }
}

/** A rival on the painted row frame: portrait, name and rating, power, the FIGHT plaque. */
@Composable
private fun RivalRow(name: String, rating: Int, power: Long, canFight: Boolean, onFight: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(900f / 289f)) {
        val w = maxWidth; val h = maxHeight
        Image(painterResource(R.drawable.arena_row), null, contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize())
        Image(painterResource(R.drawable.chat_avatar), null, modifier = Modifier.offset(x = w * (55f / 900f), y = h * 0.2f).size(h * 0.6f))
        Column(Modifier.offset(x = w * (255f / 900f)).fillMaxHeight().width(w * (330f / 900f)), verticalArrangement = Arrangement.Center) {
            Serif(name, 15.sp, EaIvory)
            Text("Rating %,d".format(rating), color = EaGold, fontSize = 12.sp)
            Text("Power ${formatCompact(power)}", color = EaDim, fontSize = 12.sp)
        }
        Box(Modifier.align(Alignment.CenterEnd).padding(end = w * (40f / 900f)).height(h * 0.82f).aspectRatio(360f / 247f)
            .alpha(if (canFight) 1f else 0.45f).clickable(enabled = canFight, onClick = onFight).testTag("arena_fight")) {
            Image(painterResource(R.drawable.arena_fight), "Fight", contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize())
            Serif("FIGHT", 14.sp, EaIvory, Modifier.align(Alignment.Center).padding(top = 14.dp))
        }
    }
}

/** A painted pop-up: the tall panel with a title and content. */
@Composable
private fun EaSheet(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    // A solid dark card with a gold rim: the ornate frame's border ate the text on narrow phones.
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF1E1813), Color(0xFF120E0B))))
                .border(2.dp, EaGold.copy(alpha = 0.8f), RoundedCornerShape(14.dp))
                .verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Serif(title, 20.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, EaGold, Color.Transparent))))
            content()
            EaButton("Close", true, Modifier.fillMaxWidth()) { onDismiss() }
        }
    }
}

// ======================================================================================= Expedition

private const val PER_CHAPTER = 5
private val ChapterNames = listOf(
    "The Ashen Wastes", "Cinder Road", "The Burning Breach",
    "The Frozen Pass", "Rimeguard Ruins", "The Howling Tower",
    "The Poisoned Fen", "Sunken Temples", "The Rotting Spires",
    "The Black Crag", "Bloodstone Road", "The Dread Citadel"
)

/** Three chapters per land: ash wastes, frozen pass, poisoned swamp, black crag. */
private fun chapterMap(chapter: Int) = when (chapter / 3) {
    0 -> R.drawable.exp_map_ash; 1 -> R.drawable.exp_map_frost; 2 -> R.drawable.exp_map_swamp; else -> R.drawable.exp_map_crag
}
private val StageNames = listOf("Outpost", "Ridge Camp", "Scorched Ford", "Watchfire", "Stronghold")

/** Where the five stages of a chapter sit on the map (fractions of the map box), bottom-left up to the fortress. */
private val Nodes = listOf(0.20f to 0.84f, 0.44f to 0.66f, 0.20f to 0.47f, 0.56f to 0.33f, 0.74f to 0.17f)

private fun troopArt(key: String, tier: Int) = when (key) {
    "infantry" -> listOf(R.drawable.troop_infantry_1, R.drawable.troop_infantry_2, R.drawable.troop_infantry_3, R.drawable.troop_infantry_4)
    "cavalry" -> listOf(R.drawable.troop_cavalry_1, R.drawable.troop_cavalry_2, R.drawable.troop_cavalry_3, R.drawable.troop_cavalry_4)
    "archers" -> listOf(R.drawable.troop_archers_1, R.drawable.troop_archers_2, R.drawable.troop_archers_3, R.drawable.troop_archers_4)
    "siege" -> listOf(R.drawable.troop_siege_1, R.drawable.troop_siege_2, R.drawable.troop_siege_3, R.drawable.troop_siege_4)
    "pikemen" -> listOf(R.drawable.troop_pikemen_1, R.drawable.troop_pikemen_2, R.drawable.troop_pikemen_3, R.drawable.troop_pikemen_4)
    "mages" -> listOf(R.drawable.troop_mages_1, R.drawable.troop_mages_2, R.drawable.troop_mages_3, R.drawable.troop_mages_4)
    else -> null
}?.getOrNull((tier - 1).coerceIn(0, 3))

private val Greyed = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** Solo Expedition (part 71; the chapter map in part 137): 12 chapters of 5 stages, the idle chest, pick and deploy. */
@Composable
fun ExpeditionScreen(st: ExpeditionState?, empire: PlayerEmpire, onLoad: () -> Unit, onFight: (Army) -> Unit, onClaimIdle: () -> Unit, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { onLoad() }
    var army by remember { mutableStateOf(Army.of(empire).scaled(0.5f)) }
    val current = ((st?.stage ?: 0) + 1).coerceAtMost(ExpeditionState.LAST)          // the stage to fight next
    var chapter by remember(st?.stage) { mutableIntStateOf((current - 1) / PER_CHAPTER) }
    val lastChapter = (ExpeditionState.LAST - 1) / PER_CHAPTER
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xFF0B0806))) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                // ================= the chapter map
                BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(720f / 1000f)) {
                    val w = maxWidth; val h = maxHeight
                    Image(painterResource(chapterMap(chapter)), null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
                        modifier = Modifier.matchParentSize())
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color(0xB3000000), 0.25f to Color.Transparent,
                        0.85f to Color.Transparent, 1f to Color(0xFF0B0806))))
                    // path between the stages
                    Canvas(Modifier.matchParentSize()) {
                        val pts = Nodes.map { (x, y) -> Offset(size.width * x, size.height * y) }
                        for (i in 0 until pts.size - 1) drawLine(Color(0xFFE6C47A).copy(alpha = 0.8f), pts[i], pts[i + 1], strokeWidth = 5f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 16f)), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                    // stages
                    Nodes.forEachIndexed { i, (x, y) ->
                        val stage = chapter * PER_CHAPTER + i + 1
                        val boss = stage % 15 == 0
                        StageNode(stage, boss, cleared = stage <= (st?.stage ?: 0), isCurrent = stage == current && st?.done != true,
                            size = if (boss) w * 0.26f else w * 0.17f, modifier = Modifier.offset(x = w * x, y = h * y))
                    }
                    // header
                    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        RoundBack(onDismiss, "exp_close")
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Serif("EXPEDITION", 22.sp)
                            Text("Chapter ${chapter + 1}: ${ChapterNames[chapter]}", color = when (chapter / 3) {
                                1 -> Color(0xFFA8D4FF); 2 -> Color(0xFF9FE08A); else -> Color(0xFFFF8A6A) }, fontSize = 13.sp, fontFamily = FontFamily.Serif,
                                style = EaShadow)
                        }
                        if (st != null) IdleChest(st, onClaimIdle)
                    }
                    // chapter arrows
                    if (chapter > 0) ChapterArrow("‹", Modifier.align(Alignment.CenterStart)) { chapter-- }
                    if (chapter < lastChapter) ChapterArrow("›", Modifier.align(Alignment.CenterEnd)) { chapter++ }
                }

                if (st == null) { Serif("Loading…", 16.sp, EaDim, Modifier.padding(16.dp)); return@Column }
                Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    if (st.done) {
                        Serif("Every stage is conquered!", 18.sp, Win, Modifier.padding(16.dp))
                        Text("The idle chest keeps filling at the top rate.", color = EaDim, fontSize = 13.sp)
                        return@Column
                    }
                    // ================= the stage banner
                    val ch = (current - 1) / PER_CHAPTER; val pos = (current - 1) % PER_CHAPTER
                    Framed(R.drawable.exp_banner, Modifier.fillMaxWidth(0.92f).aspectRatio(700f / 343f),
                        androidx.compose.foundation.layout.PaddingValues(top = 0.dp)) {
                        BoxWithConstraints(Modifier.fillMaxSize()) {
                            Column(Modifier.fillMaxWidth().padding(top = maxHeight * 0.42f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Serif("STAGE ${ch + 1}-${pos + 1}", 26.sp)
                                Text(if (st.nextBoss) "Boss: ${ChapterNames[ch]}" else StageNames[pos], color = EaIvory, fontSize = 14.sp, fontFamily = FontFamily.Serif)
                            }
                        }
                    }
                    Row(Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xCC1A0806)).border(1.dp, Color(0xFFB0403A), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("RECOMMENDED POWER  ", color = Color(0xFFFF8A6A), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Serif(formatCompact(st.nextPower), 16.sp, EaIvory)
                        Text("   • enemy T${st.nextTier}", color = EaDim, fontSize = 11.sp)
                    }
                    if (st.nextBoss) Text("First clear: ${ExpeditionState.bossPrize(current)}", color = Win, fontSize = 13.sp, textAlign = TextAlign.Center)

                    // ================= enemy forces
                    Serif("ENEMY FORCES", 16.sp, modifier = Modifier.padding(top = 4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                        st.nextArmy.entries.filter { it.value > 0 }.forEach { (k, n) ->
                            TroopCard(k, st.nextTier, "x${formatCompact(n)}", enemy = true, modifier = Modifier.weight(1f, fill = false).width(76.dp))
                        }
                    }
                    Text("Bring what counters them.", color = EaDim, fontSize = 11.sp)

                    // ================= your expedition force
                    Framed(R.drawable.arena_panel_wide, Modifier.fillMaxWidth(),
                        androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 22.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Serif("YOUR EXPEDITION FORCE", 16.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
                            ArmyPicker(home = Army.of(empire), army = army, onChange = { army = it }, accent = EaGold, cap = st.marchCap)
                        }
                    }
                    // power vs recommended, difficulty
                    val ratio = if (army.power <= 0) 9f else st.nextPower.toFloat() / army.power
                    val pips = when { ratio < 0.6f -> 1; ratio < 0.8f -> 2; ratio < 1f -> 3; ratio < 1.15f -> 4; ratio < 1.4f -> 5; ratio < 1.8f -> 6; else -> 7 }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("TOTAL POWER", color = EaDim, fontSize = 11.sp)
                            Serif("${formatCompact(army.power)} / ${formatCompact(st.nextPower)}", 20.sp,
                                if (army.power >= st.nextPower) Win else EaIvory)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("CHALLENGE", color = Color(0xFFFF8A6A), fontSize = 11.sp)
                            Row { repeat(7) { i -> Text("◆", color = if (i < pips) Color(0xFFE0402E) else Color(0xFF3A3430), fontSize = 14.sp) } }
                        }
                    }
                    // ================= deploy
                    Box(Modifier.fillMaxWidth(0.9f).aspectRatio(700f / 313f).alpha(if (army.power > 0) 1f else 0.5f)
                        .clickable(enabled = army.power > 0) { onFight(army) }.testTag("exp_fight")) {
                        Image(painterResource(R.drawable.exp_deploy), "Deploy", contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize())
                        BoxWithConstraints(Modifier.matchParentSize()) {
                            Serif("DEPLOY", 26.sp, EaIvory, Modifier.offset(x = maxWidth * 0.42f).align(Alignment.CenterStart))
                        }
                    }
                    Text("No stamina, and no troops are lost.", color = EaDim, fontSize = 11.sp)
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

/** One stage on the map: the medallion (gold and glowing when it's next, greyed when locked), the boss shield, a check when cleared. */
@Composable
private fun StageNode(stage: Int, boss: Boolean, cleared: Boolean, isCurrent: Boolean, size: Dp, modifier: Modifier) {
    val pulse by rememberInfiniteTransition(label = "node").animateFloat(0.55f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulse")
    val locked = !cleared && !isCurrent
    Box(modifier.offset(x = -size / 2, y = -size / 2).size(size), contentAlignment = Alignment.Center) {
        if (isCurrent) Box(Modifier.size(size * 1.35f).alpha(pulse).background(Brush.radialGradient(listOf(Color(0xCCFFB040), Color.Transparent)), CircleShape))
        val medal = when { boss -> R.drawable.exp_boss; isCurrent -> R.drawable.exp_medal_glow; locked -> R.drawable.exp_medal_locked; else -> R.drawable.exp_medal }
        Image(painterResource(medal), null, colorFilter = if (locked && boss) Greyed else null,
            modifier = Modifier.fillMaxSize().alpha(if (locked && boss) 0.6f else 1f))
        if (cleared) Image(painterResource(R.drawable.exp_check), "Cleared", modifier = Modifier.size(size * if (boss) 0.38f else 0.5f)
            .let { if (boss) it.align(Alignment.BottomEnd) else it })
        else if (!boss) Serif("$stage", (size.value * 0.26f).sp, if (locked) EaDim else EaIvory)
        Box(Modifier.align(Alignment.BottomCenter).offset(y = 10.dp).size(22.dp).clip(CircleShape).background(Color(0xE60B0806))
            .border(1.dp, EaGold, CircleShape), contentAlignment = Alignment.Center) {
            Text("${(stage - 1) % PER_CHAPTER + 1}", color = EaGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ChapterArrow(glyph: String, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.padding(6.dp).size(36.dp, 56.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x990B0806)).border(1.dp, EaGold.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
        .clickable(onClick = onClick), contentAlignment = Alignment.Center) { Text(glyph, color = EaGold, fontSize = 28.sp) }
}

/** The idle chest in the map's corner: hours filled of 24; tap to claim. */
@Composable
private fun IdleChest(st: ExpeditionState, onClaim: () -> Unit) {
    val ready = st.stage > 0 && st.idleHours >= 1.0 / 6
    val pulse by rememberInfiniteTransition(label = "chest").animateFloat(0.9f, 1.06f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "c")
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(enabled = ready, onClick = onClaim).testTag("exp_idle")) {
        Image(painterResource(R.drawable.exp_chest), "Idle chest", modifier = Modifier.size(54.dp)
            .graphicsLayer { val s = if (ready) pulse else 1f; scaleX = s; scaleY = s }.alpha(if (ready) 1f else 0.6f))
        Text("${"%.1f".format(st.idleHours)} / 24h", color = if (ready) EaGold else EaDim, fontSize = 10.sp, fontWeight = FontWeight.Bold, style = EaShadow)
        Text("${formatCompact(st.xpRate)} XP • ${formatCompact(st.goldRate)} Gold /h", color = EaDim, fontSize = 8.sp, style = EaShadow)
    }
}

/** A troop on the painted card: its portrait in the window, the count on the nameplate. Red-tinted for the enemy. */
@Composable
private fun TroopCard(key: String, tier: Int, label: String, enemy: Boolean, modifier: Modifier) {
    BoxWithConstraints(modifier.aspectRatio(300f / 518f)) {
        val w = maxWidth; val h = maxHeight
        val art = troopArt(key, tier)
        Box(Modifier.offset(x = w * 0.2f, y = h * 0.12f).size(w * 0.6f, h * 0.58f).clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
            .background(if (enemy) Color(0xFF3A0E0A) else Color(0xFF2A2010)), contentAlignment = Alignment.Center) {
            if (art != null) Image(painterResource(art), key, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Image(painterResource(R.drawable.exp_card), null, contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize(),
            colorFilter = if (enemy) ColorFilter.tint(Color(0xFFFF9080), androidx.compose.ui.graphics.BlendMode.Modulate) else null)
        Column(Modifier.offset(y = h * 0.745f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(key.replaceFirstChar { it.uppercase() }, color = EaIvory, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Text(label, color = EaGold, fontSize = 12.sp, fontWeight = FontWeight.Bold, style = EaShadow,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp))
    }
}
