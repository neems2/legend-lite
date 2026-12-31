# What is in `past-dates-checks.tar.gz`

The programs that found the faults in #752's way to a past date, and by which the new design (`unsigned/2026-12-30-asking-for-a-past-date.md`)
was measured. They are kept for step 5 of that design's order: every made-up query on every day must give the rows of the same query with
the day written in. **They do not run as they are:** the paths inside are of the old container (`/tmp/claude-0/...`, `/var/tmp/pob`). They were
packed as they stood and not run again.

| Folder | What it is |
|---|---|
| `measure/` | The big one: 1,185 queries and 299 products, each on three days. `gen.py` makes `ShapesMeasure.java` out of #752's own test, `DeployedAccessPointsShapesTest`; `m.sh` and `mb.sh` run it without Bazel. `ev/apart.py` works out the right rows with no line of lite and no database, `ev/products.py` compares. `an.py` reads the results, and the scripts of two or three letters count them. `hand.txt` has the queries whose day a person had to place, `out/author.txt` the text an author would write for each product |
| `shapes-of-752/` | Makers of further queries: over JSON documents, with a limit, a rank or a window behind the class |
| `first-looks/` | Three small scripts that ask one desk's holdings and prices for a past day through Python, and what they printed on DuckDB and Postgres (`base` is `main`, `pr` is #752) |
