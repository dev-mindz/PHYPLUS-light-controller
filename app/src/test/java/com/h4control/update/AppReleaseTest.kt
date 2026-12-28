package com.h4control.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val DOWNLOADS = "https://github.com/dev-mindz/PHYPLUS-light-controller/releases/download"

/** One release as GitHub's API gives it (only the fields the app reads). */
internal fun releaseJson(
    tag: String, prerelease: Boolean = false, draft: Boolean = false, apk: String? = "$DOWNLOADS/$tag/BeamCtl.apk",
    body: String = "- New", size: Long = 100, sha256: String? = "AB12",
): String {
    val digest = if (sha256 == null) "null" else "\"sha256:$sha256\""
    val apkAsset = apk?.let { """{"name":"BeamCtl.apk","browser_download_url":"$it","size":$size,"digest":$digest}""" }
    val aab = """{"name":"BeamCtl.aab","browser_download_url":"$DOWNLOADS/$tag/BeamCtl.aab","size":1,"digest":null}"""
    return """{"tag_name":"$tag","draft":$draft,"prerelease":$prerelease,"published_at":"2026-12-26T16:13:30Z",
        "body":${org.json.JSONObject.quote(body)},"assets":[${listOfNotNull(aab, apkAsset).joinToString(",")}]}"""
}

class AppReleaseTest {
    private fun parse(vararg releases: String) = parseReleases(releases.joinToString(",", "[", "]"))

    @Test fun readsReleasesAndDevBuilds() {
        val all = parse(releaseJson("v0.22"), releaseJson("preview-dev-v0.22.3", prerelease = true), releaseJson("v1.0.4"))
        assertEquals(listOf("0.22" to 2200, "0.22.3" to 2203, "1.0.4" to 10004), all.map { it.versionName to it.versionCode })
        assertEquals(listOf(false, true, false), all.map { it.test })
        assertEquals("ab12", all[0].sha256)
        assertEquals("2026-12-26", all[0].date)
        assertEquals("$DOWNLOADS/v0.22/BeamCtl.apk", all[0].apkUrl)
    }

    @Test fun skipsWhatIsNotAVersionToInstall() {
        assertEquals(
            emptyList<AppRelease>(),
            parse(
                releaseJson("v0.22", draft = true),
                releaseJson("v0.22", apk = null),
                releaseJson("v0.22", apk = "https://example.com/BeamCtl.apk"),
                releaseJson("v0.22", apk = "http://github.com/dev-mindz/PHYPLUS-light-controller/releases/download/v0.22/BeamCtl.apk"),
                releaseJson("preview-fix-something", prerelease = true),
                releaseJson("preview-dev-v0.22.3"), // not marked as a pre-release
                releaseJson("v0.22", prerelease = true),
                releaseJson("nightly"),
                releaseJson("v99999999999.1"),
            ),
        )
    }

    @Test fun offersOnlyHigherVersions() {
        val all = parse(
            releaseJson("preview-dev-v0.22.7", prerelease = true), releaseJson("v0.22"), releaseJson("v0.21"), releaseJson("v0.20"),
        )
        assertEquals("0.22", newerRelease(all, installed = 2165, testVersions = false)?.versionName)
        assertEquals("0.22.7", newerRelease(all, installed = 2165, testVersions = true)?.versionName)
        assertNull(newerRelease(all, installed = 2200, testVersions = false))
        assertNull(newerRelease(all, installed = 2207, testVersions = true))
        // 0.21 has the old app id; the first version with the new one already had a higher number.
        assertNull(newerRelease(parse(releaseJson("v0.21")), installed = 2100, testVersions = true))
    }

    @Test fun savedAndReadBack() {
        val r = parse(releaseJson("v0.22", body = "- \"Quotes\"\n- Two", sha256 = null)).single()
        assertEquals(r, AppRelease.fromJson(r.toJson()))
        assertNull(AppRelease.fromJson("{}"))
        assertNull(AppRelease.fromJson(r.copy(apkUrl = "https://example.com/a.apk").toJson()))
    }

    @Test fun veryLongNotesStayFast() {
        val r = parse(releaseJson("v0.22", body = "[](".repeat(1_000_000))).single()
        assertEquals(60_000, r.notes.length)
        val start = System.nanoTime()
        noteLines(r.notes)
        noteLines("[".repeat(60_000))
        assertTrue((System.nanoTime() - start) / 1_000_000 < 2_000)
    }

    @Test fun notesWithoutMarkdown() {
        val lines = noteLines(
            """
            **Coming from 0.21?** Read `this`
            first.
            1. Uninstall
               the old one.

            ### Fixes
            - Effects: see [the guide](https://example.com/x).
              Wrapped.
            * Other
            """.trimIndent().replace("\n", "\r\n"),
        )
        assertEquals(
            listOf(
                NoteLine("Coming from 0.21? Read this first.", NoteLine.Kind.TEXT),
                NoteLine("Uninstall the old one.", NoteLine.Kind.BULLET),
                NoteLine("Fixes", NoteLine.Kind.HEADING),
                NoteLine("Effects: see the guide. Wrapped.", NoteLine.Kind.BULLET),
                NoteLine("Other", NoteLine.Kind.BULLET),
            ),
            lines,
        )
        assertTrue(noteLines("").isEmpty())
    }
}
