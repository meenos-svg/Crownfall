package com.example.ui

import android.annotation.SuppressLint
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val PaperInk = Color(0xFF3A2E24)
val PaperDim = Color(0xFF7A6E62)
val PaperBlue = Color(0xFF3A86C8)
val PaperRed = Color(0xFFB0383A)
private val PaperBg = Brush.verticalGradient(listOf(Color(0xFFEDE8DE), Color(0xFFDCD5C6)))
private val TanBar = Brush.horizontalGradient(listOf(Color(0xFFC4AE84), Color(0xFFB59C6E), Color(0xFFC4AE84)))

/** Dark title bar with a back arrow, like the reference's report screens. */
@Composable
fun ReportTitleBar(title: String, onBack: (() -> Unit)?, right: @Composable () -> Unit = {}) {
    Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF2A2724), Color(0xFF1A1816)))).padding(vertical = 2.dp)) {
        if (onBack != null) IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart).testTag("report_back")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color(0xFFD9C9A8))
        }
        Text(title, color = Color(0xFFF2EEE6), fontSize = 22.sp, modifier = Modifier.align(Alignment.Center))
        Box(Modifier.align(Alignment.CenterEnd)) { right() }
    }
}

/** The torn-paper page everything sits on. */
@Composable
fun ParchmentPage(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 8.dp).clip(RoundedCornerShape(4.dp)).background(PaperBg)
            .border(BorderStroke(2.dp, Color(0xFF2A2420)), RoundedCornerShape(4.dp)),
        content = content
    )
}

/** Tan section bar: "Target", "Resources Available for Plunder", "Traps 0". */
@Composable
fun TanHeader(title: String, value: String? = null, center: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(top = 10.dp).background(TanBar).padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (center) Spacer(Modifier.weight(1f))
        Text(title, color = Color.White, fontSize = 17.sp, modifier = if (center) Modifier else Modifier.weight(1f))
        if (center) Spacer(Modifier.weight(1f))
        if (value != null) Text(value, color = Color.White, fontSize = 17.sp)
    }
}

/** Pale panel under a tan bar. */
@Composable
fun PaperPanel(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp).background(Color(0xFFF2EFE9)).border(BorderStroke(1.dp, Color(0xFFD2CCC0)))
        .padding(horizontal = 12.dp, vertical = 8.dp), content = content)
}

/** One row in a panel: icon, label, value (shaded on alternate rows). */
@Composable
fun PaperRow(icon: String, label: String, value: String, shaded: Boolean = false, valueColor: Color = PaperRed) {
    Row(Modifier.fillMaxWidth().background(if (shaded) Color(0xFFE8DCC4) else Color.Transparent).padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(icon, fontSize = 22.sp, modifier = Modifier.width(40.dp))
        Text(label, color = PaperInk, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Text(value, color = valueColor, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}

/** A painted banner across a report (res/drawable/<name>.webp when painted, else a stand-in). */
@SuppressLint("DiscouragedApi")
@Composable
fun ReportBanner(name: String, fallback: Int) {
    val ctx = LocalContext.current
    val id = remember(name) { ctx.resources.getIdentifier(name, "drawable", ctx.packageName).takeIf { it != 0 } ?: fallback }
    Image(painterResource(id), null, contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp).height(150.dp).clip(RoundedCornerShape(6.dp)))
}

/** Share / delete / star icons on a report card. */
@Composable
fun ReportActions(starred: Boolean, onDelete: () -> Unit, onStar: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("🗑", fontSize = 24.sp, modifier = Modifier.clickable(onClick = onDelete).padding(6.dp).testTag("report_delete"))
        Text(if (starred) "★" else "☆", color = if (starred) Color(0xFFD9A62A) else PaperInk, fontSize = 28.sp,
            modifier = Modifier.clickable(onClick = onStar).padding(6.dp).testTag("report_star"))
    }
}

/** Square coloured icon tile for the mail folder list. */
@Composable
fun FolderTile(icon: String, tint: Long) {
    Box(Modifier.size(58.dp).clip(RoundedCornerShape(3.dp))
        .background(Brush.verticalGradient(listOf(Color(tint), Color(tint).copy(alpha = 0.75f))))
        .border(BorderStroke(1.dp, Color(0x55000000)), RoundedCornerShape(3.dp)),
        contentAlignment = Alignment.Center) { Text(icon, fontSize = 30.sp) }
}

