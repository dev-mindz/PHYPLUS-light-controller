# BeamCtl agent wiki: index

Persistent knowledge base kept by AI agents (Andrej Karpathy's "LLM Wiki" pattern). Agents read
this index first, open only the pages they need, and update the pages after each change.
How to maintain it: `.claude/skills/llm-wiki/SKILL.md`. Not the public GitHub wiki (`wiki/`).

| Page | What it holds |
|---|---|
| [architecture.md](architecture.md) | Code map: packages, main classes, who owns which state |
| [effects-and-selection.md](effects-and-selection.md) | Owner's behaviour rules for effects, lamp selection, Stop, Sync, panic |
| [ui-rules.md](ui-rules.md) | Owner's Material 3 / styling rules and screen layout decisions |
| [testing.md](testing.md) | Which test covers what, screenshot flow, build commands |
| [log.md](log.md) | Append-only change log of the wiki itself |

Other sources (raw, do not copy into the wiki, link instead): `CLAUDE.md` (branch, version and
release rules), `docs/BLE_PROTOCOL.md`, `docs/BLE_PROTOCOL_KINGTO.md`, `docs/MD3_AUDIT.md`,
`CHANGELOG.md`, `README.md`, `docs/BASELINE_PROFILE.md` (app size on the phone, how the profile is recorded).
