# A list of nothing: Pure's answer in lite's and Pure's editions, legend-engine's in its own (2026-12-31, amended 2027-01-01)

**Not signed off yet.** A draft for the user, who gave its direction on 2026-12-31: "Yes make all the engine quirks on
engine door/edition", and on 2027-01-01 put it first in the order of what is left of model to model ("We need to write
this down so we don't stray, then do it"). Amended that day, after an independent read of the page and a run of
legend-engine itself on each question (`docs/records/parity-program-2026-12-23/model-to-model/list-of-nothing/`):
what changed is under "Amended". Nothing of it is built but a trial (see "The trial").

## The problem

A firm with no employees, a person with no orders: a list of nothing. Pure gives one answer to a question about it.
Legend-engine gives two, by where its code runs: the SQL it writes inside a store query answers one way, and its own
Java, which runs a mapping written in Pure when its objects are fetched, answers as Pure does. `main` gives a third
mix, by where the data lives and by how the query is written.

One mapping, `total: $src.orders.qty->sum()` and the like, over the same tables, a person with no orders (asked of
legend-engine 4.145.0 and of `main`, 2027-01-01; the 67 questions are `use-cases/list-of-nothing`):

| Of a list of nothing | Pure | legend-engine, fetched (its Java) | legend-engine, as columns (its SQL) | `main`, fetched | `main`, as columns | `main` from JSON |
|---|---|---|---|---|---|---|
| `->sum()`, `->plus()` | `0` | `0` | no value | **no value** | no value | `0` |
| `->sum() + 1` | `1` | `1` | no value | **no value** | no value | `1` |
| `->joinStrings(',')`, `->joinStrings()` | `''` | `''` | no value | `''` | no value | `''` |
| a text's `->plus()` | `''` | `''` | no value | fails inside the database, for every list (`sum(VARCHAR)`) | the same | `''` |
| `->joinStrings(',')->length()` | `0` | `0` | no value | `0` | no value | `0` |
| `->joinStrings('[', ',', ']')` | `'[]'` | `'[]'` | wrong for every list: the prefix and the suffix are lost (`pen,ink`) | `'[]'` | `'[]'` | `'[]'` |
| `->times()` | `1` | `1` | wrong for every list: a row for each item, not multiplied | **no value** | no value | `1` |
| `->and()`, `->or()` | `true`, `false` | `true`, `false` | wrong for every list: a row for each item | `true`, `false` | no value | `true`, `false` |
| `->size()`, `->count()` | `0` | `0` | `1` from a relational mapping (S22); through a mapping in Pure its SQL fails | `0` | `0` | `0` |
| `->max()`, `->min()` | no value | no value | no value | no value | no value | no value |
| `->average()` | raises ("Mean of an empty set") | `0.0` | no value | no value | no value | no value |

And two more, of a query over the table's own class:

| | Pure | legend-engine (its SQL) | `main` over tables | `main` from JSON |
|---|---|---|---|---|
| `Firm.all().employees->project(...)`, `->groupBy(...)`: the firm's row | no row | a row, a group, of empty values | the same | no row |
| a group's total whose every value is absent, `groupBy(..., agg(e\|$e.bonus, y\|$y->sum()))` | `0` | no value | no value | no value |

So on `main` one line of a mapping answers `''` when it is fetched and no value as a column; a property declared
`Integer[1]` holds no value in a fetch over tables, where Pure and legend-engine both hold `0` (the cells in bold);
and over tables lite's own edition does not give Pure's answer. Of the lists sheet's 522 questions, 46 cells differ
from Pure for this alone.

## The rule

**A function answers what its type promises, wherever the data lives and however the query is written. Legend-engine's
edition keeps its SQL's answer inside a store query where that answer is one it means, and Pure's where its own Java
runs the code.**

| | lite's edition, Pure's edition | legend-engine's edition |
|---|---|---|
| `sum`, `plus` of numbers, `joinStrings` with no separator or one, a text's `plus`, of nothing | Pure's: `0`, `''` | inside a store query no value, as its SQL answers, unchanged; where legend-engine's own Java runs the code (a mapping in Pure whose objects are fetched, over tables as over JSON), Pure's. **The fetch over tables changes: it is no value on `main`** |
| `times`, `and`, `or`, `joinStrings` with a prefix and a suffix, of nothing | Pure's: `1`, `true`, `false`, the prefix and the suffix | **Pure's too** (see "The four that legend-engine's SQL gets wrong") |
| a group's total whose every value is absent | Pure's: `0`, `''` | no value, as its SQL answers, unchanged |
| the rows after a step from the query's root (`Firm.all().employees->project(...)`, `->groupBy(...)`) | a row for each object reached: none for an owner with none | a row for an owner with none too, its values empty, unchanged |
| `count`, `size` of nothing | `0` (unchanged: S22) | `0` (unchanged: S22, legend-engine's defect, not copied) |
| a `project` column that reads a list (`f \| $f.employees.name`) | the owner kept once, the value empty (unchanged: S153, Pure's own `project`) | the same |
| `max`, `min` of nothing | no value (Pure's own answer: they are declared `[0..1]`) | the same |
| `average` of nothing | no value, unchanged (register S19): Pure raises, legend-engine's SQL has no value, its Java `0.0` | the same |

Why Pure's answer is the right one for lite, and not only because it is Pure's: `sum` is declared `Number[1]` and
`joinStrings` `String[1]`, so "no value" breaks the type, and everything computed from it goes empty with it
(`$f.employees.salary->sum() + 1` is no value, where it should be `1`; a filter `->sum() == 0` finds nobody). A row for
an owner with none is a row for an object that does not exist. And one program should have one answer, whether its
data is in tables or in records, fetched or read as columns.

`average` is left as it is, and it is the one function here whose answer is not what its type promises (`Float[1]`).
Pure's answer is an error, which would fail a whole query for one owner with none; legend-engine's own two answers
disagree with each other; lite's no value is the recorded row S19. It can be looked at again on its own.

### The four that legend-engine's SQL gets wrong

`times`, `and`, `or` and a `joinStrings` with a prefix and a suffix: inside a store query legend-engine's SQL for them
is wrong for every list, not only for one of nothing (a row for each item, or the prefix and the suffix lost). Lite
does not copy that (the user, 2026-12-24: legend-engine's bugs are not copied), so in legend-engine's edition lite's
answer for a list of one or more is already Pure's. For a list of nothing it is no value on `main`, which is neither
legend-engine's answer nor Pure's. This page gives it Pure's answer there too: the upstream-fidelity tenet's rule for a
departure that is a bug of legend-engine's. The other way is to keep no value for these four in legend-engine's
edition; it costs four more functions of the edition and keeps an answer that no upstream gives.

### A group's total

`groupBy` with `agg(e|$e.bonus, y|$y->sum())`, a group where no row has a bonus: Pure's `0`, by the same rule, in
lite's and Pure's editions. It is written as one `coalesce` around the total, and only where the value that is totalled
may be absent (its multiplicity is not `[1]`): a total of a value every row has cannot be of nothing, since a group
has a row. A joined text of a group follows the same way. Legend-engine's edition keeps its SQL's no value.

## How: the edition's existing way, and three tests deleted

The edition already works this way for some thirty functions (`divide`, `toOne`, `slice`, `substring`, …): where
legend-engine's SQL answers differently from Pure, its edition's row names a function that means "as the database
answers" (`divideAsTheDatabase`), the type-checker writes that function in place of the code's, and it is turned back
into Pure's own wherever legend-engine's own Java runs the code (`OutsideAStoreQuery`). Nothing after the type-checker
sees an edition.

1. **The core's functions mean Pure's.** The planner's three tests of where the data lives go
   (`QuestionPlanner.answered`, `StoreResolver`'s aggregate reads, `SourceTrees.ofNone`): what a function answers of no
   values is one table (`Questions.ofNoValues`), read by all three. The third of them is no edition's matter: a
   fetched line of a mapping in Pure is where legend-engine's own Java runs, so every edition gets Pure's answer there.
2. **Legend-engine's edition gets a row for each function whose SQL answer it means:** `sumAsTheDatabase`,
   `plusAsTheDatabase`, `joinStringsAsTheDatabase`, each declared beside its Pure function, each turned back outside a
   store query. The planner reads which function it is; it no longer asks where the data lives.
3. **A step's rows.** In legend-engine's edition the type-checker writes the `project` or `groupBy` that follows a step
   as legend-engine's own (it keeps a row for an owner with none), the way `slice` is held today (`TypedSlice.function`).
   The planner reads which function it is, where it decides today by the query's shape (`aRowForNone`).
4. **A group's total** is the aggregate's own lowering: Pure's function writes the `coalesce` where its value may be
   absent, the edition's function does not.

No new mechanism: more rows of the kind the edition has, and one by-source rule deleted from the planner.

## What moves

- **Legend-engine's own tests and the stress corpus: nothing is expected to.** They run in legend-engine's edition
  and keep their answers; two of its tests assert the answers kept (`testSubAggregationSumOnRelationMapping`:
  `'Firm A | TDSNull'`; `testPropertyProjectionQueryWithInnerJoinClassOwnedPropertyMappingTable`: three rows of
  `null`). The stress corpus's five services that expect `0` and get no value (the upstream finding F82) stay as they
  are for the same reason. Two things can move a test of legend-engine's, and both are measured when it is built: a
  fetched line of a mapping in Pure over tables (no value becomes `0`, which is legend-engine's own answer), and the
  four functions above.
- **Lite's own recorded answers move to Pure's: 187 of the suite's 4,922** (the trial on `main` of 2027-01-01, on
  DuckDB; 169 on H2 and 188 on SQLite): 69 a joined text of nothing that was no value and is `''`, 67 a total that was
  no value and is `0` (a product, `1`), 2 both, 46 a row of nothing gone after a step, 2 an `and` or an `or`, 1 a
  filter by a total that now finds the owner with none. 62 answers that the suite records as wrong become right (49 of
  the lists sheet's, 13 of the model to model sheets'), and none becomes wrong. A group's total and a text's `plus()`
  are not in the trial; their answers are counted when they are built.
- **SQL size**: one `coalesce` a value where such a function is asked of a list that may be empty. The size pins are
  measured when it is built; none of the queries the product's pins hold asks such a question, by a scan. A pin that
  rises is the user's to allow.
- **Signed text this replaces**: the line of `docs/designs/2026-12-25-a-question-is-a-query-of-its-own.md` "Kept as
  legend-engine has it: the row a query's own root keeps for an object that leads to none, its values empty; a sum, a
  maximum or a joined text of no values is null" becomes legend-engine's edition's alone (a dated amendment); the
  register's `function-of-a-missing-object` loses "keeps legend-engine's row for a person with none" for lite's and
  Pure's editions; register rows are added, each with its answer by edition (a total and a joined text of nothing; the
  rows after a step; the four that legend-engine's SQL gets wrong); `WorkedAnswersTest`'s header loses its sentence
  "Over tables a sum and a join of no values are no value".

## The trial

Four edits, not for landing (the planner's three tests of where the data lives made unconditional, and the kept row
switched off): everyone gets Pure's answer, which is what lite's and Pure's editions get under this page. It is the
measurement above, and it shows the change is small: the answers were already written (`Questions.ofNoValues`), and
only the choice of when to use them changes. Legend-engine's edition's functions, its row and the group's total are
the part still to build.

## Amended, 2027-01-01

An independent read of the page found three faults, and a run of legend-engine itself settled them:

1. **`average`.** The page called no value "Pure's own answer" for `max`, `min` and `average`. It is for `max` and
   `min`; Pure's `average` of nothing raises. Lite's no value there is the register's row S19, and stays.
2. **A group's total** was not said. It is in the rule now.
3. **A fetched line of a mapping in Pure over tables, in legend-engine's edition,** was not said, and `main` holds no
   value there for a number "as legend-engine has it over tables". Legend-engine itself answers `0` there: its own
   Java runs the mapping. So this is wrong on `main` in every edition, and the rule's first row says so.

And one thing the run showed that the page had as "lite's answer of today stays": the four functions legend-engine's
SQL gets wrong, now a section of their own with a recommendation.

## Not in this page

The lists sheet's other 19 cells, five small faults of their own causes (a question about a list as a group's key; a
list under `if`; a written list in one cell; an owner's value repeated; a cut after a step): fixed after this, with
the sheet as their test.

## For the user

Sign-off of the rule and the way above, with three choices in it, each with the page's recommendation:

1. **The four that legend-engine's SQL gets wrong** (`times`, `and`, `or`, a `joinStrings` with a prefix and a
   suffix), of nothing, in legend-engine's edition: Pure's answer (recommended), or no value as on `main`.
2. **A group's total whose every value is absent:** Pure's `0` in lite's and Pure's editions (recommended), or left as
   it is.
3. **`average` of nothing:** left as it is, no value (recommended), or looked at now.

It replaces one line of a design signed on 2026-12-25 and part of a register row ruled the same day, on the user's
word of 2026-12-31.
