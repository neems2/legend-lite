# A list of nothing: Pure's answer in lite's and Pure's editions, legend-engine's in its own (2026-12-31, amended 2027-01-01)

**Signed off:** the user, 2027-01-02: "Yes to all three, merge 815 and start piece 2" (asked: "Do you sign off the
list-of-nothing design page with the three recommended choices, so I add your sign-off line and merge pull request
#815?"; the three choices are under "For the user", the recommendation taken in each).

The user gave its direction on 2026-12-31: "Yes make all the engine quirks on
engine door/edition", and on 2027-01-01 put it first in the order of what is left of model to model ("We need to write
this down so we don't stray, then do it"). Amended that day, after an independent read of the page and a run of
legend-engine itself on each question (`docs/records/parity-program-2026-12-23/model-to-model/list-of-nothing/`):
what changed is under "Amended". Its first part is built (pull request #815): the totals and the joined
texts (see "As built, 2027-01-01", which also changes two things this page said). The rows after a step are the
second part, built too (see "As built, 2027-01-02: the rows after a step").

## The problem

A firm with no employees, a person with no orders: a list of nothing. Pure gives one answer to a question about it.
Legend-engine gives two, by where its code runs: the SQL it writes inside a store query answers one way, and its own
Java, which runs a mapping written in Pure when its objects are fetched, answers as Pure does. `main` gives a third
mix, by where the data lives and by how the query is written.

One mapping, `total: $src.orders.qty->sum()` and the like, over the same tables, a person with no orders (asked of
legend-engine 4.145.0 and of `main`, 2027-01-01; the questions are among `use-cases/list-of-nothing`'s):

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
| a group's total whose every value is absent | **no value, unchanged, where Pure answers `0`** (see "A group's total") | no value, as its SQL answers, unchanged |
| the rows after a step from the query's root (`Firm.all().employees->project(...)`, `->groupBy(...)`): the second part | a row for each object reached: none for an owner with none | a row for an owner with none too, its values empty, unchanged |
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

`groupBy` with `agg(e|$e.bonus, y|$y->sum())`, a group where no row has a bonus: Pure answers `0`, and lite answers no
value in every edition, as on `main`. **This page leaves it so.** The first draft gave it Pure's `0` in lite's and
Pure's editions, as one `coalesce` around the total. Building it showed why not yet: the SQL door writes Pure's `sum`
for SQL's `SUM`, and Pure's `joinStrings` for its `string_agg`, in lite's edition, and SQL's own answer for such a
group is `NULL`. The `coalesce` would change what SQL queries answer. The way there is for the SQL door to write the
function that answers as the database does, which this page's build makes; then the aggregate can mean Pure's for
Pure's code. It is a step of its own, and it is recorded as a difference until then (register:
`group-total-of-nothing`).

## How: the edition's existing way, and three tests deleted

The edition already works this way for some thirty functions (`divide`, `toOne`, `slice`, `substring`, …): where
legend-engine's SQL answers differently from Pure, its edition's row names a function that means "as the database
answers" (`divideAsTheDatabase`), the type-checker writes that function in place of the code's, and it is turned back
into Pure's own wherever legend-engine's own Java runs the code (`OutsideAStoreQuery`). Nothing after the type-checker
sees an edition.

1. **The core's functions mean Pure's.** What Pure's function answers of no values no longer depends on where the
   data lives. Where the list is other rows, the planner's three places that ask it (`QuestionPlanner.answered`,
   `StoreResolver`'s aggregate reads, and a function of all the values a query reads, `StoreResolver.ofNoRows`) read
   one table of it (`Questions.ofNoValues`). Where it is one value that may be absent (`$p.firm.size->sum()`,
   `$p.firm.city->plus()`), the lowering of Pure's `sum` and of its `plus`, a number's and a text's, answers `0` and
   `''`. A fetched line of a mapping in
   Pure is where legend-engine's own Java runs, so its code is Pure's own functions in every edition and it needs no
   place of its own: the planner's third place (`SourceTrees.ofNone`) is deleted.
2. **Legend-engine's edition gets a row for each function whose SQL answer it means:** `sumAsTheDatabase`,
   `plusAsTheDatabase`, `textPlusAsTheDatabase`, `joinStringsAsTheDatabase` (ten signatures), each declared beside its
   Pure function, each lowered exactly as its Pure function is, each turned back outside a store query. They are chosen
   by one fact of the call's types: its list is read from data, never written out by the code, so `a + b` and
   `[1, 2]->sum()` are Pure's own in every edition. The planner reads which function it is. For the edition's
   function alone it still reads whether the list is of a JSON document (records, or a table's JSON column): there it
   answers Pure's, as legend-engine's edition does on `main`, and over tables no value. So legend-engine's edition
   answers inside a store query exactly as on `main`.
3. **A step's rows: the second part.** In legend-engine's edition the `project` or `groupBy` that follows a step keeps
   a row for an owner with none. A step's `project` is a node, not a call, so the node has to hold the edition's
   choice, the way a slice holds its function (`TypedSlice.function`); the planner then reads it, where it decides
   today by the query's shape (`aRowForNone`). It touches two typed nodes and every place that makes one, and moves 46
   answers of its own: a pull request of its own, after the first.

No new mechanism: more rows of the kind the edition has, and one by-source rule deleted from the planner.

## What moves

- **Legend-engine's own tests and the stress corpus: nothing is expected to.** They run in legend-engine's edition
  and keep their answers; two of its tests assert the answers kept (`testSubAggregationSumOnRelationMapping`:
  `'Firm A | TDSNull'`; `testPropertyProjectionQueryWithInnerJoinClassOwnedPropertyMappingTable`: three rows of
  `null`). The stress corpus's five services that expect `0` and get no value (the upstream finding F82) stay as they
  are for the same reason. Two things can move a test of legend-engine's, and both are measured when it is built: a
  fetched line of a mapping in Pure over tables (no value becomes `0`, which is legend-engine's own answer), and the
  four functions above.
- **Lite's own recorded answers move to Pure's: 187 of the suite's 4,922 in all** (the trial on `main` of 2027-01-01,
  on DuckDB; 169 on H2 and 188 on SQLite), 62 of them answers the suite records as wrong that become right, none
  becoming wrong. **The first part moves 124 of `main`'s recorded answers** (as built, on DuckDB and on SQLite; 109 on
  H2): 64 a joined text of nothing that was no value and is `''`, 52 a total that was no value and is `0`, 8 both; 38
  of them are answers the suite records as wrong that become right, and none becomes wrong. The products, the `and`s
  and `or`s, the filter by a total, a total and a joined text of one value that may be absent, and the same functions
  of all the values a query reads are among `use-cases/list-of-nothing`'s 115 questions, new with it. One test of lite's own moves with them
  (`WhenSubTypeIntegrationTest`: a garage with no truck, the total of its trucks' payloads, no value to `0`). The other
  46, a row of nothing gone after a step, move with the second part. And a text's `plus()` of a list over tables,
  which failed inside the database, answers.
- **SQL size**: one `coalesce` a value where such a function is asked of a list that may be empty. No size pin
  rises: the product's SQL for the 3,527 queries its pins hold is `main`'s, character for character, and the corpus's
  families measure as on `main`.
- **Guards that move with it, each by its dated note** (2027-01-01): the census of functions upstream does not
  declare, 195 to 203 (the ten of legend-engine's edition, two under the old ceiling); seven of legend-engine's tests
  on each database whose computed property totals or joins a list, planned by the product with Pure's function and
  by legend-engine's door with its edition's, held as the door-parity pins hold every meaning the edition writes; the
  Cypher showcase's SQL, one `coalesce` (a joined text of no labels is `''`); and two stress tests that were wrong
  and are right on DuckDB (`MXC_Sliced_TreeKept_Union_Link1`, `MXC_Sliced_Tree_Included_Many2`).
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

## As built, 2027-01-01

The first part is built: the ten functions of legend-engine's edition, the planner's three tests of where the data
lives deleted, and a text's `plus()` of a list over tables answering. Building it changed two things this page said,
both above now: **a group's total is left as it is** (the SQL door), and **the rows after a step are a second pull
request** (a node, not a call). Asked in legend-engine's edition, what it answers:

| A line of a mapping in Pure, or a query's own code | `main`, legend-engine's edition | built, legend-engine's edition |
|---|---|---|
| a query's own total or joined text of nothing over tables, in a column, a filter, a sort, under another function | no value | no value, unchanged |
| the same over JSON records or a table's JSON column | Pure's | Pure's, unchanged |
| a mapping's line through a chain of mappings, as columns | no value | no value, unchanged (legend-engine's SQL) |
| a mapping's line, its objects fetched | **no value** for a number, `''` for a text | `0`, `''` (legend-engine's own Java) |
| `times`, `and`, `or` of nothing, as columns | no value | Pure's: `1`, `true`, `false` |

**One value that may be absent** (`$p.firm.size->sum()`, `->plus()`, `$p.firm.city->plus()`, the firm optional)
follows the same rule, found when the pull request's checks first ran, and for a text's `plus()` by its review:
Pure's `0` and `''` in lite's and Pure's editions, fetched, as a column and in a filter alike; no value in
legend-engine's edition inside a store query, as on `main`. Its product (`->times()`) is
left as on `main`, no value in every edition: `times` has no function of legend-engine's edition, and for one value
legend-engine's SQL is right wherever the value is there (`FOLLOW-UPS.md`).

**A function of all the values a query reads** (`|Person.all()->filter(...).orders.qty->sum()`, a query's root)
follows the rule too, found by the review: of nothing it was no value, and is Pure's `0`, `''`, `1`, `true` and
`false` in lite's and Pure's editions. Legend-engine's edition keeps no value there for a total and a joined text, as
on `main`, and gets Pure's for `times`, `and` and `or`, as in a column. Legend-engine's own answer there could not be
read: its test runner fails on one value read from tables, for each of 26 questions, as a service's test and as a
function's (`list-of-nothing/root-questions.py`, `answers.txt`). A list held in a `let` and then totalled
(`let q = ...orders.qty; $q->sum()`) is Pure's in legend-engine's edition too, where it was no value: the call is of
a variable, outside a store query, and legend-engine itself cannot run it ("Unable to convert RelationalResult to
java.util.List", five questions). The query's values may be written in it or passed as its parameters: a parameter
is no row, and the resolver keeps a lambda's variable apart from one as it does from a `let`, found by the second
look of the review (`ListOfNothingOfAQueryTest`). And two answers there were wrong for every
list: a text's `plus()`, which this page made join at all, and a `joinStrings()` with no separator joined with the
database's own comma (`pen,ink`; on H2 the statement failed), where both join with none (`penink`).

One shape answers otherwise than on `main` and has no answer of legend-engine's to compare with: a class mapped in
Pure over classes of the same mapping, with no chain of mappings named in the runtime, read as columns. Legend-engine
cannot run it (it needs the connection of a chain). Lite places such a mapping's code where legend-engine's own Java
would run it, so it answers Pure's `0` there in every edition.

## As built, 2027-01-02: the rows after a step

The second part is built as point 3 of "How" says. A typed `project` and a typed `groupBy` hold the function they
mean, as a slice does (`TypedProject.function`, `TypedGroupBy.function`). Legend-engine's edition's rows turn Pure's
`project` and `groupBy` of objects into `meta::legend::lite::projectAsTheDatabase` and
`groupByOverInstancesAsTheDatabase`; outside a store query they are turned back, as every function of the edition is.
The planner joins a step's objects on from the left for those two functions alone, where it decided by the query's
shape. A project or a groupBy the planner makes for itself, to read a list of values or to count (no rows of a
query's answer: the reader drops an empty value), is planned as before, by the database's function, so its SQL is
`main`'s; the one it makes to read the rows a `groupBy` groups (a union of sets) is joined as the `groupBy` is.

What it answers, person 2 having no orders (legend-engine's own runner on the same questions:
`list-of-nothing/step-questions.py`, `answers.txt`):

| The query | lite's and Pure's editions | legend-engine's edition, and legend-engine |
|---|---|---|
| `Person.all().orders->project([o\|$o.item], ['item'])`, and `project(~[...])` | a row for each order | and a row of no value for person 2 |
| `Person.all().orders->groupBy([o\|$o.item], [agg(o\|$o.qty, y\|$y->sum())], ...)` | a group for each item | and a group of no key |
| `Person.all()->filter(p\|$p.id == 2).orders->project(...)` | no row | one row of no value |
| `Person.all().firm->project(...)`, a step to at most one | a row for each firm reached | and a row for each person with none |
| `Person.all().orders.parts->project(...)`, two steps | a row for each part | and a row for each order and person with none |
| `Person.all()->project([p\|$p.id, p\|$p.orders.item], ...)`, a column that reads a list | person 2 kept, the value empty (Pure's own `project`) | the same |

Measured, on DuckDB, H2 and SQLite alike: **45 of `main`'s recorded answers move** in lite's edition, each a row of
nothing gone (this page said 46): 22 the suite records as wrong that become right (`use-cases/sheet-lists`, judged by
legend-pure's own answers), 22 the same questions over its dirty data, and `list-of-nothing`'s own. None becomes
wrong. One thing differs from legend-engine in its edition, as on `main` and as ruled
(`function-of-a-missing-object`): a column of the kept row that reads nothing of the object, a constant, is empty,
where legend-engine's SQL writes the constant.

The worked answers move the same way, and only so: 36 of them lose their rows of nothing and nothing else
(`worked-answers/dated-steps` 22, `mapped-read-on` 12, `cuts` 1, `mapped-keys` 1), and so do two expectations of
the deployed access points' test (the parts of dated rows, `->map(x|$x.parts)->project(...)`: no row for a key with
no parts). In legend-engine's edition the
whole suite answers as `main` does, on the three databases. One recorded answer is no better for it: a sort before
a step (`use-cases/sheet-lists`, `T/RowsSortSteprows`) is not kept by the join, on `main` as now; H2 happened to
answer in the sorted order while the join kept a row for an owner with none, and answers as DuckDB and SQLite do
now (`FOLLOW-UPS.md`, "A sort before a step is not kept").

One shape answers otherwise than on `main` in legend-engine's edition: the step's source held in a `let` first
(`let x = Person.all().orders; $x->project(...)`, or `let x = Person.all(); $x.orders->project(...)`). The call is
of a variable, outside a store query, so it is Pure's there too, a row for each object reached, where `main` kept
the row; it is the rule a total of a list held in a `let` follows since the first part. Legend-engine itself cannot
run it ("Generics not supported (function: meta::pure::tds::project_K_MANY__...)", three questions, `answers.txt`).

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

Sign-off of the rule and the way above, with three choices in it, each with the page's recommendation. **Chosen,
2027-01-02: the recommendation in each** (the user: "Yes to all three, merge 815 and start piece 2").

1. **The four that legend-engine's SQL gets wrong** (`times`, `and`, `or`, a `joinStrings` with a prefix and a
   suffix), of nothing, in legend-engine's edition: Pure's answer (recommended, and as built), or no value as on
   `main`. As built it holds at a query's root too, where legend-engine's answer could not be read.
2. **A group's total whose every value is absent:** left as it is, no value, until the SQL door writes its own
   function (recommended now: the recommendation changed when it was built), or Pure's `0` in lite's and Pure's
   editions together with that change of the SQL door.
3. **`average` of nothing:** left as it is, no value (recommended), or looked at now.

It replaces one line of a design signed on 2026-12-25 and part of a register row ruled the same day, on the user's
word of 2026-12-31.
