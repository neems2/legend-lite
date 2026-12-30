# A data product is the only thing one team uses of another's

**Signed off:** the user, 2026-12-29, on the design and the answers that move: "Okay merge 750 but why didn't we fix past date and
business dates while we have been waiting?"

And again later that day, once told that a class with dates over a product that keeps older rows was refused too: "Okay merge
750".

**Waiting for the user's word:** what was added to rule 3 when it was built, later on 2026-12-29, which is the section "Asking a
product for its past", with the answers that move.

The user, 2026-12-29: "Teams should not be able to see/use other people's ingest specs, only data products that's an
invariant - data product is the public API. Its a graph/DAG so data products need to know when their inputs are refreshed so
others that depend on it can also be - that's part of availability/barriers I think right?" And the same day: "Didn't we
already at we wanted a current view and an asof function?" (2026-12-28: "should we create two versions bysince they are free?
One that ALWAYS filters everything for 9999999 and one that is fully reproducable on all?")

Its first step has a page of its own, `2026-12-29-lite-reads-a-product-as-it-is-deployed.md`. This one adds to steps 3 and 4 of
`2026-12-24-materialized-views-and-availability.md`.

## The rules

1. **The wall is the deployment.** Its ingests, its materialized views and their record of batches are its own. Anything outside
   it uses its data products and nothing else. Another deployment's ingest or view is a compile error by name, in a query, a
   view, a data product or a barrier; so is listing it in one's own deployment on the same database.
2. **Rights on the product are enough.** On Postgres and Snowflake a product is read as it is deployed: its view or its
   function. A team with nothing else can query it, and build a materialized view or a product on it.
3. **A deploy makes two of each access point, from its one query:** as it is now (`sectors`, a view), and as it stood at a time
   (`sectors_as_of(time)`, a function; `held_as_of(symbol, time)` for one with parameters). The time becomes each ingest's last
   batch recorded by then, as for a class asked with a processing date (`2026-12-26-bitemporal-milestoning.md`, choice 5): so
   the caller gives one time, and names no ingest. Lite reads the second where a class with dates, or a query, asks a product
   for a past time. The two are given to people separately, since the second also shows what was corrected since. *Built
   2026-12-29:* it takes a business date as well, where the access point gives the rows of one day (the next section).
4. **Each access point says when it was refreshed:** a number that only goes up, the time, and the business date where its
   feeds give one. It is worked out from the record of batches lite keeps already, in a view of the product's own schema which
   whoever may read the product may read. It names no ingest. Nothing new is written by a load.
5. **It counts once the views under it have caught up:** those that follow a load by themselves (`autoTrigger=true`). One that
   is refreshed by hand holds nothing up.
6. **A dependent treats an access point as an ingest.** A refresh is behind when one it reads has a higher number; its record
   says the number it read; `latest` in a barrier has a row for each. So its own products move in turn, and the graph goes on.

## Asking a product for its past

*Added 2026-12-29, as built, on Postgres, Snowflake and DuckDB.* For an access point `sectors`, a deploy makes `sectors_as_of`
beside it. It takes the access point's own parameters, and then:

- **`known_at`,** the time the rows were known at, in UTC: always.
- **`true_on`,** the day they were true on: only where the access point asks for the latest day itself, `asOf(%latest)`. One
  that shows the columns `LAKE_FROM` and `LAKE_THRU` needs none, since any query can filter on those.

`%latest` stands for "now" in either place. **Asked far ahead, it gives what the access point gives now.** There is one
exception: an access point that itself shows every version of its rows shows the closed ones too, and its past, far ahead or
at any other time, shows only those that stood then.

What a person writes, with nothing new in the language (`desk::Book.sectors` asks `asOf(%latest)` in the last three lines):

```
#P{desk::Book.trades}#                                          as it is now
#P{desk::Book.trades_as_of(%2026-12-01T18:00:00)}#              as it was known on 1 December at 18:00 UTC
#P{desk::Book.sectors_as_of(%latest, %2026-11-30)}#             what held on 30 November, as known now
#P{desk::Book.sectors_as_of(%2026-12-01T18:00:00, %2026-11-30)}#    ... as it was known on 1 December
#P{desk::Book.sectors_as_of(%2026-12-01T18:00:00, %latest)}#    the latest day's, as it was known on 1 December
```

DataCube lists `sectors_as_of` under `sectors`, and asks for the two dates; one left empty is the latest. A deploy's answer
names the past of each access point on its own line, or says why it has none.

**The past grows as its access point does** (`2026-12-28-who-makes-and-who-loads.md`, rule 3). A deploy that gives `sectors` a
new column gives it to `sectors_as_of` too. Each keeps the places of its columns and whom it was given to, a query written before
reads on, and rows from before the column was there have nothing in it. On Postgres the past's rows have a type of their own, of
the name `sectors_as_of`. A change that would break a reader of either is refused once for the two, and names the one statement
that takes both away. Where only the past would change, as when `sectors` comes to ask for the latest day and its past so for
one more date, only the past has to go.

**A class with dates over a product** asks the same way, and lite picks what to read:

| The class asks for | Over an access point that | Reads | Needs a right on |
|---|---|---|---|
| a processing date | is any | its past, at that time | its past |
| a processing date of `%latest` | gives what is known now | the access point | the product |
| the same | shows other versions too, as a join where one side lacks `latest()` | its past, as of now | its past |
| a business date, the latest one, or the days between two | shows `LAKE_FROM` and `LAKE_THRU` | the access point, its rows of those days | the product |
| a business date | asks `asOf(%latest)` | its past, on that day, as known now | its past |
| a business date of `%latest` | asks `asOf(%latest)` | the access point | the product |
| both | is one of the last two kinds | its past at that time, and the day as above | its past |
| every version | says which day its rows are of; on DuckDB, is any | the access point, every row it shows | the product |

**A class over several of them,** joined, chosen from, grouped or ranked: each dataset and each product that keeps business
dates is asked for the class's day where it is read, whichever side of a join it is on and whatever columns are kept above it.
So a join gives one row where each side has one that day, a rank is a rank within the day, and a row whose other side has
nothing that day is kept by a left join. The rule has six parts:

1. **The day is asked at each place where a dataset is read,** each place by itself. A relation that a function uses twice is
   two places.
2. **A step that puts rows beside one another and works with a dataset's days is given every period of it.** Such a step is a
   window, a group or a sort with a limit: the number held before this one needs more than one day's rows. Whether it works
   with the days is seen by what it reads: `LAKE_FROM`, `LAKE_THRU`, the column the ingest takes its day from (`AS_OF`), or a
   column worked out from those. The day is asked of the rows that the last such step leaves, so each has to keep `LAKE_FROM`
   and `LAKE_THRU`. Every other dataset beneath it has been asked where it is read. A comparison in a join or a filter puts no
   rows beside one another, so it never needs a dataset whole.
3. **A dataset that is compared by its days and does not show them is left as it is only where the query itself picks its
   rows.** It does so where a condition with another dataset's columns bounds both ends of a period, or compares one of them by
   `==` or `in`. The price on a trade's date, the price when a holding began, the prices during a holding and the row before
   this one are all picked so. What the other column is, a day or a plain date, makes no difference; nor does the place, a join,
   a filter after it, a lookup or an `exists`. A condition on the days that two datasets have in common is one on the days of
   each. A condition under an "or" or a "not" picks nothing, and in a left join it picks rows of the right side alone. A dataset
   that does show its days is asked where it is read. So is one whose days a later step leaves out, if each time it was compared
   its rows still called them `LAKE_FROM` and `LAKE_THRU`, or picked the other's rows.
4. **What the rows show as `LAKE_FROM` and `LAKE_THRU` holds on the day that was asked.** Lite looks for this in the plan that
   it has made, apart from how it made it, and asks it of the result where it is not there.
5. **What the function says itself, it means.** `asOf(%2026-11-10)` stays that day beside others that are asked for the class's.
   `asOf(%latest)` gives way to the class's day. A filter of the days written by hand, as
   `filter(r|$r.LAKE_THRU == %9999-12-31T23:59:59)`, is a filter like any other, and the class's day is asked as well.
6. **What cannot be decided is refused, by name.**

Between two days, each side of a join is asked by itself, so two rows may stand together that never held together: between 5 and
22 November AAA 100, held until the 15th, stands beside the price of 12, which begins on the 20th.

**A product is one place, whatever is behind it.** What it shows as `LAKE_FROM` and `LAKE_THRU` is its rows' days. A column that
it works out from any other day, as the day a price began, is a day to parts 2 to 6 only in that a step that reads it works with
the product's days. A class gives the same rows over a dataset, over a product that shows it, and over a dataset that holds what
the product shows. It gives them, or is refused, alike however lite reads the product: as it is deployed, or from the tables
behind it, as in the text of another product or view of the same deployment, on a runtime that is no deployment and on a
deployment with a live target.

So the product's owner says which day a row is of, and a step after it that leaves the days out changes nothing. Trades with the
price of their date, shown with the `LAKE_FROM` and `LAKE_THRU` of that price, are there for as long as the price held: a class
that asks for 25 November has no trade of 12 November whose price ended on the 20th. An owner who wants every trade whatever
day is asked gives those two other names, or leaves them out.

**A day alone is easy to get wrong,** so a query refuses it: `known_at` at 2 December could be read as the end of that day, and
lite would have to take its first moment, before anything that came in on it. The refusal says how to write each. Two places
take a day alone, and both mean its first moment: a class with a processing date, since that is what a date with no time means
in Pure, and a program that calls the function by SQL on Postgres or DuckDB. Snowflake refuses a day there by itself. The
function's comment in the database says it.

**What stays refused, each by name and with what to do:**

- the past of an access point that asks for today's date or the time, asks who is reading, or draws a value afresh. None of
  those is of a time before now;
- the past of one for whose second function there is no room: the product has an access point of that name already, or the
  database keeps no name that long (63 bytes on Postgres), or it has a parameter called `known_at` or `true_on`. The deploy says
  so, and so does the refusal, since deploying again would not help;
- on Postgres, any past where everybody may call each new function of the account that deploys, as everybody may in a database
  that nobody has set up otherwise, until an administrator has run the one statement that a deploy with functions needs there
  anyway. The access points that are views are deployed as ever, and the deploy's answer says the statement on the line of each.
  **A class asked for a past day of a product that asks `asOf(%latest)` needs that past too,** and is refused there as well; for
  the latest day it is answered. Either is told that the past is not there, to deploy first and to read what the deploy's answer
  says of it, which is the reason;
- a business date over an access point that neither shows the two columns nor asks `asOf(%latest)`. Its owner can do either;
- one over an access point that shows the two columns, and works its other columns out from rows of other days too: a rank or a
  total over every period, or a join to another dataset's periods by the symbol alone. Its owner can read those with
  `asOf(%latest)`, or leave that step to whoever reads the product: in a class's own function over the tables, or over two
  products, it is answered, since there each can be asked;
- one over an access point that shows as `LAKE_FROM` or `LAKE_THRU` a date that no dataset keeps there: a trade's own date, a date
  written in its query, or the days of an `asOf(%2026-11-10)` that its query writes. It is refused whether a later step keeps the
  two or leaves them out. Its owner gives such a date another name;
- one over rows that are taken by their place in an order that a data product has, where its rows are of several periods: a limit,
  a drop, a slice or the first of them, or a window with no order of its own. Nothing says whether the first of the day is wanted
  or the first of all. A sort in the class's own function, before that step, says it, and is answered. So is the first of a product
  that asks `asOf(%latest)`: its order is of the day that is asked;
- one over a query of other classes that looks something up in a data product for each of their objects: the day is not asked
  there yet. A join to the product is answered;
- one over a step that works with the days and does not keep both `LAKE_FROM` and `LAKE_THRU`, as the first day of each symbol,
  or how many periods it had, or whose rows may lack them after a right or a full join: no day is left to ask;
- one over a step that works with the days after a step that is of one day: the row before by `LAKE_FROM`, after a rank, a total
  or a limit. The other way round it is answered;
- one over a dataset that is compared by one end of its periods alone and does not show them: the holdings that had ended by
  the time this one began. Lite cannot tell whether the row of the day is wanted, or all of them: compare the other end too,
  or keep `LAKE_FROM` and `LAKE_THRU`. An earlier comparison that did have both does not help. This holds for the newest row
  before a date as well, written as a sort with a limit: an as-of join says it, or both ends;
- one over a join by the days that does not say whose day is asked: a full join by them, one where neither side shows
  `LAKE_FROM` and `LAKE_THRU`, or a left join whose left side is compared by them and has given them other names;
- the days between two business dates, or a date that each row gives, over anything that asks `asOf(%latest)`: it gives one day.
  The second also over a join of two that both have days, a rank, or rows that do not show their days;
- a business date over a left join, by the days, where the rows show the `LAKE_FROM` and `LAKE_THRU` of the right side, as each
  trade beside what was held that day with its days: a row may come back with no day to ask. Without those two it is answered;
- versions known between two times, a processing date that each row gives, and an object's own `milestoning`;
- a class with a processing date over a function that asks an access point for its past already;
- any past where a query runs on a live target, which keeps the present alone.

## The answers that move

Of what a query answers, they are all of a class with a business date, over the tables of an ingest as well as over a product.
In the example AAA is held 100 from 1 November, 120 from 15 November and 150 from 1 December; BBB 11 and CCC 7 all along. AAA
costs 10 from 1 November and 12 from 20 November, BBB 5 all along, and CCC has no price. "Before" is what `main` answers over
the tables, the same on DuckDB and on Postgres; over a product it answers the same on DuckDB, and refuses on Postgres and
Snowflake. "Now" is the same on each, over the tables and over a product, but for the kinds that points 4 to 6 name.

**1. A past day, over what asks `asOf(%latest)`.** The day was looked for among the latest rows alone, so every row whose number
had changed since was left out, without a word.

**2. Between two days, over what asks `asOf(%latest)`.** It was answered in the same way, so wrongly, and *is refused now.* The
right rows are AAA 100, AAA 120, BBB 11 and CCC 7.

**3. Any day, the latest too, over a join, a union, a rank or a group.** The day was asked of one side alone, whichever stood on
the left, or of neither once a `select` had dropped the days.

| The class is over | Asked for | Before | Now |
|---|---|---|---|
| what asks `asOf(%latest)` | 25 November | BBB 11, CCC 7 | AAA 120, BBB 11, CCC 7 |
| the same | 5 to 20 November | BBB 11, CCC 7 | refused |
| that, joined to the holdings' periods | 25 November | AAA 150 beside 120 | AAA 120 beside 120 |
| the same, only the numbers kept | 25 November | no AAA | AAA 120 beside 120 |
| the same | the latest | AAA 150 beside 100, 120 and 150 | AAA 150 beside 150 |
| holdings' periods, joined to the prices' by symbol | 25 November | AAA 120 at 10 and at 12 | AAA 120 at 12 |
| the same, and by a date that each price gives, once the holding had begun | 25 November | AAA 120 at 10 and at 12 | AAA 120 at 12 |
| holdings' periods joined to the prices' by symbol, a total for each | 25 November | AAA 240, of two rows | AAA 120, of one |
| what asks `asOf(%latest)`, left joined to the prices' periods | the latest | AAA, BBB: no CCC | AAA 150 at 12, BBB 11 at 5, CCC 7 at none |
| a union of the periods and what asks `asOf(%latest)` | 25 November | AAA 120 once, BBB 11 twice | each twice |
| periods, each beside the total of its symbol | 25 November | AAA 120 beside 370 | AAA 120 beside 120 |
| periods, with the rank of each by its number | 25 November | AAA is 2nd, BBB 4th | AAA is 1st, BBB 2nd |
| periods, the largest alone | 25 November | none | AAA 120 |
| the periods joined to the prices', asked for a day that each trade gives | 12 November | AAA 100 at 10 and at 12 | refused |
| what asks `asOf(%latest)`, joined to the holdings' periods, asked in the same way | 12 November | AAA 150 beside 100 | refused |
| periods, with the row before by `LAKE_FROM`, after their rank | 25 November | AAA 120, before it 100 | refused |
| periods, how many each symbol has | 25 November | AAA 1, since the day was asked first | refused |
| periods, joined to those that had ended when each began | the latest | AAA 150 beside 100 and 120 | refused |
| periods, right joined to themselves where one ends as the other begins | 25 November | AAA 120, before it 100 | refused |
| periods, full joined to themselves in the same way | 25 November | AAA 120, before it 100 | refused |
| the days that a holding and a price have in common, joined to each trade by its date | 25 November | no trade whose holding or price had ended by then | each trade at the price of its date |
| periods beside the price when they began, `LAKE_THRU` left out, joined to the trades since `LAKE_FROM` | 25 November | AAA 120 beside each trade since the 15th | refused |

The five before the last two stand for four kinds, of which some answers were right and are lost:

- **how many periods each symbol has,** and whatever else works with the days and does not keep the two columns: no day is left
  to ask;
- **the row before by `LAKE_FROM`, after a rank, a total or a limit:** those are of one day by then, and have no row before;
- **a comparison with one end of the periods alone:** it does not say whether the row of the day is wanted or all of them;
- **a right or a full join by the days:** it keeps rows of the side that is not asked, and nothing says of which day.

**4. Over a product that does not say which day its rows are of,** a day is refused on DuckDB now, as it is on Postgres and
Snowflake. `main` read the tables behind the product there. Three kinds:

- one that works its rows out from several days: the periods with the rank or the largest of each, or joined to the prices' by
  symbol, as one access point. `main` was wrong for most;
- one that leaves `LAKE_FROM` and `LAKE_THRU` out, as the periods with the number alone, or that reads one day which its own
  query writes, whether it shows the two or not. `main` was right for the first, and for the second where it stands beside a
  dataset that is asked. Both are lost: the refusal says what the product's owner can do;
- one that shows as `LAKE_FROM` or `LAKE_THRU` a date that no dataset keeps there, as a trade's own. `main` refused it by itself,
  and beside a dataset that is asked it gave every trade, those after the day too.

**5. Rows taken by their place in a data product's own order,** where they are of several periods, are refused. `main` on DuckDB
took them first and asked the day of them after: of the periods with the newest first, the first alone is AAA 150, which is
right for the latest day and nothing on 25 November. The same periods from the tables, sorted and cut in the class's own
function, are answered as before.

**6. A lookup in a data product for each object of another class,** in a class's own function, is refused. `main` on DuckDB looked
among the rows of every day.

Answered now, and refused before: a dataset that keeps no business dates, joined to one that does (each trade beside the price
of its own date is the same whatever day is asked, since the trades have none); rows whose columns are renamed after a join; and
a rank, a limit, or the number held before this one, where the days are not among the columns kept after it.

**What does not move:** a class over the periods of one dataset, whatever is filtered from it, by its days too, or worked out of
one row; there the row before, a running total or the first rows by `LAKE_FROM` or `AS_OF`; the price as of the day a holding
began, the prices during it and the row before it, each in an inner or a left join, in a filter after an inner one, or looked up;
two datasets joined by the same `AS_OF`; the days that two have in common, worked out by the function, with `toOne()` or without;
the row before by the day that a price began, over a product that shows it; a function that asks for a day it writes itself,
alone. Nor does any class with a processing date over the tables, or a plain query of a product.

**What a deploy says and refuses moves too:**

- its answer has a fourth column, `past`, for every deployment, one that lands tables alone too; and it names the past that an
  earlier deploy left, as it names the access point;
- it is refused where somebody else has something of the name `sectors_as_of`, and where `sectors` comes to ask for the latest
  day, so that its past takes one more date. Both were deployed before, there being no past;
- a query of what is not there as the model has it is told to deploy first, "and read what its answer says of it". On Snowflake a
  function called with other types than it was made with is told so as well, where Snowflake's own words came back before;
- DataCube lists the past of each access point as one more thing to open.

## Left for later, on purpose

- **A condition of the owner's on a product.** The barrier on the view under it does that today. Where a product has no view
  under it, upstream has an element for this, `Availability`: that is what to build then, no field of our own.
- **The product's public description,** so that a dependent compiles without the owner's model. Until then it can see the
  ingests, though it can use none.
  *Amended 2026-12-29:* no longer left for later: it is the public file of a data space
  (`2026-12-29-teams-use-each-others-models.md`).

## Downsides

- What a step does with the days is seen by the columns it reads. One that ranks or totals every period on purpose, without
  reading their days, is asked within the class's day now. A running total in the order of `LAKE_FROM` reads them, and stays
  over all.
- Some functions that a person could make sense of are refused, since the rule asks for the days in one order alone. Each refusal
  says how to write it.
- A load does not start another team's refresh: lite runs nothing in the background. Their scheduler does, and it does nothing
  where no number is higher.
- Two access points can be at different moments. Who joins them reads both at one time, or says so in a barrier.
- Twice as many views and functions to give rights on.
- One that asks for today's date, who is reading, or a live table has no second form: a deploy says which. So has one whose
  name or parameters leave no room for it (above).
- The past is a function, so on Postgres it is slower than the view where the query filters its answer. A deploy makes two for
  each access point, and a query that reads one works out what its past would be too; neither was measured.
- DataCube's list says which access points have a past by reading their queries, and writes none of them for the database: a
  tenth of a second for sixty of them, in the browser's build. (Writing them all, as the list first did, took six tenths.) So
  one that only the database's text is refused for would be listed, and refused by name when it is opened. None was found, of
  some 200 tried, whose access point is not refused as well.
- A time that has only just passed can still change, since a load is seen a moment after the time it records. And the second
  form fixes the data, not the logic: a changed query answers for old times too.
- A query of another deployment's ingest works today, and will not.
- On Postgres and Snowflake lite reads a product as its last deploy made it, so:
  - it must be deployed first, and an edit is seen after the next deploy;
  - one deployed before its past could be asked for has to be deployed again first;
  - one that cannot be saved as a view or a function, that sorts by a column it does not show, or that sorts
    before its rows are made distinct or grouped, cannot be deployed or read;
  - on Postgres one with a parameter is slower where the query filters its answer;
  - an error raised inside it keeps its words and loses its kind, and a Decimal from a function that takes one can have more
    digits. The step's own page has these in full.
- DuckDB on an Iceberg catalog cannot share a product yet: its views are in the deployer's own file.

## Order and proof

(1) A person with the product alone reads it by Python, the server and DataCube. (2) The two of each access point. (3) The
wall, and views and products over another team's product. (4) When it was refreshed. Each on Postgres with every pull
request, by teams with accounts of their own: the second builds on the first's product with nothing else, a third reads
that, and every number is worked out apart from lite. On Snowflake rights are tried by hand, with a second role of the test's
own sign-in that has nothing but what it is granted: no test does it with the pull request.

## Tried, 2026-12-29

First, on Postgres 16, an access point written by hand with a time as its parameter: as of after the first day's loads, after
the second day's, before any, and far ahead, each as worked out apart from lite.

Then what lite makes by itself. "Tests" are the ones that run with every pull request, on DuckDB and Postgres; the same ones run
on Snowflake when a pull request asks for its cloud databases. Every number was worked out apart from lite.

| What | DuckDB | Postgres | Snowflake |
|---|---|---|---|
| A product at eight times (before the first load, a day with no load, at the last load, far ahead) and five days, by lite and by plain SQL; corrected, moved and deleted rows | tests | tests | tests, at three of the times and days; once at all of them |
| Classes with one date or both over nine products; one with a parameter; one over two datasets of different kinds; one over a materialized view; links between classes (`exists`, `size`) at a past date | tests | tests | tests, at three of the times and days |
| Classes over 30 joins, unions, ranks, groups and filters of products, and over the same of the tables: each way round, inner and left, their days kept and dropped, at a past day, at the latest, between two days, and as known on 1 December | tests | tests | tests. A price looked up in an `extend` by an order of days is refused there by Snowflake itself: lite writes no join for such a lookup yet, with a date or without |
| 1,030 shapes of the tables, and of products of them, made up from a few parts: periods, the latest day, a plain date, a dataset with no days, one relation used twice; four kinds of join, by the days, by one end of them and by the date; a union; nine steps that put rows beside one another, by their days or not, and ten that take each row by itself, a lookup, `exists` and `in` among them, one or two after each other; on a past day, the latest and one before the first load. Each is compared with the same shape over plain rows of that day | tests | tests: the same ones | not run |
| 155 queries that compare days up to three times, one after another: 5 by hand and 150 joined at random, with lookups and windows between, days left out between, and the days that two have in common worked out and compared again | tests | tests: the same ones | not run |
| Of all of these: each row that shows `LAKE_FROM` and `LAKE_THRU` holds on the day; an inner join gives the left join's rows that have the other side; its sides turned, its condition in a filter after it and a lookup as a left join give the same; other names for the days, days left out later, and a condition on common days written as one on each, give the same or are refused | tests: 852 right, 333 refused | tests: the same ones. The shape itself as one product is refused in 169 more, by its name | not run |
| 299 products, 225 of them made up at random: two datasets joined by their days, by a trade's date or by symbol, which show the days of the one, of the other, those in common, none, or a plain date as their day; some in an order of their own, of which rows are taken by their place; with up to three steps after them in the class's function. A class over the product gives the same in a query, in the text of another product, and over a dataset into which the product's rows were loaded | tests: 127 right, 172 refused | tests: the same ones | not run |
| 10,014 of the first two kinds, each step and each pair of steps after every join and union, and 1,000 at random; and 2,078 products | by hand: 5,243 right, 4,771 refused; of the products 844 and 1,234 | by hand: the same ones | not run |
| 2,500 more of the queries and 1,500 more of the products, at random | by hand: none wrong | by hand: the same ones | not run |
| Each refusal above, by its words | tests | tests | tests |
| Products that show a dataset, a view or a join whole, and the past of each, as columns are added at the end, added in the middle and moved: read after each by the model before it and the one after, and by `SELECT *`; and as known before a column was there | tests | tests | tests |
| 215 questions more, of classes with a processing date, a business date and both, over 15 ways to write an access point, and of the access points themselves: before this and after | those above move | those above move; 55 that were refused are answered | not run |
| 453 questions of classes with a business date over the same shapes, by Python on its own native library, before products could grow and after | the same answers | the same answers; without the administrator's statement 19 are refused, each of which needs a product's past | not run |
| A change that would break a reader, refused once for a product and its past; both taken away by what the refusal says, and deployed anew | tests | tests | tests |
| A reader given a right on the past keeps it as it grows; no past where everybody may call each new function, and one at the next deploy after an administrator has run the statement | no accounts there | tests | not so there |
| The product alone, the product and its past, the tables alone: each reads what it was given and no more | no accounts there | tests, three accounts | by hand, with a second role |
| Month end, as a finance team would do it with the product and its past alone (the report as it was known on the day, what changed since, one day against the day before, the report asked again later) | not played | by hand, in Python | by hand, in Python |
| The answers that move, before and after | by hand | by hand | by hand, the first alone |

DuckDB's tests also run with their tables in Iceberg.

On Postgres the month end was played with the Python package's own native library, on Snowflake with the same compiler run as
Java.

**Not tried:** a person in DataCube's page (what it offers and the queries it writes were checked, the page was not opened);
Python's `sql()` or a notebook on the past; BigQuery and Databricks, where access points are not deployed at all; a product of
many rows, so no time is given for reading the past; two deploys at once. With its tables in Iceberg, Snowflake was run before
the business dates of joins were changed, and not since.
