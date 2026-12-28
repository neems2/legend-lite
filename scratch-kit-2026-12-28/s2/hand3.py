D='/tmp/claude-0/s/042001204567/scratchpad/wt/ops/docs/records/mapping-compile-2026-12-25/'
p=D+'HANDOVER.md'; s=open(p,encoding='utf-8').read()
a=s.index("governs: this page adds only what"); b=s.index("## What is wanted")
s=s[:a]+'''governs: this page adds only what the plan, the designs and the pull requests do not say. Delete it when part 2 has
landed and nothing here is news any more.

## Read, in this order

1. `AGENTS.md`, whole. In a cloud session, `docs/CLOUD_SESSIONS.md` before the first build.
2. `PLAN.md`: its rules, part 2's table, "The numbers".
3. `docs/designs/2026-12-23-mapping-compile.md` (signed off, steps 1 and 2, with its amendment of 2026-12-27): part 2's.
   `docs/designs/2026-12-25-a-mapping-is-resolved-once-at-load.md` (signed off): part 1's end state, which part 2 is
   built on, and what it will not do.
4. The description of pull request 729, and its review's report.
5. The rest of this page.
6. The code, in `core/src/main/java/com/legend`: `normalizer/ResolvedMapping` and `ResolvedSet` (what the load found),
   `normalizer/SetWalk` (the one walk, deciding or building), `compiler/spec/BodyBuilder` (the operations it builds
   with; on item 2.1b's branch), `compiler/spec/SetTyper` and `NewChecker` (what types their nodes today),
   `compiler/spec/ExtendedSet` (what the switch deletes).

'''+s[b:]
open(p,'w',encoding='utf-8').write(s)
