# Model to model: the same questions asked of `main` and of this branch (working material)

425 queries over mapped classes that no test in the repository asks, each run on DuckDB on `main` (ce1cc60778) and on
this branch (d1bf1eea). One file an area: associations between sets (`a2`), dates (`b`), unions (`c`), checked fetches
(`d`), chains of mappings (`e`), JSON sources (`f`), lists (`g`), kinds of property (`h`), the source's own queries
(`j`), passed-on objects, filters and aggregates (`k`). `answers/` holds what each side said; a line that starts `!!`
is a refusal.

| | queries |
|---|---|
| the same answer | 179 |
| refused on both | 98 |
| answered here, refused on `main` | 96 |
| answered on `main`, refused here | 39 |
| answered differently | 13 |

Of the 13: 7 are wrong here with no error (a checked fetch's defects, 6; a union's row written twice, 1), 2 are
right here and wrong on `main`, 3 are wrong on both, 1 is a list of one written as its value.

These are to become tests, or go, before any pull request. `Probe.java.txt` is the program that asked them.

## Checked on the same day

- **The lean SQL pins that rise.** `milestonedSourceToNonMilestonedTargetProperty` (1467 to 1627 characters on
  DuckDB): two of its three statements write a list of values as `to_json(list(v ORDER BY the child's key))`, 80
  characters more each, where `main` writes `json_group_array(v)` and leaves the order to the database. The third is
  the same on both. `nonMilestonedSourceToMilestonedTargetProperty` (539 to 561): the child no version matches is
  written `WHERE t0.name = t1.name AND FALSE`, where `main` writes `WHERE FALSE`. The record gives the first reason
  for both groups; the second group's is the kept correlation.
- **The two Pure tests that differ by a DateTime's digits.** The row that speaks of a graph fetch's dates and their
  digits is S121 (pending), not S118, which is a value's and a TDS cell's.
- **`KeptDuckDbFilesTest`** fails the same way on `main` in this container, which runs as root: not this branch.
- **`ClassSourceTest.composedWithNoRuntime`**, which the branch deleted, fails when put back without its line about
  `over()`: a `NullPointerException` in `ClassSources.build`. A mapped class's rows are now planned by the resolver,
  which a `ClassSources` alone does not have. One caller in the product reads a class's source with no runtime
  (`ObjectReferenceDecode`); whether it can meet a mapped class is not checked.
