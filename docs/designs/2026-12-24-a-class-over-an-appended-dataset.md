# A class over an append-only dataset: each arrival an instance (2026-12-24)

Not yet signed off. A draft, written while the user chooses between this and the other meaning (a class's instance is
its key's newest arrival). If they choose the other, this page is dropped.

## The problem

A history target keeps an append-only dataset's table with no key: a later batch may bring a key again. The model
declares the dataset's key as the table's, and a class's rows are told apart by it. So with ID 1 landed by two batches
and items of 10 and 20, `t::P.all()->project(~[id: x|$x.id, n: x|$x.items->filter(i|$i.qty > $x.id).qty->sum()])`
answers 60 for each row of ID 1, where 30 is right. A count by that key was fixed where a query meets its target
(#561); a class read is not, because the key is read earlier and in many places.

## What changes

On a history target, a class read over an append-only dataset has **one instance for each arrival**, its identity the
dataset's key with `LAKE_IN_ID`. That key holds: a file that brings one key twice is refused (`HistoryPlanner.twice`).

- **One change, at the model's table.** The key is read in about 14 places: `RelationalRootForm.primaryKeyColumns` and
  its 8 callers (a class's identity, a correlated subselect's parent copy, a graph fetch, an object reference),
  `PkInference`, `DriverPkAppend`, and four readers of a set's own `~primaryKey`. All read two facts: the mapping's
  `~primaryKey`, or the store's table as the model declares it. So for a statement placed on a history target, the
  resolver and the typing of its mapping functions see such a table as the target keeps it: its own columns, then
  `LAKE_IN_ID` and `LAKE_OUT_ID`, its key the dataset's with `LAKE_IN_ID`. None of the 14 changes.
- **Why typing too.** `LAKE_IN_ID` has to be a column of the class's rows, and a mapping's function is typed once per
  model, against the table without it. It is typed again for a history target, and kept for it.
- **Two places fix a key before any target is known,** when a mapping is expanded: a union of sets (`UnionSynthesis`)
  and a join chain (`JoinChainEmission`). A union or a join chain over such a table is refused by name on a history
  target in the first cut.
- **"A history target"** is #561's test: a deployment whose queries run on one, or a runtime on a connection to its
  database.

## What it means

- `t::P.all()` has two objects for ID 1, and each sees its items once: 30 and 30.
- `equal()` is unchanged: it compares a class's `<<equality.Key>>` properties. Two arrivals of one key are two objects
  that are equal where the class's key is the dataset's.
- An object reference and a graph fetch's identity carry the key's columns, so `ID` and `LAKE_IN_ID` there. A
  reference written in a tab, which holds `ID` alone, does not name an object on a history target.
- `LAKE_IN_ID` is identity only, not a property: a mapping cannot map it, since a tab's table has no such column.
- A tab is unchanged: its table is made with the key and refuses a second arrival.

## What it will not do

- A Deephaven server, whose table has no batch column: a class read there stays as it is on `main`.
- A class read as of a batch (`forVectorJSON` over a class): refused today, and still.
- Show only a key's newest arrival: that is the other meaning.

## Cost

One to two days after sign-off (an estimate, from the size of #556), with the 60-for-30 case and its tests on DuckDB,
Postgres and Snowflake. Downsides: a new seam, a mapping typed for where its statement runs; an object's identity
differs between a tab and a history target; unions and join chains over such a table wait.
