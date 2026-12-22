## Curve building with quote deltas (spike 5)

Two EUR curves bootstrapped from market quotes in lite's Pure, in dependency order, with exact quote deltas, then
many quote sets at once (`curve_ref.py`, `data/curve_*`):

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

At 100,000 quote sets, every one of the 2.3 million knots is there, and the sampled ones are within 1.2e-14 of
QuantLib. A curve instrument's delta to the other quotes is exactly 0 in lite; QuantLib's bumps show about 1.5e-6.

**Against QuantLib's speed**, one quote set being one rebuild of both curves (`timing/ql_timing.py`,
`timing/np_floor.py`):

| | One curve pair, one thread | 100,000 quote sets |
|---|---|---|
| QuantLib, both curves built afresh (from Python) | 4.3 to 5.0 ms | about 110 to 125 s on 4 cores |
| QuantLib, the quotes moved in place (`setValue`) | 0.8 ms (linear zero), 1.6 ms (log-linear) | about 20 and 40 s on 4 cores |
| lite on one DuckDB, one query | | 12.0 to 12.5 s, 4 threads |
| lite on one DuckDB, each let stored as a table first (by the harness) | | 6.5 s, 4 threads |
| numpy, the same method in arrays | 10.5 to 11.1 us | 1.05 to 1.11 s on one core |

QuantLib is the accuracy reference, not the speed one: it builds one curve at a time, and its fastest use (moving
the quotes and letting it rebuild) is still 2 to 3 times slower than lite here. Bare arithmetic in arrays is the floor,
about 45 times faster than lite's one query.

**Where lite's time goes** (DuckDB's own profile of the 100,000 run: 34 s of work on 4 threads):

- **53%: building EUR_3M's equations,** which need EUR_D's discount factor at every swap payment date, for every
  quote set. Most of it is two joins in the wrong order: DuckDB joined 8 million discount factors to 2.3 million
  quotes on the quote set's number alone (184 million rows, twice) before the join that brings them to 7.6 million.
  It cannot estimate the sizes of the common table expressions it reads. With its join reordering switched off (a
  measurement, not a proposal), the run took 7.2 s; with each let stored as a table first, so that DuckDB knows their
  sizes, 6.5 s, the same knots to 8.7e-16.
- **39%: the two recursions:** the Newton arithmetic (about 6 s of work), joining each round to its coefficients
  (about 4 s), and keeping every round's rows (about 3.5 s: 9.6 million rounds are kept for 2.3 million knots).
- **8%: the rest.**

On the warehouses, at their present sizes:

CLOUD RESULTS HERE
