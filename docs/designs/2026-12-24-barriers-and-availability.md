# Barriers, availability and schedules: watermarks published by a command (2026-12-24)

**Signed off:** Not yet signed off.

Step 6 of phase 6 (`docs/designs/2026-12-22-lakehouse-end-to-end.md`). Its choices for the user are at the end.

## The problem

Lite reads none of it. Measured on `main` at `6d6421e4`, with a probe that is not committed:

- An ingest's JSON with `barrier`, `autoTrigger`, `evaluationUser`, `compute` or `batchAttributes` is refused: "element
  'ingestDefinition' has a field no reader rule takes: 'barrier'". So are the elements `Availability`, `compute` and
  `extendedIngestDefinition`: "no reader rule for element _type 'Availability'". In text the grammar knows two
  elements, `Ingest` and `Deployment`, and none of these fields (read in `parser/section/LakehouseSectionGrammar.java`).
- `forWatermarkId` and `asReproducible` are no functions of lite's. `forVectorJSON` is step 2e's, in progress.
- Nothing in lite runs by itself. A batch lands when someone runs `load`. An ingest's `schedule=Daily(…)`, which is
  lite's own, is read and kept, and nothing runs it.

So a reader of two datasets has no way to say "both as they were when the day was complete". Each is at whatever
batch landed last.

## What upstream publishes (read, not recalled)

All of it is in legend-studio (`d0dd7ee`). The pinned legend-engine has no file named for an availability, a barrier
or a watermark (12,898 file names searched), and legend-studio says of the functions below that they "aren't in the
open-source engine".

- **On an ingest** (`V1_IngestDefinitionSpecification.ts`): `barrier?`, a function; `autoTrigger?`, a Boolean;
  `evaluationUser?`, a name; `compute?`, a reference to a `Compute` element (a warehouse's size and settings on
  Snowflake, Databricks or SingleStore); `batchAttributes?`, a function. On an `extendedIngestDefinition` also
  `barrierGenerator?`, `batchAttributesGenerator?` and `temporalDateGenerator?`, each naming a function. The one
  example that fills them is an ingest of a single materialized view: `barrier: x|$x.ready`, `autoTrigger: true`,
  `evaluationUser: 'service_user'`. The user guide's ingest, two delivered datasets and two views, also has
  `autoTrigger: true`.
- **In an ingest's built artifact,** for each materialized view: `refreshType` (`FULL` or `INCREMENTAL`),
  `autoTrigger`, the datasets and access points it reads, and its `viewFunctionQuery`, `barrierQuery?` and
  `selectQuery?`, each as SQL. So an ingest's barrier and trigger are its views', and a barrier becomes a query.
- **An `Availability` element** (`_type: "Availability"`, in the Lakehouse section): `barrier`, a function;
  `extraIngestDefinitions`, ingests by name; `owner`; `notification?`, by `EMAIL` (an address) or `SLACK` (a channel
  and a format); and tests. An `ExtendedAvailability` adds `barrierGenerator` and `batchAttributesGenerator`.
  legend-studio keeps it as the JSON it was given and understands only its tests.
- **Its tests say the most.** A test's data is a relation named `barrier` with the columns `event_id`, `batch_id`,
  `ingest_path`, `appdir_id`, `batch_attributes` and `ingest_completed_ts_utc`: a row for each batch an ingest has
  completed. What a test expects is a watermark: a verdict (`evaluationResult`, true or false), an id (`watermarkId`),
  and a batch for each ingest (`watermarkBatches`: `ingestDefinitionPath`, `batchId`). It is written in one of three
  forms, and the one named `ALLOY_QUERY`, `{"<ingest>": {"batchId": 102}}`, is what `forVectorJSON` takes.
- **Reading at a watermark:** `meta::lakehouse::forWatermarkId('<watermark>')`, "the rows of its input at the
  watermark it names"; `forVectorJSON`, the rows in the batches it is given; in an access point,
  `asReproducible($watermark)`, with the access point's `reproducible: true`.
- **Schedules:** none. A data product's `updateFrequency` (`DAILY`, `INTRADAY`, `ON_DEMAND` and four more) is a
  label. No public shape ties a data product to an availability.
- **Not public:** the text an availability is written in; what a barrier's function is given and must answer (the two
  examples, `x|$x.ready` and `|1`, are placeholders); what evaluates one, and when; what an auto trigger starts; whom
  `evaluationUser` names; how a watermark gets its id and where it is kept. Lite's answer to each is lite's own, a
  register row the user rules.

## The rulings it rests on

- **The signed page:** step 6, and under it "only the shape of a barrier and of an availability is public, not how
  they run. Watermarks, which `asReproducible` and `forWatermarkId` name, belong here."
- **Loading is a command** (answer 4 there): lite's server does not know who is calling. Signing the server in to a
  database is a design of its own, not started (the user, 2026-12-15).
- **Batches are numbered for each ingest** (answer 2), `batch_metadata` has a row for each dataset in each batch, and
  a table is read as of a batch by `LAKE_IN_ID <= n AND LAKE_OUT_ID >= n` (step 2).
- **A view is recomputed by a command:** step 4's page, being written by another session, owns that command.
- **The database does the work** (G6): which batch a watermark holds is looked up by the database, never by Java.
- **No fallbacks:** what is not built is refused by name. A setting that is read and then ignored is a defect: the
  signed page lists partitions "accepted, then ignored" among its problems.

## The approach

**A watermark is a batch for each ingest, written down.** An availability names the ingests that make one picture.
A command publishes a watermark when the picture is complete, and a query reads every dataset at it.

```
###Lakehouse
Availability trades::EndOfDay
{
  ingests: [ trades::Trades, trades::Prices ];
  rules: [ trades::TradeRules ];
}
```

```
$ legend-lite publish --model trades/ --availability trades::EndOfDay --on trades::OnPostgres
watermark,ingest,batch
trades::EndOfDay#7,trades::Trades,103
trades::EndOfDay#7,trades::Prices,58
{"trades__Trades": {"batchId": 103}, "trades__Prices": {"batchId": 58}}

|#I{trades::Trades.TRADES}#->forWatermarkId('trades::EndOfDay#7')
```

(The command is not built: this is what it would print. The last line is a query a reader then writes.)

- **The element** is lite's own under upstream's name, in a written form of lite's, since upstream's is not public:
  its ingests and, optionally, its rules (choice 2). As JSON it is upstream's `Availability`, its ingests in
  `extraIngestDefinitions`, the one public field that names ingests, and `owner` kept.
- **Its barrier is declared, not programmed** (choice 1): it holds when every one of its ingests has landed a batch
  that the availability's last watermark does not have, and none of its rules has a break at those batches.
- **A rule with a break holds readers at the last watermark, and does nothing else.** No watermark is published, so a
  query at a watermark goes on reading the last one. The load has landed and is not undone, and a query that names
  no watermark shows its rows. Whether a view is recomputed over them is step 4's page: this one takes no side.
- **Three things must hold, and the rest follows from them.**
  1. *A read at a batch shows the table as it stood then:* its rows, and each row's `LAKE_IN_ID` and `LAKE_OUT_ID`
     as they were. Every row such a read gives was open at that batch, so its `LAKE_OUT_ID` reads 999999999,
     whatever has closed it since. Then `latest()`, and a reader's own filter on those columns, mean at a watermark
     what they meant at that batch, and a query at a watermark gives the same rows whenever it is run. The signed
     page says which rows a read at a batch gives and not what those two columns show: this page needs that of
     step 2e's read, and it is put to the lead for that step and for the user.
  2. *A rule is judged by a query at the watermark:* `publish` runs each rule as a reader at the watermark about to
     be published would. Its verdict is then about exactly the rows such a reader gets, and a load that lands
     meanwhile changes neither.
  3. *One availability publishes one watermark at a time:* `publish` holds a lock of the availability's own from its
     first read to its record, kept as the loader keeps an ingest's (`batch_lock`). Two at once take turns on
     Postgres; on DuckDB the second is refused at once, as a second load is.
- **Which rules it may name:** a relation rule or a comparison that reads only datasets of the availability's own
  ingests, names no place of its own and sets no batch of its own. A rule on a class, one whose query ends in
  `->from(…)`, one that calls `forVectorJSON` or `forWatermarkId`, and one that reads anything else are refused by
  name: the watermark could not say which rows they were judged on.
- **`publish`,** in the server's program beside `load`, on a deployment's history target, signing in as `load` does.
  It reads the last batch each ingest has landed, and runs the rules at those batches. If the barrier holds, it
  records the watermark and prints it, with the form `forVectorJSON` takes. It ends with 0 when a watermark is
  published, 1 when the barrier does not hold, saying which ingest has nothing new or which rule has how many
  breaks, and 2 when its command line is wrong. Run again with nothing new landed, it changes nothing. It takes no
  ingest's lock, so on Postgres it holds up no load. DuckDB lets one program at a time write a file, so there a load
  and a `publish` refuse each other, as two loads do.
- **One table of lite's own, `watermark`,** on a history target: a row for each ingest in each watermark, with the
  availability, its count, the batch and the time. A watermark's id is lite's own, the availability's name and its
  count, since how upstream makes one is not public. Which schema the table and the availability's lock sit in is
  for the pull request that builds `publish`, tried by hand on both databases first: the signed page puts lite's own
  tables beside an ingest's, and one availability can name ingests of several schemas.
- **`forWatermarkId('<id>')`,** upstream's function called by its name, with a meaning of lite's: each dataset is read
  as of its ingest's batch in that watermark, by step 2e's rule, the batch looked up in `watermark` by the database.
  A dataset of an ingest the availability does not name is refused when the query is planned. A watermark that is
  not there is an error when it runs, never an empty answer.
- **Nothing runs by itself.** Lite ships no scheduler. `load`, step 4's command for a view, `check` (step 7) and
  `publish` are what a scheduler of the user's own calls: cron, Airflow, a build job. Each is safe to run twice, says
  what it did as CSV and ends with 0, 1 or 2, so a script can chain them. What that costs: someone has to run and
  watch a scheduler; it holds the passwords and the order of the commands; and nothing happens "when the data
  arrives" unless whoever delivers it calls `load`.

## What it will not do

- **Upstream's `barrier` function,** on an ingest or an availability, and `barrierGenerator`: refused by name until
  its meaning is public, or the user rules one (choice 1).
- **`autoTrigger: true`:** refused by name until step 4's command is there to be called (choice 4).
- **`evaluationUser`:** refused by name. A command runs as whoever runs it; the name has a meaning only once lite's
  server signs in. **`compute`** and the `Compute` element: refused by name; a query runs on its connection's
  warehouse. **`batchAttributes`** and its two companions, and **`temporalDateGenerator`:** refused by name.
- **Notifications:** `publish`'s output and exit code are the notice; the user's scheduler sends the mail.
- **`asReproducible($watermark)`** and an access point's `reproducible: true`, a watermark given as a variable, and
  an availability's tests: refused by name. `forWatermarkId` takes an id written in the query.
- **Running a pull's `schedule`,** or acting on `updateFrequency`: they stay what they are today.
- **A live target** (the browser tab, Deephaven): it keeps current rows only, so an availability deployed there is
  refused by name. **The apps:** a list of watermarks to read at, in Query and DataCube, is later and only if asked.

## The proof

- **Read:** legend-studio's own files (`TEST_DATA__AvailabilityRoundtrip.ts`, its ingest fixtures): lite reads what
  this page says it reads and refuses the rest, each by name.
- **Published, on DuckDB and Postgres with every pull request:** with nothing new, held, naming the ingest; with one
  ingest of two loaded, held; with both, a watermark of their last batches; run again, nothing changes; a load later,
  the next watermark. Two `publish` at once leave one watermark: on Postgres they take turns, on DuckDB the second
  is refused. On Postgres a load that lands while `publish` runs changes neither its verdict nor its watermark; on
  DuckDB whichever of the two comes second is refused at once.
- **Read at a watermark:** step 2's test already saves the current rows after every batch; after several batches and
  two watermarks, a read at each watermark gives back the rows saved at its batches, across two ingests. An id that
  is not there raises.
- **Held by a rule:** a batch with a bad row holds the watermark, with the rule's name and its count; the corrected
  batch publishes it, and a read at the older watermark never shows the bad row. The same with the rule written
  over `#I{…}#` alone, over `#I{…}#->latest()` and with a filter of its own on `LAKE_OUT_ID`: the closed bad row
  is judged by none of them, and a bad row that a later batch has closed is still judged at the batch it was open
  in. A rule on a class, one
  with a `->from(…)`, one with a `forVectorJSON` and one that reads another ingest's dataset are each refused by
  name.
- **By hand first,** on Postgres and DuckDB: the lookup's SQL over a table of 1,000,000 current rows and twenty
  batches, its time against step 2e's read at a batch given as a number, reported in the pull request.

## For the user to choose

1. **What a barrier is in lite.** *Recommended:* declared, as above: every ingest has a new batch, and no rule has a
   break. Upstream's `barrier` function is refused by name. Downsides: it cannot say "wait for the batch of today's
   business date" or "either of two ingests"; an ingest whose delivery is the same as the last one lands no batch
   (step 2), so it holds the watermark, and everyone else's new batches with it, until its caller gives each
   delivery a request id; lite reads no availability written for Legend as it stands; and when upstream's meaning is
   known, lite's form will sit beside it. *Or* a condition written in Pure over the batches
   that have landed (upstream's six columns), true or false. Downsides: what such a function is given and answers
   upstream is a guess, so a model written for lite could mean something else there; and more to build, batch
   attributes among it.
2. **Whether an availability names rules.** *Recommended:* yes. It is how a failing rule keeps a bad batch from
   readers without stopping the load (choice 2 of the data quality page): readers at a watermark never see it.
   Downsides: it is lite's own, a register row; readers who name no watermark still see the batch; and a rule with
   a break holds every later watermark until a corrected batch lands. *Or* no: a scheduler runs `check`, then `publish`.
   Downside: a batch can land between the two, and be published unchecked.
3. **That nothing runs by itself.** *Recommended:* yes, until lite's server signs in to databases: the four commands,
   called by the user's scheduler, at the cost said above. *Or* a program of lite's that stays up and runs the
   commands on the model's schedules. Downsides: it would hold passwords and act for no caller, the very questions
   the sign-in design is to answer; and it is one more thing to keep running and to watch.
4. **`autoTrigger` on a view.** *Recommended:* it means that the command which lands a batch goes on, in the same
   run, to recompute the views marked so that read it, in the order they read each other. It is built after step 4,
   on that page's terms, and refused by name until then. Downsides: a load takes as long as its views do, and a view
   that fails leaves the load landed and the run ending with 1. *Or* it stays refused by name, and the scheduler
   calls the view's command after each load: the scheduler must then know which view reads which dataset.

## Tier and landing

This page lands on the user's word. Its pull requests are tier 2, each with `Design:` this page, in order: (a) the
element read, written and checked, and upstream's fields refused by name; (b) the `watermark` table and `publish`, on
DuckDB and Postgres; (c) `forWatermarkId`, after step 2e, whose read at a batch must show a row's two batch columns as
they stood; (d) rules in an availability, after step 2e and after the data quality page is built. Then the cloud
databases, each with `run-cloud`, as their loads land. New register rows, each ruled by the user before its pull
request lands: the availability element and its declared barrier; a watermark's id and table; `forWatermarkId`'s
meaning; `publish`. Amended: `lakehouse-ingest-grammar`, for the fields refused by name.
