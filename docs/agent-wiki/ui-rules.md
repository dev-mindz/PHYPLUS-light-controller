# UI rules (Material 3)

Owner's styling decisions. Skill: `.claude/skills/material-3/`. Audit status: `docs/MD3_AUDIT.md`.

- Amber is the default accent; a custom accent can be picked in Settings > Appearance.
- Light and dark (owner 2026-12-26): every colour is in `ui/Theme.kt`, for both themes. A role Material has not:
  add it to `ExtraColors` and expose it in `H4`. `ThemeColorsTest` fails on a colour value anywhere else and checks
  the contrast of the light scheme with every accent.
  - Accent as a fill (chosen, running, filled button) = `H4.AccentFill` / `accentButtonColors()`, never `primary`: in the
    light theme `primary` is the accent darkened until it can be read as text, and the plain text colour for yellow and
    orange (owner 2026-12-27: no brown). White light (blue) runs straight into yellow in one smooth curve
    (`lampScale`), never through white or beige and never with a visible edge. Lines, tab indicator, slider thumb, switch (`accentSwitchColors`) and progress too.
  - Lamp light in the light theme (owner 2026-12-27: no dark-theme colours in it). Preview dots: a grey pill darker than
    the card, dots without light a lighter grey (`H4.LampPill`, `LampOff`). Music bars: `H4.lampTrack`, no line,
    white light in `H4.WhiteFill` (the blue of 100% white on the main screen). "Now" dot: thin grey line (`lampEdge`). Bulb on a tile: a line in the text colour (`H4.BulbLine`), no circle behind it. Lit
    preset: `H4.lampFill`, no rim. Tiles: `H4.selectedLamp` / `litPad`, icons: `H4.lampInk`. The dark theme is unchanged.
    Struck-through bulb: solid grey, see-through grey turns beige on yellow. "Connecting" dot: clear orange, its text the normal muted colour.
  - Dimmer or softer = mixed with white, never with the cool grey surfaces or black: that makes yellow brown or olive.
    Same for the second accent tint (`secondaryContainer`, `tonal`). Yellow is never darkened to be read as text.
  - Dark app on a phone in light mode: `StatusBarShade` (`ui/SystemBars.kt`), a smoky white that fades into the app behind
    the dark status bar icons. The owner's wish; not a hard bar. It ends softly just below the status bar, never over the title row (2026-12-27). A new full-screen dialog window calls `applyDialogBars`.
  - The first frame waits for the stored theme (`holdFirstFrame`), and the screens are only built after it is
    set (`colorsSet`): M3 buttons and the top bar animate from the colour they were first built with. `uiMode` is in `configChanges`: no restart.
- Flat M3 fills: no glows, no gradients (except `StatusBarShade` and the hold sliders).
- No emoji or unicode glyphs as icons: Material Symbols Rounded via `Sym.X` in `ui/Symbols.kt`
  (built from google/material-design-icons path data; check each file's viewport).
- What starts something also stops it (owner 2026-12-23): `PlayStopButton` is quiet while off and the accent
  colour while it runs. The red Stop stays on every tab. SOS keeps its red (emergency), a second tap stops it.
- Every effect and music mode has its own icon (`EffectConformanceTest` checks it). Free ones: `Glyph`, listed
  in `docs/effects/EFFECT_AUTHORING.md` chapter 8.
- Accent colour for chips; lamp colour for selected lamp tiles.
- Help texts, tile subtitles and gesture hints only show with Debug mode on (`LocalShowHints`);
  errors/status always show. Gesture tips = one-time dialog.
- Choice rows = connected button groups (`BeamToggleGroup`); tile grids = standard button groups.
- Lamp preview card (88 dp, 76 dp in landscape) pinned at the top of every tab.
- Portrait, Effects and Music (owner 2026-12-26): the colour toggles are pinned under the preview
  (`SheetTab.Pinned`) and the other settings fold away in a `SettingsPanel` below them (`SheetTab.panel`), closed at
  first, state per tab in `MainViewModel.openPanels`. Open, it leaves a row of tiles free and scrolls inside when
  there is no room; under 480 dp (split screen) all of it scrolls with the list. Landscape keeps its two panes.
- Effects and Music toggles (owner 2026-12-28): four icons on one row, no names (`BeamToggleGroup(iconOnly)`); TalkBack reads
  the name, a lock shows next to the icon. Pads keep names. "Background opacity" is in the drop-down (portrait); in landscape
  speed and background are one line each (`SliderRow`). Lower than an S9: the row shows only while Background is on (Effects)
  or sits with the other sliders (Music).
- Auto mix (Music): its tile names the effect that plays now, and that effect's own tile gets a 2 dp accent outline.
- Scroll divider under the pinned part: full width, edge to edge like the tab row line (owner 2026-12-23). In landscape
  it starts at the right pane. Music sliders in order: Sensitivity, Hit length, Sync delay.
- Same line under the title bar (or Debug's tabs) of Settings, Debug and the effect editor: `ScrollEdge(scroll)`
  in `Design.kt`, only visible once scrolled.
- Chips are round (`CircleShape`), - / + come from `BeamStepper` (grey outline, faded at the limit), a locked
  control fades as a whole (alpha before the background) and its section title fades with it (`SectionHeader(enabled)`). Side margin 16 dp (`Space.Screen`), also in landscape.
- Chosen = accent (`primary` / `onPrimary`), not chosen = white text (`onSurface`), never a tonal tint; a start
  button gets the accent only while it runs (owner 2026-12-24). `ChoiceChip`, `BeamToggleGroup`, `RunButton`.
- What you see ends on the margin line, not the invisible padding: `textOnStartEdge` / `textOnEndEdge` for text
  buttons. Wrapping chips or small buttons: `ChipFlow` (8 dp across and down). Outlined: `BeamOutlinedButton`.
  Every outlined chip and button has the `outline` colour, never M3's default `outlineVariant` (owner 2026-12-27); the Scan chip on the main
  screen has its own.
- Pencils: 18 dp, 15 dp from the tile's edge, on the main screen and in Settings.
- The Debug screen is open exactly when `debugOpen` is true; whatever turns Debug off in there closes it too.
- UI text says "Color", never "Colour" (owner 2026-12-23). Status text is a dot + plain text, not a pill.
- Text on an accent or lamp colour: `contentColorOn` (highest contrast; black on every accent preset).
- Main screen order: presets, colour temp, brightness. Names in sentence case.
- Main screen lock: only the lock icon (hold 3 s), "On" / "Locked" is status text. The power button always
  works, also while locked (owner 2026-12-23: safety); triple-tap panic does too. Locked: Effects cannot be opened
  in any way (also not with a second finger while the lock is held) and Stop is grey, the effect goes on; names and
  pencils on the tiles are hidden (owner 2026-12-24). Open padlock = unlocked. The lock stays in the middle of
  every grid, with elevation level 3. A disabled control uses `absorbTaps`, so it never counts for the triple tap. One lamp: lock icon in the
  tile's corner.
- Hold sliders keep their gradients and direction (100% / white on the left). Colour: the bar is cut away
  around the number. Brightness: number black over light, white over dark.
- Landscape must fit without scrolling (checked in `ScreenshotTest.landscapeFits*`: S9 and a 336 dp
  high window). Main: "now" card top left, title bar in the right pane. Effects settings pick their gaps
  from `LocalSettingsRoom`.
- Landscape = two panes (no portrait lock). Max content width 640 dp. 48 dp touch targets.
- Main-screen bulb: solid light (and a glide to it) lights it only when the lamp is connected (`LinkState.READY`).
  A running effect or pad (`previewOf`) plays on EVERY tile and preview dot, whatever is connected, also on
  empty positions (owner 2026-12-24: everything can always be used and previewed; goes above the bulb rule).
  Pinned by `ScreenshotTest.everythingPlays*`.
- Settings bottom: Debug switch keeps its screen position when hint texts appear (scroll is
  corrected, measured with `positionInRoot`: `boundsInRoot` is 0 off screen); "Debug screen" / "Test sequence" buttons under it, only while Debug mode
  is on (#9); version line + "Source" opens the repo.
- Settings mapping tiles with 3+ columns: no pencil. Hold = rename, hold + drag = swap; a still release arrives
  as the tile's click, a trembling one as the end of the drag.
- Lamp tiles narrower than 136 dp (3+ columns): no edit pencil (hold = rename). Tiles lower than
  132 dp (2+ rows): smaller bulb, one-line name that auto-shrinks, no "Not assigned" line. Lower
  than 88 dp (landscape, 2+ rows): bulb and name side by side. 4x4: no percentage; below 40 dp only dot + name.
- Lamp names: shrink to 10 sp, then cut in the middle (`TileName`). Pencil: 18 dp, 15 dp from the tile's edge.
- Hold sliders: number in `HoldSliderValueStyle` (16 sp bold, owner 2026-12-24).
- What must survive turning the phone lives above the portrait / landscape split (`PresetRowMemory`).
- Messages = M3 snackbars, dark in both themes (`H4.Snackbar`; owner 2026-12-23), never Toasts: `LocalSnackbar.current.show(text)` (`ui/Snackbars.kt`). The
  sheet and the effect editor are windows of their own, so each has a `BeamSnackbarHost`; a new
  full-window layer needs one too. On the main screen they lie over the Effects button (owner 2026-12-24: never
  over brightness), in the sheet above Stop. 16 dp margin, 16 dp corners, 56 dp high, a tap dismisses
  and on the main screen also reaches the button underneath (`tapThrough`, `shareTouches`).
- Sliders keep the M3 Expressive shape. Custom colours (accent dialog) paint a gradient through the
  default `SliderDefaults.Track` as a mask; never replace the thumb or track shape.
- Main screen: `live` / `preview` / `fading` change many times a second. Read them only in the part
  that shows them (lambda parameters, `derivedStateOf`), never at the top of `MainScreen`.
