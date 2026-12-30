# The query path: what was measured before the design (2026-12-30)

The numbers behind `docs/designs/2026-12-30-a-query-is-a-plan-of-steps.md`. Everything here was run in a 4-core cloud
container on `main` at `614a946833` and on the scratch branch `claude/plan-trial` (the trial's SQL-writing road, at
`bdd929fa18`; not for merge). The model is the stress corpus (`core/src/test/resources/stress/`), its files joined into
one text, with the runtime `stress::RT`.

## The trial's SQL-writing road against today's

**Planning time, ms, the middle of 9 runs on the JVM; each size is double the last.** The new road here runs with
today's tidy-up passes after it and the one-rule fix to `KeyedCounts`.

| Shape (sizes) | `main` | New road |
|---|---|---|
| Joins in a row (64 / 128 / 256) | 11 / 30 / 138 | 10 / 27 / 50 |
| Extends, each reading the last (64 / 128 / 256) | 10 / 23 / 59 | 5 / 9 / 18 |
| Relation filters in a row (256 / 512 / 1,024) | 20 / 57 / 208 | 14 / 25 / 60 |
| Independent extends (128 / 256 / 512) | 10 / 25 / 88 | 7 / 13 / 30 |
| One path N associations deep (16 / 32 / 64) | 110 / 817 / 6,216 | 25 / 37 / 130 |
| Class filters in a row (256 / 512 / 1,024) | 33 / 81 / 230 | 27 / 79 / 234 |

Class filters do not improve: half their time is one walk of the class-to-table stage
(`PipelineWalks.collectLambdaParams`), which the trial does not touch. Eight ordinary queries average 3.3 ms on the
old road and 3.4 ms on the new; repeat runs swing by 15% (`scripts/AB.java`).

**SQL size.**

| Set | Cases | Same | Shorter | Longer | Characters |
|---|---|---|---|---|---|
| The stress sweep | 280 | 247 | 33 | 0 | 1,172,261 to 347,870 |
| The product's baseline, every database | 30,488 | 30,335 | 152 | 1 (by 8) | 12,488,244 to 12,475,851 |

Of the three tidy-up passes that run after SQL is written, only `LeanRules` is needed after the new road for these
sizes; with none, 23 of the 280 are longer.

**Coverage and answers.** Of 35,199 statements the product's tests plan, 26,860 took the new road and 8,339 the old
(a table query inside a value 2,810; a sort at the root 2,528; a step over an ordered part 1,762; limits, windows and
the rest). With the new road on, CI at `98d2b329d0` passed 41 jobs and failed 20, across 35 test targets: tests that
pin SQL text, the size baselines and four code-shape guards, and real faults, among them
`testTdsProjectWithEnumToStringEqualityComparison` answering "no, no, no" for "no, yes, no", a column that does not
exist in three history tests, an aggregate misplaced on H2, a `DECIMAL(10,2)` column planned with another type, and a
LEFT join shape the Deephaven dialect does not write. Rules found in today's shapes while the trial was fixed: a
random draw is written once; a filter after a window column lands under the window; a union keeps its rows' order; a
computed column keeps its value's type.

## Run time on a database

DuckDB in memory, `TRADE`, `TRADE_ORDER` and `ALLOCATION` with a million rows each (`scripts/load.sql`), each
statement run into a temporary table, the middle of 5 or 7 runs (`scripts/Bench.java`; `scripts/GenSql.java` writes
each query's SQL).

- **Old road against new, 22 queries (`queries/rest.tsv`): the same time, within a few percent, and the same rows.**
- **The database's own planning of the deepest queries (`queries/deep.tsv`):** 392,669 characters 2,418 ms against
  8,231 characters 73 ms; 431,005 characters 2,495 ms against 13,419 characters 98 ms.
- **Twelve everyday analytical queries (`queries/head.tsv`):** today's SQL is what a person would write (EXISTS, NOT
  EXISTS, a total worked out once and joined).
- **Today's SQL against SQL written by hand (`queries/hand.tsv`, `hand/`):**

| Query | Today's SQL | By hand |
|---|---|---|
| Trades of one year, as a date range | 10 ms | 12 ms |
| Top ten trades by quantity, with a column from the order | 80 ms | 9 ms |
| First 100 trades, with two columns from the order | 73 ms | 8 ms |
| First ten orders, each with its trades' total | 105 ms | 8 ms |
| One order's trades, each with its allocations' total | 31 ms | 8 ms |

The top-ten pair return the same quantities and differ only in which tied rows they keep; the first-100 pair may keep
any 100 rows.

## Not measured

Nothing in Chromium; no database but DuckDB for run time; the hand-written SQL is one person's.
