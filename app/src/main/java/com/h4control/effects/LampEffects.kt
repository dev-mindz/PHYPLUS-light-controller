package com.h4control.effects

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/**
 * Every lamp can run its own effect.
 *
 * [lead] is the effect of the selected lamps: the Effects sheet and its settings control it.
 * A lamp that is deselected while it runs keeps that effect, with the settings it had, in a
 * detached engine. Selecting it again changes nothing until the next action in the app (which
 * starts on every selected lamp) or the Sync chip ([syncTo]).
 */
class LampEffects(
    private val scope: CoroutineScope,
    private val output: EffectOutput,
    private val clock: () -> Long = System::currentTimeMillis,
    private val log: (String) -> Unit = {},
) {
    val lead = EffectsEngine(scope, output, clock)

    private val detached = MutableStateFlow<List<EffectsEngine>>(emptyList())

    /** Live preview of every lamp: the selection's effect plus the effects other lamps kept. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val preview: StateFlow<Map<Int, PreviewFrame>> = detached.flatMapLatest { list ->
        combine((list + lead).map { it.preview }) { maps -> maps.fold(emptyMap<Int, PreviewFrame>()) { acc, m -> acc + m } }
    }.stateIn(scope, SharingStarted.Eagerly, emptyMap())

    /** Every effect that runs on some lamp. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val runningAll: StateFlow<Set<Effect>> = detached.flatMapLatest { list ->
        combine((list + lead).map { it.running }) { r -> r.filterNotNull().toSet() }
    }.stateIn(scope, SharingStarted.Eagerly, emptySet())

    /** A running effect as the app names it: effect, title and custom effect id of the same engine. */
    data class Shown(val effect: Effect, val title: String?, val customId: String?)

    /**
     * What the app names as running: the selection's effect, or else an effect a lamp kept on its
     * own (e.g. every lamp was deselected and selected again). The whole screen reads this one
     * state ([running], [runningTitle], [runningCustomId]), so no part can say something else.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val shown: StateFlow<Shown?> = detached.flatMapLatest { list ->
        val engines = listOf(lead) + list
        combine(engines.flatMap { listOf<StateFlow<Any?>>(it.running, it.runningTitle, it.runningCustomId) }) { v ->
            engines.indices.firstNotNullOfOrNull { i ->
                (v[3 * i] as Effect?)?.let { Shown(it, v[3 * i + 1] as String?, v[3 * i + 2] as String?) }
            }
        }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    val running: StateFlow<Effect?> = shown.map { it?.effect }.stateIn(scope, SharingStarted.Eagerly, null)
    val runningTitle: StateFlow<String?> = shown.map { it?.title }.stateIn(scope, SharingStarted.Eagerly, null)
    val runningCustomId: StateFlow<String?> = shown.map { it?.customId }.stateIn(scope, SharingStarted.Eagerly, null)

    /** True while some effect or the pads drive lamp [index]. */
    fun owns(index: Int): Boolean = lead.owns(index) || detached.value.any { it.owns(index) }

    /** Every engine that was told to run something, the selection's one first. */
    fun engines(): List<EffectsEngine> = (listOf(lead) + detached.value).filter { it.plan != null }

    /** The engine whose effect lamp [index] runs, or null for solid light. */
    fun engineOf(index: Int): EffectsEngine? =
        (listOf(lead) + detached.value).firstOrNull { e -> e.plan?.targets?.any { it.index == index } == true }

    /** The effect lamp [index] runs, or null for solid light. */
    fun effectOf(index: Int): Effect? = engineOf(index)?.plan?.effect

    /** 0 = solid light, otherwise one id per running effect (lamps with the same id run in step). */
    fun groupOf(index: Int): Int = engineOf(index)?.let { System.identityHashCode(it) } ?: 0

    /**
     * Before the selection's effect (re)starts on [targets]: lamps that leave it keep the old
     * effect in a detached engine, lamps that join it leave their detached engine.
     * @return the handOver flag for [EffectsEngine.start]
     */
    fun prepareLead(targets: List<EffectTarget>): Boolean {
        val idx = targets.map { it.index }.toSet()
        claim(idx)
        val leaving = lead.plan?.targets.orEmpty().filter { it.index !in idx }
        return detach(leaving)
    }

    /** The selection became [chosen]: selected lamps that leave keep the lead's effect on their own. */
    fun deselect(chosen: Set<Int>) {
        if (lead.padMode.value) return
        val p = lead.plan ?: return
        val leaving = p.targets.filter { it.index !in chosen }
        if (leaving.isEmpty()) return
        val stay = p.targets - leaving.toSet()
        val handOver = detach(leaving)
        if (stay.isEmpty()) {
            // Undispatched: takes its place in the lead's queue now, so it can never stop an effect started after it.
            scope.launch(start = CoroutineStart.UNDISPATCHED) { if (handOver) lead.stopHandOver() else lead.stop() }
        } else {
            lead.retarget(stay, handOver)
        }
    }

    /**
     * Sync: lamps [others] take over the effect of lamp [ref], which becomes the selection's effect.
     * @return the plan they now run, or null when [ref] shows solid light (the others then leave
     *   their effects; the caller sends them the light).
     */
    fun syncTo(ref: Int, others: List<EffectTarget>): EffectsEngine.Plan? {
        if (others.isEmpty() || lead.padMode.value) return null
        val refEngine = engineOf(ref)
        val p = refEngine?.plan
        val idx = others.map { it.index }.toSet()
        if (refEngine == null || p == null) {
            claim(idx)
            if (drop(lead, idx)) scope.launch { lead.stopHandOver() }
            return null
        }
        if (refEngine === lead && others.all { o -> p.targets.any { it.index == o.index } }) return p // already in step
        val t = (p.targets + others).distinctBy { it.index }.sortedBy { it.index }
        val handOver = prepareLead(t)
        if (refEngine !== lead) lead.copySettingsFrom(refEngine)
        lead.start(p.effect, t, p.rows, p.cols, p.custom, handOver)
        log("sync: lamps ${idx.map { it + 1 }} follow lamp ${ref + 1} (${p.effect})")
        return p
    }

    private fun detach(leaving: List<EffectTarget>): Boolean {
        val p = lead.plan ?: return false
        if (leaving.isEmpty() || lead.padMode.value) return false
        startOwn { e ->
            e.copySettingsFrom(lead)
            e.start(p.effect, leaving, p.rows, p.cols, p.custom)
        }
        log("lamps ${leaving.map { it.index + 1 }} keep ${p.effect} on their own")
        return true
    }

    /** An effect next to the selection's one, in an engine of its own; [start] sets it up and starts it. */
    fun startOwn(start: (EffectsEngine) -> Unit) {
        val e = EffectsEngine(scope, output, clock)
        start(e)
        detached.update { it + e }
        // A detached effect that ends by itself (Morse sent once) drops out of the list. An engine that
        // left the list some other way ends the wait too: one that stopped before its effect was seen
        // running would otherwise be waited for (and kept in memory) forever.
        scope.launch {
            val ended = launch {
                e.running.first { it != null }
                e.running.first { it == null }
                detached.update { it - e }
            }
            detached.first { e !in it }
            ended.cancel()
        }
    }

    /** Lamps [idx] leave whatever detached effect they run (another effect takes them over). */
    private fun claim(idx: Set<Int>) {
        detached.value.forEach { e -> if (drop(e, idx)) scope.launch { stopDropped(e) } }
    }

    /**
     * Lamps [idx] leave every effect they run (power off for part of the lamps). The effects go on
     * on their other lamps; the caller sends [idx] their new light.
     */
    suspend fun release(idx: Set<Int>) {
        if (lead.padMode.value) return
        (detached.value + lead).forEach { e -> if (drop(e, idx)) stopDropped(e) }
    }

    /** The last lamp left [e]: stop it and forget it (the lead stays). */
    private suspend fun stopDropped(e: EffectsEngine) {
        e.stopHandOver()
        detached.update { it - e }
    }

    /**
     * Lamps [idx] leave engine [e]: it goes on with its other lamps (they are handed over as they
     * are). @return true when no lamp is left, so the caller must stop it ([EffectsEngine.stopHandOver]).
     */
    private fun drop(e: EffectsEngine, idx: Set<Int>): Boolean {
        val p = e.plan ?: return false
        val rest = p.targets.filter { it.index !in idx }
        if (rest.size == p.targets.size) return false
        if (rest.isEmpty()) return true
        e.retarget(rest, handOver = true)
        return false
    }

    /** Stop every detached effect (the lamps fade back to their own light when [fade]). */
    suspend fun stopDetached(fade: Boolean) {
        val list = detached.value
        detached.value = emptyList()
        list.map { e -> scope.launch { e.stop(fade) } }.joinAll()
    }
}
