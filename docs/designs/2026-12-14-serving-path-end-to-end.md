# The serving path, end to end: one architecture, its contracts, and an order that keeps each step safe (2026-12-14)

**Status: a draft for the user's sign-off.** It keeps the goals, the measures and every ruling of the serving path's
first design (`docs/designs/2026-12-11-serving-path.md`, signed off 2026-12-12) and of the pool's
(`docs/designs/2026-12-13-server-database-pool.md`, signed off 2026-12-13), and every decision the user ruled in the
first plan (`docs/records/serving-path-2026-12-11/PLAN.md`, section 9). It changes three things: it adds the two
contracts the first design left implicit (how the product reaches a database, and how a test does), it puts the work
in an order where nothing is built before what it rests on, and it lands the work a phase at a time. The plan of work
and its status board: `docs/records/serving-path-2026-12-14/PLAN.md`.

## Why a second version

- **Steps 1 to 7 and the pool were built to the first design** in PR #276, on JDBC, and were green in CI at
  `7a53fb6c04`. The last audit that passed was at `8bd64d007f` (steps 1 to 4); the five after it failed, each finding
  more, and no audit has passed on anything built since (step 6, the pool, the keep-alive, step 7, step 8).
- **Step 8 swapped DuckDB's engine access before what it rests on existed.** The user's go or no-go (D16) was never
  given; the columnar read it was to fill (8b) was not built; the timestamp's unit (D20) was not ruled; and nothing
  gave the tests a way to reach DuckDB other than JDBC. The first design named that risk ("the tests hold the
  platform's DuckDB as a JDBC connection at several hundred call sites") and set no contract to remove it, so the swap
  forced a JDBC emulator into the tests: 4,445 lines (`DuckDbJdbc`, `DuckDbJdbcBases`), then patches on it (a
  thread-local, a process-wide map of wrappers, checks by a driver's name). The product side of step 8 is sound; the
  order and the tests' side were not.
- **The plan became a diary** (1,403 lines). Its progress table is stale and nothing in it says, per piece, what is
  proven. Everything since step 0 is one unmerged PR of 315 files, +27,458 lines.

## The goal (unchanged)

Between a database and a client the server computes nothing; it carries the answer, so serving should cost what the
database and the network cost, and stay healthy whatever clients, queries and models do. Six measures, their targets
the user's (D24, the first plan's section 6): **speed** (one request within 2 times DuckDB's own export of the same
rows); **memory** (does not grow with the answer for a read that does not sort); **isolation** (`/health` 100 ms or
less with the data routes full; a request with no room answered "busy" within the wait); **control** (every run has a
deadline; a client that leaves frees its database within a second); **ending** (every answer says whether it is
whole); **sight** (a line a request, every refusal and cancel counted).

## The architecture: seven layers and the tests' contract

```
client ── HTTP ──> L1 transport ──> L2 admission ──> L3 the run ──> (planner: unchanged) ──> L4 database access
                                                                                                 │  sessions from
                                                                                                 │  L5 the keeper
                                                                                                 ▼
client <── HTTP ── L1 transport <──────────── L6 output: a writer per format, the answer's end <── batches
                                     L7 sight: every layer reports; T: the tests reach L4 only
```

Each layer owns one thing, behind one contract, and names nothing below its contract. State as of this page is in the
plan's status board, not here.

- **L1, the transport.** Owns the socket, HTTP/1.1, the limits on bytes and time (the body's 64 MiB, the stop's 10 s,
  D4; the keep-alive and the write stall, proposed and not yet ruled), and the server's stop. Contract: core's routes
  contract (step 0): a request in; a status, headers and a streamed body out, or a cut. Jetty 12's core, four jars and
  `slf4j-api`, behind `SERVER_JARS`; core names no transport.
- **L2, admission.** Owns which request runs now. Control routes (`/health` and the like) are never held by data
  routes; data routes run a bounded number at once (D4, D27); a request that cannot start within the busy wait is
  answered 503 with `Retry-After` (D13). The same busy wait bounds every wait for a shared thing (L5).
- **L3, the run.** Owns a run's life: a control with a deadline (the connection's timeout, else the server's: D36),
  stopped at the deadline, when the client is gone, or at the server's stop; the stop reaches the database (a
  statement's cancel, an interrupt), which is free within a second. Every blocking wait in exec takes the run's
  control: no wait is unbounded.
- **L4, database access (new as a contract; it exists in code as `Sessions`, `Statements` and the connectors).** Owns
  everything a kind of database does differently. A connector gives sessions for a declared connection; a session is
  set up once as it opens (its target's session statements), runs transactions and `Statements`, and is cancelled from
  another thread. **A read is a cursor of columnar batches** (today it is a row of objects at a time:
  `Statements.Cells`); its last fetch reports a failure the database raised late, and a database's cursor is switched
  on only where that is proven (PostgreSQL, MariaDB, H2: on; DuckDB's pinned JDBC driver loses a late failure, so
  DuckDB reads a whole answer until its own access lands). Decoding a database's values to typed cells is the
  session's. Implementations: JDBC (every SQL database, DuckDB today), MongoDB's own, and DuckDB through its C library
  (phase 4). Nothing above L4 names a database.
- **L5, the keeper.** Owns every held resource, in exec, no library: kept in-memory databases (lent one request at a
  time, built from their load, closed after 10 idle minutes (D12), their number capped); kept DuckDB files (D27); a
  pool for each server database and setup, by the pool's page (HikariCP's rules without HikariCP: 8 connections, set
  up once, 30 minutes' life, no reset, a program's own SQL closing its connection); each engine's budget (a share of
  the machine's memory and a folder to spill to; its threads the database's own, as measured: an amendment to the
  first design's "a budget of threads", for the user to rule). Every wait is bounded by the run's control and the busy
  wait.
- **L6, output.** Owns batches into bytes: one writer for each format (Arrow, JSON, legend-engine's TDS JSON, CSV),
  each streaming as the run produces; a writer decides nothing about a value (tenet 2 of the six,
  `WriterCarriageGuardTest`); every answer ends saying whether it is whole, or why not (D15), and a failed one is cut.
- **L7, sight.** Owns what an operator sees: a line for each request (the route, the status, the bytes, the time, how
  it ended), counters of refusals, cancels and "busy", and exec's record of each run's statements.
- **T, the tests' contract (new).** A test reaches a product database only through L4: its backend gives a product
  session, never a `java.sql.Connection`. Fixtures enter by the product's own load (the plan's data) or by a typed
  fixture call that sends SQL on that session. What the product sent is read from exec's record of the run, handed in
  by the test, never from a proxy around a connection. A rollback between cases is `BEGIN` and `ROLLBACK` sent as
  statements. Only the JDBC layer's own tests hold a JDBC connection, a named list. Why: so a database's access can
  change beneath L4 with no test changing, and so one test runs on every database. Today 328 of the 456 places that
  reach the platform's database hand the product a JDBC connection, most through a dozen helpers (`Lean`, `Program`,
  `PlanCases`, `PctBackend`, `MinimalCorpus`, `LaneFloor`, `ChannelB`; `STEP8A_INVENTORY.md`), 36 run SQL themselves,
  and 21 test JDBC itself.

## Rules across the layers

- The tenets and goals as they stand: the database computes every value, Java orchestrates, a writer decides nothing;
  the plan only plans and exec runs only the plan's statements (G4), its additions the charter's A3.
- No wait without a bound; no reflection; no pool library and no Arrow library; a jar joins only on the user's word.
- **No test-only re-implementation of a product layer or of a library** (an emulator). A test that needs a seam gets
  the seam designed, in T or L4.
- A guard that fails is fixed at its cause; a guard that is wrong is brought to the user, never satisfied by moving code
  where it does not look.
- A gate the design puts on the user's word (a go or no-go, a ruling) is never passed on a working recommendation.

## The order, and why

| Phase | What | Rests on |
|---|---|---|
| 0 | Reset and ground truth: step 8 out of #276 by revert commits; the status board; each built step reviewed against its proof | nothing |
| 1 | Correct on today's mechanisms: L1 to L3, L5, L6's Arrow and L7 finished, proven and landed (steps 1 to 4, 6, 7's Arrow half, the pool) | 0 |
| 2 | T, the tests' contract, built on JDBC: the root and the helpers moved, the 21 JDBC tests sorted, a guard | 1 |
| 3 | L4's columnar read, for every database: `Statements` hands on batches, JDBC fills them a column at a time, the writers read columns | 1 |
| 4 | DuckDB through its C library, beneath L4: the go or no-go (D16) and the timestamp (D20) first; then the binding, DuckDB's sessions filling the batches, its cursor, the library shipped, the Arrow-backed batch | 2, 3, D16, D20 |
| beside | L6's JSON, TDS JSON and CSV streamed, and their endings: PR #259 (the contributor's) first, as ruled | 1, #259 |

- **Phase 1 first** because everything in it was built, and was green, on JDBC; landing it takes most of the risk out
  of a 315-file PR. What it leaves, stated: DuckDB answers are read whole, so memory grows with a DuckDB answer, and
  speed does not move. Phases 3 and 4 fix both.
- **T before DuckDB's C library**, because a change beneath L4 must change no test, which is only true once no test
  holds the engine's JDBC. Built on JDBC, T is provable on its own: every test's answer the same.
- **The columnar read before DuckDB's C library**, because nine tenths of a request's time is Java work a cell at a time
  (the baseline, the first plan's section 6), for every database; DuckDB's C read then fills columns directly. Phases
  2 and 3 do not depend on each other and can run side by side.
- **No DuckDB work is done twice.** Phases 1 to 3 sit above L4's DuckDB implementation; phase 4 replaces only that.
  What was built in #276's step 8 (the binding, DuckDB's sessions and decode, the library's shipping) stays in #276's
  history at `42690b86fc` and is phase 4's starting point; the tests' emulator is not.

## What it will not do

The first design's list stands (no TLS, authentication or compression yet; no HTTP/2 or servlet API; no second
connection to a kept in-memory database; no spooling; no cloud database's Arrow yet; no change to the plan, its SQL or
any answer but where the user rules one). Added: no emulator of a library in the tests; no DuckDB 2 inside this work
(probe #272: answers move and errors change; its own decision); no phase started before the one it rests on has landed.

## The proof

- **Phase 1:** the first design's proofs for steps 1 to 4, 6 and 7, and the pool page's, each shown with its evidence
  in the status board or listed as missing; CI green; an audit passed at the effort the change needs.
- **Phase 2:** every test's answer unchanged; a guard that no test outside the JDBC layer's named list opens a JDBC
  connection to a platform database; the helpers run on H2 and DuckDB alike.
- **Phase 3:** every answer unchanged; the scorecard's allocation rows fall and their pins move down; speed reported.
- **Phase 4:** PCT, the corpus and core's tests unchanged on DuckDB; a late failure ends as an error; one request
  within 2 times its floor; memory flat for an unsorted read; no product class opens DuckDB by JDBC (a guard).

## Delivery

Each phase is its own PR or PRs, green, audited and landed before the next starts (the user decides how they land:
the plan's question V3). The plan's status board is the one place state lives, updated in the PR that changes it. A
phase that must depart from this page stops and asks the user.
