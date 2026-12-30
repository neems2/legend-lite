Second look at c9ab37af1d: FAIL, three must-fix, all about places told, no wrong row.
1. DuckDB: a row of another width right after empty lines was told a wrong line: DuckDB's reject position is the first line end of the empty run.
2. Postgres (and DuckDB for widths): in a file whose lines end in a carriage return alone, every wrong width was "line 1".
3. A CSV file whose header has a line break inside a quoted name was refused with a false reason: the hosts' first line stopped at the first line end, quoted or not.
Should-fix: a Parquet column with no name was `not_read=` with nothing after it; a quote never closed was told as a wrong width on Postgres; Postgres with no header still tells a wrong width in COPY's own words and line.
It found seven places that count lines.
