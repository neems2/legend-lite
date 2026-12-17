# The normalizer on demand, step 2: the plan (2026-12-17)

Design: docs/designs/2026-12-16-normalizer-on-demand.md (signed off 2026-12-16; amended 2026-12-17: bind once is
step 2's first part). Probes first: the user's ruling, 2026-12-17 (Method, below).

## Goal
The compile route stops expanding legacy mappings and typing the synthesized $class$/$assoc$ functions; it checks
the user's own expressions in place instead.

**The ceiling, measured (2026-12-17, the spike; its raw lines were not kept, so 2b's own measurement is the one
committed with its raw lines):** the compile route with no mapping expanded and no mapping function
typed (scratch: failuresOf's expansion and bodyFailures' listing skipped), against step 1's final module, the
benchmark model, 10 pairs, answers byte for byte the same:
- Node: compile JSON 994 -> 408 ms (2.45x, 10/10), compile text 1,088 -> 448 ms (2.34x, 10/10)
- Chromium 158: compile JSON 892 -> 370 ms (2.54x, 10/10), compile text 873 -> 382 ms (2.21x, 10/10)
Step 2 lands between that and today, by what the check in place costs.

## What the $class$/$assoc$ typing catches today (the population the in-place check must reproduce)
- Corpus (manifest census, core_relational): 15 failing $class$ bodies, 0 $assoc$. Read one by one (2026-12-17):
  - 8 are lite's own synthesis (extend::primaryKey with ~groupBy/~distinct: the grouped relation drops `id`, then
    the function reads it): a gap of lite's reported as the user's compile error. legend-engine passes these tests.
  - 3 unknown functions: `transpose` (a dyna function lite lacks: a gap) and 2 in groupByUnionTestMapping (the union
    names a member function the synthesis did not write: lite's).
  - 1 relational type difference: an INT column mapped to a String property (simpleRelationalMapping,
    Interaction_ExtendedPrimitives.id); legend-engine accepts it. The design's open question on type strictness.
  - 3 M2M (two "expected String, got <enum/class>", one milestoning multiplicity): to probe on the engine.
  So the in-place check, typing only the user's expressions, would stop reporting lite's own gaps as compile
  errors (they become "not supported yet" when queried, step 1's rule): census failing bodies fall (a good move);
  each test whose expected error moves goes to the user.
- Benchmark model: none (its one error is a derived property's orElse).
- Lite's own tests that expect $class$-function errors: to enumerate (grep "in function '...$class$").

## PRs
- **2a. The record's verdicts reach every read of a refused input; bind once.** (The user, 2026-12-17: "Fold
  everything into 2a and let's go", closing PR #330, whose three audits found the root cause.) On `main` the record
  computes the view the expansion reads from the include closure's raw definitions, before it judges them, and an
  include's broken parts reach an assertion (`AssociationSynthesis#1`) that fails a whole module build.
  - **Includes first.** The records run in include order, so each include's verdicts (walled; its refused sets by
    id; its refused association mappings by position) are known before any mapping that includes it. A strict build
    reports an include's record error before any record error of a mapping that includes it (pre-pass errors still
    come in element order).
  - **One representation of a refusal.** A refused set stays in the include closure, as a mapping's own refused set
    stays in its mapping: a reference by set id (a union member, a pin, an Inline splice, an association end) finds
    it, as on `main`, and the query that needs it is refused. (PR #331's first try left an include's refused sets
    out of the closure; its first audit showed what absence does: a union answered its other arm alone, a pin found
    the set elsewhere in the model, an Inline read "unknown setId".)
  - **The two reads that failed on `main` read the record's verdicts** (`IncludedRefusals`, the record's binding of
    each set's class): the view's association injection reads no association mapping an include's record refused,
    nor any of a walled include's; the anchor walk reads no set whose class lite does not know, at record time and at
    expansion alike. The expansion's lookups stay loud: a miss is a bug (`missedByRecord`), never a skip.
  - **True words.** A class or association an including mapping would take only from a refused include is refused in
    that mapping, with the include's reason (the record's poison channel); an include walled whole is left out of
    the compiled mapping, where a query read "includes unknown mapping".
  - **Then bind once:** the record's walk keeps what it resolved (per set and property mapping: the class property,
    the table or view and its row, each column, each join hop and its target, each enumeration mapping) for 2b's
    check to read; the expansion's own lookups move onto the bindings.
  - With it, #323's fourth audit's should-fix and nits (`ModelBuilder`'s lifecycle javadoc, `mainTableDefOf`'s, the
    record's wording, the raw timing lines).
  - **Lands in two PRs** (to the user for their word, PR #331's first audit, S4): the verdicts first, PR #331, then
    bind once. What PR #331 changes: three internal errors on `main` become the model's own error or a working build
    (an include walled whole; an embedded block on an undeclared class where an association end has no set of its own,
    in either build; a query through an including mapping of a walled include), and a refusal through an including
    mapping carries the include's reason. Every other answer is `main`'s (the first audit's probes, run against both).
  - **PR #331, measured** (2026-12-17, the benchmark model; `same.mjs` and `paired.mjs` in Node 22 with
    `--experimental-wasm-exnref`; A = `main` at `1fa8e0fb`, B = `55ad19d6`, each the `//wasm:engine_planner` module):
    the five routes answer byte for byte the same, and none moves beyond the noise of a shared container:

    ```
    compile JSON (PMCD)      A median  1330  B median  1201  median of A/B per pair 1.054  (B faster in 8/10)
    compile text             A median  1211  B median  1250  median of A/B per pair 0.980  (B faster in 3/10)
    jsonToGrammar/model      A median   247  B median   251  median of A/B per pair 0.979  (B faster in 4/10)
    lambdaReturnType JSON    A median   309  B median   326  median of A/B per pair 0.973  (B faster in 4/10)
    lambdaRelationType JSON  A median   367  B median   347  median of A/B per pair 1.051  (B faster in 7/10)
    ```
  - **A follow-up, older than step 2** (PR #331's first audit, nit 5): a union naming a member set no mapping has
    drops that arm silently on `main`. legend-engine 4.145.0 refuses it at compile: "Can't find class mapping 'p1' in
    mapping 'w::M'" (the engine runner, 2026-12-17); the record should too.
- **2b. The check in place, on the compile route:** each relational property mapping's translated expression typed
  against its row (and a navigation's joined row), its type and multiplicity against the property's; each M2M
  transform and filter against its source class; each store join against its two tables, each store filter against
  its table. Most of it is a table lookup (a column's type against its property's); the typer types the expressions
  and filters. The compile route lists functions without expanding and types no `$class$`/`$assoc$` function. Answer
  moves: errors name the mapping, set and property (the typer's error frames, PR #325), and lite's own gaps stop
  being compile errors: each test that moves goes to the user.
- **2c. One timing for every build:** a module build expands on demand too (the eager double path goes).

## Method (the user's ruling, 2026-12-17: probes first)
- Before 2b's code: a probe set of every error kind above (and lite's tests'), each with lite's verdict today
  ($class$ typing), legend-engine's (engine runner, recorded), and the in-place check's target verdict.
- Every push: the design's corpus comparison (every mapping the check accepts expands and types, or is refused by
  name as not supported yet).

## Open questions for the user (when the results are in)
- Type strictness: lite refuses a column of one type mapped to a property of another (expected String, got Integer);
  legend-engine? (probe) The design: "Step 2 keeps today's, and the question comes back to you."
- Nit 5 of #323's fourth audit: the main-table inference skips an enumerated expression's columns (engine counts
  them); 2a's bindings re-derive the main table once, with probes.
