package com.h4control

import android.content.Context
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.h4control.ble.BleLog
import com.h4control.data.resetWhenDamaged
import com.h4control.effects.DEFAULT_BACKGROUND
import com.h4control.effects.DEFAULT_HIT_MS
import com.h4control.effects.DEFAULT_SPEED
import com.h4control.effects.Morse
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Up to 0.21 these settings lived in three SharedPreferences files. The first start of a newer
 * version moves them into [effectStore] (same key names, no collisions) and deletes the old files.
 */
private val OLD_FILES = mapOf(
    "music" to setOf("source", "mode", "delay", "sensitivity", "hit_ms"),
    "morse" to setOf("text", "wpm", "repeat"),
    "effects" to setOf("speed"),
)

private val Context.effectStore by preferencesDataStore(
    name = "effect_prefs",
    corruptionHandler = resetWhenDamaged("effect_prefs"),
    produceMigrations = { ctx -> OLD_FILES.map { (file, keys) -> SharedPreferencesMigration(ctx, file, keys) } },
)

/**
 * Music, Morse and effect-speed settings that survive an app restart. Plain values with their
 * defaults; [LightController] turns them into enums and clamps them. Kept in their own DataStore
 * (apart from the lamp/preset store, so a slider write does not rebuild the app config).
 *
 * Read once, at construction (like SharedPreferences did on first access), so [LightController]
 * starts with the saved values. Writes go to the store in the order they are made.
 */
class EffectPrefs(context: Context) {
    private object K {
        val morseText = stringPreferencesKey("text")
        val morseWpm = intPreferencesKey("wpm")
        val morseRepeat = booleanPreferencesKey("repeat")
        val musicSource = stringPreferencesKey("source")
        val musicMode = stringPreferencesKey("mode")
        val musicDelay = intPreferencesKey("delay")
        val musicSensitivity = floatPreferencesKey("sensitivity")
        val musicHitMs = floatPreferencesKey("hit_ms")
        val speed = floatPreferencesKey("speed")
        val background = intPreferencesKey("background_level")
        val musicBackground = intPreferencesKey("music_background_level")
    }

    private val store = context.applicationContext.effectStore

    /** What is stored, kept in step with every write. */
    private val values: MutablePreferences = runBlocking { store.data.first() }.toMutablePreferences()

    /** Store writes, run one after the other. */
    private val writes = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            for (w in writes) runCatching { w() }.onFailure { BleLog.err(null, "settings not saved: $it") }
        }
    }

    /**
     * Forgets every value, after the writes made so far. For tests: unlike SharedPreferences, the
     * DataStore outlives a Robolectric test.
     */
    internal suspend fun clear() {
        val done = CompletableDeferred<Unit>()
        synchronized(values) { values.clear() }
        writes.send {
            store.edit { it.clear() }
            done.complete(Unit)
        }
        done.await()
    }

    private fun <T> read(key: Preferences.Key<T>, default: T): T = synchronized(values) { values[key] } ?: default

    private fun <T> write(key: Preferences.Key<T>, value: T) {
        synchronized(values) { values[key] = value }
        writes.trySend { store.edit { it[key] = value } }
    }

    var morseText: String
        get() = read(K.morseText, "SOS")
        set(v) = write(K.morseText, v)

    var morseWpm: Int
        get() = read(K.morseWpm, Morse.DEFAULT_WPM)
        set(v) = write(K.morseWpm, v)

    var morseRepeat: Boolean
        get() = read(K.morseRepeat, true)
        set(v) = write(K.morseRepeat, v)

    /** MusicInput.Source name. */
    var musicSource: String
        get() = read(K.musicSource, "PHONE")
        set(v) = write(K.musicSource, v)

    /** MusicMode name ("" when never set). */
    var musicMode: String
        get() = read(K.musicMode, "")
        set(v) = write(K.musicMode, v)

    var musicDelayMs: Int
        get() = read(K.musicDelay, 0)
        set(v) = write(K.musicDelay, v)

    var musicSensitivity: Float
        get() = read(K.musicSensitivity, 0.5f)
        set(v) = write(K.musicSensitivity, v)

    var musicHitMs: Float
        get() = read(K.musicHitMs, DEFAULT_HIT_MS)
        set(v) = write(K.musicHitMs, v)

    /** Effect speed slider, 0…1. */
    var speed: Float
        get() = read(K.speed, DEFAULT_SPEED)
        set(v) = write(K.speed, v)

    /** Background sliders of the Effects and the Music tab, in %. */
    var backgroundLevel: Int
        get() = read(K.background, DEFAULT_BACKGROUND)
        set(v) = write(K.background, v)

    var musicBackgroundLevel: Int
        get() = read(K.musicBackground, DEFAULT_BACKGROUND)
        set(v) = write(K.musicBackground, v)
}
