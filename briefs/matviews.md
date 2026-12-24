# Your task: write the design page of step 4 of the Lakehouse program, materialized views

A design only: the page, the choices for the user, and whatever you try by hand to prove the shape. No product code
before the user signs the page (`AGENTS.md`, "Design first"). After the sign-off, which the lead will pass on with
the user's own words, this session builds it.

## The user's words

- 2026-12-22, for this step: "add matview as a special kind of ingest that builds sql that inserts/updates/closes out
  rows directly in the database from tables that already exist - this also uses "milestoning" to keep everything
  reproducible".
- Their answers of 2026-12-20, which the signed page says stand for step 4: "the author picks a view or an access
  point; Deephaven's loader makes each view at every start; the tab recomputes a view after each batch that changes
  what it reads".
- The signed page, "The later steps": "On a history target a view's rows land as a batch: a snapshot of its function,
  or only what `|incoming` holds (whose `LAKE_BATCH_ID` and `LAKE_APPEND_TIME` are a row's `LAKE_IN_ID` and that
  batch's time)." The loader's stage on Deephaven is tested: `docs/records/deephaven-matview-spike-2026-12-20.md`.

## What upstream publishes (legend-studio, Apache-2.0; attach and clone it)

- A materialized view is a dataset of an ingest whose `source` is `FunctionSource { function: <lambda> }`, with its
  own `primaryKey`, `writeMode?`, `preprocessors`, `ingestPartitionColumns`, `storageLayoutClusterColumns`; the ingest
  has `barrier?`, `autoTrigger?`, `evaluationUser?`, `compute?`
  (`packages/legend-graph/src/graph-manager/protocol/pure/v1/model/packageableElements/ingest/`).
- The user guide (`docs/user-guide/studio/ingest-definition.md`): "Its data sets are the tables producers send files
  to, and its materialized views are tables the Lakehouse computes from them, each with a function"; a view may read
  `|metadata`; "An incremental view reads the data set's incoming rows instead: those it has not read yet,
  `#I{…|incoming}#` or `#I{…|incomingMilestoned}#`", with "the columns of its append log, such as `LAKE_BATCH_ID`"; a
  view must not read itself.
- How the Lakehouse runs a view is not public: where upstream is silent the page says so, and lite's answer is a
  register row the user rules.

## Lite today

- `model/IngestDefinition.java` types only a dataset that is a plain read of a table (`|#>{db.table}#`); any other
  function is "a materialized view, which is not typed yet". `protocol/Protocol.java` holds the dataset's source.
  `compiler/spec/IngestReads.java` refuses `|incoming` and `|incomingMilestoned` by name. Register row
  `docs/register/ingest-function-dataset.md`.
- The loads: `planner/HistoryPlanner.java` (`load(...)`, `Change.Append | Change.Milestoned`, a batch as one
  transaction: the ingest's lock, the number, the file's rows staged in a private table, rows closed and added,
  the record in `batch_metadata`), `sql/dialect/BatchLanding.java` with `LandingInSteps` (DuckDB, Postgres) and
  `LandingInOneText` (Snowflake), the `load` command (`server/LoadCommand.java`), tests in
  `core/src/test/java/com/legend/exec/HistoryLoads*.java`.
- Sibling sessions are building reads as of a batch (step 2e: `forVectorJSON`, `|metadata`), access points as views
  (step 3) and the loads on BigQuery; another writes the page for barriers, availability and schedules (step 6).
  You own "when and how a view is recomputed by a command"; step 6 owns schedules, triggers and barriers. Say in your
  report what you need from them; the lead passes it on.

## The lead's first idea (test it, improve it or replace it)

On a history target the view's function, as the SQL lite writes for it, stands where a file's rows stand in a load:
one transaction, the ingest's lock, the same rules for a snapshot or an incremental batch, and no data leaves the
database. A command recomputes a view (`refresh`, beside `load` and step 3's `deploy`). What the page must settle,
each with its downside and a recommendation:

1. When a view is recomputed: only by its command, or also after each load of what it reads.
2. What it reads: the current rows, or the rows as of a named batch of each source; and where the batches it read
   are recorded so a re-run gives the same rows (`batch_metadata.additional_metadata` is there).
3. Incremental views: which batches of a source a view has "not read yet", and where that is kept.
4. A view over a view, and the order they are recomputed in; a view across two ingests.
5. What a view may not do (read itself; read another engine; a function lite cannot write as one query).
6. The browser tab and Deephaven: the user's answers above already say what they do; the page restates them.

## What the lead measured that bears on it (Snowflake, a Small warehouse, 2026-12-23; trust these, do not re-run)

- To change one row Snowflake writes its whole file again (about 600,000 rows). A load whose changed rows fall in a
  few days of a billion-row table takes about a minute; one whose changes are scattered over all its files takes 8
  minutes at one billion rows and 71 at ten billion; even 1,000 scattered corrections take 4 and 7 minutes.
  Only adding rows takes 25 seconds at either size.
- So a view recomputed as "compare everything and close what changed" over a large table costs like the scattered
  case, and an incremental view is what stays cheap. The first real use is already known: a time series kept
  append-only, with an access point that shows each key's newest row, reads its whole table in 98 seconds at one
  billion rows against 3 seconds for a table of current rows. A view that keeps "the newest row of each key" is the
  natural home of that tidy copy. The page should say how such a view is declared and what it costs.
- A correlated `EXISTS` never lets Snowflake skip files; `IN (SELECT …)` over the batch's own days does (#473).

## Deliverable

`docs/designs/2026-12-24-materialized-views.md`, one page in the form of `docs/designs/README.md`, with an example a
user can read (a model text, the command, the rows before and after), plain English, wrapped at 120 columns, "Not yet
signed off." in its sign-off line. A draft pull request that holds only the page. Then report to the lead: the
choices as a numbered list, each with its downside and your recommendation, and what you tried by hand (on DuckDB,
Postgres and, if it settles a choice, Snowflake). Then wait for the sign-off before any product code.
