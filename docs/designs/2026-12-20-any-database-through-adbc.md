# Any database through its ADBC driver (2026-12-20)

**PROPOSED** by a contributor, awaiting the owner's ruling. Built on the branch `claude/adbc-over-ffi`; nothing of it is
on `main`. It asks to amend two lines of signed designs: "No Arrow library, no ADBC binding" (`2026-12-11-serving-path.md`,
"What it will not do") and "No cloud driver's own Arrow … each later, by its own measurement" and "Until then their read is
JDBC's" (`2026-12-14-serving-path-end-to-end.md`). It adds no Arrow library: the binding reads Arrow's C structures itself.

## The problem

Adding a database to the serving path means one driver integration a database. On `main` (`bea07f212e`):

| What | How it stood |
|---|---|
| DuckDB | its own C interface (`//duckdb`): `duckdb_fetch_chunk`, and DuckDB's private vector layout copied into `result.Batch` by `DuckDbDecode` (949 lines). Neither Arrow nor ADBC, so no line of it reads another database |
| PostgreSQL, MariaDB and the other server databases | JDBC, a row at a time, filled into the same batch |
| Snowflake, Databricks | a dialect and a connector that refuses to open ("connections to database type 'Snowflake' are not implemented"); only test harnesses reach them, by JDBC |
| SingleStore | an enumeration value (`MemSQL`): no dialect, no connector |
| The pool | keeps `java.sql.Connection`, so a database read another way cannot be pooled |
| `DatabaseConnector` | facts of a database and facts of its JDBC driver in one interface |

What stands above it is right and is kept: one batch (`result.Batch`), the writers on it, the keeper, the one wait, the
run's control.

## What is proposed

ADBC is one C interface that every driver fills in: a shared library, an entry point, a table of functions, results as an
Arrow C stream. One binding and one importer then read every database that has a driver.

```
//adbc                 the C interface through java.lang.foreign: driver, database, connection, statement, Arrow in place
exec.AdbcStatements    the one place a session through ADBC is sent a statement
exec.ArrowDecode       an Arrow chunk into result.Batch, whole columns at a time, for every database
exec.AdbcSessions      sessions over a connection: owned, borrowed, pooled
exec.AdbcDatabases     a driver loaded once, a database open once in the process and closed with its last connection
exec.Link              a server's connection as the pool keeps one: JDBC's or ADBC's
exec.AdbcConnector     what a new database's connector says
exec.AdbcRoute         what one database's answers hold that Arrow does not say
```

A connector chooses its route once, in code: there is no runtime fallback from one to the other (G7).

## What a new database writes

1. Its driver: a shared library, named by `-Dlegend.adbc.<type>=FILE`, and the entry point it is loaded by.
2. A connector (`AdbcConnector`): its type, its transaction facts, the options a connection opens with (by default `uri`).
3. A route (`AdbcRoute`): its words for its types, and the cells its driver answers in a form of its own. PostgreSQL's is
   one rule: a numeric arrives as text. Where its driver differs, one method each: an option every statement is told, a
   parameter's kind it does not bind, what tells a live connection, the words the driver writes round the database's, and
   whether it counts an answer's rows.
4. A dialect, where it has none.

`AdbcConnectorDuckDbTest` holds that this is all: a stand-in server of those lines gets its pool, one setup a connection,
one shared database, its transaction rolled back as it is given back, and a dead connection replaced.

| Database | Dialect | What is left |
|---|---|---|
| DuckDB | yes | nothing: read through ADBC on this branch |
| PostgreSQL | yes | proven by hand (`PostgresAdbcTest`), not on the product path: see below |
| Snowflake | yes | proven by hand on a real account (`SnowflakeAdbcTest`), not on the product path: see below |
| Databricks, BigQuery | yes | the connector and route, checked on an account as Snowflake's are; then what Snowflake waits for |
| MariaDB, Trino, ClickHouse, SQL Server | per database | a driver exists for each; the connector and route |
| SingleStore | no | a dialect first; its vendor publishes a driver |
| H2, MongoDB | yes | no ADBC driver: H2 stays JDBC's and MongoDB its own client's |

## What was found on the way

- **DuckDB loses a failure now and then.** A streamed statement that fails on another thread is sometimes answered
  "Interrupted!" in place of its failure (133 of 3,000 runs through ADBC). The reader it replaces knew, and ran a SELECT
  again whole, which ADBC has no call for. The route binds and runs the same prepared statement again for its failure, at
  most eight times, in a transaction that is always rolled back; inside a transaction it fails by name, as before. Such an
  interrupt is known by its text, since DuckDB's driver gives it no status of its own (`DuckDbStreamedFailureTest`, which
  fails without the rule).
- **No driver says whether a statement was a query.** DuckDB's answers a change as a column named `Count`, which a query
  may name its own column too. A query is one because its plan says so; only a statement run for its effect is told by its
  answer's shape, for the test runner's ledger (`DuckDbAnsweredRowsTest`).
- **DuckDB's driver reads the rest of an open answer into memory** when another statement is sent on its connection, or the
  connection is released. The binding refuses the first by name and closes the answer before the second.
- **DuckDB's ADBC driver opens a file anew each time it is asked**, and two engines on one file in one process are not kept
  apart by DuckDB's lock. `AdbcDatabases` shares one engine a file.
- **PostgreSQL's driver sends nothing when auto-commit changes**, so a pool cannot ask whether a connection is alive that
  way. It asks the current schema, which both drivers tried send to the database. A driver that offers no such answer is
  refused by name as its first pooled connection opens. How long the ask may take is the driver's own: JDBC's was bounded at
  one second, this one is not.
- **PostgreSQL's driver reads a whole answer before its first row where the statement binds a parameter**: about 227 MB
  more memory for 1,000,000 rows, in one array.

- **Snowflake's driver answers wrong date-times, and says nothing.** Found on a real account with the driver's 1.11.0:
  - It gives a time or a date-time the unit of its scale divided by three and hands on the count unscaled.
    `'2024-01-02 10:30:00.123456789'::TIMESTAMP_NTZ(4)` is answered as `2510-01-14 09:00:01.234`; a scale of 1, 2, 4, 5
    and 7 is wrong so, a scale of 8 loses two digits, and a `TIMESTAMP_TZ(3)` is a year past 50,000. The route refuses
    such a cell by name; scales 0, 3, 6 and 9 are right.
  - By default a `TIMESTAMP_NTZ(9)`, Snowflake's usual column, outside 1677 to 2262 overflows 64 bits of nanoseconds. The
    connection is opened so that it is refused.
- **Snowflake's driver can lose an answer's row, and says nothing.** Where the server's answer holds its rows in no form the
  driver reads, it answers none and never asks the count it was given (`record_reader.go`, "Handle empty batches case
  early"). Met in one case: a JDBC session's cached one-row answer, its parameter a null bound as a whole number, asked for
  again through ADBC with the same null. The server has the row, and JDBC reads it. Two rules of the route: every null is
  bound as a text's, as JDBC's session binds it; and an answer that ends with another number of rows than the driver
  counted fails by name (`AdbcRoute.countsItsRows`). The driver counts none where a parameter is bound, so the loss that was
  met is kept off by the first rule alone, and another of its kind under a bound parameter would not be seen. Of 56 pairs of
  a bound value and a shape of answer, each cached by JDBC and then read through ADBC, the two that lost a row bound that
  null. Measured by hand: no test holds it, since a plan binds no such null and today's session sends none. The driver's to
  mend: it can fail where it has no rows and a count of some.
- **A pool's connections were not closed as its process ended**, whatever reads them. A server on a socket sees it go;
  Snowflake's session is a token over HTTP, so each stayed on the server, with its temporary tables, until the server found
  it idle. Now the keeper registers one shutdown hook at its first pool: every idle connection is closed, and one given back
  after it is closed, not kept. A lent one is never closed under its request (an ADBC connection released under the stream
  it reads is not safe); a SIGKILL runs no hook (`KeeperTest.atTheEndEveryIdleConnectionIsClosed_aLentOneNever`).
- **It sends a key's passphrase to the server.** Given an encrypted private key and its passphrase, it uses the passphrase
  and then also sends it among the login's session parameters (it has no case for that option, and an option it does not
  know is a session parameter; read in its source, not seen on the wire). The test decrypts the key itself and gives the
  driver no passphrase.
- **It reads an answer ahead of its reader without a bound**: a hundred batches of every chunk. 3,000,000 rows behind a
  reader that waited took 218 MB more; told to hold one batch a chunk, none.
- **It binds a Boolean, an integer, a float and a text alone**: a null of no kind is sent as a text's, as JDBC's driver
  does, and a Decimal is refused by name. Today's JDBC session sends a Decimal as a FLOAT.
- **A session in no schema cannot say which it is in**, and fails as a dead one does, so the ask for a live connection is
  the route's: Snowflake's sets auto-commit on as it is, which its driver sends.
- **Every Snowflake integer is a decimal of 38 digits.** Such a column under an Integer's slot is read into 64 bits whole,
  for every database, a value past them its exact carrier.
- **Its driver is a Go library of 51 MB** and stays loaded for the life of the process. Its runtime leaves the JVM's
  signals to the JVM: null dereferences, full stacks and collections were tried with it loaded.

## Snowflake on the product path: what is left

1. **Who holds its credential**: the product opens no cloud connection by either driver. The design of 2026-12-14 leaves it
   to one of its own, with who is asking. The test is the host that holds one.
2. **A date past 2262 in a column of nanoseconds: open** (each of items 2, 4, 7 and 8 tracked alone, the user,
   2026-12-20: "lets track each independently"). `9999-12-31` is what an open row of a
   history table holds (lite writes `%latest` as `9999-12-31T00:00:00.0000`, legend-engine's sentinel), and `TIMESTAMP_NTZ`,
   what lite's own tables make, is of nine digits. JDBC's read answers it in JSON and CSV; Arrow refuses it in either read
   (S125: nanoseconds, an instant after 2261 refused by name); this route refuses the whole answer (the driver, on
   `nanoseconds_error_on_overflow`, fails the batch: `StatusInvalidData` from `getArrowTimestampFromTime`). No setting of
   the driver keeps both: its microsecond one cuts the digits past a microsecond (7 below), its default wraps. No timestamp
   a plan can cast to keeps both either: nine digits overflow, six cut. What does, measured: the column read as its text
   (`TO_VARCHAR(x, '...FF9')`) or as its count of nanoseconds (`DATE_PART(EPOCH_NANOSECOND, x)`, a `NUMBER(38,0)`), one
   native function a value, each cell then a carrier as JDBC's read makes it; each changes lite's SQL. **Not by lite's
   SQL:** a guard in Snowflake's dialect (each date-time an answer holds cast to `TIMESTAMP_NTZ(6)`, behind refusals by
   name of a digit past the microsecond and of a zoned value) was built, measured on the account and withdrawn on
   2026-12-20 (`e1a6a54019` to `403ab3d5b8`; the commit after them restores the code), the user, on lite's SQL changing
   for it: "nooo that seems wrong". Open, no choice made; a microsecond read of the driver's that refused what it would cut
   (7) would keep the year and every digit.
3. **A Decimal parameter: refused by name, the driver's to mend.** No cast in the plan keeps it: the plan does not know a
   parameter's scale, and `DECFLOAT`, which takes any, answers `1.50` as `1.5` and comes back as a struct no slot reads
   (measured). A text bound to a bare marker changes the value's type. The driver's binding (`binding.go`) has no case
   for a decimal; JDBC's driver binds one as `FIXED` with its text, which gosnowflake offers.
4. **A time or a date-time of a scale other than 0, 3, 6 or 9: refused by name, the driver's to mend.** The plan cannot
   cast it right: a store's column says `TIMESTAMP` and no scale, and planning reads no database. The driver's unit is the
   scale divided by three (`getArrowTimeUnit`), its count left unscaled, under every setting: a `TIMESTAMP_NTZ(4)` of
   2024 would read as 2510, a seven or eight-digit one's last digits would be dropped. The route refuses each such cell
   by the scale Snowflake writes in the field's metadata (`scale`).
5. ~~A pool closed as the server stops~~: done, as the process ends (above).
6. **Its library**, pinned for each platform and shipped.
7. **The driver's microsecond setting cuts with no signal: open, the driver's to mend.**
   `adbc.snowflake.sql.client_option.max_timestamp_precision=microseconds` moves a nine-digit column alone to
   microseconds (`getArrowTimeUnit`: `scale == 9`) and reads each value through `time.UnixMicro(val.UnixMicro())`
   (`getArrowTimestampFromTime`), dropping digits 7 to 9 with no error, which S181 forbids. Read from the driver's source
   (1.11.0, `record_reader.go`), not run. Its three settings are `nanoseconds` (wraps), `nanoseconds_error_on_overflow`
   (refuses past 2262, this route's) and `microseconds` (cuts); none refuses a digit it would cut.
8. **A zoned column under a date-time slot: refused by name, as before; nothing left.** The route reads Snowflake's
   type from each field's metadata (`logicalType`): a `TIMESTAMP_TZ` or `TIMESTAMP_LTZ` is a zoned date-time, which a
   `DateTime` slot refuses, on both drivers. No cast keeps it without choosing a zone: measured on the account
   (2026-12-20), Snowflake's cast to `TIMESTAMP_NTZ` drops a `TIMESTAMP_TZ`'s offset (`10:30 +05:00` answered `10:30`,
   the instant held being 05:30 UTC) and reads a `TIMESTAMP_LTZ` at the session's zone, which lite pins nowhere.

**What became of the conformer.** The Arrow data path's plan (2026-12-06, its row 6 and phase P3) proposed one check per
query of the answer's schema against each slot's Arrow type, relabelling and refusing by name, never converting a value, and
(row 8) a named cast in the plan's last projection where a database's Arrow type differs from the slot's. The serving path
replaced it on 2026-12-12, and no conformer class was built. Its check is `ArrowDecode`'s plan a column (each Arrow type
against the slot's, read whole or each cell its carrier, a type of the database's own refused by name), its labels the
writer's (`legend.type`, `legend.multiplicity`, `legend.slot`, `legend.precision`), its unit D20's. Row 8's cast was never
built. By its own rule it converts nothing, so it covers none of the driver's wrong values; a cast in the plan covers only
what the plan knows of a column, which is no scale, and of a date past 2262 only by giving up the timestamp (2 above).

## PostgreSQL on the product path: what is left

1. **Its parameter markers.** It takes `$1` where a plan writes `?`. Exec edits no SQL (the charter's A3), so the plan says
   where its markers are, or PostgreSQL's dialect writes `$n` once JDBC no longer reads it. Snowflake, Databricks, BigQuery,
   the MySQL family and Trino take `?`.
2. **The bound parameter's memory** (above): upstream's fix, or a limit ruled on.
3. **A timestamp's unit.** Arrow's is microseconds where JDBC's read fills nanoseconds: an answer's schema moves, which is
   the owner's to rule (D20, register S125).
4. **Its library**, pinned for each platform and shipped, as DuckDB's is.

## Measured

1,000,000 rows, PostgreSQL 16.15 on the same machine, macOS arm64, Java 25.0.4, by the spike that came before this branch
(`claude/arrow-any-database-spike`); the code here has not been timed.

| | JDBC | ADBC |
|---|---|---|
| same machine, decimals among the columns | 381 ms | 494 to 499 ms |
| same machine, no decimals | 302 ms | 181 ms |
| 1 ms round trip, fetch size 1,000 (today's) | 1,556 to 1,574 ms | 518 ms |
| 1 ms round trip, fetch size 10,000 | 492 ms | 518 ms |
| heap a row | 676 bytes | 78 bytes |

DuckDB: 19 ms by its own C interface, 26 ms through ADBC. So ADBC is chosen for one road to every database, for the heap
and for a later core in another language, not for speed on DuckDB. No cloud database, no other platform and no wide row was
measured. Snowflake was checked for its answers, its memory behind a slow reader and its stop, not for its speed.

## What it does not do

No credentials, no cloud database opened by the product, no driver downloaded by the product, no SQL changed, no JDBC connector moved but
DuckDB's. `//duckdb` stays, the warehouse's own.
