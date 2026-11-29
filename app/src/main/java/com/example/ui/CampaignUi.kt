package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.Campaign
import com.example.data.PlayerEmpire
import com.example.data.formatCompact
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ParchmentIvory

private val CGold = Color(0xFFF1DFAE)
private val CDim = Color(0xFFBDB3A0)
private val CPanel = Color(0xFF221810)
private val CRed = Color(0xFFE0604F)
private val CGreen = Color(0xFF6CC27A)

/** The Campaign (from Iron Crown): 30 single-player stages fought with your whole home army. */
@Composable
fun CampaignScreen(empire: PlayerEmpire, onAttack: () -> Unit, onDismiss: () -> Unit) {
    val cleared = empire.campaignStage.toInt()
    val next = cleared + 1
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A120B), Color(0xFF070504))))) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(Color(0xFF4A3520), Color(0x004A3520))))
                        .padding(start = 18.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("CAMPAIGN", color = CGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                        Text("$cleared / ${Campaign.STAGES} stages conquered", color = CDim, fontSize = 12.sp)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Close", tint = CrownGold, modifier = Modifier.size(30.dp)) }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (next <= Campaign.STAGES) NextStageCard(empire, next, onAttack)
                    else Text("You have conquered the whole Campaign. All hail the new Obsidian King!",
                        color = CGold, fontFamily = FontFamily.Serif, fontSize = 18.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(20.dp))
                    var lastChapter = ""
                    (1..Campaign.STAGES).forEach { s ->
                        val ch = Campaign.chapter(s)
                        if (ch != lastChapter) {
                            lastChapter = ch
                            Text(ch.uppercase(), color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                                fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                        }
                        StageRow(s, done = s <= cleared, current = s == next)
                    }
                }
            }
        }
    }
}

@Composable
private fun NextStageCard(empire: PlayerEmpire, stage: Int, onAttack: () -> Unit) {
    val enemy = Campaign.enemyPower(stage)
    val mine = Campaign.yourPower(empire)
    val (host, beats) = Campaign.enemyHost(stage)
    val ratio = mine.toDouble() / enemy
    val (odds, oddsColor) = when {
        ratio >= 1.3 -> "Strongly favoured" to CGreen
        ratio >= 1.0 -> "Favoured" to CGreen
        ratio >= 0.8 -> "Risky, army mix will decide it" to CGold
        else -> "Outmatched" to CRed
    }
    Surface(color = CPanel, border = BorderStroke(2.dp, if (Campaign.isBoss(stage)) CRed else CrownGold), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(14.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text((if (Campaign.isBoss(stage)) "👑 BOSS • " else "") + "Stage $stage", color = CDim, fontSize = 12.sp)
            Text(Campaign.name(stage), color = CGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            Text("Enemy: $host. Best answered with $beats.", color = ParchmentIvory, fontSize = 13.sp)
            Row {
                Column(Modifier.weight(1f)) {
                    Text("Your army", color = CDim, fontSize = 11.sp)
                    Text(formatCompact(mine), color = ParchmentIvory, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text("Enemy", color = CDim, fontSize = 11.sp)
                    Text(formatCompact(enemy), color = CRed, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
            }
            Text(odds, color = oddsColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text("Reward: " + Campaign.reward(stage).describe(), color = CGold, fontSize = 12.sp)
            Text("Your whole home army fights. You'll lose some troops either way; about half of them return wounded.",
                color = CDim, fontSize = 11.sp)
            Spacer(Modifier.height(2.dp))
            Button(
                onClick = onAttack, enabled = empire.garrisonPower() > 0, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = CRed, contentColor = Color.White)
            ) { Text("⚔  Attack ${Campaign.name(stage)}", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun StageRow(stage: Int, done: Boolean, current: Boolean) {
    Row(
        Modifier.fillMaxWidth().background(if (current) Color(0x33F1DFAE) else Color.Transparent, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(if (done) "✅" else if (Campaign.isBoss(stage)) "👑" else "⚔", modifier = Modifier.width(30.dp))
        Text("$stage. ${Campaign.name(stage)}", color = if (done) CDim else ParchmentIvory, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(formatCompact(Campaign.enemyPower(stage)), color = CDim, fontSize = 12.sp)
    }
}
