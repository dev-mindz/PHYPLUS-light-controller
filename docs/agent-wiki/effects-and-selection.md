# Effects and selection: owner's rules

These are the owner's decisions. Do not change them without asking. Tests that pin them:
`LampEffectsTest`, `MusicTogglesTest`, `StopResponsiveTest`, `MorseStopTest`, `GridOrderTest`.

## Selection
- Effects, custom effects, music and Morse drive only the main-screen selection
  (`LightController.selection`; empty selection = all lamps). Pads always drive all lamps, and
  only take over on press.
- Power button switches only the selected lamps (per-lamp off set); with nothing selected all lamps. Never disabled.
- Starting an effect switches its lamps on (`LightController.startTargets`), so one press on power makes it dark.
- What runs = `LampEffects.shown` (`vm.running`, `runningTitle`, `runningCustomId`): the selection's effect or else
  one a lamp kept. UI never reads `engine.running` for this: that engine is idle after deselect + reselect.
- Sync ignores empty positions (`vm.syncable`). Effects, pads and previews do NOT: they always play on all of them.
- Colour/brightness: all selected lamps take the value of the FIRST-selected lamp. With nothing
  selected the sliders show the last selected lamp.
- A deselected lamp keeps its running effect (detached engine in `LampEffects`). Reselecting it
  sends nothing; the next app action goes to all selected lamps.
- Sync chip appears when selected lamps differ: lamps selected later take light + effect of the
  first-selected lamp.

## Stop and panic
- Stop ends all effects and stays on the current tab; UI updates instantly.
- Off / on quickly: the last tap wins. A start during the stop fade cuts that fade short.
- Panic = TRIPLE tap: always stops everything and resends solid to all lamps.
- Morse stop: no fade-up. Morse has its own "Lights off" option.

## Effect grid
- Order = `Effect` enum order: simple effects first, look-alikes side by side (on/off patterns,
  strobes, runners, fades, flicker), then every effect with Multicolor in its flags together, DEMO last.
  No headings or groups on screen (owner 2026-12-26). HW flash blinks at about 7 Hz in the preview only. Duplicates on the current grid + mode move to the
  end (owner 2026-12-16).
- Colour toggles (owner 2026-12-16): picking an effect / music mode sets Multicolor / Alternate /
  Invert / Background to its `ColorFlags`; hold a toggle = lock. A lock is HARD (owner 2026-12-16): no tap,
  effect, music mode or preset changes it; a tap only buzzes + shows a snackbar which toggle is locked
  (`ColorToggleBar.set` returns false). Effects with built-in two colours
  express them AS Multicolor (Cruise strobe, Dual tone, music Bass + hats), never hard-coded.
- Background (owner 2026-12-28, issue 13): dark becomes a glow in the opposite colour (100 - colour) of the lamp's last
  flash, at `backgroundLevel` (1..50, default 10) % of its CURRENT brightness. Done in `EffectsEngine.emit`, so every effect
  has it; fades cross over there without a jump. Off = frames exactly as before (golden). Lamps that never go below
  `DARK_LEVEL` stay as they are (`wentDark`; `forgetDark` when DEMO / Auto mix goes to its next effect). Never for HW flash,
  Morse, Pads. Effects and Music have their own toggle and level; both read live. `BackgroundTest`.
- NEVER REMOVE: an effect that does the same as another on the current grid + mode
  (`duplicateOf`, e.g. Sweep/Checker on 1x2, also in Synced) is drawn at 0.35 alpha but stays
  tappable. (It was wrongly removed once.)
- Sweep = snake over single lamps (2x2: 0,2,3,1), Synced = all lamps blink together; Pulse / Color shift = wave over all lamps.
- Effects, Music and Pads have separate toggles. Pads strobe = Rapid strobe rhythm.

## Presets (owner 2026-12-24)
- A preset is an exact copy: on/off, colour, brightness per lamp, and every running effect with its lamps and
  settings (`Preset.off`, `effectLamps`, `others`). Older presets have none of these: null = all on, effect on all.
- It works on all its lamps, whatever is selected; lamps it does not hold keep what they do.
- Its first effect becomes the selection's effect (Effects sheet controls it); the others run in own engines.
