# The description of step 3's pull request, ready to open (2026-12-25)

Title: **Model to model: the objects inside a JSON record**

## What this closes

none: not a workplan change. Step 3 of the model-to-model design (`docs/designs/2026-12-24-model-to-model-whole.md`),
stacked on #604 (steps 1 and 2).

**What it does.** An object, or a list of them, inside a JSON connection's record is read as any other object: fetched,
projected, filtered by, counted, at any depth. `main` reads single objects by path and refuses their lists. Such a property is now a
step to rows of its own, one an object, as a mapping's join is, so whatever reads a join reads it
(`docs/records/parity-program-2026-12-23/climb/nested-json-findings.md`).

**What it changes outside JSON.** The size check of a document's value (`ListEncodings`), the order of a query over a payload
through a join to what the payload's own records hold (`DataSources`), and H2's `JSON_ARRAY_LENGTH`, which was written as a
function H2 does not have.

## Answers that move, for the owner

**Five expected answers of the stress corpus were written wrong.** legend-engine refuses these over JSON; over tables it
gives the rows under "now", which lite gives over both.

| Service | Expected before | Expected now | Why |
|---|---|---|---|
| `NJ_Values_Deep_Tds` | no row for group 1's firm with no staff | a row, `leaf` null | a row an object, as over tables |
| `NJ_Values_Deep_Totals` | null counted 4 times | 5 times | that row |
| `NJ_Values_Joined_Tds` | `''` for groups 2, 5 and 6 | null | `joinStrings` of no rows, projected, is null over tables; a fetch still gives `''` |
| `NJ_Values_Joined_Cut` | `''` for group 6 | null | the same |
| `NJ_Values_Joined_Totals` | `''` counted 3 times | null counted 3 times | the same |

**One test of a gap that closes.** `LegendLiteGapTest.m2mComplexPropertyPassthrough` keeps its name: a fetch of an object the
source passes on was refused, and gives the object, as legend-engine does.

**One cell with no test on it.** A projected list of an object that is not there is `[]`, where `main` gives `null`. For a
list the record itself does not hold, `main` gives `[]` too.

## What still fails

21 of the 242 nested services, each over tables too: 19 refused by name (the size of a list two steps down, `first()` or `sortBy`
of a list in a projection, a child's own size), and **2 wrong**: `NJ_RootFilter_Deep_Tds` and `_Totals`, where a `~filter` two
lists down shares the projection's join, so rows go missing. legend-engine misses the same rows over tables. `main` refuses
the two over JSON.

These two are all that is left of the 22 answers the design page says differ from the calculator.

No new difference from legend-engine, so no register row.

## Proof

- The stress corpus on DuckDB, against `main`'s rows at 3327010c (steps 1 to 3 together): 380 more services right, none lost.
  Against #604 alone: 187 more right, none lost.
- legend-engine's own Pure tests, against #604: 16 more the same, none fewer. 13 now lack only a checked fetch's source record,
  which is step 4.
- The 478 probe queries of the model-to-model record: every answer was #604's, at its head bdbfdf65.
- 30 fetches over nested documents, asked of legend-engine 4.145.0 and lite: 25 the same, 4 lite refuses by name, 1 both fail.
- `//core:core_tests_integration` on DuckDB, H2 and SQLite; the resolver's, lowering's, normalizer's, compiler's and planner's
  tests; `//core:guardrails`, `//core:guardrails_edge`, `//compatibility/test-runner:guardrails`; `//scripts/corpus:parity_test`;
  `//docs`: green. Not run here: the relational corpus and PCT, which CI runs.
  At #604's head 28dda838, all but these suites on H2 and SQLite whole: there the 823 model-to-model and JSON tests, green.

## Windows

CI is Linux; the nightly checks the other platforms.

## Tier and design

Tier: 2
Design: docs/designs/2026-12-24-model-to-model-whole.md

## Independent review

To come once CI is green.

🤖 Generated with [Claude Code](https://claude.com/claude-code)

https://claude.ai/code/session_0195rQEkNmzrmp83Fk1HgqZ8
