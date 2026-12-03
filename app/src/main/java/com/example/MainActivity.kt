package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.data.SupabaseProvider
import com.example.notify.Notifier
import com.example.ui.AuthScreen
import com.example.ui.CrownfallMainShell
import com.example.ui.theme.CrownGold
import com.example.ui.theme.CrownfallTheme
import com.example.ui.theme.ObsidianVoid
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.serialization.json.JsonPrimitive

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            CrownfallTheme {
                CrownfallRoot()
                CrashReportDialog()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Notifier.appInForeground = true
    }

    override fun onPause() {
        Notifier.appInForeground = false
        super.onPause()
    }
}

@Composable
private fun CrownfallRoot() {
    val auth = SupabaseProvider.client.auth
    val status by auth.sessionStatus.collectAsState()

    when (val s = status) {
        is SessionStatus.Authenticated -> {
            val user = s.session.user
            val userId = user?.id.orEmpty()
            val meta = user?.userMetadata
            val displayName = (meta?.get("full_name") as? JsonPrimitive)?.content
                ?: (meta?.get("name") as? JsonPrimitive)?.content
            key(userId) {
                CrownfallMainShell(
                    currentUserId = userId,
                    initialDisplayName = displayName,
                    onSignedOut = { /* sessionStatus switches to NotAuthenticated by itself */ }
                )
            }
        }

        is SessionStatus.Initializing -> LoadingScreen()

        else -> AuthScreen(
            onAuthSuccess = { /* sessionStatus switches to Authenticated by itself */ }
        )
    }
}

@Composable
private fun LoadingScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(color = CrownGold)
    }
}

/** After a crash, shows what went wrong so it can be copied and sent to the developer. */
@Composable
private fun CrashReportDialog() {
    val context = LocalContext.current
    var report by remember { mutableStateOf(CrashLog.read(context)) }
    val clipboard = LocalClipboardManager.current
    val text = report ?: return
    val close = { CrashLog.clear(context); report = null }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("The Final Oath crashed last time") },
        text = {
            SelectionContainer {
                Text(
                    text, fontSize = 11.sp, lineHeight = 13.sp,
                    modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { clipboard.setText(AnnotatedString(text)); close() }) { Text("Copy & close") }
        },
        dismissButton = { TextButton(onClick = close) { Text("Close") } }
    )
}
