# Your task: build step 3 of the Lakehouse program, access points deployed as views and functions

The user's words for it (2026-12-22): "deploy data product access points as views or udtfs (if they have parameters)".

The design is written and signed: `docs/designs/2026-12-23-access-points-as-views.md`, on your branch (the one commit
on top of `main`). Build exactly what it says, on DuckDB, Postgres and Snowflake, in one pull request that carries the
page. Its "Tier and landing" says tier 2 with `run-cloud`. Anything the work must do differently from the page is a
question for the lead, never a quiet change.

## What the lead already found (tried by hand on the real databases; check, do not re-derive)

**Lite's code to build on**
- `Compiler.query(ctx, "|#P{t::Desk.quotes}#").plan("t::On")` gives a `com.legend.plan.QueryPlan`: the view's query is
  exactly the plan of lite's own read, so both always answer the same. `planner/DataProducts.java`,
  `compiler/spec/AccessPointReads.java`, `planner/DeploymentPlanner.java` (`history(ctx, deployment)` gives the
  history connection and refuses by name; `landed`, `tables`, `onConnect`).
- `Compiler.executesOn(ctx, deployment)` uses the deployment's live target when it has one. A deployment with both a
  live and a history target would be planned for the live one: `deploy` must plan on the history target itself.
- The second command sits beside `load`: `LegendHttpServer.launch` asks `LoadCommand.asked(args)` first;
  `server/LoadCommand.java` (`asked`, `word`, `run`, `read`, `needed`, `USAGE`; its test compares `--help` with
  `USAGE`), `Execution.load` → `ProductRun.run(...)`. Mirror it: `server/DeployCommand.java`, `Execution.deploy`.
- `sql/SqlDdl.java` is sealed (`CreateTable, DropTable, CreateSchema, DropSchema`): `CreateView` and `CreateFunction`
  are new variants with an arm in every dialect that renders `SqlDdl` (the others refuse them as not built).
- Three single places in the dialects write what cannot stand in a kept text: a parameter
  (`AnsiSqlRenderer.placeholder(writer, PlanParam)`: a function's body needs the argument as it is); a raise's text
  (`AnsiSqlRenderer.site(r)` gives `LG#n`; the words are in `error/ErrorKind`, which `sql` may not import: the
  planner hands them over); and what follows the reader's session: `TODAY`, `NOW`, the start of a week
  (Snowflake: `TODAY`, `NOW`, `DATE_TRUNC('WEEK', …)`, `TIME_SLICE` by weeks; Postgres: `TODAY`; DuckDB: `TODAY`,
  `NOW`). Every other query's text stays as it is; lite's own queries must not change (the SQL size pins only go
  down).
- On the real Snowflake account lite's own column types (`plan.columns()`'s `slot`) match Snowflake's, the only
  differences being wider ones: a function can declare the plan's own types. `->toOne()` writes no raise; a division
  writes one.
- The demos' access points: `desk::Desk` in `datacube/demo/deephaven/market/market.pure` (`quotes`,
  `working_orders`, `trades_at(venue: String[1])`), `swaps::Desk` and `swaps::PricingInputs` in
  `datacube/demo/swaps/swaps.pure`. A `#I{…}#->latest()` with no column list also shows `LAKE_DIGEST`, `LAKE_IN_ID`,
  `LAKE_OUT_ID`.

**Snowflake**
- `CREATE OR REPLACE VIEW "S"."QUOTES" ("COL", …) COPY GRANTS COMMENT = '…' AS <lite's SELECT>` works.
  `CREATE OR REPLACE FUNCTION "S"."QUOTES_ON"("VENUE" VARCHAR, "SINCE" DATE) COPY GRANTS RETURNS TABLE(…) LANGUAGE SQL
  COMMENT = '…' AS $$ … $$` works with every taken type, also where a parameter is named as a column (the argument
  wins), called by place or by name.
- `NUMBER(10,1)` declared over a (18,4) silently cuts digits; `FLOAT` over a `NUMBER`, or `NUMBER` over a text, is
  refused: declare the plan's own types. A view over a name without its schema looks in the VIEW's schema. A view
  where a table is: refused. A view and a function of one name can both exist. A function with other columns is
  replaced; with other parameters it becomes a SECOND function beside the old one (so list and drop the others of
  that name: one text with a cursor over `RESULT_SCAN(LAST_QUERY_ID())` and `EXECUTE IMMEDIATE` did it in 1.2 s).
- `SHOW VIEWS IN SCHEMA s ->> SELECT "name", "comment" FROM $1` and `SHOW USER FUNCTIONS IN SCHEMA s ->> SELECT
  "name", "arguments", "description" FROM $1` list what is there. Two statements in one text are not all-or-nothing.
- UTC in any session: `SYSDATE()`, `CONVERT_TIMEZONE('UTC', CURRENT_TIMESTAMP())::TIMESTAMP_NTZ`; the Monday in any
  session: `DATEADD(DAY, 1 - DAYOFWEEKISO(d), d)`. Read dates back as text (the driver can show a DATE a day early).
- Snowflake's pages: the declared types "must match the types of the expressions in the corresponding positions of
  the SELECT statement in the function body"; a function's caller "need not have access to the objects referenced in
  the function definition"; `COPY GRANTS` "copies all privileges, except OWNERSHIP"; "CREATE OR REPLACE <object>
  statements are atomic."

**Postgres 16**
- `RETURNS TABLE(...)` takes a parameter named as a returned column; arguments as `$1`; a body as `LANGUAGE sql STABLE
  SECURITY DEFINER BEGIN ATOMIC … ; END`. A function runs with its caller's rights unless `SECURITY DEFINER`, and
  anybody may call a new function by default: hence `REVOKE ALL ON FUNCTION … FROM PUBLIC`. A view runs with its
  owner's rights. A filter outside a `SECURITY DEFINER` function is not pushed in (39.8 ms against 0.04 ms).
- `CREATE OR REPLACE VIEW` refuses other columns: `DO $lite$ BEGIN <make>; EXCEPTION WHEN invalid_table_definition
  THEN DROP VIEW …; <make>; END $lite$` works (rights are then lost); the same for a function's columns with
  `invalid_function_definition`. Another parameter type makes a second function. A view where a table is: refused
  (42809). Comments are read back with `obj_description`; a function's identity by `oid::regprocedure::text`.

**DuckDB 2.0.1**
- `CREATE OR REPLACE VIEW` and `CREATE OR REPLACE MACRO s.f(venue VARCHAR, since DATE) AS TABLE …` work, called by
  place or `venue := …`. A parameter never replaces a column written with its table's alias. Both are undone by a
  `ROLLBACK`, survive reopening and take comments (`COMMENT ON VIEW`, `COMMENT ON MACRO TABLE`); listed by
  `duckdb_views()` and `duckdb_functions()`. Replacing a macro replaces its other signatures. Argument names must be
  quoted. `DROP MACRO TABLE IF EXISTS`. UTC without an extension: `make_timestamp(epoch_us(now()))`.

**Upstream, for the register row:** legend-studio's `V1_DataProductArtifact.ts` shows an access point's
`resourceBuilder` as `databaseDDL { script, resourceType: VIEW | TABLE | PROCEDURE }` or `functionAccessPoint`;
legend-engine's Snowflake activator
(`legend-engine-xts-snowflake/.../core_snowflakeapp/generation/generation.pure`) writes
`CREATE OR REPLACE SECURE FUNCTION … RETURNS TABLE (…) LANGUAGE SQL AS $$ <select> $$`. Lite's `deploy` command is
lite's own: a register row says so.

**Tests:** follow the history loads' pattern: one abstract class of shared cases with a subclass for each database
(`core/src/test/java/com/legend/exec/HistoryLoads.java`, `HistoryLoadsPostgresTest`, `HistoryLoadsSnowflakeTest`).
The page's "The proof" lists the cases. Also the README and the command's `USAGE`.
