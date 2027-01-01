# A list of nothing: Pure's answer in lite's and Pure's editions, legend-engine's in its own (2026-12-31)

**Not signed off yet.** A draft for the user, who gave its direction on 2026-12-31: "Yes make all the engine quirks on
engine door/edition", and asked what lite's edition should then answer. Nothing of it is built but a trial that is not
pushed (see "The trial").

## The problem

A firm with no employees, a person with no orders: a list of nothing. Three questions about it get one answer in Pure
and another in the SQL legend-engine writes, and `main` gives legend-engine's answer over tables and Pure's over JSON
records, to everyone:

| Asked of an owner with none | Pure | legend-engine over tables (run, 4.145.0 on DuckDB) | `main` over tables | `main` over records |
|---|---|---|---|---|
| `$f.employees.salary->sum()`, `->plus()` | `0` | no value | no value | `0` |
| `$f.employees.salary->sum() + 1` | `1` | no value | no value | `1` |
| `$f.employees.name->joinStrings(',')` | `''` | no value | no value | `''` |
| `Firm.all().employees->project(...)`, `->groupBy(...)`: the firm's row | no row | a row, a group, of empty values | the same | no row |
| `$f.employees.name->joinStrings('[', ',', ']')` | `'[]'` | `'['`, and `'[,['` for two names: wrong for every list | no value | `'[]'` |
| `$f.employees.ok->and()`, `->or()`, `.salary->times()` | `true`, `false`, `1` | no value, and a row for each item where there are some: not aggregated at all | no value | Pure's |
| `$f.employees->count()` | `0` | `1` | `0` (S22) | `0` |
| `$f.employees.salary->max()` | no value | no value | no value | no value |

(The run: `scripts/corpus/repro/sum-over-empty-to-many/` with a service for each function; `sum` is the upstream
finding F82, and two of legend-engine's own tests assert the `sum` and the row.)

So one query answers differently by where its data lives, and over tables lite's own edition does not give Pure's
answer. Of the lists sheet's 522 questions, 46 cells differ from Pure for this alone.

## The rule

**A function answers what its type promises, wherever the data lives; legend-engine's edition keeps what it answers
today.**

| | lite's edition, Pure's edition | legend-engine's edition |
|---|---|---|
| `sum`, `plus`, `times`, `joinStrings`, `and`, `or` of nothing | Pure's: `0`, `0`, `1`, `''` (or prefix and suffix), `true`, `false` | what it answers today, unchanged: inside a store query no value (legend-engine's SQL for `sum`, `plus` and a one-separator `joinStrings`; for the others legend-engine's own SQL is wrong for every list, and lite's answer of today stays); where legend-engine's own Java runs the code (a model to model mapping over JSON), Pure's |
| the rows after a step from the query's root (`Firm.all().employees->project(...)`, `->groupBy(...)`) | a row for each object reached: none for an owner with none | a row for an owner with none too, its values empty |
| `count`, `size` of nothing | `0` (unchanged: S22) | `0` (unchanged: S22, legend-engine's defect, not copied) |
| a `project` column that reads a list (`f \| $f.employees.name`) | the owner kept once, the value empty (unchanged: S153, Pure's own `project`) | the same |
| `max`, `min`, `average` of nothing | no value (Pure's own answer) | the same |

Why Pure's answer is the right one for lite, and not only because it is Pure's: `sum` is declared `Number[1]` and
`joinStrings` `String[1]`, so "no value" breaks the type, and everything computed from it goes empty with it
(`$f.employees.salary->sum() + 1` is no value, where it should be `1`). A row for an owner with none is a row for an
object that does not exist. And one program should have one answer, whether its data is in tables or in records.

## How: the edition's existing way, and three tests deleted

The edition already works this way for some thirty functions (`divide`, `toOne`, `slice`, `substring`, …): where
legend-engine's SQL answers differently from Pure, its edition's row names a function that means "as the database
answers" (`divideAsTheDatabase`), the type-checker writes that function in place of the code's, and it is turned back
into Pure's own wherever legend-engine's own Java runs the code (`OutsideAStoreQuery`). Nothing after the type-checker
sees an edition.

1. **The core's functions mean Pure's.** The planner's three tests of where the data lives go
   (`QuestionPlanner.answered`, `StoreResolver`'s aggregate reads, `SourceTrees.ofNone`): what a function answers of no
   values is one table (`Questions.ofNoValues`), read by all three.
2. **legend-engine's edition gets a row for each of the six**: `sumAsTheDatabase`, `joinStringsAsTheDatabase` and
   the rest, each declared beside its Pure function, each turned back outside a store query. The planner reads which
   function it is; it no longer asks where the data lives. So nothing legend-engine's edition answers today changes.
3. **A step's rows.** In legend-engine's edition the type-checker writes the `project` or `groupBy` that follows a step
   as legend-engine's own (it keeps a row for an owner with none), the way `slice` is held today (`TypedSlice.function`).
   The planner reads which function it is, where it decides today by the query's shape (`aRowForNone`).

No new mechanism: more rows of the kind the edition has, and one by-source rule deleted from the planner.

## What moves

- **legend-engine's own tests and the stress corpus: nothing.** They run in legend-engine's edition and keep their
  answers; two of its tests assert the answers kept (`testSubAggregationSumOnRelationMapping`: `'Firm A | TDSNull'`;
  `testPropertyProjectionQueryWithInnerJoinClassOwnedPropertyMappingTable`: three rows of `null`). The stress corpus's
  five services that expect `0` and get no value (the upstream finding F82) stay as they are for the same reason.
- **Lite's own recorded answers move to Pure's: 189 of the 4,528 worked answers** (the trial, asked one by one): 147 a
  `sum` or a joined text of nothing that was no value and is `0` or `''` (62 `sum`, 56 `joinStrings`, 29 both), 40 a
  row of nothing gone after a step, 2 a fetched total. 136 fetched questions of one file the trial's tool cannot ask
  are measured by the test itself when this is built. Every one moves to Pure's answer; none moves away from it.
- **The lists sheet: 384 cells right becomes 429, 55 wrong becomes 10**, and the 10 left are the five small faults
  below. **The model to model grid: 303 right becomes 310, 11 wrong becomes 4.**
- **SQL size**: one `coalesce` a value where such a function is asked of a list that may be empty. The size pins are
  measured when it is built; none of the queries the product's pins hold asks such a question, by a scan. A pin that
  rises is the user's to allow.
- **Signed text this replaces**: the line of `docs/designs/2026-12-25-a-question-is-a-query-of-its-own.md` "Kept as
  legend-engine has it: the row a query's own root keeps for an object that leads to none, its values empty; a sum, a
  maximum or a joined text of no values is null" becomes legend-engine's edition's alone (a dated amendment); the
  register's `function-of-a-missing-object` loses "keeps legend-engine's row for a person with none" for lite's and
  Pure's editions; two register rows are added, each with its answer by edition; `WorkedAnswersTest`'s header loses
  its sentence "Over tables a sum and a join of no values are no value".

## The trial

Four edits, not pushed (the planner's three tests of where the data lives made unconditional, and the kept row
switched off): everyone gets Pure's answer, which is what lite's and Pure's editions get under this page. It is the
measurement above, and it shows the change is small: the answers were already written (`Questions.ofNoValues`), and
only the choice of when to use them changes. Legend-engine's edition's functions and its row are the part still to
build.

## Not in this page

The lists sheet's other 19 cells, five small faults of their own causes (a question about a list as a group's key; a
list under `if`; a written list in one cell; an owner's value repeated; a cut after a step): fixed after this, with
the sheet as their test.

## For the user

Sign-off of the rule and the way above. It replaces one line of a design signed on 2026-12-25 and part of a register
row ruled the same day, on the user's word of 2026-12-31. Nothing else: legend-engine's edition answers as it does
today, so no difference from legend-engine is added.
