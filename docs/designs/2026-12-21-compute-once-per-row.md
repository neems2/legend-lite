# A value a row reads more than once, computed once (2026-12-21)

**Signed off:** Not yet signed off.

## The problem

Lite writes a row's value out again at each place the row's computation reads it. The copies come from two places:

- **A `let`'s value at each read, and a user function's argument at each read of its parameter.** G½
  (`UserCallInliner`) substitutes them forward, since SQL has no call frame. The passes in the table below put some
  copies back together, but none puts a row's together on every database.
- **An operand a native's SQL writes more than once.** `erf`'s expansion (#107) reads its argument 77 times.
  ClickHouse's guarded date step writes its date and its amount twice (a range check, then the step), so a date built
  by steps on steps doubles at each one.

What the pricing spikes measured (2026-12-21; `docs/records/pricing-2026-12-20/spikes/`, its `BUGS.md` 2, 6 and 12):

- **Size and time.** Monte Carlo's inverse normal as a Pure function made 51,774 to 54,149 characters of SQL and ran
  1.8 to 5.9 times slower on DuckDB than the same steps written as columns (5,322 to 8,481 characters). At a million
  paths: European calls 999 ms against 448, Asian 6,837 ms against 3,860.
- **Refusals.** H2, Snowflake, Databricks, MariaDB, MySQL and MongoDB refuse `erf` of a computed argument; SQLite and
  BigQuery bind it once, and DuckDB writes it out. Every option formula computes its argument, and lite merges an
  `extend` into the `erf` that reads it, so the spike priced options on Snowflake and Databricks only after a
  `distinct()` made each argument a column.
- **Compile time.** Each `erf` call is about 5,500 characters. On Snowflake three calls took 27 to 42 s to compile
  against 1.5 to 6.6 s to run.
- **ClickHouse.** A schedule's dates are steps on steps: its statement was 48 KB. The spike's patch for bug 2, which
  makes each date's raise read its range check, grew it to 232 KB and 23.5 s of planning.

Each existing mechanism covers a part; none covers a row's value on every database:

| Mechanism | Where | What it computes once |
|---|---|---|
| `LetBinding.bindRepeats` (P1a) | the lowering | a repeat in the root's FROM-less select: constants, no row |
| `Fold.Budget`, `Fold.overCopied` | the lowering | a base's computed column copied into its readers; not a repeat inside one expression, nor a dialect's own copies |
| `SelectLayers` | DuckDB, SQLite, ClickHouse, H2, Postgres | the values of a chain with windows ("a chain of row values alone is the lowering's to lay out") |
| `CommonSubexpressions` | SQLite, BigQuery | a repeat, in a correlated scalar subquery: a form measured on those two alone (H2 reads no outer column there, measured for P1a) |

## The rulings it rests on

- **P1 of the lean SQL design** (`docs/LEAN_PRODUCT_SQL_DESIGN_2026_11_12.md` §5.1): "an expression the SQL needs more
  than once is computed once and read by name". P1a, the root's, is built. This is P1b for a value over rows, in the
  one form every database runs outside a recursion's step: a column. P1b's per-expression forms (a scalar subquery, a singleton list lambda)
  stay the design for a value inside a lambda.
- **Call by value.** A Pure `let` and argument are evaluated once ("lets bind eagerly, as Pure does", ruled
  2026-11-12). Computing once is Pure's meaning, and writing out was the deviation: no answer changes, no register row.
- **The laziness rule** (2026-11-12): a value that may raise is never moved ahead of its condition. P1b's wording:
  "bind a guard's OPERAND (evaluated anyway), never its guarded RESULT".
- **The fold authority** (`Fold`): the one owner of the choice between copying a value into its readers and computing
  it at its own level, by one budget (`Fold.Budget`, 100 nodes a pass, as Calcite's).
- **Invariant 3:** the dialect owns all SQL rendering. A dialect states how many times its SQL writes an operand as
  data, as it states how it computes a Float literal (`SqlDialect.floatLiteralKind`, handed to the lowering by the
  planner). The lowering reads a number, never a spelling. This changes `Fold.overCopied`'s rule that a dialect's
  copies are "a spelling the lowering may not know".
- **The user, 2026-12-21:** "We should definitely fix all of these bugs"; on this design: "Yes do it - let's go!".

## The approach

One rule: **a value a row's computation writes more than once, whose copies cost more than the fold's budget, is
computed once, as a column of the rows it is computed over, and read by name.** The fold applies it today to an
extend's column: an over-copied column is computed at its own level and read through it (`Lowerer.isolate`). This
design widens what counts as a copy. It adds no MIR construct and no pass beside the fold. It has three steps:

1. **A repeat inside one expression counts.** After a pass lowers its expressions over its base (an extend's or a
   project's columns, a filter's condition, an aggregate's or a window's arguments), equal subtrees are found by
   structure, as P1a finds them at the root. A repeat whose copies cost more than the budget becomes a computed column
   of the base, on the very rows its copies were evaluated on. The base is then isolated as for an over-copied column,
   and every copy reads the column. The largest saving goes first, until none pays.
2. **A native's own copies count.** Each dialect states, per function and operand, how many times its SQL writes that
   operand: `erf`'s expansion, ClickHouse's guarded date step, the functions SQLite's `REPEATING` set lists. This is
   the one contract the design adds, because those copies exist only in the dialect's text. The fold counts them too.
   A computed argument of `erf` then becomes a column, which every database takes, and the refusal goes (bug 6).
   ClickHouse's raise can then read its date, the fix bug 2 needs, at no cost in size.
3. **Inside a recursion's step, one database at a time.** A column of a step's rows is a level over the recursion's
   own rows. DuckDB runs one: the spike's fastest SQL is written that way. Snowflake and SQLite refuse one (measured:
   "invalid Recursive CTE", "circular reference"). Steps 1 and 2 leave a step's SQL as it is. Step 3 gives a step's
   rows a level where the dialect states that its database takes one, measured lane by lane, starting with DuckDB.

**Never moved**, by the rules P1a and `CommonSubexpressions` keep today:

- a value that may raise, unless the row evaluates it anyway (never out of a condition's branch);
- a value holding an aggregate, a window or a subquery (each has its own level already);
- a fresh draw (`random()`, a generated id);
- a value that reads a lambda's parameter (it is per element, not per row);
- a value whose SQL type does not survive a column (a tagged value; SQLite's JSON).

## What it will not do

- Change an answer or the words of a refusal. A test whose answer moves is a defect of the step that moved it.
- Compute once a value inside a lambda over a list (per element). That needs P1b's per-expression forms, measured per
  database, in a later design.
- Store a let of a whole relation read twice (`BUGS.md` 11 and 13): that is a design of its own (stored lets).
- Compute once in a join's condition reading both of its sides: no level holds both sides' rows before the join.
- Retire `CommonSubexpressions` or SQLite's operand binding, which still serve values inside a lambda. Whether they
  can go is measured after step 2.
- Set anything on a database (the user, 2026-12-21: "In general I don't want to customize anything in databases").

## The proof

- **Answers:** every lane a PR runs, unchanged. H2's lane is watched for its planner, which a chain of levels once ran
  out of heap (W4, 2026-11-06). Snowflake and Databricks run by `run-cloud` on each step's final commit, once the user
  resumes the cloud runs.
- **A focused test per rule:**
  - a let and an argument read twice: computed once past the budget, copied under it;
  - a raising let in a branch not taken: still not evaluated;
  - a fresh draw: never shared;
  - a recursion's step: untouched by steps 1 and 2;
  - `erf` of a computed argument: planned and answered on H2 and SQLite (step 2, after #107 lands).
- **Size:** the product SQL size baseline (G3) moves down only, re-pinned with each step's date.
- **The spikes, measured on DuckDB:**
  - step 1: Monte Carlo's function form against its columns form, in characters and time;
  - step 2: the options without the `distinct()`;
  - step 3: spike 5's bootstrap.

## Tier and landing

Tier 2 (`core/`). Three PRs, in order, each with its review (the merge flow, amended 2026-12-21):

1. this page and step 1;
2. step 2, whose `erf` part follows #107;
3. step 3.

Any answer that moves goes to the user before its PR lands.
