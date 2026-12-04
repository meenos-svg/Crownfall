package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** A newer build published by CI (version.json on the "latest" GitHub release). */
data class UpdateInfo(val versionCode: Int, val versionName: String, val apkUrl: String, val sizeBytes: Long = 0L)

/** What the loading screen shows while an update is offered, downloading or ready. */
sealed interface UpdateState {
    val info: UpdateInfo
    data class Offer(override val info: UpdateInfo) : UpdateState
    data class Downloading(override val info: UpdateInfo, val done: Long, val total: Long) : UpdateState {
        val fraction get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    }
    data class Ready(override val info: UpdateInfo, val file: File) : UpdateState
    data class Failed(override val info: UpdateInfo, val message: String) : UpdateState
}

/**
 * Updates for builds installed outside the Play Store (part 123): CI publishes the APK and a version.json to the
 * repo's "latest" release; the loading screen checks it, downloads the APK with a progress bar and hands it to
 * Android's installer (the player confirms; Android never lets an app update itself silently).
 * Play Store installs skip all of this: Play's own updates apply there.
 */
object AppUpdater {
    private const val BASE = "https://github.com/meenos-svg/the-final-oath/releases/download/latest/"
    const val VERSION_URL = BASE + "version.json"

    /** Installed from the Play Store (or another store): leave updates to the store. */
    fun storeInstalled(ctx: Context): Boolean = runCatching {
        val pm = ctx.packageManager
        val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) pm.getInstallSourceInfo(ctx.packageName).installingPackageName
                        else @Suppress("DEPRECATION") pm.getInstallerPackageName(ctx.packageName)
        installer == "com.android.vending" || installer == "com.amazon.venezia"
    }.getOrDefault(false)

    /** Reads version.json: {"versionCode": 152, "versionName": "4.0.152", "apk": "TheFinalOath-latest.apk", "size": 28000000}. */
    fun parse(json: String): UpdateInfo? = runCatching {
        val o = Json.parseToJsonElement(json) as JsonObject
        fun s(k: String) = (o[k] as? JsonPrimitive)?.content
        val code = s("versionCode")?.toIntOrNull() ?: return null
        val apk = s("apk")?.takeIf { it.isNotBlank() } ?: "TheFinalOath-latest.apk"
        UpdateInfo(code, s("versionName") ?: code.toString(), if (apk.startsWith("https://")) apk else BASE + apk, s("size")?.toLongOrNull() ?: 0L)
    }.getOrNull()

    fun isNewer(info: UpdateInfo?, current: Int = BuildConfig.VERSION_CODE): Boolean = info != null && info.versionCode > current

    /** A newer build, or null (none, store install, local dev build, or no network within a few seconds). */
    suspend fun check(ctx: Context): UpdateInfo? {
        if (!BuildConfig.SELF_UPDATE || storeInstalled(ctx) || BuildConfig.VERSION_CODE < 100) return null   // dev builds (versionCode 4) never nag
        return withTimeoutOrNull(5_000) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val c = (URL(VERSION_URL).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 4_000; readTimeout = 4_000; instanceFollowRedirects = true
                        setRequestProperty("Cache-Control", "no-cache")
                    }
                    try { if (c.responseCode == 200) parse(c.inputStream.bufferedReader().readText()) else null } finally { c.disconnect() }
                }.getOrNull()
            }
        }?.takeIf { isNewer(it) }
    }

    /** Downloads the APK into the app's cache, reporting bytes as they arrive. */
    suspend fun download(ctx: Context, info: UpdateInfo, onProgress: (Long, Long) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }   // never keep more than one
        val out = File(dir, "the-final-oath-${info.versionCode}.apk")
        val c = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000; readTimeout = 20_000; instanceFollowRedirects = true
        }
        try {
            if (c.responseCode != 200) error("The download failed (${c.responseCode}).")
            val total = c.contentLengthLong.takeIf { it > 0 } ?: info.sizeBytes
            var done = 0L; var last = 0L
            c.inputStream.use { input ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        o.write(buf, 0, n); done += n
                        if (done - last > 128 * 1024) { last = done; onProgress(done, total) }
                    }
                }
            }
            onProgress(done, total)
            if (done < 1_000_000) error("The download was incomplete.")
            out
        } finally { c.disconnect() }
    }

    /** Hands the APK to Android's installer; first time, sends the player to allow installs from this app. */
    fun install(ctx: Context, file: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return false
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", file)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }
}
