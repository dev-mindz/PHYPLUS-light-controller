package com.h4control.update

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.h4control.BuildConfig
import com.h4control.ble.BleLog
import com.h4control.data.resetWhenDamaged
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private val Context.updateStore by preferencesDataStore(name = "updates", corruptionHandler = resetWhenDamaged("updates"))

/** Limit of the download when GitHub gave no size; the APK is some 10 MB. */
private const val MAX_APK = 100_000_000L

private class TooLarge : IOException("larger than in the list of releases")

/** What the Updates part of Settings shows. */
data class UpdateState(
    val autoCheck: Boolean = true,
    val testVersions: Boolean = false,
    /** Time of the last check that worked (ms); null = never. */
    val checkedAt: Long? = null,
    val checking: Boolean = false,
    /** The newer version; null = none known. */
    val release: AppRelease? = null,
    /** The user chose Later for [release]: no message and no dot any more, only this part of Settings. */
    val postponed: Boolean = false,
    /** 0…1 while the APK comes in, else null. */
    val progress: Float? = null,
    /** The APK of [release] is on the phone and checked. */
    val ready: Boolean = false,
    /** What went wrong last. */
    val problem: String? = null,
) {
    /** Draws attention outside Settings. */
    val news: Boolean get() = release != null && !postponed
}

/**
 * Finds newer versions of the app on GitHub, downloads the APK and checks it. Only while the app is in
 * use: there is no background work, so an app that stays closed never checks. The installing itself is
 * Android's (see MainActivity). Left out of a build with `-Pupdater=false` (Google Play does not allow it).
 */
class Updater(
    private val context: Context,
    private val source: UpdateSource = GitHubSource,
    private val installed: Int = BuildConfig.VERSION_CODE,
    private val now: () -> Long = System::currentTimeMillis,
    private val check: (File, AppRelease) -> String? = { file, release -> checkApk(context, file, release) },
    private val freeSpace: (File) -> Long = File::getUsableSpace,
) {
    private object K {
        val auto = booleanPreferencesKey("auto_check")
        val test = booleanPreferencesKey("test_versions")
        /** Last time GitHub answered, also with an error: the check of that day is used up. */
        val askedAt = longPreferencesKey("asked_at")
        val checkedAt = longPreferencesKey("checked_at")
        val later = intPreferencesKey("later")
        val release = stringPreferencesKey("release")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val store = context.updateStore
    private val dir = File(context.cacheDir, "updates")

    private val _state = MutableStateFlow(UpdateState())
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val _downloaded = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /**
     * The download is done. Lost when nobody listens: the installer may only come up by itself while the
     * user is still looking at the app, never hours later when it is opened again.
     */
    val downloaded: SharedFlow<Unit> = _downloaded

    private var askedAt = 0L
    private var later = 0
    private var downloading: Job? = null
    private val oneCheck = Mutex()

    /** The settings of the last time, and what is left of an earlier download. */
    private val loaded = scope.launch {
        val p = store.data.first()
        askedAt = p[K.askedAt] ?: 0L
        later = p[K.later] ?: 0
        val test = p[K.test] ?: false
        val release = p[K.release]?.let(AppRelease::fromJson)
            ?.let { newerRelease(listOf(it), installed, test) }
        // Also the way the APK goes away once it is installed.
        val ready = withContext(Dispatchers.IO) {
            cleanUp(keep = release)
            release != null && apkFile(release).exists()
        }
        _state.value = UpdateState(
            autoCheck = p[K.auto] ?: true, testVersions = test, checkedAt = p[K.checkedAt],
            release = release, postponed = release?.versionCode == later, ready = ready,
        )
    }

    /** A full phone must not crash the app: the choice then only lasts until it closes. */
    private suspend fun save(change: (MutablePreferences) -> Unit) {
        try {
            store.edit { change(it) }
        } catch (e: IOException) {
            BleLog.err(null, "update settings not saved: $e")
        }
    }

    private fun apkFile(r: AppRelease) = File(dir, "BeamCtl-${r.versionCode}.apk")

    private fun cleanUp(keep: AppRelease?) {
        dir.listFiles()?.filter { keep == null || it != apkFile(keep) }?.forEach { it.delete() }
    }

    /**
     * The app was opened: checks at most once a day, and says nothing when that fails.
     * @return the newer version to tell the user about, or null.
     */
    suspend fun checkOnOpen(): AppRelease? {
        loaded.join()
        if (!_state.value.autoCheck || day(askedAt) == day(now())) return null
        runCheck(quiet = true)
        return _state.value.takeIf { it.news }?.release
    }

    private fun day(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

    fun checkNow() {
        if (_state.value.checking) return
        scope.launch {
            loaded.join()
            runCheck(quiet = false)
        }
    }

    private suspend fun runCheck(quiet: Boolean) = oneCheck.withLock {
        if (_state.value.progress != null) return@withLock
        _state.update { it.copy(checking = true, problem = null) }
        var problem: String? = null
        try {
            val json = source.releases()
            val all = withContext(Dispatchers.Default) { parseReleases(json) }
            askedAt = now()
            found(newerRelease(all, installed, _state.value.testVersions), askedAt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            BleLog.err(null, "update check failed: $e")
            if (e is HttpError) askedAt = now()
            problem = when {
                e is HttpError && (e.code == 403 || e.code == 429) -> "GitHub gets too many questions right now. Try again in an hour."
                e is HttpError -> "GitHub does not answer properly (error ${e.code}). Try again later."
                e is IOException -> "No connection to GitHub. Check your internet. A VPN or ad blocker can also block this."
                else -> "GitHub's answer could not be read. Try again later."
            }
        } finally {
            _state.update { it.copy(checking = false, problem = problem.takeUnless { quiet }) }
        }
        val asked = askedAt
        save { it[K.askedAt] = asked }
    }

    private suspend fun found(release: AppRelease?, at: Long) {
        val ready = withContext(Dispatchers.IO) {
            cleanUp(keep = release)
            release != null && apkFile(release).exists()
        }
        _state.update {
            it.copy(checkedAt = at, release = release, postponed = release?.versionCode == later, ready = ready)
        }
        save {
            it[K.checkedAt] = at
            if (release == null) it.remove(K.release) else it[K.release] = release.toJson()
        }
    }

    fun setAutoCheck(on: Boolean) {
        _state.update { it.copy(autoCheck = on) }
        scope.launch { save { it[K.auto] = on } }
    }

    /** Looks right away what the other choice has to offer. */
    fun setTestVersions(on: Boolean) {
        cancelDownload()
        _state.update {
            val gone = !on && it.release?.test == true
            it.copy(testVersions = on, release = if (gone) null else it.release, ready = it.ready && !gone)
        }
        scope.launch {
            save {
                it[K.test] = on
                if (_state.value.release == null) it.remove(K.release)
            }
            runCheck(quiet = false)
        }
    }

    /** No more messages about this version. */
    fun postpone() {
        val code = _state.value.release?.versionCode ?: return
        later = code
        _state.update { it.copy(postponed = true) }
        scope.launch { save { it[K.later] = code } }
    }

    fun download() {
        val release = _state.value.release ?: return
        if (_state.value.checking || _state.value.progress != null) return
        _state.update { it.copy(progress = 0f, ready = false, problem = null) }
        val cancelled = downloading
        downloading = scope.launch {
            cancelled?.join() // it can take a moment to let go of the network
            var problem: String? = null
            try {
                problem = withContext(Dispatchers.IO) { fetch(release) }
            } catch (e: CancellationException) {
                throw e // cancelDownload() has updated the screen
            } catch (e: Exception) {
                BleLog.err(null, "update download failed: $e")
                problem = when {
                    e is HttpError && e.code == 404 -> "This version is no longer on GitHub. Check for updates again."
                    e is TooLarge -> "This version has changed on GitHub. Check for updates again."
                    e is HttpError -> "GitHub does not answer properly (error ${e.code}). Try again later."
                    else -> "The download broke off. Check your internet and try again."
                }
            }
            _state.update { it.copy(progress = null, problem = problem, ready = problem == null) }
            if (problem == null) _downloaded.tryEmit(Unit)
        }
    }

    /** @return null when the APK is in place, else what is wrong. */
    private suspend fun fetch(release: AppRelease): String? {
        cleanUp(keep = null)
        dir.mkdirs()
        // Room for the download and for what Android unpacks from it.
        if (freeSpace(dir) < release.size * 4) return "Not enough free space on this phone."
        val part = File(dir, "download.part")
        try {
            source.download(release.apkUrl, part) { bytes ->
                // Not the file from the list: stop before it fills the phone.
                if (bytes > (if (release.size > 0) release.size else MAX_APK)) throw TooLarge()
                if (release.size > 0) {
                    val p = (bytes.toFloat() / release.size).coerceIn(0f, 1f)
                    // Per percent: the screen need not redraw for every piece.
                    _state.update { if (it.progress != null && (p - it.progress >= 0.01f || p == 1f)) it.copy(progress = p) else it }
                }
            }
            problemWith(part, release)?.let { return it }
            return if (part.renameTo(apkFile(release))) null else "The download could not be saved. Try again."
        } finally {
            part.delete()
        }
    }

    /** What is wrong with the APK; one that cannot be checked is never installed. */
    private fun problemWith(file: File, release: AppRelease): String? = try {
        check(file, release)
    } catch (e: Exception) {
        BleLog.err(null, "update check of the APK failed: $e")
        "This version could not be checked, so it is not installed."
    }

    fun cancelDownload() {
        if (_state.value.progress == null) return
        downloading?.cancel()
        _state.update { it.copy(progress = null) }
    }

    /** The checked APK for the installer. Checked again: it may have been waiting for days. */
    suspend fun apkToInstall(): File? {
        val release = _state.value.release ?: return null
        val file = apkFile(release)
        val problem = withContext(Dispatchers.IO) {
            if (!file.exists()) "The download is gone. Download it again."
            else problemWith(file, release).also { if (it != null) file.delete() }
        } ?: return file
        _state.update { it.copy(ready = false, problem = problem) }
        return null
    }

    fun installerMissing() = _state.update { it.copy(problem = "Android's installer did not open.") }

    internal val isLoaded get() = loaded.isCompleted

    /** For tests: the store outlives a Robolectric test. */
    internal suspend fun reset() {
        loaded.join()
        store.edit { it.clear() }
    }

    /** For tests and screenshots. */
    internal fun show(s: UpdateState) {
        _state.value = s
    }
}
