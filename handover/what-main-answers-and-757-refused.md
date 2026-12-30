# What `main` answers right on DuckDB today and #757 on its own would refuse

How it was found: two builds, `main` 3dd2ede672 and #757 with `main` merged in, each given the same model, the same loads and the same questions on DuckDB files of its own. The data: positions with business days, a deletion, two late corrections, three loads on three days. 26 shapes of access point, 22 dated questions of each (572), each answer held to the same query worked out over the rows known and true at that date; then 41 forms of dated question (from another class, ranges, versions, graphFetch and so on) over each of 8 ways of mapping, held to the same class mapped to the dataset; then 86 cases with no dates in the question.

Of the 572: 324 right on `main` and refused by #757, 38 WRONG on `main` and refused by #757, 187 refused by both, 23 right on both.

The model behind each example: `positions` is `LH(|#I{desk::Held.HELD}#->latest()->select(~[ID, QTY, LAKE_FROM, LAKE_THRU]))`, the mapping's function is `{ #P{desk::Product.positions}# }`.

## A. A class with dates, mapped to a data product (own team's; the product deployed or not)

"Dataset" below: map the class to `#I{desk::Held.HELD}#->latest()` instead of the product. Every question of this part then answers as today, each one run. It is there only for the team whose deployment loads the dataset; for another team the way is the access point with a parameter.

| # | What a person asks | Smallest example | Other ways to write it (each run, same rows) |
|---|---|---|---|
| A1 | A class with a processing date, at any date but `%latest` | `Position.all(%2026-12-02T10:00:00)` | Dataset; or an access point with the time as a parameter: `at: LH({at: DateTime[1]\|Position.all($at)->project(...)->withMapping(<the dataset's>)})`, asked `#P{desk::Product.at(%2026-12-02T10:00:00)}#` |
| A2 | A class with a processing date, at `%latest`, over an access point that shows more than the latest rows: one with no `->latest()`, or over an append-only dataset | `Tick.all(%latest)` over `ticks: LH(\|#I{desk::Log.NOTE}#)` | `->latest()` in the access point; for an append-only one, a class without dates, or the dataset |
| A3 | A class with a business date, on a day | `Position.all(%2026-11-12)` | Dataset; or `day: LH({day: StrictDate[1]\|#I{desk::Held.HELD}#->asOf($day)->select(~[ID, QTY])})`, asked `#P{desk::Product.day(%2026-11-12)}#`; or a class without dates over `positions`, filtered: `->filter(x\|($x.from <= %2026-11-12T00:00:00) && ($x.thru > %2026-11-12T00:00:00))` |
| A4 | A class with a business date, at `%latest` | `Position.all(%latest)` | Dataset; or `->asOf(%latest)` in the access point; or the same filter with `$x.thru == %9999-12-31T23:59:59` |
| A5 | A class with both dates, whatever they are, `(%latest, %latest)` too | `Position.all(%latest, %2026-11-12)` | Dataset; or an access point with two parameters over the class on the dataset, asked `#P{desk::Product.both(%2026-12-02T10:00:00, %2026-11-19)}#`; with `%latest` first, as A3 and A4 |
| A6 | A range of either date | `Position.all(%2026-11-01, %2026-11-16)` | Dataset; or an access point with two parameters, `Position.all($a, $b)` in it; for days, the filter of A3 with two days |
| A7 | Every version | `Position.allVersions()` | Dataset; or a class without dates, which gives the same rows |
| A8 | From another class to one of A1 to A7: at a date, at a day the row itself holds, every version or a range of them; in a `project`, a `filter` or an `isEmpty` | `Trade.all()->project(~[id: x\|$x.id, qty: x\|$x.position($x.day->toOne()).qty])`; `$x.position(%2026-11-12)`; `$x.positionAllVersions`; `$x.positionAllVersionsInRange(%.., %..)` | Dataset; or that whole query in an access point of the team that owns the data; for a day, a join on the days the access point shows: `$b.LAKE_FROM->toOne()->datePart() <= $a.DAY->toOne()` and the same for `LAKE_THRU` |
| A9 | What such a class says of its own date: `$x.businessDate`, `$x.milestoning.from`, `$x.processingDate` at a past time | `Position.all(%2026-11-12)->project(~[id: x\|$x.id, d: x\|$x.businessDate])` | Dataset; else the date is what was asked, and `from` is `LAKE_FROM`, a column the access point shows |

Each holds alike with `graphFetch`, `groupBy`, `size()`, a filter, a date in a `let`, a mapping's function that filters the product or joins it to a dataset, an access point over another access point, and one asked with a value.

For A3, A4 and A5 `main` answers only where the access point still shows its days, or drops them last. Where it works something out and drops them, `main` refuses too.

**What stays:** `Position.all(%latest)` of a class with a processing date, from a class to one at `%latest`, a class without dates, a dated class over datasets, over a materialized view, or inside the same deployment's own access points and views (its deploys and refreshes): all run, all as today.

**What `main` answers WRONG today and #757 refuses** (38 of the 572, nobody is told): a business date asked over an access point that joins what is held to what it costs and shows one side's days, that ranks over every day, that takes the row before, or that asks `asOf(%latest)` itself. A day asked of the last gives the latest rows that happen to hold on that day, not that day's.

## B. No dates in the question

| # | What a person does | Smallest example | What to write instead (run) |
|---|---|---|---|
| B1 | Reads a product no deployment names | `deploys: [ desk::Held ]`, then `#P{desk::Product.positions}#` | `deploys: [ desk::Held, desk::Product ]`, then deploy |
| B2 | Reads a product its deployment names, before it is deployed, or an access point or a column added since the last deploy | an access point `z` added to the model, then `#P{desk::Product.z}#` | Deploy again |
| B3 | Reads an access point sorted by a column it does not show | `LH(\|...->sort(~QTY->descending())->select(~[ID]))` | Show the column: `->select(~[ID, QTY])`; or sort where it is asked |
| B4 | Of a product no deployment names, reads an access point that no deployment can make (B1's way does not help here) | a parameter of `LatestDate`, `StrictTime`, `Any`, `Integer[2]`, `String[1..3]`, or a list of `Float`, `Decimal`, `Number`, `DateTime` or `Boolean`; a `pivot` that writes no values; two columns, or two access points, whose names differ in case alone | For `LatestDate`: no parameter, and `%latest` in the function. The pivot's values: `pivot(~ID, ['A', 'B'], ~N: ...)`. Another name. The other parameters have no equal: one value, or a list of `String`, `Integer`, `StrictDate` or an enumeration, is what a function in a database takes |
| B5 | Has an access point over a product that its own deployment does not name (no deployment does, or another team's) | `Deployment two::On { deploys: [ two::Data, two::Product ]; }`, with `two::Product.y: LH(\|#P{desk::Product.positions}#->filter(...))` | Your own: name both products in the one deployment. Another team's: nothing in step 1 but asking `#P{desk::Product.positions}#` itself. Step 2 makes it work |
| B6 | Has a materialized view over such a product | `V( \|#P{desk::Product.positions}# )` | The same as B5 |

B3 to B6: it is the DEPLOY that is refused, so everything else in that deployment stops with it until the text is changed. For B3 `main` refuses nothing; for B4 `main` already refuses the deploy where the product is named.

**Not refused, but another answer:** a product whose function was changed and not deployed again, with the same columns. `main` answers by the new function, #757 by the one that is deployed.

**The other way round,** refused by `main` and answered by #757: another deployment on the same database asking a deployed product, plain, with a class without dates, or with a class with a processing date at `%latest`.
