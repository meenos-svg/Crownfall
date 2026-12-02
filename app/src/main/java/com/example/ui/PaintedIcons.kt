package com.example.ui

import android.annotation.SuppressLint
import androidx.compose.foundation.Image
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forest
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.example.R
import com.example.data.TrapType

/** Painted resource icons (part 90) wherever the four resource vector icons were used; any other icon draws as before. */
@Composable
fun ResourceIcon(icon: ImageVector, tint: Color, contentDescription: String?, modifier: Modifier = Modifier) {
    val res = when (icon) {
        Icons.Filled.Grass -> R.drawable.ic_res_food
        Icons.Filled.Forest -> R.drawable.ic_res_wood
        Icons.Filled.Landscape -> R.drawable.ic_res_stone
        Icons.Filled.MonetizationOn -> R.drawable.ic_res_gold
        else -> 0
    }
    if (res != 0) Image(painterResource(res), contentDescription, modifier = modifier)
    else Icon(icon, contentDescription, tint = tint, modifier = modifier)
}

/** Painted trap art: res/drawable/trap_<name>.webp (trap_spike_stakes…). 0 when not painted yet. */
@SuppressLint("DiscouragedApi")
@Composable
fun trapArt(t: TrapType): Int {
    val ctx = LocalContext.current
    return remember(t) { ctx.resources.getIdentifier("trap_${t.name.lowercase()}", "drawable", ctx.packageName) }
}
