# The same barriers across teams

**Signed off:** the user, 2026-12-31: "Yes, land the seven steps in order", of the list put to them that day, which names this page's
four new points (3 to 6), each with its downside. Points 1 and 2 rest on rules they had signed.

It adds to step 4 of `2026-12-24-materialized-views-and-availability.md` and to rules 4 to 6 of
`2026-12-29-data-products-are-the-public-interface.md`. It replaces a draft that gave lite a business day, "complete" and
"ready" of its own. The user, of that draft: "Why are we trying to create a new mechanism for data product availability and
barriers vs using the one we have already? And why is it anchored on time? ... This is the single graph across teams no?"

## The rule

**Another team's access point is one more feed of my barrier.** It has a row in `latest` as an ingest has, with the same columns.
What it says of itself is a document of its owner's own class, as a delivery's is. Lite gives no name in it a meaning: no
business day, no "complete", no hour.

| Column of `latest` | An ingest, today | Another team's access point, new |
|---|---|---|
| `ingest_path` | `desk::Trades` | `desk::Book.positions` |
| `batch_id` | its newest batch | its number (`positions_refreshed`, step 4 of the plan) |
| `batch_attributes` | what the delivery said | **what the desk says of the view under it** |
| `ingest_completed_ts_utc` | when that landed | when it was refreshed |
| `last_batch_id`, `is_new` | the one my last refresh read | the same |

## One week, followed through

The desk writes its rule once, on the ingest that holds its views. RISK writes a barrier only if it must wait for two teams.

```
Ingest desk::Views autoTrigger=true batchAttributesType=desk::Evening
  barrier={latest, batches | <every day that has a new file is whole>}
  batchAttributes={latest, batches | <the last whole day; whether an older day was corrected>}
[ ... ]
```

| | What happens |
|---|---|
| Monday 21:14, the last file is in | The desk's barrier holds, its view lands, and says `{businessDate: 2026-11-23}`. RISK's job, every few minutes, sees that the product moved and lands its own view, which says Monday too. FINANCE sees that. |
| Wednesday 06:00, New York's file has not come | The product still says Monday. The desk's own job of 06:00 ends with an error that says what it waits for, and its scheduler tells people as it does of any job. |
| Friday, Monday's prices are sent again, right | The desk's view lands again. It still says Thursday, since the desk's rule says so, and its number is higher. RISK and FINANCE follow. |

```sql
SELECT batch_attributes FROM desk__book.positions_refreshed   -- which day is it? may I start?
```

## What is new, and what each costs

| What | Why | Downside |
|---|---|---|
| **1. A row for each access point read,** in `latest` | Rule 6, already signed | None found |
| **2. The state view says `batch_attributes`** | Rule 4: a dependent sees the day without seeing an ingest | Whoever may read the product may read what the desk writes there |
| **3. `batchAttributes`, a function on an ingest of views** (Legend's own field, refused today) | Today a view carries the document of the load that set it off. After a correction of Monday that is Monday, though the rows are Thursday's | One more line for the owner. Left out: what its feeds say where they all say the same, and nothing where they differ (built, under rule 4) |
| **4. A barrier may ask for every batch,** by a second parameter | With the newest file of each feed alone, a correction of Monday either holds Thursday up, or lets half of Thursday through | The rule is harder to write, so it is written once, in a shared project, and called |
| **5. `refresh --expects '{"businessDate": "2026-11-24"}'`** | At 06:00, where nothing has come at all, a refresh has nothing to do and ends well: silence | The hour, the calendar and the people stay in the scheduler |
| **6. A small class to share:** `Batch { businessDate, marker }`, marker one of `PARTIAL`, `END_OF_DAY`, `CORRECTION` | Two teams' days can be compared without agreeing on names first. A team's own class extends it | It is only names and types: a team that does not use it is not checked |

## What is not built

- **`Availability`,** Legend's element for a condition on a product with no view under it. Until then such a product says what the
  newest batches of its feeds say where they all say the same, and nothing where they differ.
- **A central database of who waits for whom.** Each team asks only the products it reads, and each product says what is behind it.
- **A load that starts another team's refresh.** Their scheduler does.

## What was run

With a build of steps 1 to 4, from Python, on 30 December, before any of this page was built: these are what it rests on. Points 1
and 2 are built since, with the step that brings this page; points 3 to 6 are not.

| Asked | On | Answer |
|---|---|---|
| Two teams' own classes over one shared `Batch`: each load says its own, one barrier asks both by the shared class | DuckDB, Postgres | It waits for the last file and then lands. A marker spelled wrong, and a load that says no business date, are refused by name |
| Seven evenings (a part of the day; one feed whole and not the other; both; a correction of an old day; half a day and then a correction; two days at once; a day and half of the next): does the rule say rightly whether to go on? | DuckDB, Postgres | Over **every** batch not read yet: right in all seven. Over the newest of each feed, as a barrier is given now: wrong in two of the seven, and wrong in one other where it also asks for one day |
| Monday the 23rd lands, then Thursday the 26th, then a correction of Monday. What does the view say of itself? | DuckDB | "2026-11-23, CORRECTION", with Thursday's rows in it. That is why the owner's rule says it, and not the last load |
| 06:00, nothing came: a refresh | DuckDB | It ends well and says nothing of it: "already landed" |

**Not run, and to be proven as it is built:** an access point's row in `latest`; the state view's document; the rule on Snowflake.
