# Steps 3 and 5 on #604's 0cf6d5bf5b, held (2026-12-25)

A copy for safety, held while the design is looked at again. `git am` in order on `0cf6d5bf5b`.

| Patch | What | State |
|---|---|---|
| 0001 | the sum check of #604 no longer refuses ten of legend-engine's chain tests | also `../for-604-a-sum-in-a-chain.patch` |
| 0002, 0003 | step 3, and its two size pins | works on DuckDB; the H2 and SQLite floor lines are not written |
| 0004 | step 5 | its own tests pass on DuckDB but two, which need step 4; no generated file, floor or lane guard done |

`../step-3/` is step 3 on #604's older head 5c8258cfeb, which passed its checks.
