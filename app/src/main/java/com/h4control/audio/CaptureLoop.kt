package com.h4control.audio

/** One opened sound source (microphone or phone audio). */
internal interface CaptureSession {
    /** Reads sound while [alive]; calls [onData] for every good read and throws when the source breaks. */
    fun run(alive: () -> Boolean, onData: () -> Unit)

    fun close()
}

/** First wait before a broken capture is opened again; doubles up to [RETRY_MAX_MS] while it keeps failing. */
internal const val RETRY_FIRST_MS = 250L
internal const val RETRY_MAX_MS = 5_000L

/**
 * Runs [first] and keeps the capture going until [alive] is false: when a session breaks (or cannot
 * be opened) it is closed and a new one opened, for as long as music mode is on. Silence is not an
 * error, the session just keeps reading. Blocks; interrupting the thread ends it.
 *
 * @param onLost the capture broke; called once per outage, not for every failed retry.
 * @param onBack the first sound data after an outage.
 */
internal fun keepCapturing(
    first: CaptureSession,
    reopen: () -> CaptureSession,
    alive: () -> Boolean,
    onLost: (Throwable) -> Unit,
    onBack: () -> Unit,
    sleep: (Long) -> Unit = Thread::sleep,
) {
    var session: CaptureSession? = first
    var lost = false
    var wait = RETRY_FIRST_MS
    try {
        while (alive()) {
            try {
                val s = session ?: reopen().also { session = it }
                s.run(alive) {
                    if (lost) {
                        lost = false
                        wait = RETRY_FIRST_MS
                        onBack()
                    }
                }
            } catch (e: InterruptedException) {
                return
            } catch (e: Exception) {
                if (!alive()) return
                if (!lost) {
                    lost = true
                    onLost(e)
                }
            }
            session?.close()
            session = null
            if (!alive()) return
            sleep(wait)
            wait = (wait * 2).coerceAtMost(RETRY_MAX_MS)
        }
    } catch (_: InterruptedException) {
        // stopped during the wait
    } finally {
        session?.close()
    }
}
