package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.border
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PlayerEmpire
import com.example.data.Tutorial
import com.example.data.TutorialStep
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ParchmentIvory

/** Small guide card shown over the Citadel / Realm until the first-time tutorial is done. */
@Composable
fun TutorialCard(
    empire: PlayerEmpire,
    nowEpochMs: Long,
    onRealmTab: Boolean,
    onFinish: (skip: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    if (onRealmTab) LaunchedEffect(Unit) { Tutorial.mark(ctx, TutorialStep.REALM) }
    val version = Tutorial.version.intValue
    val step = remember(empire, nowEpochMs / 2000, version) { Tutorial.current(ctx, empire) }
    // let the glowing targets around the app know which step is on
    SideEffect { Tutorial.focus.value = step }
    DisposableEffect(Unit) { onDispose { Tutorial.focus.value = null } }
    if (onRealmTab && step != TutorialStep.DONE) return     // the rest of the tour happens in the Citadel

    Surface(
        color = Color(0xF21A120B), border = BorderStroke(2.dp, CrownGold), shape = RoundedCornerShape(14.dp),
        modifier = modifier.widthIn(max = 460.dp).fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("GETTING STARTED", color = CrownGold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TutorialStep.entries.forEach { s ->
                    Box(Modifier.padding(start = 3.dp).size(7.dp).clip(CircleShape)
                        .background(if (s.ordinal <= step.ordinal) CrownGold else Color(0xFF4A3E30)))
                }
            }
            Text(step.title, color = Color(0xFFF1DFAE), fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(step.text, color = ParchmentIvory, fontSize = 15.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (step != TutorialStep.DONE) {
                    TextButton(onClick = { onFinish(true) }) { Text("Skip tour", color = Color(0xFFBDB3A0), fontSize = 12.sp) }
                }
                Spacer(Modifier.weight(1f))
                when (step) {
                    TutorialStep.WELCOME -> Button(
                        onClick = { Tutorial.mark(ctx, TutorialStep.WELCOME) },
                        colors = ButtonDefaults.buttonColors(containerColor = CrownGold, contentColor = Color(0xFF2A1A08))
                    ) { Text("Let's begin", fontWeight = FontWeight.Bold) }
                    TutorialStep.DONE -> Button(
                        onClick = { onFinish(false) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5BD17A), contentColor = Color(0xFF0B2A12))
                    ) { Text("Claim reward", fontWeight = FontWeight.Bold) }
                    else -> Text("Step ${step.ordinal} of ${TutorialStep.entries.size - 2}", color = Color(0xFFBDB3A0), fontSize = 12.sp,
                        modifier = Modifier.width(110.dp))
                }
            }
        }
    }
}

/** Which side the tutorial finger points from. */
enum class FingerFrom { ABOVE, LEFT }

/**
 * Wraps a button the tutorial wants tapped: while [active], a gold ring pulses round it and a finger bobs beside it.
 * Nothing changes when inactive.
 */
@Composable
fun TutorialSpot(active: Boolean, modifier: Modifier = Modifier, from: FingerFrom = FingerFrom.ABOVE, content: @Composable () -> Unit) {
    Box(modifier) {
        content()
        if (active) {
            val t = rememberInfiniteTransition(label = "tut")
            val pulse by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "pulse")
            val bob by t.animateFloat(0f, 10f, infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "bob")
            Box(
                Modifier.matchParentSize()
                    .border(BorderStroke(3.dp, Color(0xFFFFD76A).copy(alpha = pulse)), RoundedCornerShape(12.dp))
            )
            when (from) {
                FingerFrom.ABOVE -> Text("👇", fontSize = 34.sp,
                    modifier = Modifier.align(Alignment.TopCenter).offset(y = (-44).dp + bob.dp).zIndex(10f))
                FingerFrom.LEFT -> Text("👉", fontSize = 34.sp,
                    modifier = Modifier.align(Alignment.CenterStart).offset(x = (-46).dp + bob.dp).zIndex(10f))
            }
        }
    }
}
