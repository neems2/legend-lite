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
