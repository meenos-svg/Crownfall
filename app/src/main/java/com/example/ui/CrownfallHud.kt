package com.example.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Forest
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Alliance
import com.example.data.GameCatalog
import com.example.data.PlayerEmpire
import com.example.data.ResourceType
import com.example.data.formatCompact
import com.example.data.formatCountdown
import com.example.ui.theme.ArcaneEmerald
import com.example.ui.theme.BasaltSlate
import com.example.ui.theme.BurnishedCharcoal
import com.example.ui.theme.CrownGold
import com.example.ui.theme.DarkInkOnGold
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.EtchedSteel
import com.example.ui.theme.FoodAmber
import com.example.ui.theme.ForgedIron
import com.example.ui.theme.GildedHighlight
import com.example.ui.theme.GoldCoin
import com.example.ui.theme.IvoryOnCrimson
import com.example.ui.theme.MonoStatStyle
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.RoyalAzure
import com.example.ui.theme.StoneSilver
import com.example.ui.theme.SubtleSteelBorder
import com.example.ui.theme.TimberMoss
import com.example.ui.theme.WarCrimson
import com.example.ui.theme.WeatheredAsh

/**
 * The top of the screen, floating over the citadel: your lord's portrait (keep level, lord XP) on the left,
 * resources across a slim strip, and power with hourglasses and shield below. No solid box, so the
 * estate shows through behind it.
 */
@Composable
fun CrownfallTopResourceHud(
    empire: PlayerEmpire?,
    alliance: Alliance?,
    nowEpochMs: Long,
    modifier: Modifier = Modifier,
    perResourceLastHarvestMs: Map<ResourceType, Long> = emptyMap(),
    onAvatarClick: () -> Unit = {},
    onVipClick: () -> Unit = {},
    onGemsClick: () -> Unit = {},
    onBagClick: () -> Unit = {},
    onShieldClick: () -> Unit = {}
) {
    val pending = if (empire != null) {
        GameCatalog.accruedPendingResources(empire, alliance, nowEpochMs, perResourceLastHarvestMs)
    } else null
    val honor = empire?.honor ?: 0L
    val level = com.example.data.Lord.level(honor)
    val lvFrom = com.example.data.Lord.honorForLevel(level)
    val lvTo = com.example.data.Lord.honorForLevel((level + 1).coerceAtMost(com.example.data.Lord.MAX_LEVEL))
    val xp = if (lvTo <= lvFrom) 1f else ((honor - lvFrom).toFloat() / (lvTo - lvFrom)).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xE6000000), Color(0x99000000), Color.Transparent)))
            .statusBarsPadding()
            .padding(start = 6.dp, end = 8.dp, top = 4.dp, bottom = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            // ---- portrait with keep level and lord XP
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(70.dp)) {
                Box(Modifier.size(66.dp).clip(CircleShape).clickable(onClick = onAvatarClick).testTag("hud_avatar")) {
                    Box(
                        Modifier.fillMaxSize().clip(CircleShape)
                            .border(BorderStroke(2.5.dp, frameBrush(empire?.frame) ?: Brush.linearGradient(listOf(GildedHighlight, CrownGold, Color(0xFF7A5A20)))), CircleShape)
                            .padding(3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        LordAvatar(avatar = empire?.avatar ?: "crest:1", avatarUrl = empire?.avatarUrl, size = 60.dp)
                    }
                    Box(
                        Modifier.align(Alignment.BottomStart).size(24.dp).clip(CircleShape)
                            .background(Brush.linearGradient(listOf(WarCrimson, ObsidianVoid)))
                            .border(1.5.dp, CrownGold, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${empire?.keepLevel ?: 1}", style = MaterialTheme.typography.labelMedium, color = GildedHighlight, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Lv$level", color = GildedHighlight, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(3.dp))
                    Box(
                        Modifier.width(40.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xCC15100C))
                    ) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(xp).background(Brush.horizontalGradient(listOf(Color(0xFF2E6BD6), Color(0xFF6FB6FF)))))
                    }
                }
                // Stamina (issue #189): hunts and rallies spend it; it refills over time.
                if (empire != null) {
                    val st = com.example.data.Stamina.now(empire, nowEpochMs)
                    val frac = (st.toFloat() / com.example.data.Stamina.MAX).coerceIn(0f, 1f)
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("hud_stamina")) {
                        Text("⚡", color = Color(0xFF7FE3C4), fontSize = 8.sp)
                        Spacer(Modifier.width(2.dp))
                        Box(
                            Modifier.width(40.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xCC15100C))
                        ) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(Brush.horizontalGradient(listOf(Color(0xFF1F8A70), Color(0xFF7FE3C4)))))
                        }
                    }
                    Text("$st/${com.example.data.Stamina.MAX}", color = Color(0xFF7FE3C4), fontSize = 8.sp, fontWeight = FontWeight.Bold, lineHeight = 9.sp)
                }
            }
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // ---- resources across a slim strip
                Row(
                    Modifier.fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(Color(0xCC15100C), Color(0x9915100C))), RoundedCornerShape(6.dp))
                        .border(BorderStroke(1.dp, CrownGold.copy(alpha = 0.25f)), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HudResource(Icons.Filled.Grass, FoodAmber, (empire?.food ?: 0L) + (pending?.food ?: 0L), "Food")
                    HudResource(Icons.Filled.Forest, TimberMoss, (empire?.timber ?: 0L) + (pending?.timber ?: 0L), "Timber")
                    HudResource(Icons.Filled.Landscape, StoneSilver, (empire?.stone ?: 0L) + (pending?.stone ?: 0L), "Stone")
                    HudResource(Icons.Filled.MonetizationOn, GoldCoin, (empire?.gold ?: 0L) + (pending?.gold ?: 0L), "Gold")
                }
                // ---- power plaque, hourglasses, shield
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        Modifier
                            .background(Brush.horizontalGradient(listOf(Color(0xE63A100E), Color(0xCC5A1A17), Color(0x663A100E))), RoundedCornerShape(6.dp))
                            .border(BorderStroke(1.dp, CrownGold.copy(alpha = 0.5f)), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("⚔", color = GildedHighlight, fontSize = 14.sp)
                        Spacer(Modifier.width(6.dp))
                        Text("%,d".format(empire?.power ?: 0L), color = GildedHighlight, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Serif)
                    }
                    if (empire != null) VipBadge(empire, nowEpochMs, onClick = onVipClick)
                    if (empire != null) GemBadge(empire, onClick = onGemsClick)
                    Spacer(Modifier.weight(1f))
                    if (empire != null) {   // tap to stack more shield time
                        val on = empire.shieldUntilEpochMs > nowEpochMs
                        HudChip(Icons.Filled.Shield, if (on) ArcaneEmerald else WeatheredAsh,
                            // part 102: a live countdown in hours (e.g. 30:15:22) while a shield is up
                            if (on) com.example.data.formatCountdown(empire.shieldUntilEpochMs - nowEpochMs) else "+", "Peace Shield",
                            Modifier.clickable(onClick = onShieldClick).testTag("hud_shield"))
                    }
                }
            }
        }
    }
}

@Composable
private fun HudResource(icon: ImageVector, tint: Color, value: Long, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ResourceIcon(icon, tint, label, Modifier.size(18.dp))
        Spacer(Modifier.width(3.dp))
        Text(formatCompact(value), color = ParchmentIvory, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun HudChip(icon: ImageVector, tint: Color, text: String, desc: String, modifier: Modifier = Modifier) {
    Row(
        modifier.background(Color(0xB315100C), RoundedCornerShape(10.dp))
            .border(BorderStroke(1.dp, tint.copy(alpha = 0.6f)), RoundedCornerShape(10.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = desc, tint = tint, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(3.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = ParchmentIvory, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun ResourcePill(
    icon: ImageVector,
    tint: Color,
    value: Long,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ForgedIron,
        border = BorderStroke(1.dp, SubtleSteelBorder),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = formatCompact(value),
                style = MaterialTheme.typography.labelMedium,
                color = ParchmentIvory,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ObsidianCard(
    modifier: Modifier = Modifier,
    highlightBorder: Color = EtchedSteel,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        color = ForgedIron,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, highlightBorder),
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .let { base ->
                if (onClick != null) base.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)
                else base
            }
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            content = content
        )
    }
}

@Composable
fun GildedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = CrownGold,
            contentColor = DarkInkOnGold,
            disabledContainerColor = BurnishedCharcoal,
            disabledContentColor = WeatheredAsh
        ),
        modifier = modifier.height(48.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun CrimsonButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = WarCrimson,
            contentColor = IvoryOnCrimson,
            disabledContainerColor = BurnishedCharcoal,
            disabledContentColor = WeatheredAsh
        ),
        modifier = modifier.height(48.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun ActiveTimerRibbon(
    title: String,
    subtitle: String,
    remainingMs: Long,
    accentColor: Color,
    speedupLabel: String,
    onSpeedup: () -> Unit,
    modifier: Modifier = Modifier
) {
    ObsidianCard(
        highlightBorder = accentColor.copy(alpha = 0.75f),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = ParchmentIvory
                )
                Text(
                    text = "$subtitle • ${formatCountdown(remainingMs)}",
                    style = MonoStatStyle,
                    color = accentColor
                )
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onSpeedup,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = if (accentColor == CrownGold) DarkInkOnGold else IvoryOnCrimson
                ),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(speedupLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
        Spacer(Modifier.height(8.dp))
        val progress = (1f - (remainingMs.coerceIn(0L, 60_000L) / 60_000f)).coerceIn(0.12f, 1f)
        LinearProgressIndicator(
            progress = { progress },
            color = accentColor,
            trackColor = BurnishedCharcoal,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
        )
    }
}

fun crestColorToCompose(crest: String): Color = when (crest) {
    "CRIMSON" -> WarCrimson
    "GOLD" -> CrownGold
    "EMERALD" -> ArcaneEmerald
    "ROYAL" -> RoyalAzure
    else -> EtchedSteel
}
