# A class over an append-only dataset: each arrival an object (2026-12-24, amended 2026-12-25)

**Signed off:** the user, 2026-12-25: "2 yes agreed on key and append". It answers the rule as it was put to them that
day: "The rule: in an append-only dataset, each arrival of a row is its own object. Its identity is the dataset's key
plus the batch it arrived in. Why it always holds: a delivery with the same key twice never lands (checked on DuckDB,
Postgres and Snowflake). The one gap: a dataset with no declared key. There, the one kind of read that needs identity
(a filter or total across a link back to the parent) is refused, with a message saying to declare a key. Today on main
these reads answer, and that one kind can double count", and the question "... and approve ... the append key rule (key
plus batch-in, refused where no key is declared)?". The first cut's three refusals by name ("What changes") were not
put to them in those words: they are told to the user after, under their standing word "Yes keep the everyday shapes
and refuse the rare ones".

**Asked by the user, before.** 2026-12-24: "2 Class reads - why refuse?  The point of Legend is to read through
models?  Teach me what is going on here". 2026-12-25: "5 if we make the primary key include batch IN are we always
good?"

On `main` these reads are not refused: they answer, and one of them answers wrong ("The problem"). The refusal the
first question was about was a draft (#574), closed unmerged.

**The answer this page gives: yes, for every dataset that declares its key.** A dataset that declares none has no key to
add the batch to; "A dataset with no key", below, says what is done there.

## The problem

A history target keeps an append-only dataset's table with no key: a later batch may bring a key again. The model
declares the dataset's key as the table's, and a class read tells its rows apart by it. So with ID 1 landed by two
batches and items of 10 and 20, the read
`t::P.all()->project(~[id: x|$x.id, n: x|$x.items->filter(i|$i.qty > $x.id).qty->sum()])`
answers 60 for each row of ID 1, where 30 is right (measured again on `main`, 2026-12-25, on DuckDB, Postgres, Snowflake
and BigQuery). A count by that key was fixed where a query meets its target (#561); a class read is not, because the
key is read earlier and in many places.

## The rulings it rests on

- Lite follows Pure (the upstream-fidelity tenet): in Pure each object is itself, so each row of ID 1 sees its own
  items once.
- No fallbacks, and what is not built is refused by name at the first query that reaches it (invariant 4; check what is
  asked).
- An appended dataset's key is its table's only where the table is made with it (#561, the register's `history-target`).

## The rule

On a history target, a class read over an append-only dataset has **one object for each arrival**. Its identity is the
dataset's key and `LAKE_IN_ID`, the batch the row came in.

## Why that key always holds

Two rows of one key and one batch cannot be in the table, whatever the dataset's settings:

- A batch's number is one ingest's, a table is one ingest's, and a load takes one file for each dataset and lands whole
  or not at all.
- A delivery that has a declared key twice does not land. Measured 2026-12-25 on an append-only dataset with
  `pk=[ ID ]` and no cleaning setting: DuckDB and Postgres refuse it by the key of the table its rows wait in, Snowflake
  and BigQuery by lite's own check ("the file 'T-1.csv': two of its rows have the same ID"). The same row twice is
  refused too.
- The cleaning settings (#607) change which deliveries land, never that. `FilterOutExactDuplicateRecords` makes rows
  that are the same in every column one row; `TakeMaxVersionFieldRecord` takes a key's row of the highest version. The
  check runs on what is left: a key with two different rows, or two of the same highest version, is still refused
  (measured on DuckDB, Postgres and Snowflake; BigQuery cleans no delivery yet). Neither setting is needed for the
  rule, and neither holds anything without a key.
- A materialized view's rows are held as a file's are (`HistoryPlanner.twice`).

Not held: rows put in the table by anything but lite's load or refresh. They are trusted, as any declared key is.

## What a class read uses a key for

Read in the code, and measured on a table that holds ID 1 twice in one batch (a dataset with no key, where that lands).
A row's ids, its items, their count and sum, `exists`, a count of objects and a graph fetch each gave each row its own
answer. The key decides:

- **A navigation's filter or aggregate that reads its parent** (`$x.items->filter(i|$i.qty > $x.id)`): lite reads the
  parent again and joins it back on the parent's key (`CorrelatedSubselects`, three places). Two rows of one key each
  get the other's rows too: the 60 for 30, the only wrong answer measured.
- **An object's reference** (a graph fetch's, `ObjectReferenceDecode`): the key's values, so two rows of one key have
  one reference.
- **Which row is first** where one of several decides a constraint (`GraphEmission.firstOf`), and a count the lowering
  folds to 1 by a table's key (`KeyedCounts`, #561's case).

## A dataset with no key

No setting holds its deliveries: `TakeMaxVersionFieldRecord` is refused without a key, and
`FilterOutExactDuplicateRecords` lands two different rows of one ID (measured). With no key, lite joins the parent back
on the join's own columns, its rule for any table with no key, so the first read above answers 60 for 30 wherever a join
column repeats: on a history target, wherever a row came again.

**What is done:** on a history target, that one read is refused by name over an append-only dataset with no key, saying
to declare it (`pk=[ ... ]`). Every other class read of such a dataset stays as it is. Downside: that one read stops
answering there until the key is declared; today it answers, wrong.

Weighed and not chosen. Asking nothing: the wrong answer stays, silently. Asking for a cleaning setting: none of them
holds a delivery to one row a key; the declared key does, with or without them. Refusing every class read of such a
dataset: it refuses reads that are right.

## What changes

- **One change, at the model's table.** The key is read in about 14 places: `RelationalRootForm.primaryKeyColumns` and
  its 8 callers, `PkInference`, `DriverPkAppend`, and four readers of a set's own `~primaryKey`. All read two facts: the
  mapping's `~primaryKey`, or the store's table as the model declares it. So for a statement placed on a history target,
  the resolver and the typing of its mapping functions see such a table as the target keeps it: its own columns, then
  `LAKE_IN_ID` and `LAKE_OUT_ID`, its key the dataset's with `LAKE_IN_ID`. None of the 14 changes.
- **Why typing too.** `LAKE_IN_ID` has to be a column of the class's rows, and a mapping's function is typed once per
  model, against the table without it. It is typed again for a history target, and kept for it.
- **Refused by name on a history target in the first cut,** each over such a table: a union of sets and a join chain
  (`UnionSynthesis`, `JoinChainEmission`: they fix a key when a mapping is expanded, before any target is known), and a
  mapping's own `~primaryKey` (it would be read before the table's, without the batch).
- **"A history target"** is #561's test: a deployment whose queries run on one, or a runtime on a connection to its
  database.

## What it means

- `t::P.all()` has two objects for ID 1, and each sees its items once: 30 and 30.
- `equal()` is unchanged: it compares a class's `<<equality.Key>>` properties. Two arrivals of one key are two objects
  that are equal where the class's key is the dataset's.
- An object's reference carries `ID` and `LAKE_IN_ID` there. One written in a tab holds `ID` alone, and is no object's
  reference on a history target.
- `LAKE_IN_ID` is identity only, not a property: a mapping cannot map it, since a tab's table has no such column.
- A tab is unchanged: its table is made with the key and refuses a second arrival.

## What it will not do

- A Deephaven server, whose table has no batch column: a class read there stays as it is on `main`.
- Read a class as of a batch (`forVectorJSON` over a class read): not built here; it stays refused by name, as #556
  landed it.
- Show only a key's newest arrival: that is the other meaning, not chosen.

## Tests and cost

On DuckDB, Postgres and Snowflake: the 60-for-30 case answers 30 and 30; an append-only delivery with a key twice is
refused (no test pins that today where no cleaning setting is named); the read refused over a dataset with no key.
Nothing is run or tested on BigQuery (the user, 2026-12-25: "Stop doing anything on bigquery"): the rule knows no
database, so a BigQuery history target reads the same way, unproven there, and the new cases are kept off it.

Tier 2 (`core/`). Two pull requests: this page, then the build, with `run-cloud` once on its final commit and the
register's `history-target` row saying how a class reads such a table. One to two days (an estimate, from the size of
#556). Downsides: a mapping's function is typed once
more, for a history target; an object's identity differs between a tab and a history target; unions, join chains and a
mapping's own `~primaryKey` over such a table wait.

By the guards as they are on `main` (read, not built): no pin of `OneSeamLedgerTest` or `OneEqualityLedgerTest` rises,
no hook type joins a one-seam place, and there is no door switch. What differs is where a statement runs, a fact of the
deployment as a connection is, not who is asking; the change is in the resolver, the typing of a mapping's function and
the planner's placement, none of them a hook type, and it writes no new comparison.
