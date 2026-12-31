# Left over from #734 (pivots and lists), and four later notes

Nothing here is being built. None of it is part of the seven steps. Most refuse loudly; where one can give a wrong answer it says so.

1. Pivot whose columns only the data names, then rename: refused in the database's words, everywhere tried; then select of grouping columns alone: refused on H2, SQLite, Postgres.
2. DuckDB: pivot named by a cast, straight over a table with a column stored as OTHER: refused by name (columns selected first: works).
3. Databricks PIVOT groups by a column the model does not declare (reviewer's comment on #734 says where the fix belongs).
4. A relation's map whose `if` has a list in a branch gives lists where Pure gives values ("not now").
5. Such an `if` by itself / over a list beside a value of another kind: DuckDB's own words.
6. Long Decimal in a column of several kinds loses digits through lite's server (#725).
7. JSON from lite's server: very small or NaN Float is a text. Arrow right.
8. List of date-times of another precision: text ending 000000000Z from the server.
9. ColumnFacts.stored walk can be exponential on deep nesting.
10. Two texts joined over rows put together: only the first in order on DuckDB; distinct values refused.
11. Two shapes refused only with values written in, H2 and Postgres.
12. A non-number cell in a number column of a written table: internal error.
13. JSON writes year 45 as 45-03-15.
14. Offer: fetch raise words on first failure: -4,660 bytes per grid's first download, +~620 engine page and notebook cube.
- (2026-12-28, seen by the Iceberg builder, on an ordinary DuckDB file, not checked by me) Grouping by a Variant column and then calling toMany(@String) on it raises a Binder Error. A pivot straight over a table that has a Variant column, followed by more steps, raises a Parser Error. Both fail loudly, neither gives a wrong answer.
- (2026-12-28, the second look of #738) On Postgres a pivot straight over a table with a nested column was refused and is now read through a query of the table's columns (StoredReads). Read by the reviewer, run by nobody: add a test that runs it on Postgres.
- (2026-12-28, from the shared sign-in, a risk of growth and not of wrong answers) An Iceberg load that clashes or is taken back leaves the files it wrote in storage, in no table, since DuckDB is told not to delete them (it deleted a landed load's files where the catalog's answer was lost). Nothing cleans them up. Wanted: a removal of files no table has, older than some days, by Polaris's or DuckDB's own means.
- (2026-12-29, found with Python's sign-in; wanted soon) A query over a catalog's tables is refused on a machine where the model's DuckDB file is not there, in Java and in Python, although nothing it reads is in that file. The point of a catalog is that any machine can read. Wanted: such a query opens DuckDB in memory where the file is missing and every table it reads is in a catalog.
