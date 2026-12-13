# A server database's connections kept between requests, each given back as a fresh one's (2026-12-13)

Not yet signed off.

This page is step 6's last part in the serving path's design (`docs/designs/2026-12-11-serving-path.md`, signed off
2026-12-12): "A server database's connections are reused last, once a measured connect cost says so." It needs its
own sign-off for two reasons. The plan gains a field: the signed-off page says "no change to the plan ... but where
the user rules one". And exec sends one more kind of declared statement: the charter's A3 lists the allowed kinds,
and "nothing else is allowed".

## The problem
Every request to a server database opens a connection and closes it. PostgreSQL 16 with a SCRAM password login
(`docs/records/serving-path-2026-12-11/results/26-connect-cost.txt`, median of 30):

| | open + `SELECT 1` + close | `SELECT 1` on an open connection |
|---|---|---|
| on this machine | 5.54 ms | 0.09 ms |
| at a 10 ms round trip | 56.2 ms (5.1 round trips) | 10.5 ms (1.0) |
| with TLS, at a 10 ms round trip | 80.9 ms (7.0 round trips) | 10.4 ms (1.0) |

So at a 10 ms round trip, opening the connection costs five round trips, four of them more than the query itself.
Asking whether a kept connection is alive (`isValid`) takes 0.06 ms, and `DISCARD ALL` takes 0.06 ms.

A pool brings two dangers.
- **A connection given back carries the last request's state** to the next one: its settings, its temporary tables,
  its prepared statements. The trial (results/29, case E) found HikariCP 7.0.2 lends one on with the last request's
  `statement_timeout` and its temporary table. HikariCP resets only six JDBC properties: read-only, autocommit,
  isolation, catalog, schema and network timeout.
- **A dead connection lent out** (a restarted database, a killed backend), or a request waiting forever for one.

## The rulings it rests on
- **The serving path's design, signed off:** one keeper in exec and no pool library; "busy" past a short wait (D13:
  503 with `Retry-After`).
- **The charter's A3,** "Exec sends no statement the plan does not contain": the statement that cleans a connection
  must be the plan's. **This page amends A3(c) on the user's word.** (c) is "Declared read-backs: statements the
  plan's target declares, sent as written when the run needs them", and today it has two items: MariaDB's raised
  error and H2's settings. The amendment adds a third, worded for the charter:
  > **A pooled connection's release.** Where the plan's target declares a release (PostgreSQL's `DISCARD ALL`),
  > exec sends it, as written, each time it gives a connection back to its database's pool: after a rollback of
  > what the request left open, and before any other request is lent the connection. It is plan text, counted as
  > the session's. A target that declares none is not pooled. Code: `SqlDialect.release`,
  > `ExecutionPlan.Target#release`, `Sessions.pooled`, `JdbcStatements.release`.
- **RunScope:** a statement is sent only inside a run. A connection given back after its run has ended is released
  inside a scope of its own. One given back inside a run is released there, under `undoing()`, as a rollback is.
- **Invariant 4, no defaulting:** a pool needs a release, and a target without one is never pooled.

## The approach
1. **The plan's target carries `release`**, the statements its dialect declares (`SqlDialect.release()`). PostgreSQL
   declares `DISCARD ALL`, which drops temporary tables, resets every setting and deallocates prepared statements.
   No in-process database declares one. The plan's format goes from version 62 to 63, and the field is written only
   where it is not empty. The TypeScript and Python plan runners read 63.
2. **One pool for each database URL, in the keeper** (`Keeper`, beside the kept in-process databases: about 290
   lines there, 440 in all with the plan's field and the sessions' wiring). The rules are HikariCP's, read in its
   sources, without its threads:
   - at most 8 connections open for each database (`Keeper.Limits.connections`);
   - the connection given back last is lent first;
   - one idle for under 0.5 s is lent without a check, and an older one only after `isValid(1)`;
   - a lifetime of 30 minutes. HikariCP also takes off a random part, up to a quarter, so that connections opened
     together are not all reopened together. Exec draws no random value (a standing rule, guarded), so ours keeps
     the whole 30 minutes; it opens a connection only for a request that finds none idle;
   - a connection past its lifetime, one whose release fails, and one found dead are closed, and their places
     freed;
   - an idle connection is closed by the keeper's sweep after the keeper's idle time (10 minutes, D12).
   - When all 8 are lent, a request waits up to the busy wait (1 s), then is answered busy. A stopped run ends its
     wait.
3. **A connection given back:** the pooled session (`Sessions`, the seam that sends a session's statements) rolls
   back an open transaction and sends the release; then the keeper keeps the connection. A failure of either
   closes it. The keeper sends no statement.
4. **The connector names how to connect** (`DatabaseConnector.serverAccess`). PostgreSQL's sets a login timeout of
   10 s. Without it, a connection opened to a host that answers nothing waited past 60 s (trial case C).

**Why not HikariCP.** The release would still be needed: HikariCP does not clean a connection (case E). Beyond
that, it is one more jar (9,677 lines) on the serving wall, and each jar there is the user's word. Each of its pools
starts two threads: 13 pools took 26 (case F). Ours matched it where it was right, and its rules are copied above.

| Trial case (results/29) | HikariCP | Ours |
|---|---|---|
| A: the database restarted; the next request answered in | 22 ms | 11 ms |
| B: the connection killed; the next request answered in | 6 ms | 16 ms |
| D: a full pool; the waiting request ended in | 1,004 ms | 1,001 ms |

## What it costs
- **The plan of every PostgreSQL server target grows by 26 characters**, `"release":["DISCARD ALL"]`. On the lean-SQL
  baseline's fixed set, 27 PostgreSQL families grow 18,486 characters of plan JSON in all (0.34%). No SQL text and no
  statement count grows, and no other database moves. The baseline is shrink-only (G3), so it is re-pinned only on
  the user's word; until then `//core:lean_sql_baseline_test` is red on PR #276.
- **One release a request:** `DISCARD ALL` costs 0.06 ms on the server, against 5.54 ms (locally) to 56 ms (at a
  10 ms round trip) for the connection it saves.
- **Exec draws no random value,** so the lifetime has no random spread (above).

## What it will not do
- **Pool no other database yet.** A target's dialect must declare a release.
  - MySQL and MariaDB reset a connection through the protocol (`COM_RESET_CONNECTION`), not a statement, so a
    connector method would have to send it. That is another A3 question.
  - ClickHouse and Trino are HTTP: there is no connection to keep.
  - Each other database comes with its own release and a test.
- **Pool no connection that carries a credential.** The product refuses those today (`Sessions.openingFor`). When
  credentials come, a pool's key becomes the URL and the identity together.
- **No pool library, no background thread** (the sweep is the keeper's), **no minimum of idle connections, no leak
  detector,** and **no statement cache across requests** (`DISCARD ALL` deallocates).
- **No server flags for the pool's numbers yet,** like the keeper's (8, 30 minutes, 0.5 s, 10 s).

## The proof
`//core:server_pool_postgres_test` runs on an embedded PostgreSQL 16, in the core lane of `//gates:lanes`. It has 8
cases, each on a database of its own:
1. PostgreSQL's target declares the release, and the plan's JSON keeps it.
2. A connection a request left with a setting, a temporary table and an open transaction is lent again, the same
   backend, as a fresh one's.
3. A statement the driver prepared on the server before the release runs after it (PgJDBC survives `DISCARD ALL`).
4. A connection the server killed is not lent.
5. A full pool answers busy after its wait.
6. A connection past its lifetime is closed when given back.
7. The sweep closes an idle connection.
8. A session opened through exec on a target with a release is pooled; one without a release is not.

`PlanJsonTest` reads version 63 and refuses 62. `PlanVersionsAgreeTest` checks that the TypeScript and Python
runners read 63 too.

## Tier and landing
Core, exec and the plan's format: the audit's highest tier (xhigh). It lands in PR #276 with the rest of the serving
path, after the user signs off this page, the A3(c) amendment and the baseline's re-pin. On their word, the
amendment goes into `docs/TENET_CHARTER.md` A3(c) in the words above.
