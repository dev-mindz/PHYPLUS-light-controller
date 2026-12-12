# Material 3 compliance audit

Done with the `material-3` skill (`.claude/skills/material-3/`), on the source in `app/src/main/java/com/h4control/ui/`.

| Category      | Pre 0.19.16 | Redesign (0.19.18) | Button groups (0.19.25) | Notes (0.19.25) |
|---------------|----|----|----|-------|
| Color tokens  | 7 | 8 | 9 | Every choice uses primary / on-primary; surfaces from the container roles. Lamp colours stay fixed on purpose. |
| Typography    | 2 | 8 | 9 | M3 type scale and sentence case everywhere ("Wig-wag"); only the Debug tool keeps 22 raw sizes. |
| Shape         | 4 | 6 | 7 | Button-group shapes (full outer, 8 dp inner, morph on select). Still 16 hard-coded radii (tiles 32 dp, lamp tiles 24 dp). |
| Elevation     | 6 | 8 | 8 | No shadows; depth through surface-container roles. |
| Components    | 6 | 8 | 9 | Connected and standard button groups, filter-free option toggles, tabs, app bars, sliders. Button groups are hand-built (BOM 2024.12 has no ButtonGroup). |
| Layout        | 3 | 7 | 8 | 8 dp grid, lamp preview on top of every tab, no help text clutter. Not adaptive for tablets / landscape. |
| Navigation    | 4 | 7 | 7 | App bar with back on full screens. Screens switch with a hard cut; no predictive back. |
| Motion        | 2 | 3 | 5 | Spring shape morph and colour fades on toggles, hold-slider morph. No screen or tab transitions. |
| Accessibility | 5 | 6 | 6 | Gesture tiles (effects, pads, hold sliders) have no TalkBack role; a few 36 dp icon buttons; hold gestures are only explained in debug mode. |
| Theming       | 7 | 8 | 9 | MaterialTheme with scheme, type and shapes; user accent; debug-only hints via `LocalShowHints`. |
| **Total**     | **46** | **69** | **77** | |

## Findings, most useful first
1. Accessibility: effect tiles, music tiles, pads and the hold-to-slide rows use raw gestures; give them `Role.Button` / toggle semantics and a state description so TalkBack can use them. Edit buttons on custom effects and in the editor are 36 dp (48 dp minimum).
2. Discoverability: with hints hidden, hold to slide, hold to save, double-tap = panic and hold 3 s to lock are invisible. M3 option: a plain tooltip on long-press, or a one-time snackbar per gesture.
3. Motion and navigation: main, setup, editor and debug swap with a hard cut. Use `AnimatedContent` with a shared-axis transition and predictive back.
4. Effects sheet: the screenshot opens scrolled down (first tile row under the preview card); check on a phone.
5. Mixed "selected" language: button groups show selection with a fill, lamp tiles and pads with an amber outline.
6. Shapes: move the 16 hard-coded radii to theme shape tokens.
7. Large screens: no max content width or two-pane layout from 600 dp.
8. Expressive: a newer Compose BOM (with AGP / Kotlin / compileSdk updates) gives the official ButtonGroup, ToggleButton and MotionScheme, so the hand-built versions can go.
