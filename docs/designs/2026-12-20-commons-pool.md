# What exec keeps open, kept by Commons Pool in exec (2026-12-20)

**Signed off:** the user, 2026-12-23: "All approved", their answer to the ten departures then open; (g) and (l) they had
approved earlier that day ("Yes"). Two numbers they left to the contributor, who settled them the same day: (i)'s wait,
30 seconds, and (k)'s connections, 100. Then (f) and (l) as the contributor had changed them since ("Yes on the
changes"), and (m), with the follow-up, (n) and (o): "Approve and merge it, then we open follow up - maybe follow-up we
make everything configurable but leave [the contributor's] defaults with a big warning and fix the network keepalive?"

Each departure's reasons, the measurements and the tests are in `docs/records/commons-pool-2026-12-20.md`, under the same
letters.

## The problem

`exec.Keeper` pooled by hand: server connections, in-memory databases and database files, each its own policy, and one
sweep thread. One unchecked failure in a driver's `close()` ended the sweep for the life of the process, or lost a place
for good; a failed alive check left a connection open outside the count. A maintained library has closed each of these.

## The rulings it rests on

It changes D35 (one keeper, no library), D27 (how a file is opened, and "never a retry"), D13 (a second before busy), the
server pool's 8 connections (`docs/designs/2026-12-13-server-database-pool.md`), and the core reaching no jar. It keeps
D12's cap of 64 and its idle close of 10 minutes.

The owner's words, 2026-12-23: "Yes", to files opened to write even for a read (they had asked for the read-only
transactions: "we want to lock down read with begin tran read only"), to a clashed write run again, and to the tests that
change with them. "All approved", to the rest, on the condition that a test keeps the library inside `ConnectionPool`
(`ArchitectureTest.theConnectionPoolAloneReachesItsLibrary`), with (i) and (k) for the contributor to decide "with our
facts - and our suggestion and why".

## The approach

1. **One pool, `exec.ConnectionPool`,** over Apache Commons Pool 2.13.1, for every process that runs exec. It knows no
   JDBC: a `Kind` says how a thing is checked and closed, the borrowing session opens it. A database of another client
   declares a `Kind` of its own.
2. **Two shapes.** `CONNECTIONS`: up to 100 a key, 30 minutes each. `DATABASE`: one a key; an in-memory one is lent one
   request at a time, a file or a named one is borrowed only to join it, each request on a connection of its own.
3. **The library pools empty places,** and the borrower opens into one on its own thread, inside its own run. What is not
   kept is closed and its place given back empty, never dropped, so no waiter is left without a wake-up.

## The departures

- **(a)** Exec reaches a jar, `commons-pool2`; no planner, WASM or native build does.
- **(b)** `exec.Keeper` is deleted; the pool keeps what it kept.
- **(c)** A stop ends a waiting borrow by an interrupt, confined to the library's wait: never in a driver's call.
- **(d)** A failure to close a thing given back is dropped: the request's answer is already produced.
- **(e)** A request that waits while another makes the database can be answered busy; the keeper waited out the make.
- **(f)** The cap of 64 is exec's own, beside the library's. Each borrower that opens one closes as many as the count is
  over by.
- **(g)** A file is opened once, read-write, and requests on it run at once; a read's transactions are read-only. While
  lite keeps a file it may write, no other program opens it. A session a program's own SQL ran on is never lent again.
- **(h)** A thread that borrows an in-memory database it already holds is refused at once: it would wait on itself.
- **(i)** The wait before busy is 30 seconds (`--busy-wait`), as long as legend-engine waits for a connection: a load or
  a query of 5 to 30 seconds is waited out, not refused. `Retry-After` stays a second.
- **(j)** The evictor's own close can leave one borrower waiting a minute at most; not reproduced.
- **(k)** 100 connections a key, legend-engine's default: at 100k requests a minute of 50 ms each, a key needs about 83.
  `--max-queries` bounds them first on a server.
- **(l)** A write DuckDB refused for a clash is run again, six times at most, 0.3 to 1.3 seconds in all; its transaction
  was rolled back whole. A clash is told by DuckDB's kind for the error and a closed list of the words it opens with:
  DuckDB gives every failed commit the same kind.
- **(m)** A read on a connection to a URL fails once the network has given it nothing for the time its run had left when
  it took the connection, and ten seconds more (JDBC's `setNetworkTimeout`). On a network gone silent the driver's
  cancel never arrives, so the request was never answered and kept its place. D21 stays as it is. Each driver's open is
  bounded by its connector, and `DriverTimeoutsTest` holds every driver to both, but the two it names as still waiting.
- **(n)** What the pool keeps is the server's settings: `--max-connections` (100), `--max-databases` (64),
  `--database-idle` (600 seconds) and `--connection-lifetime` (1,800), beside `--busy-wait` (30). Every default is as it
  was, and a start warns of what they allow: one PostgreSQL database that slows down or stops answering takes every
  place, and queries on all the others wait. The warning goes once its connections are at most half of `--max-queries`
  and the wait for one is 5 seconds or less; both, since a query that waits for a connection has a place too.
- **(o)** The operating system probes the connections of PostgreSQL, MariaDB and MySQL while nothing arrives on them
  (TCP keepalive, `exec.KeptAlive`): a query the database has received ends 25 seconds after its network or machine is
  gone. (m) stays behind it, for a database that hangs on a machine that still answers, and for a query Linux is still
  trying to deliver (below).

## What it will not do

- MongoDB and the HTTP warehouses stay as they are. PostgreSQL's reads are not held read-only.
- (n) limits PostgreSQL alone, the one server database whose connections are pooled: any other has one opened for each
  query. And it keeps places free of requests at lite's own API alone: one at legend-engine's door waits its turn with
  no limit.
- (o) A network gone for more than 10 seconds may end a query that would have outlived it. A new query on a database
  that is gone still has its place for the 10 seconds its open may take.
- (o) does not end a query sent as the network went, or just after: Linux probes nothing while it waits for an
  acknowledgement, so that query waits for (m)'s bound. On a busy server those are most of the last ones, a connection
  given back within the last half second being lent unasked. The kernel's `net.ipv4.tcp_retries2` where the server runs
  ends them sooner, and `--help` says so: 6 in about 25 seconds, 8 in about 100, the least RFC 1122 recommends. Java has
  no option for it on one socket. Asking each connection whether it is alive before every query would leave few, for a
  round trip a query: not done.
- Where (o) does not end the wait first: (m) bounds a wait to read, never one to write, and only a run its deadline
  cancels: a server's request, not the load command. A request whose client left, or whose server is stopping, frees its
  place no sooner than its deadline would. Over TLS, which PostgreSQL's driver uses wherever the server offers it, the
  wait is twice the bound: Java's TLS socket waits as long again as it closes. A request lost at its start is then
  answered 20 minutes on, at the default deadline. H2 over TCP and Snowflake's login still wait. The bound on a read is
  shown on PostgreSQL and Trino.
- (l) promises no turns: many clients on one row may run out of tries.

## The proof

- The pool: `CommonsConnectionPoolTest`, `ServerPoolPostgresTest`, `KeptDatabaseIdleCloseTest`.
- Files and clashes: `KeptDuckDbFilesTest`, `SharedDuckDbFilesTest`, `DuckDbClashedWritesTest`.
- (m): `SilentNetworkPostgresTest`, on a real server whose network goes silent; `DriverTimeoutsTest`, every driver on a
  server that accepts and never answers.
- (n): `BusyTest`, the settings and the warning; `CommonsConnectionPoolTest`, the pool made with them. (o):
  `DriverTimeoutsTest`, the probes in force on each driver's own connection. Both measured by hand on a network really
  cut: the record's "The follow-up".
- Tests that moved or went, for the owner: `KeeperTest` (its cases are the pool's), one case of `RunStopTest` (no run
  waits for a file now), `KeptDuckDbFilesTest` rewritten, `BusyTest`'s default.

## Tier and landing

One pull request, #412: a `core/` review, every per-push lane, and the owner's approving review. (n) and (o): the
follow-up, a pull request of its own, reviewed the same way.
