package com.h4control.effects

import com.h4control.util.enumOrNull

/**
 * A user-made effect: a list of blocks that is played top to bottom and then loops.
 * Stored as plain text (see [CustomCodec]) in the app's settings, so it survives app updates.
 */
data class CustomEffect(
    val id: String,
    val name: String,
    val steps: List<Step>,
)

/** Who a block talks to. */
sealed class Target {
    data object All : Target()
    data object Left : Target()
    data object Right : Target()
    data object Inner : Target()
    data object Outer : Target()
    data object Top : Target()
    data object Bottom : Target()
    data class Slot(val index: Int) : Target()
}

enum class StepType(val label: String) {
    FLASH("FLASH"),   // n × (on, off) at the effect speed; ends off
    ON("ON"),         // switch on and stay on
    OFF("OFF"),       // switch off
    WAIT("WAIT"),     // pause n ms
    COLOR("COLOR"),   // colour for the following ON / FLASH blocks (value 0–100, -1 = lamp's own)
}

data class Step(val type: StepType, val target: Target = Target.All, val value: Int = defaultValue(type)) {
    companion object {
        fun defaultValue(type: StepType) = when (type) {
            StepType.FLASH -> 3
            StepType.WAIT -> 500
            StepType.COLOR -> -1
            else -> 0
        }
    }
}

/** Colour choices offered for the COLOR block. */
val COLOR_CHOICES = listOf(-1 to "LAMP COLOUR", 100 to "WHITE", 50 to "MIX", 0 to "YELLOW")

/** WAIT choices in ms. */
val WAIT_CHOICES = listOf(50, 100, 150, 200, 250, 300, 400, 500, 750, 1000, 1500, 2000, 3000, 5000, 10000)

/**
 * Text format, one effect per line:  id <TAB> name <TAB> step,step,…
 * step = TYPE:TARGET:VALUE, target = A | L | R | I | O | T | B | S<index>.
 */
object CustomCodec {
    fun encode(list: List<CustomEffect>): String = list.joinToString("\n") { e ->
        val name = e.name.replace('\t', ' ').replace('\n', ' ')
        e.id + "\t" + name + "\t" + e.steps.joinToString(",") { s ->
            "${s.type.name}:${target(s.target)}:${s.value}"
        }
    }

    fun decode(text: String?): List<CustomEffect> {
        if (text.isNullOrBlank()) return emptyList()
        return text.lines().mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size < 2) return@mapNotNull null
            val steps = parts.getOrNull(2).orEmpty().split(',').filter { it.isNotBlank() }.mapNotNull { st ->
                val f = st.split(':')
                val type = enumOrNull<StepType>(f.getOrNull(0)) ?: return@mapNotNull null
                Step(type, parseTarget(f.getOrNull(1)), f.getOrNull(2)?.toIntOrNull() ?: Step.defaultValue(type))
            }
            CustomEffect(parts[0], parts[1], steps)
        }
    }

    private fun target(t: Target) = when (t) {
        Target.All -> "A"
        Target.Left -> "L"
        Target.Right -> "R"
        Target.Inner -> "I"
        Target.Outer -> "O"
        Target.Top -> "T"
        Target.Bottom -> "B"
        is Target.Slot -> "S${t.index}"
    }

    private fun parseTarget(s: String?): Target = when {
        s == "L" -> Target.Left
        s == "R" -> Target.Right
        s == "I" -> Target.Inner
        s == "O" -> Target.Outer
        s == "T" -> Target.Top
        s == "B" -> Target.Bottom
        s != null && s.startsWith("S") -> s.drop(1).toIntOrNull()?.let { Target.Slot(it) } ?: Target.All
        else -> Target.All
    }
}
