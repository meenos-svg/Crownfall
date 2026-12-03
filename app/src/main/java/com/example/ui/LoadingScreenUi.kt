package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Text
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import kotlinx.coroutines.delay

/** What the loading screen says while each part of the start-up runs, and roughly how far along that is. */
enum class BootStage(val line: String, val upTo: Float) {
    CONNECTING("Opening the gates…", 0.35f),
    LOADING_CITADEL("Raising your Obsidian Citadel…", 0.88f),
    READY("Entering the realm…", 1f)
}

/** Real tips, from how the game actually works. */
val LOADING_TIPS = listOf(
    "Lower-tier troops in front soak the first blows: try \"With meat shields\" when you dispatch.",
    "The Ancient Wyrm wakes every Friday at 20:00 New York time. Rally your alliance!",
    "Alliance Tech donations can crit for ×2, ×5 or even ×10 Honor and Funds.",
    "Ask your alliance for help: every help cuts time off your builds and research.",
    "Peace Shields don't work on the Black Soil around the Sovereign Citadel.",
    "Save a march formation in Troop Details to fill a march in one tap.",
    "Lose a castle battle and your city burns for 30 minutes. An Extinguisher puts it out.",
    "Wounded troops heal in the hospital; when it's full, the Sanctuary saves some of the rest.",
    "Check the Event Center calendar so you never miss a Duel day or a Throne War."
)

/**
 * The start-up screen: the citadel at dusk, the Crownfall crest, a gilded progress bar that eases toward
 * how far start-up has really got, and a rotating tip. [stage] drives the bar; it never goes backwards.
 */
@Composable
fun GameLoadingScreen(
    stage: BootStage, modifier: Modifier = Modifier,
    /** Part 123: a newer build to offer, download and install; null = none. */
    update: com.example.update.UpdateState? = null,
    onDownload: () -> Unit = {}, onInstall: () -> Unit = {}, onLater: () -> Unit = {}
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(stage) {
        // ease toward this stage's mark; the last stretch fills quickly
        progress.animateTo(maxOf(progress.value, stage.upTo), tween(if (stage == BootStage.READY) 450 else 2_600, easing = FastOutSlowInEasing))
    }
    var tip by remember { mutableIntStateOf((LOADING_TIPS.indices).random()) }
    LaunchedEffect(Unit) { while (true) { delay(4_000); tip = (tip + 1) % LOADING_TIPS.size } }
    val t = rememberInfiniteTransition(label = "loading")
    val drift by t.animateFloat(1.04f, 1.10f, infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Reverse), label = "drift")
    val shimmer by t.animateFloat(-0.3f, 1.3f, infiniteRepeatable(tween(1_800, easing = LinearEasing)), label = "shimmer")
    val glow by t.animateFloat(0.55f, 1f, infiniteRepeatable(tween(2_200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow")
    val gold = listOf(Color(0xFFFFF1B8), Color(0xFFE8C25A), Color(0xFFB07A1E), Color(0xFFE8C25A))

    Box(modifier.fillMaxSize().background(Color(0xFF0A0706)).testTag("game_loading")) {
        // the key art (a warlord over the burning citadel, a dragon above), slowly pushing in
        Image(painterResource(R.drawable.loading_art), null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().scale(drift))
        // dusk: dark at the top for the crest, dark at the bottom for the bar
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color(0xC00A0706), 0.2f to Color(0x550A0706), 0.34f to Color(0x100A0706), 0.7f to Color(0x200A0706), 0.84f to Color(0xA00A0706), 1f to Color(0xF50A0706))))

        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(64.dp))
            Text("♛", fontSize = 40.sp, color = Color(0xFFE8C25A).copy(alpha = glow))
            Text("THE", textAlign = TextAlign.Center,
                style = TextStyle(brush = Brush.verticalGradient(gold), fontSize = 18.sp, fontFamily = com.example.ui.theme.CinzelFontFamily,
                    fontWeight = FontWeight.Bold, letterSpacing = 10.sp, shadow = Shadow(Color(0xCC000000), Offset(0f, 4f), 10f)))
            Text("FINAL OATH", textAlign = TextAlign.Center, maxLines = 1,
                style = TextStyle(brush = Brush.verticalGradient(gold), fontSize = 40.sp, fontFamily = com.example.ui.theme.CinzelFontFamily,
                    fontWeight = FontWeight.Black, letterSpacing = 3.sp, shadow = Shadow(Color(0xCC000000), Offset(0f, 6f), 14f)))
            Box(Modifier.padding(top = 6.dp).widthIn(max = 240.dp).fillMaxWidth().height(1.dp)
                .background(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFFE8C25A), Color.Transparent))))
            Text("FORGE AN EMPIRE · TAKE THE CROWN", color = Color(0xFFD8C8A8), fontSize = 12.sp, letterSpacing = 3.sp,
                fontFamily = FontFamily.Serif, modifier = Modifier.padding(top = 8.dp))

            Spacer(Modifier.weight(1f))

            if (update != null) {
                UpdatePanel(update, onDownload, onInstall, onLater)
            } else {
            // the tip, cross-fading
            AnimatedContent(targetState = tip, transitionSpec = { fadeIn(tween(600)) togetherWith fadeOut(tween(600)) }, label = "tip") { i ->
                Text("Tip: " + LOADING_TIPS[i], color = Color(0xFFE6DCC6), fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 18.sp,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp))
            }
            // the gilded bar
            Box(Modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xCC140E0A))
                .border(BorderStroke(1.5.dp, Brush.horizontalGradient(listOf(Color(0xFF6B4A1A), Color(0xFFE8C25A), Color(0xFF6B4A1A)))), RoundedCornerShape(9.dp))
                .padding(3.dp)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(progress.value.coerceIn(0.02f, 1f)).clip(RoundedCornerShape(6.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFFFFD36B), Color(0xFFD9822B), Color(0xFF9A3E12))))) {
                    // a soft highlight sweeping along the fill
                    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
                        (shimmer - 0.15f).coerceIn(0f, 1f) to Color.Transparent, shimmer.coerceIn(0f, 1f) to Color(0x88FFFFFF),
                        (shimmer + 0.15f).coerceIn(0f, 1f) to Color.Transparent)))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stage.line, color = Color(0xFFE8C25A), fontSize = 13.sp, fontFamily = FontFamily.Serif, modifier = Modifier.weight(1f))
                Text("${(progress.value * 100).toInt()}%", color = Color(0xFFE6DCC6), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            }
            Text("v${BuildConfig.VERSION_NAME}", color = Color(0x80E6DCC6), fontSize = 10.sp, modifier = Modifier.align(Alignment.End).padding(bottom = 6.dp))
        }
    }
}

/** Part 123: the update offer, the download bar and the install step, in the loading screen's own look. */
@Composable
private fun UpdatePanel(u: com.example.update.UpdateState, onDownload: () -> Unit, onInstall: () -> Unit, onLater: () -> Unit) {
    val goldText = Color(0xFFE8C25A); val ink = Color(0xFFE6DCC6)
    fun mb(b: Long) = "%.1f MB".format(b / 1_048_576.0)
    Column(Modifier.fillMaxWidth().padding(bottom = 18.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xD9140E0A))
        .border(BorderStroke(1.dp, Color(0xFF8A6A2A)), RoundedCornerShape(12.dp)).padding(16.dp).testTag("update_panel"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(when (u) {
            is com.example.update.UpdateState.Offer -> "A new version is ready"
            is com.example.update.UpdateState.Downloading -> "Downloading update…"
            is com.example.update.UpdateState.Ready -> "Update downloaded"
            is com.example.update.UpdateState.Failed -> "The update didn't download"
        }, color = goldText, fontSize = 18.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
        Text("v${BuildConfig.VERSION_NAME}  →  v${u.info.versionName}" + if (u.info.sizeBytes > 0) "  ·  ${mb(u.info.sizeBytes)}" else "",
            color = ink, fontSize = 13.sp)
        when (u) {
            is com.example.update.UpdateState.Downloading -> {
                Box(Modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xCC140E0A))
                    .border(BorderStroke(1.5.dp, Brush.horizontalGradient(listOf(Color(0xFF6B4A1A), Color(0xFFE8C25A), Color(0xFF6B4A1A)))), RoundedCornerShape(9.dp))
                    .padding(3.dp)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(u.fraction.coerceAtLeast(0.02f)).clip(RoundedCornerShape(6.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFFFFD36B), Color(0xFFD9822B), Color(0xFF9A3E12)))))
                }
                Row(Modifier.fillMaxWidth()) {
                    Text("${mb(u.done)} / ${if (u.total > 0) mb(u.total) else "…"}", color = ink, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text("${(u.fraction * 100).toInt()}%", color = ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            is com.example.update.UpdateState.Ready -> {
                Text("Tap Install, then Update in the box Android shows. Your progress is kept on the server.", color = ink, fontSize = 12.sp, textAlign = TextAlign.Center)
                UpdateButton("Install", Modifier.fillMaxWidth().testTag("update_install"), onInstall)
            }
            is com.example.update.UpdateState.Failed -> {
                Text(u.message, color = Color(0xFFE0786A), fontSize = 12.sp, textAlign = TextAlign.Center)
                UpdateButton("Try again", Modifier.fillMaxWidth().testTag("update_retry"), onDownload)
            }
            is com.example.update.UpdateState.Offer -> {
                Text("New features and fixes. Your progress is kept on the server.", color = ink, fontSize = 12.sp, textAlign = TextAlign.Center)
                UpdateButton("Download update", Modifier.fillMaxWidth().testTag("update_download"), onDownload)
            }
        }
        if (u !is com.example.update.UpdateState.Downloading) Text("Later", color = Color(0xFFB59B74), fontSize = 14.sp,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onLater).padding(horizontal = 16.dp, vertical = 6.dp).testTag("update_later"))
    }
}

@Composable
private fun UpdateButton(text: String, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.height(46.dp).clip(RoundedCornerShape(8.dp))
        .background(Brush.verticalGradient(listOf(Color(0xFFFFD36B), Color(0xFFC9882A))))
        .clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, color = Color(0xFF2A1A08), fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
    }
}
