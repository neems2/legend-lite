# Not now

**Nothing on this page is begun without the owner's word.** None of it turns one of the 55 steps in `GOAL.md`, and you need not read it to do that work.
It is here so that nothing is lost, and so that what you find on the way has a place: write one line, and go on.

## First, once the owner says so

**A class with no dates counts old and corrected rows together, without a word.** Over a table that keeps history, a query and a data product add up every
version of a row; a kept view gives the current ones. The owner approved the cure on 27 December ("Yes current rows by default"), and it was never built.
Nobody in the week writes such a class straight over a feed, so none of the 55 turns on it. Most teams will write one, and from their first correction on
their totals are wrong. `work/plain-class.md` has what was approved, `work/plain-class.py` shows it. One page for the owner's signature, then the build.

## Found on the way

Newest first. One line each: the day, what you saw, and how to see it again.

- 1 January (the review of #817, the amendment). A question over two or more Iceberg tables first reads each ingest's `batch_lock` table, so a
  reader given the tables but not the lock would be refused. Tried in piece 4's first pull request, 1 January: a product over two tables reads
  each lock in its own text, so whoever was given the product reads it and needs nothing else (a case of the server's test). Only a question over
  the two tables themselves asks the lock first, and a person not given it is refused by its name. That is an account that reads the desk's own
  tables, whose list comes with the second pull request: it names each ingest's lock then. A catalog's name inside DuckDB is
  `<warehouse> at <host:port>`, so a `GRANT` on an Iceberg table names three parts, the first in quotes. Its note 1 is wording only: the page
  says "every read sends" both forms, and the variable form is sent only for a question over two or more Iceberg tables.
- 2 January (the review of #818, should-fix 1). The signed page's point 5 says that behind the check DuckDB itself is closed off (no file,
  address or database but a load's folder and the server's catalogs). The first pull request does not do it: the check is the only line, and
  the review found no way past it. The warehouse does it with `allowed_directories` and `enable_external_access = false`; here the catalog's
  address and its warehouse must stay open, which is not tried. It belongs with the second pull request, where a load's folder is named.
  Brought to the owner with #818.
- 2 January (the review of #818, should-fix 2, what is left of it). The server opens its file by its own spelling now, so one engine signs in
  to each catalog once and a second sign-in with other values is refused. The names of the catalog's key still come from the model: before the
  first question that signs in, a signed-in person's model can make the server send any two values of its environment to its own catalog as
  the id and the secret (the catalog refuses them). To close it the server must be told the names as it starts, a change to `--iceberg`.
- 2 January (the owner's question on #818's static setting). The run code's doors are static, so the server's one DuckDB is one
  process-wide slot (`com.legend.caller.Shared`). Clean sheet, opening a database is an object the server owns and the only way to a
  connection; the slot moves into it in one step when exec's doors become an object. It makes no step pass.
- 2 January (the review of #818, a note). `ReaderFunctionsTest` reviews DuckDB's own functions as the warehouse loads them. Lite's server
  also loads `avro` and `iceberg`, which add two functions with no side effect today (`iceberg_bucket`, `iceberg_truncate`). No test reviews
  this server's list when an extension changes.
- 1 January (writing the first test of people on the one DuckDB). A product's access point over an ingest with no `datasetGroup`, deployed
  `as Iceberg(..., namespace='desk')`: the deploy fails, "Table with name "main.trades" does not exist because schema "main" does not
  exist". The load puts the table in the namespace and the view looks for it under the ingest's own group. It fails loudly, and the week's
  model names a group on every ingest, so it stops no step. To see it: `OneDuckDbIcebergTest`'s model without `datasetGroup=desk`.
- 1 January (the week's first play over Iceberg tables, from Python, 41 of 55). `publish` leaves out that a product's tables are Iceberg
  tables, and the catalog's connection: it writes `history: desk::Con;`. So whoever holds the published file and nothing else cannot read the
  product from Python (9.14 and 9.15 over Iceberg tables: "schema ... does not exist", the catalog not being signed in to). Through lite's
  server the server signs in to the catalog itself, so look again when piece 4's first pull request reads a product there, and mend
  `publish` only if a step still needs it. To see it: `ON=iceberg` in `story/play.sh`, steps 9.14 and 9.15.
- 1 January (the review of #809, its notes). The Iceberg page (`2026-12-27-iceberg-tables.md`, lines 127 and 166) still names
  `2026-12-26-one-duckdb-many-people.md`, which is not in the tree; #809's accounts table dropped the word "lasting" of the signed page (a
  load does make temporary tables); `2026-12-28-who-makes-and-who-loads.md`, point 4, gets a dated line when `GRANT` in `#SQL` is built;
  the week's scripts come into the repository with the week's test. The first two go with the amendment of point 5.
- 1 January (the page of one DuckDB for several people, #809, as changed to the owner's answers of that day). Left out, since they turn none
  of the 55: a server started with a Kerberos key and no `--duckdb`, which still answers a model that names a DuckDB in memory, a way into a
  shared server (closing it moves `BusyTest`'s answer; the owner: "Yes that's fine to refuse only with duckdb server flag"); a dialect of
  `#SQL{ }#` that reads DuckDB's own spellings, beside Postgres's and IQ's (the owner: "maybe we want a duckdb dialect of that"), built only
  where a step cannot be said without it; signing in by a password (the owner: "if it simplifies let's only do kerberos"); and `GRANT` and
  `REVOKE` through lite on Postgres and Snowflake, where the database's own tools give rights. (A door that speaks Postgres's protocol, and a
  query that names what is deployed as the database does, were here and are now follow-ups of that page, on the owner's word.)
- 1 January (step 7's review, a should-fix; planned, not run: the database's own "no such table" is expected, no row wrong). A query asked
  through a product's model with no runtime is placed on every deployment that deploys a product with that mapping, also one that loads
  none of the tables the mapping reads (a product deployed apart from its ingest): `desk::Trade.all()->...->withMapping(desk::OnTables)` was
  placed on `desk::Aside` and planned `SELECT ... FROM TRADE` there. The place: `DeploymentPlanner.placesOf`, the branch for products that
  are not read; the reviewer's fix: `CrossStoreGuard`/`DeploymentPlanner.landed`, which refuses the like by name already ("does not load
  it"), or leave such deployments out of `placesOf`. The whole report is on #783.
- 1 January (step 6's review, three should-fix; each a refusal or a silence, no row wrong or lost; none run, all read from the code). The
  whole report is on #782.
  1. An ingest with no barrier whose refresh follows another ingest that may wait (`first`), and one of whose views reads another team's
     product: that product is treated as read by a barrier that asked nothing of it, so a refresh by a model older than the other team's
     deploy may be refused (`PRODUCT_STANDS_ON`) where the same refresh with no waiting feed lands. The place: `HistoryPlanner`, about lines
     707 to 713; the reviewer's fix: add `Theirs` there only when the ingest declares a barrier.
  2. State views deployed by a `main` of before step 6 have no `batch_attributes` column: a team that upgrades before the other redeploys
     gets the database's own missing-column error. The place: `OthersRead.asked()`, which should name the columns it needs and refuse in
     lite's words ("the owner must redeploy").
  3. Another team's product that can never say a day (its ingest names no class) silences what is built over it, where the same feed inside
     the team is skipped. The register's words cover the answer; #782's description says otherwise. The place: `RefreshedView.now`,
     `HistoryPlanner.said`, `FeedsSay.may`.
- 1 January (step 5's review, a should-fix; refused, in the wrong words; nothing leaks). A `#SQL{}#` text in a class's derived property that reads
  the team's own store is refused when the file is published as "the public file does not compile by itself ... Can't find database", where a
  function with the same text is told the way through ("... is not published: it reaches ... the store ..., which is this team's own"). By the
  code, a text in a constraint or a mapping's expression has the same gap. The place: `PublicFile.read`, which asks `inTexts` of functions alone.
  Two notes of the same review: `ConnectionSpecification.madeForItsConnection()` is added and nothing calls it; `create-data-space` on a product
  with a `Relation<Any>` access point is refused without naming the access point. And of its second look: joining a product to a `Relation<Any>`
  function inside an access point fails with `IllegalStateException: declared output 'ID' missing from the contract list [SYMBOL, QTY]`, on the
  whole model as in the public file. Both reports are on #776.
- 1 January (step 4's review, a should-fix; refused at planning, nothing lands). Where two deployments on one database each land different views
  of one ingest, the refresh of one is refused in false words, "the views of a::Views read each other in a loop", and `rights` with it. On `main`
  before step 4 the same refresh was refused too. The model: ingest `a::Views` with `W` (over a feed) and `K` (reads `#P{a::P2.w}#`); `a::D2` deploys
  the feed and `a::P2`, whose `w` reads `W`; `a::D1` deploys only `a::P1`, which reads `K`; plan `a::D1`. The place: `HistoryPlanner.refreshing`,
  `read.addAll(DataProducts.throughOthers(...))`, which should keep only the views this refresh lands. The whole report is on #775.
- 1 January (step 3's review, its second look; stopped before it landed, the right way left). A filter or a sort that gives a window's column to a
  deployed function in one step is refused: on DuckDB by name (`ValuesBesideMacros`), on Postgres as "a QUALIFY or sort holding a subquery cannot be
  re-addressed". In two steps it answers: the function's answer as a column first, then the filter. The right way is for the filter to isolate its
  select, as an extend does (the reads of an enclosing row in `Lowerer.scopedResolver`). See it:
  `DeployedAccessPointsDuckDbTest.aWindowsValueThatAFilterGivesAFunctionIsRefused`.
- 1 January (step 3's review, a should-fix, from the reviewer's search; there before step 3). A flatten's value that reads a column of the row around
  it turns every miss into "collection-relation value must be self-contained", also where the row has the column and its select cannot write it in
  place (a group's, a window's): the same catch that step 3's review had mended for a deployed function. See it: `CollectionRelations.flatten`.
- 1 January (step 2's review, its must-fix; left for later on the owner's word, "Okay let's try it and see"). On a feed whose rows carry dates (a
  Snapshot of days, a Delta cleaned by version, a TemporalSnapshot), an unchanged file sent again with no id beside a corrected one is refused, in words
  that say its rows changed. Nothing wrong lands, and the delivery lands with an id of its own. See it: the tests in the reverted commit 4559aaa297
  (`HistoryBusinessDates`, "one file of several, again"; `HistoryMadeUp.beside`). That commit's fix is not to be used as it is: where the sender gives
  both dates, it lets an earlier file undo a corrected end without a word (the second report on #770).
- 31 December (step 2's review, a note). A delivery whose model reads its files another way than when they landed is refused in words that say the
  model "reads more of its files' columns now", also where it reads fewer: the refusal is right and the words are not. See it: `REQUEST_READ_OTHERWISE`.
- 31 December (step 2's review, a note, from the reviewer's reading). Where every line of a CSV file's first 64 KiB leaves a quote open (a header such as
  `O'NEIL` with no other apostrophe), what is sent to the planner as its first line holds data lines too: the names are still read right. See it: `firstLine`.
- 31 December (step 2's review). A file that landed as one of several and now comes alone is still asked what it says against the
  whole table, so its fellows' rows count as changed and it is refused: right to stop, since landing it alone would end their rows, but the words say its
  rows changed. See it: `HistoryPlanner.changedSince`, the branch for a file that is all its delivery is.
- 31 December. Where a query runs when it is given no runtime is found, not said: it works where the product is deployed in one database alone. With test
  and production every ask must name the place, and the day a team's file lists a second database every ask that relied on the default is refused. An
  expert would have the asker say the environment once, or let a product mark one deployment as its default. See it: `asked-through-a-data-space`, "refused by name".
- 31 December. Where a product is comes from the public file, which carries its address: a team that moves database must hand out a new file. The depot, signed
  on 29 December and listed below, is the cure.
- 31 December. "Which products place a query" was written in step 3 and amended in steps 5 and 7, and has several clauses (`asked-through-a-data-space`,
  `data-product-shape`): to be said, and tested, as one rule.

## Built, and not on `main`

| What | Where it is |
|---|---|
| Rows in the order that was asked: a sort followed by a join, a distinct or a limit can lose it on large tables | Part 1 built, not reviewed: `handoff/rows-keep-their-order` in the bundle (`HANDOFF.md`, section 7), with its design page inside. Four answers of the owner, and larger recorded SQL sizes |
| DataCube by itself on Iceberg tables in a catalog. It also mends two gaps for everybody: a deploy needs no right to read, and a reader needs no DuckDB file | Built, not reviewed: `handoff/iceberg-page` in the bundle. Two questions for the owner: a table's key is kept in a property of the table; tables made before have none, and must be made again |
| A faster median within groups, on Postgres and SQLite | Commit 809f8b0299 on `claude/deephaven-deploy-forms`. It makes four recorded sizes larger, by up to 0.7%, which the owner has not been asked |

## Put to the owner with `DECISIONS.md`, and none of the 55

Points 3, 4 and 6 of `unsigned/2026-12-30-barriers-across-teams.md`: a view that says what its own feeds say, a barrier that may ask for every batch, and a
small class to share for a day and its marker. A yes to `DECISIONS.md` settles their design. It does not start them.

## Signed by the owner, and not built

| What | Where it is |
|---|---|
| Trees, whole objects and single values in views and products; a refresh that works out only what changed | Signed on 26 December: steps 2, 4 and 3 of `docs/designs/2026-12-26-any-query-as-a-view-or-a-product.md`. Today lite refuses the first three by name, and a refresh asks its whole query again |
| DuckDB reading the Iceberg tables that Snowflake wrote | Signed on 28 December: step 3 of `docs/designs/2026-12-27-iceberg-tables.md`. It was tried by hand, outside lite, and worked |
| The depot (where projects keep their released versions) giving another team the public file, not the whole project | Signed on 29 December: step 5 of `docs/designs/2026-12-29-teams-use-each-others-models.md`. Until then the file is handed over by hand or in git |

## Parked

Readers get one complete picture of several feeds, whole evenings only ("watermarks", step 5 of
`docs/designs/2026-12-24-materialized-views-and-availability.md`). Postgres reading the Iceberg tables through lite (the owner's idea, 27 December).
Databricks loading into its own catalog. A drawn picture of who depends on whom. A calendar in lite: on a holiday the desk's own job has to
say which file is the last. One Java code or one for each language, for running plans
(`background/one-java-or-one-per-language.md`). Moving lite to DuckDB 2.0.2, on 13 January (`background/reminder-duckdb-2.0.2.md`).

The owner's to send: a small patch to Apache Polaris (`work/polaris/`), without which a loading team needs the right to make tables.

## Known faults

On `main` or in the seven steps. None stops one of the 55.

- A function of a class's mapping that calls another function is refused ("store resolution left user call ... uninlined").
- A refresh of a view that sums a column fails where a group has no values, because the column is kept as never empty.
- On Postgres, a checked graph fetch over a class without constraints fails ("a list literal of Unknown[]").
- A function with a type parameter cannot be in a public file ("Unknown type: T").
- A data space with a mapping and a runtime that is no deployment gets a poor message ("does not bind").
- A function that declares fewer columns than its body gives, with a limit after it, is refused at deploy in lite's internal words.
- A feed that only adds rows gains a column, and the same file comes again: lite refuses it and offers an id of its own, with which the rows
  are there twice. Better words are proposed in `claude/handover-data-steps-2-4`, `handover/README.md`.
- The help of `deploy` says that on DuckDB lite reads a product from the tables behind it. Since step 3 it reads the product as it was last
  deployed, as on the other two (`DeployCommand.java`, line 55).
- Decimals reach pandas as objects. The README says Java 21, and the built server needs 22 or later.
- `//core:pricing_postgres_test` runs 258 of its 300 seconds, and has timed out.
- Lite's server refuses tables in a catalog until the design in #686 is signed.
- An Iceberg load that clashes leaves files in storage that nothing cleans up.
- On DuckDB, a class asked at a past date over a product that joins, ranks or looks at the row before can answer wrongly without a word: 38 of
  572 questions tried, on `main` and in the seven steps alike. Piece 9 of `GOAL.md` is the cure.
- Three comments in the code say that legend-pure has no ModelJoin. A note of 29 December says that the pinned release has one
  (`ModelJoinProcessor.java`). The `pure` edition's checks rest on it.
- More: `background/trial-2026-12-29.md`, `background/left-over-from-734.md`.
- 2 January (the entitlements design). Roles: an account that people are members of, a second table of the record. None of the 55
  steps needs one; after the five pull requests, on the owner's word.
- 2 January (the entitlements design). Asking the record in SQL through the server (who may read what) waits for the third pull
  request, where a query names a thing as the database does. Until then the file is read with DuckDB while the server is stopped.
- 2 January (the entitlements design). A check asks the record once for each thing a statement names (about 2 ms each). All of a
  statement's things could be asked in one question.
- 2 January, piece 4: `EXECUTE` on a product's function is tested on DuckDB itself, not yet through the server; the week's test (the fourth pull request) has a product with a function and covers it there.
- 2 January, piece 4: a `GRANT` on a runtime the model does not have is refused in a query's words ("runtime ... is not defined"), not in words of its own.
- 2 January (the second review of #818, a note). The charter's clause A3 lists what the run code does beside sending a plan's statements; opening the record with the server's file and telling a connection who asks are not on it. The signed amendment explains them. Amending the charter is the owner's word.
- 2 January (the second review of #818, a note). The check takes `some_schema.sum(x)` for DuckDB's own `sum` whatever its schema, as the warehouse's did. A deploy makes table functions, which go the other way, so no way to reach it from lite was found.
- 2 January, piece 4 (the second pull request). Step 9.3 sends `CREATE TABLE` in SQL as the loading account. Lite's server has no road for that statement: the loading account is refused a deploy, which is the one way it could make a table. The fourth pull request (the week through the server) decides what the step plays there.
- 2 January, piece 4 (the second pull request). A view reads what its maker could read on the day it was made: taking the maker's right away stops the next deploy, not the view. It is a downside on the page; Postgres would stop the view.
- 2 January, piece 4 (the second pull request). `DELETE` is a right with no statement form yet: only a load into the server's own file sends one (the fifth pull request).
- 2 January, piece 4 (mending the second pull request's review). DuckDB calls a function made in `main` under one of its own table functions' names (`range`, `query`) in place of its own: tried, and so. Lite's server no longer makes one. The warehouse's check takes a bare `range` for DuckDB's own too; there only the deploying role makes functions, so nobody was found who could use it.
- 2 January, piece 4 (the second pull request's review, not reached). Two loads or two deploys at once on the server's DuckDB were not tried. The week's test of the fourth pull request is where it would show.
