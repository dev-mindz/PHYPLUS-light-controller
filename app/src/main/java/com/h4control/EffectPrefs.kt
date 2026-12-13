package com.h4control

import android.content.Context
import com.h4control.effects.DEFAULT_HIT_MS
import com.h4control.effects.DEFAULT_SPEED
import com.h4control.effects.Morse

/**
 * Music, Morse and effect-speed settings that survive an app restart. Plain values with their
 * defaults; [LightController] turns them into enums and clamps them. Kept in the SharedPreferences
 * files "music", "morse" and "effects" (the keys every version so far used).
 */
class EffectPrefs(context: Context) {
    private val music = context.getSharedPreferences("music", Context.MODE_PRIVATE)
    private val effects = context.getSharedPreferences("effects", Context.MODE_PRIVATE)
    private val morse = context.getSharedPreferences("morse", Context.MODE_PRIVATE)

    var morseText: String
        get() = morse.getString("text", "SOS") ?: "SOS"
        set(v) = morse.edit().putString("text", v).apply()

    var morseWpm: Int
        get() = morse.getInt("wpm", Morse.DEFAULT_WPM)
        set(v) = morse.edit().putInt("wpm", v).apply()

    var morseRepeat: Boolean
        get() = morse.getBoolean("repeat", true)
        set(v) = morse.edit().putBoolean("repeat", v).apply()

    /** MusicInput.Source name. */
    var musicSource: String?
        get() = music.getString("source", "PHONE")
        set(v) = music.edit().putString("source", v).apply()

    /** MusicMode name ("" when never set). */
    var musicMode: String?
        get() = music.getString("mode", "")
        set(v) = music.edit().putString("mode", v).apply()

    var musicDelayMs: Int
        get() = music.getInt("delay", 0)
        set(v) = music.edit().putInt("delay", v).apply()

    var musicSensitivity: Float
        get() = music.getFloat("sensitivity", 0.5f)
        set(v) = music.edit().putFloat("sensitivity", v).apply()

    var musicHitMs: Float
        get() = music.getFloat("hit_ms", DEFAULT_HIT_MS)
        set(v) = music.edit().putFloat("hit_ms", v).apply()

    /** Effect speed slider, 0…1. */
    var speed: Float
        get() = effects.getFloat("speed", DEFAULT_SPEED)
        set(v) = effects.edit().putFloat("speed", v).apply()
}
