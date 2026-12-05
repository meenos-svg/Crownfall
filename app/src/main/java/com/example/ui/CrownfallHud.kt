package com.example.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R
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

    // Painted HUD (part 137): the portrait frame on the left; the resource bar and the power / VIP / gems / shield
    // plaques on the right. The art is blank; every number is drawn here. Positions are fractions of each picture.
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xE6000000), Color(0x99000000), Color.Transparent)))
            .statusBarsPadding()
            .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            // ---- portrait frame: avatar, Castle level (red shield), lord level (plaque); the green stamina bar across its foot
            Box(Modifier.width(STAM_BAR_W)) {
            BoxWithConstraints(Modifier.align(Alignment.TopCenter).width(FRAME_BOX_W).aspectRatio(FRAME_W / FRAME_H)) {
                val w = maxWidth; val h = maxHeight
                fun fx(px: Float) = w * (px / FRAME_W)
                fun fy(px: Float) = h * (px / FRAME_H)
                // the avatar sits in the frame's dark window (drawn first so the frame's rim overlaps it)
                Image(painterResource(R.drawable.hud_frame), null, contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize())
                Box(
                    Modifier.offset(x = fx(FRAME_CX - FRAME_R), y = fy(FRAME_CY - FRAME_R)).size(fx(FRAME_R * 2))
                        .clip(CircleShape).clickable(onClick = onAvatarClick).testTag("hud_avatar"),
                    contentAlignment = Alignment.Center
                ) { LordAvatar(avatar = empire?.avatar ?: "crest:1", avatarUrl = empire?.avatarUrl, size = fx(FRAME_R * 2)) }
                HudText("${empire?.keepLevel ?: 1}", fx(980f), fy(360f), fx(230f), fy(220f), 17.sp, GildedHighlight)
                HudText("Lv$level", fx(155f), fy(795f), fx(250f), fy(150f), 12.sp, GildedHighlight)
                // lord XP: a thin blue line under the level plaque
                Box(Modifier.offset(x = fx(45f), y = fy(858f)).width(fx(220f)).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xCC15100C))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(xp).background(Brush.horizontalGradient(listOf(Color(0xFF2E6BD6), Color(0xFF6FB6FF)))))
                }
            }
            if (empire != null) {   // stamina (issue #189): the painted green bar, darkened past what you have
                val st = com.example.data.Stamina.now(empire, nowEpochMs)
                val frac = (st.toFloat() / com.example.data.Stamina.MAX).coerceIn(0f, 1f)
                BoxWithConstraints(
                    Modifier.align(Alignment.TopCenter).offset(y = FRAME_BOX_W * (STAM_TOP / FRAME_W))
                        .fillMaxWidth().aspectRatio(STAM_W / STAM_H).testTag("hud_stamina")
                ) {
                    val w = maxWidth; val h = maxHeight
                    Image(painterResource(R.drawable.hud_stamina), "Stamina", contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize())
                    Box(
                        Modifier.offset(x = w * ((STAM_X0 + (STAM_X1 - STAM_X0) * frac) / STAM_W), y = h * (STAM_Y0 / STAM_H))
                            .width(w * ((STAM_X1 - STAM_X0) * (1f - frac) / STAM_W)).height(h * ((STAM_Y1 - STAM_Y0) / STAM_H))
                            .background(Color(0xE10A0E0A))
                    )
                    HudText("$st/${com.example.data.Stamina.MAX}", w * (728f / STAM_W), h * (308f / STAM_H), w * 0.5f, h * 0.3f, 10.sp, Color(0xFFEFF7EA))
                }
            }
            }
            Column(Modifier.weight(1f).padding(top = 2.dp)) {
                // ---- resource bar: the painted icons, live amounts beside them
                BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(RES_W / RES_H)) {
                    val w = maxWidth; val h = maxHeight
                    Image(painterResource(R.drawable.hud_res), null, contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize())
                    val amounts = listOf(
                        (empire?.food ?: 0L) + (pending?.food ?: 0L), (empire?.timber ?: 0L) + (pending?.timber ?: 0L),
                        (empire?.stone ?: 0L) + (pending?.stone ?: 0L), (empire?.gold ?: 0L) + (pending?.gold ?: 0L)
                    )
                    RES_TEXT_X.forEachIndexed { i, (x0, x1) ->
                        HudText(formatCompact(amounts[i]), w * ((x0 + x1) / 2f / RES_W), h * (292f / RES_H), w * ((x1 - x0) / RES_W), h * (150f / RES_H),
                            11.sp, GildedHighlight, Modifier.testTag("hud_res_$i"))
                    }
                }
                // ---- power, VIP, gems, peace shield
                Row(
                    Modifier.fillMaxWidth().offset(y = (-8).dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(R.drawable.hud_power), "Power", modifier = Modifier.height(28.dp).aspectRatio(706f / 987f))
                        Spacer(Modifier.width(2.dp))
                        Text(formatCompact(empire?.power ?: 0L), color = GildedHighlight, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, maxLines = 1,
                            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 4f)))
                    }
                    if (empire != null) PlaqueText(R.drawable.hud_vip, 779f, 396f, 30.dp, "VIP ${com.example.data.Vip.level(empire.vipPoints)}",
                        390f, 240f, if (com.example.data.Vip.active(empire, nowEpochMs)) GildedHighlight else WeatheredAsh,
                        Modifier.clickable(onClick = onVipClick).testTag("hud_vip"))
                    if (empire != null) PlaqueText(R.drawable.hud_gem, 759f, 230f, 24.dp, formatCompact(empire.gems), 445f, 118f, ParchmentIvory,
                        Modifier.clickable(onClick = onGemsClick).testTag("hud_gems"))
                    if (empire != null) {   // tap to stack more shield time; a live countdown while a shield is up (part 102)
                        val on = empire.shieldUntilEpochMs > nowEpochMs
                        PlaqueText(R.drawable.hud_green, 636f, 273f, 24.dp,
                            if (on) com.example.data.formatCountdown(empire.shieldUntilEpochMs - nowEpochMs) else "+",
                            415f, 140f, if (on) ParchmentIvory else WeatheredAsh,
                            Modifier.clickable(onClick = onShieldClick).testTag("hud_shield"))
                    }
                }
            }
        }
    }
}

// hud_frame.webp, cropped art 1161 x 1355: the avatar window, the stamina bar
private const val FRAME_W = 1161f
private const val FRAME_H = 1355f
private const val FRAME_CX = 585f
private const val FRAME_CY = 560f
private const val FRAME_R = 342f
private const val BAR_X0 = 155f
private const val BAR_X1 = 1015f
private const val BAR_Y0 = 985f
private const val BAR_Y1 = 1060f
// hud_stamina.webp, 1704 x 547: the green fill runs x 270..1185, y 245..370; it hangs from frame y 880
private const val STAM_W = 1704f
private const val STAM_H = 547f
private const val STAM_X0 = 270f
private const val STAM_X1 = 1185f
private const val STAM_Y0 = 245f
private const val STAM_Y1 = 370f
private const val STAM_TOP = 890f   // frame-art y where the bar starts
private val FRAME_BOX_W = 112.dp
private val STAM_BAR_W = 124.dp
// hud_res.webp, 1764 x 516: where each amount goes (right of its icon)
private const val RES_W = 1764f
private const val RES_H = 516f
private val RES_TEXT_X = listOf(305f to 480f, 705f to 865f, 1090f to 1250f, 1490f to 1640f)

/** Text centred on a point inside painted art. */
@Composable
private fun HudText(
    text: String, cx: androidx.compose.ui.unit.Dp, cy: androidx.compose.ui.unit.Dp, w: androidx.compose.ui.unit.Dp, h: androidx.compose.ui.unit.Dp,
    size: androidx.compose.ui.unit.TextUnit, color: Color, modifier: Modifier = Modifier
) {
    Box(modifier.offset(x = cx - w / 2, y = cy - h / 2).size(w, h), contentAlignment = Alignment.Center) {
        Text(text, color = color, fontSize = size, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 4f)))
    }
}

/** A painted plaque [artW] x [artH] shown [height] tall, with [text] centred on (tx, ty) in the art's pixels. */
@Composable
private fun PlaqueText(
    art: Int, artW: Float, artH: Float, height: androidx.compose.ui.unit.Dp, text: String, tx: Float, ty: Float, color: Color,
    modifier: Modifier = Modifier
) {
    val width = height * (artW / artH)
    Box(modifier.size(width, height)) {
        Image(painterResource(art), null, contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize())
        HudText(text, width * (tx / artW), height * (ty / artH), width * 0.62f, height * 0.6f, 10.sp, color)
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
