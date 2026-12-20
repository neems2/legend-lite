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
   one rule: a numeric arrives as text.
4. A dialect, where it has none.

`AdbcConnectorDuckDbTest` holds that this is all: a stand-in server of those lines gets its pool, one setup a connection,
one shared database, its transaction rolled back as it is given back, and a dead connection replaced.

| Database | Dialect | What is left |
|---|---|---|
| DuckDB | yes | nothing: read through ADBC on this branch |
| PostgreSQL | yes | proven by hand (`PostgresAdbcTest`), not on the product path: see below |
| Snowflake, Databricks, BigQuery | yes | the driver pinned, the connector opened, and a source of credentials, which lite has none of (`Sessions.openingFor` refuses a connection whose authentication carries one) |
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
measured.

## What it does not do

No credentials, no cloud database opened, no driver downloaded by the product, no SQL changed, no JDBC connector moved but
DuckDB's. `//duckdb` stays, the warehouse's own.
