# Data quality rules, checked when the model is compiled and run as ordinary queries (2026-12-24)

**Signed off:** Not yet signed off.

Step 7 of phase 6 (`docs/designs/2026-12-22-lakehouse-end-to-end.md`). Its four choices for the user are at the end.

## The problem

Lite reads all three kinds of rule, as text and as JSON, and keeps them. Nothing checks one and nothing runs one.
Measured on `main` at `6d6421e4`, on DuckDB, with a probe that is not committed:

- A model whose rules name a class, a mapping, a runtime, a table and a column that do not exist compiles, and
  answers queries.
- No entry point takes a rule: not the planner, not the server, not Query or DataCube.
- Every query a rule would become already runs when it is written by hand. Over five trades (2 and 4 with a quantity
  of zero or less, 6 with none, 3 with no desk) and a copy of them (2 changed, 4 and 6 gone, 5 added):

| Written by hand | Lite's answer today |
|---|---|
| a rule on a class: `Trade.all()->filter(x\|!($x.qty > 0))->graphFetchChecked(tree)->serialize(tree)` | trades 2 and 4, as JSON, each with its defects |
| a rule on rows: `#>{DB.T_TRADE}#->filter(row\|!($row.QTY > 0))` | rows 2, 4 and 6 |
| a rule on the whole table: `…->filter(r\|$r.DESK->isEmpty())->select(~[ID])` | row 3 |
| two rules in one answer, each row with its rule's name (`concatenate`) | 2, 4 and 6 for one, 3 for the other |
| a row's digest: `…->hash(HashType.MD5)` | 32 hex characters a row |
| a comparison: both sides' digests, a full join on the key, the rows whose digests differ | 2 changed, 4 and 6 only in the source, 5 only in the target |
| upstream's helpers: `rowsWithEmptyColumn(~DESK)`, `assertRelationEmpty(~[ID])`, `rowCountGreaterThan(2)` | refused by name: "…is legend-engine's …, which the platform does not carry yet" |

So step 7 needs no new way to compute anything. It needs the rules checked, the step that writes a rule's query, a
place to ask for it, and the 15 helper functions that rules are written with.

## What upstream publishes (read, not recalled)

legend-engine 4.145.0, the pin: `legend-engine-xts-dataquality`. legend-studio at `d0dd7ee`:
`legend-extension-dsl-data-quality`. All three kinds are elements of `###DataQualityValidation`.

- **`DataQualityValidation`, on classes.** It declares a class, some of its constraints, the properties to show, a
  filter, and where it runs: a data space's execution context, or a mapping and a runtime. Its query: the class's
  objects, filtered, then only those that break one of the constraints it names, fetched checked. A run answers JSON:
  each such object with its defects. A rule may name no constraint, and the generator then writes no such step
  (`generateConstraintsNegatedORQuery`): a run answers every object the filter keeps, clean ones among them
  (choice 4).
- **`DataQualityRelationValidation`, on a relation.** It declares a query, and rules: a name, a description, an
  assertion and a type. A row rule (`ROW_LEVEL`) is the query's rows where the assertion is false. A rule on the whole
  relation, the default, has an assertion that must end in `assertRelationEmpty(~[columns])`, whose rows are the
  breaks, or in `assertRelationNotEmpty()`, which gives one row when there are none. Several rules are one query,
  their rows one after another, the columns in the order of their names and a rule's missing ones empty. A run
  answers rows: the breaking rows, with `DQ_RULE_NAME`, `DQ_LOGICAL_DEFECT_ID` (an MD5 of the text of every value in
  the row and of the rule's name) and `DQ_DEFECT_ID` (a random id).
- **`DataQualityRelationComparison`, of two relations.** It declares a source and a target query, keys, the columns
  to compare, a strategy (`MD5Hash`, the only one) and `expectedMatch`. Its query: each side's MD5 digest of the
  compared columns, a full join on the keys, and the rows whose digests differ. A run answers rows: both sides' keys,
  `DIGEST_SOURCE` and `DIGEST_TARGET`. Each side may name a runtime of its own. With no columns named, every column
  is compared; with no keys, the join is on the digest itself.
- **A rule fails only in that its run has rows,** and a rule on a class that names no constraint always has them
  (choice 4). Upstream runs one from an HTTP request (`pure/v1/dataquality/execute` and `…/reconciliation`), and
  legend-studio shows the rows in a grid, with a limit on how many. A caller can pick rules by name, ask for the
  count of all breaks (`DEFECT_COUNT`), and run the rule's query alone.
- **Not public:** what a failing rule does to a load or a view; where breaks are kept (`persistenceStrategy` is in
  the grammar, and no kind of it is public); what `expectedMatch` does (it is declared, and nothing reads it); what
  runs a rule on a schedule. Where lite has to answer one of these, the answer is lite's own, a register row the user
  rules.
- A relation rule or a comparison can also hold test suites (data, and the breaks expected as JSON).

## The rulings it rests on

- **The signed page:** step 7 is "Data quality rules, run as ordinary queries".
- **One road** (G1), **the database does the work** (G6) and **the execution tenet**: a rule's rows come from one
  query, planned and run like any other. Java writes the query and computes nothing.
- **Check what is asked** (`docs/decisions/check-what-is-asked.md`): a compile checks every rule; a query checks only
  what it reaches, so a model with a broken rule still answers the queries that do not touch it.
- **Upstream fidelity:** what a rule means is what upstream's generator makes of it (`dataquality.pure`,
  `datarecon.pure`, read at the pin). That generator is Pure; by the world-map tenet lite's is Java designed from it,
  which arranges shapes and computes no value.
- **Where things run:** a model through a data space, a table on a deployment (the user, 2026-12-22).
- **From anywhere, as the person asking:** a load is a word of the server's program and a call, of the program, Python,
  a page or lite's server (`docs/designs/2026-12-25-load-and-refresh-from-anywhere.md`). And what a server does on
  DuckDB the browser's own DuckDB does too (the user, 2026-12-26: "everything server does should be able to be done in
  browser duckdb").
- **No fallbacks:** what is not built is refused by name.

## The approach

**One new mechanism: the rule's query.** Given a rule, lite writes the query upstream's generator would, as Pure, and
hands it to the compiler as if a user had typed it. Nothing existing can do this: the only step that turns an element
into queries is the normalizer, for mappings.

```
###Lakehouse
Ingest trades::Trades Snapshot<CSV> writeMode=BatchMilestoned
[ TRADES( ID: Int, QTY: Int, DESK: Varchar(20) ) pk=[ ID ]; ]

###DataQualityValidation
DataQualityRelationValidation trades::TradeRules
{
   query: |#I{trades::Trades.TRADES}#->latest();
   validations: [
     { name: 'quantityIsPositive'; assertion: row|$row.QTY > 0; type: ROW_LEVEL; },
     { name: 'everyTradeHasADesk'; assertion: rel|$rel->rowsWithEmptyColumn(~DESK)->assertRelationEmpty(~[ID]); }
   ];
}
```

```
java -jar server_deploy.jar check --model trades/ --deployment trades::OnPostgres --rule trades::TradeRules --rows 10
rule,breaks
quantityIsPositive,3
everyTradeHasADesk,1

DESK,DQ_LOGICAL_DEFECT_ID,DQ_RULE_NAME,ID,QTY
FX,<32 hex characters>,quantityIsPositive,2,-5
,<32 hex characters>,everyTradeHasADesk,3,
…
```

(`trades::OnPostgres` is the deployment of the signed page's example. The command is not built: this is what it would
print.)

- **A rule is checked** by edition, as every element is (`docs/decisions/check-what-is-asked.md`). Legend-engine's
  edition checks at compile what its compiler checks (`DataQualityCompilerExtension`, `DataQualityValidationUtils`):
  the class and the tree's properties are there; a rule's query gives a relation; a row rule's assertion takes a row
  and gives a Boolean; any other ends in one of the two `assert…` functions; a rule's names are not repeated; a
  comparison's keys and columns are on both sides. It does not check a tree's constraints: its compiler drops a name
  the class does not have (`resolveNodeConstraints`), and the rule runs without it (choice 4). Lite's edition checks
  all of those and, at compile too, that each constraint a tree names is the class's, and what upstream refuses only
  when it writes the query, a constraint on a nested property for one; legend-engine's edition refuses both when the
  rule is first run. What lite has not built ("What it will not do") fails no compile in any edition: it is refused
  by name when the rule is run.
- **Where it runs.** A rule on a class runs where it says: its data space's execution context, or its mapping and
  runtime. A relation rule or a comparison whose query ends in `->from(…)` runs there. One that reads datasets or
  access points (`#I{…}#`, `#P{…}#`) names no place, and runs on the deployment its caller names, as a table opens
  on one. Two places, or none, is refused by name; so is a comparison whose two sides are in two databases.
- **Who asks.** One operation of the compiler, on every host as `query/plan` is, takes a rule's name, the deployment
  where one is needed and how many rows to show, and gives the rule's query. Whoever asked plans and runs it as any
  query, as themselves: no second runner. `check` is that call by name: a word of the server's program beside `load`,
  and a function of Python's and of a page's code. The word prints each rule's count of breaks and those rows as CSV;
  it ends with 0 when no rule has a break, 1 when one has or the run fails, 2 when its command line is wrong; it signs
  in as `load` does. A page and Python can check wherever they can run a query: the browser's own DuckDB and Python's
  now, Postgres and Snowflake with the page that lets a query run there as the person asking (the user, 2026-12-26:
  "we want to close the gaps you found too please").
- **The 15 helpers** (`rowsWithEmptyColumn`, `rowsWithValueOutsideRange`, `rowCountGreaterThan`, `relationEmpty`,
  the two `assert…` and the rest) become platform functions with upstream's signatures, verified against the pin.
- **Where rules meet the Lakehouse.** After a load: a rule over `#I{…}#->latest()` judges the current rows, and with
  `->forVectorJSON(…)` (step 2e) the rows as of a batch. On a data product: a rule over `#P{product.accessPoint}#`.
  On a materialized view (step 4): it is a dataset, read the same way. A comparison holds a dataset against its
  source's table, or a view against the query it was made from.
- **The apps,** later and only if asked: Query and DataCube list a project's rules beside its tables, and a rule opens
  as the grid of its breaks, on the deployment or the data space it runs on, since its query is an ordinary one. The
  demo shows each rule's count after a load. The first pull requests build none of this.

## What it will not do

- **Stop a load or a view** (agreed, below), or run by itself: what calls `check`, and when, is the page on views and
  availability's (`docs/designs/2026-12-24-materialized-views-and-availability.md`).
- **Keep breaks anywhere:** `persistenceStrategy` stays refused, as it is today and as the open-source engine refuses
  it, having no kind of it. A caller keeps the rows it is given.
- **`DQ_DEFECT_ID`**, a random id for each row of each run (choice 1).
- **Count a rule on a class that names no constraint** (choice 4): `check` refuses it by name, and its query is
  still given to whoever asks for it.
- **In a comparison:** no keys; Float and Binary columns among those compared; `aggregatedHash: true`; and a digest
  column named by the rule: each refused by name when the comparison is run (choice 3). With no columns named, every
  column is compared, as upstream. `expectedMatch` is kept and changes nothing, as upstream.
- **A rule whose query takes parameters,** and so a rule on a class with business or processing dates: refused by
  name. **A rule's test suites** stay read and are not run.
- **Upstream's other requests:** profiling a relation, suggesting rules, sample values, a query's row count.

## The proof

- **Checked:** the models upstream's own compiler test accepts and refuses
  (`TestDataQualityCompilationFromGrammar`), accepted and refused the same by a compile in legend-engine's edition; a
  broken rule fails a compile and no query that does not reach it; a constraint the class does not have, and one on
  a nested property, each fail a compile in lite's edition, and in legend-engine's the first run of the rule.
- **Run, on DuckDB (a server's, Python's and the browser's own, by one shared case) and Postgres with every pull
  request, and on Snowflake with its label:** for each kind, a table with known breaks; the rule's rows are the rows of
  the query written by hand (the table at the top), and none when the data is clean. Several rules in one run. A
  comparison finds a changed row, one only in the source and one only in the target. A rule on a class
  that names no constraint is refused by `check` by name, and its query answers every object.
- **On a history target:** after a load a rule over `latest()` sees a bad row; after the corrected batch it does not.
- **The command:** its three exit codes, its counts, its rows, and each refusal by name.
- **Speed:** a row rule over 1,000,000 rows, its time in the pull request beside the hand-written query's.
- **Tests whose answer could move:** none found. No model in the repository's projects holds a rule; the parser's
  fixtures do, and are only parsed. Any that a compile newly refuses goes to the user with its pull request.

## Agreed already

**A failing rule stops no load and no view.** Put to the user on 2026-12-24 as "What a failing rule does: it holds the
watermark, never the load. Bad rows are in the table until a corrected batch arrives", and agreed ("Agree on everything
for matview/barrier except (3) … (5) …", two other points). A load lands, `check` runs after it, and what holds readers
back from a bad batch is a watermark, which a rule with a break holds (step 6, the views page's "Agreed" list).

## For the user to choose

1. **What a run gives.** *Recommended:* both the count of all the breaks and, when asked for, the rows, as upstream
   shapes them, with `DQ_RULE_NAME` and `DQ_LOGICAL_DEFECT_ID` and without `DQ_DEFECT_ID`. A random id makes two runs
   of one plan differ (G10), and upstream's own second shape leaves it out. Downsides: a register row, a tool that
   reads `DQ_DEFECT_ID` finds none, and with rows the database is asked twice. And `DQ_LOGICAL_DEFECT_ID` is the
   digest of each value's text as the database writes it: the same for the same row and rule on one database, and
   not promised to be legend-engine's, or another database's, wherever two of them write a value differently. A
   Float is one such; no other type was tried. *Or* the rows alone, as upstream: a rule with a million breaks then
   sends a million rows. *Or* the count alone: it does not say which rows.
2. **A value that is missing.** Measured above: the rule on rows counts trade 6, which has no quantity, as breaking
   `QTY > 0` (Pure's answer, register row S40). The rule on a class does not return it, though a checked fetch of that
   trade says its constraint cannot be evaluated: upstream's filter comes first, and DuckDB keeps no row for
   `NOT (NULL > 0)`. *Recommended:* keep upstream's query as it is written, and read legend-engine's own answers for
   both on its runner when this is built; a difference found then goes to the user before it lands. Downside: a rule on
   a class says nothing of an object whose required value is missing; its author adds a rule for that. *Or* lite also
   returns objects whose constraint cannot be evaluated: more useful, and a difference from upstream by design.
3. **What a comparison compares.** *Recommended:* upstream's query as it is written, both sides in one database: the
   MD5 digest of each side's compared values as text, joined on the keys. Refused by name when run: no keys, and
   Float and Binary columns, which upstream writes as text first, a Float with an expression of 2,817 characters and
   19 `toString` calls for each value, while still warning that two databases can differ. Downsides: amounts kept as
   Float cannot be compared until that is built. And a digest is of a value's text, so two equal values written
   differently count as a break: measured on DuckDB, 1 in a `DECIMAL(10,2)` column is `1.00` and in a
   `DECIMAL(10,4)` column `1.0000`, their digests differ, and `==` calls them equal. That is what upstream's query
   says, since it takes a Decimal's text as it is; a rule's author brings the two sides to one scale in its two
   queries. *Or* lite compares the values themselves, with no digest: right for both cases above, since both sides
   are in one database, but neither upstream's columns nor, for such values, its verdict: a difference by design.
4. **A rule on a class whose tree names no constraint, or one the class does not have.** Upstream accepts both: its
   compiler drops a name it does not find, and with no constraint left its generator leaves out the step that keeps
   only the objects that break one. A run then answers every object the filter keeps: over five valid trades, a
   `check` that counted its rows would say 5 breaks, on every run. *Recommended:* a rule never checks less than it
   says. A name the class does not have is a compile error in lite's edition, and in legend-engine's it is refused by
   name when the rule is first run. `check` refuses by name a rule that names no constraint; its query is still
   upstream's, so an app shows what legend-studio shows. Downsides: two register rows; a model that legend-engine
   runs with a misspelt name is refused here until the name is put right; a rule written only to list objects with
   whatever defects they have is not counted by `check`. *Or* as upstream in both: a misspelt name is dropped in
   silence, and `check` says every object of such a rule is a break. *Or* `check` counts, for every rule on a class,
   only the objects that come back with a defect: that serves a rule with no constraint, by a second query upstream
   does not write and a meaning of lite's own, in which a constraint the tree did not name counts too (lite's checked
   fetch lists such a defect today, seen with the probe above; legend-engine's answer is not read yet).

## Tier and landing

This page lands on the user's word. Its pull requests are tier 2, each with `Design:` this page, on DuckDB and
Postgres, in order: (a) rules checked at compile, and the helpers; (b) the relation rule's query, the entry point and
`check`; (c) rules on classes; (d) comparisons. `run-cloud` on (b) to (d), since MD5 and a full join are each
database's own. New register rows, each ruled by the user before its pull request lands: what a run gives, its
logical id among it (choice 1); a comparison in one database, with keys and no Float or Binary; a rule's place
named by its caller; a constraint a class does not have, and a rule on a class that names none (choice 4).
