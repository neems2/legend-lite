D='/tmp/claude-0/s/042001204567/scratchpad/wt/ops/docs/records/mapping-compile-2026-12-25/'
p=D+'HANDOVER.md'; s=open(p,encoding='utf-8').read()
def r(a,b):
    global s
    assert s.count(a)==1,(s.count(a),a[:90]); s=s.replace(a,b)
a=s.index("Part 2 is three steps, in this order:"); b=s.index("**To put to the user with 729**")
s=s[:a]+'''**Paused on 2026-12-27, about 17:35 UTC.** Part 2 is three steps, in this order:

1. **Item 2.1a, pull request 729** (branch `claude/part-one-closed-1798375995`): a line lite does not support refuses its
   own property, not its class. **Ready; it waits on the user's word alone,** as tests' answers move. Head `bc3ea6c3`: CI
   green, review passed (its one finding, M1, fixed there), timed level. Show them the table in the pull request's
   description and the points below. On their word: merge `main` in if it has moved (a clean merge needs no new review),
   mark it ready, merge, watch `main`; then PLAN.md's row 2.1a takes the hash and "done", and the counts move.
2. **Item 2.1b, branch `claude/building-operations-1798386729`** (this page's), cut from 729's, 729's fix merged in: every
   generated function written through `BodyBuilder`, output identical. Written whole; not yet proven whole. No pull
   request yet.
3. **The switch**, items 2.2 to 2.7 in one pull request. Not started. The speed is expected here and nowhere before, and
   is not measured: say what it gives, or that it gives nothing, before anything merges.

**What item 2.1b still needs,** in order:

- *The tests, whole, on its last commit.* `//core:{core_tests_normalizer,core_tests_resolver,core_tests_compiler,`
  `core_tests_root,core_tests_integration,core_tests_integration_h2,core_tests_integration_sqlite,guardrails,`
  `guardrails_edge,core_edge_tests,update_generated_4_test}`, `//parser-equivalence:update_ratchets_test`,
  `//compatibility/test-runner:guardrails`, `//spec:update_reference_lane_test`,
  `//scripts/corpus:{update_parity_tests,update_pure_tests_tests,refusals_test}`. An earlier run stopped at two guards, both
  answered since: `FallbackLedgerTest`'s row (4 to 3) and `Pipeline.groupKeys`, final now. No scoreboard should move.
- *Its timing* against 729's head, on the JVM and in Chromium: level is what is expected.
- *A draft pull request* on top of 729's, its review, and the user's word to merge it.

What is known of it: held to 729's head by `compare.sh`'s programs, both large models are identical, all 12,663 lines, but for
one claim made once instead of twice (`trustOne(trustOne(x))`, 24 functions of the trading model, no plan different). Of
2,714 random models 12 differ, and only in which of two true reasons is named: a link of a `~groupBy` set to a set that does
not exist (a mistake the compile reports either way), and a line with two gaps at once (the view it lands on, and `chr` in
its join). Say both in its description.

**The programs of the session that wrote this** (paired random models, whole typed trees side by side, timings in random
order) are saved as they stood on branch `claude/compile-bench-kit-179807194316838`, folder `scratch-kit-2026-12-27`, with a
README; both large models are there too (`scratch/compile-bench-kit/models`). Never for merging.

'''+s[b:]
open(p,'w',encoding='utf-8').write(s)
