# Handover: the mapping compile (2026-12-26)

For a session that takes this work over with none of its conversation. The plan is `PLAN.md` beside this page and it
governs: this page adds only what the plan, the designs and the pull requests do not say. Delete it when part 1 has
landed and nothing here is news any more.

## Read, in this order

1. `AGENTS.md`, whole.
2. `PLAN.md`: its rules, part 1's table, item 1.15's steps.
3. `docs/designs/2026-12-25-a-mapping-is-resolved-once-at-load.md` (signed off): part 1's end state, and what it will
   not do. Then `docs/designs/2026-12-23-mapping-compile.md` (signed off, steps 1 and 2): part 2's.
4. The descriptions of pull requests 601, 628, 633 and 662.
5. The code, in `core/src/main/java/com/legend/normalizer`: `MappingPrePass` (the load step), `MappingValidation`
   (its rules and the record), `MappingReferences`, `ResolvedMapping` (the record), `SetFrame`, `ResolvedSet`,
   `SetWalk` (the one walk, deciding or building).

## What is wanted

Faster model edits in the browser's tab, at both doors, legend-engine's (`compilation/compile`) first; and a mapping
compile an expert would write: one pass, typed nodes, no written Pure, one piece of code a rule. The user asks for
every item of the plan, for the architecture as well as the speed. Settled, so not to be proposed again:

- No cache, memo, index or lookup table in place of the one walk. No second type-checker.
- "Edit less" (a delta compile) is not the answer to a compile that is slow.
- No side projects. An item is not swapped for an easier one.
- Before a step is built or merged, say whether a better design is known.
- Nothing is pushed to `main`; a pull request merges only when the merge flow's conditions hold.

## Where it stands

Counts: done 15, in progress 2 (items 1.15 and 4.4), not started 9, waiting on the user 2, parked 6.

A stack of four draft pull requests, each on the one above it. None is on `main`.

| Pull request | Branch | Holds |
|---|---|---|
| 601 | `claude/set-plan-1798170000` | item 2.1: the normalizer builds set nodes, no Pure; the type-checker types them |
| 628 | `claude/single-walk-1798220000` | items 1.1 to 1.8: the check and the build are one walk |
| 633 | `claude/resolved-at-load-1798230000` | items 1.9 to 1.14, item 1.15's steps 1 to 3, the Pure half of step 4 |
| 662 | `claude/resolved-at-load-rest-1798247679` | step 4's Relation half; steps 5 and 6 in part (`db102d1c`); the rest of part 1 goes here |

What it is worth so far, `main` against 633's head at item 1.13, Chromium, lite's door: the trading model 836 to 695
ms, the projects model 719 to 632 ms. At legend-engine's door: no difference, on either host.

**What blocks landing is one decision, the user's.** On all four, CI fails one target,
`//compatibility/test-runner:guardrails`, and in it only `OneSeamScoreboardTest`'s count of calls into the edition
rows, 144 to 145: `SetTyper#direct` hands an expression a person wrote in a mapping to `Typer.typeBody`. (It was 146
and one new chain end until `f4b893ab`: the set typer also asked for the type-checker's general table read, for a case
no mapping has.) A pin of that test rises only on the user's own word: do not raise it, and do not reshape the code so
that the count misses the call. Asked, not answered yet. CI names the target and not the test, so run the target whole
before saying what it is red on: a second guard hid behind this one for a day.

**Once the user allows it:**

1. On 601: the pin (`EditionRows`, 144 to 145), with a dated note quoting the user's words. Merge `main` (the four merged clean with
   `62e0e707` on 2026-12-26). Where `native-claims.tsv` conflicts, regenerate it: `bazel run //core:update_generated`.
2. Merge 601 into 628, 628 into 633, 633 into 662. Push each when its CI is idle.
3. CI green, then one review a pull request from `tools/ci/AUDIT_BRIEF.md`, its report posted on the pull request.
4. Land 601. Point 628 at `main`, merge `main`, have its whole diff reviewed, land it; then 633 the same way. 662
   when part 1 is finished. Watch `main` after each.

The user was told that the recommendation is to land the first three without waiting for the rest of part 1, and has
not objected.

## The next work: the rest of item 1.15, on 662

`PLAN.md` has the steps. What was worked out for them and is in no code yet:

**The frame (`SetFrame`, done in part).** A relational set's main table, or why its columns name none, and the chain
of a filter through joins: found once for each relational set of the mapping's view and kept whether or not the set's
rules hold, because legend-pure's structure rules are asked of refused sets too. That is why steps 5 and 6 are one
piece of work.

**Step 6, what is left:** the eight calls of `inferMainTableQuiet` (`AssociationSynthesis` 2, `ImplicitInheritance` 2,
`UnionSynthesis` 2, `JoinChainEmission` 1, `MappingNormalizer.mainTableOrNull` 1).

- The table depends on the set and the model alone, and the view adds only lines that name no table, so a frame made
  from the set before the view equals the one made after. Frames must be made before the view for `anchorTableOf`,
  which the view's own making asks.
- A set of an included mapping has no frame in the including mapping's record. Bind it where the line that names it
  is resolved (a route's target, a union's member, an association's end), in the including mapping's record. It
  cannot be read from the included mapping's own record: store substitutions change the set as the including mapping
  sees it, and a failing included mapping is walled without walling the one that includes it.
- `ImplicitInheritance.apply` compares tables before store substitution. Moving that comparison after it would move
  answers.
- Do not write an inferred table into the set. Code asks whether a main table is *written*: `UnionSynthesis.tableKey`,
  `ownSharedKeys` and `recordKeyThreads`, `StoreSubstitutionRewrite`, `MappingPrePass`, `MappingReferences`,
  `SetWalk.mainTableOf`.

**Step 5, what is left:** the association rule (`MappingReferences.associationChainsFromTheirTables`) still resolves
each association line's chain. Lines the view injects are already resolved in their source set, so the rule can read
those; the others need a place in the resolved association mapping.

**Step 7: the implied-inheritance step reads the routes a set's resolution gathered.** The largest and most delicate
piece left in part 1. The implied sets decide which lines are read, and today the sets are resolved after them, so
the resolution has to be split:

- *Before the implied sets:* each set's lines and its routes as written, failures kept as data.
- *After the view:* the injected lines resolved by the same loop; read or unread decided (one place,
  `ResolvedSet.Resolver.join`, which asks the mapping's unions and inheritance sets); the rules.

What can go wrong: an Inline line that names an included set the view hoists is its own set's only after the view;
the implied step's own errors (`MISSING association`, a splice that returns to itself, a property routed under two
owners) must stay where they are raised today; `Declared` would have to be made before the implied step with its
refusals kept and reported in today's order. What it can save is small: the implied step is 2.0 ms of the trading
model's compile and 2.6 ms of the projects model's, of about 115, at legend-engine's door on the JVM (`PLAN.md`,
under its numbers, has the split). It is done for the one pass, not for the time.

**Then** 1.16 (a set over a view), 1.17 (the guard at zero; also the typing programs, which still look their lines up
themselves: `M2mTypings`), a numbers row and one Chromium run. Then part 2, whose ceiling is 22% to 25% of a
lite-door check by the JVM profile; how much of it goes is not known until item 2.2 is measured. Part 2 does nothing
at legend-engine's door, which writes no mapping's functions.

## How a change is checked

`scripts/compare.sh [<commit>]` holds the working tree to a commit (`HEAD` unless one is given): both large models'
generated functions typed, every failure at every edition, and three probes of good and refused sets, one line each,
IDENTICAL or DIFFERS. It builds what it needs from the repository, the two models too: the projects' text
(`docs/records/pmcd-json-speed-2026-12-15/scripts/make-model.sh`) and `//scripts/corpus:trading_model`. About 100
seconds on four cores once Bazel has built the libraries. `compare.sh --time [<commit>]` times both, on the JVM. Any
difference is a defect or the user's decision. Neither large model has a set whose main table is inferred, an unread
line, a property routed under two owners or a splice that returns to itself: a change to such a rule needs its cases
added to the probes, refused ones included.

**What the stack is known to answer differently from `main`** (`compare.sh f546d6ed` on 662, 2026-12-26; anything
else is new):

- Trading model, typed: 22 generated functions. In 20 a Relation set's row is named `src` where it was `rf_row`; two
  are refused in fewer words. The same two are its two differing failures. Pull request 601 says so.
- Two broken shapes crash `main`'s check and are answered from pull request 628 on. A Relation set whose Inline line
  returns to itself overflowed the stack; it is a gap of lite's now, raised where the set's function is written. An
  enumeration mapping that does not exist, on a line read through a Binding, was an internal error; it is a model
  error now.
- The projects model and the probe of relational sets: nothing.

Then, before a push (`--jobs=3 --local_test_jobs=2` on four cores):

```
bazel test //core:core_tests_normalizer //core:core_tests_compiler //core:core_tests_architecture \
  //core:core_tests_model //core:core_tests_resolver //core:core_tests_root //core:core_tests_parser \
  //core:core_tests_integration //core:guardrails //core:guardrails_edge //compatibility/test-runner:guardrails
```

`//parser-equivalence:update_ratchets_test` as well where a test file was added or changed, and
`//core:update_generated_{0..5}_test` where a native or a generated file was.

Chromium: build `//wasm:planner_dir` (lite's door) and `//wasm:engine_planner_dir` (legend-engine's) at each commit,
keep the folders, and run `scripts/chrome-paired.mjs` on the two, 31 pairs, in both orders: whichever runs first
reads 3 to 5 in 100 faster.
Legend-engine's door refuses the trading model where it parses it (its `###Lakehouse` section), so that pair has no
number. Nothing else may run during a timing; `bazel shutdown` first.

**Guards this work has met,** each of which moves only with a dated note naming the task:
`ArchitectureTest.theExpansionRaisesNoModelError` (its list of methods that make a model error),
`ErrorShapeGuardrailTest.catchThatReturnsValueOnlyShrinks` (33 on `main` and 601, 34 on 628, 35 on 633, 36 on 662),
`FallbackLedgerTest.theEmptyAnswerFunnelIsPinned`, `CodeShapeGuardrailTest.mutableInstanceStateIsExplicit`,
`SystemArchitectureTest.theNormalizerBuildsNoPure` (zero, and stays zero).

## Tried, and not to be tried again

- **The spikes, pull requests 547 and 554.** Fast because they left things out, on the plainest sets. Read for ideas,
  never merged.
- **A resolved object for every line.** 2 ms slower in every pair. A line that carries no join and holds no line gets
  none, and a set that shares its parent's lines shares its parent's resolved ones.
- **Reading an included set from its own mapping's record.** Wrong, above.
- **A fallback lookup where a resolution is missing.** The design forbids it. A missing resolution is a bug, raised as
  one.

## Not this work's

Pull requests 612, 614 and 615 (the front half of a compile, another session's) need the user's approving review. 497
is held: the user declined to sign it. 540, 547 and 554 are closed at the end (item 4.6).
