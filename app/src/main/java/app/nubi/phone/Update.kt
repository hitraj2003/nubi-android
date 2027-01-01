package app.nubi.phone

import androidx.core.content.edit
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** A newer version on GitHub. Android itself checks at the install that it is from the same maker. */
@Serializable
data class Release(val tag_name: String, val html_url: String = "", val assets: List<Asset> = emptyList()) {
    @Serializable data class Asset(val name: String, val browser_download_url: String)
    val version get() = tag_name.removePrefix("v")
    /** The app itself, else the page it is on. Only from Nubi's own place. */
    val link get() = (assets.filter { it.name.endsWith(".apk") }.map { it.browser_download_url } + html_url).firstOrNull { it.startsWith(HOME) }

    companion object {
        const val HOME = "https://github.com/hitraj2003/nubi-android/"
        private const val LATEST = "https://api.github.com/repos/hitraj2003/nubi-android/releases/latest"
        private const val DAY = 86_400_000L

        fun isNewer(version: String, than: String): Boolean {
            fun numbers(text: String): List<Int>? = text.split('.').map { it.toIntOrNull() }.takeIf { null !in it }?.filterNotNull()
            val (new, old) = (numbers(version) ?: return false) to (numbers(than) ?: return false)
            for (n in 0 until maxOf(new.size, old.size)) { val by = new.getOrElse(n) { 0 } - old.getOrElse(n) { 0 }; if (by != 0) return by > 0 }
            return false
        }

        /** Null when nothing was published yet. */
        private suspend fun latest(): Release? = withContext(Dispatchers.IO) {
            val line = URL(LATEST).openConnection() as HttpURLConnection
            try {
                line.connectTimeout = 10_000
                line.readTimeout = 10_000
                line.setRequestProperty("Accept", "application/vnd.github+json")
                when (line.responseCode) {
                    200 -> json.decodeFromString<Release>(line.inputStream.use { it.readBytes() }.decodeToString())
                    404 -> null
                    else -> throw java.io.IOException("GitHub answered ${line.responseCode}")
                }
            } finally { line.disconnect() }
        }

        fun own(hub: Hub) = hub.app.packageManager.getPackageInfo(hub.app.packageName, 0).versionName.orEmpty()

        /** Looks now. False when GitHub did not answer. */
        suspend fun look(hub: Hub): Boolean {
            val found = try { latest() } catch (_: java.io.IOException) { return false } catch (_: IllegalArgumentException) { return false }
            hub.prefs.edit { putLong("update looked", System.currentTimeMillis()) }
            hub.update = found?.takeIf { it.link != null && isNewer(it.version, own(hub)) }
            return true
        }

        /** Once a day while the app is open, when the person did not turn it off. */
        suspend fun lookSometimes(hub: Hub) {
            val since = System.currentTimeMillis() - hub.prefs.getLong("update looked", 0)
            if (!hub.demo && hub.prefs.getBoolean("update look", true) && (hub.update == null && since !in 0 until DAY)) look(hub)
        }
    }
}
