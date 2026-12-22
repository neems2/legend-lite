# Spike findings (running notes)

## Spike 1: trees
A. American put, CRR binomial, S0 100, r 5%, q 2%, vol 30%, 1y; strikes 80..120. QuantLib BinomialVanillaEngine("crr").
- DuckDB: 5x100 4.4e-14; 1x1000 0.0; 100x1000 1.2e-14 rel to QuantLib. 100 x 1000 steps: 4.3-4.4 s (QuantLib 0.58 s
  single thread). SQL 1.46k chars (lateral) / 1.66k (counted leaves).
- Postgres: 5x100 4.4e-14; 100x1000 1.2e-14; 54 s for 100x1000 (12x DuckDB).
- SQLite: refuses: "circular reference: __WALK0" (window in the recursive step, which lite wraps in a subquery;
  SQLite forbids windows and subqueries over the recursive table in the recursive select).
- H2: lite cannot write it yet: lateral range -> "UNNEST reached a dialect without an unnest placement";
  counted -> H2 needs the recursive CTE's column list (WITH RECURSIVE __WALK0(cols) AS), lite omits it.
- First run wrong (780%): a filter after extend(over) on a non-window column is folded UNDER the window (register S16,
  legend-engine's and PCT's semantics). Write the step's filter on the window column (vup->isNotEmpty()) -> QUALIFY.

B. Bermudan payer swaption 1y into 5y, annual both legs, 30/360, no calendar, flat 3% cont.; HW a 0.1 sigma 0.01;
   QuantLib TreeSwaptionEngine(model, steps); strikes 2%..4%.
- Independent python tree = QuantLib to 1e-14 (understanding confirmed: QuantLib's TrinomialTree branching, phi fitted
  by state prices, coupons at reset by tree bonds == a fixed-coupon bond rolled back; floating leg telescopes).
- Lite v1 (fwd recursion with window sum + lateral fan-out + GROUP BY in the step; backward recursion joining the
  whole tree table + GROUP BY): DuckDB 5x60 7.0e-15; 100x600 5.4e-14; 37.8 s (the tree subquery is inlined inside
  the backward recursive term and recomputed every iteration). SQL 17k chars.
- Lite v2 (backward: lag/lead for the children, 5 candidate parents by arithmetic, filter centre == child, join a
  601-row per-layer table): 5x60 1.6e-14; 100x600 1.0e-13; 7.6 s. SQL 23k chars (let-bound numbers written out at
  every use, with division guards).
- QuantLib: 100 x 600 = 38.9 s (it refits the tree per swaption; lite fits once and shares it).
- Postgres: refused: "recursive query __walk0 column 2 has type integer in non-recursive term but type bigint
  overall" (lite does not cast the base's columns to the recursion's types); and its forward step has GROUP BY,
  which Postgres forbids in a recursive term (a window-only fit would be needed).

## Spike 2: Monte Carlo (quasi-random numbers, inverse normal in Pure)
S0 100, K 100, r 5%, q 2%, vol 30%, 1y; European call, and Asian calls on 12 monthly fixings (arithmetic and
geometric). Numbers: an R-sequence (Roberts; g_d root of x^(d+1) = x + 1), u = frac(0.5 + (n+1)*alpha_m); the inverse
normal is Wichura's AS241 (PPND16) written in Pure. A path is rows (n, m); the log-price a running window sum; the
average a groupBy; the price an aggregate. Twin: the same estimator in numpy.
- Exactness: every lite answer equals the numpy twin to <= 4e-14 rel on every run (DuckDB, SQLite). Convergence:
  European at 1M paths 3.95e-6 rel from the closed form (13.020281268727); geometric Asian -6.15e-4 from QuantLib's
  exact 7.431809097727; arithmetic -3.48e-4 from QuantLib's MC 7.84656832 (+- 7.4e-4).
- Form matters: AS241 as a model function (G-half inlining) writes every row-level let at every read: 52-54k chars
  of SQL. As extend columns (q, r, numerator, denominator, z): 5.3k (European) / 8.5k (Asian) chars.
- DuckDB, columns form, best of 3: European 10k 48.7 ms, 100k 65.5 ms, 1M 448 ms; Asian 10k 75 ms, 100k 329 ms,
  1M 3.86 s (function form: 286 ms / 316 ms / 999 ms and 353 ms / 921 ms / 6.84 s).
  Same machine, one thread: numpy twin 1M x 12 Asian 1.33 s; QuantLib MCDiscreteArithmeticAPEngine 1M Sobol 4.0 s.
- SQLite: 10k European 24.9 s, Asian 282 s, either form: SQLite's range is built through a JSON list (json_each), and
  that dominates, not the expression size.
- H2: refused, lite's H2 dialect has no unnest placement (same gap as Spike 1).

## Spike 3: linear rates (DuckDB 2.0.1, 4 cores)
- 232 of 232 coupons match QuantLib (dates exact, amounts 3.6e-14 rel); NPVs within 1.7e-8 on 1e6-2e7 notionals,
  four curve set-ups; the 9-trade book in 125-140 ms. NPV SQL 27.5k chars.
- Per-row ranges (schedule: months over tenor + 2; overnight: lateral range + equi-join to business days) keep the
  answers identical.
- Lite gap: on DuckDB an Integer window sum is HUGEINT; DuckDB's range() refuses HUGEINT (spike: floor(toFloat)).

## Scale-out (the user's question): 100,002 swaps = 14,286 shifted copies of the 7 swaps
- One DuckDB, 4 threads: 7 / 12.5k / 25k / 50k / 100k swaps in 140 / 413 / 593 / 806 / 1458 ms (fixed ~140 ms, then
  ~13 us a swap). QuantLib on 709 trades: worst 6.15e-8 (notionals up to 3.5e7).
- 2 DuckDBs x 2 threads at once: 1368 ms wall; 4 x 1 thread: 1367 ms wall (shards 1.25-1.34 s). The union equals the
  single run: all 100,004 trades, worst relative 1.4e-14 (summation order), ~40-44% bit for bit.
- Databricks 2X-Small serverless, as lite writes it: base book correct (232 coupons 3.6e-14; NPVs <= 1.3e-8), each
  run ~70 s; 100k book 58-70 s, all 100,004 trades = DuckDB to 1.4e-14. Query history: compile ~31 s, exec 26-38 s, of
  which tasks 7-9 s (Photon 6-8 s): fixed overhead dominates.
- Snowflake Small, as lite writes it: base book correct (232 coupons 2.9e-14; NPVs <= 1.4e-8) but compile 8-18 s, run
  1.2 s. 100k book: optimizer made bd x lg a CartesianJoin (2.9B rows) then 28.3B: lookups keyed by an expression over
  two tables (adj.bk + lg.paylag) and generated calendars (FLATTEN) estimated tiny. Cancelled at 10 min.
- A stored day-number table instead of range(): worse (even the base book Cartesian'd: bd x adj 500M, 65-98 s).
- Staged (calendars and grid stored by their own lite queries, CTAS of lite's statement): no Cartesians; the next
  wall was lite's Snowflake flatten: GET(list, INDEX) over FLATTEN(positions) rebuilds a per-row list per element
  (quadratic: overnight coupons of ~250 days). Patched on the spike branch (one list: FLATTEN the list, read VALUE):
  100k book in 18-25 s (compile 5-8 s, run 12.5-17 s), = DuckDB to 1e-14, QuantLib 6e-8.
- Staged on DuckDB is slower: 100k in 6.6 s (4 shards 3.6 s wall) against 1.46 s in-query.
