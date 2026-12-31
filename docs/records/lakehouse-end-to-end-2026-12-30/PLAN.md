# The plan to finish the lakehouse end to end

A record: the plan as it was written on 30 December 2026, and below it where each piece stood on 31 December. The story it
measures by is `STORY.md`, beside it.

30 December 2026, 15:07 UTC. One list, worked from the top, one piece at a time, by one session. It changes only when the owner
says so. The owner, today: "bring everything back here and do everything one at a time here expertly until we have the whole end to
end working properly", "put the past days stuff on hold until we get the whole end to end happy path working end to end in real way
across duckdb snowflake and postgres", "I want it all to be real like real teams would do".

## What "done" means

The trading desk story plays from the first file to the last morning, in one build of `main`, on DuckDB, Snowflake and Postgres: a
desk brings in its files every evening, a second team relies on its product, a third relies on the second's. Each team has its own
model text, its own files, its own accounts where the database has accounts, and its own process. Nobody uses a way round.

| Database | Steps passing on `main`, 30 December, 15:00 UTC |
|---|---|
| DuckDB | 26 of 51 |
| Postgres | 28 of 54 |
| Snowflake | 25 of 53 |

## The rules

1. **One piece at a time.** The next one starts when the last one is on `main`. While a piece waits for its checks or for the
   owner, the next one is prepared on this machine and nowhere else.
2. **Before a piece is built or brought in, its steps of the story are written and seen to fail.** It is done when those steps pass
   on all three databases, and no other step has stopped passing.
3. **Nothing lands without** its tests, a review by somebody who did not write it, and the cloud databases.
4. **A wrong answer stops the work. An unusual question that lite refuses does not.**
5. **The owner is asked once for each piece.** Each report says which step we are on, and how many steps of the story pass.

## The list

| # | What | What people get | Where it is | Story steps it must turn |
|---|---|---|---|---|
| 1 | Empty files | An empty file is refused, not loaded without a word | PR #755, ready, waits for the owner's word | 9.33, 9.34 |
| 2 | The rest of getting data in | Many files in one load, a file with a column more, who loaded what, the line of a bad row | Built by another session, handed over; to be read, tried and reviewed here | 9.4, 9.5, 9.7, 9.12, 9.46 |
| 3 | Another team's product, asked | RISK asks the desk's product, and by the name of its data space, from RISK's own deployment | Asking on RISK's own deployment was handed over; asking by the name of the data space was built here on 30 December | 9.15, 9.19, 9.24 |
| 4 | Another team's product, built on | RISK keeps a view on the desk's product and brings it up to date; the third team uses RISK's | Built on an older base, handed over | 9.20, 9.22 |
| 5 | The public file | RISK holds one small file from the desk, and never sees the desk's private model | Built on an older base | 9.14, and 3 and 4 again with that file alone |
| 6 | Which day is it, and may I start | A view of one team waits for another team's product by the barrier we have; everyone can ask which day a number is of; a late file is told | The direction is agreed; the design page comes first, for the owner's yes | 9.21, 9.25, 9.28, 9.30, 9.32, 9.45, 9.58 |
| 7 | The whole story in one build of `main` | The proof, on three databases, from Python, from the server and from the browser. Just before it: DataCube opens a data space that names a product and no runtime, and `p('desk::Book.positions')` in SQL | After 6 | all |

## After 7, and not before

- Past dates (the new design waits for the owner's yes): 9.53, 9.54, 9.55.
- A query that ranks and then filters can give a wrong rank, on `main` today. The fix is built and kept.
- What each column means, in the database (9.13); taking a delivery back (9.43); who still reads a column (9.52).
- Rows of a file keeping their order; Iceberg's page; catalogs reading each other; one Java code or one per language.

## Where each piece stood, 31 December 2026

Nothing of the list was on `main` yet. Each piece was a pull request of its own, each stacked on the one before, built
and reviewed, waiting for the owner's word.

| # | Pull request | State |
|---|---|---|
| 1 | #755 | green, reviewed; waits for the owner's yes |
| 2 | #770 | green with the cloud databases, reviewed; waits for the owner's yes and for 1 |
| 3 | #774 | reviewed; its recorded numbers (plan sizes, parser and generator counts) wait for the owner's go-ahead |
| 4 | #775 | reviewed; red only by 3's recorded numbers |
| 5 | #776 | reviewed; red only by 3's recorded numbers and its own parser notes |
| 6 | #782 | reviewed; its design page's four new points wait for the owner's yes |
| 7 | #783 (before the proof) and #784 (the proofs) | reviewed; #783 amends one sentence of the signed Deephaven phase 5 design, which waits for the owner's word |

What the story does not show, and no test yet proves: on Snowflake the teams are one user with two roles; the story is
played from Python alone (the same steps through the server are tests of #784, on DuckDB and Postgres with Kerberos;
through the server on Snowflake needs a person's token).

