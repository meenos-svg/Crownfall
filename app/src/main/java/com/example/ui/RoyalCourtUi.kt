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
import com.example.data.RoyalCourt
import com.example.data.RoyalTitle
import com.example.ui.theme.CrownGold
import com.example.ui.theme.ParchmentIvory

private val RGold = Color(0xFFF1DFAE)
private val RDim = Color(0xFFBDB3A0)
private val RPanel = Color(0xFF221810)
private val RGood = Color(0xFF6CC27A)
private val RBad = Color(0xFFE0604F)

/** Throne War (from Iron Crown): the realm's King and the six royal titles. */
@Composable
fun RoyalCourtScreen(
    court: RoyalCourt?,
    onRefresh: () -> Unit,
    onGrant: (RoyalTitle, String) -> Unit,
    onRevoke: (RoyalTitle) -> Unit,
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
                            Text(if (k == null) "The throne stands empty" else "King ${k.name}" + (k.tag?.let { " [$it]" } ?: ""),
                                color = RGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                            Text(
                                if (k == null) "Take the Ancient Throne with your alliance: its leader becomes King."
                                else "The leader of the alliance holding the Ancient Throne rules the realm.",
                                color = RDim, fontSize = 12.sp
                            )
                            RoyalTitle.fromRaw(court.myTitle)?.let {
                                Text("You are the realm's ${it.title}: ${it.effect}", color = if (it.debuff) RBad else RGood,
                                    fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                    Text("TITLES", color = CrownGold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    RoyalTitle.entries.forEach { t ->
                        val holder = court.holder(t)
                        Surface(color = RPanel, border = BorderStroke(1.dp, (if (t.debuff) RBad else RGood).copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(10.dp)) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(t.icon, fontSize = 24.sp, modifier = Modifier.width(36.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(t.title, color = ParchmentIvory, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text(t.effect, color = if (t.debuff) RBad else RGood, fontSize = 12.sp)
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
                    Text("Titles fall when the Throne changes hands. A lord can hold one title at a time.", color = RDim, fontSize = 11.sp)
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
