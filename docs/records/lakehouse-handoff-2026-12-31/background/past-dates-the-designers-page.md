# How a past date is asked: a clean sheet

## The rule

1. **A question has one day and one time**: the day its rows are true on, and the time they are known at. Unless they are said, both are "the latest".
2. **Inside a function or a product, `asOf(%latest)` means "the day that is asked",** and every dataset is read as known at the time that is asked.
3. **Nothing else in the function moves.** `latest()` (every period) and `asOf(%2026-11-10)` mean what they say, whoever asks.
4. **So `Position.all(%2026-11-25)` is the function's own text with `%2026-11-25` written where `%latest` stands.** Anybody can write that by hand and run it; lite must give the same rows.
5. **A class with a date whose function has nowhere to put it is refused at compile,** by the function's name, with the one word to write.

**Why it cannot be silently wrong.** Lite no longer looks at the query to decide anything. The date is a parameter that is filled in, not a filter that is moved, so there is no shape (a join, a window, a limit, a lookup, a product behind a product) that the rule has to recognise, and none it can miss. For a function whose reads all say `asOf(%latest)`, the answer is the function run over a database that holds only that day's rows as known then; every operator is right there because it has always been right over plain tables. A read that says something else is the author's own word, and it answers the same with a class as without. The six reviews all found one thing: a place where lite guessed which rows the author meant. Here there is no guess left to be wrong.

This is what the best systems do. SQL:2011 puts `FOR ... AS OF` on a table, never on a result. DB2's `CURRENT TEMPORAL BUSINESS_TIME` and SQL Server's `FOR SYSTEM_TIME` on a view give the day to every temporal table under a view. Datomic hands the whole query one database value "as of". legend-engine does the same for a class over a relation function: it hands the milestoning context to the function's own table reads (`processRelationFunctionClassMapping`, read in the pinned source), and filters no result.

**One more word in the language.** `asOf` is allowed on any rows that show `LAKE_FROM` and `LAKE_THRU` (today: only straight on a dataset). It is then an ordinary filter at the place where the person wrote it. That is how "work over every period, then keep the day" is said: the person says where, lite never chooses.

**Every reading of a class's rows is of the same filled-in text.** The dates are filled in once, at the one place where a class takes its rows, before anything reads them. Lists of a JSON column, links, sub-queries and lookups get those rows; none may read the source again by itself. A link to another dated class passes the dates as Pure says, and that class's function is filled in the same way.

## What a product offers about its past

Rule 3 of the signed page stands, and is now the whole story. A product is a function with two parameters:

| Asked | Is | Exists |
|---|---|---|
| `sectors` | the text with both at "the latest" | always |
| `sectors_as_of(known_at)` | the text, each dataset as known then | always |
| `sectors_as_of(known_at, true_on)` | the same, with `true_on` where `%latest` stands | where the text, or a product it reads, says `asOf(%latest)` |

A class or a function that reads `#P{desk::Book.sectors}#` and is asked for a day reads `sectors_as_of`; asked for nothing, it reads `sectors`. A product that shows `LAKE_FROM` and `LAKE_THRU` needs no `true_on`: its reader writes `->asOf(%latest)` after it. Deployed or worked out from the tables, it is the same text with the same two values, compiled by the same compiler, so the two cannot differ by the date. "A product is one place" and the six-part rule of the unsigned section go.

## Three designs, compared

| | A. The day is a parameter (chosen) | B. The day filters the result | C. Lite decides (PR #752) | D. Every step keeps periods |
|---|---|---|---|---|
| Meaning | fill `%latest` in | rows of the function whose `LAKE_FROM`/`LAKE_THRU` hold the day | ask each dataset where it is read, unless the query "works with the days" | each operator is redefined over periods (TSQL2) |
| Answers | every query, for a day, the latest, both dates | every function that shows the two columns; versions and ranges too | most queries with nothing rewritten | everything, ranges included |
| Refuses | a class with nowhere for the day; versions and ranges but over one read (below) | a function that does not show its days: every total, and every product that asks `asOf(%latest)` | a long list, by shape | windows, limits |
| Code | about 150 lines, one place; deletes about 2,300 | small; keeps `main`'s pushing of the filter | 856 lines in `BusinessDay` alone, 30 files | a temporal join, total and merge for each dialect |
| Silently wrong where | nowhere by the date. A function that reads `latest()` and joins by the symbol alone gives rows of every period: as written, and the same with no class | a rank, a limit or a join over every period, then filtered: AAA 130 beside the prices 10 and 12 (`main` today, run) | wherever a shape was not thought of: six reviews | its own size |
| Month end for someone with the product alone | yes: `_as_of(known_at, true_on)` | only if the owner shows every period | yes | yes |

**I choose A.** B is honest but answers the ordinary cases badly and cannot give a product of totals a past. C is B and A mixed by guessing. D is the textbook's answer and far too much SQL.

**What would change my mind:** if people mostly map classes to functions that read `latest()` and expect the day to reach every dataset by itself (then C's aim is the need, and only D does it rightly); or if `%latest` must also be able to mean "always the newest, whatever is asked" (then the day needs a word of its own, see the decisions).

## The needs

| Need | Written | Got |
|---|---|---|
| A class over a dataset, a day | `#I{..}#->asOf(%latest)` | ran: 120 / 130 / 150 |
| Over a query: two datasets, one day | both read `asOf(%latest)`, joined | ran: AAA 130 at 12, BBB 11 at 5, CCC 7 with no price |
| Totals and ranks within the day | the rank after `asOf(%latest)` | ran |
| The value of the day before | `latest()`, `lag` by `LAKE_FROM`, then `->asOf(%latest)` | wrong today, in a plain query too: see "unsure" 1. Right once that is fixed (ran with a `distinct()` between: 130, before it 120) |
| A trade beside the price of its date | a join on the price's days; no day in it | ran: 5 at 10, 6 at 12, 8 at 12, 7 at 5. A dated class over it is refused: no day to give |
| Over a product; the latest day | `#P{Book.val}#` | ran, DuckDB and Postgres alike |
| Month end as reported then, product alone | `val_as_of(%2026-12-01T18:00:00, %2026-11-30)` | ran: AAA 120 as known before a correction, 130 as known now |
| Same deployed as from the tables | by construction | ran: every case alike on both |
| A refusal in plain words, at compile | "desk::Position has a business date and nothing in desk::positions() asks for it: write `->asOf(%latest)` where the day is meant" | to build |

## The findings of reviews 3 to 6

| Finding | With this design |
|---|---|
| R1, R2: a join by the days, as a join or as a filter | Cannot happen: nothing reads a condition. Ran both spellings: the same rows |
| R3, S1: lookups and `toOne()` spellings refused | Cannot happen: no shape is matched. They are plain queries |
| M1: a product of a join differs deployed | Cannot happen: a product is not a "place". Ran `pxt` with its days dropped and grouped: alike on both |
| M2: a second comparison by the days | Cannot happen: nothing is "settled" |
| P1: a limit over a sorted product | The person writes the day before or after the limit. Ran `srt->asOf->limit(1)`: AAA 130 on both |
| P2: a product showing a trade's date as `LAKE_FROM` | Its owner's word; `asOf` after it filters by it; with the days dropped first, `asOf` is a compile error |
| P3: the new node breaks three resolvers | Cannot happen: there is no node. The text is filled in before resolution |
| Q1 and the wider fact (lists of a JSON column never learn the date, business or processing) | Cannot happen by the date: filled in before any reading. Ran: a class over the text with the day written in gives Ann's tags x and y where the PR gives none, on both databases |
| The same, at `%latest`, through a limit, a rank or a lookup | Not a date fault: the second reading reads the source again. The rule says it may not; until the lists are taken from the object's own rows, lists after such a step are refused |

## What people lose

| Against | The most ordinary case | Write instead |
|---|---|---|
| `main` and the PR | a dated class over `#I{..}#->latest()`, or over a product that shows its days | `asOf(%latest)` in place of `latest()`; `#P{..}#->asOf(%latest)` |
| the PR | holdings joined to prices by the symbol, both `latest()`: the PR asks both for the day (ran: AAA 130 at 12) | `asOf(%latest)` on each |
| the PR | "the holding before", worked out by lite from where the days are read | `...->asOf(%latest)` after the `lag` |
| `main` and the PR | every version, or the days between two, over a join or a total | answered only for one dated read followed by steps that look at one row; else refused. Filter the periods by hand |
| both | a day that each row gives (`$trade.position($trade.day)`) over a join | the same limit as versions |

## Deleted, kept, steps

**Deleted:** `BusinessDay.java`, `TypedAsItStood`, the parts of `DatedReads`, `ClassSources` and `TemporalFrame` that move a date through a function over datasets and products (`main`'s too), the product page's unsigned section but its first eleven lines, and the shapes of `DeployedAccessPointsShapesTest` that expect lite to choose.
**Kept:** both of a product's functions, `known_at` and `true_on`, a day alone refused, a processing date as a batch, the deploy and its rights, and the shapes test's data and expected rows as the measure.

1. Mend a filter after a window (unsure 1), with a test. It is a plain query's fault.
2. `asOf` on any rows that show the two columns.
3. One function, `filled(rows, day, knownAt)`: every `asOf(%latest)`, every dataset read and every product read in the text, replaced. Two callers: where a class takes its rows, and where a product's second function is made. A guard: nothing else makes a dated class's rows.
4. The compile refusal, and the narrow rule for versions and ranges.
5. The test: for each shape and day, the class's rows equal the plain query with the day written in. No expected rows are written by hand for it.
6. Second readings take the filled-in rows; lists after a limit are refused until they do.
7. Delete. Then the page and its register rows, for the owner.

## Unsure, and the owner's decisions

1. **Found while trying:** `...->extend(over(~ID, ~LAKE_FROM->ascending()), ~PREV: lag)->filter(r|$r.LAKE_FROM <= ...)` gives no "before" at all, on the base and the PR, DuckDB and Postgres, with no class anywhere. The filter runs before the window. Review 3 calls a like case "#290". It has to be mended first; I did not read its SQL.
2. **Strict, or a filter by default?** A dated class over a function with no `asOf(%latest)` that shows its days could be given `->asOf(%latest)` at its end without a word (what `main` means). *I recommend strict:* that default is the answer the owner calls wrong over joins.
3. **`%latest` is "the day asked".** Somebody who wants "the newest, whatever is asked" beside rows of the day writes `latest()->filter(r|$r.LAKE_THRU == %9999-12-31T23:59:59)`. *Recommend:* keep one meaning; add a word later if asked for.
4. **Versions and ranges** only over one dated read and row-by-row steps. *Recommend:* yes; it is a short closed list that errs to refusing.
5. **Signed text that changes:** the bitemporal page's "through a function with `latest()` in it" (now `asOf(%latest)`), and its proof line. Rule 3 of the products page is kept whole.
6. **An ordinary database table that declares its dates,** read inside a function: Legend gives the day to each such read. That is this rule already; I did not run it.
7. **Not tried:** Snowflake, the 1,185 shapes, links between dated classes, DataCube.

---

## Appendix: the evidence

**Scripts and output** are in `../work/past-dates-checks.tar.gz`, folder `first-looks`: `main.py` (output `pr.DuckDB.txt`, `pr.Postgres.txt`, `base.DuckDB.txt`, `base.Postgres.txt`), `dbg.py` and `dbg2.py` (the window fault), `json1.py` (JSON lists). My `des_` databases are dropped by the scripts. Nothing was written in the repository.

**Data.** Holdings: AAA 100 from 1 November, 120 from the 15th, 150 from 1 December; BBB 11; CCC 7; then, after a recorded time T1, a correction: AAA 130 from 22 November. Prices: AAA 10, then 12 from the 20th; BBB 5. Trades: AAA 5 on the 12th, 6 on the 22nd, 8 on 3 December; BBB 7 on the 3rd.

**How the design was imitated.** As the rule says: the function's text with the day written where `%latest` stands, run as a plain query; `asOf` on rows that show their days written as the filter it is. Run for 18 November, 25 November and `%latest`, on the PR's package, DuckDB and Postgres. The two databases gave the same rows in every line.

| Case | Design, by hand (25 November) | PR's class | Base's class |
|---|---|---|---|
| 1. A dataset | AAA 130, BBB 11, CCC 7 | the same | not run apart |
| 2. Holdings and prices, both of the day | AAA 130 at 12, BBB 11 at 5, CCC 7 | the same, over tables and over product `val` | **AAA missing** (DuckDB); refused over the product on Postgres |
| 2. Product `val_as_of(%latest, day)` | the same | | no such function |
| 2x. `latest()` joined to every price by the symbol | refused (no place for the day) | AAA 130 at 12 | **AAA 130 at 10 and at 12** |
| 3. Rank within the day | AAA 1, BBB 2, CCC 3 | | |
| 4. The day before | AAA 130, before it **nothing** (the fault of "unsure" 1); with `distinct()` between: before it 120 | | the same fault |
| 5. Each trade at the price of its date | 5 at 10, 6 at 12, 8 at 12, 7 at 5 | | the same |
| 6. Product `top` (sort, limit 1), its second function, and from the tables | AAA 130, both | | |
| 7. Sorted product, the day, limit 1 and 2 (P1) | AAA 130; AAA 130 and BBB 11 | | the same |
| 8. `pxt`, the day, days dropped; grouped (M1) | trades 6, 8 and BBB 7; AAA 168, BBB 35 | | the same |
| 9. Price when a holding began, in the join and as a filter (R1, R2) | AAA 130 at 12, BBB 11 at 5, both spellings | | the same |
| 10. 30 November: known now / known at T1 | `held_as_of`: AAA 130 / AAA 120; `val_as_of` at T1: AAA 120 at 12 | bitemporal class over the product: the same | **AAA missing**, or refused |
| 11. `asOf` on a product that shows its days | refused today: step 2 adds it | | |

**JSON lists** (`json1.py`, the sixth review's model, asked for 5 November; DuckDB and Postgres alike). Class T reads every period, X reads `asOf(%latest)`, B reads the text with `asOf(%2026-11-05)` written in, which is what "filled in before any reading" gives:

| Query | T | X (the PR's way) | B (this design) |
|---|---|---|---|
| id, `doc.tags` | 1 x, 1 y, 2 none, 3 z | **1 none**, 2 none, 3 z | 1 x, 1 y, 2 none, 3 z |
| `filter(doc.tags->contains('y'))` | 1 Ann | **nothing** | 1 Ann |

**Read, not run.** legend-engine's `pureToSQLQuery.pure`, `processRelationFunctionClassMapping`: the milestoning context is passed into the processing of the function's own expression, and its tests (`tests/mapping/relation/tests.pure`) are of functions that are one table read. The PR's `DatedReads.java:457` already replaces each read that asks one day; that line is the seed of step 3. The PR against `main`: 89 files, 5,452 lines added; `core/src/main`: 30 files, 2,318 added.

**What the evidence does not show.** No compiler was changed, so the compile refusal, `asOf` on a product and the single place of filling in are argued, not run. A function whose reads mix `asOf(%latest)` and `latest()` joined by the symbol alone gives rows of several periods; the rule calls that the author's word, and a reader may still be surprised by it.
