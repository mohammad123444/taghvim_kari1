package ir.taghvimkari.app.data

import ir.taghvimkari.app.domain.Version
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(val version: String, val pageUrl: String, val apkUrl: String?, val notes: String)

sealed interface UpdateResult {
    data class Available(val info: UpdateInfo) : UpdateResult

    /**
     * [latest] is the newest published version found (null when nothing was found at all);
     * [repo] is the repository that was really asked, so a wrong repository is easy to spot.
     */
    data class UpToDate(val latest: String?, val repo: String = "") : UpdateResult

    /** [reason] is a Persian sentence telling the user what went wrong. */
    data class Failed(val reason: String) : UpdateResult
}

/**
 * Looks at the published GitHub Releases of [repo] ("owner/name") and picks the highest version.
 * (The old "releases/latest" call hid pre-releases and answered 404 for a private repository,
 * which the app wrongly reported as "up to date".)
 */
object UpdateChecker {
    private class Reply(val code: Int, val body: String)

    private fun get(url: String): Reply {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            useCaches = false
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "taghvim-kari-android")
            setRequestProperty("Cache-Control", "no-cache")
        }
        try {
            val code = conn.responseCode
            val body = if (code == 200) conn.inputStream.bufferedReader().use { it.readText() } else ""
            return Reply(code, body)
        } finally {
            conn.disconnect()
        }
    }

    private fun failure(code: Int, repo: String): UpdateResult.Failed = when (code) {
        404 -> UpdateResult.Failed(
            "مخزن «$repo» پیدا نشد. اگر مخزن خصوصی (private) است، بروزرسانی داخل برنامه کار نمی‌کند؛ مخزن باید عمومی (public) باشد."
        )
        403, 429 -> UpdateResult.Failed("GitHub موقتاً درخواست‌ها را محدود کرده است. چند دقیقه بعد دوباره تلاش کنید.")
        else -> UpdateResult.Failed("پاسخ نامعتبر از GitHub (کد $code).")
    }

    private fun toInfo(r: JSONObject): UpdateInfo {
        var apk: String? = null
        val assets = r.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk")) {
                    apk = a.optString("browser_download_url")
                    break
                }
            }
        }
        return UpdateInfo(
            version = r.getString("tag_name").removePrefix("v"),
            pageUrl = r.optString("html_url"),
            apkUrl = apk,
            notes = r.optString("body")
        )
    }

    suspend fun fetchLatest(repo: String, currentVersion: String): UpdateResult = withContext(Dispatchers.IO) {
        runCatching<UpdateResult> {
            val base = "https://api.github.com/repos/$repo"

            // 1) every published release (pre-releases included); the highest version wins
            val list = get("$base/releases?per_page=30")
            if (list.code != 200) return@runCatching failure(list.code, repo)
            val releases = JSONArray(list.body)
            var best: JSONObject? = null
            for (i in 0 until releases.length()) {
                val r = releases.getJSONObject(i)
                if (r.optBoolean("draft", false)) continue
                val tag = r.optString("tag_name")
                if (tag.isBlank()) continue
                if (best == null || Version.isNewer(tag, best.getString("tag_name"))) best = r
            }

            // 2) the list can come back empty although a release exists: ask for "latest" directly
            if (best == null) {
                val one = get("$base/releases/latest")
                if (one.code == 200) {
                    val r = JSONObject(one.body)
                    if (r.optString("tag_name").isNotBlank()) best = r
                }
            }

            if (best != null) {
                val tag = best.getString("tag_name")
                if (!Version.isNewer(tag, currentVersion)) return@runCatching UpdateResult.UpToDate(tag.removePrefix("v"), repo)
                return@runCatching UpdateResult.Available(toInfo(best))
            }

            // 3) last resort: a version tag without any Release (the APK link is then built as .../releases/download/<tag>/app-release.apk)
            val tagsReply = get("$base/tags?per_page=50")
            if (tagsReply.code == 200) {
                val tags = JSONArray(tagsReply.body)
                var bestTag: String? = null
                for (i in 0 until tags.length()) {
                    val name = tags.getJSONObject(i).optString("name")
                    if (name.isBlank() || !name.trim().removePrefix("v").firstOrNull().let { it != null && it.isDigit() }) continue
                    if (bestTag == null || Version.isNewer(name, bestTag)) bestTag = name
                }
                if (bestTag != null) {
                    if (!Version.isNewer(bestTag, currentVersion)) return@runCatching UpdateResult.UpToDate(bestTag.removePrefix("v"), repo)
                    return@runCatching UpdateResult.Available(
                        UpdateInfo(
                            bestTag.removePrefix("v"),
                            "https://github.com/$repo/releases/tag/$bestTag",
                            "https://github.com/$repo/releases/download/$bestTag/app-release.apk",
                            ""
                        )
                    )
                }
            }
            UpdateResult.UpToDate(null, repo)
        }.getOrElse { UpdateResult.Failed("اتصال به GitHub برقرار نشد. اینترنت را بررسی کنید.") }
    }
}
