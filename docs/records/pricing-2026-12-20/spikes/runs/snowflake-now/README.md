# Snowflake, with what lite writes now (#429 and #444)

The scripts behind "What lite does now" and "Trees" in `docs/records/pricing-2026-12-20/snowflake-by-hand.md`. They read
the cloud property files as `../snowflake-by-hand/bench.py` does, make a scratch schema, and drop it at the end. The paths
in them are the session's own.

- `better_snow.py`: the better programs' SQL (`sql/`) on Snowflake, against DuckDB's answers.
- `stored_calendar.py`: the same with the calendars' days read from a table made once. `stored_calendar.txt` is a run (its deltas failed on the script's own wrapper), and
  `stored_calendar_deltas.txt` the deltas run again.
- `profile_compile.py`: how long a statement takes to compile, cut after each of its shared parts.
- `one_read.py`: the scenarios' last step with 15 reads of a part, and with one. `one_read.txt` is a run.
- `lists.py`, `lists.sh`, `lists/`: programs over every kind of list, before and after #444, on Snowflake and BigQuery.
- `sf_rec.py`: what a recursion's step may do with its own rows. `sf_put_file.py`: the American put as a fold (`sql/american-put-by-hand.sql`).
- `sf_variant_null.py`, `sf_short.py`, `sf_zip.py`: NULLs in a stored list, short lists, and `ARRAYS_ZIP` as a wrapping.
- `probes/`: the throwaway tests that had lite write the SQL (`ZzOnceSpikeTest` plans a folder of Pure programs for one
  database; `ZzOnceFuzzTest` the random programs behind #423 and #429). They compile against `main` as of #429.
- `results.txt`: what the other scripts printed.

`heldout.py`: the better programs with the "computed once" rule and without it. `split_duck.py`, then `split_snow.py`: a book priced again from its dates and
amounts kept in tables. Their numbers are the last part of `results.txt`.
