# The description of step 5's pull request, ready to open (2026-12-25)

Title: **Model to model: merges, several lines, explosions and subtypes**

## What this closes

none: not a workplan change. Step 5 of the model-to-model design (`docs/designs/2026-12-24-model-to-model-whole.md`),
stacked on steps 3 and 4.

**What it does.** Four things a set mapped in Pure can say, which lite refused or misread, are answered:

- **A merge** (`merge_...([p1,p2],{a,b| $a.id == $b.id})`) is one set over its first source. The other sources are reached
  from it by what the merge's condition says, as a join is.
- **Several lines for one property** give all their objects. The lines are put together as rows before any is written.
- **An explosion** (`full*: $src.staff.full`) makes an object of each element of the list.
- **A document's `@type`** says which subclass a record is of, by path or by simple name.

## Tests whose expected answer moves

| Test | Before | Now | legend-engine |
|---|---|---|---|
| `M2MPropertyMappedTwiceTest.anObjectsPropertyIsRefusedWhereAQueryReadsIt`, now `anObjectsPropertyHoldsThoseOfTheRootsSet` | refused | the objects of the lines that go to the class's root set | the same |
| `LegendLiteGapTest.m2mExplosion` | the class is refused | removed: `ModelToModelExplosionTest` has the answers | the same |
| `MappingNormalizerTest.m2mExplosion_...` | the set is refused when the model is read | the set keeps which lines are exploded; one over a single value makes one object | the same |
| `LegendLiteGapTest.m2mComplexPropertyPassthrough` (steps 3 and 4) | a fetch of an object passed on is refused | removed: `ModelToModelOverJsonTest.anObjectOfTheSourceIsPassedOn` has the answer | the same |
| `JsonSourceFrameArrayTextTest.theFrameIsThePayloadsDataSource` (steps 3 and 4) | a frame's bindings are its class's properties, `a` and `b` | and, by names no property has, the record's place, number and text | not an answer: lite's own shape |

`M2MPropertyMappedTwiceTest.soIsAMilestonedPropertysAllVersions` keeps its wording; an earlier commit had changed it.

## Differences from legend-engine: five rows, each for the owner's ruling

| Row | legend-engine | lite |
|---|---|---|
| `merge-of-several-records` | one object, of the first record of each source | one object a record of the first source; a source with no match, or two, raises when something is read of it |
| `cuts-over-a-class-mapped-in-pure` | passes over `sortBy`, `take`, `limit`, `slice`, `drop` | sorts and cuts, as `main` does already |
| `json-type-null` | fails with a NullPointerException | the connection's class |
| `json-type-names-no-class` | the connection's class, silently | raises |
| `count-of-several-lines-in-a-derived-property` | 0, where a filter counts 3 | 3 |

## Still refused, by name

An explosion of two lists side by side, of a list written out in the line, or of a value that may be none. One object
given by several lines. A list property that several sets of a merge map. Several lines read as a column. A checked fetch of
a merge, which legend-engine fails on too.

## Proof

- 49 new tests in `ModelToModelMergeTest`, `ModelToModelSeveralLinesTest`, `ModelToModelExplosionTest` and
  `ModelToModelSubtypesTest`: all on DuckDB and SQLite, 24 on H2. The other 25, with 2 more, have lines in the H2 lane's
  floor, each with its measured reason.
- The stress corpus, steps 1 to 5 together against `main`'s rows: 376 more services pass, none is lost.
- legend-engine's own Pure tests, steps 1 to 5 together: 118 more pass, none is lost.

## Windows

CI is Linux; the nightly checks the other platforms.

## Tier and design

Tier: 2
Design: docs/designs/2026-12-24-model-to-model-whole.md

🤖 Generated with [Claude Code](https://claude.com/claude-code)

https://claude.ai/code/session_0195rQEkNmzrmp83Fk1HgqZ8
