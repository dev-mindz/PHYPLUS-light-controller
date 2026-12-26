package com.h4control.ui

import androidx.compose.ui.graphics.vector.ImageVector
import com.h4control.effects.Effect
import com.h4control.effects.Glyph
import com.h4control.effects.MusicMode

/**
 * Material Symbols (rounded) for every effect and music mode. The app shows no emoji or text
 * glyphs as icons: M3 icons only, so they render the same on every phone font. Each effect / music
 * mode names its own [Glyph]; this only maps the glyph to its vector.
 */
val Glyph.vector: ImageVector
    get() = when (this) {
        Glyph.SWAP_HORIZ -> Sym.SwapHoriz
        Glyph.SWAP_VERT -> Sym.SwapVert
        Glyph.FLASH_ON -> Sym.FlashOn
        Glyph.LAYERS -> Sym.Layers
        Glyph.LINEAR_SCALE -> Sym.LinearScale
        Glyph.GRID_ON -> Sym.GridOn
        Glyph.VERTICAL_SPLIT -> Sym.VerticalSplit
        Glyph.AUTO_AWESOME -> Sym.AutoAwesome
        Glyph.BOLT -> Sym.Bolt
        Glyph.WAVES -> Sym.Waves
        Glyph.CONTRAST -> Sym.Contrast
        Glyph.SPEED -> Sym.Speed
        Glyph.MEMORY -> Sym.Memory
        Glyph.TUNE -> Sym.Tune
        Glyph.MUSIC_NOTE -> Sym.MusicNote
        Glyph.MORE_HORIZ -> Sym.MoreHoriz
        Glyph.EQUALIZER -> Sym.Equalizer
        Glyph.LIGHTBULB -> Sym.Lightbulb
        Glyph.CLOSE -> Sym.Close
        Glyph.REPEAT -> Sym.Repeat
        Glyph.OPEN_IN_FULL -> Sym.OpenInFull
        Glyph.FLARE -> Sym.Flare
        Glyph.WB_INCANDESCENT -> Sym.WbIncandescent
        Glyph.DOUBLE_ARROW -> Sym.DoubleArrow
        Glyph.PALETTE -> Sym.Palette
        Glyph.CASINO -> Sym.Casino
        Glyph.SPEAKER -> Sym.Speaker
        Glyph.ECG_HEART -> Sym.EcgHeart
        Glyph.SPORTS_BASKETBALL -> Sym.SportsBasketball
        Glyph.ALBUM -> Sym.Album
        Glyph.SHUFFLE -> Sym.Shuffle
        Glyph.BLUR_ON -> Sym.BlurOn
        Glyph.BUBBLE_CHART -> Sym.BubbleChart
        Glyph.CELEBRATION -> Sym.Celebration
        Glyph.ROCKET_LAUNCH -> Sym.RocketLaunch
        Glyph.STAIRS -> Sym.Stairs
        Glyph.AUTORENEW -> Sym.Autorenew
        Glyph.HUB -> Sym.Hub
        Glyph.SENSORS -> Sym.Sensors
        Glyph.GRADIENT -> Sym.Gradient
        Glyph.DEBLUR -> Sym.Deblur
        Glyph.FLUORESCENT -> Sym.Fluorescent
        Glyph.HIGHLIGHT -> Sym.Highlight
        Glyph.FLASHLIGHT_ON -> Sym.FlashlightOn
        Glyph.WB_TWILIGHT -> Sym.WbTwilight
        Glyph.LOCAL_FIRE_DEPARTMENT -> Sym.LocalFireDepartment
        Glyph.CANDLE -> Sym.Candle
        Glyph.HEAT -> Sym.Heat
        Glyph.VITAL_SIGNS -> Sym.VitalSigns
        Glyph.STEPPERS -> Sym.Steppers
        Glyph.TOLL -> Sym.Toll
        Glyph.ANIMATION -> Sym.Animation
        Glyph.STAR -> Sym.Star
        Glyph.FLIP -> Sym.Flip
        Glyph.SWAP_CALLS -> Sym.SwapCalls
        Glyph.AC_UNIT -> Sym.AcUnit
        Glyph.ALL_INCLUSIVE -> Sym.AllInclusive
        Glyph.BOMB -> Sym.Bomb
        Glyph.CYCLONE -> Sym.Cyclone
        Glyph.EXPLOSION -> Sym.Explosion
        Glyph.SIREN -> Sym.Siren
        Glyph.TARGET -> Sym.Target
        Glyph.THUNDERSTORM -> Sym.Thunderstorm
        Glyph.TIMER -> Sym.Timer
        Glyph.TORNADO -> Sym.Tornado
        Glyph.TRAFFIC -> Sym.Traffic
        Glyph.SUNNY -> Sym.Sunny
        Glyph.DIAMOND -> Sym.Diamond
        Glyph.GRAIN -> Sym.Grain
        Glyph.TRENDING_UP -> Sym.TrendingUp
        Glyph.POKER_CHIP -> Sym.PokerChip
        Glyph.LOOKS_TWO -> Sym.LooksTwo
        Glyph.TONALITY -> Sym.Tonality
    }

val Effect.icon: ImageVector get() = spec.glyph.vector

val MusicMode.icon: ImageVector get() = glyph.vector
