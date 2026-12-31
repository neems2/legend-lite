# What waits for the owner's yes, 31 December 2026

This list was put to the owner on 31 December at 01:35 UTC. It had no answer when the work was handed over. "You" and "your" below is
the owner.

Everything in it is built, tested and reviewed, but for points 3 to 6 of step 6, and none of it is on `main`. Each table is the whole
list of answers that change with that step: what was asked, what lite answered before, what it answers now. Step 6 changes no answer that a
test held before it, so its table has the points of its design instead. Whoever built it recommends yes to all of it; where something has a
downside, its row says so.

**The question:** do you approve what this file lists (the changed answers of each step, the four new points of step 6's design, the
amendment to the Deephaven design, and step 3's larger recorded numbers), so that the seven steps land on `main` in order?

**Answered: yes.** The owner, 31 December 2026, 18:19 UTC: "Yes, land the seven steps in order", asked "Is it yes to everything `DECISIONS.md`
lists, with these three written into `LATER.md` as lines for later?" after each row below was gone through with its downside. The three are in
`LATER.md`, "Found on the way". Their words before it, the same day: "I think I agree with all except I don't understand the data space without an
execution context", which was then explained (a context that names a product and no runtime; steps 3 and 7).

## Step 1 (#755): an empty file

The design is signed (`docs/designs/2026-12-29-getting-data-in.md`, on the branches of #755 and up: "Okay do it", asked with "including refusing empty
files"). Green and reviewed. **The list sent on 31 December said of steps 1 and 2 that there was nothing new to decide. That was not
whole:** these answers move with them, and the points below were added to the signed design while it was built.

| What was asked | Before | Now | What to do instead |
|---|---|---|---|
| A file with no rows, in a feed of changes or one that only adds | Landed, without a word | Refused: "the file 'x.csv' is empty: say that it may be (--may-be-empty X)" | Say so for one load, or for good with the model's tag `keepAtLeast = 'X 0%'` |
| The same in a feed that sends the whole table | Refused, in the words "the snapshot of X is empty" | Refused, in the words "the file 'x.csv' is empty" | |
| The tag `keepAtLeast` on a feed of changes | Refused, whatever it says | `0%` is taken; any other share is refused | |
| A file of 0 bytes, CSV or JSON (added to the design) | Refused for its header, even where the load said that it may be empty | A file with no rows, as above. A Parquet file of 0 bytes is a broken file | |

## Step 2 (#770): the rest of getting data in

The same signed design. Green, the cloud databases among them, and reviewed.

| What was asked | Before | Now | What to do instead |
|---|---|---|---|
| A CSV file whose columns are all there, in another order | Refused | Lands, each column by its name | |
| A CSV file with a column more | Refused | Lands; the answer says which column was not read | |
| A CSV or JSON file that lacks a column | Refused by its whole header (CSV), or landed as empty values (JSON) | Refused by the column's name | Say for that load that it may be missing. One that the model says every row has is refused always |
| A JSON file of changes in which no line has the delete mark (added to the design) | Landed | Lands; the answer says that no row was deleted, and why | |
| A row that is refused | Told by file and column | Told by file, line and column. The line is looked for in a second reading, after a refusal alone (added to the design: numbering every row doubles the time of a large load on DuckDB) | |
| On DuckDB, a CSV file with a line break inside a column's name, whose lines end in another kind of line break | DuckDB finds no rows in it and says nothing | Refused by name (added to the design) | Write the names of its columns on one line |
| On Postgres, a CSV file that begins with a byte-order mark, as Excel's "CSV UTF-8" does (found on 31 December, after the list was sent) | Refused: "column name mismatch in header" | Lands, as on DuckDB already | |
| What a refusal tells one to do | In the command line's words, whoever asked | In the words of whoever asked: the flag, Python's argument, or the request's field | |
| A load's answer | Seven columns | The same, and `not_read` or `no_deletes` where there is such a thing to say | |

One limit: a feed that only adds rows gains a column, and then the same file comes again. Lite refuses it, "its rows would be there twice: to
land it again, give it an id of its own", and with an id of its own the rows are there twice, as it says. BigQuery,
Databricks, and a CSV file that Snowflake reads from a bucket keep the old rule for a header.

## Step 3 (#774): another team's product, asked

| What was asked | Before | Now | What to do instead |
|---|---|---|---|
| A query given no `runtime`, by lite's API, Python or the page | Refused: `runtime` was required (the API's ruling 2) | Runs where it says itself, else where the products it reads are deployed | |
| The same where nothing says a place: no `->from(...)`, no data product | Refused, kind `request` | Refused, kind `compile`: "a query executes on its runtime's declared connection, and none was given" | Say it in the query or give a `runtime` |
| `->from(my::Space)` | Refused, as legend-engine refuses it (register: `asked-through-a-data-space`) | The space's default context | |
| Another team's deployed product, on one's own deployment on the same database | Refused, unless one's own deployment loads its data | Answered as that team deployed it | |
| `deploys: [ ]` | Refused | Taken: a team that only asks | |
| An access point that only hands on a function saying `Relation<Any>` | On DuckDB answered; elsewhere deployed, and then not read | Answered on all three | |
| A product read inside a class's own filter or column, one read for each row of the class | On DuckDB answered; elsewhere refused | Answered on all three | |
| **DuckDB**, a product changed and not deployed again | The new function's rows | The deployed one's rows; a new column or access point is refused by name | Deploy again |
| **DuckDB**, an access point sorted by a column it does not show | Answered in that order | Its deploy is refused, as on Postgres and Snowflake already | Show the column, or sort where it is asked |
| A product no deployment names | Worked out from the tables | Refused by name | Put it in the `deploys` of a deployment, and deploy |
| Of such a product, an access point no database can hold: a parameter of another kind than one value (or a list of String, Integer, StrictDate or an enumeration), a pivot that writes no values, two names that differ in case alone | Answered | Refused | Write the pivot's values, another name, `%latest` in the function in place of a `LatestDate` parameter; the other parameters have no equal |
| An access point or a materialized view of one's own over a product that one's own deployment does not name | Answered, where the data is loaded there | The deploy is refused by name | Name that product in one's own `deploys` too. The catch: one's deploy then also makes that team's view, as one's own copy of the model has it. Step 4 does it properly |
| **DuckDB**, a class with dates over a product | From the tables | The same: 961 questions asked of both, none different | |
| **DuckDB**, the same over a product that ANOTHER deployment deploys, where one's own deployment loads the data | Answered at any date | Answered at `%latest` with a processing date; any other date refused by name | Map the class to the dataset, or ask an access point that takes the date |
| Two teams' products that read each other through classes | Refused | Refused in other words, by the access points' names | |

Also with this step, **numbers the repository records grow**, and they grow only on your word:

- The recorded size of a plan, for each query that asks lite's own list of classes (`Class.all()->isEmpty()` and its
  like): 5,714 characters of plan JSON more for each such question, on every database (377,331 to 383,045 for the most
  common one), in 21 rows of the record. The platform's own model now holds the classes of a data space, so that list is
  longer. The tests report no SQL text grown.
- The parser's and the generators' counts for the new model text, and the reference lane's three counts.

Until they are updated, eight tests of this step stay red, and with them every step above it.

## Step 4 (#775): another team's product, built on

| What was asked | Before | Now | Why |
|---|---|---|---|
| A refresh of a view over another team's product | Refused: "... a refresh does not read another team's product yet" | It lands, and its record says which state it read | This step |
| A deploy of a product over another team's | Refused, unless one's own deployment named that product too, which made a second copy of it | Deployed over what that team deployed | This step |
| What any deploy answers | A row for each access point | Two more for each product: `refreshed` and `refreshed_from` | Each product says its state |
| An access point named `refreshed`, `refreshed_from` or `refreshes` | Deployed | Refused by name | The names are lite's |
| An access point named `x_refreshed` beside one named `x` | Deployed | Refused by name | The name is that of the state of `x` |
| What the `rights` command lists for whoever reads a product | The access points | Their `_refreshed` views too, and `refreshed`, `refreshed_from`; whoever deploys or refreshes over another team's product is sent to that team's list | A refresh reads both |
| A program's own DELETE with a condition, on Snowflake | Refused: "no spelling measured" | Written, in the standard words | A refresh over another team's product deletes so in a table of its session's own, and that ran on Snowflake (`StoreWritesTest`) |
| A command that Postgres takes back for a deadlock | Fails in Postgres's words | Runs again, a few times | A deploy and a refresh of two teams can each wait for the other |
| A refresh by a model that does not say that another team's product now stands on one's own | (such a view could not be kept) | Refused by name, with what to refresh by; not run again by itself | It would move what it reads each time it ran |
| What a grid page downloads | At most 457,700 bytes | At most 457,800 | The words of that refusal are in it: 457,733 measured. Raised on the owner's standing word on download limits |
| On Snowflake, a refresh whose view reads another team's product beside views of the team's own | The views were started side by side, and every view's record was written at the end: where the other team had come to stand on one of the team's own views, the view over its product kept the rows of before and its record said so; a refresh by an out-of-date model that should be refused was not | The view follows every view before it, and their records are written before it reads: the same rows and the same refusal as on DuckDB and Postgres | Found by the live run of the teams' tests on Snowflake, two of which had never run to their end there (their own set-up failed first). Proven in the plan's text on the three databases (`AnotherTeamsProductTest.aViewOverItFollowsTheTeamsOwnViewsAndTheirRecord`) and on the real account |
| What a deploy leaves behind where an access point is taken out of the model | It, and its `_as_of`, are "left over" | Its `_refreshed` too | It has one |
| The past of an access point that reads another team's directly | (it was not deployed) | None, and the deploy's answer says whose it is to ask for | Not done, below |

## Step 5 (#776): the public file

| What was asked | Before | Now | Why |
|---|---|---|---|
| A query on a `Runtime` (not a deployment) of a product that reads an ingest which that runtime does not bind | Refused | Read as the one deployment in the runtime's database deploys it; none there, or two, is refused by name | A data space's context may name a runtime |
| An access point written as no rows cast to its columns, `LH(\|[]->cast(@Relation<(...)>)->toOne())` | Worked out from that function, which raises | Read as deployed, by its name | The form of the public file |
| Stereotypes on an access point, `positions <<p.s>> ('...'): LH(...)` | Refused | Carried | The four facts are written so, and legend-studio's own access point has the field |
| The words for a wrong request to the API | Name its keys | Name `dependencies` among them | |

Two register rows are new. `published-access-point` is for the owner's word: how a product is spelled without its logic, for which Legend has no form. `other-teams-elements` records what you signed on 29 December: what a project may use of one it depends on, where Legend lets it use everything.

## Step 6 (#782): which day is it, and may I start

The page is `unsigned/2026-12-30-barriers-across-teams.md`, beside this file. Its points 1 and 2 rest on rules you signed (4 and 6 of
`2026-12-29-data-products-are-the-public-interface.md`) and are built. **Points 3 to 6 are new and are not built: each needs your yes before it is.** Only point 5 is
built next: it makes a step of the week pass. The others wait in `LATER.md`.

| What | Why | Downside |
|---|---|---|
| **1. A row for each access point read,** in `latest` | Rule 6, already signed | None found |
| **2. The state view says `batch_attributes`** | Rule 4: a dependent sees the day without seeing an ingest | Whoever may read the product may read what the desk writes there |
| **3. `batchAttributes`, a function on an ingest of views** (Legend's own field, refused today) | Today a view carries the document of the load that set it off. After a correction of Monday that is Monday, though the rows are Thursday's | One more line for the owner. Left out: what its feeds say where they all say the same, and nothing where they differ (built, under rule 4) |
| **4. A barrier may ask for every batch,** by a second parameter | With the newest file of each feed alone, a correction of Monday either holds Thursday up, or lets half of Thursday through | The rule is harder to write, so it is written once, in a shared project, and called |
| **5. `refresh --expects '{"businessDate": "2026-11-24"}'`** | At 06:00, where nothing has come at all, a refresh has nothing to do and ends well: silence | The hour, the calendar and the people stay in the scheduler |
| **6. A small class to share:** `Batch { businessDate, marker }`, marker one of `PARTIAL`, `END_OF_DAY`, `CORRECTION` | Two teams' days can be compared without agreeing on names first. A team's own class extends it | It is only names and types: a team that does not use it is not checked |

Not built, and not proposed now:

- **`Availability`,** Legend's element for a condition on a product with no view under it. Until then such a product says what the
  newest batches of its feeds say where they all say the same, and nothing where they differ.
- **A central database of who waits for whom.** Each team asks only the products it reads, and each product says what is behind it.
- **A load that starts another team's refresh.** Their scheduler does.

What to know of what is built:

- **A load speaks for itself and not for the other feeds.** A view that Tuesday's load set off, over another feed that is still Monday's, says nothing. The batch's own record keeps that load's document, as today.
- **A new day with the same rows is news** to whoever waits for that day: the product's digest has what it says in it. A batch that says the same and changes no row is not, as before.
- **A feed whose ingest names no class for what its batches say is not asked,** so it never silences the others.
- **What is given to a refresh by hand** counts for the rows only where no feed may say.
- Whoever may read `<access point>_refreshed` may read what the loads behind it said of themselves.
- **On Snowflake a view over another team's product now follows the team's own views and their record,** as on DuckDB and Postgres. A refresh lands its views side by side there, and such a view was started beside the others, with every view's record written at the end: where the other team had come to stand on one of the team's own views, the view over its product kept the rows of before, and a refresh by an out-of-date model that should be refused was not. Found by the live run of the teams' tests, two of which had never run to their end on Snowflake (their own set-up failed first). The fix is in the pull request of step 4, where the order is made, and comes here by the merge.

Three more things that the review asked to have put before you:

- Your rule 4 says a product shows "the business date where its feeds give one". What is built shows the whole document
  the loads wrote of themselves, and gives no name in it a meaning.
- A barrier that waits on a product which itself stands on the waiting team's own views is refused, in new words.
- In `latest`, the row of one's own feed shows what its batch was given; the row of another team's product shows what
  its rows say.

## Step 7 (#783, and its tests in #784): a data space that names a product and no runtime, and part of the proof

| What | Before | Now | Why |
|---|---|---|---|
| `datacube/test/desk-model.test.ts`: the trading desk's nine areas' own data spaces | each listed as closed, "it names no runtime" | each open, on the deployments of its product | the signed design: "DataCube must learn to open one: today it says 'it names no runtime'" |
| A query with `->withMapping(M)` or `->from(space)` and no runtime, `M` a deployed product's model | refused: no runtime | runs on that product's deployment | the same |
| `query-store`'s refusal of a context with no mapping | "…has no execution context 'k' with a mapping and a runtime" | "…with a mapping" | a runtime is no longer needed |
| Register rows `asked-through-a-data-space` and `data-product-shape` | | amended: which products place a query; DataCube; `p('…')` | the same design |
| A saved query whose context names a mapping, on a place whose rows are live (the desk in the tab, a Deephaven server) | planned by the place's runtime alone, which picked the mapping from its own list | planned through the mapping its context names (`->from(mapping, place)`), as on every other road | one rule for every road; the desk's ten tabs in a real browser answer as before |
| On Deephaven, a relation `let` kept as a table of its own and read under a `from(mapping, runtime)` (a grid's base) | planned by the request's runtime alone: the runtime's own list picked the mapping, and a deployment, which lists none, refused it | planned under the `from()` around its reads; read under more than one, it is one table where its statement is the same under each (a table's rows are read through no mapping), and otherwise refused by name ("the relation let base, kept on Deephaven, is read under more than one from(), and is not the same statement under each: a kept let's statement is one") | a query means on Deephaven what it means on every database, which splice the `let` under that `from()`. **It amends one sentence of the signed phase 5 design** ("never from what reads it"): the dated amendment is in `docs/designs/2026-12-18-deephaven-landing-phase-5.md` and waits for the owner's word |

Upstream has none of this to differ from: legend-engine's `from(T[m], DataSpace[1])` is not implemented, and Legend SQL has no source for a data product.

**One of these goes against a sentence you signed.** The Deephaven phase 5 page says a grid's base is planned "never from what
reads it". That sentence made a class's base fail on Deephaven with the same query that runs on DuckDB, because DataCube
puts the mapping on the reader. The base is now planned under the `from()` around its reads, and under nothing else of
the reader. The dated amendment is written in the page and says "not yet signed".

The proofs themselves (#784) change no answer: they are tests.

## The signed pages that these steps add to

A yes to a step is also a yes to these texts, which are written and stand in its branch. Only step 7's goes against what the page said.

| Step | Page | What it adds |
|---|---|---|
| 1 | `2026-12-29-getting-data-in` | The page itself, which you signed, comes to `main` with this step. Two older pages (`2026-12-22-lakehouse-end-to-end`, `2026-12-25-load-and-refresh-from-anywhere`) get one line each that points to it |
| 2 | The same | The three points marked "added to the design" in step 2's table |
| 3 | `2026-12-29-lite-reads-a-product-as-it-is-deployed` | "DuckDB stays as it is" no longer holds: DuckDB too reads what `deploy` made, as the page on the teams' models, signed later that day, says |
| 3 | `2026-12-29-teams-use-each-others-models` | One line of what was tried is corrected: a class with dates over a product that is itself written over one was refused on Postgres too |
| 4 | The same | A section "As built": how a product says when it was refreshed, and what is refused |
| 5 | The same | "Reading another team's table" is refused in a `#SQL{}#` text too |
| 6 | The same | The state of a product has one column more, `batch_attributes` |
| 7 | `2026-12-18-deephaven-landing-phase-5` | The sentence above |

**Register rows.** New: `asked-through-a-data-space` (step 3), `published-access-point` and `other-teams-elements` (step 5). Amended, to say
what the tables above say: `history-target`, `ingest-csv-layout`, `ingest-keep-at-least` and `snapshot-empty` (step 1); `S389`, `history-target`,
`ingest-csv-layout`, `ingest-json-files` and `ingest-parquet-files` (step 2); `access-points-as-views` (step 3); `data-product-shape` and
`asked-through-a-data-space` (steps 5 and 7); `ingest-barrier` and `ingest-batch-attributes` (step 6).

## What is still not proven

- **The story is played from Python alone.** The plan's step 7 was to play it through lite's server and from the browser
  too, and that is not done. What is tested there is less: through the server, the teams' tests on Postgres, each team a
  person; in the browser, one team's work on all three databases, and a data space over a product opened on DuckDB and
  Postgres.
- **Several teams through lite's server on Snowflake.** The server signs a person in there with a token of their own. One
  person's work is tested so, by a token that the test makes for your Snowflake user and takes away; for the teams it
  takes one more, for the user's second role. You were asked for that on 31 December, apart from this list.
- **DuckDB through lite's server for several people** is your idea of 26 December, and not built. Its page (#686) has to be
  brought in line with the four accounts you signed on the 28th before it is ready to sign (`HANDOFF.md`, section 7, piece 4).
- **On Snowflake every person of the story has rights of their own, and one name.** Each is a role inside the test database,
  held one at a time by one user. So who may do what is proven there. That two people read different rows of one product
  is proven on Postgres alone: it takes a second Snowflake user, which only an administrator can make.
- **The cloud databases' lane** has run on step 2's head, which holds step 1, and passed. It runs once on each later
  step's final commit.
