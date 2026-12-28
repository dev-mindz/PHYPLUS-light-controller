# Wiki log

Newest last. One line per change: `YYYY-MM-DD | op | pages | why`. op = ingest, update, lint.

2026-12-14 | ingest | all | Wiki created; seeded from code, CLAUDE.md and the owner's earlier decisions.
2026-12-14 | update | index | Added vendored ponytail skill (see CLAUDE.md); no page change.
2026-12-16 | update | architecture, effects-and-selection | Data-driven effects (EffectSpec per file), colour flags + locks, SheetTab list, tile order with duplicates last.
2026-12-16 | update | effects-and-selection, ui-rules | Hard colour-toggle lock; Settings debug buttons/anchor/Source (#2-#5); M3 accent dialog (#6); narrow lamp tiles (#1).
2026-12-16 | update | effects-and-selection | Hold-to-unlock no longer also toggles (hold handler kept across its own recomposition).
2026-12-16 | update | architecture, testing | Effects factory: generated Effect registry, LightEffect drop-in API, EffectConformanceTest, golden ignores new effects.
2026-12-16 | update | testing | Effect tester (tools/effect-tester): effect code as JS, text timelines, duplicate matrix, web page.
2026-12-16 | update | testing | Effect tester: inbox folder for untried effect files, tester.sh check, test-inbox.cmd.
2026-12-16 | update | architecture | Drop-in effects: Synced = effect sees 1x1, mirrored to every lamp (Random flash ignored Synced).
2026-12-16 | update | repo | Community files: GPL-3.0 LICENSE, issue forms (bug/feature), PR template, CONTRIBUTING, SECURITY, CODE_OF_CONDUCT.
2026-12-22 | update | testing | Preview APKs are draft releases, newest 3 per branch kept (owner wants only real releases public).
2026-12-22 | update | architecture, testing | App id text, Bluetooth-on reconnect, damaged settings reset, Build no longer repeats Preview.
2026-12-22 | update | ui-rules, effects-and-selection | Snackbars instead of Toasts, gradient M3 sliders, Debug buttons only in debug mode, main screen redraws only what changed.
2026-12-22 | update | ui-rules | Bulb lit only for a connected lamp; Debug switch anchor uses positionInRoot; Debug buttons wrap when labels do not fit.
2026-12-22 | update | testing | Builds of dev are public pre-releases (tag preview-dev-v<version>); other branches stay drafts.
2026-12-23 | update | ui-rules | Full-width scroll divider in the effects sheet; Music slider order.
2026-12-23 | update | architecture | Double tap effect removed; how to remove an effect without breaking presets.
2026-12-24 | update | ui-rules | Lock icon only, power never locked, readable slider numbers, landscape without scrolling.
2026-12-23 | update | ui-rules | Start buttons take the accent colour while running, SOS taps off, one icon per tile, editor asks before discarding.
2026-12-23 | update | ui-rules, testing | Settings/Debug/shared style round: ScrollEdge, round chips, dark snackbars, hold = rename in Settings, "Color" spelling.
2026-12-24 | update | effects-and-selection, ui-rules | Exact-copy presets, one running state, effect start = power on, lock closes Effects, 4x4 tiles, absorbTaps.
2026-12-24 | update | ui-rules | Settings/Debug details: accent = chosen or running, margin line, ChipFlow, snackbar over the Effects button.
2026-12-24 | update | ui-rules, effects-and-selection | Effects and pads preview on every tile and dot, whatever is connected; taps go through main-screen messages.
2026-12-26 | update | index | App size on the phone: own baseline profile, uncompressed dex, English only (docs/BASELINE_PROFILE.md).
2026-12-26 | update | ui-rules | Portrait Effects and Music: pinned colour toggles, settings drop-down.
2026-12-26 | update | architecture, effects-and-selection | New tile order (simple first, look-alikes together, Multicolor effects together); HW flash blinks in the preview.
2026-12-26 | update | architecture | Eight new music modes, Bounce removed, KickTracker (hard kicks, breaks, drops).
2026-12-26 | update | architecture, effects-and-selection, testing | Music mode quick off / on: capture bound to the effect, a waiting start cuts the stop fade.
2026-12-26 | update | architecture, testing | In-app updater (Settings > Updates), `-Pupdater=false` for Google Play.
2026-12-26 | update | ui-rules, testing | Light theme: all colours in Theme.kt, lamp panel, status bar shade, shots in both themes.
2026-12-26 | update | ui-rules | Screens are built after the stored theme is set (buttons faded from the phone's theme at start).
2026-12-27 | update | ui-rules | Light theme: no dark panels, grey preview pill, softer second tint, shade ends with the status bar.
2026-12-27 | update | CLAUDE.md | Preview numbers start above the highest laptop build (`local_build` in preview.yml).
2026-12-27 | update | architecture | Failed update check names a VPN or ad blocker (AdGuard blocked api.github.com on the owner's phone); README part on in-app updates.
2026-12-27 | update | architecture | Releases only contain the APK; the Google Play .aab is built by hand (owner).
2026-12-28 | update | architecture, testing | Log privacy, MAX check per connection, limits on scan lists, PIN answers, update download and release notes.
2026-12-28 | update | effects-and-selection, ui-rules, testing | Background toggle and slider (issue 13), four icon-only toggles, slim landscape sliders.
