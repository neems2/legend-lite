# Your task: the history loads on BigQuery

The user's words (2026-12-23): "We need to also run these on the cloud databases / Append and snapshot too,
everything we built needs to run on those". The loads are on `main` for DuckDB, Postgres and Snowflake: append only,
snapshots both ways (compared, or `OverwriteOnSnapshot`), incremental with partitions and delete marks, the `load`
command with safe re-runs. Bring all of it to BigQuery, tested on the real test account, in one pull request with
`run-cloud`. (Databricks is not yours: its test account needs a fix in AWS first.)

## Where to start

- Your branch starts from `claude/deephaven-history-ticks`: `main` plus the lead's time series change, which is
  going up as a pull request today and changes the very types a new landing implements (`BatchLanding`,
  `LandingInOneText`, `SnowflakeBatchLanding`, `HistoryPlanner`). When it lands, merge `main` in. If it changes under
  review, merge the branch again.
- Earlier, unfinished work is on the branch `claude/deephaven-history-bigquery` (head `4bfd0c6ffc`, four
  work-in-progress commits on an old `main`). It was built BEFORE the Snowflake loads were rebuilt, so its landing has
  the old shape. Take from it what still fits (`git fetch origin claude/deephaven-history-bigquery`, then
  `git show`/`git diff`): the connector, the upload, the test hooks and the wiring. Rebuild the landing on the
  rebuilt shape. Do not merge that branch whole.

## The shape to build (Snowflake's, as rebuilt on the user's own words)

Read `sql/dialect/LandingInOneText.java`, `sql/dialect/SnowflakeBatchLanding.java` and `planner/HistoryPlanner.java`
(`Batch.InOneText`) first, and the signed page's section "On Snowflake". The user (2026-12-23): "the private table
is exactly right , that should be a single very very very fast copy into command, then a merge from that to real
table, we can skip that step completely for append only and for snapshot that do full insert - anything else that
needs real merge goes through that step … the lock should only be by ingest spec". So: the file goes into a private
table by the database's own fastest loader; a batch that only adds (append only, an overwriting snapshot) loads
straight into its table; one that compares goes through the private table; the whole batch is ONE text the server
finishes or undoes by itself; the lock is one small table for each ingest. And: "I think keep MD5 so it's consistent
everywhere" (the digest).

Lessons the user taught us on Snowflake, to apply from the start: set targets before building (a small load well
under a minute; several ingests loading at once; a killed program leaves nothing half done and the next load is not
slowed); try the shape by hand on the real account first; design to BigQuery's own costs; when a test is slow, ask
why the product is slow.

## What was measured on the real BigQuery account (2026-12-23; the account's names are in the properties file the credentials script writes)

- **Why one text:** a transaction the program holds open outlives the program
  (https://docs.cloud.google.com/bigquery/docs/transactions,
  https://docs.cloud.google.com/bigquery/docs/sessions-terminating: "When session mode is enabled and there is no
  exception handler, the transaction remains active until the session is terminated or it is explicitly rolled
  back."; "BigQuery cancels conflicting transactions"; at most 100 tables a transaction; only temporary tables and
  functions can be made or dropped in one). Sent as ONE text that ends its own transaction, the server finishes or
  undoes it. Two at once on one table: the second is refused at once. So BigQuery needs the lock of each ingest too,
  and a load that loses its turn is sent again after a growing wait. A script that fails inside a session leaves its
  transaction open unless it has its own exception handler. No load can be stopped by the driver's `cancel()`.
- **Quota:** "Your project can make up to five table metadata update operations per 10 seconds per table"
  (https://docs.cloud.google.com/bigquery/quotas): transient, retried with backoff, cannot be raised.
- **Times:** lite's own small load (two rows), old shape: 28 to 32.5 s; one refused for its file: 7 to 9 s; the
  one-text transaction: 10.2 s for ten statements. By hand-written SQL a million rows took 27.6 and 28.3 s a batch.
- **Where a session runs:** its first statement decides, for good: one that names a dataset, or makes a temporary
  table, runs where the dataset is; `SELECT @@…`, a bare `INFORMATION_SCHEMA` or `CREATE SCHEMA IF NOT EXISTS` first
  puts it in the US. An upload's job must be told the place where that is not the US.
- **Names:** `AT` is a reserved word (backquotes, not after a dot); a column hides a table's alias of the same name
  whatever its case (every alias of a load's statements has two leading underscores).
- **Casts:** "Parameterized types are not allowed in CAST expressions."; NUMERIC keeps nine digits; a raise is
  `CAST(CAST(ERROR('…') AS STRING) AS T)`; `CAST('1e400' AS FLOAT64)` is Infinity and `0x1p3` is 8.0;
  `@@dataset_id` is null unless set; no `INT64 = STRING`. `SAFE_CAST(x AS INT64)` also takes `0x1F` and ` 5`, not
  `1.0`. `CAST(x AS BOOL)` takes only true/false. A double's digits by `FORMAT('%.16e', x)` are WRONG for the
  digest; a JavaScript function gave the right ones.
- **Dates by a format:** `SAFE_CAST(x AS DATETIME FORMAT '…')` reads and `CAST(v AS STRING FORMAT '…')` writes, with
  `YYYY MM DD MON MONTH HH24 HH12 MI SS FF3 FF6` and other text in double quotes; impossible dates and hour 24 are
  NULL; `AM`/`PM` are written but not read. BigQuery keeps six digits of a second: a model that says nine is refused
  by name (the time series change's `WrittenTimes.check` goes by the dialect's `timestampColumnDigits()`). The driver
  shows `0001-01-01` as `0001-01-03`: read dates as text.
- **Its loader** (all columns STRING, `skipLeadingRows=0`): plain, `""` inside quotes, a line break inside quotes,
  CRLF, CR, no last line end: right; an unquoted empty cell NULL, a quoted one an empty text; fewer or more values,
  text after a closing quote, an unclosed quote: refused; bytes that are not UTF-8 are silently replaced (hence
  lite's own check as the bytes pass). `data_type` in `INFORMATION_SCHEMA.COLUMNS` is spelled as lite's `ddlType`
  writes it; NOT NULL is kept.
- **The driver** (google-cloud-bigquery-jdbc 1.6.0 -all, about 68 MB, not shipped in the server's jar: whoever loads
  there puts it on the class path, as with Snowflake's):
  `jdbc:bigquery://https://www.googleapis.com/bigquery/v2:443;ProjectId=…;DefaultDataset=…;EnableSession=1;`;
  `connection.unwrap(com.google.cloud.bigquery.jdbc.BigQueryConnection.class)` gives the session's id.
- **Not tried yet:** partitions and clustering. `IN (SELECT …)` over the batch's own days lets Snowflake skip files
  (pull request #473) and does NOT prune partitions on BigQuery: find by hand what does (bounds from a scalar
  subquery, a declared partition, clustering) before choosing the table's layout. On Snowflake to change one row
  rewrites its whole file, so the time follows the files that changes fall in; measure what a scattered and a
  recent-days batch cost on BigQuery (a million rows into a table of some hundred million is enough to see it; the
  account is billed by bytes read, so keep trials small and say what they read).
- A proxy named in a cloud connection is silently dropped by `model/FromProtocol.java` (on `main` already): not yours.

## What the old branch holds (to reuse)

Main code: `exec/BigQueryConnector.java` (the opening text; `signsIn` for `GCPApplicationDefaultCredentials`;
`lostItsTurn`: the message contains "due to concurrent update" or "table update operations"; its
`takesTransactions()` is `false`, which also changes how BigQuery's other test programs and an ordinary program's
store writes run there: say so in the pull request's text), `exec/DatabaseConnector.lostItsTurn(SQLException)`,
`JdbcStatements` sending again in its turn (`main`'s #412 since changed `Wait` and added reruns of clashed writes:
reconcile with it), `core/src/main/bigquery/com/legend/exec/BigQueryCells.java` with its `META-INF/services` entry
(the upload as a load job of the driver's session), `sql/dialect/BigQueryBatchLanding.java` (old shape),
`executionplan/ConnectionSpecification.defaultSchema` as a `switch`, `LoadCommand.USAGE` and the README.
Tests: `HistoryLoadsOnAnAccount.java` (abstract), `HistoryLoadsBigQueryTest.java`, hooks in `HistoryLoads.java`
(`refusedSaying`, `together`, `readersOwn`, `asked`, `texts`, `encoding`, the case `aFileIsInUtf8`) that must be
merged with the hooks the Snowflake loads added since; `testbackend/TestBackends.heldSystem`.
Wiring: `core/BUILD.bazel` (`bigquery_cells`, `bigquery_driver`, the clouds' test targets), `gates/BUILD.bazel`
(suite `cloud_bigquery_history`), `tools/ci/BUILD.bazel` `_HEAVY_GROUPS`, `tools/deps/`, the workflows `gate.yml`,
`nightly.yml`, `gates-run.yml` (`GOOGLE_APPLICATION_CREDENTIALS`), and the guards' lists. None of it was ever built
under Bazel or judged by a guard.

## Other things to know

- The open pull request #435 (another contributor's, "Every database through its ADBC driver") touches the same
  connectors; whoever lands second merges.
- The page: the signed page's "The loads on BigQuery and Databricks" gains what you measured (BigQuery needs a lock
  for each ingest too; what its reader takes differently; partitions and clustering there), as dated points in the
  style of "On Snowflake". Register row `history-target` gains BigQuery. Those amendments land on the user's word,
  through the lead. Step 5's views and matviews on BigQuery are NOT yours: later, with their own steps.
- CI's cloud jobs: each runs one suite named in `suites:` of `.github/workflows/gate.yml` and `nightly.yml`; the
  user's limits are a build of 10 minutes and under 50 jobs at once at peak (2026-12-11): a new cloud job must fit
  them (the Snowflake history job takes 5 to 6 minutes at 28 tests at once); say what yours takes.
- Report the times you measure with the shipped program (`java -cp server_deploy.jar:<driver jar>
  com.legend.server.jetty.Main load …`): two rows; a million rows appended, as a first snapshot and as a later one
  with 1% changed; eight ingests at once; the next load after one is killed in its last step. Snowflake's, for
  comparison: 11 to 15 s; 15 to 17; 20 to 21; 14 for all eight; 17.
