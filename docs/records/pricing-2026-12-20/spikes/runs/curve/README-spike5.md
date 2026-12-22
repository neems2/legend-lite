## Curve building with quote deltas (spike 5)

Two EUR curves bootstrapped from market quotes in lite's Pure, in dependency order, with exact quote deltas, then
many quote sets at once (`scripts/curve_ref.py`, `data/curve_*`):

- **The curves:** EUR_D, the overnight curve, from 12 ESTR OIS quotes (1W to 20Y); then EUR_3M, the E3M curve, from
  a deposit, three FRAs and seven swaps (2Y to 20Y) against E3M, discounted on EUR_D. QuantLib's helpers and market
  conventions: TARGET, spot T+2, modified following, OIS ACT/360 annual, swaps fixed annual 30/360 against quarterly
  E3M with indexed coupons. Linear zero rates or log-linear discount factors.
- **The method is QuantLib's iterative bootstrap:** each knot is solved by Newton's method so that its instrument
  prices to zero, knot after knot. In lite, one recursion per curve, each round one Newton step for every quote set
  at once, so 100,000 quote sets take no more rounds than one. Each instrument's equation has one shape: up to 20
  terms c exp(-(a2 z[k-2] + a z[k-1] + b z[k])) and two constants, the coefficients made from the schedules and the
  quotes before the recursion starts, so the recursion holds no aggregate and no window (what Snowflake's and
  Databricks's recursions allow). EUR_3M's equations read EUR_D's knots from the first recursion.
- **Quote deltas are exact:** each trade's NPV derivative to each of the 23 quotes, from its exact knot deltas (spike
  3's) and the curves' Jacobian (each instrument's exact delta to each knot), solved in SQL: the Jacobian is
  triangular, so a short series inverts it exactly. QuantLib's reference bumps each quote by 1 and 2 basis points
  each way and rebuilds both curves (central differences, Richardson-combined).

What it showed, on DuckDB 2.0.1 with 4 threads:

| | Linear zero rates | Log-linear discount factors |
|---|---|---|
| Both curves' 23 knots against QuantLib | within 3.8e-15; every label and date exact; 0.27 to 0.33 s | within 6.8e-15 |
| The linear-rates book on lite's curves, against QuantLib on its own | within 1.3e-7 on notionals of 1e6 to 2e7 | within 1.5e-8 |
| The 23 curve instruments repriced | \|NPV\| at most 5.2e-9 on 1e6 | at most 8.2e-10 |
| 736 quote deltas against QuantLib's bump and rebuild | within 8.6e-12 of each trade's largest delta; 0.34 to 0.55 s | within 1.6e-11 |
| 1,000, 10,000 and 100,000 quote sets in one query | 0.53, 2.0 and 12.5 s | 0.53, 1.8 and 12.0 s |
| 100,000 quote sets, each let stored as a table first (the harness, `SPIKE_STAGE=lets`) | 6.0 s | 5.8 s |

At 100,000 quote sets, every one of the 2.3 million knots is there, and the sampled ones are within 1.2e-14 of
QuantLib. A curve instrument's delta to the other quotes is exactly 0 in lite; QuantLib's bumps show about 1.5e-6.

**Against QuantLib's speed**, one quote set being one rebuild of both curves (`scripts/curve_ql_timing.py`,
`scripts/curve_np_floor.py`):

| | One curve pair, one thread | 100,000 quote sets |
|---|---|---|
| QuantLib, both curves built afresh (from Python) | 4.3 to 5.0 ms | about 110 to 125 s on 4 cores |
| QuantLib, the quotes moved in place (`setValue`) | 0.8 ms (linear zero), 1.6 ms (log-linear) | about 20 and 40 s on 4 cores |
| lite on one DuckDB, one query | | 11.3 to 12.5 s, 4 threads |
| lite on one DuckDB, each let stored as a table first | | 5.8 to 6.0 s, 4 threads |
| lite on 4 DuckDBs at once, 25,000 quote sets each, lets stored | about 0.15 ms (3.6 to 4.0 s for 25,000) | 4.0 s on 4 cores |
| numpy, the same method in arrays | 10.5 to 11.1 us | 1.05 to 1.11 s on one core |

QuantLib is the accuracy reference, not the speed one: it builds one curve at a time, and its fastest use (moving
the quotes and letting it rebuild) is 5 to 10 times slower than lite per core. Bare arithmetic in arrays is the floor,
about 14 times faster than lite per core.

**Where lite's time goes** (DuckDB's own profile of the 100,000 run: 34 s of work on 4 threads):

- **53%: building EUR_3M's equations,** which need EUR_D's discount factor at every swap payment date, for every
  quote set. Most of it is two joins in the wrong order: DuckDB joined 8 million discount factors to 2.3 million
  quotes on the quote set's number alone (184 million rows, twice) before the join that brings them to 7.6 million.
  It cannot estimate the sizes of the common table expressions it reads. With its join reordering switched off (a
  measurement, not a proposal), the run took 7.2 s; with each let stored as a table first, so that DuckDB knows their
  sizes, 5.8 to 6.5 s, the same knots to 8.7e-16.
- **39%: the two recursions:** the Newton arithmetic (about 6 s of work), joining each round to its coefficients
  (about 4 s), and keeping every round's rows (about 3.5 s: 9.6 million rounds are kept for 2.3 million knots).
- **8%: the rest.**

**Sharded DuckDBs** (`scripts/curve_shard.py`, `scripts/curve_run_shards.py`: the SQL lite writes, in DuckDB 2.0.1's
Python package, 100,000 quote sets split by quote set, each shard its own DuckDB process, started together; the
shards' knots add up to the single run's to 1e-12):

| On this 4-core machine | One query | Each let stored first |
|---|---|---|
| One DuckDB, 4 threads | 11.3 s | 5.9 s |
| Two DuckDBs, 2 threads each | | 5.3 s |
| Four DuckDBs, 1 thread each | 6.3 s | 4.0 s (each shard 3.6 to 4.0 s) |

One DuckDB does not keep four threads busy here (the recursion's rounds are short), so four single-threaded shards
beat it by half again. The shards share nothing, so more cores or machines take more shards.

**On the warehouses** (Snowflake Small, Databricks 2X-Small, at their present sizes):

- **As lite writes it, neither compiles the one statement in time:** Snowflake spent 735 s compiling, none running,
  when it was cancelled; Databricks 11.5 minutes compiling against 32 s of tasks (with the spike's recursion-limit
  patch, below), cancelled; consistent with Spark inlining a common table expression at each read (spike 4).
- **Snowflake, each let stored as a table first** (the harness): the base bootstrap 50 to 55 s (19 statements of 1
  to 10 s each), knots within 3.8e-15 and 6.8e-15; NPVs 19 to 23 s, within 1.5e-8 to 4.6e-8; quote deltas 49 to 59 s,
  within 8.6e-12 and 1.6e-11; 1,000 quote sets 32.8 s (linear zero) and 43.5 s (log-linear); 10,000 quote sets 49.9 s
  (linear zero), every knot within 1.2e-14. The rest (10,000 log-linear, and Databricks stored) was not run: the
  user paused the warehouses for DuckDB.
- **Snowflake answered wrong in silence first:** the knots were off by 2.8e-2. A recursion's seed wrote its Float
  literals (0.0, 1.0) as lite writes every Float literal on Snowflake, the DECIMAL of its digits (`NUMBER(1,1)`), and
  Snowflake takes a recursion's column types from its seed: every round's value was rounded to one decimal place.
  Measured alone: a seed of `CAST(0.0 AS NUMBER(1,1))` adding 0.0277 a round gives 0, 0, 0, 0; seeded from a DOUBLE,
  0, 0.0277, 0.0554, 0.0831. The spike seeds from a column (`$x.g - $x.g`), which is a Float. A lite bug.

**On ClickHouse** (lite's embedded 26.3.60.2 on this machine, through lite's own runner; lite already stores each
shared let as a temporary table on ClickHouse, `PlanMaker.stagedShared`):

- **As lite writes it, it is refused:** "a date outside the years 1900 to 2299" on every row, though every date is
  inside. ClickHouse clamps a date outside 1900 to 2299 in silence, so lite writes each date step as `CASE WHEN <out
  of range> THEN <raise> ELSE <step> END`. Under an `ARRAY JOIN` (lite's `range()->flatten()`), ClickHouse computes
  any part of an expression that reads no array-joined column before the join, for every row, whatever the CASE's
  condition (its `EXPLAIN` shows it), and the date raise reads no column. Lite already makes a raise read its own
  values for this reason (PR #130), but the date raise has none. A lite bug.
- **A Float literal's column is refused by `sum`:** lite writes a Float literal as the DECIMAL of its digits on
  ClickHouse too; concatenated with a Float column, ClickHouse 26 makes the column a `Variant(Decimal(2, 1),
  Float64)`, which `sum` refuses. The spike computes those constants from the row (`dateDiff($x.d, $x.d,
  DurationUnit.DAYS)->toFloat() + 1.0`). The same root as Snowflake's.
- **With the raise patched to read its own range check** (`scripts/clickhouse-date-raise-spike.diff`): every answer
  right (knots within 3.8e-15 and 6.8e-15, quote deltas within 8.6e-12 and 1.6e-11, 2.3 million knots within 1.2e-14),
  but 45 to 50 s at every size: the check repeats the date's whole expression, and dates nest, so the schedule's
  statement grew from 48 KB to 232 KB and took 23.5 s to plan (1.7 s before). A real fix reads one value a row.
- **The engine's own speed, without the date check** (`SPIKE_CH_NOGUARD`, the same diff): the base 3.1 to 3.4 s
  (NPVs 0.5 s, quote deltas 1.0 to 1.4 s); 1,000 quote sets 3.4 to 3.6 s; 10,000 5.5 to 6.1 s; 100,000 18.1 to 18.4 s,
  every knot within 1.2e-14. About 3 s fixed, then slower than DuckDB at every size on this machine.

**On Deephaven** (the pinned Community 43.1; planning only, `scripts/PricingSpikeTargetsTest.java`): lite refuses all
five spikes before running anything: the tree on its column `k` (a name Deephaven's formulas reserve), the Hull-White
tree on "a recursive WITH reached Deephaven: no shape yet", every other on "function UNNEST reached Deephaven: no shape
yet"; with the calendars' days from a table (`SPIKE_CAL=table`), spikes 3 to 5 next on "a join with no equality
between its sides reached Deephaven: no shape yet (DH20)". ClickHouse plans all of them. What Deephaven has of its
own (its jars at 43.1 and its documentation):

- **Built in:** a generalized Black-Scholes (price, Greeks, implied volatility; its normal distribution a polynomial
  approximation), interpolation of arrays (nearest, linear, PCHIP, spline), 23 `update_by` operations (exponential and
  rolling windows, cumulative), business calendars (business-day arithmetic, no day counts; the shipped calendars are
  "examples"), random numbers (not seedable).
- **Not built in:** curves, bonds, swaps, day counts, Monte Carlo, trees; every pricing example in its documentation
  and blog is user code. No loop: "no table can depend on itself, and the graph has no loops".
- **Not reachable from lite by default:** over gRPC, the road lite takes, the server checks every formula against
  an allow-list (`ColumnExpressionValidator`, `dh-defaults.prop`): primitives, strings, numbers, `java.time` and the
  annotated function library (`Numeric`: exp, log, sqrt, statistics; `Random`; the calendars' static functions, on
  the server's default calendar). Black-Scholes, the interpolator, a named calendar's methods and the bundled
  commons-math3 (with `erf`) are refused unless the server's operator allows them; Python functions never. So the
  options spike's normal distribution has no form there by default.
- **Its SQL** (experimental, Flight SQL): no recursion, no unnest, no window functions, no outer joins.

