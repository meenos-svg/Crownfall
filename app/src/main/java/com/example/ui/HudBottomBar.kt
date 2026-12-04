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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CrownGold
import com.example.ui.theme.GildedHighlight
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.RoyalAzure

/** One tab on the bottom bar. [index] is the screen it opens, or -1 for an action (like opening your profile). */
private data class BarItem(val index: Int, val icon: String, val label: String, val tag: String)

private val BarItems = listOf(
    BarItem(-2, "⚔", "Heroes", "nav_heroes"),   // part 99: opens the hero roster
    BarItem(-3, "🎒", "Bag", "nav_bag"),          // part 99: opens Items
    BarItem(2, "🛡", "Alliance", "nav_alliance"),
    // part 105: no War tab. Battle reports are in Mail, rankings and your name in your profile, alliance wars in Alliance
    BarItem(4, "✉", "Mail", "nav_mail")
)

/**
 * The bottom of the screen: a line of alliance chat you can tap, then the bar itself. On the left a
 * painted map tile takes you between your citadel and the realm (it shows where you'll go);
 * then Heroes, Bag, Alliance, War Room and Mail. (Your profile opens from the avatar in the top bar.)
 */
@Composable
fun CrownfallBottomBar(
    selectedTab: Int,
    mailBadge: Int,
    chatLine: Pair<String, String>?,
    onSelect: (Int) -> Unit,
    onLord: () -> Unit,
    onChat: () -> Unit,
    onHeroes: () -> Unit = {},
    onBag: () -> Unit = {}
) {
    Column(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000), Color(0xF20B0806), Color(0xFF0B0806))))
            .navigationBarsPadding()
    ) {
        // ---- chat ticker: newest alliance line (or an invitation to chat); tap opens Chat
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 2.dp)
                .clip(RoundedCornerShape(8.dp)).background(Color(0xB315100C))
                .clickable(onClick = onChat).padding(horizontal = 10.dp, vertical = 5.dp)
                .testTag("chat_ticker"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("💬", fontSize = 13.sp)
            Spacer(Modifier.width(6.dp))
            if (chatLine != null) {
                Text(chatLine.first + ": ", color = RoyalAzure, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(chatLine.second, color = ParchmentIvory, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                Text("Tap to chat with the realm", color = ParchmentIvory.copy(alpha = 0.7f), fontSize = 13.sp, maxLines = 1)
            }
        }
        // ---- the shield plate: five painted shields on a stone ledge (realm/citadel, Heroes, Bag, Alliance, Mail)
        Box(Modifier.fillMaxWidth().aspectRatio(PLATE_RATIO).testTag("nav_plate")) {
            Image(painterResource(R.drawable.hud_bottom_plate), null, contentScale = ContentScale.FillBounds,
                modifier = Modifier.matchParentSize())
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.matchParentSize()) {
                val w = maxWidth; val h = maxHeight
                val slotW = w * 0.18f
                @Composable
                fun Slot(i: Int, tag: String, onClick: () -> Unit, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
                    Box(
                        Modifier.offset(x = w * SHIELD_X[i] - slotW / 2).width(slotW).height(h)
                            .clickable(onClick = onClick).testTag(tag)
                    ) { content() }
                }
                @Composable
                fun Label(text: String, selected: Boolean, modifier: Modifier) {
                    Text(text, color = if (selected) GildedHighlight else ParchmentIvory, fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1,
                        style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 4f)),
                        modifier = modifier)
                }
                val iconSize = minOf(w * 0.085f, h * 0.36f)

                // A painted shield button (navshield_<name>.webp) takes the whole slot when it exists; it has its own name.
                val shieldH = h * 0.92f
                val shieldW = minOf(shieldH * SHIELD_ART_RATIO, slotW)

                // shield 1: the map tile, citadel <-> realm (shows where you'll go)
                val toRealm = selectedTab == 0
                val mapShield = namedArt(if (toRealm) "navshield_realm" else "navshield_citadel")
                if (mapShield != 0) Box(Modifier.offset(x = w * SHIELD_X[0] - shieldW / 2)) {
                    TutorialSpot(active = toRealm && com.example.data.Tutorial.focus.value == com.example.data.TutorialStep.REALM) {
                        ShieldButton(mapShield, if (toRealm) "Realm" else "Citadel", shieldW, shieldH, false, 0,
                            Modifier.testTag(if (toRealm) "nav_realm" else "nav_citadel")) { onSelect(if (toRealm) 1 else 0) }
                    }
                } else
                Slot(0, if (toRealm) "nav_realm" else "nav_citadel", { onSelect(if (toRealm) 1 else 0) }) {
                    TutorialSpot(active = toRealm && com.example.data.Tutorial.focus.value == com.example.data.TutorialStep.REALM,
                        modifier = Modifier.align(Alignment.TopCenter).offset(y = h * SHIELD_Y - iconSize * 0.6f)) {
                        Image(painterResource(if (toRealm) R.drawable.thumb_realm else R.drawable.thumb_citadel), null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(iconSize * 1.2f).clip(CircleShape).border(1.5.dp, CrownGold, CircleShape))
                    }
                    Label(if (toRealm) "Realm" else "Citadel", false, Modifier.align(Alignment.TopCenter).offset(y = h * LABEL_Y))
                }

                BarItems.forEachIndexed { n, item ->
                    val selected = item.index == selectedTab
                    val onTap = { when (item.index) { -2 -> onHeroes(); -3 -> onBag(); -1 -> onLord(); else -> onSelect(item.index) } }
                    val shield = namedArt("navshield_" + item.tag.removePrefix("nav_"))
                    if (shield != 0) {
                        ShieldButton(shield, item.label, shieldW, shieldH, selected, if (item.index == 4) mailBadge else 0,
                            Modifier.offset(x = w * SHIELD_X[n + 1] - shieldW / 2).testTag(item.tag),
                            openArt = namedArt("navshield_" + item.tag.removePrefix("nav_") + "_open"), onClick = onTap)
                        return@forEachIndexed
                    }
                    Slot(n + 1, item.tag, { when (item.index) { -2 -> onHeroes(); -3 -> onBag(); -1 -> onLord(); else -> onSelect(item.index) } }) {
                        Box(Modifier.align(Alignment.TopCenter).offset(y = h * SHIELD_Y - iconSize / 2)) {
                            if (selected) Box(Modifier.size(iconSize).clip(CircleShape)
                                .background(Brush.radialGradient(listOf(CrownGold.copy(alpha = 0.55f), Color(0x00000000)))))
                            val navArt = namedArt(item.tag)
                            if (navArt != 0) Image(painterResource(navArt), item.label, modifier = Modifier.size(iconSize))
                            else Box(Modifier.size(iconSize), contentAlignment = Alignment.Center) { Text(item.icon, fontSize = 22.sp) }
                            val badge = if (item.index == 4) mailBadge else 0
                            if (badge > 0) {
                                Box(
                                    Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-4).dp).size(18.dp).clip(CircleShape)
                                        .background(Color(0xFFD7263D)).border(1.dp, Color.White, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) { Text(if (badge > 99) "99" else "$badge", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                        Label(item.label, selected, Modifier.align(Alignment.TopCenter).offset(y = h * LABEL_Y))
                    }
                }
            }
        }
    }
}

/**
 * A painted shield tab. Tapping it presses it in and flashes a gold glow around its edge (the look of the
 * reference clip); the selected tab keeps a faint glow.
 */
@Composable
private fun ShieldButton(
    art: Int, label: String, width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp,
    selected: Boolean, badge: Int, modifier: Modifier = Modifier, openArt: Int = 0, onClick: () -> Unit
) {
    val opened = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    val rest = if (selected) 0.35f else 0f
    val glow = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(rest) }
    val press = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(1f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.runtime.LaunchedEffect(selected) { glow.animateTo(rest, androidx.compose.animation.core.tween(300)) }
    Box(
        modifier.size(width, height)
            .graphicsLayer { scaleX = press.value; scaleY = press.value }
            .clickable(
                interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null
            ) {
                scope.launch {
                    press.animateTo(0.92f, androidx.compose.animation.core.tween(90))
                    press.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f))
                }
                if (openArt != 0) scope.launch {   // e.g. the bag's flap swings open, then shuts
                    opened.animateTo(1f, androidx.compose.animation.core.tween(180))
                    kotlinx.coroutines.delay(550)
                    opened.animateTo(0f, androidx.compose.animation.core.tween(260))
                }
                scope.launch {
                    glow.animateTo(1f, androidx.compose.animation.core.tween(120))
                    glow.animateTo(rest, androidx.compose.animation.core.tween(650))
                }
                onClick()
            }
    ) {
        if (glow.value > 0.01f) Image(
            painterResource(art), null,
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color(0xFFFFC94A)),
            modifier = Modifier.matchParentSize()
                .graphicsLayer { scaleX = 1.08f; scaleY = 1.05f; alpha = glow.value }
                .blur(7.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded)
        )
        Image(painterResource(art), label, modifier = Modifier.matchParentSize())
        if (openArt != 0 && opened.value > 0.01f)
            Image(painterResource(openArt), null, modifier = Modifier.matchParentSize().graphicsLayer { alpha = opened.value })
        if (badge > 0) {
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = (-2).dp, y = 10.dp).size(19.dp).clip(CircleShape)
                    .background(Color(0xFFD7263D)).border(1.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) { Text(if (badge > 99) "99" else "$badge", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

private const val SHIELD_ART_RATIO = 975f / 1340f   // navshield_*.webp width / height

// The painted plate (hud_bottom_plate.webp, 1200 x 339): where the shields sit, as fractions of its size.
private const val PLATE_RATIO = 1719f / 486f
private val SHIELD_X = floatArrayOf(0.140f, 0.320f, 0.500f, 0.679f, 0.860f)
private const val SHIELD_Y = 0.44f    // middle of a shield's dark face
private const val LABEL_Y = 0.865f    // the stone ledge under the shields

/** The newest alliance chat line for the ticker: (name, message), or null when there's nothing to show. */
fun latestChatLine(messages: List<com.example.data.AllianceMessage>): Pair<String, String>? =
    messages.filter { it.messageType == "CHAT" && it.body.isNotBlank() }
        .maxByOrNull { it.createdAt?.toDate()?.time ?: 0L }
        ?.let { it.senderName to it.body.replace('\n', ' ') }
