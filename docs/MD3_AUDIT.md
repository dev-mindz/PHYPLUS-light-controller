# Material 3 compliance audit

Done with the `material-3` skill (`.claude/skills/material-3/`), on the source in `app/src/main/java/com/h4control/ui/`.

| Category      | Before (Pre 0.19.16) | After redesign | Notes |
|---------------|------|------|-------|
| Color tokens  | 7 | 8 | Full M3 dark scheme from the accent; `H4.*` are aliases of scheme roles. Lamp colours stay fixed on purpose. |
| Typography    | 2 | 8 | 142 loose font sizes → M3 type scale everywhere except the Debug tool (22 left). |
| Shape         | 4 | 6 | Shape scale in the theme; tiles still pass radius values (16 / 20 / 24 dp) to `Modifier.card`. |
| Elevation     | 6 | 8 | No shadows; depth through surface-container roles. |
| Components    | 6 | 8 | M3 buttons, chips, segmented buttons, tabs, cards, app bars, sliders, switches. Hold-to-slide controls and effect tiles stay custom (no M3 component does that). |
| Layout        | 3 | 7 | 8 dp grid (`Space`), 16 dp margins, section rhythm. Not yet adaptive for tablets / foldables. |
| Navigation    | 4 | 7 | Top app bar with back on every full screen. No NavHost / predictive-back animation. |
| Motion        | 2 | 3 | Only the hold-slider morph. Transitions between screens and tabs are a next step. |
| Accessibility | 5 | 6 | Most touch targets 48 dp, some 40 dp icon buttons; few content descriptions on custom tiles. |
| Theming       | 7 | 8 | MaterialTheme with scheme, type and shapes; user accent. Dark only, no dynamic colour. |
| **Total**     | **46** | **69** | |

## Next steps
1. Motion: shared-axis / fade transitions between main, setup, editor and debug; animate tile selection colours.
2. Shapes: tile radii from `MaterialTheme.shapes` (large / extra-large) instead of dp values.
3. Accessibility: content descriptions and `Role` semantics on lamp tiles, presets and effect tiles; 48 dp everywhere.
4. Large screens: max content width and a two-pane layout (lamps left, controls right) from 600 dp.
5. Expressive: newer Compose BOM (needs AGP / Kotlin / compileSdk updates) for M3 Expressive components and motion.
