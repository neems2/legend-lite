# A class over an append-only dataset: each arrival an object (2026-12-24, amended 2026-12-25)

**Signed off:** the user, 2026-12-25: "2 yes agreed on key and append". It answers the rule as it was put to them that
day: "The rule: in an append-only dataset, each arrival of a row is its own object. Its identity is the dataset's key
plus the batch it arrived in. Why it always holds: a delivery with the same key twice never lands (checked on DuckDB,
Postgres and Snowflake). The one gap: a dataset with no declared key. There, the one kind of read that needs identity
(a filter or total across a link back to the parent) is refused, with a message saying to declare a key. Today on main
these reads answer, and that one kind can double count", and the question "... and approve ... the append key rule (key
plus batch-in, refused where no key is declared)?". Those words cover a dataset with no key. The same refusal for the
other mappings whose key cannot take the batch ("Where the batch cannot be in the key") is not in them: it is put to
the user before this page lands, and their answer is recorded here.

**Asked by the user, before.** 2026-12-24: "2 Class reads - why refuse?  The point of Legend is to read through
models?  Teach me what is going on here". 2026-12-25: "5 if we make the primary key include batch IN are we always
good?"

On `main` these reads are not refused: they answer, and one of them answers wrong ("The problem"). The refusal the
first question was about was a draft (#574), closed unmerged.

**The answer this page gives: yes, for every dataset that declares its key.** A dataset that declares none has no key to
add the batch to; "Where the batch cannot be in the key", below, says what is done there.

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

## Where the batch cannot be in the key

**A dataset with no key** (agreed by the user, above). No setting holds its deliveries: `TakeMaxVersionFieldRecord` is
refused without a key, and `FilterOutExactDuplicateRecords` lands two different rows of one ID (measured). With no key,
lite joins the parent back on the join's own columns, its rule for any table with no key, so the first read above
answers 60 for 30 wherever a join column repeats: on a history target, wherever a row came again.

**A mapping whose key or rows leave the batch out** (to be answered by the user). The dataset has a key, and the
mapping's rows do not carry `LAKE_IN_ID` under it:

- it names a key of its own (`~primaryKey`), which is read before the table's. Measured with such a mapping: the same
  60 for 30;
- it is a union of sets, whose members' keys are fixed when the mapping is expanded, before any target is known
  (`UnionSynthesis`);
- its rows are not the table's own: an `(INNER)` joined `~filter` keeps the table's declared columns alone
  (`JoinChainEmission.rowsKept`), a `~distinct` or `~groupBy` set's rows are not the table's rows, and a relation
  function may select the batch away;
- it reads the table through a store it substitutes for the mapping's own (`include m[A->B]`), so the table was typed
  as another connection keeps it.

A joined property (`items: @Items`, a chain of joins) is none of these, and answers.

**What is done, one rule for all of them:** on a history target, the one read that tells such rows apart (the first of
"What a class read uses a key for") is refused by name where the key in hand, or the row, has not the batch. Over a
dataset with no key it says to declare one (`pk=[ ... ]`); over the others, that it is not built for such a mapping
yet. Every other read of the class stays as it is on `main`, so no read that answers right today is refused; there an
object's reference is still the key without the batch, and two arrivals of a key share it. Downside: that one read
stops answering in these cases; today it answers, wrong.

Weighed and not chosen. Asking nothing: the wrong answer stays, silently. Asking for a cleaning setting: none of them
holds a delivery to one row a key; the declared key does, with or without them. Refusing every class read of such a
dataset or mapping: it refuses reads that are right.

## What changes

- **A view of the model.** For a statement placed on a history target, the resolver reads the model through a view (as
  `ModelContext.onHistoryOf` is one) in which such a table is as the target keeps it: its own columns, then
  `LAKE_IN_ID` and `LAKE_OUT_ID`, its key the dataset's with `LAKE_IN_ID`. A dataset with no key has none there either.
- **The key's readers follow, unchanged.** `RelationalRootForm.primaryKeyColumns` and its 8 callers, `PkInference` and
  `DriverPkAppend` read the table's key from the model. The seven readers of a set's own `~primaryKey` do not, which is
  why such a set is among the cases above.
- **Typing.** The resolver's compiler types a mapping's function against the view, so `LAKE_IN_ID` is a column of the
  class's rows. A query's own reads (`#I{}`, `#>{}`) are typed before, against the model, and stay as they are; a read
  written inside a mapping's function sees the table as the view has it.
- **The one refusal** is made where the read is: the three places of `CorrelatedSubselects` that join a parent back on
  its key ask one check. A read typed for a history target that is placed anywhere else is refused by name too.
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

On DuckDB, Postgres and Snowflake: the 60-for-30 case answers 30 and 30, through a joined property; an append-only
delivery with a key twice is refused (no test pins that today where no cleaning setting is named); the one read is
refused over a dataset with no key and over a mapping with a key of its own, and their other reads answer. In the
planner's tests: the same refusal over a union, an `(INNER)` joined `~filter` and a substituted store, and an object's
reference with the batch in it.
Nothing is run or tested on BigQuery (the user, 2026-12-25: "Stop doing anything on bigquery"): the rule knows no
database, so a BigQuery history target reads the same way, unproven there, and the new cases are kept off it.

Tier 2 (`core/`). Two pull requests: this page, then the build, with `run-cloud` once on its final commit and the
register's `history-target` row saying how a class reads such a table. One to two days (an estimate, from the size of
#556). Downsides: on a history target the resolver has a compiler of its own, over the view; an object's identity
differs between a tab and a history target; the mappings of "Where the batch cannot be in the key" wait for their one
read.

By the guards as they are on `main` (read, not built): no pin of `OneSeamLedgerTest` or `OneEqualityLedgerTest` rises,
no hook type joins a one-seam place, and there is no door switch. What differs is where a statement runs, a fact of the
deployment as a connection is, not who is asking; the change is in the model's view, the resolver and the planner's
placement, none of them a hook type, and it writes no new comparison.
