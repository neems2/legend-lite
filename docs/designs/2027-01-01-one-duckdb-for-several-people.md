# Lite's server with one DuckDB inside it, for several people, each with their own rights, over Iceberg tables (2027-01-01)

**Signed off:** the user, 2027-01-01: "Let's do it", asked "Shall I move naming-as-tables ahead of the week's test, and do you
then sign the page?"

Asked for by the user, 2027-01-01: "Ideally we would do through lite server starting with embedded duckdb so we get a real
deployable duckdb server with lite that can enforce permissions". And the same day, on the decisions put to them:

- on signing in: "Can start with user/pass but let's make sure kerb works for real with same kerby setup? We need duckdb to be
  first class";
- on a person's own SQL: "Lite's server already serves #sql - maybe we want a duckdb dialect of that but not a new mechanism";
- on where the tables stand: "I would prioritize iceberg over duckdb own file";
- on other databases inside a shared server: "Yes that's fine to refuse only with duckdb server flag".

And later that day, shown the page as changed to those: "I mean if it simplifies let's only do kerberos I'm fine with that";
"Why can't something that wants odbc/jdbc connect? P() is just a postgres table function?"; "Why can't we do the grants and
revokes in #sql?"; "So lite is going to feel like database server as much as possible right?"; and, of the two things that
would make it so, "Put those two as follow ups of our plan for this". And on how a statement that writes is checked: "Is
there a trick to somehow make the write statement minimal changes to basically make it a read get duckdb to tell us then swap
in just the write part like a SELECT that turns into a insert as select".

And before, 2026-12-26: "I guess it doesn't even need to be single tenant lite server if we have user identity - we use the
identity in the current user filter?", then "that is exactly right we don't want to two hops (lite and warehouse) for this
specific usecase".

This replaces the page of 26 December on #686 (`2026-12-26-one-duckdb-many-people.md`, never signed). That page knew an owner,
who may do everything, and readers. Two days later the user signed the accounts of `2026-12-28-who-makes-and-who-loads.md`, and
by the old page a team that loads would be an owner and could read and change every team's tables.

## The problem

- **A DuckDB file has no accounts.** Whoever opens it may do everything. So five steps of the desk's week cannot be done on
  DuckDB at all (9.3, 9.12, 9.16, 9.17, 9.26: a loader refused a table of its own, who loaded what, RISK refused the desk's
  tables, Finance refused the desk's product), and `rights` answers "DuckDB has no accounts".
- **An Iceberg table has none either.** "Whoever may read the files reads every row. Rights by row need Snowflake, or lite's
  server in between" (`2026-12-27-iceberg-tables.md`, which leaves lite's server with DuckDB to this page).
- **Through lite's server everybody is the server.** A query on a DuckDB file runs as `duckdb` for all. A load, a refresh or a
  deploy through the server is refused on DuckDB: it runs a command as the person asking only on Postgres with
  `auth: DelegatedKerberos` and on Snowflake (`PlanSessions`).
- **The warehouse (`//warehouse`) knows people but holds no compiler.** People sign in by name and password, an owner gives
  `SELECT`, and a reader's statement is checked before it runs. Python and lite's server cannot deploy, load or refresh there,
  and only an owner writes. Played on 31 December over the week's file (`story/duckserver.sh`): 9.16, 9.17 and 9.26 pass
  there, 9.3 does not.
- **A database inside a server that many people reach is a way into that server.** A model may name any DuckDB file, and SQL
  text that a model carries runs as written.

## What people do with it

Whoever runs the machine starts the server with its one DuckDB and the catalog of its Iceberg tables, and names the
entitlements account. The catalog's key is in the server's environment:

```
java -jar server_deploy.jar --duckdb /data/lake.duckdb \
    --iceberg 'uri=https://catalog.example.com/api/catalog warehouse=desk' \
    --entitlements security --kerberos-keytab /etc/lite.keytab
```

The model says what any model says. The DuckDB connection opens as the person who asks, written as it is on Postgres with no
new grammar. Here the ticket is handed on to nobody: the server reads the person's name from it. The deployment names the
catalog, as the page on Iceberg tables has it:

```
RelationalDatabaseConnection desk::Lake
{ store: desk::Store; type: DuckDB; specification: DuckDB { path: '/data/lake.duckdb'; }; auth: DelegatedKerberos; }

Deployment desk::OnTheLake
{ deploys: [ desk::Trades, desk::Views, desk::Book ]; history: desk::Lake as Iceberg(catalog=desk::Catalog, namespace='desk'); }
```

Then the week goes as it does on Postgres, each person signed in as themselves:

1. `legend-lite rights` prints each account's list for this database, and `security` sends it to the server
   (`#SQL{ GRANT SELECT ON trades__desk.positions TO risk_bob }#`).
2. The platform deploys the desk's model, as `desk_deploy`; the desk's loading account `desk_load` loads and refreshes;
   `desk_ann`, a person, reads.
3. `risk_bob` asks the desk's product in Pure or in SQL (`#SQL{ select ... from p('desk::Book.positions') }#`), and is refused
   the desk's tables in both.
4. `fin_cat` is refused the desk's product until `security` gives it.

## The rulings it rests on

- `2026-12-28-who-makes-and-who-loads.md`: the accounts, and "the invariant is that only the entitlements service cans do any
  entitlements no matter what". "No modes: one rule on every database".
- `2026-12-27-iceberg-tables.md`, signed for DuckDB on 2026-12-28: the tables, the catalog and its connection.
- `2026-12-29-lite-reads-a-product-as-it-is-deployed.md`: `#P{ }` reads the deployed view or function. On this DuckDB too.
- The user, 2026-12-24, on the sign-in: "what's the dumbest most simple we can do ... but with some interface/abstraction to
  plug in real". Kerberos is the real one and is there; the name comes from one place, where another way would plug in.
- `docs/SERVER_PROGRAM_2026_09_26.md`: always the person's own identity; the server allows or refuses a statement and never
  rewrites one. **Two of its rulings change for this DuckDB.** "Entitlements live in the warehouse. Not in legend-lite": here
  they live in lite's server, because it is the database. And "no service accounts": the server signs in to the catalog with
  a key of its own (point 2).
- The roads rule: every feature works through lite's server.

## The accounts

As signed on 28 December: the platform makes, teams load, people read. Here the first four are names that sign in, and
lite's server is the database:

| Account | May | May not |
|---|---|---|
| **Deploy**, the platform's, used only in a deploy | make and own every table, view and function in the platform's schemas | anything outside them |
| **A team's loading account**, a service account | add to and change its own ingests' tables, read what its views read | make, drop, empty or share anything lasting |
| **People** | read what they are given | write, or make anything |
| **Entitlements** | give and take away access, and nobody else does | nothing stops it from giving itself what it can give |
| **Lite's server** | run what a person asks, as that person | answer anybody who did not sign in |

**No person and no team holds a deploy account.** It is a login of the platform's that lives as long as a deploy: here a
Kerberos account whose key only the platform's deploy step has. A team changes its model, and the platform deploys it. The
platform may have one such account, or one for each app, so that a deploy of one app cannot touch another's tables. The
week has one for each app (`desk_deploy`, `risk_deploy`), and both are the platform's. Lite does not mind which: `rights`
prints a list for "the account that deploys", and the entitlements account gives it to the login that the company names.

## The approach

1. **One DuckDB, named as the server starts, and its catalogs.** On a server started with `--duckdb`, a model that names any
   other database inside the server (another DuckDB file, one in memory, H2, SQLite) is refused by name. So is the server's
   own DuckDB with another `auth`, and a catalog the server was not started with, so its key never goes to an address that a
   model says. The rule stands where the server opens a database, so it holds whatever way a request came in. A server started
   without `--duckdb` behaves as today.
2. **The tables are Iceberg tables, first.** Datasets, materialized views and lite's record stand in the catalog; views and
   functions stand in the server's DuckDB file and read them, all as the page on Iceberg tables has it. The server signs in to
   the catalog with its own key, and nobody else needs one. A deployment with no `as Iceberg` keeps its tables in the
   server's own file, by the same rules; that is proven after (the last step below).
3. **Everybody is themselves, by Kerberos.** The server checks a request's ticket today (`--kerberos-keytab`), and the name
   in it is the person. Nothing new signs anybody in. Each request has a connection of its own, and who is asking is fixed
   on it as it opens. No ticket, no answer. So a load records who ran it (9.12), and a product filtered by `currentUserId()`
   gives each reader their own rows.
4. **The accounts above, by grants, and no owner who may do everything.** The server keeps who may read, add to and change
   each table, read each view, call each function, and make things in each schema. `rights` prints each account's list for
   this database, as it does for Postgres and Snowflake: `GRANT ... TO ...` and `REVOKE ...` in Postgres's spelling, which
   name each thing as the database does. The entitlements account sends them in `#SQL{ }#` to the server's query call, and
   from anyone else they are refused. `#SQL{ }#` reads `INSERT`, `UPDATE` and `DELETE` beside `SELECT` today; these are two
   more statements for the same reader, and no new call. The grants stand in a small DuckDB file of their own beside the
   server's, which no model, load or deploy can name.
5. **Every statement is lite's own, and each is checked before it runs.** No text that a person wrote reaches DuckDB.
   - **A query's statement,** whether asked in Pure or in SQL: it is a `SELECT`, and every table, view and function in it was
     given to the person, read from DuckDB's own parse of the text. So what is checked is what runs, whatever the planner
     did. This is the warehouse's check. It moves into a library that both programs use, never a copy. A query that
     writes rows is refused by name here: rows come in by a load.
   - **A statement that writes** (a deploy's, a load's, a refresh's) **is a short head and one read.** The head says what is
     made, or which one table rows are added to, changed in or taken from: `INSERT INTO desk.trade`, `CREATE VIEW ... AS`,
     `UPDATE desk.trade ... FROM ( ) ...`. The read says which rows, and is an ordinary `SELECT`. The read is checked as a
     query's statement is, by DuckDB's parse of its text, and that same text, letter for letter, is what runs inside the
     head. The head has a fixed form that names one thing, and the check holds it to that form and looks up the right on
     that thing. So here too what is checked is what runs, and lite's own word on a statement decides nothing. A statement
     with no read (an empty table, a new column) is a head alone.
   - **Two more forms, which every read sends today** (amended, below). Each is fixed, and each is checked:
     - *The session's setting that a plan names:* `SET TimeZone='UTC'`, by its exact text. It changes how this
       connection writes a value, and nothing that anybody else reads.
     - *A variable of lite's own, set from one read:* `SET VARIABLE lite_asked_<n> = ( read )`. A question over several
       Iceberg tables asks each ingest's last batch so, before its query (`2026-12-27-iceberg-tables.md`, point 5). The
       read is checked as a query's statement is, and the name is held to lite's own.

     A statement in no form of this list is refused by name, SQL text that a model carries among them unless it is a
     `SELECT`. The list is closed and stands in one place in the code: a form joins it only when the check can say
     what it reads and the one thing it writes.

   Behind both, DuckDB itself is closed off: it opens no file, address or database but the folder a load is read from and the
   server's catalogs.
6. **A deployed function is given values, never a column or a query.** DuckDB writes what a function is given into the
   function's own text, so a column named there would be read from the function's own tables, hidden rows too. The check
   refuses it, and the compiler refuses a `#P{ }` whose value comes from each row on this database.
7. **A person's own SQL is `#SQL{ }#`, which the server's query call takes today.** Lite reads it, plans it like any query,
   and point 5 checks it. It is Postgres's SQL, whichever database runs it, and names things as the model does:
   `p('desk::Book.positions')`, written as a table function, and `tb('desk::Store.TRADE')`. Nothing new is served, and the
   warehouse's SQL calls are not put on lite's server. A dialect that reads DuckDB's own spellings would stand beside
   Postgres's and IQ's, in the place that is there; this page builds it only where a step of the week cannot be said without
   it.

**Why the existing mechanisms cannot do it.** A DuckDB file and an Iceberg table cannot say no. The warehouse can, for
readers, and holds no compiler; lite's server in front of it would be the two hops the user ruled out. Postgres's own grants
do the checking there, and its own tools give them; here the server is the database, so the server checks, and takes the
grants.

## On each road

| Road | What a person sees |
|---|---|
| Lite's server | All of it, from Python (`server=`) in Pure and in `#SQL{ }#` |
| The browser | DataCube reaches it as it reaches Postgres through the server. Which of the week's steps a person does in a page is the browser piece's own page |
| A page's own DuckDB; Python by itself | As today: no accounts. A DuckDB connection that opens as the person asking is refused there by name, and why |
| Postgres, Snowflake | As today: their own rights decide |

## The downsides

- **Our code does the protecting.** DuckDB has no users, and its makers call its own locks no replacement for a sandbox. The
  server should run under an account that can read nothing else.
- **The server holds the catalog's key and can read everything in it.** Whoever else holds a key to the catalog or to its
  bucket reads every row, whatever the server's grants say. The company gives that key to the server alone, or to programs
  whose own rights it trusts.
- **Somebody runs a catalog server.** With DuckDB's own file there is none. And DuckDB is slower on Iceberg tables than on
  its own file, nothing removes old files, and two ingests that land one right after the other can be seen out of order for
  a moment: the downsides of the page on Iceberg tables hold here.
- **No SQL tool of a person's own connects yet.** The SQL is ready for one: it is Postgres's, and `p( )` is written as a
  table function. What is missing is the protocol. Lite's server speaks HTTP, and a tool's driver (JDBC, ODBC) speaks a
  database's own. A door on lite's server that speaks Postgres's protocol would let any Postgres driver in; the study of
  lite's SQL decided on one (`docs/LEGEND_SQL_STUDY_2026_10_11.md`, 3.5) and nobody built it. It is the follow-up below.
  Until then SQL goes to the query call, from Python, a page or a program that speaks HTTP.
- **Two ways of naming, until the third step below.** A query names things as the model does
  (`p('desk::Book.positions')`), and a `GRANT` as the database does (`trades__desk.positions`).
- **Kerberos alone.** Whoever wants to try the server needs a login server. The tests start one of their own (Apache
  Kerby), which is test code. So the week through this server is played by the repository's test, and not by
  `story/play.sh` from a laptop.
- **A load's statements have to be of that form,** a head and one read. Those of lite's that are not so today are written
  so, on every DuckDB, or the server refuses them. How many there are is not counted yet.
- **One machine for all:** its memory and its processors. As many queries run at once as the server is told; the rest wait.
- **A reader gets what was last deployed,** not what the model in front of them says.
- **While the server runs, no other program opens its file.** Every load goes through the server.
- **A grant on a whole schema covers what is added to it later.** A grant on one view or function does not.

## What it will not do

- The warehouse's SQL calls on lite's server. Postgres's protocol there is a follow-up with a page of its own (below).
- Signing in by a password.
- `GRANT` and `REVOKE` through lite on Postgres or Snowflake: refused by name there, where the database's own tools give
  rights.
- Rows written by a query (`#SQL{ insert ... }#`, Pure's `write`) on this DuckDB.
- Tables that lite did not load itself, Iceberg or not: refused by name, as on every deployment.
- A server for each person, limits for each person, or two servers on one file.
- Change Postgres or Snowflake, or a server started without `--duckdb`.
- Retire the warehouse program, or change what it does.

## The proof

- **The desk's week, played through lite's server on this DuckDB over Iceberg tables, by its eight accounts,** as a test in
  the repository that every pull request runs: 48 of the 55 steps, the five that a DuckDB file cannot do among them. The
  seven that wait for later pieces fail there as they do on Postgres. Its catalog is the Apache Polaris that the Iceberg
  tests start. Its people sign in by Kerberos, with the test company that the Postgres tests use (`EmbeddedKerberos`, Apache
  Kerby): the same realm, the same tickets.
- **The teams' story through lite's server with Kerberos** (`KerberosTeamsPostgresTest`) a second time, on this DuckDB.
- **No ticket, a ticket of another realm, and a ticket that ran out:** no answer.
- **Rights given and taken away in `#SQL{ }#`:** by the entitlements account they hold at once; by anyone else they are
  refused, a deploy account and a loading account among them.
- **No right too many:** each right of `rights`' lists taken away in turn makes something fail (`story/no_right_too_many.py`).
- **A model that lies:** another file, H2, another catalog, another `auth`, the product with its filter taken out, an ingest
  that names another team's schema. Each is refused, or gets the deployed rows and no more.
- Two people, one query, each their own rows: by a view, by a function with a parameter, by a class over it.
- The warehouse's own tests of the check pass on the library as they pass today, its list of DuckDB's functions among them.
- Tried on DuckDB 2.0.1 on 1 January: its parse refuses a write as a whole ("Only SELECT statements can be serialized"),
  lists every table of the read alone, a sub-query's too, and a file read as the function that reads it, and counts two
  statements as two. Each kind of write runs when built as a head and that read: rows added, changed, taken away, all three
  in one `MERGE`, a table, a view and a function made.
- Tried on 26 and 27 December for the old page, not tried again: eight people at once on one statement got no row of
  another's; a reader's statement is checked in 1.5 ms; a connection of one's own opens in under 1 ms; loads into Iceberg
  tables land from a DuckDB closed off as in point 5, and it refuses another catalog's address, another folder of the bucket
  and a local file itself.

## Tier and landing

Tier 2. Five pull requests, each useful alone; none needs `run-cloud`.

1. **People and reading, over Iceberg tables.** `--duckdb` and `--iceberg`, the ticket's name on a connection of one's own,
   the check as a library, `GRANT` and `REVOKE` in `#SQL{ }#` by the entitlements account, `rights` for this database,
   products read as deployed, `#SQL{ }#` checked like any query. Turns 9.1, 9.16, 9.17 and 9.26 on DuckDB through the
   server, over tables that the command line loaded.
2. **Deploy, load and refresh as the person,** each statement checked. Turns 9.3 and 9.12, and lets the rest of the week be
   played there.
3. **A query names what is deployed as the database does:** `SELECT ... FROM trades__desk.positions`, `FROM desk.trade`,
   `FROM trades__desk.trades_at('XLON')`, beside `p( )` and `tb( )`, on every database. So a query and a `GRANT` name a thing
   alike, and the week's SQL is sent as it is written for Postgres: that is why it comes before the week's test, on the
   user's word, though it turns no step by itself. The place is there: lite's SQL reader asks its dialect what a plain
   table name is, which the IQ dialect answers from the model's tables today and Postgres's refuses. New is the list of each
   product's deployed names, which one place makes from the product's own. A name that two things of the model share is
   refused by name. Read in the code, not tried. A register row.
4. **The week as a test** on every pull request, through the server, over Iceberg tables, with Kerberos.
5. **The same week over the server's own file.**

**One follow-up, so that lite's server feels like a database's as far as it can,** on the user's word. It turns no step of
the 55:

6. **A door on lite's server that speaks Postgres's protocol,** so that a driver of Postgres's (JDBC, ODBC, `psql`, a BI
   tool) connects, signs in by Kerberos and sends the same SQL. A page of its own first. The study sized it at 6 to 9
   thousand lines: the protocol, a catalog made from the model that tools list tables and columns from, and a test for each
   tool.

Three new register rows (on this database the server checks every statement, and `#P{ }` takes values alone; `GRANT` and
`REVOKE` in `#SQL{ }#`, which are lite's own; a deployed thing named in SQL as the database names it), and three amended:
`deployment-element`, `access-points-as-views`, and the page on Iceberg tables' line for lite's server. No test's answer
moves. Any that would goes to the user first.

## Amended 2027-01-01: two more statement forms

**Signed off:** the user, 2027-01-01: "Yes, amend with just the two forms", asked "Shall I amend the page with just
the two forms that reading needs (the session's time zone, and a variable set from a read), and leave the kept text
and the joining of files to the second pull request?"

Point 5's list left out two statements that every read sends. The page's own review (on #809) found the first in the
code: a question over several Iceberg tables sets a variable from a read before its query, so by the list's letter a
reader's question over two ingests was refused. The first test of people on this DuckDB found the second by running:
every session of a plan begins with `SET TimeZone='UTC'`, so the first statement sent for a person was refused. Point 5
now names both, each in one fixed form and each checked, and says that the list is closed and stands in one place.

**Left to the second pull request** (deploy, load and refresh as the person), on the user's word: two more kinds that
the review found, which only a deploy or a load sends. One is a text that a variable holds and
`query(getvariable(...))` runs: a deploy asks a table that may not be there yet whether it is as its model declares
it, and asks each deployed function for its columns. DuckDB's parse of such a statement shows no table. The other is
the joining of an Iceberg table's small files after a load, a `SELECT` that writes. That pull request first tries to do
without the kept text, counts every statement that a deploy and a load send, and brings the list to the user.

Two corrections come with it. The accounts' table says again that a loading account makes nothing lasting, as signed on
28 December: a load makes temporary tables. And the page on Iceberg tables names this page where it named the unsigned
one that this page replaced.

## Amendment asked 2027-01-01, not signed: the grants stand in a text file

**Not signed.** Asked of the user, 2027-01-01: "May I keep the grants in a small plain text file instead of a DuckDB
file, add the one row to the static-state register, and keep the one line in the layers file?" The first pull request
(#818) is built this way and lands only on their word; point 4 above stands as signed until then.

Point 4 says that the grants stand in a small DuckDB file of their own. Building it showed why they cannot. Only the
code that runs a plan opens a DuckDB file, and the server, which takes a `GRANT`, reaches that code only through the
doors that plan and run a query (`PlannerSurfaceTest.theRootDoorsAreClosed`, `SystemArchitectureTest.theDoorsOnlyCompose`).
A door for grants would be a second way in. So the grants stand in a text file beside the server's DuckDB
(`<file>.entitlements`): each right given or taken adds one line, which is on the disk before the `GRANT` answers, and
the lines in their order say what everybody has. Two changes at once never mix, and the file is also the record of what
was given and taken, in order. No model, load or deploy can name it, as before.

The server's setting (its file, its catalogs, its realm, its entitlements account) and the grants are one object of the
process, `com.legend.caller.Shared`, in the library that already carries who is asking, which the server and the run
both reach. It is said once as the server starts and read by every run, whatever way its request came in: a run that a
request could start without it would open the file unchecked. So it is one row of the register of static state
(`SystemArchitectureTest.STATIC_STATE`).

The check of each statement (point 5) is the warehouse's, now a library that both use. The connection itself asks it
before it sends any text, as its guard (`com.legend.duckdb.check.PersonGuard`, which the binding's `DuckConnection`
asks in the one place every text goes by), so nothing is sent past it whoever sends, and a refusal comes back as a
database's does. DuckDB has no accounts and no hook that checks a name as it is resolved, so this is the place nearest
to one. The guard's own questions to DuckDB (its parse of the text, a deployed function's text, its list of functions)
are fixed texts with bound parameters and are in no plan: a plan does not know who asks, and a check carried by what
it checks guards only the plans that carry it. The run code sends only a plan's statements, as the charter says
(`docs/TENET_CHARTER.md`, A3), and puts the guard on a person's connection as it opens; for that alone
`tools/deps/core-layers.txt` lets `exec` reach `//duckdb:duckdb_check` and `ArchitectureTest.EXEC_MAY_REACH` names the
package.

Two more records move with the pull request, as for every new test file of lite's own grammar: the parser-equivalence
ratchet takes a row for each of its two test files (`own_corpus.rejected`, 0 to 1 each).

One part of point 5 waits for the second pull request: closing DuckDB itself off behind the check (no file, address or
database but a load's folder and the server's catalogs). The first pull request reads only, and its check is the one
line; the second names a load's folder, which is what stays open. The review of #818 found no way past the check.

Who is asking (point 3) is fixed on the connection as it opens by two statements of the server's own, fixed texts
with the person's name bound as a parameter, never written into SQL: DuckDB's
`current_user` answers the person from then on, in a view or a function that they read too, and no statement that the
check lets a person run changes it. An account is one by its exact name, as its ticket has it; in a `GRANT`, a name
that is not quoted is in lower case, as SQL reads it.
