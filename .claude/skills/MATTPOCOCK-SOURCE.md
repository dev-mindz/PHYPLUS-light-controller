# Source of the vendored mattpocock skills

Copied unmodified (except: the Codex-only `agents/openai.yaml` files were left out) from
https://github.com/mattpocock/skills at commit `dc4eb4d7e5e8c7a6720fb10d7823984ad11b49bf` (2026-12-14). MIT licence: see
`MATTPOCOCK-LICENSE`.

| Skill | Upstream path | Invoked |
|---|---|---|
| grill-with-docs | skills/engineering/grill-with-docs | user only (`/grill-with-docs`) |
| grilling | skills/productivity/grilling | model or user (used by grill-with-docs) |
| domain-modeling | skills/engineering/domain-modeling | model or user (used by grill-with-docs) |
| codebase-design | skills/engineering/codebase-design | model or user |
| diagnosing-bugs | skills/engineering/diagnosing-bugs | model or user |
| tdd | skills/engineering/tdd | model or user |
| pr | skills/engineering/pr | model or user |
| retro | skills/engineering/retro | user only (`/retro`) |

Left out on purpose: code-review (clashes with the built-in `/code-review`), the issue-tracker
skills (to-spec, to-tickets, triage, wayfinder, implement*, setup-matt-pocock-skills), research,
prototype, wizard, ask-matt. The owner chose not to install gstack or pstack.

BeamCtl notes: domain-modeling writes `GLOSSARY.md` (repo root) and `docs/adr/` lazily. Link
both from `docs/agent-wiki/index.md` when they appear. To update: re-copy the same folders from
a newer commit and change the SHA above.
