package dk.hopdiary.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Updates outside Google Play: new versions are GitHub releases with the signed APK attached.
 * Android itself refuses an APK that isn't signed with the same key, so a tampered download can't replace the app.
 */
object Updater {
    const val REPO = "tristan202/hop-diary"
    const val PAGE = "https://github.com/$REPO"

    data class Release(val version: String, val notes: String, val apkUrl: String)

    /** The newest published release, or null when there is none with an APK. */
    suspend fun latest(): Release? = withContext(Dispatchers.IO) {
        val c = open("https://api.github.com/repos/$REPO/releases/latest")
        try {
            c.setRequestProperty("Accept", "application/vnd.github+json")
            when (c.responseCode) {
                200 -> parse(c.inputStream.use { it.readBytes() }.decodeToString())
                404 -> null // no releases yet
                else -> throw Exception("GitHub: HTTP ${c.responseCode}")
            }
        } finally {
            c.disconnect()
        }
    }

    fun parse(json: String): Release? {
        val o = JSONObject(json)
        val assets = o.optJSONArray("assets") ?: return null
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
            .firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) } ?: return null
        return Release(o.getString("tag_name").trim().removePrefix("v"), o.optString("body").trim(), apk.getString("browser_download_url"))
    }

    /** Compares dotted version numbers: "1.10" is newer than "1.9". */
    fun isNewer(candidate: String, current: String): Boolean {
        fun parts(v: String) = v.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val a = parts(candidate); val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val d = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    suspend fun download(release: Release, ctx: Context): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
        val dest = File(dir, "HopDiary-${release.version}.apk")
        val c = open(release.apkUrl) // GitHub redirects to its download host; HttpURLConnection follows https→https
        try {
            if (c.responseCode != 200) throw Exception("Download: HTTP ${c.responseCode}")
            c.inputStream.use { input -> dest.outputStream().use { input.copyTo(it) } }
        } finally {
            c.disconnect()
        }
        dest
    }

    /** Hands the APK to Android's installer, which asks the user (and the first time, for permission to install from this app). */
    fun install(ctx: Context, apk: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", apk)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "HopDiary-Android")
    }
}
