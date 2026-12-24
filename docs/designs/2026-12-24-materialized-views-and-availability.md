# Materialized views, their triggers, barriers and watermarks: one flow, built a step at a time (2026-12-24)

**Signed off:** the user, 2026-12-24: "Matviews should work almost identically to ingest only difference should be that
the source comes from the database so it's "load" is running sql instead of a copy command - that means it needs to be
able to do appends, snapshots, and incrementals, partitions etc etc - matviews should also be able to triggered from
upstream dependencies like when a dependency is ingested to rerun - that is the availability/barrier stuff - we can
build that in phases though - first version can just be manual refresh"; then "Let's go through materialized view and
barriers/availability together as one thing to have end to end holsitic view"; and, to the walk-through of this flow:
"Agree on everything for matview/barrier except (3) barriers will need to have complex logic like wait for business
date and other boolean logic , (5) the partition shouldn't close out the rows from that batch onward?"

Steps 4 and 6 of phase 6 (`docs/designs/2026-12-22-lakehouse-end-to-end.md`), as one page: it replaces the two drafts
of this date, on views and on barriers and availability. Their words sign the flow, its first two steps to build and
the choices marked agreed in the list at the end. Two are put to them and not yet answered: the barrier as a function
(step 4), and their question about partitions. One more, found by this page's review, is not yet put to them: a
triggered view that is rightly empty (step 3).

## The flow

| Step | After it | Built |
|---|---|---|
| 1. `load` | a delivery's files are a batch of their ingest, with history | on `main` |
| 2. `refresh` | a view's SQL runs in the database and lands as a batch, as a load does; each view's record says which batch of each source it read | now: the first version |
| 3. The trigger | a `load` goes on to refresh every marked view that is behind, each view after the views it reads | next, after `refresh` |
| 4. A view's barrier | a triggered view of several feeds waits until a condition of its author's holds, such as "both have landed today's business date" | on the user's go |
| 5. Watermarks | readers get one complete picture of several datasets and views, the same whenever it is read, and a rule keeps a bad batch from them without stopping a load | on the user's go |

Nothing runs in the background. `load`, `refresh`, `check` (the data quality page's) and `publish` are commands that
a person or a scheduler of the user's own runs: cron, Airflow, a build job. Each is safe to run twice and ends with 0,
1 or 2. The cost: someone runs and watches a scheduler, which holds the passwords, and nothing happens "when the data
arrives" unless whoever delivers it calls `load`. Step 3 takes the order of the commands off the scheduler's hands.

## The problem

- **A view is refused today.** On `main` at `6d6421e4` the model of step 2 is refused as it is built: "the ingest
  'md::Views''s dataset 'QUOTES_BY_SYMBOL' is made by a function other than a read of a table (|#>{db.table}#): a
  materialized view, which is not typed yet". `|incoming` and `|incomingMilestoned` are refused by name.
- **Its first use is waiting.** A time series is kept append only, and an access point over it shows each key's newest
  row. On Snowflake that read took 98 seconds at one billion rows, against 3 for a table of the current rows (measured
  with the loads, 2026-12-23). A view is where that table of current rows belongs.
- **Nothing ties a view to what it reads.** Whoever delivers a file has to know which views read it, and in what
  order, and run them. A view of two feeds has no "when both are in", and a reader of two datasets cannot say "both as
  they were when the day was complete": each is at whatever batch landed last.
- **Lite reads none of upstream's shapes for triggers, barriers and watermarks:** its JSON reader refuses each
  (measured on `main` at `6d6421e4`), and `forWatermarkId` and `asReproducible` are no functions of lite's.

## What upstream publishes (read, not recalled)

All of it is in legend-studio (`d0dd7ee`). The pinned legend-engine has no file named for an availability, a barrier
or a watermark, and legend-studio says of the Lakehouse's functions that they "aren't in the open-source engine". How
the Lakehouse runs any of this is not written anywhere: each answer below is lite's, and a register row.

- **A view** is a dataset whose source is a function, with a key, a write mode and partitions of its own, in an
  ingest beside delivered datasets. It may read a dataset's rows, its `|metadata`, and, as an incremental view, its
  `|incoming` rows ("those it has not read yet") or `|incomingMilestoned`; it must not read itself.
- **On an ingest:** `barrier?`, a function; `autoTrigger?`, a Boolean; `evaluationUser?`; `compute?`, a reference to
  a `Compute` element; `batchAttributes?`, a function. The one example that fills them is an ingest of one view:
  `barrier: x|$x.ready`, `autoTrigger: true`. In an ingest's built artifact each view has a `refreshType` (`FULL` or
  `INCREMENTAL`), an `autoTrigger`, the datasets it depends on and a `barrierQuery?` as SQL: so an ingest's barrier
  and trigger are its views'.
- **An `Availability` element:** `barrier`, a function; `extraIngestDefinitions`, ingests by name; `owner`;
  `notification?`; and tests, which say the most. A test's data is a relation named `barrier` with the columns
  `event_id`, `batch_id`, `ingest_path`, `appdir_id`, `batch_attributes` and `ingest_completed_ts_utc`: a row for
  each batch an ingest has completed. What a test expects is a watermark: a verdict (`evaluationResult`), an id and a
  batch for each ingest. One of its three written forms, `{"<ingest>": {"batchId": 102}}`, is what `forVectorJSON`
  takes. `meta::lakehouse::forWatermarkId('<watermark>')` reads "the rows of its input at the watermark it names".
- **Not public:** when a view is recomputed and what a refresh does to the rows kept; an availability's text; what a
  barrier's function is given and must answer (the two examples, `x|$x.ready` and `|1`, are placeholders); what
  evaluates one, and when; what an auto trigger starts; how a watermark gets its id. No public shape is a schedule.

## The rulings it rests on

- **The user's words above,** and of 2026-12-22: "add matview as a special kind of ingest that builds sql that
  inserts/updates/closes out rows directly in the database from tables that already exist - this also uses
  "milestoning" to keep everything reproducible". Their answers of 2026-12-20 for the live targets: Deephaven's
  loader makes each view at every start; the tab recomputes a view after each batch that changes what it reads.
- **The phase's page:** its step 2 is what a load is (what a batch does to the rows kept, one transaction, the ingest's
  lock and number, the record in `batch_metadata`, a command and no web address). Of step 6: "only the shape of a
  barrier and of an availability is public, not how they run".
- **Reading the past** (step 2e, being built): a read as of a batch is that step's rule. **Commands on a deployment**
  go through one door, which step 3 of the phase builds.
- **The execution tenet:** the planner writes a refresh, a barrier and a watermark as SQL and data only. **No
  fallbacks:** what is not built is refused by name, never read and then ignored.

## Step 2: a view is a load, run by `refresh`

A materialized view (a "view" below) is a dataset of an ingest whose load runs SQL in the database, where a file-fed
dataset's runs a copy. Everything after that is a load: the same batch, lock and number, the same rules for what its
rows do to the rows kept, the same record, the same history. No row leaves the database.

```
###Lakehouse
Ingest md::Ticks Delta<CSV> writeMode=AppendOnly
[
  QUOTE( SYMBOL: Varchar(12)[1], AT: Timestamp[1], BID: Decimal(18,4) );
]

Ingest md::Views
[
  // a snapshot: all its rows at each refresh, compared with the rows kept
  QUOTES_BY_SYMBOL( |#I{md::Ticks.QUOTE}#->groupBy(~[SYMBOL], ~[QUOTES: x | $x.AT : y | $y->count()]) )
    pk=[ SYMBOL ] writeMode=BatchMilestoned;

  // incremental: it reads only the batches of QUOTE it has not read yet, and keeps the newest row of each symbol
  // (of the rows it reads, the higher bid where two have one time, so that the order leaves nothing open)
  LAST_QUOTE( |#I{md::Ticks.QUOTE|incoming}#
                ->extend(over(~SYMBOL, [~AT->descending(), ~BID->descending()]), ~N:{p,w,r|$p->rowNumber($r)})
                ->filter(r|$r.N == 1)->select(~[SYMBOL, AT, BID]) )
    pk=[ SYMBOL ] writeMode=BatchMilestoned;
]

Deployment md::OnSnowflake
{ deploys: [ md::Ticks, md::Views ]; history: md::Snowflake keep [ appended: all, milestoned: versions ]; }
```

```
java -jar server_deploy.jar load    --model md/ --deployment md::OnSnowflake --ingest md::Ticks --file QUOTE=0932.csv
java -jar server_deploy.jar refresh --model md/ --deployment md::OnSnowflake --ingest md::Views

dataset,batch,already_landed,incoming,inserted,updated,terminated,read
LAST_QUOTE,2,false,2,1,1,0,md::Ticks 3
QUOTES_BY_SYMBOL,2,false,3,1,1,0,md::Ticks 3
```

`md::Ticks` had landed two batches (AAPL and MSFT at 09:30, then AAPL at 09:31), and the views had been refreshed once.
Its third batch brings AAPL at 09:32 and NVDA. The second refresh reads that batch alone, and `LAST_QUOTE` is then:

| SYMBOL | AT | BID | LAKE_IN_ID | LAKE_OUT_ID | |
|---|---|---|---|---|---|
| AAPL | 09:31 | 190.20 | 1 | 1 | closed by this refresh |
| AAPL | 09:32 | 190.40 | 2 | 999999999 | added |
| MSFT | 09:30 | 410.00 | 1 | 999999999 | untouched: the batch held no MSFT |
| NVDA | 09:32 | 131.00 | 2 | 999999999 | added |

Its row of `batch_metadata` says what it was computed from: `{"function": "5f1c…", "read": {"md::Ticks": 3}}`.

### How a view is a load

1. **`refresh` is to an ingest's views what `load` is to its file-fed datasets:** one batch of the ingest for all of
   them, in one transaction, under the ingest's lock, with its next number and a row in `batch_metadata` for each,
   whole or not at all. A view is recomputed after the views it reads. The lock comes first: what a refresh will read,
   and each view's place in it (4 to 6), are read under it, so two refreshes at once read no batch twice and none
   steps back.
2. **The function stands where the file stands.** Its rows, as the SQL lite writes for it as a query, are staged in a
   private table where they are compared with the rows kept, and go straight into the view's table where they are not.
3. **The function says what a file's read mode says.** One that reads `|incoming` gives a delta, as a `Delta` file
   does; any other gives a snapshot, all there is. From there every setting means what it means for a file-fed dataset.

| On a history target | A file-fed dataset | A view, in the first version |
|---|---|---|
| Append only | `Delta` into `AppendOnly`: its rows are added, none is ever closed | the same, of a function that reads `\|incoming` |
| A snapshot, compared | `Snapshot` into `BatchMilestoned`: closes what changed or is gone, adds what is new or changed | the same, of any other function |
| A snapshot, overwritten | `OverwriteOnSnapshot`: closes every open row and adds every row | the same |
| Incremental by key | `Delta` into `BatchMilestoned`: matched by key, no other key touched | the same, of a function that reads `\|incoming` |
| Partitions | a snapshot is all there is within the partitions its rows hold; an incremental's key holds its partitions | the same, so a partition its function gives no row of stays as it was (not yet answered: the choices) |
| A delete mark | the ingest's `deleteIndicator`: a row it marks closes its key and adds none; its field is a column of the table, or the file's last column, read only to mark | the same for the ingest's incremental views, the field always a column of the function's rows and of the table; a view that gives a snapshot has no use for it |
| A snapshot into `AppendOnly` | refused by name (answer 5 of the phase's page) | the same |
| An empty snapshot | refused unless the command says it is meant (`--may-be-empty`) | the same |
| One key twice in a delivery | refused | the same; a view's delivery can hold several batches (5), and its function keeps one row of each key over them (below) |
| The cleaning settings | step 2f's; refused by name until then | the same: they work on the staged rows, whoever staged them |
| Its table | made by its first batch; one whose columns differ from the model's is refused | the same, its columns the function's, in the types lite's plan gives them |
| Reading it | every version it keeps, as of a batch, `\|metadata` | the same |
| Lock, number, record, counts, whole or not at all | step 2's | the same, the lock taken first (1) |
| The databases | DuckDB, Postgres, Snowflake; BigQuery being built | the same three; BigQuery when its loads land |
| **What it reads** | a file, read by the ingest's format and dates | **datasets, each ingest as of a batch** (4 and 5 below); nothing is parsed |
| **The same delivery twice** | lands once, by its request id: the caller's, or its files' SHA-256 | **lands once, by its function and the batches it read** (7); a caller's id has nothing to add |
| **An old delivery sent again** | refused once its rows have changed | **cannot be:** a function over the same batches gives the same rows, where its order leaves nothing open ("What it will not do") |
| **When it runs** | `load`, by hand or from a scheduler | `refresh`, the same; **step 3 runs it when a dependency is loaded** |

The last four rows are the differences. Each is one the source forces, but the last, which is a phase; the rows above
them say where a view's delivery, which can hold several batches and is always a function's rows, bends a file's rule.

4. **A view reads each other ingest as of a batch:** the last one that ingest had landed when the refresh took its lock,
   read once and held for the whole refresh. Its own ingest it reads as it stands, which nothing can change while it
   holds the lock. So a refresh never sees half a batch; a load of its own ingest takes its turn, and one of another
   never waits.
5. **`|incoming` is the rows of the batches the view has not read:** those after the batch its last record names, up to
   the one this refresh reads, and every batch the first time. They have the dataset's columns, its digest where it
   keeps one, then `LAKE_BATCH_ID` and `LAKE_APPEND_TIME`. `|incomingMilestoned` is the same rows, with the columns a
   plain read of the dataset shows.
6. **The record says what the batch was computed from,** in `batch_source_info`, where a load's says its file: the
   function, by the SHA-256 of its SQL, and the batch read of each ingest. Nothing else keeps a view's place in what it
   reads, so its rows and its place land together or not at all.
7. **The same refresh twice lands once.** A view whose function is the one its last record names, and none of the
   datasets it reads has had a batch since, is left as it is, and the answer says which batch that was. So a scheduler
   may run `refresh` as often as it likes. It ends as `load` does: with 0 where its views are current, 1 where it is
   refused or fails, 2 where its command line is wrong.
8. **What each batch of a view landed can be worked out again:** it is the function, as a query, read as of the batches
   its record names (`forVectorJSON`), `|incoming` being the batches after those its record before names. A view that
   gives a snapshot and has no partitions holds, at each of its batches, exactly those rows; one with partitions holds
   them within the partitions they are in, and every other partition as it was. And the view itself is read as of any of
   its batches, as any dataset is.

**What a view may read:** datasets and views that its deployment lands on the same target, `|metadata`, access points
over those (`#P{}`), and the model's functions. Its function is typed when something first reads the view, never as the
model is built.

**The tab and Deephaven** do what the user's answers of 2026-12-20 say, and keep no history. In the tab a view is a real
table of its function's rows, replaced in one transaction (within its partitions, where it has them) after each batch
that changes what it reads, a view over a view after the one it reads. On Deephaven the loader makes each view at every
start from the request the planner wrote, and the server keeps it ticking; a view that fails is logged, the server stays
up, and lite's check on connect names it (`docs/records/deephaven-matview-spike-2026-12-20.md`).

### What a refresh costs, tried by hand (2026-12-24)

`LAST_QUOTE` above, and the same view as a snapshot, each written by hand as lite's loads write a batch, over a series
landed in batches, whose times only went forward and never tied. After every batch the two held the same current rows,
and each past batch of a view was its function over the batches its record named. Lite writes both functions above, read
without `|incoming`, as one query today, on DuckDB and on Postgres.

| | The series, and a batch of it | As a snapshot | Incremental, after one more batch | The newest row of each symbol, read from the series and from the view |
|---|---|---|---|---|
| DuckDB 2.0.1 | 100 million rows, 100,000 symbols; 100,000 rows | 3.0 to 3.5 s | 0.3 to 0.4 s | 1.3 s and 2 ms |
| Postgres 16 | 10 million rows, 100,000 symbols; 100,000 rows | 9.7 to 11.6 s | 1.6 to 2.2 s | 10 s and 35 ms |
| Snowflake, a Small warehouse | 1 billion rows, 1 million symbols; 1 million rows | 61 s the first time, with nothing kept to compare; a later one was not run | 5.7 s (a batch with a tenth of the symbols) to 11.2 s (all of them) | 66 s and 0.3 s |

- **An incremental view stays cheap as its series grows, and a snapshot does not:** it reads everything each time.
  Where the view itself is large, its compare on Snowflake also writes again every file a changed row is in: 8 minutes
  for changes scattered over a table of one billion rows, 71 over ten billion (measured with the loads, 2026-12-23).
- **Reading as of a batch is what keeps a view exact.** On Postgres a load of 1,000 rows was landed in the middle of a
  refresh. Reading the rows as they were at that moment, the view took them in, though its record named the batch
  before. Reading as of the batch, it did not.

## Step 3: the trigger, a load goes on to the views that read it

```
Ingest md::Views autoTrigger=true [ … ]
```

Then the `load` above prints its own lines and, after them, the lines `refresh` prints for `md::Views`.

- **What it means.** `autoTrigger=true` on an ingest with views is upstream's field with a meaning of lite's. When a
  `load` or a `refresh` has done its own work, the same run goes on to `refresh` each marked ingest with a view that
  reads a dataset the run has given a batch, its own ingest's among them, and then those that read its views. An
  ingest that is not marked is refreshed by hand.
- **Its order is over views, where the dependency is.** A view is recomputed at most once in a run, after the views
  it reads, and the views of one ingest that are ready together are one `refresh`, one batch. So an ingest is
  refreshed once in a run, or again where some of its views read another ingest's views that read its own. No view
  reads itself (step 2), so the run has an order and an end, and no shape of ingests is refused.
- **It is `refresh`, called.** Each is a batch of the view's own ingest, after the load's batch has landed, and never
  part of the load's transaction. So a view cannot undo a delivery. A view that fails is named, the run ends with 1
  and the load stays landed.
- **It asks which views are behind, not what has just landed.** `refresh` leaves a current view as it is. So a
  `load` whose delivery had landed already still goes on: it lands nothing, and brings up a view an earlier run left
  behind. A run ends with 0 only when the delivery has landed and every view it reaches is current.
- **A view that is rightly empty,** "trades with no price": an empty snapshot is refused unless the command says it
  is meant, so `load` and `refresh` take `--may-be-empty` with a view's name too, and a run passes it to the
  refreshes it goes on to (not yet put to the user: the choices).
- **Where:** a history target, where `refresh` is. The tab and Deephaven's loader make their views as they do today.

## Step 4: a view's barrier, a function (put to the user 2026-12-24, not yet answered)

With step 3 alone, a view of trades and prices is recomputed when trades land, over yesterday's prices, and again
when prices land. The user: "barriers will need to have complex logic like wait for business date and other boolean
logic". So a barrier is a function, upstream's field `barrier` on the ingest, with a meaning of lite's:

```
Ingest trades::Views autoTrigger=true
  barrier={latest |
       $latest->filter(r | !$r.is_new
                        || $r.batch_attributes->get('businessDate')->to(@StrictDate)->isEmpty())->size() == 0
    && $latest->extend(~DAY: r | $r.batch_attributes->get('businessDate')->to(@StrictDate))
              ->distinct(~[DAY])->size() == 1}
[ … ]
```

"Every feed has a new batch that says its business date, and they all say the same one." Two more, as an
availability writes them:

```
// trades, and prices or the fallback feed
barrier: latest | $latest->filter(r | $r.ingest_path == 'trades::Trades' && $r.is_new)->size() == 1
      && ($latest->filter(r | $r.ingest_path->in(['trades::Prices', 'trades::Fallback']) && $r.is_new)->size() > 0);

// every ingest has a new batch
barrier: latest | $latest->filter(r | !$r.is_new)->size() == 0;
```

All three were run as written on DuckDB and on Postgres, over a table of these columns and five sets of batches
(2026-12-24, with a probe that is not committed). Each answered as its words say, the first false where two feeds
say two dates and where none says one. `get` and `to` on a `Variant` are functions lite has today; Snowflake was not
run. The brackets in the second are Pure's: it reads `a && b > 0` as `(a && b) > 0`.

- **What it is given:** the picture about to be read, a relation with one row for each ingest in scope: the ingests
  a view's ingest reads, or an availability's own. A row holds that ingest's newest landed batch, in upstream's
  names where lite has the fact (`ingest_path`, `batch_id`, `batch_attributes`, `ingest_completed_ts_utc`), and two
  columns of lite's: `last_batch_id`, the batch the view's last refresh read or the last watermark names, and
  `is_new`, whether the ingest has landed a batch the last picture does not have. Before the first refresh or
  watermark there is no last picture, and every landed batch is new. An ingest that has landed nothing has a row
  with no batch, and `is_new` false. Lite has no `event_id` or `appdir_id`.
- **What it answers:** a Boolean. True means: refresh over, or publish, exactly those batches.
- **It is a query.** It is typed against those columns and planned like any other; the relation is a query over
  `batch_metadata` and lite's own records; the database computes the Boolean, and the statements that land a view's
  batch or record a watermark carry it as their condition. Java reports what they did.
- **A batch's attributes are given on the command that lands it:** `load … --attribute businessDate=2026-12-24`,
  kept in the batch's own record. A view's batch carries those given to the command whose run made it. A batch's
  business date is a fact about a delivery; the write mode `batch_milestoned_business_temporal`, which is held, is
  each row's business time. They are different things.
- **No clock.** `now()` and `today()` are refused in a barrier as in a view: a barrier compares batches with each
  other and with the last picture. A "today" that a use really needs is a parameter of the command, built when asked.
- **A current view is not asked.** `refresh` first leaves a current view as it is (step 2, point 7) and ends with 0,
  whatever its barrier says: after a refresh no batch is new, so a barrier asked then would be false. Only a view
  that is behind is put to its barrier.
- **While it does not hold,** a triggered refresh is skipped: the load says the view waits, prints the rows its
  barrier was given, and can still end with 0, since a held view is not a view left behind. A `refresh` by hand
  obeys the barrier too, and ends with 1. A barrier that cannot be evaluated is an error that names it.

## Step 5: watermarks for readers (on the user's go)

**A watermark is a batch for each ingest, written down.** An availability names the ingests that make one picture.
A command publishes a watermark when the picture is complete, and a query reads every dataset at it. (Not built.)

```
Availability trades::EndOfDay
{ ingests: [ trades::Trades, trades::Prices, trades::Views ]; rules: [ trades::TradeRules ]; barrier: latest | …; }
```

```
java -jar server_deploy.jar publish --model trades/ --deployment trades::OnPostgres --availability trades::EndOfDay
trades::EndOfDay#7  {"trades__Trades": {"batchId": 103}, "trades__Prices": {"batchId": 58}, …}

|#I{trades::Views.POSITIONS}#->forWatermarkId('trades::EndOfDay#7')
```

- **The element** is lite's own under upstream's name: its ingests, and optionally its rules and its barrier. As
  JSON it is upstream's `Availability`, its ingests in `extraIngestDefinitions`, its barrier in `barrier`.
- **A watermark is published when** some ingest has a batch the last watermark does not have, its barrier holds
  where it has one, every view in it is in step, and none of its rules has a break at those batches.
- **Four things must hold, and the rest follows from them.**
  1. *A read at a batch shows the table as it stood then:* its rows, and each row's `LAKE_IN_ID` and `LAKE_OUT_ID`
     as they were. Every row such a read gives was open at that batch, so its `LAKE_OUT_ID` reads 999999999,
     whatever has closed it since, and `latest()` gives the same rows whenever the query is run. The phase's page
     says which rows such a read gives, not what those two columns show: this is asked of step 2e's read.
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
- **`publish`** is a command on a deployment's history target, as `load` is. It ends with 0 when the picture is
  published, now or already, and with 1 when it is held, printing what holds it. It takes no ingest's lock, so on
  Postgres it holds up no load; on DuckDB a load and a `publish` refuse each other, as two loads do.
- **`forWatermarkId('<id>')`** is upstream's function with a meaning of lite's: each dataset is read as of its
  ingest's batch in that watermark, looked up by the database. A watermark that is not there is an error.
- **Where the trigger sits.** It neither waits for a watermark nor publishes one. The order is `load`, the refreshes
  it triggers, `check`, `publish`; a rule with a break holds the watermark, not the view.

## What it will not do

- **Run anything by itself.** Whoever runs a command is the caller and signs in as `load` does. Upstream's
  `evaluationUser`, `compute` and the `Compute` element, `batchAttributes` and the three generators, notifications (a
  command's output and exit code are the notice), `asReproducible` and `reproducible: true`, and an availability's
  tests are each refused by name. A pull's `schedule` and a product's `updateFrequency` stay what they are today.
- **Rebuild an incremental view whose function changed, or change a view's table once it is made:** a view whose
  columns have changed is refused by name, as any table is.
- **A function that reads the clock** (`now()`, `today()`): run again it would give other rows, so on a history target
  it is refused by name.
- **Settle a tie.** A function that picks rows by an order which ties leave open, as the newest row where two have one
  time, can give other rows run again, and as a snapshot can close and add rows that did not change. Its author makes
  the order total, as the example does. Lite cannot tell, so it is not refused.
- **A view with parameters, one over classes, one that reads itself** through views or access points (refused when the
  model is compiled, naming the loop), **one that reads a table that is no dataset or a dataset on another target, and a
  function lite cannot write as one query:** each refused by name.
- **Databricks,** which gets its views with its loads. Business time, which no dataset has yet.
- **A live target for watermarks:** the tab and Deephaven keep current rows only, so an availability there is
  refused by name. **The apps:** a list of watermarks to read at, in Query and DataCube, is later and only if asked.

## The proof

On DuckDB and Postgres with every pull request, on Snowflake every night and before a landing.

**`refresh`:**

- **every row of the table above that says "the same":** a view lands what a file with its function's rows would land,
  on the same tables, counts and record: append only, a snapshot compared and overwritten, incremental by key,
  partitions with each, a delete mark, and each refusal (a snapshot into `AppendOnly`, an empty snapshot without its
  flag, one key twice);
- after every load and refresh, a view that gives a snapshot and has no partitions holds what its function answers as a
  query, and read as of each of its batches, what the function answers as of the batches that batch's record names; one
  with partitions holds that within the partitions its function gives, and a partition it stops giving as it was;
- `LAST_QUOTE`, incremental, and the same view as a snapshot hold the same current rows after every batch, over a
  series with ties within a batch, each batch's times later than every earlier time of the same symbol; a row that
  comes in a later batch with a time no later than the one kept is kept by the incremental one and not by the
  snapshot, as said above; an append-only incremental view holds each incoming row once;
- two loads between two refreshes: a function that keeps one row of each key lands, and one that passes its incoming
  rows on is refused in words that say why, with the view's place where it was;
- a load landed in the middle of a refresh, by a second session on Postgres, is not in the view, and is in the next one;
- the same refresh twice lands once; one that breaks at each stage leaves nothing; two at once land no row twice and
  step no view's place back; a refresh and a load of one ingest take turns;
- a view over a view in one batch; a view across two ingests; each refusal by name;
- speed, reported in the pull request: an incremental refresh after one more batch, its start and sign-in aside, within
  1 s at 100 million rows on DuckDB, 3 s at 10 million on Postgres and 15 s at one billion on Snowflake;
- in the tab, after each batch a view holds what its function answers; on a real Deephaven server a view is read from a
  second session, ticks, is made again by a restart, and one that fails is named by the check on connect.

**The trigger:** a load of an ingest leaves the marked views that read it current, a view of a view among them; an
unmarked view is untouched. A view that fails leaves the load landed and the run ending with 1; the same command
again lands nothing, brings that view up and ends with 0. An ingest whose views read its own delivered datasets is
refreshed once a run. Where one ingest's views read another's, which read the first's, a run refreshes the first
twice, each view once, and ends with 0; the same command again lands nothing. A marked view that is empty lands
where the load says `--may-be-empty` of it, and is refused where it does not, the load landed.

**A view's barrier and watermarks, when each is built:** each example above over batches that make it true and
false, on every history target, the first also over batches that say no business date; before a view's first
refresh every landed batch is new and an ingest that has landed nothing has none, so the third example makes the
view once every feed has landed and not before; a view held after the first feed's load and recomputed once after
the second's; a `refresh` by hand that ends with 0 for a current view, whatever its barrier says, and with 1 for a
held one; a barrier that reads the clock refused by name. `publish` held with nothing new, the same answer when run
again, one watermark from two at once. A read at each of two watermarks gives back the rows saved at its batches,
with `latest()` and with a filter on `LAKE_OUT_ID`, before and after a later load. A bad row holds the watermark
and the corrected batch publishes it; a load between `refresh` and `publish` holds it, naming the view.

**Tests whose answer moves** are those that say a view or `|incoming` is refused (`LakehouseIngestTest`,
`IngestAccessorTest`). Each goes to the user with its pull request.

## The choices, each marked

The lead session walked the user through this flow and five decisions on 2026-12-24; their answer is the last quote
at the top. **Agreed** is by those words. **Follows** is from "almost identically to ingest". **Not spoken to** is
built as recommended unless they say otherwise, which the lead session has told them. **Not yet answered** was put
to them on 2026-12-24. The last, found by this page's review, is not yet put to them.

- **Agreed: the flow and its order,** with `refresh` and then the trigger built now, and nothing running in the
  background, at the cost said under the flow.
- **Agreed: a load triggers only the ingests marked `autoTrigger`.** Downsides: a load takes as long as its marked
  views, and a view that fails leaves the load landed and the run ending with 1.
- **Agreed: a view reads the last batch each source has landed, whether or not a watermark has it.** Downside: a
  batch that a rule then holds back from readers is already in the view. A view that gives a snapshot drops it when
  the corrected batch lands, but for a partition that only the held batch brought; an incremental view keeps what it
  took, but for the keys the corrected batch brings again. Not chosen: `refresh` reads at a watermark.
- **Agreed: a failing rule holds the watermark, never the load.** Downsides: readers who name no watermark still see
  the batch, and a rule with a break holds every later watermark until a corrected batch lands.
- **Follows: what an incremental view has "not read yet" is kept in its own batch records and nowhere else,** as
  what a load has landed is. Downsides: a key leaves such a view only by a delete mark, as it leaves an incremental
  dataset, and a row that a milestoned source closes is not among its `|incoming` rows, so the view does not see it
  go; a changed function applies from the next batch, and the rows before it stay as the old one made them; a row
  that comes late, no newer than the one kept, replaces it, until step 2f's "the highest version wins" is there. And
  a file is one batch, where a refresh reads every batch since the last: a function that passes its incoming rows on
  gives a key twice as soon as two batches bring it between two refreshes. It is then refused, in words that say so,
  until it keeps one row of each key, as `LAST_QUOTE` does, or declares "the highest version wins"; and, one refresh
  being one batch for all its views, no view of its ingest is refreshed meanwhile. Upstream says of
  `|incomingMilestoned` only "the batches not read yet, as milestoned", and lite's reading of it is the one above.
- **Follows: one refresh is one batch of one ingest, for all its views,** as one load is for all its files.
  Downsides: one view that fails undoes the others of that refresh; views chained across ingests are refreshed an
  ingest at a time, in the order the caller runs them.
- **Follows: a view that gives a snapshot keeps history only where it is declared `BatchMilestoned`,** as a snapshot
  does: any other is refused by name on a history target, with the word to write. Downside: legend-studio's own guide
  example, two such views in an append-only ingest, needs `writeMode=BatchMilestoned` on each before it lands there;
  the tab and Deephaven take it as it is.
- **Not spoken to: a view reads each other ingest as of a named batch, written in its record.** Downside: the slower
  read of a milestoned table's current rows on Postgres, above. *The other ways:* the rows as they are, which is
  simplest and, as tried, lets a view hold rows its record does not name. Or holding each source's lock, which keeps
  the read as it is today, makes every load of a source wait for the refresh, and on Snowflake needs whoever
  refreshes to be allowed to write to the sources' lock tables.
- **Not spoken to: a view reads datasets, not any table.** "Tables that already exist" is read as the tables of
  datasets already landed, by the same deployment, on the same history target. A table lite did not load has no
  batches, so a view over it could not be worked out again. Downside: such a view is refused by name until it is
  asked for. A dataset made by a plain read of another store's table, which the user agreed on 2026-11-14
  (`ingest-function-dataset`), stays what it is: a pull or a stream from its source, and no view.
- **Not spoken to: an incremental view is for a history target alone.** The tab and Deephaven keep no batches to
  read, so one is refused by name there. Downside: a model with such a view does not deploy to them.
- **Not yet answered: a barrier is a function** (step 4). A declared barrier, "every source has a new batch", was
  overruled: "barriers will need to have complex logic like wait for business date and other boolean logic". Step 4
  is written to that, each part as recommended:
  - *What it is given and answers:* the newest batch of each ingest, and a Boolean. Downside: if Tuesday's trades
    land before Monday's prices, Monday is never a picture. Or the function answers the batches themselves: it can
    publish a day a later delivery has overtaken, is harder to write, and has a view read the batches it names, not
    the last landed. Or it is given every landed batch, as upstream's test relation has, and every condition begins
    by picking the newest.
  - *A batch's attributes:* given on the command, kept in the batch's record. Downside: whoever delivers is trusted
    to say the date. Upstream's `batchAttributes`, a function the database computes from the batch's rows, can be
    added later and would write the same place: no trust in the caller, a meaning that is not public, and one more
    statement in every load.
  - *A `refresh` by hand:* obeys the barrier. Downside: an operator who must recompute anyway changes the model. Or
    it ignores the barrier, and a scheduler that also calls `refresh` defeats it.
- **Not yet answered: a view with partitions is all there is only within the partitions its rows hold,** as a
  partitioned snapshot is. So a view over a billion rows can be written to give its last days alone, and is compared
  within them. Downside: a partition the function stops giving, its source's rows being gone, stays in the view as
  it was, and the view then holds more than its function answers; a view that must follow such a change has no
  partitions. *The other way:* a function that does not read `|incoming` is always all there is, and what it no
  longer gives is closed. A view could then never give its last days alone: every other day would be closed. The
  user asked: "the partition shouldn't close out the rows from that batch onward?" The lead session answered them
  that day and waits for their reply: within the partitions a refresh's rows cover, a row the function no longer
  gives is closed from that batch on; only a partition it gives no row of stays as it was, as a file-fed snapshot
  with partitions; a view with no partitions closes everything gone.
- **Not yet put to the user: a triggered view whose right answer is empty** (step 3; found by this page's review).
  *Recommended:* the rule stays a file's, and the command's `--may-be-empty` names views too and is passed to the
  refreshes a run goes on to. Downside: a view that is empty on most days needs it on every load that can trigger
  it; without it that run ends with 1 and, a refresh being one batch, its ingest's other views stay behind. *Or* a
  view's empty snapshot lands with no flag, the batches it reads having each passed that check: nothing to carry, a
  view that a mistake empties closes all its rows in silence, and step 2's row "An empty snapshot" is no longer "the
  same". *Or* the model says it of a view, in a word of lite's own.

## Tier and landing

This page lands on the user's word. Each pull request is tier 2 with `Design:` this page. **Built now, `refresh`,** in
order: (a) a view typed by its function, what it may read, the loops and the refusals, and `load` passing views by;
(b) `refresh` on DuckDB and Postgres, views that give a snapshot, on step 2e's read as of a batch; (c) incremental
views; (d) Snowflake, with `run-cloud`, and BigQuery once its loads have landed; (e) the tab; (f) Deephaven's loader.
No pull request lands a view with partitions before the user's question about them is answered. **Then the
trigger:** `autoTrigger` read and written, and a load that goes on, through the phase's door for commands. **Each on
the user's go:** a view's barrier, with a batch's attributes; then watermarks: the element, the `watermark` table
and `publish`, `forWatermarkId` (after step 2e, whose read at a batch must show a row's two batch columns as they
stood), and rules in an availability (after the data quality page is built). New register rows, each ruled by the
user before its pull request lands: how lite runs a view; what the two `incoming` qualifiers read; `autoTrigger`;
`barrier` and a batch's attributes; the availability element; a watermark's id and table; `forWatermarkId`;
`publish`. Amended: `ingest-function-dataset`, `ingest-accessor`, `history-target`, `deployment-element`,
`lakehouse-ingest-grammar`.
