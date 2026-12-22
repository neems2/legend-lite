# The pricing SQL on Snowflake, by hand: every form tried (2026-12-22)

A backup, never for main. What it showed is in `docs/records/pricing-2026-12-20/snowflake-by-hand.md`.

- `bench.py`: compiles or runs forms of a statement. `mine.py drop`: drops the scratch schemas these scripts leave when
  they are cut off. `explain.py`, `stepstats.py`, `tree.py`: a statement's plan, and where its run went.
- `all/setup.sql`: the small book. `jv/hand/setup_*.sql`: 100,002 swaps, and up to a million quote sets.
- `jv/all_before`, `jv/all_z`: lite's SQL without and with #429's rule. `jv/duck`: lite's SQL for DuckDB.
- `jv/hand/`:
  - joins: `directed`, `first`, `lookup`, `every` (`DIRECTED` on some joins, or on all), `keys` (the key kept as a
    column), `l_*` (the same with the read columns listed). **`l_keys` is the one to follow.**
  - curves: `fd` (folds: **`carry.sql`** is the bootstrap, **`deltas.sql`** the quote deltas), `boot` (three statements
    with recursions), `own`, `staged`, `dl` (lite's SQL with parts stored), `chain` (`->>`), `rec` (what a recursion
    writes out), `micro`, `par`, `arr`, `fold` (small tests of threads, arrays and folds).
- `jv/foldsf.py`, `foldall.py`, `deltasone.py` write the folds. `fencekeys.py` rewrites lite's joins. `listrows.py`
  compares a form's rows with DuckDB's. `seq.py` times each statement of a list.
