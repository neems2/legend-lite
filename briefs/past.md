# Your task: build step 2(e) of the Lakehouse program, reading the past and `|metadata`

The signed page (`docs/designs/2026-12-22-lakehouse-end-to-end.md`, step 2) says:

> **Reading the past.** `->forVectorJSON('{"trades__Trades": {"batchId": 102}}')`, upstream's, gives the rows as they
> were at batch 102: `LAKE_IN_ID <= 102 AND LAKE_OUT_ID >= 102`, on every table. A plain read of an append-only dataset
> shows neither column, as in legend-studio.

and its step 1 says each qualifier of `#I{}` is refused by name until its step: `|metadata` is this step's. Lite's
`batch_metadata` table has the nine columns `#I{…|metadata}#` returns upstream.

Build, on a deployment's history target (DuckDB, Postgres, Snowflake), in one pull request:

1. `->forVectorJSON(...)` on an `#I{}` read (and through a data product's access point, if upstream allows it there):
   the rows as they were at a batch, on milestoned and on append-only tables alike. Reading as of a batch is the same
   on every re-run only because batches of one ingest commit in the order of their numbers, which the loads keep.
2. `#I{ingest.DATASET|metadata}#`: the batch records of that dataset, typed as upstream types them (nine columns, all
   `[0..1]`, the last three `Variant`).
3. Whatever a reader needs to tell an append-only row's batch, if upstream gives one a way. Today `->latest()` on an
   append-only dataset is refused ("no column 'LAKE_OUT_ID'") and its batch columns cannot be read; the tables do
   hold `LAKE_IN_ID` and `LAKE_OUT_ID`. Find what legend-studio does (`IngestDefinitionHelper.ts`,
   `V1_AccessorHelper.ts`, `docs/user-guide/studio/ingest-definition.md`) and follow it; where upstream is silent,
   bring the choice to the lead with a recommendation before building it.

Not this step, leave refused by name: `|incoming` and `|incomingMilestoned` (materialized views, step 4, a sibling
session is writing that design), `asOf` (business dates), `asReproducible` and `forWatermarkId` (watermarks, step 6).
`|milestoned`: read what upstream means by it; if it is only another name for what `#I{}` already gives a milestoned
dataset, say so to the lead and include it, else leave it refused.

## What the lead knows

- `compiler/spec/IngestReads.java`: `read(...)` refuses `|metadata`, `|incoming`, `|incomingMilestoned`,
  `|milestoned`; `latest(...)` is the filter `LAKE_OUT_ID == 999999999`. `protocol/spec/IngestAccessor.java` holds the
  qualifiers. `protocol/IngestWords.java`: `MILESTONES`, `BATCHES`, `OPEN_BATCH_ID` (999999999).
- Upstream's functions: `meta::lakehouse::forVectorJSON(…)`, `meta::lakehouse::forWatermarkId`,
  `…transformation::asOf`, `::asReproducible`. Upstream's words for the qualifiers: `incoming` = "The batches an
  incremental materialized view has not read yet, as they were appended"; `milestoned` = "The data set's milestoned
  rows: typed as its rows are"; `incomingMilestoned` = those not read yet, "as milestoned". The platform's functions
  are lite's own declarations, their signatures verified verbatim against the pinned sources (the reference-checkout
  tenet); if the pinned legend-pure or legend-engine does not hold `forVectorJSON`, take its signature from
  legend-studio and say so in the register row.
- `batch_metadata`'s columns: `table_name, batch_start_ts_utc, batch_end_ts_utc, batch_status, table_batch_id,
  ingest_request_id, batch_source_info, additional_metadata, batch_statistics` (the last three JSON: `jsonb` on
  Postgres, `VARIANT` on Snowflake); `table_name` is the table's, `additional_metadata` names the ingest and the
  dataset. It sits in the schema its ingest's tables are in.
- A document column's Pure type is `Variant` (`compiler/element/StoreCompiler.declaredType`). The lead's time series
  change (branch `claude/deephaven-history-ticks`, a pull request today) lets an ingest's own column be `Variant`
  too; you do not depend on it, but both touch documents: merge `main` when it lands.
- The loads' tests are the place to add cases: `core/src/test/java/com/legend/exec/HistoryLoads.java` (shared cases;
  `Project(...)` with `load`, `query`, `rows`), with `HistorySnapshots`, `HistoryIncrementals`, and the subclasses for
  Postgres and Snowflake (`HistoryLoadsPostgresTest`, `HistoryLoadsSnowflakeTest`; Snowflake's run with `run-cloud`).
  There is already a case `anAppendedTableReadsAsOfABatch`: read it first, it shows what works today.
- Materialized views (step 4) will need reads as of a batch: keep the as-of rule one function the planner can reuse.
- Query, DataCube and saved queries open models through a data space; a deployment's tables are read through
  `#I{}`/`#P{}` on that deployment. Check that what you add is refused by name, not silently wrong, on a live
  (browser tab) target and on Deephaven, which keep no history.

Register rows: `#I{}`'s qualifiers and `forVectorJSON` (amend the rows that say they are refused; find them with
`grep -rl "metadata\|forVectorJSON" docs/register`). The signed page needs only its step 1 line on the qualifiers
brought up to date; that amendment lands on the user's word, through the lead.
