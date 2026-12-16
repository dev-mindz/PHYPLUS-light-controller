# UI rules (Material 3)

Owner's styling decisions. Skill: `.claude/skills/material-3/`. Audit status: `docs/MD3_AUDIT.md`.

- Amber is the default accent; a custom accent can be picked in Settings > Appearance.
- Flat M3 fills: no glows, no gradients.
- No emoji or unicode glyphs as icons: Material Symbols Rounded via `Sym.X` in `ui/Symbols.kt`
  (built from google/material-design-icons path data; check each file's viewport).
- Accent colour for chips; lamp colour for selected lamp tiles.
- Help texts, tile subtitles and gesture hints only show with Debug mode on (`LocalShowHints`);
  errors/status always show. Gesture tips = one-time dialog.
- Choice rows = connected button groups (`BeamToggleGroup`); tile grids = standard button groups.
- Lamp preview card (88 dp) pinned at the top of every tab.
- Main screen order: presets, colour temp, brightness. Names in sentence case.
- Landscape = two panes (no portrait lock). Max content width 640 dp. 48 dp touch targets.
- Settings bottom: Debug switch keeps its screen position when hint texts appear (scroll is
  corrected); "Debug screen" / "Test sequence" buttons under it; version line + "Source" opens the repo.
- Lamp tiles narrower than 136 dp (3+ columns): no edit pencil (hold = rename). Tiles lower than
  132 dp (2+ rows): smaller bulb, one-line name that auto-shrinks, no "Not assigned" line. Lower
  than 88 dp (landscape, 2+ rows): bulb and name side by side.
