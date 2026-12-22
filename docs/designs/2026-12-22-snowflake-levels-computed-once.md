# On Snowflake, a level read many times is computed once (2026-12-22)

**Signed off:** the user, 2026-12-22: "Yes do snowflake" (asked: "shall I then build the Snowflake `UNPIVOT` change as
its own PR, starting with a one-page design?", its measurements and the raise below before them)

## The problem

As it compiles a statement, Snowflake writes a subquery's columns into every place that reads them, through every
level: a column read ten times by a level read ten times is written out a hundred times. Its compile time follows the
size this comes to, about 0.1 ms a node over the time series gallery and more for the largest.

| On Snowflake | The SQL | Written out | Compile | Run |
|---|---|---|---|---|
| An option book's price and Greeks, 1,000,000 options | 11,404 characters | 530,365 nodes | 39 to 51 s | 2.4 s |
| Monte Carlo, a European option, 1,000,000 paths | 5,710 characters | 72,095 nodes | 10 to 13 s | 1.5 s |
| Monte Carlo, an Asian option, 1,000,000 paths | 6,937 characters | 562,156 nodes | 309 s | 24 s |
| 61 of the gallery's 215 statements | | up to 28,064 nodes | 48 s together | |

A subquery is SQL's way to say "compute this once". Lite writes one exactly where copying a column would cost too much
(the lowering's `Fold.Budget`), and Snowflake undoes it.

## The rulings it rests on

- The three homes of lean SQL (`docs/designs/2026-12-15-ts-lean-sql-three-homes.md`): what one database alone needs is
  that database's dialect's.
- Invariants 3 and 3a: the dialect owns its SQL, written from a closed tree; a rewrite is a pass, never in a render.
- Goal G3, a lean product path; and no database is customized: this sets nothing on Snowflake.

## The approach

Snowflake writes no column through an `UNPIVOT`. So a level carries a constant beside its columns, and the constant
alone is unpivoted: one row in, one row out, every other column as it is.

```sql
FROM (
  SELECT 1 AS "__d", <the level's columns>
  FROM ...
) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t1"
```

- **Which statements:** those whose levels add 300 nodes or more by being written into their readers. Any other stays
  byte for byte as it is: the 59 gallery statements that add fewer would save 0.4 s of 24.2 s together.
- **Which levels:** those that add 100 nodes or more, `(reads - 1) * (size - 1)` summed over their columns: the measure
  and the number of the lowering's own budget.
- **What a level holds:** only the columns that are read. An unread one was never computed, and could raise.
- **Where:** `LevelsComputedOnce`, the last of Snowflake's passes, and `SqlSource.Unpivot`, a new source, the
  counterpart of `Pivot`. No existing source says it: a common table expression stops Snowflake only when it is read
  twice, and no spelling of a plain subquery stops it (measured: `UNION ALL` with nothing, `DISTINCT`, `GROUP BY`,
  `ROW_NUMBER`, a cast, `VARIANT`, a left join, a lateral subquery, `SAMPLE (100)`). Snowflake has no setting for it. A
  plan never holds the node: the pass writes it after the plan's tree is made.
- **Left as they are:** a level in an order (an `UNPIVOT` need not keep one); one read by a star (it would read the
  constant); a level inside an expression's subquery or a lateral join's right side, where Snowflake refuses a
  correlated one ("Unsupported subquery type cannot be evaluated"); an as-of join's right side itself, on which it
  fails (300010; one level above it on that side is fine).

**What changes for a program.** Its answers do not. Two things do, in a statement large enough:

- A column that raises on a row now raises there even when the reader would have skipped that row's value, as Pure and
  DuckDB do. Snowflake wrote the column into the branch that read it, and never computed it.
- **Found since the sign-off:** a filter Snowflake derives by itself no longer reaches the table below. Of
  `t1 JOIN t2 ON t1.o = t2.k WHERE t2.k = 5` it derives `t1.o = 5`; above an `UNPIVOT` it stops there, and `t1` is read
  whole (116 partitions of 116, not 1: 0.2 s more over 60 million rows). A filter the program writes on the level is
  pushed below it as before (5 partitions of 10,336 both ways). This is why a small statement is left alone.

## What it will not do

- Change any other database's SQL.
- Make a join run faster. The FX, swap and risk statements compile in 4 to 12 s and still join badly on Snowflake (FX
  runs past 200 s with this and without): the next job, by hand first.
- Help a recursion whose step is itself one formula of thousands of nodes (the curve bootstrap): the job after that.

## The proof

| On Snowflake | Compile, before | after | Run, before | after |
|---|---|---|---|---|
| Option book, 1,000,000 options | 39 to 51 s | 0.4 to 0.7 s | 2.4 s | 1.7 s |
| Monte Carlo, European, 1,000,000 paths | 10 to 13 s | 0.2 to 0.3 s | 1.5 s | 0.9 s |
| Monte Carlo, Asian, 1,000,000 paths | 309 s | 0.5 s | 24 s | 18 s |
| FX options | 21 s | 4.8 s | past 200 s | past 200 s |
| The gallery's 61 statements | 48 s | 23 s | | |

- The answers are the same: the 61 gallery statements and the three million-row ones above; and, with every limit at 1,
  so that every level that can be kept is, 166 gallery statements, 275 random programs, and Snowflake's five PCT suites
  (99 of their 2,493 statements have such a level).
- `LevelsComputedOnceTest`: which levels, which statements, and every exception above.
- The gallery's text on Snowflake grows by 0.8%, and two of Snowflake's size pins rise, in a commit that says so; no
  other database's text changes.

## Tier and landing

Tier 2 (`core/`), one PR, independent of the compute-once-per-row PR (#423): whichever lands second adds one line for
the new source. `run-cloud` on its final commit: only Snowflake runs this form.
