# Asking for a past date (2026-12-30)

**Signed off:** not yet.

Two designs were made apart, one by the lead and one by a designer who had not seen the other. Both came to the same rule.
This page is the two put together. It takes the place of the past-date half of #752 and of the section "Asking a product for its
past" in `2026-12-29-data-products-are-the-public-interface.md`.

## What was wrong

A question has two dates: the day it is about (25 November), and when it was known (as of the evening of 1 December). The second
was never the trouble: every dataset is read as it was known then. The first was. Lite read the query somebody had written and
worked out where the day belonged in it: before the join, after the rank, on one dataset or on both. The query does not say, so it
was a guess, and each review found a query where the guess was wrong.

## The rule

1. **The author says where the day goes.** Inside a function or a data product, `asOf(%latest)` means "the day that is asked for".
2. **Asking for 25 November is the same query with 25 November written there.** Nothing else in it moves. Anybody can write that by
   hand, and lite must give the same rows.
3. **Where it can only mean one thing, nothing needs to be written:** one dataset, each step looking at one row at a time (choose
   columns, filter, rename, add a column). The day before those steps or after them gives the same rows. Queries put under one
   another are each looked at alone.
4. **Anything else is refused when the model is compiled,** by name. The words give both ways and what each means: the day on each
   dataset, or on the rows at the end. So is a query that gives one dataset the day and reads every period of another without ever
   using that one's dates. These checks only refuse. None of them ever changes which rows come back.
5. **When it was known** goes to every dataset the query reads, always.

It cannot be silently wrong about the day, for any query: lite fills in a value and decides nothing. `legend-engine` does the same
(it hands the date to the tables a function reads, and filters no result), and so do SQL's own `FOR ... AS OF`, SQL Server and
Datomic.

## What a person writes

| Wanted | Written |
|---|---|
| Positions on a day | `#I{desk::Positions.POSITION}#->latest()->select(~[ID, QTY])`, as today |
| Positions and prices, both of that day | `asOf(%latest)` on each of the two |
| Totals or ranks within the day | the total or rank after `asOf(%latest)` |
| The value before this one | every period, `lag`, and then `->asOf(%latest)`: new, `asOf` may stand after any rows that show `LAKE_FROM` and `LAKE_THRU` |
| A trade beside the price of its own date | a join on the price's days. There is no day to ask, so a class with a date over it is refused |

## A data product

A product is a query as well, so the same rule holds. The functions of #752 stay:

| | Gives |
|---|---|
| `positions` | the latest |
| `positions_as_of(known_at)` | as it was known then |
| `positions_as_of(known_at, true_on)` | and for that day. It is there where the product has a place for the day |

Month end as it was reported at the time, by somebody who may read the product and nothing behind it, is the third.

A class or a query over a product is looked at with the product's own query in its place, so a product of one dataset read row by
row needs nothing written either, and has the third function.

## What was tried

**All the made-up queries of #752,** 1,185 of them and 299 products, each on three days, as plain queries with the day written in.
The rows expected were held against a small program of its own that shares no code with lite: 8,029 answers, all the same.

| On DuckDB, with the fix of a filter after a window | Right |
|---|---|
| One dataset, row by row: the day at the dataset | 46 of 46 |
| Joins, totals, ranks: `asOf` on each dataset | 358 of 358 |
| Queries that work with a dataset's dates: the day where the author means it | 455 of 455 |

The other 326 have no row to hold them to: 171 were made to be refused, and 155 are random mixes. One in ten was run on Postgres
too, with the same rows. A product's second function gave the rows of the filled-in query in 297 of 299, and the other two are ties
in a sort.

**What that taught.** The place matters: with the day at the end of the query, only 288 of the 455 are right. In 108 queries one
dataset has `asOf(%latest)` and another is read whole, and the rows were not those a person would expect. That is why rule 4 has its
second sentence, which catches 65 of them. In the other 43 the second dataset's dates are used in some step, and the query is taken
at its word.

**By hand,** on DuckDB and Postgres: month end with both dates and a correction that came later; the queries that broke #752 in its
third to sixth reviews; the lists in a JSON column that came back empty on a past day, right once the day is in the query.

**Today's `main`,** over one dataset read row by row, is right wherever it answers a `latest()`, and wrong in 15 queries that
already say `asOf(%latest)`: the simplest of all, a class over `asOf(%latest)` alone, loses a row on a past day.

Not tried: Snowflake, links between two classes with dates, DataCube. The compile refusal is not built.

## What people lose

- A class with a date over a join or a total that reads `latest()` is refused until its author writes `asOf(%latest)`. Of the made-up
  queries, 1,017 would have to be written anew. `main` answers 320 of those right today, 326 wrong, and refuses 196; for 175 nobody
  worked the answer out. They were made to be hard, so this is not the share of real models.
- "Every version" and "the days between two" are answered for rule 3's queries only.
- `%latest` cannot also mean "the newest, whatever day is asked".
- An author who gives one dataset the day, and uses the other's dates in some step but not to pick the day, gets what the query
  says. It gives the same rows with no class.
- A day that each row gives (`$trade.position($trade.day)`) works over one dataset read row by row, and is refused otherwise.

## Building it

1. The fix of a filter after a window lands first.
2. The day and the time are filled in at one place, before anything else reads the rows: a class's own rows, its links, its lists,
   and a product's second function all come from there. Today a class's rows are made before its date is known, and the date is added
   later in about twenty places; any of them can forget it, as the JSON lists did. So a class with a date will have no rows to hand
   out until the date is given. The code that worked out where the day belongs is deleted.
3. `asOf` after any rows that show the two columns; the refusal at compile.
4. A list of a JSON column whose rows went through a limit, a rank or a lookup is refused, until it no longer reads the source
   again.
5. The test: for every made-up query and every day, the class gives the rows of the query with the day written in. Then a review,
   and Snowflake.

## Decided here, with the reasons

- **Refuse, and not fill in a day at the end by itself.** Filling it in at the end is what `main` does, and over a join of two
  datasets it gives a holding beside every price it ever had.
- **Rule 3 is a short closed list.** A step that is not on it is refused, never thought about.
