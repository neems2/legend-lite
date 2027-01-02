# A query is planned in one walk a stage: what is wanted goes down, what was built comes up (2026-12-30)

**Signed off:** Not yet signed off.

## The problem

Planning a query has no design of its own. Three designs in nine days fixed the same cause in the passes each had
measured (`2026-12-21-compute-once-per-row.md`, `2026-12-22-planning-visits-once.md`,
`2026-12-23-a-class-step-is-written-once.md`), and #762 and #763 fixed five more places one at a time. A sweep of 32
shapes still finds these, at #763's head (JVM, the trading model held, planning alone):

| Shape | Size | Planning | SQL | A doubling costs |
|---|---|---|---|---|
| A value read twice, by a value read twice, ... | 14, 16 deep | 273 ms, 1.2 s | 1.3 KB | twice, for one more |
| A path through associations | 64, 128 | 72 ms, 380 ms | 51 KB, 188 KB | 4 to 5 times |
| `exists` inside `exists` | 128, 256 deep | 79 ms, 235 ms | | 3 times |
| `if` inside `if` | 256, 512 deep | 34 ms, 105 ms | | 3 times |
| Extends in a row, each on the last | 512, 1,024 | 167 ms, 609 ms | 237 KB, 851 KB | 3.6 times |
| Filters in a row | 512, 1,024 | 73 ms, 220 ms | | 3 times |

Where the time goes, by sampling:

| Share of planning | An ordinary query (1.6 ms) | Path of 128 | `exists` 128 deep | 14 values read twice |
|---|---|---|---|---|
| Typing, and writing functions and lets in | 27% | 1% | 21% | 12% |
| Resolving classes to tables | 43% | 23% | 69% | 51% |
| Writing the SQL tree | 9% | 30% | 4% | 25% |
| The lean rules | 3% | 46% | 1% | 9% |
| Writing the SQL text | 5% | 1% | 2% | 0% |
| Parsing, and the planner around the stages | 13% | 0% | 2% | 3% |

Four causes, each measured:

1. **A value read twice is written at each read.** G½ puts the one object at every read, later passes walk it at every
   read, and the lowering finds the copies again at the end. The 18 lets above are 103 typed nodes; the resolver hands
   on 524,299 (on `main`).
2. **Every join carries every column, and a later rule drops what nothing reads.** A hop's join lists every column of
   its target's table under a name that is the whole path (`trades_order_trades_TRADE_ID`); the same list is built at
   four places in the resolver and again in the lowering (`Lowerer.joined`). What decides which joins are needed (the
   properties read downstream, `FlattenOps.downstreamHeads`, `InnerDemand`) is not used to pick their columns. So a
   path's work and its SQL grow with the square of its length, and the lean rules spend 46% of the time on a long one.
   An ordinary query pays by the width of its tables: one query through three associations, its SQL the same 370
   characters, plans in 0.5 ms where the two tables have a few columns, 1.5 ms where they have 200, and 5.3 ms where
   they have 800.
3. **A question is answered by reading again.** Three kinds:
   - *About the model:* 14% of an ordinary query asks the mapping what no query changes. Which set answers a class
     walks the mapping's includes at every lookup (`ClassSources.answer`, 8.5%); whether a mapping can reach a set
     written in Pure reads every set of the mapping and its includes (`mayLeadToPure`, 4%). It grows with the
     model: 4,000 more sets, or 500 included mappings, add 0.1 to 0.2 ms to a query of 0.3 to 0.5 ms.
   - *About a piece of the query:* a pass at a node walks everything under the node to learn a fact, at every level.
     By a search of the code, the SQL tree has about fifteen such facts, asked at some 200 places, and the
     resolver about fifty such walks.
   - *About the whole query:* about fifteen walks of the whole statement stand before and after the resolver's own.
     They are 22% of an ordinary query; the resolver's own walk is 31%.
4. **How deep a query can be depends on the thread it lands on.** Every walk is a Java recursion, and a chain of steps
   or a run of one operator is as deep as it is long. On a 1 MB thread the JVM plans 512 `&&` terms and not 1,024.
   Chromium plans 384 and not 512, and 256 nested brackets only when the code is warm; it fails with a thrown
   `RangeError`, not a refusal. The same query passes or fails by what was planned before it. DuckDB refuses an
   expression past its own depth of 1,000 and needs stack in proportion, and lite can hand it SQL deeper than a
   default thread takes.

The lean rules are not a cause: they are 3% of an ordinary query, and they cost only what the stages before them hand
on.

## The rulings it rests on

- **The north star,** `docs/TENETS.md`: eager and total about knowledge, lazy about work. Cause 3's first kind is
  knowledge worked out by each query; causes 1 and 2 are work nothing asked for.
- **Lets bind eagerly, as Pure does** (2026-11-12), and P1 of `docs/LEAN_PRODUCT_SQL_DESIGN_2026_11_12.md`: "an
  expression the SQL needs more than once is computed once and read by name".
- **The three designs above.** This page is their general rule; what they built stays.
- **Small rules over shared facts, not one pass** (`2026-12-15-ts-lean-sql-three-homes.md`). Kept: the lean rules stay
  separate rules.
- **"This is not a cache"** (`2026-12-25-a-mapping-is-resolved-once-at-load.md`): a fact held where it is made, by
  code that has no other way to get it. Rule 3 is that, for queries.
- **G7, G9, G10 and invariant 4:** no fallbacks; a guard for every goal; determinism, which cause 4 breaks.
- **The user:** "fix all the query badness in order", for queries agents write, "huge crazy nested"; and "Why can't we
  just fix queries in one shot like we did with normalizer? We fixed the root of the problem by rewriting the data
  structures and algos" (2026-12-29, 2026-12-30).

## The approach

One rule: **each stage walks the query once. What its reader wants goes down the walk; what was built comes up,
carrying its facts. No stage repeats, repairs or undoes another's.** The stages stay (type, write in, resolve, lower,
lean rules, render). Four rules follow, one a cause.

1. **A value has one home.** A value read more than once, that is more than a name or a literal, keeps its name from
   G½ to the lowering: each read is a variable, and the value is held once beside the body. The tree every pass gets is
   the size of what was written. In the SQL it takes the forms that exist: a column of the root's one-row table
   (`LetBinding`), a column of a select below (`OncePerRow`), a common table expression for a table
   (`SharedRelations`). Tried on `main`, not for merge: with the name kept and nothing else, 16 deep plans in 148 ms,
   where it took 1.7 s.
2. **A relation is built for what is read from it.** The walk hands each relation the columns its reader reads. A
   hop's join carries the keys of the next join and the columns read at the path's end, and names them by the hop's
   number, a fixed length. One function builds a join's row, in place of five. A path of n hops is then n joins of a
   few columns each, in work and in SQL.
3. **A fact is asked once, of the thing it is about.** It has three homes:
   - *the mapping's record,* made at load, for what no query changes: the set that answers each class, and where a
     mapping's sets can lead;
   - *the piece,* set when it is made: a relation holds its columns by name; an expression holds whether it
     aggregates and whether it can raise;
   - *the walk's own way up,* for the rest: a pass that needs a fact about what is below a node gets it as it comes
     back from there, and starts no second walk.
   A check that only reads becomes a rule called by the stage's one walk at each piece, as the lean rules are a list.
4. **A list is walked as a list, and nesting has one stated limit.** A run of one operator (`&&`, `||`, `+`) and a
   chain of steps are lists: their length costs no depth. What truly nests (brackets, `if` in `if`, a lambda in a
   lambda) has one limit, counted on the parsed query before planning, refused in words that name it, and the same on
   every road. The JVM plans and runs on a thread whose stack is set for the limit; the limit is below what a cold
   browser and each database take, measured.

What is tried, and what is not:

| Rule | Its cause | Its fix |
|---|---|---|
| 1 | measured | half: the name kept, as above; the lowering writing the value once is not tried |
| 2 | measured, on paths and on wide tables | not tried: its first trial is how the properties read pick a join's columns |
| 3 | measured | five places built (#762, #763); the mapping's record and the checks on one walk are not tried |
| 4 | measured | not tried; a limit is what databases have (DuckDB's own is 1,000); lists are a trial first |

## What it will not do

- Change an answer, or a refusal's words. Rule 4's refusal is new, and its number and words go to the user before it
  lands.
- Make the lean rules one pass, or change their order.
- Replace the SQL tree with a plan of table operations whose columns have identities, not names, laid out as SQL
  once at the end, as DuckDB and Spark plan. On the SQL side it would make rule 2 and much of rule 3 hold by
  construction. Not now, for three reasons. That side is 27% of an ordinary query and grows only with what it is
  handed (half of one over tables of 200 columns, 76% of a path of 128), which rule 2 stops at its source and that
  design would need too. It rewrites the lowering and every dialect's passes at once. And every step here is needed
  under it. It is decided again after step 3, by the guard: if the SQL side still grows faster than the query, that
  design gets its own page and trial.
- Add a cache keyed by a query, a second type-checker, or planning of only what an edit changed.
- Write a function called at k places fewer than k times: SQL has no function to call.
- Bind eagerly a value that may raise and is read only under a condition. It is still written at each read, and a
  chain of those still doubles (P1a.2 of the lean SQL design).
- Look into typing (21% of an ordinary query): it is measured in its own round, after this.
- Make any query slower, on the JVM or in Chromium.

## The proof

- **The guard.** `PlanningScaleTest` plans every shape of the sweep at N and at 2N and holds four counts to a line:
  the nodes each stage hands on, the bytes allocated, the SQL's length, and the thread's CPU time (tried in step 1; a
  count takes its place if it flakes). Each step adds the shapes it fixes, failing before it.
- **Depth.** Every shape at the limit plans on a cold 1 MB JVM thread and in a cold Chromium, and runs on every
  database lane; one past the limit is refused in the same words on each.
- **Answers.** The corpus, the PCT suites and the SQL size pins, which only go down.
- **Time.** Each PR alone against the `main` of its day, JVM and Chromium: the sweep's shapes and the trading model's
  43 service queries, none slower.

## Tier and landing

Tier 2 (`core/`). In order, each a PR with its review, each timed alone:

| Step | What | Rule | Size |
|---|---|---|---|
| 0 | #762 and #763, as built | 3 | built; five of rule 3's places |
| 1 | The limit and its refusal; the JVM's thread | 4 | small |
| 2 | A value keeps its name: a query's lets, a row's, a table's | 1 | three PRs |
| 3 | A join is built for what is read; a hop's short names | 2 | two PRs, after a trial |
| 4 | The mapping's record answers what no query changes | 3 | one PR |
| 5 | The facts on the piece; the checks on the one walk; what the guard still finds | 3 | by the guard |
| 6 | Operators and chains as lists | 4 | a trial first: its size is not known |

The sizes are estimates from reading the code, not measurements. A trial that shows a step must differ, or is not
worth its cost, comes back to the user before the step is built. This page takes the place of
`2026-12-29-a-value-read-twice-keeps-its-name.md` (#761), which is rule 1. Any answer that moves, and any step that
must differ from this page, goes to the user before its PR lands.
