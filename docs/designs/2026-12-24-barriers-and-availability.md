# Barriers and availability, in three phases: first, a view reruns when what it reads is loaded (2026-12-24)

**Signed off:** Not yet signed off.

Step 6 of phase 6 (`docs/designs/2026-12-22-lakehouse-end-to-end.md`). The user, 2026-12-24: "matviews should also be
able to triggered from upstream dependencies like when a dependency is ingested to rerun - that is the
availability/barrier stuff - we can build that in phases though - first version can just be manual refresh".

So this page has three phases, in that order. **Signing it agrees the order and starts phase 1 alone,** once step 4's
manual `refresh` is there. Phases 2 and 3 are each built on the user's go. The choices are at the end.

| Phase | After it, a user can |
|---|---|
| 1. The trigger | deliver a file with one command and find every view that reads it current, with no script that knows which view reads what |
| 2. A view's barrier | have a view of several feeds recomputed once, when all of them have arrived, not once a feed over half a day |
| 3. Watermarks | read several datasets and views as one complete picture, the same whenever it is read, and keep a bad batch from those readers with a rule, stopping no load |

## The problem

- **Nothing in lite runs by itself.** A batch lands when someone runs `load`. After step 4 a view is as old as its
  last `refresh`: whoever delivers a file has to know which views read it, in what order, and run them.
- **A view of two feeds has no "when both are in",** and a reader of two datasets cannot say "both as they were when
  the day was complete": each is at whatever batch landed last.
- **Lite reads none of upstream's shapes for this:** its JSON reader refuses each of them (measured on `main` at
  `6d6421e4`), and `forWatermarkId` and `asReproducible` are no functions of lite's.

## What upstream publishes (read, not recalled)

All of it is in legend-studio (`d0dd7ee`). The pinned legend-engine has no file named for an availability, a barrier
or a watermark, and legend-studio says of the functions below that they "aren't in the open-source engine".

- **On an ingest** (`V1_IngestDefinitionSpecification.ts`): `barrier?`, a function; `autoTrigger?`, a Boolean;
  `evaluationUser?`, a name; `compute?`, a reference to a `Compute` element (a warehouse's size and settings);
  `batchAttributes?`, a function; on an `extendedIngestDefinition` also three functions named `…Generator`. The one
  example that fills them is an ingest of one view: `barrier: x|$x.ready`, `autoTrigger: true`, `evaluationUser:
  'service_user'`. The user guide's ingest, two delivered datasets and two views, has `autoTrigger: true` too. In an
  ingest's built artifact each view has a `refreshType`, an `autoTrigger` and a `barrierQuery?` as SQL: so an
  ingest's barrier and trigger are its views'.
- **An `Availability` element** (`_type: "Availability"`): `barrier`, a function; `extraIngestDefinitions`, ingests
  by name; `owner`; `notification?`, by `EMAIL` or `SLACK`; and tests, which say the most. A test's data is a
  relation named `barrier` with the columns `event_id`, `batch_id`, `ingest_path`, `appdir_id`, `batch_attributes`
  and `ingest_completed_ts_utc`: a row for each batch an ingest has completed. What a test expects is a watermark: a
  verdict (`evaluationResult`), an id (`watermarkId`) and a batch for each ingest. One of its three written forms,
  `{"<ingest>": {"batchId": 102}}`, is what `forVectorJSON` takes.
- **Reading at a watermark:** `meta::lakehouse::forWatermarkId('<watermark>')`, "the rows of its input at the
  watermark it names"; in an access point, `asReproducible($watermark)`, with the access point's `reproducible: true`.
- **Schedules:** none. A data product's `updateFrequency` (`DAILY`, `INTRADAY` and five more) is a label.
- **Not public:** an availability's text; what a barrier's function is given and must answer (the two examples,
  `x|$x.ready` and `|1`, are placeholders); what evaluates one, and when; what an auto trigger starts; how a
  watermark gets its id. Lite's answer to each is its own, a register row the user rules.

## The rulings it rests on

- **The user's words** above, and the signed page: "only the shape of a barrier and of an availability is public, not
  how they run. Watermarks, which `asReproducible` and `forWatermarkId` name, belong here."
- **Step 4's page** (`docs/designs/2026-12-24-materialized-views.md`, signed by the user, 2026-12-24): a `refresh` is
  a batch of the view's own ingest; its record says which batch of each ingest it read; a view that is current is
  left as it is. This page calls that command and changes nothing in it.
- **Loading is a command** (answer 4 of the signed page): lite's server does not know who is calling. Commands on a
  deployment go through one door, which step 3 builds.
- **Batches are numbered for each ingest,** and a table can be read as of one (steps 2 and 2e).
- **No fallbacks:** what is not built is refused by name, never read and then ignored.

## Phase 1: a load goes on to the views that read it

```
Ingest md::Views autoTrigger=true
[ QUOTES_BY_SYMBOL( |#I{md::Ticks.QUOTE}#->groupBy(…) ) pk=[ SYMBOL ] writeMode=BatchMilestoned; ]
```

```
java -jar server_deploy.jar load --model md/ --deployment md::OnSnowflake --ingest md::Ticks --file QUOTE=0932.csv
```

It prints the load's lines, then the lines `refresh` prints for `md::Views`. (Not built: what it would print.)

- **What it means.** `autoTrigger=true` on an ingest with views is upstream's field with a meaning of lite's. When a
  `load` or a `refresh` has done its own work, the same run goes on to `refresh` each marked ingest whose views read
  a dataset of the command's ingest, its own views among them, and then those whose views read theirs: each ingest
  once in a run, after the ingests its views read. Two marked ingests whose views read each other have no such order
  and are refused when the model is compiled. An ingest that is not marked is refreshed by hand, as in step 4.
- **It is `refresh`, called.** Each is a batch of the view's own ingest, by step 4's rules, after the load's batch
  has landed, and never part of the load's transaction. So a view cannot undo a delivery. A view that fails is named,
  the run ends with 1 and the load stays landed.
- **It asks which views are behind, not what has just landed.** `refresh` leaves a current view as it is. So a
  `load` whose delivery had landed already still goes on: it lands nothing, and brings up a view an earlier run left
  behind. A run ends with 0 only when the delivery has landed and every view it reaches is current.
- **Where:** a history target, where `refresh` is. The tab and Deephaven's loader make their views as they do today.

## Phase 2: a view's barrier (later, on the user's go)

With phase 1 alone, a view of trades and prices is recomputed when trades land, over yesterday's prices, and again
when prices land.

- **`waitFor=EverySource`,** beside `autoTrigger=true`, lite's own word: a triggered refresh is held until every
  ingest its views read has landed a batch that their last refresh did not read (the view's record says which it
  read). A load says which ingest a held view waits for; a held view is not behind, so the run can still end with
  0. A `refresh` by hand is never held.
- **It is declared, not programmed** (choice 1): upstream's `barrier` function stays refused by name.

## Phase 3: watermarks for readers (later, on the user's go)

**A watermark is a batch for each ingest, written down.** An availability names the ingests that make one picture.
A command publishes a watermark when the picture is complete, and a query reads every dataset at it. (Not built.)

```
Availability trades::EndOfDay
{ ingests: [ trades::Trades, trades::Prices, trades::Views ]; rules: [ trades::TradeRules ]; }
```

```
java -jar server_deploy.jar publish --model trades/ --deployment trades::OnPostgres --availability trades::EndOfDay
watermark,ingest,batch
trades::EndOfDay#7,trades::Trades,103
trades::EndOfDay#7,trades::Prices,58
trades::EndOfDay#7,trades::Views,41
{"trades__Trades": {"batchId": 103}, "trades__Prices": {"batchId": 58}, "trades__Views": {"batchId": 41}}

|#I{trades::Views.POSITIONS}#->forWatermarkId('trades::EndOfDay#7')
```

- **The element** is lite's own under upstream's name: its ingests and, optionally, its rules (choice 2). As JSON it
  is upstream's `Availability`, its ingests in `extraIngestDefinitions`. **Its barrier is declared too:** it holds when
  every one of its ingests has a batch its last watermark does not have, and no rule has a break at those batches.
- **A rule with a break holds readers at the last watermark, and does nothing else.** No watermark is published, so a
  query at a watermark goes on reading the last one. The load has landed, a query that names no watermark shows its
  rows, and a view is recomputed over them (step 4's choice 8, as recommended there).
- **Four things must hold, and the rest follows from them.**
  1. *A read at a batch shows the table as it stood then:* its rows, and each row's `LAKE_IN_ID` and `LAKE_OUT_ID`
     as they were. Every row such a read gives was open at that batch, so its `LAKE_OUT_ID` reads 999999999,
     whatever has closed it since. Then `latest()` and a reader's own filter on those columns give the same rows
     whenever the query is run. The signed page says which rows such a read gives, not what those two columns show:
     this is asked of step 2e's read.
  2. *A rule is judged by a query at the watermark:* `publish` runs each rule as a reader at the watermark about to
     be published would. Its verdict is about exactly the rows such a reader gets, whatever lands meanwhile.
  3. *A view in a watermark was computed from that watermark's batches.* For each view of an ingest it names,
     `publish` checks, in SQL, that no dataset the view reads has landed a batch after the one the view's record
     names and up to the one about to be published, its own ingest's datasets among them. Otherwise no watermark is
     published, and the view that is behind is named. An availability that names a view's ingest and an ingest it
     reads only through other views names their ingests too, or is refused by name.
  4. *One availability publishes one watermark at a time:* `publish` holds a lock of the availability's own, kept as
     the loader keeps an ingest's. Two at once take turns on Postgres; on DuckDB the second is refused at once.
- **Which rules it may name:** a relation rule or a comparison that reads only datasets of the availability's own
  ingests, names no place of its own and sets no batch of its own. Any other is refused by name.
- **`publish`** is a command on a deployment's history target, as `load` is. It ends with 0 when a watermark is
  published, 1 when it is held, saying by what, and 2 when its command line is wrong. It takes no ingest's lock, so
  on Postgres it holds up no load; on DuckDB a load and a `publish` refuse each other, as two loads do. Its table,
  `watermark`, has a row for each ingest in each watermark; a watermark's id is the availability's name and count.
- **`forWatermarkId('<id>')`** is upstream's function with a meaning of lite's: each dataset is read as of its
  ingest's batch in that watermark, looked up in `watermark` by the database. A dataset of an ingest the availability
  does not name is refused when the query is planned; a watermark that is not there is an error, never no rows.
- **Where the trigger sits.** It neither waits for a watermark nor publishes one. The order is `load`, the refreshes
  it triggers, `check`, `publish`; a rule with a break holds the watermark, not the view.


## What it will not do

- **Upstream's `barrier` function** and the three generators, `evaluationUser` (a command runs as whoever runs it),
  `compute` and the `Compute` element, `batchAttributes`, notifications (a command's output and exit code are the
  notice), `asReproducible` and `reproducible: true`, and an availability's tests: each refused by name.
- **Running a pull's `schedule`,** or acting on `updateFrequency`: they stay what they are today. **A live target:**
  the tab and Deephaven keep current rows only, so an availability there is refused by name. **The apps:** a list of
  watermarks to read at, in Query and DataCube, is later and only if asked.

## The proof

Each phase on DuckDB and Postgres with every pull request; a cloud database with `run-cloud`, as its loads land.

- **Phase 1:** a load of an ingest leaves the marked views that read it current, a view of a view among them, each
  with its own batch; an unmarked view is untouched. A view that fails leaves the load landed and the run ending
  with 1; the same command again lands nothing, brings that view up and ends with 0; a third time changes nothing.
  An ingest whose views read its own delivered datasets is refreshed once a run. Two marked ingests whose views
  read each other are refused by name.
- **Phase 2:** a view of two ingests is held after the first's load, naming the second, and recomputed once after
  the second's; a `refresh` by hand is not held.
- **Phase 3:** `publish` held with nothing new, a watermark once every ingest has loaded, nothing changed when run
  again, one watermark from two at once. A read at each of two watermarks gives back the rows saved at its batches,
  with `latest()` and with a filter on `LAKE_OUT_ID`, before and after a later load; an id that is not there raises.
  A bad row holds the watermark and the corrected batch publishes it; a load between `refresh` and `publish` holds
  it, naming the view, one that reads its own ingest too. Each refusal by name. The lookup's time is reported.

## For the user to choose

1. **What a barrier is in lite** (phases 2 and 3). *Recommended:* declared, as above: a view waits for every source,
   an availability for every ingest and for its rules. Upstream's `barrier` function is refused by name. Downsides:
   it cannot say "wait for the batch of today's business date"; a delivery the same as the last one lands no batch
   (step 2), nor does a view none of whose sources changed, so either holds what waits on it until the delivery has
   a request id of its own; and when upstream's meaning is known, lite's form will sit beside it. *Or* an
   availability holds once any ingest has a new batch: it never waits on a quiet feed, and no longer says the day is
   complete. *Or* a condition in Pure over the batches landed: its meaning upstream is a guess.
2. **Whether an availability names rules** (phase 3). *Recommended:* yes: it is how a failing rule keeps a bad batch
   from readers without stopping the load (choice 2 of the data quality page). Downsides: it is lite's own; readers
   who name no watermark still see the batch; and a rule with a break holds every later watermark until a corrected
   batch lands. *Or* no: a scheduler runs `check`, then `publish`, and a batch landing between is never checked.
3. **That nothing runs by itself.** Lite ships no scheduler: `load`, `refresh`, `check` (step 7) and `publish` are
   what a scheduler of the user's own calls, cron, Airflow or a build job, and each is safe to run twice and ends
   with 0, 1 or 2. *Recommended:* yes, until lite's server signs in to databases. The cost: someone runs and watches
   a scheduler, which holds the passwords, and nothing happens "when the data arrives" unless whoever delivers it
   calls `load`. *Or* a program of lite's that stays up and runs the commands on the model's schedules: it would hold
   passwords and act for no caller, the very questions the sign-in design is to answer.
4. **What `autoTrigger` does** (phase 1). *Recommended:* as above, for the ingests of views marked so, in the same
   run, after the load has landed. Downsides: a load takes as long as its views, and a view that fails leaves the
   load landed and the run ending with 1. *Or* every view that reads the ingest, marked or not: nothing to write, and
   no way to keep a costly view for the night. *Or* refused by name, and the scheduler knows which view reads what.

## Tier and landing

This page lands on the user's word, which starts phase 1 alone. Each pull request is tier 2 with `Design:` this page.
Phase 1, after step 4's `refresh` and through step 3's door for commands: `autoTrigger` read and written, and the
trigger. Phase 2, on the user's go: `waitFor`. Phase 3, on the user's go: (a) the element; (b) the `watermark` table
and `publish`; (c) `forWatermarkId`, after step 2e, whose read at a batch must show a row's two batch columns as they
stood; (d) rules in an availability, after the data quality page is built. A register row for each, ruled by the user
before its pull request lands: `autoTrigger`, `waitFor`, the element and its barrier, a watermark's id and table,
`forWatermarkId`, `publish`. Amended: `lakehouse-ingest-grammar`.
