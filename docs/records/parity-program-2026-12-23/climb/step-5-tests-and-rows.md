# Step 5 of model to model: its tests, and the register rows it needs (2026-12-25)

Prepared for the pull request that builds several lines and merges, explosions and subtypes
(`docs/designs/2026-12-24-model-to-model-whole.md`, signed 2026-12-25). Nothing here is product code.

**In short.** 44 core tests are written. 37 pass on the spike; the other 7 are what the step still has to build. Asking
legend-engine 53 more questions corrected two things the signed page rests on, both mine:

1. **legend-engine does not cut the source's objects.** It passes over `take`, `limit`, `slice`, `drop` and `first`, and
   over a filter written before one, for any class mapped in Pure over JSON, exploded or not. Lite's answer on the page
   (the objects are cut) stays right; its reason, and how far the difference reaches, do not.
2. **There is no answer of Pure's to follow** for a merge, an explosion or an `@type`. legend-pure parses and checks the
   first two and never runs them. What the page calls Pure is, each time, a second and older piece of legend-engine: the
   executor in `core/store/m2m/inMemory.pure`, and the reader `fromJson` of its JSON module.

## The tests

In `core/src/test/java/com/legend/integration/`. Each says beside it where its answer comes from: legend-engine's own
answer to the same fetch, a register row, or the rule that an object made is an object like any other, where legend-engine
answers nothing.

| Class | Tests | On the spike: DuckDB, SQLite | H2 |
|---|---|---|---|
| `ModelToModelMergeTest` | 16 | 12 pass | 9 pass: all over tables, 5 over JSON |
| `ModelToModelSeveralLinesTest` | 14 | 13 pass | 5 pass: over tables all but the 2 that join two lists |
| `ModelToModelExplosionTest` | 7 | 6 pass | none: each reads a list in a JSON document |
| `ModelToModelSubtypesTest` | 7 | 6 pass | 1 passes |

H2's failures over JSON are one gap its lane already lists for nested JSON: lite does not write a list's places there yet.
The two over tables are the spike's own fault. It joins lists after they are JSON; joined before, they need no list.

**The 7 that are red, which the step must turn green:**

| Test | The spike today | Wanted |
|---|---|---|
| `aSourceWithNoRecordOfTheObjectsRaises` | nulls; a nested merge does not look at its condition at all | an error, as legend-engine |
| `aSourceWithTwoRecordsOfTheObjectsRaises` | two objects | an error |
| `anObjectNoSourceHoldsIsNone` | `{"street":null,"post":null}` | `null` |
| `aTypeThatNamesNoClassOfTheConnectionsRaises` | the connection's class | an error naming the type |
| `aPropertyTwoOfTheSetsMapIsRefused`, `severalLinesForOneObjectAreRefusedByName`, `anotherExplosionIsRefusedByName` | refused, for a reason that is not the reason | refused, naming the property and why |

The two known gaps in explosions, two lists side by side and a list written out in the line, have legend-engine's answers in
`step-5-answers.txt` (`XA/two_lists`, `XA/written_out`). They stay refused unless the step reaches them.

## The register rows

| Row | legend-engine | lite | On the signed page? |
|---|---|---|---|
| `merge-of-several-records` | one object, of the first record of each source; it raises where those do not match, whatever is read | one object a record of the first source. A source with no match, or two, raises when something is read of it | the first sentence only |
| `cuts-over-a-class-mapped-in-pure` | passes over `take`, `limit`, `slice` and `drop`, and a filter before them | the objects are cut | yes, for explosions, with the wrong reason |
| `json-type-null` | a mapping's fetch fails with a NullPointerException | the connection's class | yes |
| `json-type-names-no-class` | the connection's class, silently | raises | yes; for the `engine` edition it is the open question 3 |
| `count-of-several-lines-in-a-derived-property` | `$this.kids->size()` counts 0, where the same count in a filter is 3 | 3 | **no** |

- **`first()` needs no new row:** `order-functions-over-stored-objects`, ruled 2026-12-24, covers it.
- **The cut's row need not wait for this step.** `main` cuts a class mapped in Pure today, exploded or not, and legend-engine
  does not. `scripts/corpus/parity/pure-rows.tsv` says so and the register does not. That row is owed now.
- **No row for an explosion's empty list or missing value, and no answer by edition.** legend-engine's own tests give both: a
  value an element does not have keeps its place (`testExplosion.pure:189`), and a source object with no element makes no
  object (`mft/rowExposion.pure`, whose second person has none). The spike gives the same, for everyone.

## For the owner

1. **The merge's row says more than the page.** Two parts are not on it: a second match raises, where legend-engine takes the
   first and says nothing; and a source nothing is read of is not checked, where legend-engine checks them all. I
   recommend both: the first hides data, and the second would join every source to every query.
2. **A count over several lines in a derived property** (3, not 0) is not on the page. I recommend 3: legend-engine's
   own filter counts 3 over the same objects.
3. **An `@type` that names nothing usable** (the page's question 3): I recommend raising for every edition. Keeping the
   silent answer for legend-engine's projects costs one more read of the edition, to keep a misread quiet.
