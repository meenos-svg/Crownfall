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
import androidx.compose.ui.draw.clip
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
            Modifier.fillMaxWidth().padding(start = 96.dp, end = 8.dp, bottom = 4.dp)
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
        Box(Modifier.fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, CrownGold.copy(alpha = 0.6f), Color.Transparent))))
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            // ---- map tile: citadel <-> realm
            val toRealm = selectedTab == 0
            TutorialSpot(active = toRealm && com.example.data.Tutorial.focus.value == com.example.data.TutorialStep.REALM,
                modifier = Modifier.offset(y = (-6).dp)) {
            Box(
                Modifier.size(width = 84.dp, height = 62.dp).clip(RoundedCornerShape(10.dp))
                    .border(BorderStroke(2.dp, Brush.linearGradient(listOf(GildedHighlight, CrownGold, Color(0xFF7A5A20)))), RoundedCornerShape(10.dp))
                    .clickable { onSelect(if (toRealm) 1 else 0) }
                    .testTag(if (toRealm) "nav_realm" else "nav_citadel")
            ) {
                Image(painterResource(if (toRealm) R.drawable.thumb_realm else R.drawable.thumb_citadel), null,
                    contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                Text(
                    if (toRealm) "Realm" else "Citadel",
                    color = GildedHighlight, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xAA000000)).padding(vertical = 1.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
            }
            BarItems.forEach { item ->
                val selected = item.index == selectedTab
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .clickable { when (item.index) { -2 -> onHeroes(); -3 -> onBag(); -1 -> onLord(); else -> onSelect(item.index) } }
                        .padding(vertical = 2.dp)
                        .testTag(item.tag),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape)
                                .background(
                                    if (selected) Brush.radialGradient(listOf(CrownGold.copy(alpha = 0.55f), Color(0x00000000)))
                                    else Brush.radialGradient(listOf(Color(0x332A211A), Color(0x00000000)))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            val navArt = namedArt(item.tag)
                            if (navArt != 0) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(navArt), item.label, modifier = Modifier.size(34.dp))
                            else Text(item.icon, fontSize = 24.sp)
                        }
                        val badge = if (item.index == 4) mailBadge else 0
                        if (badge > 0) {
                            Box(
                                Modifier.align(Alignment.TopEnd).size(19.dp).clip(CircleShape).background(Color(0xFFD7263D))
                                    .border(1.dp, Color.White, CircleShape),
                                contentAlignment = Alignment.Center
                            ) { Text(if (badge > 99) "99" else "$badge", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                    Text(item.label, color = if (selected) CrownGold else ParchmentIvory.copy(alpha = 0.85f), fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                }
            }
        }
    }
}

/** The newest alliance chat line for the ticker: (name, message), or null when there's nothing to show. */
fun latestChatLine(messages: List<com.example.data.AllianceMessage>): Pair<String, String>? =
    messages.filter { it.messageType == "CHAT" && it.body.isNotBlank() }
        .maxByOrNull { it.createdAt?.toDate()?.time ?: 0L }
        ?.let { it.senderName to it.body.replace('\n', ' ') }
