# Your task: build step 2(f) of the Lakehouse program: other file kinds, the file settings and the cleaning settings

The signed page (`docs/designs/2026-12-22-lakehouse-end-to-end.md`) lists it as the last part of step 2: "(f) Parquet
and JSON files, and the cleaning settings", and says: "**Upstream's cleaning settings** (`preprocessors`: drop exact
duplicates, the highest version wins, trim spaces, keep the times beside the batch numbers) come last in the step.
Until then they are refused by name, as today." Under "What it will not do": "Avro files, and Parquet files on
Postgres, which cannot read them."

Today a load reads CSV files only, and of a format's settings only `dateFormat`, `timestampFormat`, `timeZone` and
`columnOverrides`; every other setting and every preprocessor but `OverwriteOnSnapshot` is refused by name. Legend
Studio's own sample CSV deltas declare `fieldDelimiter: "|"`, so real models are refused today. Build, on DuckDB,
Postgres and Snowflake:

1. **The CSV settings of upstream's spec:** `fieldDelimiter`, `quoteCharacter`, `escapeCharacter`,
   `headerRowsToSkipCount`, `recordDelimiter`, `parseHeader`, `timeFormat`, `escapeUnquotedField`,
   `preserveEmptyString`, `replaceInvalidCharacters`, `emptyStringAsNullForNonStringType`. For each: what upstream
   says it means (legend-studio's `V1_IngestDefinitionSpecification.ts`, its user guide
   `docs/user-guide/studio/ingest-definition.md`, legend-engine's loader), whether each database's own reader can do
   it, and then either build it or refuse it by name. The first pull request should be the ones nearly every real
   file needs: the delimiter, the quote and escape characters, header lines.
2. **Parquet files** on DuckDB and Snowflake (refused by name on Postgres), and **JSON files**. A `Delta<JSON>` file
   delivery is ambiguous with a topic in lite's model (a JSON delta is how a live topic is declared): find how the
   two are told apart, and bring the choice to the lead before building JSON files.
3. **The cleaning settings** (upstream's preprocessors): `FilterOutExactDuplicateRecords`, `TakeMaxVersionFieldRecord
   { versionField?, requireIncreasingVersion }`, `TrimLeadingWhitespace`, `TrimTrailingWhitespace`,
   `IncludeInZOutZTimestamp`. `TakeMaxVersionFieldRecord` matters most: the user's time series arrives with an
   upstream update time, and "the highest version wins" is how a late older correction loses.

Split it into pull requests that each close something (the user: "go methodically step by step so we can actually
close pieces of the work as expertly as possible"): the CSV settings first, then Parquet, then the cleaning
settings, then JSON. Each is a draft pull request of its own on your branch only after the one before it has
landed; until then keep later work as local commits, or stack it and say so.

## Rules that are already settled (follow them; do not re-derive)

- A database reads a file with its own reader, never through Java (the user, 2026-11-09). Java's part is sending
  the bytes (and on Snowflake cutting a CSV file into parts: `exec/CsvParts.java`, which must then know the
  delimiter, quote and escape too).
- A value is taken only where its text is exactly what its ingest's format writes for it; anything else is refused
  by name with the file's line, never guessed and never cut (S181). Each reader's own leniencies that a model cannot
  turn off are listed in the tests' `READERS_OWN` and in the register row `history-target`.
- Whatever changes how a file is read must join the batch's record of how it was read (`Landing.read` in
  `planner/HistoryPlanner.java`, kept as `file_read` in `batch_metadata.batch_source_info`): the old-file rule uses
  it to tell a delivery sent again from a different one.
- Where upstream says what a setting means, lite does that (the upstream-fidelity tenet). Where lite must differ,
  it is a register row the user rules: bring it to the lead, unmerged. Where upstream is silent (its pages say
  little about most of these), say so and propose the plainest meaning, with its downside.
- The user was asked whether their real files set a separator, a quote character or header lines, and has not
  answered: build what the spec names, not guesses about their files.

## What the lead knows of the code

- Grammar: `Delta<CSV(dateFormat='dd/MM/yyyy', timestampFormat='…', timeZone='America/New_York',
  columnOverrides=[ColumnOverride(column='DAY', dateFormat='yyyyMMdd')])>`; a dataset may carry
  `preprocessors=[ OverwriteOnSnapshot ]`. `parser/section/LakehouseSectionGrammar.java`, `protocol/IngestWords.java`,
  `protocol/TailReader.java` and `TailEmitter.java` (Legend's JSON), `LakehouseComposer.java`,
  `model/IngestDefinition.java`; tests `parser/LakehouseIngestTest.java`. Register rows
  `lakehouse-ingest-grammar`, `ingest-read-modes`, `ingest-column-types`.
- Reading: `sql/dialect/BatchLanding.java` (`Delivered(name, delimiter, quote, dates)`, `Written`, `fromText`,
  `dated`), `LandingInSteps` with `DuckDbBatchLanding.staging` (`read_csv(?, …, columns = {name: type})`) and
  `PostgresBatchLanding.staging` (COPY into `__read`, then an insert that checks each value),
  `LandingInOneText` with `SnowflakeBatchLanding` (the COPY's checks inside each value), `planner/WrittenTimes.java`
  (date formats), `executionplan/DataRef.java` (`DataRef.Csv(char delimiter, char quote)` is in the plan: a new kind
  of file there changes the plan's format, see the note on `PlanVersionsAgreeTest` and #435 in the common brief),
  `setup/LoadSteps.java`, `exec/PlanRunner.java` (`deliver`, `inFile`), `exec/DataLoads.java`,
  `core/src/main/snowflake/com/legend/exec/SnowflakeCells.java` (`Upload`: parts of 16 MB, eight at once).
- Snowflake's COPY, measured: it refuses in its select `UPPER`, `LOWER`, `REGEXP_LIKE`, `REGEXP_COUNT`,
  `TRANSLATE`, `DATEADD`, `EXTRACT`, `GREATEST`, `HASH`, `MD5_NUMBER_LOWER64`, a JavaScript function, nested selects,
  WHERE, ORDER BY, JOIN, GROUP BY; `REGEXP_REPLACE` and `PARSE_JSON` work; its `TRY_…` conversions raise; a raise
  inside a COPY's select names the WRONG line; by itself it silently takes `1.7` as 2 and a line with too few or too
  many values, which is why lite checks each value. One condition that holds both `REGEXP_SUBSTR(v, p) = v` and
  `CAST(v AS BIGINT) BETWEEN …` breaks a COPY into a table with a cluster key ("internal error … 300010"): one CASE
  inside the other works. Snowflake can cut a file itself only with an unencrypted, uncompressed stage and
  `MULTI_LINE = FALSE`: not chosen; lite cuts. A Parquet file cannot be cut by lines: send it whole, or in the row
  groups it already has.
- Times with this code on Snowflake (the shipped program, start and sign-in included): two rows 11 to 15 s; a
  million rows of four columns 15 to 17 s appended; of 50 columns (495 MB) 23 s. A setting must not slow the plain
  case: measure before and after.
- Your branch starts from `claude/deephaven-history-ticks`: `main` plus the lead's time series change (nanosecond
  times, `Variant` columns, a table sorted as its model says), which is going up as a pull request today and edits
  the same files. When it lands, merge `main` in. A sibling session is bringing the loads to BigQuery from the same
  start: whoever lands second merges; on a database where a setting is not built yet it is refused by name.
- Tests: the shared cases in `core/src/test/java/com/legend/exec/HistoryLoads.java` (`aFileIsReadAsItsIngestSays…`,
  `whatBreaksLeaves`, `READERS_OWN`, `refused(...)`), run on DuckDB with every pull request, on Postgres by
  `//core:history_loads_postgres_test`, on Snowflake by `//core:history_loads_snowflake_test` and
  `//core:history_milestoned_loads_snowflake_test` (with `run-cloud`).
