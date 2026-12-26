package com.h4control.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.coroutineContext

/** The server answered, but not with what was asked for. */
class HttpError(val code: Int) : IOException("HTTP $code")

/** The outside world of [Updater], so a test can bring its own list of releases. */
interface UpdateSource {
    /** GitHub's list of releases, as JSON. */
    suspend fun releases(): String

    /** Saves [url] as [to]; [onBytes] gets the number of bytes so far. */
    suspend fun download(url: String, to: File, onBytes: (Long) -> Unit)
}

/** Plain HTTPS from Android itself: no networking library. Sends nothing but the app's name. */
object GitHubSource : UpdateSource {
    /** Far above the real size (some 300 kB), so a broken answer cannot fill the memory. */
    private const val MAX_LIST = 5_000_000

    override suspend fun releases(): String = withContext(Dispatchers.IO) {
        open(RELEASES_URL) { con ->
            val out = java.io.ByteArrayOutputStream()
            copy(con) { buf, n ->
                if (out.size() + n > MAX_LIST) throw IOException("list of releases too long")
                out.write(buf, 0, n)
            }
            out.toString("UTF-8")
        }
    }

    override suspend fun download(url: String, to: File, onBytes: (Long) -> Unit) = withContext(Dispatchers.IO) {
        open(url) { con ->
            var total = 0L
            to.outputStream().use { file ->
                copy(con) { buf, n ->
                    file.write(buf, 0, n)
                    total += n
                    onBytes(total)
                }
            }
        }
    }

    private suspend fun copy(con: HttpURLConnection, chunk: (ByteArray, Int) -> Unit) = con.inputStream.use { input ->
        val buf = ByteArray(32 * 1024)
        while (true) {
            coroutineContext.ensureActive() // Cancel stops it between two pieces
            val n = input.read(buf)
            if (n < 0) break
            chunk(buf, n)
        }
    }

    private inline fun <T> open(url: String, block: (HttpURLConnection) -> T): T {
        // Follows GitHub's redirect to its file server; Android never follows one from https to http.
        val con = URL(url).openConnection() as HttpsURLConnection
        try {
            con.connectTimeout = 10_000
            con.readTimeout = 20_000
            con.setRequestProperty("User-Agent", "BeamCtl") // Android's own text names the phone
            if (url == RELEASES_URL) con.setRequestProperty("Accept", "application/vnd.github+json")
            if (con.responseCode != HttpURLConnection.HTTP_OK) throw HttpError(con.responseCode)
            return block(con)
        } finally {
            con.disconnect()
        }
    }
}
