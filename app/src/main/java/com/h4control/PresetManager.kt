package com.h4control

import com.h4control.audio.MusicInput
import com.h4control.ble.BleLog
import com.h4control.data.AppConfig
import com.h4control.data.EffectSettings
import com.h4control.data.Preset
import com.h4control.effects.Effect
import com.h4control.effects.EffectMode
import com.h4control.effects.MusicMode
import com.h4control.util.enumOrNull
import kotlin.math.abs
import kotlinx.coroutines.launch

/** The four presets on the main screen: save the current state, bring it back, name it, highlight it. */
class PresetManager(private val ctl: LightController) {
    /**
     * Save the whole current state as preset [n]: power, the solid colour + brightness of every
     * slot, what runs (effect, custom effect or music mode) and the effect settings.
     * Drum pads are a live instrument, not a state: while they are open nothing "runs".
     */
    fun savePreset(n: Int) = ctl.scope.launch {
        val cfg = ctl.config.value
        val running = ctl.engine.running.value?.takeIf { cfg.powerOn && !ctl.engine.padMode.value }
        val p = Preset(
            states = cfg.slots.associate { it.index to ctl.stateOf(it.index) },
            power = cfg.powerOn,
            effect = running?.name,
            customId = if (running == Effect.CUSTOM) ctl.lastCustom?.id else null,
            musicMode = if (running == Effect.MUSIC) ctl.engine.musicMode.value.name else null,
            musicSource = if (running == Effect.MUSIC) (ctl.music.source.value ?: ctl.musicSource.value).name else null,
            morseText = if (running == Effect.MORSE) ctl.lastMorse else null,
            morseRepeat = ctl.engine.morseRepeat.value,
            morseWpm = if (running == Effect.MORSE) ctl.engine.morseWpm.value else null,
            settings = EffectSettings(
                speed = ctl.engine.speed.value,
                mode = ctl.engine.mode.value.name,
                // Music mode has its own colour toggles: a music preset keeps those.
                multicolor = if (running == Effect.MUSIC) ctl.engine.musicMulticolor.value else ctl.engine.multicolor.value,
                alternate = if (running == Effect.MUSIC) ctl.engine.musicAlternate.value else ctl.engine.alternate.value,
                invert = if (running == Effect.MUSIC) ctl.engine.musicInvert.value else ctl.engine.invert.value,
                flashCount = ctl.engine.flashCount.value,
            ),
        )
        ctl.repo.savePreset(n, p)
        BleLog.info("preset ${n + 1} saved: ${presetLabel(p) ?: "solid"}")
    }

    /** What applying a preset still needs from the screen. */
    data class PresetResult(
        /** Music mode must be started by the activity (it may have to ask for the audio permission). */
        val startMusic: MusicInput.Source? = null,
        /** Something to tell the user (e.g. the saved custom effect was deleted). */
        val message: String? = null,
    )

    /** Bring back everything preset [n] holds. */
    fun applyPreset(n: Int): PresetResult {
        val cfg = ctl.config.value
        val p = cfg.presets.getOrNull(n) ?: return PresetResult()
        val states = p.states.filterKeys { it < cfg.slots.size }

        // 1. Effect settings first: effects read some of them only when they start.
        p.settings?.let { st ->
            ctl.engine.speed.value = st.speed
            ctl.engine.mode.value = enumOrNull<EffectMode>(st.mode) ?: EffectMode.INDEPENDENT
            if (p.effect == Effect.MUSIC.name) {
                ctl.engine.musicMulticolor.value = st.multicolor
                ctl.engine.musicAlternate.value = st.alternate && !st.multicolor
                ctl.engine.musicInvert.value = st.invert
            } else {
                ctl.engine.multicolor.value = st.multicolor
                ctl.engine.alternate.value = st.alternate && !st.multicolor
                ctl.engine.invert.value = st.invert
            }
            ctl.engine.flashCount.value = st.flashCount
        }
        // 2. Solid colour + brightness (sent now only if no effect owns the lamps).
        if (states.isNotEmpty()) ctl.commit(states)

        // 3. Power and what runs.
        if (!p.power) {
            ctl.setPower(false)
            return PresetResult()
        }
        val fx = enumOrNull<Effect>(p.effect)
        val custom = if (fx == Effect.CUSTOM) cfg.customEffects.firstOrNull { it.id == p.customId } else null
        if (fx == Effect.CUSTOM && custom == null) {
            backToSolid()
            return PresetResult(message = "The custom effect of P${n + 1} was deleted: solid light only")
        }
        if (fx != null && cfg.offLamps.isNotEmpty()) ctl.scope.launch { ctl.repo.setOffLamps(emptySet()) } // the effect takes over the lamps
        return when (fx) {
            null -> { backToSolid(); PresetResult() }
            Effect.CUSTOM -> { ctl.startCustom(custom!!); PresetResult() }
            Effect.MORSE -> {
                p.morseWpm?.let(ctl::setMorseWpm)
                ctl.setMorseRepeat(p.morseRepeat)
                if (ctl.startMorse(p.morseText ?: "SOS")) PresetResult()
                else { backToSolid(); PresetResult(message = "P${n + 1} has no Morse text: solid light only") }
            }
            Effect.MUSIC -> {
                enumOrNull<MusicMode>(p.musicMode)?.let(ctl::setMusicMode)
                val src = enumOrNull<MusicInput.Source>(p.musicSource)
                    ?: ctl.musicSource.value
                ctl.setMusicSource(src)
                if (ctl.engine.running.value == Effect.MUSIC && ctl.music.source.value == src) {
                    PresetResult() // already listening: the new music mode applies live
                } else {
                    if (ctl.music.source.value != null) ctl.music.stop()
                    PresetResult(startMusic = src)
                }
            }
            else -> { ctl.startEffect(fx); PresetResult() }
        }
    }

    /** Preset without effect: stop what runs (pads stay the pads' business) and show the solid light. */
    private fun backToSolid() {
        if (ctl.engine.running.value != null) {
            ctl.stopEffect()
        } else if (ctl.darkLamps.value.isNotEmpty()) {
            ctl.setLightsOff(false)
        } else if (ctl.config.value.offLamps.isNotEmpty()) {
            ctl.setPower(true)
        }
    }

    /** Short name of what a preset runs, or null for solid light. */
    fun presetLabel(p: Preset, cfg: AppConfig = ctl.config.value): String? {
        val fx = enumOrNull<Effect>(p.effect) ?: return null
        val count = p.settings?.flashCount ?: ctl.engine.flashCount.value
        return when (fx) {
            Effect.CUSTOM -> cfg.customEffects.firstOrNull { it.id == p.customId }?.name ?: "deleted effect"
            Effect.MUSIC -> "MUSIC · " + (enumOrNull<MusicMode>(p.musicMode)?.title ?: "MUSIC")
            Effect.MORSE -> "MORSE " + (p.morseText ?: "")
            else -> fx.title(count)
        }
    }

    /** True when the app shows exactly what preset [p] holds (for the highlight on its tile). */
    fun presetActive(p: Preset): Boolean {
        val cfg = ctl.config.value
        val states = p.states.filterKeys { it < cfg.slots.size }
        if (states.isEmpty() || p.power != cfg.powerOn) return false
        val statesMatch = states.all { (i, s) ->
            val c = ctl.stateOf(i)
            abs(c.color - s.color) < 0.5f && abs(c.brightness - s.brightness) < 0.5f
        }
        if (!statesMatch) return false
        if (!p.power) return true
        val running = ctl.engine.running.value?.takeIf { !ctl.engine.padMode.value }
        if (running?.name != p.effect) return false
        return when (running) {
            Effect.CUSTOM -> ctl.lastCustom?.id == p.customId
            Effect.MUSIC -> p.musicMode == null || ctl.engine.musicMode.value.name == p.musicMode
            Effect.MORSE -> ctl.lastMorse == p.morseText
            else -> true
        }
    }
}
