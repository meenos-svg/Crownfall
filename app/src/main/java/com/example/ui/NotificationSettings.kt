package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.notify.AlertKind
import com.example.notify.AlertScheduler
import com.example.notify.NotificationPrefs
import com.example.notify.Notifier
import com.example.ui.theme.BurnishedCharcoal
import com.example.ui.theme.CrownGold
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.WarCrimson
import com.example.ui.theme.WeatheredAsh

/** Notification switches, shown on your own Lord profile. */
@Composable
fun NotificationSettings(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var master by remember { mutableStateOf(NotificationPrefs.isMasterOn(ctx)) }
    var permitted by remember { mutableStateOf(Notifier.hasPermission(ctx)) }
    val kinds = remember { mutableStateMapOf<AlertKind, Boolean>().apply { AlertKind.entries.forEach { put(it, NotificationPrefs.isKindOn(ctx, it)) } } }

    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permitted = granted
    }

    fun setMaster(on: Boolean) {
        master = on
        NotificationPrefs.setMaster(ctx, on)
        if (on) {
            AlertScheduler.startWatching(ctx)
            if (!Notifier.hasPermission(ctx) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            AlertScheduler.stopWatching(ctx)
        }
    }

    ObsidianCard(modifier = modifier.fillMaxWidth(), highlightBorder = CrownGold.copy(alpha = 0.5f)) {
        SettingRow("Notifications", "Alerts while Crownfall is closed", master, ::setMaster, bold = true)
        if (master && !permitted) {
            Text(
                "Notifications are blocked for Crownfall on this phone. Tap to allow them.",
                style = MaterialTheme.typography.bodySmall,
                color = EmberCrimson,
                modifier = Modifier.fillMaxWidth()
            )
            GildedButton(
                text = "Allow notifications",
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (master) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AlertKind.entries.forEach { kind ->
                    SettingRow(kind.label, kind.description, kinds[kind] == true, { on ->
                        kinds[kind] = on
                        NotificationPrefs.setKind(ctx, kind, on)
                    })
                }
            }
            Text(
                "Training, upgrades and march results arrive right on time. Attacks, rallies and dragons are checked about every 15 minutes.",
                style = MaterialTheme.typography.bodySmall,
                color = WeatheredAsh
            )
        }
    }
}

@Composable
private fun SettingRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit, bold: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                color = ParchmentIvory)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = WeatheredAsh)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = CrownGold,
                checkedTrackColor = WarCrimson,
                uncheckedTrackColor = BurnishedCharcoal
            )
        )
    }
}
