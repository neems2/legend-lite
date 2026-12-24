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
| The pool | kept `java.sql.Connection`, so a database read another way could not be pooled; since 2026-12-23 exec's pool keeps things of any kind (below) |
| `DatabaseConnector` | facts of a database and facts of its JDBC driver in one interface |

What stands above it is right and is kept: one batch (`result.Batch`), the writers on it, exec's pool, the one wait, the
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
exec.AdbcSessions.Link a connection as exec's pool keeps one, a kind of its own (CONNECTIONS), the same for every database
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

Its driver speaks ADBC 1.1.0 and has a statement's cancel and its schema without a run: one that leaves out a function the
binding calls is refused by name as it loads (`AdbcDriver.load`).

`AdbcConnectorDuckDbTest` holds that this is all: a stand-in server of those lines gets its pool, one setup a connection,
one shared database, its transaction rolled back as it is given back, and a dead connection replaced.

| Database | Dialect | What is left |
|---|---|---|
| DuckDB | yes | read through ADBC on this branch; one limit of its driver, an interval of more than 292 years of time (below) |
| PostgreSQL | yes | proven by a test of the lanes (`PostgresAdbcTest`), not on the product path: see below |
| Snowflake | yes | proven by hand on a real account (`SnowflakeAdbcTest`), not on the product path: see below |
| Databricks | yes | compared by hand on a real account (`DatabricksAdbcTest`), not on the product path: see below |
| BigQuery | yes | the connector and route, checked on an account as Snowflake's are; then what Snowflake waits for |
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
- **DuckDB's driver wraps a long interval, and says nothing.** DuckDB counts an interval's time in microseconds and Arrow
  in nanoseconds, and the driver multiplies without looking: past 292 years of time (`INTERVAL 3000000 HOUR`) 64 bits
  wrap. The reader it replaces took the microseconds. The route refuses such a cell by name, since a true value divides by
  1,000 and a wrapped one does not (`JdbcDecodeDuckDbTest`). **What it cannot see:** a wrap of 125 times 2^64 divides by
  1,000 too, so a time within 292 years of about 73,068 years, or of two, three or four times that, is still answered
  wrong (`INTERVAL 640511947 HOUR` as `-00:00:13.693952`). Months and days are counts of their own and never wrap, so two
  timestamps' difference meets none of it (the same test). Asked of DuckDB 2.0.1 directly, the export is `-13693952000`
  nanoseconds, the bits of a true `-00:00:13.693952`, whatever its settings: no reader can tell them apart, so what is left is
  to accept it, to refuse every interval that holds a time, or DuckDB's own fix, by failing. The owner's; the test holds the wrong
  answer by name until then, and fails the day the driver is mended.
- **DuckDB's driver refuses a chunk of more than 2 GiB of one column's text** unless it is asked for 64-bit places
  (`arrow_large_buffer_size`), so every DuckDB database lite opens asks for them. 1,200 rows of 2,000,000 letters were read so by
  hand, and refused without it.
- **DuckDB's driver reads the rest of an open answer into memory** when another statement is sent on its connection, or the
  connection is released. The binding refuses the first by name and closes the answer before the second.
- **DuckDB's ADBC driver opens a file anew each time it is asked**, and two engines on one file in one process are not kept
  apart by DuckDB's lock. `AdbcDatabases` shares one engine a file.
- **DuckDB's driver begins no transaction right after it is asked its schema**, and says nothing: that question's own is left
  open until the next statement, so auto-commit off finds one and begins none, and what follows commits itself. The pool asks it
  of each connection it opens. The product keeps no DuckDB in that pool, only a test's stand-in; a new database's pooled
  connection should be shown to roll back its first transaction, as PostgreSQL's is
  (`PostgresAdbcTest.aSnapshotLeavesItsConnectionAsItWas`).
- **PostgreSQL's driver sends nothing when auto-commit changes**, so a pool cannot ask whether a connection is alive that
  way. It asks the current schema, which both drivers tried send to the database. A driver that offers no such answer is
  refused by name as its first pooled connection opens. How long the ask may take is the driver's own: JDBC's was bounded at
  one second, this one is not.
- **PostgreSQL's driver reads a whole answer before its first row where the statement binds a parameter**: about 227 MB
  more memory for 1,000,000 rows, in one array.

- **Snowflake's driver answers wrong date-times, and says nothing.** Found on a real account with the driver's 1.11.0:
  - It gives a time or a date-time the unit of its scale divided by three and hands on the count unscaled.
    `'2024-01-02 10:30:00.123456789'::TIMESTAMP_NTZ(4)` is answered as `2510-01-14 09:00:01.234`; a scale of 1, 2, 4, 5
    and 7 is wrong so, a scale of 8 loses two digits, and a `TIMESTAMP_TZ(3)` is a year past 50,000; scales 0, 3, 6 and 9
    are right.
  - By default a `TIMESTAMP_NTZ(9)`, Snowflake's usual column, outside 1677 to 2262 overflows 64 bits of nanoseconds.
  - Its v1.17.0 (its new home, `adbc-drivers/snowflake`; date-times mended from v1.14.0, its #196) reads every scale
    right, and the route now takes that one, in microseconds (below, items 2, 4 and 7). A time of an odd scale is wrong
    in it still.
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
  it idle. Now exec's pool registers one shutdown hook at its first connection: every idle connection is closed, and one given
  back after it is closed, not kept. A lent one is never closed under its request (an ADBC connection released under the stream
  it reads is not safe); a SIGKILL runs no hook (`CommonsConnectionPoolTest.atTheEndEveryIdleConnectionIsClosed_aLentOneAsItComesBack`).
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

## With exec's pool (2026-12-23)

`main` has Commons Pool in exec since that day (`2026-12-20-commons-pool.md`, #412, and #475 for its (n)), in the keeper's
place. It holds things of any kind and knows no JDBC, so it takes work away from this design: `exec.Link` and this branch's
changes to the keeper are gone, and a server database's JDBC road is `main`'s, unchanged. ADBC is one kind of thing kept
(`AdbcSessions.CONNECTIONS`), the same for every database, and its rules are the pool's. What they ask of a database read
through ADBC, by the letters of that page, each PROPOSED:

| The pool's rule | What it asks here | Where it stands |
|---|---|---|
| A connection is lent, set up once, asked if it is alive, let go when old | nothing of a new database but the route's question | done, for all |
| (g) requests share a file, and one that reads changes nothing | a connection whose every transaction is `READ ONLY`. ADBC names an option for it (`adbc.connection.readonly`); DuckDB's library lists it nowhere, nor do the other three drivers. So the binding begins and ends such a connection's transactions by SQL's own statements, as `//duckdb` does, and leaves the driver's auto-commit alone, which would begin one that writes | done: `AdbcDatabase.connect(true)`. The statements are SQL's and name no database, but no plan holds them: the charter's A3, the owner's to rule |
| (g) a session goes on when the pool lets go of its file | the process's one engine on the file held by each session, not by the pool alone: DuckDB's driver would open a second one | done: `AdbcDatabases.Hold.again` |
| (l) a write refused for a clash is run again | to know a clash. DuckDB's driver gives a clash no status or SQLSTATE of its own, so it is read from the message, by the list `//duckdb` reads | done: `AdbcRoute.clashed`, no by default |
| (m) every wait has a bound | ADBC has no call that bounds a read on an open connection, where JDBC has `setNetworkTimeout`. Each connector gives its driver's own, as options it opens with | PostgreSQL's below; Snowflake's (`login_timeout`, `request_timeout`, `client_timeout` under `adbc.snowflake.sql.client_option`) and Databricks' to be set and tried on an account |
| (n) a dead network is found by a keepalive | the same: the driver's own options | the same |
| Nothing | the pool's connections closed as the process ends, which it does not do. A cloud's session outlives its process | done, for both roads (below) |

**PostgreSQL's bounds.** Its driver is libpq, which takes them in the URL (`connect_timeout`, `keepalives_idle`,
`keepalives_interval`, `keepalives_count`), and its test's connector gives it `main`'s. Its open ends by that
bound on a server that never answers (`PostgresAdbcTest.itsOpenEndsOnAServerThatNeverAnswers`). A connection lost under its query is told as the environment's failure: libpq gives it no
SQLSTATE, and the driver gives it ADBC's status for input and output, which is now read (`AdbcException.unreached`).

**What nothing bounds yet:** a read on a network that lost its server and closes nothing. JDBC's fails 10 seconds past the
run's deadline (`setNetworkTimeout`). This driver's was still waiting after 40 seconds, its run stopped, since a cancel
crosses the same network. Where packets are dropped the keepalive ends it, about 40 seconds after the last byte; where
something still answers TCP (a proxy, a server that hangs), nothing does, and the request keeps its place in the pool. The
cancel is a native call on a virtual thread, which holds that thread's carrier for as long as it waits. Both are to be
settled before PostgreSQL's connector is switched: the bound is the driver's to offer, the thread is lite's to change.

**Still JDBC's alone**, and part of what each cloud waits for: the sign-in a request brings (`DatabaseConnector.signsIn`, JDBC
properties), and Snowflake's loads, which send a file by its JDBC driver's own call (`SnowflakeCells`).

## One set of queries, one answer (2026-12-23)

Each driver's Arrow has its own habits: an integer as an int64 or a decimal of 38 digits, a timestamp in micro- or
nanoseconds, of a zone or none, a text with offsets of 32 bits or 64. `SameOnEveryDatabase` holds what is left of them after
the reader to one answer: 45 queries, 40 over the same six rows (the smallest and largest of each type, nulls, no rows, the
years 1 and 9999, a surrogate pair) and 5 over none, each planned by lite for the database asked, its columns, slots, units,
kinds of cell and rows compared with the answer written beside it. The Arrow streams of the first 35 were compared with
pyarrow too, once. The last 10, of the rarer kinds of column (a time, a partial date, an enumeration, a pair, a map, variants, a
list, an instance, values of mixed types), are **not yet asked of Snowflake or Databricks**: what their tests hold of those
is a prediction.

| Asked | Same | Otherwise |
|---|---|---|
| DuckDB, ADBC | 42 of 45 | a Float of 301 digits as text; the words of an INTEGER overflow; a date-time in a variant |
| PostgreSQL, ADBC | 43 | the words of that overflow; the order of a variant's keys |
| PostgreSQL, JDBC | 43 | the same, its timestamps in microseconds since this branch |
| Snowflake, ADBC | 34 of the first 35 | an average's digits |
| Databricks, ADBC | 33 of the first 35 | an average's digits; a sum of BIGINTs past 64 bits, an error. Its first run found its timestamps' unit wrong in 8 queries; fixed, and asked again the same day |
| H2, JDBC | 40 | that overflow; a map, which lite's SQL writes with a function H2 has not (`map_from_entries`); an average of 12 digits; a Decimal times a Float in decimals; a length in UTF-16 units (S439) |

No difference left is a driver's. Two are lite's SQL on a database, which its JDBC road sends too, and are not this design's to
change:

- **An average is a decimal's on Databricks and Snowflake.** Lite writes legend-engine's `avg(1.0 * x)`, and `1.0` is a
  `DECIMAL(2,1)` there: the average of 3, 5 and 6 is `4.66667` on Databricks and `4.6666667` on Snowflake before it is cast
  to a DOUBLE, where the others say `4.666666666666667`.
- **A sum of BIGINTs is a BIGINT on Databricks**, and fails past 64 bits where the others widen it.

**A column's header is the plan's.** Its Arrow field (the type, and Pure's type, slot, precision and multiplicity as metadata)
comes from the plan's column; a run adds a timestamp's unit alone, and types a raw SQL grid's columns, which are as the database
reports them. So headers were compared by planning too, 331 queries for eleven databases, every kind of column `ArrowWriter` has
among them: 282 plan on at least one, and 273 of those give one header wherever they plan. The other 9 hold a Float literal where
its type shows (`if(c, |1, |2.5)`, `coalesce(2.5)`, `pair(1, 2.5)`): a DECIMAL on Snowflake, BigQuery and ClickHouse, a DOUBLE
elsewhere, as S20 records until their lanes measure it.

**H2 is read by its JDBC driver, its timestamps in microseconds.** Neither Arrow's list of ADBC
drivers nor the ADBC driver foundry's has one for H2, which is a Java library. Two bridges of Arrow's go from JDBC to Arrow, both
in Java and over `arrow-vector`: `arrow-jdbc`, and `adbc-driver-jdbc` on top of it, which is no C library, so `//adbc` cannot
load it. Both read a timestamp by `getTime()`, whole milliseconds, by default; the second's settings are fixed. So H2 stays with
`JdbcDecode`.

Its connector names microseconds for every `TIMESTAMP`, as PostgreSQL's does. **PROPOSED, a departure from D20** (the unit is the
column's own; the contributor's choice, 2026-12-24): H2 has columns of nine digits, `TIMESTAMP(9)`, and gives that type to every
timestamp literal, to a `#TDS` column and to what `dateadd` answers. In their own nanoseconds, `%9999-12-31T00:00:00` written in a
query was refused as Arrow. In microseconds it is answered, and what is refused is a cell with a digit finer than one, by name:
such a cell was answered as Arrow before, and is still answered as JSON with all nine digits. No digit is cut.

**A variant is its JSON text**, a `utf8` column on every database, with `legend.type` saying Variant. A missing key is a null; a
JSON null is the text `null`. Lite drops the space between tokens; the text is otherwise the database's, so equal documents may
differ as text:

- PostgreSQL's `jsonb` orders the keys, and writes `1e3` as `1000`; H2 writes it `1E3`.
- DuckDB writes `1.50D->toVariant()` as `1.5`, and `2.50` read out of a document as `2.5`; H2 and PostgreSQL keep the zero.
- DuckDB writes a date-time with a space for the `T`.

Snowflake and Databricks store a parsed variant too, so the two variants among the last 10 queries are the likeliest to differ
there.

Four gaps found on the way are lite's, not this design's:

- **A list of numbers has no Arrow:** refused on DuckDB and H2, on `main` too, and on PostgreSQL by either driver,
  `RowDecode.element` typing the element as the list.
- **`newMap(...)->toVariant()` is an object on DuckDB** (`{"b":1,"a":2}`) **and a list of entries on PostgreSQL**
  (`[{"key":"b","value":1},...]`), by lite's SQL there.
- **A time literal is sent to Databricks** (`TIME '10:30:00.123'`), whose dialect says it has no such type; what its server
  answers is not yet known.
- **A `#TDS` column annotated `Decimal` is typed `DECIMAL(38,0)`** (`TdsChecker.annotatedType`): PostgreSQL's cast to it rounds
  `1.25` to `1`, silently; DuckDB and H2 answer `1.25` as JSON and refuse it as Arrow, on `main` too.

## Snowflake on the product path: what is left

1. **Who holds its credential**: the product opens no cloud connection by either driver. The design of 2026-12-14 leaves it
   to one of its own, with who is asking. The test is the host that holds one.
2. **A date past 2262 in a column of nanoseconds: read, in microseconds; PROPOSED, awaiting the owner's ruling on S181**
   (the contributor's choice, 2026-12-20, no nanoseconds supported on this route). `9999-12-31` is what an open row of a
   history table holds (lite writes `%latest` as `9999-12-31T00:00:00.0000`, legend-engine's sentinel), and `TIMESTAMP_NTZ`,
   what lite's own tables make, is of nine digits: 64 bits of nanoseconds end in 2262, of microseconds past every year
   Snowflake holds. The connection is opened with `max_timestamp_precision=microseconds` (7 below for what it cuts); no SQL
   of lite's changes. Measured on the account with v1.17.0: `9999-12-31 23:59:59.123456789` answered `.123456`, 1600 and
   1969 alike, against Snowflake's own cast to six digits read through JDBC. JDBC's read keeps the nine digits, so the two
   routes differ past the sixth. `//core:snowflake_adbc_test` on the account with v1.17.0 (macOS arm64, 2026-12-20, at
   `e0ec3c4741`): its 11 tests green. A guard in Snowflake's dialect was built and withdrawn the same day (`e1a6a54019` to
   `403ab3d5b8`): lite's SQL does not change for a driver's limit.
3. **A Decimal parameter: refused by name, the driver's to mend.** Its v1.17.0 takes one, and binds it as a text
   (`binding.go`, a `sql.NullString`), where JDBC's driver binds a number. Measured on the account (2026-12-20, twelve
   statements over six values, to 38 digits): beside a number (a column, a constant, `COALESCE`, a `CASE`) the server
   reads the text exactly and both drivers answer alike. With none beside it they differ: `?` alone is a `VARCHAR`, and
   `? + ?` is a Float's sum, `2.46913578024691e+19` where JDBC's is `24691357802469135780.246913578024691356`. The route
   is given a value and not where it stands, so it can bind none. Bound as a Float, one loses its digits everywhere. No
   cast in the plan keeps it: the plan does not know a parameter's scale, and `DECFLOAT`, which takes any, comes back as a
   struct no slot reads (measured). What mends it is the driver binding one as `FIXED` with its text, as JDBC's does.
4. **A time of a scale other than 0, 3, 6 or 9: refused by name, the driver's to mend.** Its unit is the scale divided by
   three, its count left unscaled (`adbc-drivers/snowflake#255`, open), and a `TIME(5)` fails in the driver itself. The
   route refuses each such cell by the scale Snowflake writes in the field's metadata (`scale`). **A date-time of any
   scale is read right** by the driver's v1.14.0 and later (measured with v1.17.0, scales 0 to 9). An older one is not told
   apart by its schema under microseconds, and reads a scale of 1, 4 or 7 ten times too far, of 2 or 5 a hundred: **the
   library shipped (6) is v1.14.0 or later**, which nothing checks yet.
5. ~~A pool closed as the server stops~~: done, as the process ends (above).
6. **Its library**, pinned for each platform and shipped.
7. **The microsecond setting cuts digits 7 to 9 with no signal: accepted here, PROPOSED (2).** S181 says refused, never
   cut, and is the owner's to amend for this route. Nothing on this side sees the cut: the schema says the column's scale,
   not whether a value has the digits. Snowflake still filters, joins and groups by all nine, so two groups can print
   alike, and a value read and sent back as a parameter need not equal its own row. Not with the driver's 1.11.0: a
   nine-digit column sent as one 64-bit count is relabelled there and not divided (`adbc-drivers/snowflake#135`, 2017 read
   as 49704; from its source). The account sent such columns as the pair each time it was looked at.
8. **A zoned column under a date-time slot: refused by name, as before; nothing left.** The route reads Snowflake's
   type from each field's metadata (`logicalType`): a `TIMESTAMP_TZ` or `TIMESTAMP_LTZ` is a zoned date-time, which a
   `DateTime` slot refuses, on both drivers. No cast keeps it without choosing a zone: measured on the account
   (2026-12-20), Snowflake's cast to `TIMESTAMP_NTZ` drops a `TIMESTAMP_TZ`'s offset (`10:30 +05:00` answered `10:30`,
   the instant held being 05:30 UTC) and reads a `TIMESTAMP_LTZ` at the session's zone, which lite pins nowhere.

**Decimal results: right, arithmetic included.** Measured on the account (2026-12-20, v1.17.0): 30 statements lite plans over
Decimal columns (`+`, `-`, `*`, `/`, `divide`, `round`, `abs`, `sum`, `average`, `max`, a filter on a product; to 38 digits,
nulls among them) answer alike through both drivers, each cell, and the four that fail fail in the same words. A constant is
written in the statement and not bound, so 3 does not reach it. Two limits of a product are the statement's, met by JDBC
today, and no driver's:

9. **A product of two Decimals of 18 digits or fewer fails past 18 digits: lite's own cast, open.** `SqlTyping.decimalArith`
   types one as DuckDB does (`DECIMAL(18,3) * DECIMAL(10,2)` is `DECIMAL(18,5)`), and `RootNumericTypes` casts the root to
   it. DuckDB fails there itself; Snowflake holds the product (`NUMBER(28,5)`) and fails at the cast: `Number out of
   representable range`, at 10^14, where 9,999,999,899,000.00001 passes. A sum past 10^15 of two `DECIMAL(18,3)` fails so
   too. Under a `sum` or in a filter no such cast is written, and both answer.
10. **A product of more than twelve decimals loses the rest with no signal: Snowflake's own rule, open.** It keeps
   `min(s1 + s2, max(s1, s2, 12))` decimals. `1.1234567891` squared as `DECIMAL(38,10)` is `1.26215515697488187881`; the
   column lite types `DECIMAL(38,20)` answers `1.26215515697500000000`, and `0.0000000001` squared answers zero. No row of
   the register says so.

**What became of the conformer.** The Arrow data path's plan (2026-12-06, its row 6 and phase P3) proposed one check per
query of the answer's schema against each slot's Arrow type, relabelling and refusing by name, never converting a value, and
(row 8) a named cast in the plan's last projection where a database's Arrow type differs from the slot's. The serving path
replaced it on 2026-12-12, and no conformer class was built. Its check is `ArrowDecode`'s plan a column (each Arrow type
against the slot's, read whole or each cell its carrier, a type of the database's own refused by name), its labels the
writer's (`legend.type`, `legend.multiplicity`, `legend.slot`, `legend.precision`), its unit D20's. Row 8's cast was never
built. By its own rule it converts nothing, so it covers none of the driver's wrong values; a cast in the plan covers only
what the plan knows of a column, which is no scale, and of a date past 2262 only by giving up the timestamp (2 above).

## PostgreSQL on the product path: what is left

Its connector is still JDBC's. The route is in its test (`PostgresAdbcTest`), in the lanes since 2026-12-21. That day its test
lanes were made to follow the connector (7 below), and the connector was switched once on a developer's machine, with no
change kept: every lane's sessions read through ADBC, each lane told to be so by failing when the library was withheld.

- **Whole, 20 of 21:** SQL parity (every check of a write among them), cypher parity, IQ parity, the SQL island, the `#TS`
  island, its replay, its documents and its moving averages, the store's writes, the delivery matrix, the Pure meanings, the
  instance extremes, a to-one relation, a window read through a list, the is-numeric probe, and PCT's five suites. Two of
  these failed at first, PCT's relation suite on its 10 dynamic pivots and its essential suite on 6 of a map's functions: 8 and
  9 below, both mended that day.
- **One answer moves:** a Decimal parameter's last zeros (2 below), at one of the five tests of the server's arm.
- **Not in the try:** the pool's own test, 10 of whose tests reach the JDBC connection beneath a session, and the ADBC route's,
  whose JDBC side is opened through the connector, both rewritten when it is switched; the data loads' test, which opens no
  session; `data_source_servers_test`, which runs on Linux alone; and the tools run by hand, the corpus on
  PostgreSQL among them.

1. **Its parameter markers: settled in the route (PROPOSED).** Its driver takes `$1` where a plan writes `?`, and the
   route numbers them (`AdbcRoute.marked`), as PostgreSQL's JDBC driver does inside itself: the marker alone, never one in a
   string, a quoted name or a comment, and a statement that marks more or fewer than its plan binds is refused. The charter's
   A3 says exec sends a plan's text and does three things more; this would be a fourth, so it is the owner's to rule. The
   other way is a dialect that writes `$n`, which the JDBC driver does not read. Snowflake, Databricks, BigQuery, the MySQL
   family and Trino take `?`. Every kind of parameter a plan binds, its nulls and its lists answer as through JDBC, but for 2.
2. **A Decimal parameter's trailing zeros are lost.** `1.50` arrives as `1.5`: equal in every comparison and sum, but its
   text is another, in a cell and in `toString()`, where JDBC says `1.50`. The driver writes a numeric's display
   scale without them (`copy/writer.h`, release 25), and binds no other Arrow type as a numeric. So it is the driver's to
   fix, or such a value is refused, or the difference is ruled on. Not ruled.
3. **What the route adds besides:** a null is sent as the kind its plan gives it, since `$1 IS NULL` tells the server none; a
   change that counts no row (`DROP TABLE`) is 0, where the driver says "unknown"; a failure is told in the server's words,
   without the driver's own and the whole statement, which it puts around them.
4. **The bound parameter's memory** (above): upstream's fix, or a limit ruled on.
5. **A timestamp's unit: nothing left.** PostgreSQL holds microseconds. Its connector now says so for JDBC's read too
   (`DatabaseConnector.timestampUnit()`), so either road answers `timestamp[us]` and the years 1 and 9999, which JDBC's
   nanoseconds refused in Arrow. That moves the schema of the product's Arrow answers from PostgreSQL today, by D20's own
   rule; PROPOSED, for the owner to see.
6. **Its library: pinned for the tests (2026-12-21), not shipped.** `tools/adbc/drivers.bzl` holds each driver's archive by
   its hash, and `@adbc_drivers//:postgresql` is this platform's library, given to the one test that reads through it:
   `adbc-driver-postgresql` 1.13.0, from PyPI, for macOS, Linux and Windows, each on x86-64 and Arm. Windows on Arm has no
   test, since no embedded PostgreSQL is pinned for it. Each platform's file is fetched and holds the entry point; the test
   has run on macOS on Arm alone. A pull request runs it on Linux on x86-64; Linux on Arm, macOS and Windows run it in the
   nightly, or under the label `run-platforms`. What shipping it asks: the file beside the product's jar, as DuckDB's is,
   and its notices, since libpq and OpenSSL are linked into it (`THIRD_PARTY_NOTICES.md`).
7. **The tests' sessions: they follow the connector (2026-12-21).** A server's test backend asks its connector: read by JDBC, as
   today, its sessions are over the JDBC connection it opens, as they were; read through ADBC, every session a lane holds is the
   connector's own (`ServerBackend.connected`), never a pool's, and what a test does on one is every ADBC database's
   (`AdbcTestSessions`, DuckDB's too). PostgreSQL's referee and upstream's fixture stay its JDBC driver's, on a connection
   of their own then. Another server's backend adds how its URL names who connects (`ServerBackend.asLauncher`).
8. **A snapshot's isolation level: the plan's own statement (2026-12-21; PROPOSED, awaiting the owner's ruling).** A dynamic
   pivot reads its keys and then its rows in one snapshot, which on PostgreSQL is `REPEATABLE READ`.
   - **What is sent:** `SET TRANSACTION ISOLATION LEVEL REPEATABLE READ`, first in the pivot's transaction. PostgreSQL ends it
     with that transaction, committed or rolled back, so the session's own level is never changed and nothing is set back: the
     pool lends the same connection again, and a level its caller set is kept.
   - **Who says it:** the dialect, with the kind of snapshot it already says (`SqlDialect.keysSnapshot`). The plan's keyed
     result carries it (`snapshotStatement`, plan JSON v66), and `AdbcStatements.inSnapshot` sends it if there is one. Exec
     names no database. The text is the plan's own, sent as written; the charter's A3 does not list it, and is not edited here.
   - **Another database** says no snapshot (`NONE`), that any transaction is one (`TRANSACTION`), or its own statement. One that
     sets a level for a session alone is refused by name through ADBC, before anything is sent: H2, MariaDB and MySQL as their
     dialects stand, all read by JDBC today.
   - **Proven** by a planned pivot run through ADBC while another session commits a new city and a new year between its two
     reads: neither is in the answer, and without the statement the city is
     (`PostgresAdbcTest.aDynamicPivotsTwoReadsSeeOneState`).
   - **Why not ADBC's option** (`adbc.connection.transaction.isolation_level`), as first built that day: PostgreSQL's driver
     sets the session's level by it, answers no question about what it was, and calls `READ COMMITTED` its default whatever its
     server's is. A pooled connection had to be closed after each pivot, and a kept session was left at that level.
   - **JDBC is as it was:** its driver reads the level, sets the session's and puts it back.
9. **A map: read from its entries (2026-12-21).** PostgreSQL's dialect carries one as a `jsonb[]`, which the reader took from a
   JDBC array alone. It takes a map's entries from any list it reads, and a (key, value) entry from any struct
   (`JdbcDecode.map`).

## Databricks on the product path: what is left

Measured on a SQL warehouse (2026-12-20) with `adbc-drivers/databricks` `go/v0.5.0`, which calls itself an early version, each
case asked through Databricks' JDBC driver (3.4.3) too: 110 cases, and it passes whole on the account (10 of 10). A difference
known is held with both its answers, but for the last two under "Not alike", which it sets apart before it compares. It
makes and changes no table; it sets its own session's zone, ANSI mode and time limit.

- **Alike:** every cell but a date in a list (below): whole numbers past 64 bits, decimals, floats and a NaN, text, dates,
  date-times from year 1 to 9999, zoned and not, variants, lists, their nulls, and an answer of no row. Eight statements lite
  plans over Decimal columns and dates, with no parameter; a date's, a date-time's, a text's and a number's parameter; each
  failure's SQLSTATE and the server's words, and lite's own raise. A million rows whole.
- **Better than JDBC:** it binds a Decimal, exact, with its own digits and scale (`1.50` is `decimal(3,2)`, its text `1.50`), and
  a Boolean. Databricks' JDBC driver refuses both as lite binds them, so a plan with such a parameter fails on it today. A date
  in a list is a date, where the JDBC driver's array holds a count of days (`19723`) and lite's reader hands it on.
- **Not alike:** a map is reported as a map, which a raw grid refuses by name, where JDBC reports a `VARCHAR`. A column says it
  holds no null where the server says so, where JDBC says every column may: a raw grid's column is then `[1]`, not `[0..1]`. A
  failure is told in the server's words alone, where JDBC's puts the statement, its id and a code around them.
- **A date-time is read by the rule there is:** Databricks' `TIMESTAMP` comes as an instant, its zone `UTC`, and a `DateTime` slot
  reads its wall clock at UTC. That is JDBC's answer because the session's zone is UTC, which lite's own setup sets; the reader
  does not check the zone the column names. It keeps microseconds, and the dialect refuses a finer value already (S181). Its
  column's unit was lost on the way for having a zone, and Arrow then refused the years 1 and 9999: fixed in the reader,
  for every database, and asked of the account again (2026-12-23): green.
- **A stop** ends the statement in its client at once (3.0 s after it was sent, the stop being asked at 3 s) and its connection
  serves the next. That the server stopped too was not seen.

1. **A list parameter is refused by name.** Its driver binds none.
2. **No transaction.** Its driver refuses auto-commit off, and offers no commit and no rollback. The connector has to say so
   (`takesTransactions`), as ClickHouse's does; through JDBC it says yes today.
3. **Whether a pooled connection is alive.** The route's question, its current schema, reaches the server (148 ms), but only
   while no schema is given as an option: given one, the driver answers from the option, and a dead connection reads as alive.
4. **Its telemetry.** Its Go client sends some unless told not to, a flag on Databricks' side deciding, and the driver has no
   option for it: only a connection URI says `enableTelemetry=false`, and that URI holds the token too.
5. **Describing a statement without running it** is not in its source, and was not tried. No product code asks it of a session
   (the warehouse asks its own DuckDB); the tests' `Fixture.texts` does.
6. **Not measured:** a change and its count, its pool, a killed connection, its memory behind a slow reader.
7. **Its library**, pinned and shipped for each platform (13 to 16 MB each, Apache-2.0). None is published for macOS on Intel, which
   lite ships for. And, as for Snowflake, who holds its credential.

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
Databricks: a million rows of 72 bytes in 14.4 and 16.3 s through ADBC, 16.2 and 19.5 s through JDBC, from a desk over the internet:
the network's time, not a comparison of the two.

## What it does not do

No credentials, no cloud database opened by the product, no driver shipped with the product or downloaded by it (the build
downloads PostgreSQL's for its test), no SQL changed, no JDBC connector moved but DuckDB's. `//duckdb` stays, the
warehouse's own.
