package com.h4control.update

import org.json.JSONArray
import org.json.JSONObject

/** Where the updates come from. An APK from any other address is never downloaded. */
private const val REPO = "dev-mindz/PHYPLUS-light-controller"
internal const val RELEASES_URL = "https://api.github.com/repos/$REPO/releases?per_page=30"
private const val DOWNLOAD_PREFIX = "https://github.com/$REPO/releases/download/"

/** One version on the Releases page that has an APK. */
data class AppRelease(
    val versionName: String,
    val versionCode: Int,
    /** A build of `dev` ("BeamCtl Pre"), only offered with the Test versions switch on. */
    val test: Boolean,
    val notes: String,
    /** yyyy-mm-dd */
    val date: String,
    val apkUrl: String,
    val size: Long,
    /** Lowercase hex, as GitHub calculated it; null when it gave none. */
    val sha256: String?,
) {
    fun toJson(): String = JSONObject()
        .put("name", versionName).put("code", versionCode).put("test", test).put("notes", notes)
        .put("date", date).put("url", apkUrl).put("size", size).put("sha256", sha256 ?: "")
        .toString()

    companion object {
        /** What [toJson] saved; null when it cannot be read. */
        fun fromJson(s: String): AppRelease? = runCatching {
            val o = JSONObject(s)
            AppRelease(
                o.getString("name"), o.getInt("code"), o.getBoolean("test"), o.getString("notes").take(MAX_NOTES),
                o.getString("date"), o.getString("url"), o.getLong("size"), o.getString("sha256").ifEmpty { null },
            )
        }.getOrNull()?.takeIf { trusted(it.apkUrl) }
    }
}

/** Three times the notes of 0.22. Longer ones are cut: the screen reads them while it opens. */
private const val MAX_NOTES = 60_000

private fun trusted(url: String) = url.startsWith(DOWNLOAD_PREFIX)

// Releases are v0.22; the public builds of dev are preview-dev-v0.22.3 (.github/workflows/preview.yml).
private val RELEASE_TAG = Regex("""v(\d+)\.(\d+)(?:\.(\d+))?""")
private val TEST_TAG = Regex("""preview-dev-v(\d+)\.(\d+)\.(\d+)""")

/** The same sum as the workflows: major*10000 + minor*100 + patch. The downloaded APK is checked against it. */
private fun versionCode(m: MatchResult): Int {
    val (major, minor, patch) = m.destructured
    return major.toInt() * 10_000 + minor.toInt() * 100 + (patch.toIntOrNull() ?: 0)
}

/** The versions in GitHub's list of releases. Drafts, other tags and releases without an APK are left out. */
fun parseReleases(json: String): List<AppRelease> {
    val list = JSONArray(json)
    return (0 until list.length()).mapNotNull { i ->
        val r = list.getJSONObject(i)
        if (r.optBoolean("draft")) return@mapNotNull null
        val test = r.optBoolean("prerelease")
        val tag = r.optString("tag_name")
        val m = (if (test) TEST_TAG else RELEASE_TAG).matchEntire(tag) ?: return@mapNotNull null
        val code = runCatching { versionCode(m) }.getOrNull() ?: return@mapNotNull null
        val assets = r.optJSONArray("assets") ?: return@mapNotNull null
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull {
            it.optString("name").endsWith(".apk") && trusted(it.optString("browser_download_url"))
        } ?: return@mapNotNull null
        AppRelease(
            versionName = tag.substringAfterLast('v'),
            versionCode = code,
            test = test,
            notes = if (r.isNull("body")) "" else r.optString("body").take(MAX_NOTES),
            date = r.optString("published_at").take(10),
            apkUrl = apk.getString("browser_download_url"),
            size = apk.optLong("size"),
            sha256 = apk.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase(),
        )
    }
}

/**
 * The version to offer: the highest one above [installed], or null when the app is up to date. This also
 * leaves out 0.21 and older, which had another app id: every version with this app id has a higher number.
 */
fun newerRelease(all: List<AppRelease>, installed: Int, testVersions: Boolean): AppRelease? =
    all.filter { it.versionCode > installed && (testVersions || !it.test) }.maxByOrNull { it.versionCode }

/** A piece of the release notes, without the Markdown marks. */
data class NoteLine(val text: String, val kind: Kind) {
    enum class Kind { HEADING, TEXT, BULLET }
}

/** Release notes (Markdown from CHANGELOG.md) as plain lines; text wrapped in the file is joined again. */
fun noteLines(markdown: String): List<NoteLine> {
    val out = mutableListOf<NoteLine>()
    var open = false // the next plain line belongs to the last one
    for (raw in markdown.lines()) {
        val line = raw.trim()
        val bullet = BULLET.find(line)
        when {
            line.isEmpty() -> open = false
            line.startsWith("#") -> {
                out += NoteLine(line.trimStart('#').trim(), NoteLine.Kind.HEADING)
                open = false
            }
            bullet != null -> {
                out += NoteLine(line.substring(bullet.range.last + 1), NoteLine.Kind.BULLET)
                open = true
            }
            open -> out += out.removeAt(out.lastIndex).let { it.copy(text = it.text + " " + line) }
            else -> {
                out += NoteLine(line, NoteLine.Kind.TEXT)
                open = true
            }
        }
    }
    return out.map { it.copy(text = it.text.replace(LINK, "$1").replace("**", "").replace("`", "")) }
}

private val BULLET = Regex("""^(?:[-*]|\d+\.)\s+""")
private val LINK = Regex("""\[([^]\[]*)]\([^()]*\)""")
