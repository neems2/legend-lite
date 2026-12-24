# A window's column over a sorted relation (no corpus test)

**What was wrong.** `->sort(~id->descending())->limit(4)->extend(over(~s), ~t: {p,w,r|$r.v}:y|$y->sum())` answered its rows
in the window's order on DuckDB and SQLite. A plain `extend` in its place kept them sorted.

**The cause.** A limit, or a window's column read by another window, puts the relation in a subquery, and its `ORDER BY`
stayed inside. A plain `extend` carries it out (`Sorts.isolateOrdered`); the two forms with a window did not.

**What changed.** They do.

**A sort column renamed since.** `->sort(~id->descending())->rename(~id, ~k)->limit(4)` under a window's column, or
under a plain one (on `main` too), failed with `withProjections(p, out): 3 projections for 5 outputs`. A sort's key
names the column it sorts by, and a rename left it the old name: the order was carried out under a name the relation
no longer shows. The rename renames the key with its column, and the carried key takes the name it was found by.

**What is left, each as on `main`.**

- A sort column dropped since (`->sort(~id->descending())->select(~[s, v])->limit(4)` under a window's column): the
  rows come in the window's order. The order can be carried out only by a column the relation still shows; carrying
  a hidden one is a change of its own.
- Two columns whose names differ only by case (`id` and `ID`): DuckDB reads either name as the first, so the order
  is not carried out by name there, and the rows come in the window's order.
- A second rename of a sorted relation puts it in a subquery with its `ORDER BY` inside, and a `limit` after it is
  written outside, with no order of its own: `->sort(~id->descending())->rename(~id, ~k)->rename(~v, ~id)->limit(4)`
  takes four rows the database chooses. Carrying the order out there was tried and answers right; it adds an `ORDER
  BY` to every rename over a sorted relation, and the lean SQL pins of `TypedExtend` and of two corpus families rise
  with it, so it waits for a decision on those pins.

**Test.** `WindowKeepsTheOrderIntegrationTest`. Found by the review of PR #533.
