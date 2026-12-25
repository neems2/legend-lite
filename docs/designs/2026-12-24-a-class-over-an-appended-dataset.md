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

**The rule.** The first read above joins a parent back on a key, and is right only where that key tells the parent's
rows apart. On a history target it is made only where lite knows that it does: the key has `LAKE_IN_ID` and the class's
rows carry it, or the mapping itself makes its rows one for each value of the key's columns (a `~distinct`, a
`~groupBy`). Anywhere else that one read is refused by name. Every other read of the class's rows and their properties
answers as on `main`; what an object's identity says is its own question, below.

Measured on DuckDB, 2026-12-25, on a history target, items of 10 and 20, so 30 is right for each object. "Before" is the
same build with this change switched off.

| The class's mapping | The dataset's key | Before, ID 1 landed once | Before, landed twice | After |
|---|---|---|---|---|
| plain | declared | 30 | 60 and 60 | 30 and 30 |
| plain | none | 30 | 60 and 60 | refused |
| its own `~primaryKey` | declared, or none | 30 | 60 and 60 | refused |
| `~distinct` over the key's columns alone | declared, or none | 30 | 30, one object | the same |
| `~distinct` over more | declared, or none | 30 | 60 and 60, where the rest differs | refused |
| `~groupBy` the key's column | none | 30 | 30, one object | the same |
| `~groupBy` the key's column | declared | fails | fails | refused |
| an `(INNER)` joined `~filter` | declared, or none | 60, two rows | 120, four rows | refused |
| a union of two sets | none | 30 | 60 and 60 | refused |
| a union of two sets | declared | fails | fails | refused |
| a store substituted for one it includes | declared | 30 | 60 and 60 | 30 and 30 |
| a store substituted for one it includes | none | 30 | 60 and 60 | refused |
| a store substituted for an unrelated one | declared, or none | 30 | 60 and 60 | refused |

"Fails" is "resolver bug: equi-key column 'ID' missing from the grouping row". A total that does not read its parent
(`$x.items.qty->sum()`) answered the same before and after in every row, landed once and twice.

**Said plainly: some reads that are right today stop.** The check reads the mapping, not the data. While no key has come
twice, the one read is right in every refused row but the `(INNER)` filter's, which is wrong already, and the two that
fail. It is refused there from the start, since the next batch may make it wrong and nothing would say so.

- **A dataset with no key** is the user's, above. The refusal says to declare one (`pk=[ ... ]`), where that is enough
  for the mapping. No setting holds its deliveries: `TakeMaxVersionFieldRecord` is refused without a key, and
  `FilterOutExactDuplicateRecords` lands two different rows of one ID (measured).
- **The others** (to be answered by the user) say that it is not built for such a mapping yet. A key of the mapping's
  own is read before the table's. A union's keys are fixed when the mapping is expanded, before any target is known
  (`UnionSynthesis`). An `(INNER)` joined `~filter` keeps the table's declared columns alone
  (`JoinChainEmission.rowsKept`), a `~groupBy` its own, and a `~distinct` over more than the key may have two rows of
  one key. A mapping of an unrelated store's table was written against a table with no batch.

In the refused rows an object's reference is the key without the batch, so two arrivals share it; where the rows show no
key (no key declared, a union, a `~groupBy`) a graph fetch gives none, and says so (measured).

Weighed and not chosen. Asking nothing: the wrong answer stays, silently. Asking for a cleaning setting: none of them
holds a delivery to one row a key; the declared key does, with or without them. Refusing every read of such a class: it
refuses reads that are right.

## What changes

- **A mapping's own read of the table.** For a statement placed on a history target, the resolver reads the model
  through a view (as `ModelContext.onHistoryOf` is one). In it, the read that makes a class's rows is typed as the
  target keeps the table: its own columns, then `LAKE_IN_ID` and `LAKE_OUT_ID`, its key the dataset's with
  `LAKE_IN_ID`. A dataset with no key has none there either.
- **What a person writes shows no batch, in a mapping's function as in a query.** `#I{}` and `#>{}` are read as on
  `main`: a relation function's `#>{db.T}#->distinct()` still has one row for ID 1. Typing every read against the wider
  table would have made it two (tried, and pinned by a test).
- **A class's key** (`RelationalRootForm.primaryKeyColumns`, 8 callers) has the batch where the table read has it and
  the row carries it. No other reader of a key changes: the driver table's columns that `addDriverTablePkForProject`
  adds to an answer are the declared key's.
- **The one refusal** is one check, asked by the three places of `CorrelatedSubselects` that join a parent back.
- **"A history target"** is #561's test: a deployment whose queries run on one, or a runtime on a connection to its
  database. A runtime whose connections are two databases plans no query, as on `main`.

## What it means

- `t::P.all()` has two objects for ID 1, and each sees its items once: 30 and 30.
- `equal()` is unchanged: it compares a class's `<<equality.Key>>` properties. Two arrivals of one key are two objects
  that are equal where the class's key is the dataset's.
- `LAKE_IN_ID` is identity only, not a property: a mapping cannot map it, since a tab's table has no such column.
- A tab is unchanged: its table is made with the key and refuses a second arrival.

## What an object's identity says (to be answered by the user)

Three things ask for an object's identity: `elementId`, the reference a graph fetch gives an object
(`objectReferenceIn` finds objects by it), and a class write. Cypher compares nodes by `elementId` and writes it in each
one as `"@id"`. Lite spells an identity of one column, `<class>:<key>` (the register's S76), and refuses one of two.
Measured on DuckDB with the batch in the key and nothing more built: `MATCH (p:P) RETURN p`, `count(DISTINCT p)` and
every pattern that follows a link are refused on a history target, and answer on `main`. So one of two is built:

- **The key and the batch (recommended).** `elementId` is `t::P:1:2` for ID 1 of batch 2: a batch is a whole number, so
  the last part is always it. Two arrivals are two nodes, a total for each node is right, and a reference finds its own
  arrival. Downsides: S76 gains the second form; a reference saved with the key alone names no object there, and is
  refused by name.
- **The key alone, as on `main`.** Less code, and nothing in Cypher moves. Downside: two arrivals share one identity.
  Measured on `main`: `count(DISTINCT p)` is 2 for three arrivals; a row sent again unchanged is one node, whose total
  is 60; where the two arrivals differ they are two nodes of 30 each, with one `"@id"`.

A class write needs a key of one column. With the first it is refused by name on a history target, where only a load
writes; with the second it stays as on `main`, where a delete is planned against the history table itself (planned, not
run).

## What it will not do

- A Deephaven server, whose table has no batch column: a class read there stays as it is on `main`.
- Read a class as of a batch (`forVectorJSON` over a class read): not built here; it stays refused by name, as #556
  landed it.
- Show only a key's newest arrival: that is the other meaning, not chosen.

## Tests and cost

On DuckDB, Postgres and Snowflake: the 60-for-30 case answers 30 and 30, through a joined property; an append-only
delivery with a key twice is refused (no test pins that today where no cleaning setting is named); the one read is
refused over a dataset with no key and over a mapping with a key of its own, and their other reads answer. On DuckDB:
the table's other rows, and the relation function's `distinct()`. In the planner's tests: an unrelated store's
substitute, and a database that is no history target, where nothing changes. An object's identity: with the user's
answer.

Nothing is run or tested on BigQuery (the user, 2026-12-25: "Stop doing anything on bigquery"): the rule knows no
database, so a BigQuery history target reads the same way, unproven there, and the new cases are kept off it.

Tier 2 (`core/`). Two pull requests: this page, then the build, its cases run on Snowflake by hand on its final commit
(the label `run-cloud` runs BigQuery's suites too), and the register's `history-target` row saying how a class reads
such a table. Downsides: on a history target the resolver has a compiler of its own, over the view; an object's identity
differs between a tab and a history target; the mappings of "Where the batch cannot be in the key" wait for their one
read.

By the guards as they are on `main` (read, not built): no pin of `OneSeamLedgerTest` or `OneEqualityLedgerTest` rises,
no hook type joins a one-seam place, and there is no door switch. What differs is where a statement runs, a fact of the
deployment as a connection is, not who is asking; the change is in the model's view, the resolver and the planner's
placement, none of them a hook type, and it writes no new comparison.
