# The text for the pull request of `handoff/window-land` (a filter after a window)

Written on 30 December, for a request that was not opened. Its numbers are of that day; measure them again after the merge of `main`.

**A filter after a window runs after it**

Calls from outside a hook's place 156 -> 0; flags 4 -> 0; hook types 22, each listed in `one-seam-scoreboard.txt`. This change moves none of them, and no pin of `OneEqualityLedgerTest` or `OneSeamLedgerTest`.

A query that ranks, totals or lags and then filters was worked out over the filtered rows, on every database: rank 1 where 3 is right, a total of 7 where 138 is right. The user ruled on it on 2026-12-13 (register S16). `lite` and `pure` now work the window out over every row and then filter. `engine` keeps legend-engine's one exception, a single aggregate column over a window. This replaces #290.

**How**
- The filter is a QUALIFY, or a WHERE around the query where the database has no QUALIFY or the filter holds a subquery. It stays a WHERE where it reads only columns that every window partitions by.
- legend-engine's exception is one more row in its edition's table of functions. The type-checker reads it; nothing after it asks which edition it is.
- H2 loses such a filter when a later one reads the same rows, and answered the dropped rows before this change too. It is written another way there.

**Answers that move**

| Test | Edition | Old | New |
|---|---|---|---|
| `RelationMappingWindowSeamTest` | lite | John 1st | John 2nd |
| PCT `testExtendFilterOutNull`, 12 databases | lite, pure | newCol 80, 60, 20 | 110, 110, 50 |
| `FoldTest`, where the SQL puts the filter | all | WHERE | QUALIFY |

The PCT test expects legend-engine's rows, so it is now a listed failure on lite's and pure's lanes. It still passes on legend-engine's. In `engine`, a rank, row number, lag, array of one column or `olapGroupBy`, then a filter, now reads every row, as legend-engine does; no existing test held that.

**Proof.** 10,325 made-up queries over a table and over classes, each checked against rows worked out in the test: none wrong on DuckDB, where the old rule gets 983 wrong. The same set passes on H2 and SQLite, less 63 that those two refuse, as before. 250 more over a materialized view, asked with the window in the query and again with the window kept in a view; 250 over a deployed data product.

**SQL sizes that rise,** all from that one PCT query: 2 characters where there is a QUALIFY (BigQuery, ClickHouse, Databricks, DuckDB, H2, Snowflake). Where there is none, one subselect: MariaDB and MySQL 107 characters, Postgres 86, Trino 84, SQLite 53. Core's DuckDB selects and channel B's Relation judges, 2 each.

**Also:** `pricing::scenarioValues` refuses before its window, not after; the answer is the same.

Tier: 2
Design: none of its own; register S16, ruled by the user on 2026-12-13

