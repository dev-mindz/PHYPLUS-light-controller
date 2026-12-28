# Writing a BeamCtl light effect

This guide is everything you need to write a new light effect for BeamCtl, an app that animates
LED headlight bulbs. You write **one Kotlin file**. It is dropped into the app's effect folder and
the app is rebuilt. The effect then shows up as a tile and works with every option. You never
need any other file, and you never need to know how the app talks to the lamps.

Start from [TEMPLATE.kt](TEMPLATE.kt). The two shipped examples are
`app/src/main/java/com/h4control/effects/builtin/Chase.kt` and `RandomFlash.kt`.

## 1. What the lamps can do

> **Colour = one number on a continuous scale from warm yellow to cool white.** The lamps have no
> RGB: no red, green, blue, purple or any other hue. But they are not limited to two colours
> either: every value in between is a real colour the lamp shows (a smooth warm-to-cool mix).

- **Colour** is a `Float` from `0f` to `100f`: `0f` = warm yellow (3000 K), `100f` = cool white
  (6000 K), and **every value in between** is a mix of the two: `25f` is warm, `50f` neutral,
  `75f` cool, and `37.5f` is just as valid. Colour fades (yellow to white and back) are smooth.
  The constants `YELLOW` (0f) and `WHITE` (100f) mark the two ends.
- **Level** (brightness) is a number from `0f` (off) to `100f` (full). It is a percentage *of
  the lamp's own brightness*, which the user sets. Your 100 % on a lamp the user dimmed to 50 %
  gives 50 %.
- Each lamp has its **own colour** (the user's colour setting). `on()` uses that colour.
- Lamps cannot take changes faster than every **30 ms**. A shorter `wait()` is stretched to 30 ms.

## 2. The grid

The user's lamps sit in a grid of `rows` × `cols`: 1×1, 1×2 (two headlights), 2×1, 2×2
(headlights + fog lights), 1×4, 2×3, 3×3 and so on. Lamp `index = row * cols + col`; row 0 is
the top and col 0 the left.

- `lamps` holds the lamps this effect drives. The user may have selected only some of them, so
  **never assume the grid is full** and never invent lamps. Only light what is in `lamps`.
- `left` / `right`: the two halves, by column. A 1-column grid splits top / bottom. With an odd
  column count the middle column belongs to `left`.
- **Per light / Synced**: the user picks one of the two modes. In **Synced** mode every lamp must
  do exactly the same thing at the same time. **The app does this for you**: in Synced mode your
  effect sees a single lamp on a 1×1 grid (`lamps` has one lamp, `right` is empty), and
  everything you do to that lamp is copied to every real lamp. Write nothing special for it and
  do not branch on `synced`. Just make sure your effect looks good on 1×1 (it blinks, pulses
  or flashes in place), because that is what Synced looks like on every grid.
- Your effect must look sensible on **every** size, including a single lamp (1×1), where
  `right` is empty. `lamps.random(random)` on one lamp is fine. A loop over an empty list does
  nothing, and that is fine too.

## 3. The file

```kotlin
package com.h4control.effects.builtin

import com.h4control.effects.*

/** One line: what it looks like. */
internal object SideBurst : LightEffect(
    title = "SIDE BURST",
    subtitle = "Bursts, side by side",
    glyph = Glyph.FLIP,
    order = 300,
    usesFlashCount = true,
) {
    override suspend fun Lights.play() {
        forever {
            for (side in listOf(left, right)) {
                if (side.isEmpty()) continue
                repeat(flashCount) {
                    on(side); wait(flash)
                    off(side); wait(flash)
                }
                wait(half)
            }
        }
    }
}
```

Rules for the file:

| Rule | Why |
|---|---|
| File name = object name + `.kt` (`SideBurst.kt`). Package `com.h4control.effects.builtin`, import `com.h4control.effects.*`. | The build finds effects by this shape. |
| `internal object Name : LightEffect(...)`, on one line like above. | The build scans for exactly this. |
| Object name in PascalCase, unique, never renamed once released. | It becomes the permanent id (`SideBurst` → `SIDE_BURST`); saved presets use it. |
| `order = <plain number>` (like `order = 300`), not a constant or a calculation. | The build reads it as text. |
| Use only what this guide lists: `Lights`, `Lamp`, `Glyph`, `ColorFlags`, `YELLOW`, `WHITE`, Kotlin's standard library and `kotlin.math`. | The same file also runs in a web preview. **No `java.*`, no Android, no threads, no `delay()`, no `System` time, no `Thread.sleep`, no I/O, no global mutable state.** |
| Only `wait()` lets time pass. | It is how the app keeps time, pauses, changes speed and stops. |

## 4. The effect's settings (constructor)

| Parameter | Required | Meaning |
|---|---|---|
| `title` | yes | Tile title. UPPER CASE, at most 14 characters, unique. `#` is replaced by the flash count (`"#x BURST"` → `"3x BURST"`); the only lower case allowed is `x` right after `#`. |
| `subtitle` | yes | One short line, at most 26 characters (`#` works here too). |
| `glyph` | yes | Tile icon, a free one from the list in §8. |
| `order` | no (500) | Tile position, 1–899, lower = earlier (DEMO is 900). Put it next to the effects it looks like: 10–99 on/off patterns, 100–199 strobes, 200–299 runners, 300–399 fades, 400–499 flicker. With `ColorFlags(multicolor = true)`: 510–599 simple, 600–699 runners, 700–749 random flashes, 750–809 build-up and bang, 810–899 soft glows. |
| `flags` | no | `ColorFlags(multicolor = true)` or `ColorFlags(alternate = true)`, and/or `invert = true`, `background = true`: the colour toggles this effect is built around. See §6. |
| `usesFlashCount` | no (false) | true if you read `flashCount`: changing it restarts the effect. |
| `blendInMs` | no (0) | Soft effects (fades): glide in from what the lamps showed before over this many ms (700 is typical). Strobes: leave 0. |
| `invertible` | no (true) | false: the Invert toggle does nothing for this effect. Use it for effects that keep every lamp lit all the time (a pure colour fade), which Invert would make dark. |
| `demoMs` | no (5000) | How long the DEMO tile shows this effect; `null` keeps it out of the DEMO. |

## 5. The API (`Lights`, the receiver of `play()`)

**Lamps and grid**

| Name | Type | Meaning |
|---|---|---|
| `lamps` | `List<Lamp>` | The lamps to drive. `Lamp` has `index`, `row`, `col`. One lamp in Synced mode. |
| `rows`, `cols` | `Int` | Grid size (1×1 in Synced mode). |
| `synced` | `Boolean` | Synced mode (§2). Informational only: the app already handles it. |
| `left`, `right` | `List<Lamp>` | The halves (§2). |
| `side(lamp)` | `Int` | 0 = left, 1 = right. |
| `row(r)`, `column(c)` | `List<Lamp>` | The lamps of one row / column (may be empty). |
| `path` | `List<Lamp>` | Every lamp once, in a snake from left to right (down the 1st column, up the 2nd …). For runners and Knight Rider sweeps. |
| `rings` | `List<List<Lamp>>` | Lamps grouped by distance from the vertical centre line, innermost first. |
| `waveOffset(lamp)` | `Double` | 0 … 2π, spread along `path`. Add it to a phase for waves. |

**Timing and options** (read them live, inside the loop: the user can change them while it runs)

| Name | Type | Meaning |
|---|---|---|
| `half` | `Long` ms | The basic beat: half an on/off cycle at the current speed. About 750 ms at the slowest, 120 by default, 40 at the fastest. |
| `flash` | `Long` ms | One strobe flash at the current speed (30–400 ms). |
| `flashCount` | `Int` | "Flashes per burst" (1–10). Set `usesFlashCount = true` when you use it. |
| `multicolor`, `alternate` | `Boolean` | The colour toggles (§6). Read them only if you choose colours yourself. |
| `round` | `Int` | Counts the passes of `forever`. |
| `nextRound()` | | Adds 1 to `round` (`forever` does this for you). |
| `now` | `Long` ms | Time since the effect started. |
| `random` | `kotlin.random.Random` | Use this for randomness, never `Random.Default` or `Math.random()`. Every start in the app is different; tests and the effect tester fix the seed, so a run can be replayed. |
| `colorOf(lamp)` | `Float` | The lamp's own colour, 0 … 100. |

**Light and time**

| Call | Meaning |
|---|---|
| `on(lamps, level = 100f)` / `on(lamp, level)` | Light in the lamp's own colour, with Multicolor / Alternate / Invert applied for you. |
| `off(lamps)` / `off(lamp)` / `allOff()` | Dark (Invert makes it full). |
| `paint(lamp or lamps, color, level = 100f)` | Light in exactly this colour, any value 0 (yellow) … 100 (white), in-between values included. Multicolor and Alternate are **not** applied (you chose the colour). Invert still is. |
| `suspend wait(ms)` | Hold what the lamps show for `ms` (at least 30). The only way time passes. |
| `suspend forever { … }` | Repeat the block until the effect is stopped, adding 1 to `round` after each pass. Your `play()` should be one `forever`. |

A lamp keeps what you last told it until you change it. Values outside 0–100 are clamped.

## 6. Colour toggles: Multicolor, Alternate, Invert, Background

Above the tiles the user has four toggles. You do not implement them: `on()` / `off()` apply
them.

- **Multicolor**: each time a lamp goes from off to on, it takes the other colour of white /
  yellow. Strobes become white-yellow-white.
- **Alternate**: every lamp lit with `on()` takes the colour of the round: yellow on even
  `round`, white on odd. Multicolor and Alternate are never on together.
- **Invert**: every level is flipped (100 − level). Off becomes full and on becomes dark.
- **Background**: where your effect makes a lamp dark, it glows in the opposite colour of its last flash
  (1–50 % of its own brightness, the user's slider). The app does this after your effect, also for `paint()`; fades run
  over into the glow. A lamp that never drops below 3 % has no background, so nothing changes there.

`flags` are the effect's **defaults**. When the user picks your effect, every toggle the user
has not locked switches to your flags (all off if you give none). A locked toggle keeps its
value, so **your effect must look right with any combination**. Never hard-code white / yellow
when Multicolor is off. A two-colour effect should set `flags = ColorFlags(multicolor = true)`
and either let `on()` do it or, with `paint()`, use its own colours only when `multicolor` is
true:

```kotlin
val c = when {
    multicolor -> if (round % 2 == 0) WHITE else YELLOW   // your own two-colour idea
    alternate -> if (round % 2 == 0) YELLOW else WHITE
    else -> colorOf(lamp)                                  // toggles off: the lamp's own colour
}
paint(lamp, c)
```

## 7. Look-alike effects (greyed tiles)

On small grids two effects can look the same. On 1×2, for example, a runner and Wig-wag are
both "left, right, left …". The app finds this **by itself**: it plays your effect on a
simulated grid and compares the on/off sequence with the effects before it in `order`. A
look-alike is drawn greyed out (it stays usable). You write nothing for this. It only matches
effects that switch lamps fully on/off exactly on `wait(half)` steps. Fades, strobes and random
effects never count as look-alikes.

## 8. Icons (`glyph`)

Every effect has its **own** icon: no two tiles share one. The names are Material Symbols names
(look them up in lower case on [fonts.google.com/icons](https://fonts.google.com/icons)). Pick one that
fits from the **free** list:

`REPEAT`, `CELEBRATION`, `SENSORS`, `DEBLUR`, `FLASHLIGHT_ON`, `SPORTS_BASKETBALL`,
`ANIMATION`, `FLIP`, `SWAP_CALLS`, `TORNADO`, `TRAFFIC`,
`DIAMOND`, `GRAIN`.

Already in use by an effect or a music mode, so do not pick these:

`SWAP_HORIZ`, `SWAP_VERT`, `FLASH_ON`, `LAYERS`, `LINEAR_SCALE`, `GRID_ON`, `VERTICAL_SPLIT`,
`AUTO_AWESOME`, `BOLT`, `WAVES`, `CONTRAST`, `SPEED`, `MEMORY`, `TUNE`, `MUSIC_NOTE`,
`MORE_HORIZ`, `EQUALIZER`, `CLOSE`, `OPEN_IN_FULL`, `FLARE`, `WB_INCANDESCENT`, `DOUBLE_ARROW`,
`PALETTE`, `CASINO`, `SPEAKER`, `ECG_HEART`, `ALBUM`, `VITAL_SIGNS`,
`BLUR_ON`, `CYCLONE`, `TOLL`, `GRADIENT`, `ALL_INCLUSIVE`, `STAIRS`, `CANDLE`, `HIGHLIGHT`,
`TRENDING_UP`, `BOMB`, `TIMER`, `ROCKET_LAUNCH`, `HEAT`, `TARGET`, `HUB`, `LIGHTBULB`, `SIREN`,
`THUNDERSTORM`, `AC_UNIT`, `SHUFFLE`, `FLUORESCENT`, `LOCAL_FIRE_DEPARTMENT`, `BUBBLE_CHART`,
`WB_TWILIGHT`, `AUTORENEW`, `STEPPERS`, `STAR`, `EXPLOSION`, `SUNNY`, `POKER_CHIP`, `LOOKS_TWO`, `TONALITY`.

An effect can only use an icon that is built into the app, so no other values work. That is not a
limit of the design: if a better one exists in the Material Symbols library, use a free one in the
file and name the symbol you would like next to it when you hand the file in. Adding it to the app
takes three lines (`Glyph` in `EffectSpec.kt`, `ui/BeamIcons.kt`, `ui/Symbols.kt`).

## 9. Checks every effect must pass

The build's tests play every effect on 1×1, 1×2, 2×1, 2×2, 1×4, 2×3 and 3×3, in normal and
Synced mode, with each colour toggle, at slow / default / fast speed, and on a partial
selection. An effect fails when it:

- throws an error, or loops without `wait()` (the app would freeze);
- never lights a lamp within 3 seconds;
- drives a lamp outside `lamps`;
- in Synced mode, makes one lamp do something different from the others;
- changes one lamp faster than every 30 ms;
- does not stop cleanly;
- has a title that is not UPPER CASE, longer than 14 characters or the same as another title,
  a subtitle longer than 26 characters, an icon another tile already has, or an `order` outside 1–899.

The failing check names your effect and the case, for example
`SIDE_BURST on 1x1 SYNCHRONIZED [invert] speed 1.0: never lit a lamp`.

## 10. More examples

Knight Rider (bounces along `path`; becomes a look-alike of Wig-wag on 1×2, which is fine):

```kotlin
override suspend fun Lights.play() {
    val order = path.indices.toList() + (path.size - 2 downTo 1).toList()
    forever {
        for (i in order) {
            allOff(); on(path[i]); wait(half)
            if (path.size == 1) { allOff(); wait(half) }  // one lamp (or Synced): blink
        }
    }
}
```

Breathing wave (soft: `blendInMs = 700L`; needs `import kotlin.math.PI` and `kotlin.math.cos`):

```kotlin
override suspend fun Lights.play() {
    var phase = 0.0
    forever {
        lamps.forEach { on(it, (50 + 50 * cos(phase + waveOffset(it))).toFloat()) }
        phase += 2 * PI * 40 / (half * 6)   // one breath = 6 beats
        wait(40)
    }
}
```

Colour sweep (every lamp slides through the whole yellow → white range and back, as a wave;
soft: `blendInMs = 700L`, `invertible = false`; needs `kotlin.math.PI` and `kotlin.math.cos`):

```kotlin
override suspend fun Lights.play() {
    var phase = 0.0
    forever {
        lamps.forEach { paint(it, (50 + 50 * cos(phase + waveOffset(it))).toFloat()) }
        phase += 2 * PI * 40 / (half * 8)
        wait(40)
    }
}
```

Centre out (inner lamps, then outer):

```kotlin
override suspend fun Lights.play() {
    forever {
        for (ring in rings) { allOff(); on(ring); wait(half) }
    }
}
```

## 11. Checklist before handing in the file

1. One file, `Name.kt`, holding `internal object Name : LightEffect(` with the package and import above.
2. Colours are numbers 0 (yellow) … 100 (white), in-between values included; no RGB anywhere.
3. Title UPPER CASE (≤ 14), subtitle ≤ 26, a free glyph from §8, `order` a plain number between 1 and 899 (see §4).
4. `play()` is a `forever { … }` with at least one `wait()` in every path through it.
5. Only lamps from `lamps`, `left`, `right`, `row()`, `column()`, `path` and `rings` are lit.
6. It works on 1×1 (that is also how it looks in Synced mode), with every toggle and at every speed.
7. No `java.*`, Android, threads, `delay`, system time or global state.
