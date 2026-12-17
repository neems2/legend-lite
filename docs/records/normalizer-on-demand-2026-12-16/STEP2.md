# The normalizer on demand, step 2: the plan (2026-12-17)

Design: docs/designs/2026-12-16-normalizer-on-demand.md (signed off 2026-12-16; amended 2026-12-17: bind once is
step 2's first part; probes first).

## Goal
The compile route stops expanding legacy mappings and typing the synthesized $class$/$assoc$ functions; it checks
the user's own expressions in place instead.

**The ceiling, measured (2026-12-17, the spike):** the compile route with no mapping expanded and no mapping function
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
- **2a. The record hands the expansion only what it accepted; bind once.** (The user, 2026-12-17: "Fold everything into
  2a and let's go", closing PR #330, whose three audits found the root cause.) Today the record computes the view the
  expansion reads from the include closure's raw definitions, before it judges them, and an include's broken parts
  reach an assertion (`AssociationSynthesis#1`) that fails a whole module build. The design:
  - **Includes first.** The record runs over the mappings in include order, so each include's verdicts (walled; its
    refused sets by id; its refused association mappings by position) are known before any mapping that includes it.
  - **The accepted closure.** Every closure fact derives from one hook, `MappingClosures.surfaceOf(path)`: it returns
    an include's accepted definition (its refused sets and association mappings left out; nothing for a walled
    include), so the view and every expansion reading the closure read only accepted inputs. The expansion's lookups
    stay loud: a miss is a bug (`missedByRecord`), never a skip. A model with no error reads exactly what it reads
    today.
  - **A mapping's own refused inputs** are refused before its view is computed (an embedded block on an unknown class
    today first refused after it), and its view reads its own accepted sets.
  - **True words.** A class an including mapping would take from a refused include is refused, in that mapping, with
    the include's reason (the record's poison channel), where today a query reads "includes unknown mapping".
  - **Then bind once:** the record's walk keeps what it resolved (per set and property mapping: the class property,
    the table or view and its row, each column, each join hop and its target, each enumeration mapping) for 2b's
    check to read; the expansion's own lookups move onto the bindings.
  - With it, #323's fourth audit's should-fix and nits (`ModelBuilder`'s lifecycle javadoc, `mainTableDefOf`'s, the
    record's wording, the raw timing lines).
  - **Landed in two PRs:** the accepted closure first (with the nits), then bind once. What the first one changed:
    - Every build runs the records in include order. A strict build reports an include's own error before any error of
      a mapping that includes it (before: element order), so a mapping's record never reads a refused include.
    - A module build's record reads its includes' accepted definitions (`MappingClosures.accepted`, fixed when the
      record runs; the cached surface closures are unchanged). An include walled whole is left out of the compiled
      mapping. A class or association lost to a refusal is refused in the including mapping, in the refusal's words.
    - Three internal errors on main become the model's own errors or a working build: an include walled whole
      (`AssociationSynthesis#1` failed the whole module build); an embedded block on an undeclared class where an
      association end has no set of its own (the anchor lookup, strict and module builds); a query through an
      including mapping of a walled include ("includes unknown mapping").
    - Tests: `MappingRecordTest`'s four step 2a tests, each failing on main.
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
