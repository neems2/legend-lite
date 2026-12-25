# The description of step 3's pull request (2026-12-25)

**Held** while the design is looked at again. It describes step 3 on #604's 0cf6d5bf5b
(`patches/on-0cf6d5bf5b-held/`); the checks below that say so are not done.

Title: **Model to model: the objects inside a JSON record**

## What this closes

none: not a workplan change. Step 3 of the model-to-model design (`docs/designs/2026-12-24-model-to-model-whole.md`),
stacked on #604 (steps 1 and 2).

**What it does.** An object, or a list of them, inside a JSON connection's record is read as any other object: fetched,
projected, filtered by, counted, at any depth. Plain values are read off the record, as steps 1 and 2 already read them. The
objects become rows of their own, reached by a step as a mapping's join is, so whatever reads a join reads them
(`docs/records/parity-program-2026-12-23/climb/nested-json-findings.md`).

**What it takes away.** Three refusals steps 1 and 2 left for this one: a list of objects used as a value, a value of some of
the objects, and a read of an object that may be none.

**What it changes outside JSON.** The size check of a document's value (`ListEncodings`), the order of a query over a payload
through a join to what the payload's own records hold (`DataSources`), and H2's `JSON_ARRAY_LENGTH`, which was written as a
function H2 does not have.

## Answers that move, for the owner

No answer the tests hold becomes another answer. **What they held as refused is now answered:**

- **33 questions** of `core/src/test/resources/model-to-model/` (30 of `nested-objects.txt`, 3 of `json-lists.txt`), each
  answer checked by hand.
- `JsonM2MIntegrationTest.aListOfObjectsAsAValueIsRefused` keeps its name and holds the answers: `$src.firms->size()` and
  `$src.firms.staff.name`.
- `LegendLiteGapTest.m2mComplexPropertyPassthrough` keeps its name: a fetch of an object the source passes on gives the
  object, as legend-engine does.

**One answer nobody tests moves, on DuckDB:** records read from a `file:` come back in the file's order, where they came in any.

## Two size pins rise, for the owner

Both are one family of the relational corpus, `graphFetch::tests::XStore::milestoning`, in a commit of their own:

| Database | Characters | Its plans' JSON |
|---|---|---|
| DuckDB | 1,952 -> 2,134 | 26,961 -> 27,717 |
| H2 | 2,589 -> 2,723 | 29,144 -> 29,856 |

Two of its fetches read a JSON document's records beside a table's rows and answer one text. **`main` (checked at a56b6101)
can give that text out of the document's order:** 20,000 records came back in shuffled blocks of 2,048 on DuckDB. It is now
written in the document's order (`ORDER BY` each record's place). On DuckDB, at 1,000,000 records, the two took the same
time. No answer of the corpus moves, and `ModelToModelOverJsonTest.aLongDocumentReadAsOneTextIsInItsOrder` fails without it.

Every other pin that moves goes down: a list read out of a document was checked twice for being an array.

## What still fails

21 of the 242 nested services: 19 refused by name (the size of a list two steps down, `first()` or `sortBy` of a list in a
projection, a child's own size), and **2 wrong**: `NJ_RootFilter_Deep_Tds` and `_Totals`, where a `~filter` two lists down
shares the projection's join, so rows go missing. legend-engine misses the same rows over tables. `main` refuses the two.

These two are all that is left of the 22 answers the design page says differ from the calculator.

Refused by name until step 5: the objects of a union several of whose members may keep one.

No new difference from legend-engine, so no register row.

## Proof

- The stress corpus on DuckDB, against `main`'s rows (steps 1 to 3 together): 352 more services right, none lost. Against
  #604 alone: 187 more right, none lost.
- legend-engine's own Pure tests, against #604 with the first commit here: 16 more the same, none fewer. 13 now lack only a
  checked fetch's source record, which is step 4.
- 730 questions of the model-to-model set, against #604: 147 refused ones answered, no answer lost or changed.
- 657 older probe queries, against #604: 31 refused ones answered; one answered wrongly before (`''`) is refused by name.
- 30 fetches over nested documents, asked of legend-engine 4.145.0 and lite: 25 the same, 4 lite refuses by name, 1 both
  fail (asked on steps 1 and 2's older head).

- `//core:core_tests_integration` on DuckDB: #604's own 4 failures at 0cf6d5bf5b, and no other. **Not done:** the H2 and
  SQLite floor lines, and a whole run of the lane tests, which waits for them.

## Windows

CI is Linux; the nightly checks the other platforms.

## Tier and design

Tier: 2
Design: docs/designs/2026-12-24-model-to-model-whole.md

## Independent review

To come once CI is green.

🤖 Generated with [Claude Code](https://claude.com/claude-code)

https://claude.ai/code/session_0195rQEkNmzrmp83Fk1HgqZ8
