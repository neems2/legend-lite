Review of a6bc3f62e0 (03ca5f11ad..a6bc3f62e0): FAIL, four must-fix. I used about 18 of the 45 minutes.
  
  **The four questions**
  
  1. **Is it correct?** Mostly, and the landing itself held up well. I found one case where wrong rows land (must-fix 1), one delivery the design says lands that is refused with a false reason (must-fix 2), and two cases of wrong or missing lines on DuckDB for ordinary Windows files (must-fix 3 and 4). I found no half load and nothing landed twice, though I did not probe a session killed mid-load. No test covers any of the four must-fix cases as far as I could find. `HistoryLoads` has CRLF files that land, but I saw none whose refusal line is checked.
  2. **Is it the right design, in the right place?** Yes. Reading by names, one table per delivery with each row's file, and asking again by row only after a refusal all sit in the right layers. The retry cannot land a delivery twice: the first run is undone, and the second carries the same id.
  3. **Is the root cause fixed?** For the story's failures (empty file, cut file, missing column), yes. Must-fix 1 to 4 are all on the DuckDB side, where the reader's own habits show through: case-blind names, an empty name read as NULL, a byte position that differs with CRLF, and a line count that fails on mixed line ends.
  4. **Does anything need the user's decision?** One thing.
     - The design page has three amendments headed "as step N was built": a file of 0 bytes, `no_deletes`, and the line with its second read. None carries the user's words. An amended design lands on the user's word, so bring all three to them.
     - The moved test answers I read follow from the signed page. No pin of the two strict ledgers changed.
  
  **Must-fix**
  
  1. **DuckDB lands values from a column it says it did not read.**
     - Where: `DuckDbBatchLanding.java:311`, `parquet`: `UNION ALL BY NAME` adds the absent column.
     - Input: a Parquet file with `s` and no `S`, loaded with `may_be_missing=["S"]`.
     - DuckDB answers `not_read=s` but lands S = 'a', 'b'. Snowflake lands NULL for the same file.
     - A file with `n` = 1.25, 2.75 and no `N`, loaded with `may_be_missing=["N"]`, lands N = 1, 3: another column's numbers, rounded. The answer again says `not_read=n`.
     - Cause: DuckDB matches names without regard to case, and the existing check for another case only runs when the exact name is also in the file.
     - Fix: in this statement, either take an absent column as NULL by its exact name, or refuse the file when a name differing only in case is there. CSV and JSON are right on DuckDB and Snowflake.
  
  2. **A CSV file with an unnamed extra column is refused on DuckDB, with a false reason.**
     - Where: `DuckDbBatchLanding.java:493`: `c0 IS NOT DISTINCT FROM ''`. The reader gives NULL for an empty cell.
     - Input: `,ID,DAY,BOOK,SKU,QTY` (what pandas' `to_csv` writes by default), or a trailing comma in the header.
     - DuckDB says `its header is not the columns the model declares, in order: , ID, DAY, BOOK, SKU, QTY`. That list is the file's own header, not the model's.
     - Postgres lands both files, and Snowflake landed the pandas one. The design says a column more is not read, and the load lands.
     - Fix: compare an empty name as NULL. On the other two the answer then reads `not_read=` with nothing after it, so an unnamed column needs some word.
  
  3. **On DuckDB, a row of the wrong width in a CRLF file is told one line too early.**
     - Where: `DuckDbBatchLanding.java`, the `line_byte_position - 1` statement of `csv` (about lines 503–511).
     - Input: a plain CRLF file, no quoted values, short or long row on line 4 or 6. It says `line 3` and `line 5`. The same file with LF is right, and so is a bad row on line 2.
     - In a run of 30 random files, the 17 wrong ones were wrong this way.
     - Cause, confirmed directly: in a CRLF file DuckDB's position points at the `\n` that ends the line before, so taking the bytes before it loses one line end.
     - Fix: count the line ends up to and including that byte.
     - Snowflake is right.
  
  4. **On DuckDB, a file as Excel writes it (CRLF line ends, a cell with a plain line break) loses its line, or is given a wrong one.**
     - Where: `DuckDbBatchLanding.java:512`, which counts lines with the strict CSV reader. That reader fails on mixed line ends ("state machine reached an invalid state"), so the second read is lost and the first refusal stands.
     - A wrong number on line 24 gives `CSV Error on Line: 13`. A wrong date or a too-long text gives no line at all. A missing key gives `NOT NULL constraint failed: __landed_1.ID`.
     - The same happens for an LF file with a CRLF inside a cell.
     - The good file lands, so this is an ordinary input, and step 4 promises the line "on every database, whatever lines the values before it take".
     - Fix: count the line ends without the CSV reader.
     - Snowflake is right. Postgres is right for wrong values, but not for widths (see should-fix).
  
  **Should-fix**
  
  - **Postgres, wrong width:** the refusal stays in Postgres's own words, and its line is wrong for the Excel kind of file (`COPY __read, line 5` for line 6). `wordsAWidth()` exempts these words from the tests, so step 4 does not hold there.
  - **Tests:** add CRLF, CRLF with LF inside a cell, an unnamed header cell, and a Parquet name in another case with `may_be_missing`. Run them on every database that reads the format.
  
  **Notes**
  
  - A UTF-8 file with a byte-order mark and a quoted header lands on DuckDB and Snowflake. Postgres refuses it with "line 1 has a quote inside a value that is not in quotes". The check was there before this change.
  - In an append-only table, "add the column, deploy, send that evening's files again" is refused unless given an id of its own. With one, the rows are there twice. The page's step 4 of the story does not say so.
  - An append-only delivery whose view has a key also fails that view's refresh in my desk. That is the desk's model, not this change.
  
  **What I ran** (my scripts are in the review folder)
  
  | Probe | Result |
  |---|---|
  | `step4.py`, DuckDB and Postgres | as designed, apart from the Postgres width words |
  | `f1.py`: random CSV, 1–3 files, shuffled and extra columns, blank lines, cells of several lines, one fault | Postgres 200 of 200. DuckDB 151 of 170; the 19 misses are all must-fix 4. A first run of 50 each found must-fix 2 |
  | `f4.py`: random deliveries against a model of the right answer, with deletes, versions, duplicates, missing columns and row counts; CSV, JSON and Parquet on DuckDB, CSV and JSON on Postgres | no wrong row. One JSON refusal I put down to my own generator |
  | `f8.py`: the same rows as one file and as 2–3 files, over nine kinds of dataset (partitioned, overwritten, sorted, business dates) | tables and counts equal in all: twice on DuckDB, once on Postgres |
  | `f3.py`, `f9.py`: same files again, reordered, twice, empty, 0 bytes, shared keys, wrong counts, reused ids, a column gained | as designed |
  | `f5.py`, `f10.py`, `f11.py`: odd JSON, encodings, number and date faults, cut and corrupt Parquet, rows 123,457 and 234,567 of 300,000 | right, but for must-fix 1 |
  | `f6.py`, `f7.py`: wrong widths; six loads of the same files at once on Postgres | must-fix 3; the six landed once |
  | Snowflake, `s1.py`, `s2.py`, `f11.py`: mixed column orders, same names in folders 1–4, Excel files, a 24 MB file sent in parts with a fault at line 1,299,998 | all right |
  
  **Not reached:** the Java command line, the server and the browser were read, not run. Files read by their address, tables in a catalog, BigQuery, Databricks, a session killed mid-load, and Snowflake's side-by-side lanes under failure were not probed. No Java or TypeScript test was run.
  
  independent-audit sha=a6bc3f62e029e1373d6a52e575dbfd1b3d604fcf tier=2 effort=medium verdict=fail design=docs/designs/2026-12-29-getting-data-in.md
</agent-message>