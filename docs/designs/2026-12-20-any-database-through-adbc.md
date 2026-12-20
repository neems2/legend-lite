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
2. **A date past 2262 in a column of nanoseconds: built, PROPOSED, awaiting the owner's ruling** (the user chose it,
   2026-12-20: "µs, refuse lost digits"). `9999-12-31` is what an open row of a history table holds (lite writes `%latest`
   as `9999-12-31T00:00:00.0000`, legend-engine's sentinel), and `TIMESTAMP_NTZ`, what lite's own tables make, is of nine
   digits, which the driver reads as a 64-bit count of nanoseconds: none past 2262. No driver setting keeps both the year
   and the digits (its microsecond one cuts digits 7 to 9 with no signal, its default wraps), and a millisecond unit
   gains no year over a microsecond one. So Snowflake's dialect holds each date-time the statement answers to the
   microsecond, behind a refusal by name of a value with a digit past it (`RootInstantsAsAnswered`, a root pass beside
   `RootNumericTypes`; the cast's reason `ANSWER`; the raise `ANSWER_FRACTION_NOT_KEPT`, S181's "refused, never cut"):
   `CAST(CASE WHEN NOT IS_TIMESTAMP_NTZ(TO_VARIANT(x)) THEN <raise> WHEN MOD(DATE_PART(NANOSECOND, CAST(x AS
   TIMESTAMP_NTZ)), 1000) <> 0 THEN <raise> ELSE x END AS TIMESTAMP_NTZ(6))` (a value held zoned or as a date refused
   first, `ANSWER_DATE_TIME_NOT_NAIVE`, below), on the
   query a statement answers alone (`answerPasses`, a hook beside the passes: an `INSERT ... SELECT`, a `MERGE`'s source
   and a `CREATE TABLE ... AS` keep every digit, a table made six-digit would cut a later write with no signal). A column of six digits
   is a count of microseconds, every year Snowflake holds, and a column of any scale reaches the driver as six, which it
   reads right (item 4's wrong values, for what a plan answers). Only the root: a date-time inside the statement keeps
   every digit. What it moves, for the ruling:
   - **D20** (the unit the column's own): Snowflake's answers are microseconds. Through ADBC the batch and Arrow's output
     are `timestamp[us]`; through JDBC the cells are carriers and Arrow's output stays `timestamp[ns]` (S125), until
     Snowflake's JDBC connector names the unit (`timestampUnit`), which needs its driver's `java.time` read measured.
   - **Answers on Snowflake, both drivers:** a date-time a query answers with a digit past the microsecond is refused,
     where JDBC's read answered it. A new difference from legend-engine, which reads Snowflake's at nine digits: a register
     row once ruled. Not measured: the Snowflake lanes (`run-cloud`), whose PCT and corpus answers may hold such digits.
   - **A zoned column under a date-time slot: refused, as before** (the user's choice, 2026-12-20: "Refuse zoned, as
     before"). A store column declared `Timestamp` that Snowflake holds as `TIMESTAMP_TZ` or `TIMESTAMP_LTZ` was refused
     by its type; the cast to `TIMESTAMP_NTZ(6)` alone would make it a wall-clock time (measured on the account:
     `10:30:00.123456 +05:00` as `TIMESTAMP_TZ` answered `10:30:00.123456` by both drivers, its offset dropped, the instant
     held being 05:30 UTC; as `TIMESTAMP_LTZ`, at the session's zone, UTC on that account, which lite pins nowhere). The
     plan knows no store column's physical type, so the value's is read row by row (`TO_VARIANT` keeps it): one held zoned
     is refused by name, `ANSWER_DATE_TIME_NOT_NAIVE`, never shifted between zones.
   - **A DATE under a date-time slot: refused with it.** `DATE_PART(NANOSECOND, <DATE>)` does not compile on Snowflake
     (measured, both drivers), so the nanoseconds are read through a cast to `TIMESTAMP_NTZ`; a date is no naive
     date-time and is refused as a zoned one is.
   - **What the guard reaches in lite's own SQL** (scanned 2026-12-20, every guarded value of both product-SQL sets,
     channel A and core, 155 in all): a store column (61), a cast to `TIMESTAMP_NTZ` (61), a CASE over them (14), a
     three-argument `CONVERT_TIMEZONE` (4, naive out), `MAX`/`MIN` over a column, a bound parameter cast to
     `TIMESTAMP_NTZ(9)`, and values built on a `TIMESTAMP '...'` literal or `TIMESTAMP_FROM_PARTS` (`DATEADD`,
     `greatest_ignore_nulls`). `NOW`, `FROM_EPOCH_*` and `DATE_AT_TIME` are written naive; `TIMEZONE` is lowered as a
     pair whose outer call is naive. None is zoned on an account of Snowflake's default `TIMESTAMP_TYPE_MAPPING`
     (`TIMESTAMP_NTZ`, the measured account's). Under another mapping a `TIMESTAMP '...'` literal and
     `TIMESTAMP_FROM_PARTS` take it, and their answers are now refused by name: spelling them `TIMESTAMP_NTZ` is a
     follow-up.
   - **The database judge's statements are answers too** (`DatabaseJudge`, `JudgePlans` render statements as a query
     is): a date-time a judge statement answers at its root is held and refused as any answer's, on Snowflake alone. No
     size pin of the judge's has a Snowflake row.
   - **A limit, and the cost (measured on the account, 2026-12-20, both drivers):** over 5,000 rows with a nanosecond in
     row 4,321, `ORDER BY K LIMIT 10` answers its 10 rows and `LIMIT 5000` is refused (`ANSWER_FRACTION_NOT_KEPT`): the
     guard ran on the rows the limit kept, on that plan (a projection's order against a limit is Snowflake's planner's,
     not a promise). A read of 200,000 rows, after a first warm round: 660-682 ms guarded against 681-792 ms cast only
     through JDBC, 649 ms against 513-648 ms through ADBC; no cost above the noise at that size.
   - **No driver setting changed:** the driver stays on `nanoseconds_error_on_overflow`, a column's cast doing the work,
     so a nine-digit column the pass does not reach (a person's statement, a zoned one) is refused past 2262, not cut.
   - **The refusal names no column:** its words name the database and the six digits (a raise names its site's operands,
     which a root pass writing after the labels would have to carry).
   - **Its SQL:** two refusals and three casts a date-time column at the root, on Snowflake alone (`SnowflakeDialectTest`),
     the value written three times and its type read row by row: the product-SQL baseline's Snowflake repeats and the
     cast-and-case census's Snowflake `answer` casts are re-pinned up, dated 2026-12-20, a rise for the ruling (the lean
     program is shrink-only; Snowflake's SQL +7.5% on channel A over main's, +1.9% on core, in the date functions and the
     history windows). The comparison is written in the render arm's text, as DuckDB's judge cast writes its own, so the
     equality census counts none (it counted the MIR form once; no pin moved).
   - **The live test** (`aDateTimeAPlanAnswersIsHeldToTheMicrosecond`) runs the dialect's statement with its raise sites
     through both drivers, over three temporary tables each session makes: `9999-12-31`, 1600, a `TIMESTAMP_NTZ(4)`, a
     NULL and 5,000 rows read alike; a nanosecond, every row's or one row's among 5,000, refused alike as
     `ANSWER_FRACTION_NOT_KEPT`; a `TIMESTAMP_TZ`, a `TIMESTAMP_LTZ` and a `DATE` refused alike as
     `ANSWER_DATE_TIME_NOT_NAIVE`; a bound date-time, written and bound three times, read alike at six digits and refused
     alike at nine. Run on the account, 2026-12-20 (at e9255b5902): the class's 11 tests green on both
     drivers.
3. **A Decimal parameter: refused by name, the driver's to mend.** No cast in the plan keeps it: the plan does not know a
   parameter's scale, and `DECFLOAT`, which takes any, answers `1.50` as `1.5` and comes back as a struct no slot reads
   (measured). A text bound to a bare marker changes the value's type. The driver's binding (`binding.go`) has no case
   for a decimal; JDBC's driver binds one as `FIXED` with its text, which gosnowflake offers.
4. **A time or a date-time of a scale other than 0, 3, 6 or 9: the driver's to mend.** Its unit is the scale divided
   by three (`getArrowTimeUnit`), its count left unscaled. A date-time a plan answers reaches it as six digits (2 above);
   one a statement of a person's own reads (a star over raw SQL), and a time, is refused by name.
5. ~~A pool closed as the server stops~~: done, as the process ends (above).
6. **Its library**, pinned for each platform and shipped.

**What became of the conformer.** The Arrow data path's plan (2026-12-06, its row 6 and phase P3) proposed one check per
query of the answer's schema against each slot's Arrow type, relabelling and refusing by name, never converting a value, and
(row 8) a named cast in the plan's last projection where a database's Arrow type differs from the slot's. The serving path
replaced it on 2026-12-12, and no conformer class was built. Its check is `ArrowDecode`'s plan a column (each Arrow type
against the slot's, read whole or each cell its carrier, a type of the database's own refused by name), its labels the
writer's (`legend.type`, `legend.multiplicity`, `legend.slot`, `legend.precision`), its unit D20's. Row 8's cast was never
built. By its own rule it converts nothing, so it covers none of the driver's wrong values; a cast in the plan covers only
what the plan knows of a column, which is no scale: a cast to one type whatever the scale, behind a guard, is what 2 above
builds.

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
