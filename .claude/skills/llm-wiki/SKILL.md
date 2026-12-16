---
name: llm-wiki
description: Read and maintain the agent wiki in docs/agent-wiki/ (Karpathy's LLM Wiki pattern). Use at the start of any BeamCtl task to load context, and after any change to code, behaviour or an owner decision to keep the wiki current. Also for "lint the wiki".
---

# LLM Wiki (BeamCtl)

`docs/agent-wiki/` is a persistent, compounding knowledge base that agents write and the owner
reads. Raw sources (code, `CLAUDE.md`, `docs/*.md`, CHANGELOG) stay the truth; the wiki is the
distilled, cross-linked summary so each session does not have to rediscover it.

## Query (start of a task)
1. Read `docs/agent-wiki/index.md`.
2. Open only the pages that bear on the task. Verify a claim against the code before relying on
   it if it looks stale.

## Update (after a change, same commit)
- Edit the page(s) the change touches: new behaviour, a new owner rule, a moved class, a new test.
- One subject per page, under ~150 lines. New subject -> new page + a row in `index.md`.
- Link to raw sources instead of copying them. Write owner decisions as rules, not history.
- Append one line to `log.md`: `YYYY-MM-DD | update | pages | why`.
- English only (repo rule).

## Ingest (new source: a protocol capture, an APK finding, a long owner decision)
Read the source, update every page it affects (often several), add/adjust index rows, log it.

## Lint (when asked, or every few sessions)
Check for: contradictions between pages or with the code, stale class/file names
(`git ls-files` them), rules missing a covering test, orphan pages not in the index, pages over
size. Fix, then log `lint`.

## Don't
- Don't put secrets, the signing key or personal data in the wiki (the repo is public).
- Don't touch `wiki/` (that is the public GitHub wiki, synced by `wiki.yml`).
