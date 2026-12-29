# A value read more than once keeps its name through planning (2026-12-29)

**Signed off:** Not yet signed off.

## The problem

A Pure `let` and a function's argument are one value. G½ (`UserCallInliner`) writes that value at each place that reads
it, as the one object, and the passes after it walk the object at every place it stands. A let that reads the let
before it twice doubles the walk, so planning doubles with each such let. The SQL that comes out is small, because
`LetBinding` and `OncePerRow` put the copies back together at the end: the cost is the planning in between.
`2026-12-21-compute-once-per-row.md` left this out by name: "Keeping a let shared from the inliner on is a later
design."

Measured on `main` at `ec7d2884`, JVM, the trading model held, planning alone (typing is under 2 ms except where shown):

| Each one reads the one before twice | 8 deep | 12 | 14 | 16 | 18 | SQL at the last size |
|---|---|---|---|---|---|---|
| lets of a query (`let a1 = $a0 + $a0;`) | 6 ms | 86 ms | 322 ms | 1.7 s | 6.5 s | 1.3 KB |
| a function reading its argument twice, nested | 11 ms | 132 ms | 594 ms | 2.8 s | | 0.9 KB |
| lets inside a row's lambda | 18 ms | 322 ms | 2.5 s (and 114 ms of typing) | | | 0.8 KB |
| a table let joined to itself | 1.8 ms | 4.4 ms | 12 ms | 45 ms | | 1.8 KB |
| a table let put under itself (`concatenate`) | 1.8 ms | 14 ms | 54 ms | 223 ms | | 3.07 MB |

Where it goes, for 18 lets of a query: the typed body is 103 nodes; G½ leaves 47 (a graph that is 786,440 nodes read as
a tree), in 2 ms; the resolver leaves 524,299 nodes, in 2.5 s, and every pass after it reads those. The graph-aware
walks (`TypedSpec.anyNode`, `eachNode`, `rewriteNodes`, and the resolver resolving a relation once) are used at 15
places; about 150 others walk by `mapChildren`, and several rebuild what they walk. No one pass is the cause: making
the resolver's entry resolve every value once changed no number.

## The rulings it rests on

- **P1 of the lean SQL design** (`docs/LEAN_PRODUCT_SQL_DESIGN_2026_11_12.md` §5.1): "an expression the SQL needs more
  than once is computed once and read by name", and "lets bind eagerly, as Pure does" (ruled 2026-11-12): binding once
  is Pure's meaning, and writing out was the deviation.
- **Compute once per row** (`2026-12-21-compute-once-per-row.md`): the forms a value is written once in (`LetBinding`'s
  one-row table, `OncePerRow`'s column of a select below), and the laziness rule they keep: a value that may raise is
  computed on the rows that compute it now and on no other.
- **G½ dissolves lets** ("a let lives in the database or nowhere", `docs/PLAN_PATH_PROGRAM_2026_10_17.md` §5, R11).
  This design changes that for a value read more than once: it still lives in the database, under its name.
- **The user, 2026-12-29:** "Yes fix all the query badness in order", for queries written by agents, huge and nested:
  "we want to make sure they scale".

## The approach

One rule: **a value read more than once, that is more than a name or a literal, keeps its name from G½ to the
lowering.** Each read is a variable, a leaf; the value is held once, beside the body. Every pass then gets a tree the
size of what was written, and none has to know a value is shared. The other way, teaching each of the 150 walks to
visit a shared object once, gains nothing until the last one is done, and the next new pass undoes it.

1. **A plain value of the query** (a let that reads no row). G½ leaves it a let, on the road a let read already
   takes where it survives today (`queryLets`, the resolver's bindings, the lowering's seeded prefix). The lowering
   writes its value once, a column of the root's one-row table (`LetBinding`'s form), and each read is that column:
   written once as it is lowered, where today the copies are found afterwards by comparing text.
   - Tried (not for merge): with the name kept and nothing else changed, the resolved body is 16 nodes at any depth
     and the SQL is the same; planning at 16 deep goes from 1.7 s to 148 ms, and still doubles, in the SQL passes,
     because the lowering still writes the value's SQL at each read. Writing it once there is the other half of the
     step.
2. **A plain value of a row** (a function's argument, a let inside a lambda). It stays a let in the lambda's body, and
   the lowering computes it once per row (`OncePerRow`'s form). The type-checker's own doubling on lets inside a
   lambda is fixed in this step.
3. **A table.** It stays written at each read as the one object, since each read is resolved under its own mapping,
   and the lowering writes it once (`SharedRelations`, a common table expression). Two gaps close: a union is left out
   of the sharing, so its SQL doubles (3 MB above); and the walks between still double for a table joined to itself.
4. **The guard.** A scaling suite, one case a row of the table above: at N and at 2N, the nodes each stage leaves and
   the SQL's length grow no faster than N does. Counts, not times, so it cannot flake.

## What it will not do

- Change an answer or the words of a refusal. A kept value is computed where its copies are computed today (the
  laziness rule): one that may raise and is read only under a condition is still written at each read, so a chain of
  those still doubles. Binding those eagerly is P1a.2 of the lean SQL design, with its forcing forms to measure.
- Lift the refusal of `random()` or `generateGuid()` read twice, though a kept name is one draw: the user's word,
  after step 2.
- Make any query slower: a query with no value read more than once takes the road it takes today.
- The other shapes the sweep found (a path through many associations, `if` in `if`, `exists` in `exists`, joins in a
  row, the SQL of a long chain): each is a fix of its own pass, with no design.

## The proof

- The scaling suite (step 4's), each case added by the step that fixes it, failing on `main`.
- No answer moves: the corpus, the PCT suites and the product's SQL size pins, which only go down.
- Each PR timed against the `main` of its day, JVM and Chromium: the table's rows, and the real queries (the trading
  model's 43 service queries, 3.2 ms at the middle today), none slower.

## Tier and landing

Tier 2 (`core/`). Four PRs, in order, each with its review: this page and step 1; step 2; step 3; step 4's remaining
cases. Any answer that moves goes to the user before its PR lands.
