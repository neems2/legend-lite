# A window's column over a sorted relation (no corpus test)

**What was wrong.** `->sort(~id->descending())->limit(4)->extend(over(~s), ~t: {p,w,r|$r.v}:y|$y->sum())` answered its rows
in the window's order on DuckDB and SQLite. A plain `extend` in its place kept them sorted.

**The cause.** A limit, or a window's column read by another window, puts the relation in a subquery, and its `ORDER BY`
stayed inside. A plain `extend` carries it out (`Sorts.isolateOrdered`); the two forms with a window did not.

**What changed.** They do.

**A sort column renamed since.** `->sort(~id->descending())->rename(~id, ~k)->limit(4)` under a window's column, or
under a plain one (on `main` too), failed with `withProjections(p, out): 3 projections for 5 outputs`. The order was
carried out of the subquery by the name the relation now shows the column under, `k`, and written with the key's old
name, `id`, which the statement then looked for among its columns. The carried key takes the name it was found by.

**A name that shows another value since.** A sort's key keeps the name of the column it sorted by. That column can be
dropped and its name given to another (`->select(~[s, v])->extend(~id: r|0 - $r.v)`), or shown as its text
(`->project(~[id: x|$x.id->toString(), ...])`): carried out by that name, the order was the other value's, the rows
reversed or in text's order. A key is carried out by its name only where the name still shows the key's own value
(`Sorts.takenByAnother`); where it does not, the order is not carried out by name, as when the column is gone.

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

- The statement's own order reads a key by its name too (`Render.liftOrder`). Where the name shows another value
  since and the key can ride as a hidden column, it does now: `->sort([~id->descending(), ~v->ascending()])->limit(4)`
  under an aggregate, then `->select(~[s, w, t])->extend(~id: r|$r.w)`, answered its rows reversed once the order was
  carried out of the limit. Where a hidden column cannot be added (a `DISTINCT` select, a select of all columns, a
  key with no type of its own) the name is read as before: the check there refused six corpus queries, whose key
  and shown column differ in ordinary ways.
- The other places that find a key by its name alone: a sort over a sorted relation (`Sorts.carried`) and a
  relation's rows numbered in their order (`SideOrdinal.outputOf`, `windowKey`). Not this change's code.

**Test.** `WindowKeepsTheOrderIntegrationTest`. Found by the review of PR #533.
