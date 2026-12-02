package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AllianceHelpActions
import com.example.data.HelpRequest
import com.example.data.formatCountdown

private val HBg = Color(0xFF121318)
private val HCard = Color(0xFF1C1E25)
private val HGold = Color(0xFFC69C53)
private val HText = Color(0xFFEDE6D6)
private val HDim = Color(0xFF8E8A80)

/** Full-page "Alliance Help": allies' open timers, plus one Help All button at the bottom. */
@Composable
fun AllianceHelpScreen(help: AllianceHelpActions, nowEpochMs: Long, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { help.onLoad() }
    val open = help.canHelp
    val mine = help.requests.filter { it.playerId == help.myId }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(HBg).statusBarsPadding().navigationBarsPadding().testTag("alliance_help_page")) {
            ReportTitleBar("Alliance Help", onBack = onDismiss)
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (open.isEmpty()) item {
                    Box(Modifier.fillMaxWidth().padding(top = 80.dp), contentAlignment = Alignment.Center) {
                        Text("No allies need help right now.", color = HDim, fontSize = 15.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("help_empty"))
                    }
                }
                items(open, key = { it.id }) { r -> HelpRow(r, nowEpochMs) }
                if (mine.isNotEmpty()) {
                    item { Text("YOUR REQUESTS", color = HGold, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp)) }
                    items(mine, key = { "mine_" + it.id }) { r -> HelpRow(r, nowEpochMs, own = true) }
                }
            }
            val enabled = open.isNotEmpty()
            Box(
                Modifier.fillMaxWidth().padding(16.dp).height(52.dp).clip(RoundedCornerShape(8.dp))
                    .background(if (enabled) Brush.verticalGradient(listOf(Color(0xFF4FC07A), Color(0xFF2E8A52)))
                        else Brush.verticalGradient(listOf(Color(0xFF4A4A4A), Color(0xFF333333))))
                    .border(BorderStroke(1.dp, if (enabled) Color(0xFF9BE3B4) else Color(0xFF5A5A5A)), RoundedCornerShape(8.dp))
                    .clickable(enabled = enabled) { help.onHelpAll() }
                    .testTag("help_all_page"),
                contentAlignment = Alignment.Center
            ) {
                Text(if (enabled) "Help All (${open.size})" else "Help All", color = if (enabled) Color.White else HDim,
                    fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun HelpRow(r: HelpRequest, nowEpochMs: Long, own: Boolean = false) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(HCard)
        .border(BorderStroke(1.dp, Color(0xFF2C2F38)), RoundedCornerShape(8.dp)).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (own) "You" else r.playerName, color = HText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(r.label().replaceFirstChar { it.uppercase() }, color = HDim, fontSize = 13.sp)
            }
            val left = r.endsAtMs - nowEpochMs
            if (r.endsAtMs > 0 && left > 0) Text(formatCountdown(left), color = HGold, fontSize = 13.sp)
        }
        Spacer(Modifier.height(8.dp))
        val frac = if (r.maxHelps > 0) (r.helps.toFloat() / r.maxHelps).coerceIn(0f, 1f) else 0f
        LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = Color(0xFF4FC07A), trackColor = Color(0xFF2C2F38))
        Text("${r.helps}/${r.maxHelps} helps", color = HDim, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
    }
}
