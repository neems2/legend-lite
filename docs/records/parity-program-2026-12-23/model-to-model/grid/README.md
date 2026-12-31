# The use-case grid: what a user would write, each cell checked

Two sheets of questions a user would ordinarily ask, every one compared with what legend-pure itself answers (and,
for a checked fetch, legend-engine). They are the bar a piece of model to model is held to before it is reviewed: a cell
is right, or refused by name; none is wrong, and none fails inside. A refused cell is the roadmap.

- **The model-to-model grid** (`grid.py`): 25 ways a mapping fills a property (a plain value, a value worked out, an
  enumeration, a list, a sum of a list, an object through another set, a filtered list, objects that hold objects, an
  object made in the line with `^Class`, one for each item of a list, `property*`, a set's filter, a union, a mapping
  over a mapping) read every usual way (fetched, checked, the first two, as columns, in a filter, grouped, counted),
  over JSON records and over tables: 342 questions.
- **The lists sheet** (`lists.py`): no mapping under test. 28 ways to write a list of a person (a step, a filter, a
  map, two steps, a list inside a list, sorted, cut, read again, under a condition, written out) read 8 ways (a
  column, its size, joined, summed, whether it is empty, whether it holds a value, twice in a row, grouped by), and 11
  ways to take a list as the query's own rows: 522 questions, over tables and over records through a one-to-one mapping.

## Running it

```
python3 grid.py && python3 lists.py                      # grid.q, lists.q, pure/, lists/, eng/
bazel run //tools/reference:pure_ask -- pure/*.pure      > pure.out         (kept here: Pure's answers)
bazel run //tools/reference:pure_ask -- lists/*.pure     > pure.lists.out   (kept here)
bazel run //tools/engine-runner:testable -- eng/j.pure $(cat eng/args) --report=eng/r.tsv --dump=eng/dump
                                                         (kept here as engine.json: each dump's actual answer)
../ask/ask.sh <build> grid.q  [h2|sqlite] | grep '^[A-Za-z0-9]*/' > lite.<build>.<duck|h2|sqlite>.x
../ask/ask.sh <build> lists.q [h2|sqlite] | grep '^[A-Za-z0-9]*/' > lite.lists.<build>.<duck|h2|sqlite>.x
python3 compare.py <build> [duck|h2|sqlite] [-v]         # the grid's table; -v shows every cell that is not right
python3 compare_lists.py <build> [duck|h2|sqlite] [-v]   # the lists sheet's
```

Pure judges. Pure itself runs a mapping over objects in memory, so it answers every cell but a checked fetch, which
legend-engine answers. Three things are not Pure's own run, and are said here so that nobody takes them for it:

- A mapping over a mapping needs legend-engine's chain connection, which Pure's own run has not: Pure is asked the one
  mapping the two come to. legend-engine's fetch of the chain agrees with it.
- `property*` is legend-engine's. Pure is asked the same mapping written with `^Class` for each item; legend-engine's
  fetch agrees with it.
- A column through a list: Pure's `project` over objects in memory drops a row where a value on the way is missing, and
  pairs every value of one column with every value of another. Over tables legend-engine and lite keep a row for each
  object on the way (the join's rule). The grid's oracle for those cells is each object's own row; the lists sheet marks
  them `~`.

legend-engine ignores a sort and a cut before a fetch (it answers all four people to "the first two"); Pure does not,
and lite answers as Pure does.

## The suite CI runs

Both sheets, three more made from them, and every query the reviews of the model-to-model pull requests asked are
recorded in `core/src/test/resources/use-cases/`, and run on every pull request (`UseCasesTest`, on DuckDB, H2 and
SQLite): what lite answers today, **right, wrong or refused**. A change that moves an answer is seen in CI, in minutes,
before a reviewer finds it.

| File | What | How it is judged |
|---|---|---|
| `sheet-model-to-model`, `sheet-lists` | the two sheets above | against legend-pure's answers |
| `sheet-model-to-model-dirty`, `sheet-lists-dirty` | the same questions over rows a careless source holds: a value that must be there missing, an object named that is not there, a row twice | no oracle: what lite answers |
| `sheet-model-to-model-mixed` | the model-to-model sheet, the people from records and their orders from tables through an association | against the same question asked of tables alone (a checked fetch aside: its source differs) |
| `reviews-<pull request>` | every query a review asked, each model and query once | no oracle: what lite answers. None is marked wrong yet; an `@@wrong` line goes under an answer when a review shows it wrong |

- **`KNOWN.txt`** lists every query whose recorded answer is not the right one: `wrong` (an `@@wrong` line under the
  answer says why), `refused` (lite says by name what it does not do) or `fails inside` (a database refused lite's
  statement). A test holds the list to the files. A query leaves it by being answered rightly; not fixing one is
  allowed, not knowing of one is not. A reviewer is given the list.
- **`plans/<database>.txt`** (`UseCasesOnEveryDatabaseTest`, a planner test: it opens no database): of the queries
  DuckDB answers, those each other database lite writes SQL for refuses to plan, by the refusal. A database with no
  file refuses none. A change that takes a feature from a database adds a line there.
- **Every query a review asks goes in**, in a new file after the last in `FILES.txt`
  (`reviews-<pull request>-<round>`): a lane's floor names a query by its place.
- **What it does not hold.** The order of rows: the test compares them sorted. The sheets are judged on the rows as
  DuckDB gives them, so a `wrong` there may be of the order alone. And **`LEFT-OUT.txt`** lists the queries a test
  cannot hold, which `suite.py record` keeps out: one whose answer changes from one run to the next, one whose rows a
  database cannot load.

```
python3 grid.py && python3 lists.py                              # the sheets' question files
python3 suite.py sheets                                          # the five sheets' files, without answers
python3 suite.py file reviews-<pr>-<round> '<a line of what it is>' <review's question files>
python3 suite.py record <build>                                  # the answers, the lanes' lines, KNOWN.txt
python3 suite.py plans <build>                                   # plans/
python3 suite.py changes                                         # what the recorded answers change of main's
```

A pull request that changes what lite answers records the suite again, and `suite.py changes` is what it reports:
how many refusals became answers, and each answer of `main` that moved, with what it was and what it is.

Recorded 2026-12-31 on `main`: 4,009 queries. 1,930 answer (65 of them known wrong), 1,907 are refused by name (most
of the reviews' queries are of pieces not on `main` yet: each becomes an answer in the pull request that lands its
piece) and 107 fail inside a database. Left out (`LEFT-OUT.txt`): one query whose answer on H2 changes from run to run
(`T/RowsStepCutrowsList`), and the 22 queries of two of the reviews' models whose rows cannot be loaded. The reviews' eight models written for another database are not in: the plans check asks every query of each
database.

## Where it stands (2026-12-31, DuckDB; the tables are in `tables/`)

The model-to-model grid, 342 questions:

| | right | wrong | refused by name | fails inside | no oracle |
|---|---|---|---|---|---|
| `main` | 263 | 11 | 68 | 0 | 0 |
| the made objects (#777) | 289 | 11 | 37 | 0 | 5 |
| one object for each item (#791) | 303 | 11 | 21 | 1 | 6 |

The 11 cells that differ are `main`'s, and the same on every line: seven are the list of nothing over tables (below: a
mapped `sum` puts no value in a property that must have one), four are what a checked fetch shows of its source (a list only counted is left out; a union's second set shows what it read, where
legend-engine shows what the first read). The one that fails inside came with the JSON pieces (#789) and is fixed on
that line. No oracle: a checked fetch of a made object, which neither Pure nor legend-engine runs.

The lists sheet on `main`, 522 questions:

| | right | wrong | fails inside | refused by name | the join's rule |
|---|---|---|---|---|---|
| over tables | 193 | 51 | 2 | 10 | 5 |
| over records | 197 | 4 | 8 | 47 | 5 |

Not Pure's answer, by cause:

| Cells | What | An example | lite | Pure |
|---|---|---|---|---|
| 23 | After a step, a row of nothing for each owner that has none (tables) | `S.all().orders->project([o\|$o.item], ['v'])` | `pen, ink, cup, box, null` | `pen, ink, cup, box` |
| 19 | `joinStrings` of a list of nothing is nothing (tables) | `$s.orders.item->joinStrings(',')` for Bob | null | `''` |
| 4 | `sum` of a list of nothing is nothing (tables) | `$s.orders.qty->sum()` for Bob | null | `0` |
| 7 | Grouping by a question about a list fails inside | `groupBy([s\|$s.orders->filter(o\|$o.qty > $s.id).item->size()], …)` | the database refuses the statement | an answer |
| 4 | A list under a condition: a filter repeats rows, `exists` fails inside | `filter(s\|if($s.id > 2, \|$s.orders.item, \|[])->isEmpty())` | `1, 1, 2` | `1, 2` |
| 4 | A list written in the query, or made distinct, is one cell holding a list | `project([s\|$s.id, s\|[$s.first, $s.last]], …)` | `[1, [Ann, Lee]]` | `[1, Ann] [1, Lee]` |
| 2 | A list with a value of the owner's: the owner's value once an item | `$s.orders.item->concatenate($s.first)` | Ann twice | Ann once |
| 2 | A cut after a step counts the join's rows; the first of a sorted list in `exists` fails inside | `S.all().orders->sortBy(o\|$o.qty)->take(2)->project([o\|$o.item, o\|$o.parts.name], …)` | two rows | three |

**The first three, 46 of the 65, are not faults of the code: `main` answers so on purpose.** Over tables it gives
legend-engine's answer, and says so where it does: a step's rows keep legend-engine's left join ("the engine's null
rows are asserted by the corpus", `StoreResolver`), and a question about a list of nothing has "over tables no value, as
legend-engine has it" (`QuestionPlanner`; `CorrelatedSubselects.emptyGroupValue` gives 0 to a count alone, the
register's S22). Over records the same questions get Pure's answers (`Questions.ofNoValues`). So one query answers
differently by where its data lives, and over tables it is not Pure's answer. A person kept once by a `project` through
a list is ruled (S153). The other two were kept by a signed design
(`docs/designs/2026-12-25-a-question-is-a-query-of-its-own.md`: "Kept as legend-engine has it: the row a query's own
root keeps for an object that leads to none, its values empty; a sum, a maximum or a joined text of no values is
null"); the row is also in the register's `function-of-a-missing-object`, and the `sum` and the `joinStrings` were the
plan's open question 5. The user answered it on 2026-12-31: "Yes make all the engine quirks on engine door/edition".
So legend-engine's edition keeps both, and lite's and Pure's answer as Pure does, wherever the data lives; the design
page for that is the next piece after this line.

The other 19 are faults: five small ones, each of its own cause.

Refused by name, and so the roadmap: a list sorted or cut inside a column; over records, a list as the query's own rows;
`exists`, `isEmpty` and `size` over the objects made for each item of a list; an object made under a condition, fetched
over tables. On H2, where lite's dialect does not write lists yet, 282 of the lists sheet's cells and 101 of the grid's.

The made objects' line answers every cell of the lists sheet as `main` does: its refusal of a question whose values
read only the row around them looks at what the question's own argument reads, not at what a query inside it does, so
`size` and the like over `$s.orders->map(o|$s.orders->size())` answer again. A group's own aggregate is let through.
