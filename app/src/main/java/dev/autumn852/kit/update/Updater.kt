package dev.autumn852.kit.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import dev.autumn852.kit.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(val versionCode: Int, val versionName: String, val apkUrl: String)

/**
 * Updates straight from the repo's GitHub releases. Each release is tagged v0.1.N, where N is the build's
 * versionCode. The APK is downloaded over HTTPS and handed to Android's installer, which only accepts it
 * if it's signed with the same key as the installed app.
 */
object Updater {
    private const val LATEST = "https://api.github.com/repos/autumn852/kit/releases/latest"
    private const val PREFS = "updates"
    private const val CHECK_EVERY_MS = 6L * 60 * 60 * 1000

    /** Blocking network call made on IO. Returns a newer release, or null (also when offline). */
    suspend fun check(context: Context, force: Boolean): UpdateInfo? = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong("last_check", 0) < CHECK_EVERY_MS) {
            // Re-offer what an earlier check found, if it's still newer than this build.
            val code = prefs.getInt("found_code", 0)
            val url = prefs.getString("found_url", null)
            return@withContext if (code > BuildConfig.VERSION_CODE && url != null) {
                UpdateInfo(code, prefs.getString("found_name", "") ?: "", url)
            } else null
        }
        runCatching {
            val conn = (URL(LATEST).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Kit-Android")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val json = JSONObject(body)
            val tag = json.getString("tag_name")
            val code = tag.substringAfterLast('.').toIntOrNull() ?: return@runCatching null
            val assets = json.getJSONArray("assets")
            var apkUrl: String? = null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name").endsWith(".apk")) apkUrl = a.getString("browser_download_url")
            }
            prefs.edit().putLong("last_check", now).putInt("found_code", code)
                .putString("found_name", tag.removePrefix("v")).putString("found_url", apkUrl).apply()
            if (code > BuildConfig.VERSION_CODE && apkUrl != null) UpdateInfo(code, tag.removePrefix("v"), apkUrl) else null
        }.getOrNull()
    }

    /** The latest release whatever its version, for reinstalling the same build (debug). */
    suspend fun latest(): UpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(LATEST).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Kit-Android")
            }
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            conn.disconnect()
            val tag = json.getString("tag_name")
            val assets = json.getJSONArray("assets")
            var apkUrl: String? = null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name").endsWith(".apk")) apkUrl = a.getString("browser_download_url")
            }
            apkUrl?.let { UpdateInfo(tag.substringAfterLast('.').toIntOrNull() ?: 0, tag.removePrefix("v"), it) }
        }.getOrNull()
    }

    /** Blocking download on IO, reporting progress from 0 to 1. */
    suspend fun download(context: Context, info: UpdateInfo, onProgress: (Float) -> Unit): File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val out = File(dir, "kit-${info.versionName}.apk")
            val conn = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Kit-Android")
            }
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        if (total > 0) onProgress(done.toFloat() / total)
                    }
                }
            }
            conn.disconnect()
            out.takeIf { it.length() > 500_000 }
        }.getOrNull()
    }

    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    fun allowInstallsIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun installIntent(context: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
