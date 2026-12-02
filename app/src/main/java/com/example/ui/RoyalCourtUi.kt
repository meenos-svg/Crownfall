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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.LinearProgressIndicator
import com.example.data.RoyalCourt
import com.example.data.ServerDecree
import com.example.data.ThroneWar
import com.example.data.formatCountdown
import com.example.data.formatCompact
import com.example.data.toEpochMs
import com.example.data.RoyalTitle
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ParchmentIvory

private val RGold = Color(0xFFF1DFAE)
private val RDim = Color(0xFFBDB3A0)
private val RPanel = Color(0xFF221810)
private val RGood = Color(0xFF6CC27A)
private val RBad = Color(0xFFE0604F)

/** Sovereign Throne War (part 60): the war clock, the High Sovereign, the seven titles and the weekly Server Decree. */
@Composable
fun RoyalCourtScreen(
    court: RoyalCourt?,
    onRefresh: () -> Unit,
    onGrant: (RoyalTitle, String) -> Unit,
    onRevoke: (RoyalTitle) -> Unit,
    onDecree: (ServerDecree) -> Unit = {},
    onDismiss: () -> Unit
) {
    LaunchedEffect(Unit) { onRefresh() }
    var granting by remember { mutableStateOf<RoyalTitle?>(null) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A120B), Color(0xFF070504))))) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(Color(0xFF4A3520), Color(0x004A3520))))
                        .padding(start = 18.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ROYAL COURT", color = RGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 24.sp,
                        modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Close", tint = CrownGold, modifier = Modifier.size(30.dp)) }
                }
                if (court == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = CrownGold) }
                    return@Column
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(color = RPanel, border = BorderStroke(2.dp, CrownGold), shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.padding(14.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("👑", fontSize = 40.sp)
                            val k = court.king
                            Text(if (k == null) "The throne stands empty" else "High Sovereign ${k.name}" + (k.tag?.let { " [$it]" } ?: ""),
                                color = RGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                            Text(
                                if (k == null) "Hold the Sovereign Citadel for 3 hours in a Throne War: your alliance leader is crowned."
                                else "Crowned for 14 days" + (court.reignUntil.toEpochMs().takeIf { it > 0 }
                                    ?.let { " · ${formatCountdown(it - System.currentTimeMillis())} left" } ?: ""),
                                color = RDim, fontSize = 12.sp
                            )
                            RoyalTitle.fromRaw(court.myTitle)?.let {
                                Text("You are the realm's ${it.title}: ${it.effect}", color = if (it.debuff) RBad else RGood,
                                    fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                    ThroneWarPanel(court)
                    court.ranking?.let { WarBoardPanel(it) }
                    DecreePanel(court, onDecree)
                    Text("TITLES", color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    RoyalTitle.entries.filter { it.grantable }.forEach { t ->
                        val holder = court.holder(t)
                        Surface(color = RPanel, border = BorderStroke(1.dp, (if (t.debuff) RBad else RGood).copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(10.dp)) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                val tArt = royalArt(t.name)
                                if (tArt != 0) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(tArt), t.title,
                                    modifier = Modifier.width(40.dp).height(40.dp))
                                else Text(t.icon, fontSize = 24.sp, modifier = Modifier.width(36.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(t.title, color = ParchmentIvory, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text(t.effect, color = if (t.debuff) RBad else RGood, fontSize = 12.sp)
                                    Text(if (t.debuff) "Rivals only" else if (t.allyOnly) "Your alliance only" else "Any lord", color = RDim, fontSize = 10.sp)
                                    Text(holder?.name ?: "Vacant", color = if (holder == null) RDim else RGold, fontSize = 13.sp)
                                }
                                if (court.isKing) {
                                    Column(horizontalAlignment = Alignment.End) {
                                        OutlinedButton(onClick = { granting = t }) { Text(if (holder == null) "Grant" else "Change") }
                                        if (holder != null) TextButton(onClick = { onRevoke(t) }) { Text("Revoke", color = RDim) }
                                    }
                                }
                            }
                        }
                    }
                    Text("Titles fall when a new Sovereign is crowned. A lord holds one title at a time; a title can move again after 1 hour.", color = RDim, fontSize = 11.sp)
                }
            }
        }
    }
    granting?.let { t ->
        var name by remember(t) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { granting = null },
            title = { Text("Grant ${t.title}") },
            text = {
                Column {
                    Text("${t.effect}. Type the name of a lord in your realm.", fontSize = 13.sp)
                    Spacer(Modifier.size(8.dp))
                    OutlinedTextField(value = name, onValueChange = { name = it.take(24) }, singleLine = true, label = { Text("Lord's name") })
                }
            },
            confirmButton = { TextButton(onClick = { onGrant(t, name); granting = null }, enabled = name.isNotBlank()) { Text("Grant") } },
            dismissButton = { TextButton(onClick = { granting = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun WarBoardPanel(b: com.example.data.WarBoard) {   // part 77
    Surface(color = RPanel, border = BorderStroke(1.dp, CrownGold.copy(alpha = 0.5f)), shape = RoundedCornerShape(10.dp)) {
        Column(Modifier.padding(12.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (b.done) "🏆 LAST WAR'S RANKING" else "🏆 WAR RANKING", color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            if (b.alliances.isEmpty()) Text("No war points yet.", color = RDim, fontSize = 12.sp)
            b.alliances.take(5).forEach { a ->
                Text("#${a.rank} [${a.tag ?: "?"}]  ${formatCompact(a.points)} pts", color = if (a.rank <= 3) RGold else ParchmentIvory, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("${formatCompact(a.kills)} from kills · held ${formatCountdown(a.held * 1000)} · chest: ${com.example.data.WarBoard.chest(a.rank)}",
                    color = RDim, fontSize = 11.sp)
            }
            if (b.lords.isNotEmpty()) {
                Text("Top lords", color = CrownGold, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                b.lords.forEachIndexed { i, l ->
                    Text("${i + 1}. ${l.name}${l.tag?.let { " [$it]" } ?: ""}  ${formatCompact(l.points)} · +${com.example.data.WarBoard.lordPrize(i + 1)} Gems",
                        color = ParchmentIvory, fontSize = 12.sp)
                }
            }
            Text("War points: 5 for every troop knocked out at the Citadel or a Turret during the war, plus 100 a minute your alliance holds the Citadel. " +
                 "When the war closes the top 3 alliances' members get war chests; every other alliance that scored gets 200 Gems.", color = RDim, fontSize = 11.sp)
        }
    }
}

@Composable
private fun ThroneWarPanel(court: RoyalCourt) {
    val w = court.war
    Surface(color = RPanel, border = BorderStroke(1.dp, if (w != null) RBad else CrownGold.copy(alpha = 0.5f)), shape = RoundedCornerShape(10.dp)) {
        Column(Modifier.padding(12.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (w != null) "⚔ THRONE WAR UNDER WAY" else "⚔ THRONE WAR", color = if (w != null) RBad else CrownGold,
                fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            if (w == null) {
                val at = court.nextWar.toEpochMs()
                Text(if (at > 0) "Next war opens in ${formatCountdown(at - System.currentTimeMillis())} (Saturday 18:00 UTC, every 2 weeks)."
                     else "The first war opens 20 days after the realm opens.", color = RDim, fontSize = 12.sp)
            } else {
                Text("Holder: ${w.holder?.let { "[$it]" } ?: "nobody"} · window closes in ${formatCountdown(w.endsAt.toEpochMs() - System.currentTimeMillis())}",
                    color = RGold, fontSize = 13.sp)
                w.heldSeconds().entries.sortedByDescending { it.value }.take(4).forEach { (tag, sec) ->
                    Text("[$tag] ${formatCountdown(sec * 1000)} / 3:00:00", color = ParchmentIvory, fontSize = 12.sp)
                    LinearProgressIndicator(progress = { ThroneWar.progress(sec) }, modifier = Modifier.fillMaxWidth(), color = CrownGold)
                }
            }
            Text("Black Soil (40 × 40 round the Citadel): no Peace Shields, marches at half speed. Rival-held Turrets strike the " +
                 "Citadel garrison for 3% every minute. The garrison holds 1,000,000 troops, led by its first lord's stats.",
                color = RDim, fontSize = 11.sp)
        }
    }
}

@Composable
private fun DecreePanel(court: RoyalCourt, onDecree: (ServerDecree) -> Unit) {
    val active = court.activeDecree
    if (active == null && !court.isKing) return
    Surface(color = RPanel, border = BorderStroke(1.dp, CrownGold.copy(alpha = 0.5f)), shape = RoundedCornerShape(10.dp)) {
        Column(Modifier.padding(12.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("📯 SERVER DECREE", color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            if (active != null) {
                Text("${active.icon} ${active.title}: ${active.effect} · ${formatCountdown(court.decree?.until.toEpochMs() - System.currentTimeMillis())} left",
                    color = RGood, fontSize = 13.sp)
            }
            if (court.isKing) {
                if (court.canDecree) {
                    Text("Once a week, for 24 hours, the whole server:", color = RDim, fontSize = 12.sp)
                    ServerDecree.entries.forEach { d ->
                        OutlinedButton(onClick = { onDecree(d) }, modifier = Modifier.fillMaxWidth()) {
                            val dArt = royalArt(d.name)
                            if (dArt != 0) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(dArt), null, modifier = Modifier.width(28.dp).height(28.dp))
                            Text((if (dArt != 0) "  " else "${d.icon} ") + "${d.title} · ${d.effect}", fontSize = 12.sp)
                        }
                    }
                } else Text("Your next decree is ready a week after the last one.", color = RDim, fontSize = 12.sp)
            }
        }
    }
}
