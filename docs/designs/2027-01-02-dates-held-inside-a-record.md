# Dates held inside a JSON record (2027-01-02)

**Signed off:** not yet. It waits for the user.

The rest of piece 6 of what is left of model to model (`docs/records/parity-program-2026-12-23/MODEL-TO-MODEL-PLAN.md`,
"What is left, in the order users need it"). The signed page of the whole (`2026-12-24-model-to-model-whole.md`) left
it out by name: "Not: dates held inside a JSON record (4 tests)". No code is written before the sign-off.

## The problem

A dated class read from tables gets its dates from its mapping's columns. Read from a JSON record, it has them inside
the record, as legend-pure's own generated properties name them (read in the pinned sources,
`MilestoningStereotypeEnum`): the record's own date under `businessDate` (or `processingDate`, or both), and the
objects a dated property `vehicle` leads to under `vehicleAllVersions`, a list, each with its own date:

```json
{"businessDate": "2020-10-15", "name": "Ram",
 "vehicleAllVersions": [{"name": "A", "businessDate": "2020-10-14"}, {"name": "B", "businessDate": "2020-10-15"}]}
```

`main` reads the key `vehicle`, which such a record does not have, so a line `$src.vehicle(%2020-10-15).name` fails
inside ("Cannot cast a collection of size 0 to multiplicity [1]"). The last four of legend-engine's eight dated
model-to-model tests fail for it.

## The trial

Nineteen questions, each asked of legend-pure's own run, of legend-engine and of `main` (2027-01-02; the files and the
three sets of answers are in `docs/records/parity-program-2026-12-23/model-to-model/dates-in-a-record/`). The record
above is "Ram"; "Old" is a second record dated 2020-10-14 whose vehicles are C (10-14) and D (10-15).

| Asked | legend-pure | legend-engine | `main` |
|---|---|---|---|
| a line `$src.vehicle(%2020-10-15).name` | B | B | fails inside |
| the same, no vehicle of that date; two of that date | fails: "Cannot cast a collection of size 0 (of size 2) to multiplicity [1]" | the same failure | fails inside |
| the same, into a class that keeps no dates | B | B | fails inside |
| a line `$src.vehicleAllVersions.name` | A, B | A, B | fails inside |
| a line `vehicle: $src.vehicleAllVersions`, fetched as `vehicle(%2020-10-15)`; as `vehicle(%2020-10-14)` | B; A | B; A | refused at compile: the line holds many for a property of one |
| a line `vehicle: $src.vehicle(%2020-10-15)`, fetched at that date; at another | B; fails, of size 0 | B; the same failure | refused by name |
| a line `on: $src.businessDate` | each record's own date | the same | refused by name |
| `T.all(%2020-10-14)`: which records, and the date of each object | both records; each record's own date | the same | both records; the date asked, for both |
| `T.allVersions()` | both records | both | fails inside |
| a line `$src.vehicle.name`, no date | does not compile | the vehicle of the record's own date: B for Ram, C for Old | fails inside |
| a line `$src.vehicleAllVersionsInRange(%2020-10-14, %2020-10-15).name` | A: its text compares with the range's start alone | its generated Java does not compile | fails inside |
| `T.allVersionsInRange(…)` at the root | nothing | its grammar refuses it | lite's grammar refuses it |
| a record written with the plain key `vehicle` | (its objects have no such key) | fails: "Invalid multiplicity for vehicleAllVersions" | reads it: P |

## The rule

It is legend-pure's, and legend-engine agrees wherever both answer.

1. **A record holds its dates under Pure's names.** Its own date is `businessDate`, `processingDate`, or both. A
   property `p` to a dated class is the list `pAllVersions`, each item a record of its own with its own date.
2. **`p` at a date is the items of that date.** For a property of one, exactly one: none or two fail the run with
   `toOne()`'s words, as upstream. For a property of one at most, the first. For a list, all of them. A class dated two
   ways compares both dates.
3. **`pAllVersions` is every item.**
4. **An object's own date is its record's.** `$src.businessDate` reads it, and so does the own date of a dated class
   made from the record. This is the signed rule "the query's date is the source's" said for a record: over tables a row
   read at a date has that date, and a record has the one it holds.
5. **A line of `p` with no date is its value at its owner's own date** (the signed rule again: "a line of `p` is its
   value at the date asked"). Over tables that is the query's date; in a record, the record's. (legend-pure refuses
   such a line at compile, over any store; lite takes it today, as legend-engine does, and goes on taking it.)
6. **A line that gives every version fills a dated property of any size** (`vehicle: $src.vehicleAllVersions` for
   `vehicle: T_Vehicle[1]`): the versions are "picked by their own dates" when the property is read at one, by rule 2.
7. **The root is every record, whatever date is asked,** as on `main`, in legend-pure and in legend-engine.

## What moves, and what stays out

- **Two answers of `main` move to upstream's.** The own date of an object made from a dated record is the record's,
  where `main` answers the date asked (they differ only for a record dated otherwise than asked). A record written with
  the plain key `vehicle` for a dated property no longer reads: it fails as in legend-engine.
- **The forms over a range stay refused by name:** `pAllVersionsInRange(a, b)` and `T.allVersionsInRange(a, b)`.
  legend-pure's text for the first reads the range's start alone, and legend-engine cannot run it; the second neither
  lite's grammar nor legend-engine's takes, and legend-pure's own run answers nothing to it. One of legend-engine's four
  tests asks the second and stays failing.

## How

- `JsonSourceFrame` lists what a record of a class holds. For a dated class it adds the class's own date properties,
  and holds a property to a dated class as the list `pAllVersions`.
- The resolver writes a dated read of a record's object as Pure's generated body, in ordinary typed calls: a filter of
  the held list by an equality on the item's date, then `toOne` or `first` by the property's size. No new kind of node,
  and nothing new in the lowering or a dialect: the database compares the dates and raises `toOne()`'s failure.
- The type-checker takes a line of every version for a dated property of one (rule 6), as Pure does, where the property
  is stored as `pAllVersions`.

## The finish line

- Three of legend-engine's four tests pass (7 of its 8 dated tests; model to model 99 to 102 of 231).
- The trial's questions are a file of the suite (`use-cases/dates-in-a-record`), each answering as legend-pure does,
  or refused by name where this page says so.
- Before the review, each rule is asked in every place it applies: in a fetch, a checked fetch, a column, a count and
  a filter; for a class dated by business date, by processing date and two ways; two steps deep; through a chain of
  mappings; on DuckDB, H2 and SQLite.

## For the user

One choice. **The forms over a range:** left refused, with one test left failing (recommended: nobody can write the
root form in legend-engine's grammar, and upstream's two answers to the other disagree); or built as legend-pure's
text has it (the items of the range's start date), which legend-engine cannot run.
