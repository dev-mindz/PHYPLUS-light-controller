# Changelog

## Unreleased
- New: Background, the fourth button next to Multicolor, Alternate and Invert, on Effects and on Music (each its own).
  Between the flashes a lamp glows softly in the opposite color instead of going dark: a white flash gets a yellow glow.
  "Background opacity" sets how bright, 1 to 50% of the brightness your lamps have now (10% at lamps on 25% = 2.5%).
  With Multicolor it is the opposite of the lamp's last flash. HW flash, Morse and Pads do not have it, and effects
  that never go dark do not change. Off by default; presets remember it.
- The four buttons are icons without names, on one row. Hold one to lock it, as before: then a small lock shows next to its icon.
- Phone on its side: the effect speed is one line, with the background slider under it.
- Debug log, crash report and test report: the PIN and the full Bluetooth address of your lamps are no longer in them,
  so you can share them. Did you save or share one with an older version? The PIN of a locked Kingto lamp can be in there.
- A lamp that was wrongly remembered as a MAX lamp is recognised as a normal one the next time it connects.
- Searching for lamps: the list holds at most 100 devices, the strongest ones, so it stays fast in a busy place.
- Updates: the download stops when the file is larger than GitHub said, and very long release notes no longer slow down Settings.
- Small safety fixes: a lamp that keeps asking for its PIN gets a few answers, not endless ones, and the name
  of a Bluetooth device can no longer add lines to the log.
- Developers: a release can only be made from main.
- Developers: releases only contain the APK. The app bundle (.aab) for the Play Store is made by hand (see README).

## 0.22
**Does BeamCtl itself offer you this version? Just update. Do not uninstall anything: your lamps and settings stay.**

- New: light mode, 24 new effects, eight new music effects, presets that are an exact copy, and updates from the app itself.
- Not tested on real lamps or with music in a car yet: the newest work (light mode, the new effects, the new music
  effects). It was tested on a phone and with automatic tests. Kingto lamps are still experimental.

### Only if you still have 0.21 or older
Not for you if BeamCtl itself offered this version. The app id changed from `com.h4control` to `com.devmindz.beamctl` to
get ready for the Play Store, so 0.22 cannot update 0.21: it installs as a new app next to it, without your lamps and
settings. Do this once:
1. Note down the presets and custom effects you want to keep.
2. Uninstall the old BeamCtl. Android does not require it, but otherwise you have two BeamCtl apps.
3. Using Obtainium? Remove BeamCtl there and add it again. Otherwise install the APK from this page.
4. Open the new BeamCtl and add your lamps again.

Later versions update normally again, from now on also from the app itself.

### All changes
- Light mode. Settings > Appearance > Theme: System (follows your phone), Light or Dark. It switches at once, also while
  an effect runs, and works with every accent color. Lamps have a thin line around them and the preview a grey pill, so yellow,
  white and off stay easy to tell apart. Dark looks the same as before.
- Dark app on a phone in light mode: the black icons in the status bar are readable. Behind them is a smoky white that
  fades softly into the app.
- Settings: BeamCtl updates itself. The new Updates part at the bottom shows if there is a newer version and what is new
  in it, downloads it and starts Android's installer. Your lamps and settings stay. When you open the app it looks for a
  new version, at most once a day (can be turned off), and tells you with a message, a notification and a dot on the gear.
  "Later" keeps it quiet until the next version. When it cannot reach GitHub, it says that a VPN or ad blocker can be the cause.
- Settings: "Test versions" also offers the builds that are still being tested, after a warning. Off by default.
- The app now has internet access, only for this: it asks GitHub for the list of versions and downloads the APK. Nothing
  about you or your lamps is sent.
- Effects and Music, phone upright: Multicolor / Alternate / Invert stay in view under the preview while you scroll.
  The settings under them (flashes, per light / synced, speed; for Music sensitivity, hit length, sync delay) fold
  away behind an arrow; the closed row shows the current values. Landscape looks the same as before.
- Effects, Pads and Music, phone upright: the gaps above and below the row of buttons under the preview are equal.
- Music: eight new effects. Glow, Beat chase, Beat roulette, Hat sparkle, Double hit, Drop, Color fade and Auto mix,
  which plays all the others in a random order and shows which one is on. Drop dims the lamps in a break and strobes
  when the bass comes back. Bounce is gone: Beat chase does the same on two lamps, and presets with Bounce use it.
- Smaller on the phone: about 5 MB less once Android has optimised the app (17 to 12 MB on an Android 10 emulator).
  The download itself grows from 2 to 3.3 MB: the code is no longer packed, so the phone keeps one copy instead of two.
- Lighter Bluetooth log: running effects make less work and memory, and it no longer updates while the app is in the
  background. Commands no longer pile up for a lamp that is not connected.
- Presets are an exact copy: on or off per lamp, and which effect runs on which lamp (also several effects at
  once). A preset works on all its lamps, whatever is selected. Presets saved earlier still load.
- Presets: the "Save preset" dialog and the color of the tapped preset stay when you turn the phone.
- Lock: Effects can no longer be opened while the app is locked, not even with a second finger on the lock,
  and Stop is grey too. A running effect goes on; the power button and the triple tap still work.
- Lock: the padlock is open while the app is unlocked and has a shadow. Locked, the names and pencils of the
  lamps are hidden.
- Greyed-out buttons catch their taps, so they no longer count for the triple-tap reset.
- Starting an effect while the lights are off switches them on in the app too, so one press on power makes it dark.
- With no lamp selected the power button works on all lamps (it did nothing).
- The "now" card and the effect tiles always agree with the Effects button about what runs.
- Main screen: the button at the bottom reads "Wig-wag · Open" or "SOS · Open"; "Open" is never cut off.
- Main screen: 4x4 fits. The tiles show dot, bulb and name, in landscape only dot and name.
- Main screen: long lamp names are shortened in the middle. The percentage on a bright tile is readable, the
  pencils sit at the same distance from the edge in every grid, and the text lines up on the right.
- Main screen: empty positions no longer ask for a Sync. Both open sliders show their number in the same style.
- Effects, Pads, Music, Morse and custom effects always play in the preview and on the lamp tiles, also with no
  lamp or only some lamps connected. The light you set yourself still only shows on a connected lamp.
- Effects sheet: the preview shows every row of a 4x4 grid (row 4 was missing). Where a hint does not fit it gets
  a shorter word instead of "Pres…".
- Morse: SOS stays bright red while it runs and says "Stop SOS". "Flash text" is only about your own text: while SOS
  runs, it stops SOS and sends the text. A character Morse does not know is red in the text field.
- Morse: a running message is named in capitals, with "…" when it is cut.
- Custom effects: opening an effect that runs and going back leaves it running. "Discard" is red, the "Off" block has
  the struck-through bulb, the delete question says what happens to presets, and wrapped chips are 8 dp apart.
- Effects: Random flash is really random. On two lamps it just went left, right, left. Now any lamp can come, also the
  same one again, with random pauses, double and triple strobes and now and then a wild burst.
- Effects: 24 new effects, from Heartbeat and Campfire to Thunderstorm and Redline shift. They were picked from 184
  ideas so that each one moves differently. Each is one tile: Multicolor on gives the two-colour look, off the
  lamps' own colour.
- Effects: Roulette plays like the real thing. The ball races around, slows down hop by hop and stays on a random lamp
  for a moment. Every spin has another length and winner.
- Effects: effects with random numbers (Random flash, Roulette, Campfire and more) play differently on every start.
- Effects: new tile order. Simple effects come first, effects that look alike sit next to each other, and all effects
  that switch Multicolor on are together.
- Effects: HW flash now blinks in the preview and on the lamp tiles too (about 7 times per second).
- Effects: "Flashes per burst" is greyed out while the running effect does not use it.
- Effects, Pads and Music: the chosen sound source, Repeat and "Lights off" use the accent color like every chosen
  button. The Multicolor icon has the color of the button's text. The number of a lit pad and the three dots on a
  running effect are easier to read, and "New effect" has a clearer border.
- Effects and Pads: the speed slider runs from "Slow" to "Fast", as on Morse. "Start music mode" is as high as
  "Flash text" and Stop.
- Landscape: the left and right part of the effects sheet and the custom effect editor start at the same height, and
  the name field no longer slides half out of view after turning the phone.
- Text fields: closing the keyboard ends typing, so the field no longer keeps the accent color.
- Settings: the custom accent color opens with the real color (white stays white) and saturation goes down to 0%.
- Settings: everything on the right ends on the same line, "Blink" is in one column, and the accent colors
  fill two whole rows. Pencils have the same size and place as on the main screen; "Reassign" lines up.
- Settings and Debug: the chosen button or chip has the accent color, the others have white text. Buttons that
  start something (test sequence, speed test, scan) only get the accent color while it runs.
- Debug: turning Debug mode off inside the Debug screen closes that screen for real. It no longer comes back
  by itself when Debug mode is turned on in Settings.
- Debug: chips and buttons on two rows sit as close below each other as next to each other.
- Messages at the bottom line up with the rest, have round corners, and on the main screen lie over the
  Effects button instead of the brightness buttons. A tap removes them; on the main screen that same tap also
  opens Effects.
- Main screen: in a 2x2 grid in landscape "100%" no longer sits against the bulb.
- Settings: with Bluetooth off it says so, instead of "No devices found". It scans again once Bluetooth is on.
- Settings: the PIN you are typing for a Kingto lamp stays when you turn the phone.
- Notification: "6x strobe running" with "Open to stop", with the name as written in the app.
- Settings: with 3 or more columns the lamp tiles have no pencil, so the names fit. Hold a tile to rename
  it, as on the main screen; hold and drag still swaps two lamps.
- Settings: the color code of a custom accent color can be typed. A wrong or too dark code turns the field
  red and "Use" stays off.
- Settings: black text on the red, pink, purple and blue accent colors.
- Settings: "Connected" is plain text with a green dot, so it no longer looks like a button. While it
  scans, the button says "Stop scan" with a stop icon.
- Debug: "Clear log" asks first.
- Messages at the bottom are dark, like the rest of the app.
- Settings, Debug and the custom effect editor: a line under the title bar once the page is scrolled.
- Same look everywhere: round chips, the same outline on - and +, presets fade as a whole when the app
  is locked, and landscape has the same 16 dp side margin on every screen.
- The app writes "Color" everywhere (was a mix of "Color" and "Colour").
- Bluetooth: when Bluetooth comes back on, the lamps reconnect right away instead of after up to 15 seconds.
- Settings: a damaged settings file no longer crashes the app at every start; it goes back to the defaults.
- Background: when Android refuses the microphone part of the background service, effects keep their
  protection with the screen off instead of losing the whole service.
- Debug: the test sequence and the write-rate test first stop the effects on all lamps, also on
  lamps that are not selected, so nothing disturbs the measurement.
- Custom effects: switching Per light / Synced no longer freezes a running custom effect; it carries on
  in the new mode. With two custom effects of the same name, only the running one lights up.
- Morse: the Effects tab's Invert no longer turns the signs and pauses around.
- Music: switching music mode off and on again quickly no longer leaves it "on" with dead meters and a dead preview.
  The last tap wins. When it cannot start, it switches off and a message says why.
- Effects: starting an effect right after Stop no longer waits for the soft fade to end.
- Music: switching Multicolor or Alternate off brings the lamps back to the main screen's color at once. They kept
  the color of the last beat (often white) until music mode was restarted, whatever color was chosen.
- Music: when the microphone or phone audio breaks off, the recording restarts by itself and music mode
  stays on. Silence never stops it.
- Effects: Sweep in Synced mode blinks all lamps together instead of doing the same as Per light.
- Effects: starting two effects quickly after each other always ends with the last one.
- Messages at the bottom of the screen are Material 3 snackbars now, also over the effects sheet and
  the custom effect editor.
- Main screen: only the lock icon between the lamps locks and unlocks (hold 3 s); holding "On" no longer
  does. With a single lamp the lock icon now shows too. The power button keeps working while locked.
- Main screen: with no lamp selected, color and brightness are greyed out, titles included. While the app is
  locked, the titles of the presets, color and brightness go grey too.
- Main screen: the number on an open slider stays readable. The colour bar stops short of it, and on
  the brightness slider it is black over light and white over dark.
- Main screen: the scan chip reads "Scan · Set up", and its gear shows that Settings is behind it.
- Main screen: the "now" dot is dark grey when the lights are off. The dot of an empty lamp and the rings
  of empty presets are easier to see. Morse: "Lights off" has a struck-through bulb and a clearer border.
- Landscape: the main screen and the Effects settings fit without scrolling. The "now" card sits at the
  top left, with the title and the scan chip next to it.
- Main screen: a colour, brightness or effect change redraws only the parts that show it.
- Main screen: a lamp that is not connected always shows the struck-through bulb. It no longer lights up
  for a moment when the colour, brightness or preset changes, or while an effect runs.
- Settings: turning Debug mode on no longer makes the page jump to the top in portrait.
- Settings: the "Debug screen" and "Test sequence" buttons sit below each other where their text does not
  fit side by side.
- Developers: a push to dev or a work branch is tested and built once (Preview), no longer twice.
- Developers: test builds ("BeamCtl Pre") of `dev` are public pre-releases; those of other branches are
  draft releases. The newest 3 of each branch are kept.
- Effects: new effects are drop-in files. One Kotlin file in `effects/builtin/` is all an effect needs:
  the build finds it and it gets a tile, a DEMO slot, the colour toggles and locks, speed, flash count,
  every grid size and the look-alike greying (worked out by playing the effect). A guide for writing
  them without knowing the app's internals: `docs/effects/EFFECT_AUTHORING.md` + `TEMPLATE.kt`. A
  test plays every effect on every grid, mode, option and speed and rejects broken ones.
  In Synced mode a drop-in effect is played once and copied to every lamp, so all lamps always do
  the same.
- Morse: a second tap on SOS stops it. It used to start again.
- Music and Morse: the start button takes the accent colour while it runs, like an effect that is on, and a
  tap on it stops it. "Try it" in the custom effect editor does the same.
- Custom effects: leaving the editor with unsaved work first asks whether to discard it, and Save and
  "Try it" are greyed out while the effect has no blocks. "Changed while playing" no longer stays after a restart.
- Effects and Music: every tile has its own icon (Color shift a palette, Random flash a dice; Bass flash,
  Bass pulse, Bounce and Bass + hats no longer borrow one from Effects). Over 40 more Material Symbols are
  built in for new effects; the list is in `docs/effects/EFFECT_AUTHORING.md`.
- Effects: Double tap (only in the test builds) is gone: N× strobe with Flashes on 2 does the same. A
  preset saved with Double tap now plays 2× strobe.
- Effects: two new effects, Random flash (random lamps flash) and Chase (one lamp runs along the grid).
- Developers: effect tester in `tools/effect-tester/`. Plays the app's own effect code in a web
  page or as a text timeline on the command line, per grid and with the colour toggles, without
  building the APK.
- Settings: the custom accent colour dialog is restyled in Material 3: a preview card with the hex
  and a real button in the colour, and Material 3 Expressive sliders with their value and the colour
  range drawn in the track.
- Main screen: with 3 or more columns, lamp tiles switch to a narrow layout (less padding, no edit
  pencil, hold the tile to rename) and the name shrinks to fit instead of being cut off. Low tiles
  (2 or more rows on a phone) get a smaller bulb so the name is no longer cut off at the bottom;
  very low tiles (landscape) show bulb and name side by side.
- Settings: under the Debug mode switch, buttons to open the Debug screen and its Test sequence
  directly; they only show while Debug mode is on. The Debug switch no longer jumps away when the help texts
  above it appear. Tapping the version line (now with "Source" under it) opens the source code on
  GitHub.
- Effects: seven new built-in effects: Center out (inner / outer lamps), Top / bottom (headlights /
  fogs), Crossfire (diagonal X), Cruise strobe (marker glow with a
  flash in the other colour), Halogen glow (warm filament fade), Dual tone (white / yellow split) and
  Turbo ramp (accelerating strobe). DEMO shows them too.
- Custom effects: new targets Inner, Outer (3+ lamps) and Top, Bottom (4+ lamps).
- Effects: picking an effect switches Multicolor / Alternate / Invert to what it is built around
  (Cruise strobe and Dual tone switch Multicolor on, the others switch them off). Hold a toggle to
  lock it: a lock icon shows and it cannot be switched at all (not by a tap, an effect, a music mode
  or a preset; a tap only buzzes and says which toggle is locked) until you hold it again. Locking
  and unlocking never switch the toggle itself.
- Music: the same for the music modes and the Music tab's own toggles. Bass + hats switches
  Multicolor on (kick yellow, hi-hat white); with Multicolor off it now uses Alternate or the
  lamps' own colour instead of always yellow / white.
- Cruise strobe: Multicolor no longer recolours the glow; it makes the flash the other colour. The
  number of flashes per lamp follows the Flashes setting (3 by default). Dual tone: Multicolor = the white / yellow split, Alternate = all lamps one colour per round.
- Effects tab: effects that look exactly like another one on your grid (greyed out) move to the end
  of the list; the order is otherwise as before, the new effects after HW flash and DEMO last.
- Labels: short words are no longer shown in capitals ("Center out", "Rapid strobe", "Mix"); only
  abbreviations such as SOS and HW stay in capitals.
- Internal: every built-in effect is one file in effects/builtin/ (tile text, icon, colour flags,
  animation, duplicate pattern) and the Effects tab, DEMO, duplicate check and icons all read the one
  effect list; a new effect is one file plus one line. The effect code has no Android parts, so it
  can move to the web app. The sheet's tabs are each their own object in their own file.
- Play Store: the app targets Android 16 (API 36), as Google Play requires; it still runs on
  Android 8 and newer.
- Bluetooth: a colour frame the phone's Bluetooth stack could not send is tried again (unless a
  newer one is waiting), so a lamp no longer stays on the old state after a busy moment, e.g. right
  after Stop.
- Internal: code cleanup, no visible changes. Dead code from the old design removed, full package
  paths replaced by imports, small shared helpers (enum lookup, Kingto default PIN, kelvin), the
  app's screens as an enum. New safety-net tests: every frame every effect sends (869 recorded
  cases) and the exact text presets and custom effects are saved as.
- Internal: the largest source files are split up (effects engine, controller, settings, lamp
  connection, effects sheet, setup / main / debug screens); PHYPLUS and Kingto lamps each have their
  own protocol driver. No visible changes.
- Internal: the Music, Morse and effect-speed settings moved from three SharedPreferences files
  into a DataStore, like the rest of the settings. The first start of this version carries the
  saved values over and deletes the old files.
- Bluetooth: the "Bluetooth is off" banner follows the system's Bluetooth on/off message instead
  of checking every 2 seconds.
- Build: Android Gradle plugin 9.5.3 with the new DSL and variant API, Gradle 9.8.2, Kotlin 2.5.0.
  The APK is now at app/build/outputs/beamctl/release/ (same file name as before).
- Libraries: AndroidX Activity 1.13.0, Core 1.19.1, Lifecycle 2.11.1, DataStore 1.3.0,
  coroutines 1.11.0; tests on Robolectric 4.18.1 and Roborazzi 1.82.0.
- Effects sheet: the line that appears under the preview while scrolling runs to the edge of the screen, like
  the line under the tabs.
- Music: Sensitivity is now above Hit length.

## 0.21
- Main screen: changing colour or brightness glides the lamps there in 0.2 s instead of a hard
  cut (e.g. 25 % to 100 %). The lamp grid, the Now dot and the Effects preview glide along; sliders and
  buttons still react at once.
- Morse: a Lights off button under SOS switches the selected lamps off, so the flashes can be
  counted. They stay off after Stop Morse; the red Stop effects button (or Lights off again) turns
  them back on. Opening the Morse tab no longer darkens the lamps by itself.
- Morse: the preview card says what the lamps do ("Lights on" / "Lights off") like the other tabs.
- Stop and presets react at once: after Stop effects (or a preset that stops an effect) the buttons,
  the preset tile and the effect title switch right away. The lamps still fade softly back.
- Music mode has its own Multicolor / Alternate / Invert, like the pads: switching Invert on the
  Effects tab no longer switches it on the Music tab too (and the other way round). A music preset
  saves the music toggles, an effect preset the effect toggles.

## 0.20
- Settings: the custom grid has one row each for Rows and Columns with clear - / + buttons (they no
  longer get squeezed off a phone screen, and they are visible: they were drawn black on black).
- Pads: opening the Pads tab no longer stops what runs. The first pad press takes the lamps over
  (like Start on Music and Send on Morse); Strobe, Multicolor and Invert only set the pads up. Stop
  on the Pads tab goes back to the normal light, and the next press takes over again.
- Effects sheet: the preview label switches right away when you leave Pads; on Pads before a press
  it says "Press a pad". Once a tab's list is scrolled, a divider marks the edge under the preview.
- Effects sheet: Stop is bright red only while something runs, otherwise the quieter errorContainer.
- Music: the selected sound source uses the tonal colour, so Start music mode is the only filled button.
- Main screen: with nothing selected the On / Off status is dimmed, like the power button.
- Debug log: the filters are M3 filter chips in portrait too (as in landscape), wrapping onto a
  second line.
- Notification: names what runs now (also after Pads took over, "PADS"), and stays while the pads run.
- Power button: switches only the selected lamps; with nothing selected it is disabled. A lamp
  switched off leaves its effect; the other lamps keep theirs. The button shows On while any
  selected lamp is on. Stored per lamp (an older app-wide "off" turns every lamp off once).
- Colour and brightness: every selected lamp gets the new value and takes the other value from the
  lamp that was selected first (left 50 % yellow selected first, right 100 % white added, 4300K =
  both 4300K at 50 %). Sync copies colour and brightness in one write.
- Main screen sliders and the Now card show the first-selected lamp; with nothing selected they
  show the lamp that was selected last.
- Main screen: while an effect runs, the Effects button splits into "<effect> running · Open" and a
  red Stop button.
- Main screen: lamps that run an effect outside the selection keep animating, and the Effects button
  (and the notification) names that effect while it runs, also after the selected lamps were switched off.
- Morse: Stop no longer fades the lamps up from dark (that looked like one extra flash). They go
  straight back to the light from before, stay off when the power is off, and stay dark while the
  Morse tab is still open.
- Effects sheet, Effects and Music tabs: the settings sit right under the preview in the same order
  in portrait and landscape, without a card of their own. Effects, Pads and Music use one button
  height there: the M3 small size (40 dp, touch target 48 dp).
  Effects: Multicolor / Alternate / Invert, flashes per burst, per light / synced, effect speed.
  Music: Multicolor / Alternate / Invert, phone audio / microphone (no "Sound from" header), start.
- Morse: the speed slider sits under the SOS button in both orientations; the preview hint is
  short ("Type a text") so it is not cut off in landscape. A text too long for the preview slides
  along while it is sent, so the letter being sent stays the third one shown. Its dot / dash code
  sits on a line under the text, inside the same 88 dp preview card.
- Settings: long lamp names stay on one line and are shortened in the middle, so the end that
  tells lamps apart stays visible (the full name is in the rename dialog).
- Settings: the lamp icon in Grid mapping is gone, so device names get more room (Blink stays in the
  lamp's edit dialog).
- Colour temperature buttons: Material Symbols sunny (6000K), cloud (4300K) and weather mix (3000K).
- Lamp tiles on the main screen show the Material Symbols light bulb (lit, in the lamp colour) or
  light_off when the lamp is dark.
- Effects sheet: tapping the top edge / drag handle no longer closes it (dragging down still does).
- S9 test fixes: in landscape Stop is a square button next to the pinned preview, always on
  screen and never over the tab settings; the Effects sheet keeps its scroll position when you turn the phone;
  the lamp name field starts with the current name; long lamp names wrap in Settings.
- Icons: every icon is now a Material Symbol (Rounded, from fonts.google.com/icons) instead of the old
  Material Icons set; the material-icons-extended library is gone (smaller build).
- M3 audit fixes: New effect slides in over the Effects sheet, which stays open with its tab and
  scroll position, and slides away again with an animation (back arrow, back button or the
  predictive back gesture).
- Presets show their number as dice pips, no text. The preset you tapped takes its light colour
  and follows a running effect (a strobe preset blinks along); untapped presets stay neutral.
- Landscape: the "Now" card sits above the presets on the right, so the lamp grid on the left is
  taller (lamp icon and name centred in each tile); colour temperature sits under the lamps; pads are bigger with the strobe
  speed slider in the left pane; the Debug log has its filters stacked on the left; the custom
  effect editor uses two panes; the custom accent dialog scrolls.
- Diagnose report: one back arrow (top bar or back button) returns to the device list; the
  match is a text label with a check icon instead of a coloured tag.
- Settings: no Done button (back leaves), both landscape panes look the same; Scan and Save are text
  buttons in the top bar. Morse preview says what to do, "5s", "Then repeats from block 1",
  48 dp icon buttons in Grid mapping.
- Custom effect editor in Material 3: filled block cards with a type icon, sentence-case labels,
  filter chips with a check, Material icons for every block type and action, single lamps only
  offered when the grid has more than two. Effects sheet: a fixed gap under the pinned preview.
- No emoji or text symbols as icons anywhere: effect and music-mode tiles, toggles, play / stop,
  repeat, steppers and the Scan button use Material icons (rounded).
- Effects sheet: much less empty space above the tabs (compact drag handle), and the preview card has
  the same size and place on every tab, pinned while the list scrolls (Music included).
- Landscape: each tab's own settings move to the left pane under the preview (effect settings, pad
  toggles, SOS, music source and start), the right pane keeps the rest.
- "Lamps & grid" is now "Settings", with Lamps / Appearance / Advanced sections and a two-pane layout
  in landscape (lamps left, app settings right).
- Effects follow the lamp selection on the main screen: effects, custom effects, music and Morse only
  send to the selected lamps (nothing selected = all lamps). The other lamps get no commands and keep
  their own light, and changing their colour or brightness while an effect runs works right away.
  Pads keep one pad per lamp.
- Every lamp keeps its own effect: deselect a lamp while an effect runs and it keeps running that
  effect with the colour, brightness and settings it had, while the selected lamps start something
  else (e.g. left keeps a white strobe, right sends yellow Morse). Selecting a lamp again sends
  nothing: the next action (an effect, a colour, …) goes to every selected lamp. Stop ends every
  effect on every lamp.
- The Effects sheet preview always shows what the lamps really do: their normal light while no
  effect or music mode runs (off when power is off), the effect frames once one runs.
- Music: the lamps keep their light until Start music mode. Morse: the selected lamps go dark as soon
  as the Morse tab opens, and get their light back when you leave it without sending.
- Stop (or tapping the running effect again) goes back to the main screen's state from before the
  effect: when power was off, the lamps go off again instead of switching on.
- Sync chip (next to "2 of 2"): shows when the selected lamps differ in light or effect, also with power off; it gives the lamps selected
  later the colour, brightness and effect of the lamp that was selected first.
- Panic reset is now a triple tap on the main screen (up to 500 ms between taps), and it always brings every lamp back to its normal light:
  all effects, pads, music and Morse stop, power goes on and every lamp gets its solid light resent.
- Firmware flash (HW flash) only goes to the lamps it runs on.
- Bigger grids: Sweep runs over every single lamp (on 2x2: down the left column, up the right one),
  and Pulse and Color shift flow as a wave over all lamps instead of two groups of two.
- Effect tiles: holding a tile runs the effect until you let go again (momentary), and the tile
  no longer stays square after a long press. A touch that stops a scrolling list never starts an effect.
- The Stop button stays on the tab you are on (on Pads the pads stay ready).
- Scrolling the Effects list with a finger on a tile no longer starts that effect.
- Pads strobe flashes at the Rapid strobe rhythm, and its speed numbers show that real flash rate.
- Music: new Hit length slider (how long the lights stay on after a bass hit).
- Preview dots fade smoothly with the brightness (no more on/off jump at dim levels).
- Test-round fixes: the Scan chip and tabs follow the accent / M3 shapes, selected lamp tiles take the
  lamp's light colour, no emoji on the Effects button, Morse shows what it sends in the preview card,
  rotation is no longer locked, gesture tips are a one-time dialog, Select all can deselect everything,
  a Sync chip appears when the lamps differ, and the sheet reopens on the last or running tab.
- Landscape: the main screen splits into two panes (lamps left, presets / colour / brightness right)
  and the Effects sheet puts the preview and Stop on the left, the tab's controls on the right.
- No more glows or gradients: lit pads, lamp tiles, lamp icons, preview dots and the "Now" card use flat Material 3 fills (the
  card shows a small colour swatch). The Morse "Sending" card is shorter so the speed slider fits.
- Material 3 Expressive: toolchain moved to Android Gradle plugin 9.1, Gradle 9.3, compileSdk 37 and
  the latest Compose BOM. Option rows now use the official Expressive ToggleButton with connected
  button-group shapes, and the theme uses the expressive (spring) motion scheme.
- Material 3 restyle, step 1: the whole app now runs on a full Material 3 colour scheme (all colour
  roles, surface containers, type and shape scale). The amber look stays the default.
- New ACCENT COLOR setting on the Setup page: amber, orange, red, pink, purple, blue, cyan, green, white,
  or a custom colour (hue / saturation / brightness picker with preview). It is remembered and drives
  buttons, switches, sliders and highlights. Lamp colours (3000K yellow, cool white) and the
  "connecting" status colour never change with it. Text on the accent picks black or white for contrast.
- MD3 audit fixes: TalkBack roles and on/off state on effect tiles, colour temperature and
  brightness buttons; 48 dp icon buttons; a one-time "Gestures" card on the main screen (hold to
  slide / save, double-tap = panic, hold the lock) since hints are hidden; shared-axis slide between
  main, setup, editor and debug, with Android predictive back; "selected" is a tonal fill everywhere
  (lamp tiles, mapping slots, pads) instead of an outline; corner radii from one token scale
  (`Corner`); content keeps a 640 dp max width on tablets / landscape.
- Clean screens: help texts, tile subtitles ("L ⇄ R flash"), gesture hints ("Hold to slide") and the
  option explanations only show while Debug mode is on. Errors and live status always show.
- Colour temperature and brightness presets are Material 3 connected button groups (hold still slides).
  Effect and music mode names in sentence case ("Wig-wag", "Bass + hats"). Music tab: the light
  preview with the bass / hi-hat meters is at the top, like the preview on the other tabs. Main
  screen: presets (now a connected button group too) sit above colour temperature. The music preview
  card is the same size as on the other tabs. Greyed-out effects (same look as another one on this
  grid) can be tapped again; tile order: Wig-wag, 3x strobe, Stack / Color shift, Rapid strobe,
  Pulse / Sweep, Checker, HW flash / Demo.
- Material 3 redesign (not just a reskin), every screen: one spacing scale on the 8 dp grid (`Space` in
  `ui/Design.kt`), the M3 type scale instead of loose font sizes, sentence case, top app bars, section
  headers with their value or hint on the right, filled tiles without outlines at rest (outline only when
  selected), 16 dp screen margins and 56 dp main actions. No shadows (tonal surfaces only). Functions
  and gestures are unchanged.
  - Main: app bar with the connection chip and power toggle, "Now" card (with the double-tap hint),
    rounder lamp tiles, compact colour temperature buttons, inverse-coloured active brightness,
    full-width Effects & strobe button.
  - Effects sheet: full-width tabs, options grouped in a card, 96 dp effect tiles, speed / sensitivity /
    delay values in the section headers, filled start and tonal stop buttons, big SOS button. Option
    toggles (Strobe, Multicolor, Alternate, Invert) are an M3 connected button group: 2 dp gaps, round
    outer corners, and a toggle that is on morphs to fully round with the accent fill. Single-choice rows (sound source, grid layout, per
    light / synced, strobe "off" level, debug tabs) use the same connected button group;
    the effect tiles, presets and music modes are a standard button group of toggle buttons (round at rest, the chosen mode turns
    square-ish with the accent fill); Morse Repeat is a 56 dp toggle button next to Flash text.
  - Setup: app bar with back and Scan, device cards, Show all in the section header, Done button.
  - Effect editor and Debug: app bars, section headers, M3 buttons and steppers.
- The Material 3 Claude skill (hamen/material-3-skill, MIT) is included in `.claude/skills/material-3/`
  as the design guide for this restyle.
- Debug screen in Material 3, like the rest of the app: top app bar with clear / share icons, a connected
  button group for the tabs and log filters, filled cards for lamps, raw frame, speed test, test sequence
  and crash, sentence-case buttons with Material icons, and the app's spacing tokens. Test sequence:
  "Step 3 of 9" label, sentence-case answers and questions, a separate Repeat step button.
- Debug screen: new Diagnose tab ("Diagnose a bulb"). Scans every Bluetooth device, not only known lamps.
  Tap one to connect read-only: it records name, RSSI, raw advertisement (service UUIDs, manufacturer and
  service data) and every service, characteristic (with properties), readable value and descriptor. It never
  writes anything to the device. Shows which family the device matches (KVD/PHYPLUS, pwmLight, Kingto or
  Triones, JieLi, Telink, ELK-BLEDOM, Zengge, Nordic UART …, or unknown) and shares the report as text or
  JSON via the share sheet, so owners of unsupported bulbs can send their data without nRF Connect.
- Effects sheet: every tab (EFFECTS, PADS, MUSIC, MORSE) is full height, so the sheet no longer
  changes size when you switch tabs. The live preview dots sit at the top of PADS too.
- Pads are much bigger: they fill all the free space.
- New STROBE switch on the pads: holding a pad strobes that light, with its own speed slider
  (shared with the effect speed).
- Morse: bigger SOS button and a fixed status card ("READY" / the letter being sent).
- Test builds (feature branches and `dev`) are called "BeamCtl Pre" (app name, title and APK file),
  so they can't be mistaken for a release. They still install as an update over the normal app.
- New `dev` branch: finished work from all chats is merged and tested there together before a release.
- New MORSE tab next to EFFECTS / PADS / MUSIC: a big SOS button and a text field to flash your own
  message in Morse code on all lamps. Shows the letter being sent, speed 5–30 WPM, repeat or once.
  Text, speed and repeat are remembered, and a preset can store a Morse message.
- Experimental: support for the second lamp family, Kingto bulbs (DRIVELIGHT / AI Tricolor apps, service
  `FFD5`). The protocol was recovered from both vendor APKs (they share the same code) and is **not tested
  on hardware yet**. The app sees which kind a lamp is when it connects; colour, brightness, on/off, the
  built-in flash, effects and music mode work the same as on the PHYPLUS lamps.
- Kingto lamps can be locked with a 4-digit code. Setup has a PIN button per Kingto lamp to enter that
  code (stored per lamp, sent right away); it turns red ("PIN WRONG") when the lamp rejects the code.
  Without a code the app uses the vendor default `1234`.
- Kingto strobes are faster: when the colour does not change, only the on/off frame is sent (the lamp keeps
  its colour while off, as seen in traffic from the LightsUp app).
- Scan: also finds lamps that advertise the Kingto service `FFD5`/`FFD0` or manufacturer id `0xD707`.
  If yours do not show up, use "Show all". The list marks them "KINGTO (experimental)".
- Debug screen: shows the lamp kind and has quick buttons for Kingto lamps; the log decodes their frames.
- Protocol write-up: `docs/BLE_PROTOCOL_KINGTO.md`.

## 0.19
- The app is now called **BeamCtl**: the PHYPLUS chip is used in many bulb types (H1, H3, H4, H7,
  H8 …), not only H4. It updates over H4 Control as usual; settings, presets and effects stay.
- The effect speed is remembered: the app opens with the speed you left it at.
- Presets now save the whole state, not just colour and brightness: lights on/off, colour and
  brightness of every light, the running effect (built-in, your own or music mode with its mode and
  source) and the effect settings (speed, per light/synced, flashes, multicolor/alternate/invert).
  Tapping a preset brings all of it back. Presets saved with 0.18 still work (colour and brightness).
- Preset tiles are taller: colour and brightness on the first line, the effect they run (e.g.
  "WIG-WAG" or "♫ BASS FLASH") below it. A tile only lights up when the app shows exactly that preset.
- Effects page: the live preview stays pinned at the top while you scroll down to the speed slider.
- Effect speed starts at 240 ms per cycle (was 726 ms).
- Work branches get a signed test APK on the Releases page ("Preview", pre-release) before they
  are merged into main.

## 0.18
- New effect DEMO: a showcase that sweeps through every colour and brightness, then plays each
  effect for a few seconds in a different look. Loops until stopped.
- New: four user presets (P1–P4) on the main screen. Tap = apply, hold = save the current light
  (asks for OK first). Presets store colour and brightness per light.
- Effects that look exactly like another one on your grid are greyed out (e.g. on 1x2 SWEEP and
  CHECKER are the same as WIG-WAG). DEMO skips them too.
- Setup: the lamp tiles show the MAC address on one line.
- Main screen: the hint line no longer gets cut off.

## 0.17
- The status dot on the lamp tiles no longer jumps when switching on/off.
- Music mode: removed an outdated note under PHONE AUDIO.

## 0.16
- Music mode PHONE AUDIO now uses the Android Visualizer: works with Spotify, no cast/screen-capture prompt.

## 0.15
- New: music mode (MUSIC tab). Phone or microphone as source; 6 modes; sensitivity and sync delay;
  live bass/hi-hat meters. Keeps running with the screen off.

## 0.14
- Pads start from the main-screen colours; pads have their own MULTICOLOR toggle.

## 0.13
- Strobes start with the other lamps off (the right lamp used to stay on).
- New: ALTERNATE colour mode (yellow round, then white round).

## 0.12
- Adjustable flash count (N× strobe), new STACK effect.
- INVERT for effects; pads default on (pad = off) with an INVERT option.
- Custom effects built from blocks; kept across updates.

## 0.11
- Smooth start of effects; firmware flash in step on both lamps.

## 0.10
- ACK flow control + connection priority HIGH: ~45 frames/s, no more queue inside the lamp.
- Effects follow the lamp's brightness; smooth stop; test sequence v2.

## 0.9
- Blink to identify a lamp, drag to swap, device names, test sequence with report.

## 0.8
- Debug mode: BLE log, raw console, speed test, crash log, share log.

## 0.7
- Tidier main screen, colour-temperature slider, effects follow the live colour.

## 0.6
- Stable scan-list order, SORT BY SIGNAL, LAMP badge.

## 0.5
- First version with a version number and a fixed signing key (installs as an update).
