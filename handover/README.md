# Getting data in, steps 2 to 4: handed over 2026-12-30

This folder is for whoever goes on, and is not for `main`: delete it before a pull request. Step 1 is #755, at 22958a8a70, and is
not touched by this branch.

## Which commit is which step

| Step | Ends at | State |
|---|---|---|
| 1, a file with no rows is refused | 22958a8a70 (#755) | reviewed, CI green, waits for the user |
| 2, many files in one delivery, rows sent, files and account in the record | dfb4c90f5f | done |
| 3, files read by their columns' names | df8ea111ad, and later b0864ce64b, 2d15aa3e60 | done |
| time, parts of a batch side by side on Snowflake | 53434e465d | done |
| 4, row and file named in every refusal | 704c8a4018 | done |
| all of it on #755 as it stands (#753, #765, #768 in) | 6c24ac75d4 | compiles; barely tested |

The messages say `wip`: write them anew, with the trailer, when they go up. Later steps mend earlier ones, so one pull request
for all of it is the honest shape.

## What passed, what did not run, what is unreviewed

- **At 704c8a4018 (before the merge), passed:** DuckDB, Postgres and made-up histories (320 sequences each), guardrails, census,
  planner, server, Python, the page's suites. `KeptDuckDbFilesTest`'s read-only file fails where the suite runs as root.
- **Snowflake:** both whole history suites last passed at bf7cb2c281, before the mends the reviews asked for. After those, only the
  new cases and those of lines, JSON, Parquet, loads at once and a load ended midway. By hand, at 29a6ff3e0b: 24 made-up
  sequences side by side and 16 one after another. BigQuery, Databricks, Iceberg: not since the reviews.
- **At 6c24ac75d4 (the merge):** the planner's tests passed; the generated files and ratchets were updated with exit 0. The rest was
  stopped before it ended: guardrails, histories, Python, the page, Postgres, `AccountRightsPostgresTest`. Run them first.
- **Unreviewed:** 704c8a4018 and the merge. The looks read up to a6bc3f62e0, c9ab37af1d and 58d31dc511; each failed, and its
  must-fixes are mended. None counts for the gate.
- **No CI run and no `run-cloud`** on any of it.

## The merge, what was joined by hand

`HistoryPlanner` and its test. #768 works the list of rights out by planning a load; that load is now a `DeploymentCommand.Load` with
a list of files, and `TableUses` counts a batch's lanes and what it records after them (`Batch.recorded`), and passes by
`Act.Together`. Check that several files of a dataset need no right that one does not.

## For the user, with that pull request, once

1. The amendments on the design page: `no_deletes` (step 3); a line told, looked for only once a load is refused, so that a refused
   load reads its files twice (step 4); DuckDB cannot read a header with a line break in a name where the file's lines end in
   another kind (step 4).
2. Feeds that only add: a column added, and that evening's files sent again. Refused today, and with an id of its own the rows are
   there twice. Proposed: "these rows are there already, without VENUE: load from the next delivery on", and no id offered.
3. The answers that moved. Step 4's: `deployment-cases.json` (a refusal names its line and column; the flag is out of three
   refusals of the planner), `LoadCommandTest`, `RefreshCommandTest`, `test_deployment_postgres` (and 2 connections -> 3, the
   second reading), `test_deployment_snowflake` (a header's refusal is a `LegendError`), a file in parts on Snowflake and a row of
   the wrong width on Postgres with a header (lite's words now), `browser_history_test` (columns in another order land). Those of
   steps 2 and 3 are in the messages to the lead.
4. `taking-a-delivery-back.md`, a page of its own, with its questions.

## Known, and written nowhere else

- **DuckDB's CSV reader:** `line` in its reject table counts rows and empty lines, not lines. A header with a line break of another
  kind than the file's gives NO rows and NO error with `header=true` or `skip=1`. `probes/` shows each.
- **A by-row plan must not be able to land what the first one refused:** its reading of the header is as strict.
- **Numbering rows** doubles a DuckDB load (2 million rows: 2.1 -> 4.4 s), so it is asked only after a refusal.
- **The reject table goes with the load's rollback.** A `DROP TABLE` there broke Python and the page: every statement of a file's
  reading is handed its path.
- **Snowflake:** `SKIP_HEADER` counts lines, not records. A cancelled text leaves nothing; when the SESSION is aborted, the running
  text finishes and the load lands whole.
- **The browser's build (TeaVM)** has no `Matcher.results`.
- **A load that landed by an id, sent again without it,** lands as one more batch that changes nothing.
- **A page's DuckDB always runs in the page.** The server's road in a browser is Postgres (with a Kerberos ticket) and Snowflake.
- **`scripts/jc.sh` and `jt.sh`** compile against the last Bazel build's jars: build with Bazel first after a merge.
- **CI's shard maps** (`tools/ci/shards*.json`) were edited by hand, and likely need a repack.

## Left as it is

- A header with a line break, in a file whose quote is neither ' nor ", or with an escape character, may be refused with a false
  reason: each host finds the first line without knowing the format.
- Postgres, a file with no header: a wrong width is told in `COPY`'s words and by its count of lines.
- DuckDB, a CSV over 1 GB: a wrong width in its own words; counting lines after a refusal takes about 3 times the file in memory.
- A Parquet file with `s` BEFORE `S` is refused on DuckDB with a false reason (older).
- Missing columns name the first kind only. BigQuery and Databricks name the file only.
- A whole-table feed tagged 0% is refused the second time it is empty with no id or date (older).
- `updated=12` after a column is added is #753's: leave it.

## Measured

- Snowflake, side by side: 3+1 files 26.5 -> 15 to 16 s; six datasets and four views 42 to 47 -> 20 to 25 s; 60 files 41 -> 21 s.
  Statements go up: 89 -> 110 and 51 -> 66 in one case, 39 -> 48 and 25 -> 32 in the other.
- Postgres, a load at a barrier: 1.3 -> 0.13 s.
- Five loads at once: batches 1 to 5, nothing twice or half.

## What is in here

- `story/`: the desk, played through Python, and its scenes. `run6.sh` runs one.
- `browser/`: 14 deliveries, given to Python (`py.py`) and to the page (`words.mjs`); `patch.py` adds them to the Kerberos test.
- `probes/`: what DuckDB's reader does with each kind of line end.
- `scripts/`: how the tests were run by hand. Their paths are those of the machine they were written on.
- `first-report.md`, `second-report.md`: the reviews. The third's two must-fixes, both mended in 704c8a4018: a wrong line for a
  wrong width where lines end in a carriage return, and a header over several lines refused with a false reason or none.

## Next

1. The suites on the merge; mend what they find.
2. When #755 has merged: `claude/getting-data-in` anew from `main`, this on top without `handover/`, commits written anew.
3. CI, `run-cloud` once, one review of the whole diff.
4. The user, once.

**To tidy on the Snowflake account:** runs that were killed left schemas named `desk_*`, `b_*`, `words_*` and `LITE_HL_*`. They were not
told apart from others' older ones, so none was dropped: look at each one's time of making first.
