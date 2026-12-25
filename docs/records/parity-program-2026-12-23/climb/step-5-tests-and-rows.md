# Step 5 of model to model: its tests, and the register rows it needs (2026-12-25)

Prepared for the pull request that builds several lines and merges, explosions and subtypes
(`docs/designs/2026-12-24-model-to-model-whole.md`, signed 2026-12-25).

**In short.** 48 core tests are written, and the step's code passes all of them on DuckDB and SQLite, 23 of them on H2.
Asking legend-engine 53 more questions corrected two things the signed page rests on, both mine:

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

| Class | Tests | H2 |
|---|---|---|
| `ModelToModelMergeTest` | 19 | 14 pass: all over tables, 6 over JSON, and the refusals |
| `ModelToModelSeveralLinesTest` | 14 | 6 pass: all but 2 over tables |
| `ModelToModelExplosionTest` | 8 | 1 passes, the refusals |
| `ModelToModelSubtypesTest` | 7 | 2 pass |

H2's failures over JSON are one gap, which its lane lists already: lite does not read a document's list there yet. The two
over tables put rows together inside a value that reads the row around it, which H2 cannot do without LATERAL. Each has its
line in `core/src/test/resources/lanes/h2.txt`.

**What the step still refuses, by name:** an explosion of two lists side by side; one of a list written out in the line; one
whose property is of one value; one object given by several lines; a list property that several sets of a merge map; several
lines read as a column; and a checked fetch of a merge, which legend-engine fails on too.

**A checked fetch of an exploded class** gives legend-engine's answer: the source of each object is the whole object its element
is of, with what every line of the set reads, asked for or not.

The two known gaps in explosions, two lists side by side and a list written out in the line, have legend-engine's answers in
`step-5-answers.txt` (`XA/two_lists`, `XA/written_out`).

## The register rows

| Row | legend-engine | lite | On the signed page? |
|---|---|---|---|
| `merge-of-several-records` | one object, of the first record of each source; it raises where those do not match, whatever is read | one object a record of the first source. A source with no match, or two, raises when something is read of it | the first sentence only |
| `cuts-over-a-class-mapped-in-pure` | passes over `sortBy`, `take`, `limit`, `slice` and `drop`, and a filter before a cut | the objects are sorted and cut | yes, for explosions, with the wrong reason |
| `json-type-null` | a mapping's fetch fails with a NullPointerException | the connection's class | yes |
| `json-type-names-no-class` | the connection's class, silently | raises | yes; for the `engine` edition it is the open question 3 |
| `count-of-several-lines-in-a-derived-property` | `$this.kids->size()` counts 0, where the same count in a filter is 3 | 3 | **no** |

- **`first()` needs no new row:** `order-functions-over-stored-objects`, ruled 2026-12-24, covers it.
- **The cut's row need not wait for this step.** `main` sorts and cuts a class mapped in Pure today, exploded or not, and legend-engine
  does not. `scripts/corpus/parity/pure-rows.tsv` says so and the register does not. That row is owed now.
- **No row for an explosion's empty list or missing value, and no answer by edition.** legend-engine's own tests give both: a
  value an element does not have keeps its place (`testExplosion.pure:189`), and a source object with no element makes no
  object (`mft/rowExposion.pure`, whose second person has none). Lite gives the same, for everyone.

## For the owner

1. **The merge's row says more than the page.** Two parts are not on it: a second match raises, where legend-engine takes the
   first and says nothing; and a source nothing is read of is not checked, where legend-engine checks them all. I
   recommend both: the first hides data, and the second would join every source to every query.
2. **A count over several lines in a derived property** (3, not 0) is not on the page. I recommend 3: legend-engine's
   own filter counts 3 over the same objects.
3. **An `@type` that names nothing usable** (the page's question 3): I recommend raising for every edition. Keeping the
   silent answer for legend-engine's projects costs one more read of the edition, to keep a misread quiet.
