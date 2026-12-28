package com.h4control

import com.h4control.audio.MusicInput
import com.h4control.ble.BleLog
import com.h4control.data.AppConfig
import com.h4control.data.EffectSettings
import com.h4control.data.Preset
import com.h4control.data.SlotState
import com.h4control.effects.ColorFlags
import com.h4control.effects.Effect
import com.h4control.effects.EffectMode
import com.h4control.effects.EffectTarget
import com.h4control.effects.EffectsEngine
import com.h4control.effects.MusicMode
import com.h4control.util.enumOrNull
import kotlin.math.abs
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The four presets on the main screen: save the current state, bring it back, name it, highlight it. */
class PresetManager(private val ctl: LightController) {
    /** Presets are applied one after the other, so the last one tapped always wins. */
    private val applying = Mutex()

    /**
     * Save an exact copy of the current state as preset [n]: on/off, colour and brightness of every
     * lamp, and every effect (or custom effect, Morse, music mode) with its settings and its lamps.
     * Drum pads are a live instrument, not a state: while they are open nothing "runs".
     */
    fun savePreset(n: Int) = ctl.scope.launch {
        val p = snapshot()
        ctl.repo.savePreset(n, p)
        BleLog.info("preset ${n + 1} saved: ${presetLabel(p) ?: "solid"}")
    }

    private fun snapshot(): Preset {
        val cfg = ctl.config.value
        val states = cfg.slots.associate { it.index to ctl.stateOf(it.index) }
        // Music mode first: the preset's own effect is the one the activity can start (audio permission).
        val runs = ctl.fx.engines().mapNotNull { runOf(it, states) }.sortedByDescending { it.effect == Effect.MUSIC.name }
        val off = offNow(cfg)
        return (runs.firstOrNull() ?: Preset(states, settings = settingsOf(ctl.engine, music = false))).copy(
            states = states,
            power = off.size < states.size,
            off = off,
            others = runs.drop(1),
        )
    }

    /** Lamps that are off now. A lamp that runs an effect is on, whatever the power button said before. */
    private fun offNow(cfg: AppConfig): Set<Int> = cfg.slots.map { it.index }
        .filter { (!cfg.isOn(it) || it in ctl.darkLamps.value) && ctl.fx.engineOf(it) == null }.toSet()

    /** What engine [e] runs, as the effect part of a preset. */
    private fun runOf(e: EffectsEngine, states: Map<Int, SlotState>): Preset? {
        val plan = e.plan ?: return null
        val lamps = plan.targets.map { it.index }.toSet()
        val music = plan.effect == Effect.MUSIC
        val morse = plan.effect == Effect.MORSE
        return Preset(
            states = states.filterKeys { it in lamps },
            effect = plan.effect.name,
            effectLamps = lamps,
            customId = plan.custom?.id,
            musicMode = if (music) e.musicMode.value.name else null,
            musicSource = if (music) (ctl.music.source.value ?: ctl.musicSource.value).name else null,
            musicHitMs = if (music) e.musicHitMs.value else null,
            morseText = if (morse) e.morseText.value else null,
            morseRepeat = e.morseRepeat.value,
            morseWpm = if (morse) e.morseWpm.value else null,
            settings = settingsOf(e, music),
        )
    }

    private fun settingsOf(e: EffectsEngine, music: Boolean) = EffectSettings(
        speed = e.speed.value,
        mode = e.mode.value.name,
        // Music mode has its own colour toggles: a music preset keeps those.
        multicolor = if (music) e.musicMulticolor.value else e.multicolor.value,
        alternate = if (music) e.musicAlternate.value else e.alternate.value,
        invert = if (music) e.musicInvert.value else e.invert.value,
        flashCount = e.flashCount.value,
        background = if (music) e.musicBackground.value else e.background.value,
        backgroundLevel = if (music) e.musicBackgroundLevel.value else e.backgroundLevel.value,
    )

    /** What applying a preset still needs from the screen. */
    data class PresetResult(
        /** Music mode must be started by the activity (it may have to ask for the audio permission) ... */
        val startMusic: MusicInput.Source? = null,
        /** ... on these lamps. */
        val musicLamps: Set<Int> = emptySet(),
        /** Something to tell the user (e.g. the saved custom effect was deleted). */
        val message: String? = null,
    )

    /**
     * Bring back everything preset [n] holds, on all its lamps, whatever is selected now. Lamps it
     * does not hold (the grid was smaller then) keep doing what they do.
     */
    fun applyPreset(n: Int): PresetResult {
        val cfg = ctl.config.value
        val p = cfg.presets.getOrNull(n) ?: return PresetResult()
        val states = p.states.filterKeys { it < cfg.slots.size }
        if (states.isEmpty()) return PresetResult()

        var message: String? = null
        val runs = (listOf(p) + p.others).filter { r ->
            val fx = enumOrNull<Effect>(r.effect)
            when {
                fx == null || lampsOf(r, states).isEmpty() -> false
                fx == Effect.CUSTOM && customOf(r, cfg) == null -> {
                    message = "The custom effect of P${n + 1} was deleted: solid light only"
                    false
                }
                else -> true
            }
        }
        // The first effect becomes the selection's one, so the Effects sheet controls it.
        val main = runs.firstOrNull()
        val mainLamps = main?.let { lampsOf(it, states) }.orEmpty()
        val mainIsMusic = main?.effect == Effect.MUSIC.name
        val source = if (!mainIsMusic) null
        else enumOrNull<MusicInput.Source>(main.musicSource) ?: ctl.musicSource.value
        val listening = source != null && ctl.music.source.value == source && ctl.musicOn
        if (source != null) {
            ctl.setMusicSource(source)
            if (!listening && ctl.music.source.value != null) ctl.music.stop()
        }

        ctl.scope.launch {
            applying.withLock {
                // Effect settings first: effects read some of them only when they start.
                (main ?: p).settings?.let { setSelectionSettings(it, mainIsMusic) }
                if (main != null && mainIsMusic) {
                    MusicMode.ofName(main.musicMode)?.let(ctl::setMusicMode)
                    main.musicHitMs?.let(ctl::setMusicHitMs)
                }
                val driven = ctl.takeOver(states, p.offLamps intersect states.keys, keep = mainLamps)
                when (enumOrNull<Effect>(main?.effect)) {
                    null -> Unit
                    Effect.CUSTOM -> ctl.startCustom(customOf(main!!, cfg)!!, mainLamps)
                    Effect.MORSE -> {
                        main!!.morseWpm?.let(ctl::setMorseWpm)
                        ctl.setMorseRepeat(main.morseRepeat)
                        ctl.startMorse(main.morseText ?: "SOS", mainLamps)
                    }
                    // Not listening yet: the activity starts it. Already on these lamps: the new mode applies live.
                    Effect.MUSIC -> if (listening && !runsMusicOn(mainLamps)) ctl.startMusicEffect(mainLamps)
                    else -> ctl.startEffect(enumOrNull<Effect>(main!!.effect)!!, mainLamps)
                }
                runs.drop(1).forEach { startOther(it, lampsOf(it, states), cfg) }
                ctl.showSolid(driven - runs.flatMap { lampsOf(it, states) }.toSet())
            }
        }
        return PresetResult(startMusic = source.takeIf { !listening }, musicLamps = mainLamps, message = message)
    }

    private fun lampsOf(run: Preset, states: Map<Int, SlotState>): Set<Int> = run.runsOn intersect states.keys

    private fun customOf(run: Preset, cfg: AppConfig) = cfg.customEffects.firstOrNull { it.id == run.customId }

    private fun runsMusicOn(lamps: Set<Int>): Boolean =
        ctl.engine.plan?.let { it.effect == Effect.MUSIC && it.targets.map { t -> t.index }.toSet() == lamps } == true

    private fun setSelectionSettings(st: EffectSettings, music: Boolean) {
        val e = ctl.engine
        e.speed.value = st.speed
        e.mode.value = enumOrNull<EffectMode>(st.mode) ?: EffectMode.INDEPENDENT
        // Locked colour toggles keep their value, also for a preset.
        val bar = if (music) e.musicToggles else e.effectToggles
        bar.apply(ColorFlags(st.multicolor, st.alternate && !st.multicolor, st.invert, st.background))
        st.backgroundLevel?.let { (if (music) e.musicBackgroundLevel else e.backgroundLevel).value = it }
        e.flashCount.value = st.flashCount
    }

    /** Start [run], an effect that played next to the preset's main one, with the settings it had. */
    private fun startOther(run: Preset, lamps: Set<Int>, cfg: AppConfig) {
        val fx = enumOrNull<Effect>(run.effect) ?: return
        val targets = cfg.slots.filter { it.index in lamps }.map { EffectTarget(it.index, it.row, it.col) }
        ctl.fx.startOwn { e ->
            run.settings?.let { st ->
                e.speed.value = st.speed
                e.mode.value = enumOrNull<EffectMode>(st.mode) ?: EffectMode.INDEPENDENT
                val music = fx == Effect.MUSIC
                (if (music) e.musicMulticolor else e.multicolor).value = st.multicolor
                (if (music) e.musicAlternate else e.alternate).value = st.alternate
                (if (music) e.musicInvert else e.invert).value = st.invert
                (if (music) e.musicBackground else e.background).value = st.background
                st.backgroundLevel?.let { (if (music) e.musicBackgroundLevel else e.backgroundLevel).value = it }
                e.flashCount.value = st.flashCount
            }
            when (fx) {
                Effect.MUSIC -> {
                    MusicMode.ofName(run.musicMode)?.let { e.musicMode.value = it }
                    run.musicHitMs?.let { e.musicHitMs.value = it }
                    e.startMusic(ctl.musicFeed, targets, cfg.rows, cfg.cols)
                }
                Effect.MORSE -> {
                    run.morseWpm?.let { e.morseWpm.value = it }
                    e.morseRepeat.value = run.morseRepeat
                    e.startMorse(run.morseText ?: "SOS", targets, cfg.rows, cfg.cols)
                }
                else -> e.start(fx, targets, cfg.rows, cfg.cols, customOf(run, cfg))
            }
        }
    }

    /** Short name of what a preset runs, or null for solid light. */
    fun presetLabel(p: Preset, cfg: AppConfig = ctl.config.value): String? {
        val fx = enumOrNull<Effect>(p.effect) ?: return null
        val count = p.settings?.flashCount ?: ctl.engine.flashCount.value
        return when (fx) {
            Effect.CUSTOM -> cfg.customEffects.firstOrNull { it.id == p.customId }?.name ?: "deleted effect"
            Effect.MUSIC -> "MUSIC · " + (MusicMode.ofName(p.musicMode)?.title ?: "MUSIC")
            Effect.MORSE -> "MORSE " + (p.morseText ?: "")
            else -> fx.title(count)
        }
    }

    /** True when the app shows exactly what preset [p] holds (for the highlight on its tile). */
    fun presetActive(p: Preset): Boolean {
        val cfg = ctl.config.value
        val states = p.states.filterKeys { it < cfg.slots.size }
        if (states.isEmpty() || p.offLamps intersect states.keys != offNow(cfg) intersect states.keys) return false
        val statesMatch = states.all { (i, s) ->
            val c = ctl.stateOf(i)
            abs(c.color - s.color) < 0.5f && abs(c.brightness - s.brightness) < 0.5f
        }
        if (!statesMatch) return false
        // Every lamp of the preset runs what the preset says, or nothing.
        val runs = listOf(p) + p.others
        return states.keys.all { i ->
            val saved = runs.firstOrNull { i in it.runsOn }
            val e = ctl.fx.engineOf(i)
            val plan = e?.plan
            when {
                saved == null || plan == null -> saved == null && plan == null
                plan.effect.name != saved.effect -> false
                plan.effect == Effect.CUSTOM -> plan.custom?.id == saved.customId
                plan.effect == Effect.MUSIC -> saved.musicMode == null || e.musicMode.value == MusicMode.ofName(saved.musicMode)
                plan.effect == Effect.MORSE -> e.morseText.value == saved.morseText
                else -> true
            }
        }
    }
}
