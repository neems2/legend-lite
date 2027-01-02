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

## Amended 2027-01-02: entitlements as a database keeps them, and what the first pull request built

**Signed off:** the user, 2027-01-02: "Now that we have the right design build it, keep going until we have a v1 duckdb
as server", and "Make sure we write everything down first please so we don't deviate from design and plan". They had
asked "shouldn't we design the entitlements correctly from the start? It's kind of the heart of the whole thing and
feels like we keep hacking around it? What's the right clean sheet expert design of entitlements?", were shown the six
points below, and asked "Is this the right design? Do you like it?". On whether entitlements should be a pull request
of their own: "Do whatever is best for building and landing don't let my question bias".

And the same day, on what the first pull request (#818) had put to them, each in their words and as it was asked:

- **The run code reaching the check's library:** "3 okay but then better be small code", asked "Let the run code use
  the shared statement check, recorded in two guard lists."
- **The parser comparison's two rows:** "4 okay", asked "Two new rows in the parser comparison's count."
- **Closing DuckDB itself off in the second pull request:** "5 okay", asked "Move "DuckDB itself closed off" to the
  second pull request."
- **The check inside the connection:** "Yes on 6", asked "Is it yes to moving the check into the connection now in
  #818 (which drops point 6)". They had asked "Why can't both of these be in the plan with parameters? Or bad idea"
  and "Is point 6 the right expert clean sheet design now?".
- **The server's settings in one slot of the process:** "I don't mind the server configs", told that the slot held the
  server's settings (its file, its catalogs, its realm, its entitlements account) and, then, the grants. The grants
  leave it (below), so it holds settings alone.
- **The grants in a text file:** "1 fine to start", and then the question above. The text file is withdrawn: point 4
  stands as it was signed, a DuckDB file, and this section says how.

### Entitlements

Point 4 says what the server keeps and that it stands in a small DuckDB file of its own. The first pull request went
round that with a text file, a copy in the server's memory and a handler of its own in the server. This is what
stands in their place, as a database keeps its rights.

1. **One record, in the database.** A DuckDB file beside the server's (`<file>.entitlements`) holds one table of
   changes. It is opened with the server's DuckDB, under the name `lite_entitlements`, before anybody's connection. A
   row is one right given or taken, and rows are only ever added:

   | Column | What it holds | Who writes it |
   |---|---|---|
   | `n` | the order of the changes | the database, from a counter of the record's own |
   | `changed_at` | when | the database's clock |
   | `changed_by` | who gave or took it: the person of the connection that added the row | the database |
   | `gives` | given, or taken | the statement |
   | `privilege` | `SELECT` or `EXECUTE` | the statement |
   | `account` | who holds it, by their exact name | the statement |
   | `catalog`, `schema`, `name` | the thing, as the database names it, in lower case; the catalog is empty for the server's own file, so a file that is renamed keeps its rights | the statement |

   What somebody holds now is what the last change says for that account, that privilege and that thing. No row means
   not given. So the record is also the history of who gave what and when, and nothing else keeps a copy: the check
   asks the record each time.
2. **One way to change it.** `GRANT` and `REVOKE` in `#SQL{ }#`, on the call a query is sent to, as signed. Each is
   planned into one statement of a plan, which adds one row to the record, and the run code runs it on the connection
   of whoever asked, like any plan's statement. It names six columns and gives six values; the database fills in the
   other three. So who gave a right is who the connection says is asking, and no statement can say otherwise. The
   statement is the first of point 5's writes: a short head that names the one table, and one read.
   - *How it is carried* (amended below, 2027-01-02). A `GRANT` or a `REVOKE` that is a query's whole body is a
     statement of lite's SQL, as an `INSERT` there is: the compiler types it as itself, the planner plans it where it
     plans a query, and the run code runs it where it runs a query, on a connection that may change the record. The
     handler in the server and its test of the request's words are removed, and nothing stands in their place. One
     guard list takes a dated row, the register of the planner's classes; it is listed in the pull request for the
     user, with its landing.
   - The request says which database as a query's does, by its runtime, whose one connection is the server's DuckDB.
     Any other is refused by name: on Postgres and Snowflake the database's own tools give rights (as "What it will
     not do" has it).
3. **One place it is enforced: the connection's guard.** Before a person's statement is sent, the guard asks the
   record about each thing that the statement names, on that same connection: the last change for this person, this
   privilege and this thing. A table or a view needs `SELECT`; a function needs `EXECUTE`. Nothing found is a
   refusal. The words that `rights` prints are the words that are checked. (The first pull request had one right for
   both; two is what a database has, and what the record's column means.)
4. **One hard rule: only the entitlements account adds to the record, only by those two statements, and nobody can be
   given that.** The guard lets the record's one statement through for the account that the server was started with
   (`--entitlements`) and for nobody else, whatever the record says. No form changes or removes a row. Reading the
   record is a right like any other, which the entitlements account may give. This is the ruling of 28 December: "the
   invariant is that only the entitlements service cans do any entitlements no matter what".
5. **Names that stay put.** An account is one by its exact name, as its ticket has it. In a `GRANT` a name that is
   not quoted is in lower case, as SQL reads it. A thing is named as the database names it.
6. **Room for roles, which are not built now.** A role is an account that people are members of: a second table of
   the record (who is a member of what, as changes), and the check then asks for the person and for each role of
   theirs. The first table does not change. None of the 55 steps needs a role, so they come after the five pull
   requests, on the user's word. The rights of the second pull request (to add to and change a table, to make things
   in a schema) are more words in `privilege`, and a row with an empty `name` is a right on a whole schema.

**The server's settings** (its file, its catalogs, its realm, its entitlements account, its environment) are fixed as
the server starts and are one object of the process, `com.legend.caller.Shared`: one row of the register of static
state (`SystemArchitectureTest.STATIC_STATE`). It holds no right. The list of DuckDB's own functions, which need no
grant, is kept beside them once it has been asked.

**Measured on DuckDB 2.0.1, 2027-01-02,** from Python on the session's machine:

- A file attached beside the server's takes the table, its counter and the three columns that the database fills
  in: a row added on a connection told that `security` asks says `security`; one added on a connection told nothing
  is refused.
- A connection whose transactions only read still reads the record, and is refused a row.
- One transaction writes one database. A `GRANT` writes the record alone, so this binds nothing now; a later statement
  that changed the server's file and the record together would be refused by DuckDB.
- A schema of the record's name in the server's file makes `lite_entitlements.change` ambiguous, and leaves
  `lite_entitlements.main.change` as it is. Every statement writes the three names.
- A check costs 1.7 ms with 50,000 changes in the record and 2.4 ms with 500,000, where one over an empty record
  costs 1.3 ms. The file is 4 MB at 500,000. A right given costs 1.6 ms.

**The downsides.**

- **A check asks the database,** about 2 ms for each thing a statement names, where the copy in memory answered in
  none. A question over five tables waits about 10 ms more. If that is ever too much, all of a statement's things can
  be asked in one question.
- **Two files to keep together.** Whoever backs the server up copies both. With the record lost, nobody reads
  anything until rights are given again; with an old record, people hold what they held then.
- **Nobody asks the record in SQL through the server until the third pull request.** `#SQL{ }#` names things as the
  model does, and the record is in no model. Until a query names what is deployed as the database does, whoever runs
  the machine reads the file with DuckDB itself while the server is stopped.
- **A record that cannot be opened stops the server's DuckDB for everybody,** by name. Nothing is guessed about who
  may read what.
- **The record only grows.** A right given and taken a thousand times is two thousand rows. At 500,000 rows it is
  4 MB and a check is still 2.4 ms; nothing trims it.
- **A kind of typed statement more in the compiler,** which one branch of the planner reads and nothing lowers, and
  its row in one guard list. A `GRANT` that names a runtime the model does not have is refused in a query's words
  ("runtime ... is not defined").

**What it will not do,** beside the page's list: roles (above); a right on a whole schema, a right to add to or
change a table or to make things in a schema (the second pull request, where `rights` first prints them); `GRANT` with
several rights, several things or several accounts in one statement; `WITH GRANT OPTION`; a right by column or by row
(a product's own filter does that); rights on Postgres or Snowflake, which are the database's.

**The proof,** beside the page's: a right given holds at once and after the server starts again; a right taken is
refused at once; the record says who gave and took each and in which order; anybody but the entitlements account is
refused a `GRANT`, by the database's own refusal; `SELECT` on a function's name does not call it, and `EXECUTE` on a
view's does not read it; a model whose connection names the record is refused by name (a catalog's name always
holds its warehouse and its address, so it cannot be the record's, and DuckDB itself takes no second catalog of a
name); a person's statement that names the record is refused.

### What else the first pull request built

**One pull request, not two.** The first pull request keeps entitlements. Without them it would refuse everybody
everything: the steps it names could not pass (9.26 ends with a right given), and its tests, which give a right and
then read, would be written twice.

**The check (point 5)** is the warehouse's, now a library that both use. The connection itself asks it before it
sends any text, as its guard (`com.legend.duckdb.check.PersonGuard`, which the binding's `DuckConnection` asks in the
one place every text goes by), so nothing is sent past it whoever sends, and a refusal comes back as a database's
does. DuckDB has no accounts and no hook that checks a name as it is resolved, so this is the place nearest to one.
The guard's own questions to DuckDB (its parse of the text, a deployed function's text, its list of functions, and
now the record's last change for a thing) are fixed texts with bound parameters and are in no plan: a check carried by
what it checks guards only the plans that carry it. The run code sends only a plan's statements, as the charter says
(`docs/TENET_CHARTER.md`, A3). It opens the record with the server's DuckDB and puts the guard on a person's
connection as it opens, both session management; for that alone `tools/deps/core-layers.txt` lets `exec` reach
`//duckdb:duckdb_check` and `ArchitectureTest.EXEC_MAY_REACH` names the package.

**Who is asking (point 3)** is fixed on the connection as it opens by two statements of the guard's own, fixed texts
with the person's name bound as a parameter, never written into SQL: DuckDB's `current_user` answers the person from
then on, in a view or a function that they read too, and no statement that the check lets a person run changes it.

**Two more records** move with the pull request, as for every new test file of lite's own grammar: the
parser-equivalence ratchet takes a row for each of its two test files (`own_corpus.rejected`, 0 to 1 each).

**One part of point 5 waits for the second pull request:** closing DuckDB itself off behind the check (no file,
address or database but a load's folder, the server's catalogs and the record). The first pull request reads, and
gives and takes rights; its check is the connection's guard. The review of #818 found no way past the check.

### Amended 2027-01-02: a `GRANT` on the query's road, with no door of its own

**Signed off:** the user, 2027-01-02: "I'm fine with everything on 818 except explain what --entitlements does and why
we need that", asked "May I land pull request #818 on `main` as built, with a `GRANT` riding the ordinary query road
instead of a door of its own?". What `--entitlements` does was explained to them after.

**Landed** on the user's yes, 2027-01-02: "Yes land and keep going, this is excellent work, let's get it to done!", asked
"With `--entitlements` explained, may I land pull request #818 on `main` as built?" (#818, merged as 40e8ef0edd).

Point 2 above said, as first signed, that a `GRANT` "has a door of its own, beside the one that carries a deploy and a
load", and that each guard list naming the doors takes a row. Built so, it worked, and the one-seam scoreboard
counted two more calls into hooks from outside their place: one into the server's runner and one into the result
sink. Those pins rise only on the user's own word, and the goal is that they fall to none.

What is built instead, and what point 2, the downsides and the proof above now say:

- **A `GRANT` or a `REVOKE` that is a query's whole body is a statement of lite's SQL, as an `INSERT` there is.** The
  compiler types it as itself (it means nothing in Pure, so it is translated to none), the planner plans it where it
  plans a query, and the run code runs it where it runs a query, on a connection that may change the record. One
  compiler, one planner, one run. One that is part of a query is refused where its SQL is read, as before.
- **The server has no code for it.** The handler and its test of the request's words are removed, and nothing stands
  in their place: the request is a query's.
- **It answers its own word,** `GRANT` or `REVOKE`, as a database does, where the first build answered an empty
  table.
- **One guard list takes a row,** the register of the planner's classes, for the class that plans it. No hook, no
  flag and no door is added, and no one-seam pin moves.
- The database is the one a query of that runtime or deployment runs on, found as a query's is.

### Asked 2027-01-02, not signed: what a deploy and a load send, and how each statement is checked

**Not signed.** Put to the user with the second pull request: "May a deploy and a load send these forms of statement
on the server's DuckDB, each checked as below?"

The second pull request ran a deploy, a load and a refresh through the server's call for commands, on its DuckDB over
Iceberg tables, with the check writing down each statement and refusing none: 102 statements (45 of the deploy, 23 of
the load, 34 of the refresh). That load was of one CSV file. The pull request's review then found every Parquet file
refused, and every load asked to tell which row of a file is wrong; so each other kind of load was written down the
same way (a Parquet file, JSON whose rows may mark one deleted, a CSV whose header takes two lines, each asked
plainly and by its rows: 42 more statements that the list did not hold). All of them are of the forms below, and the
list of point 5 now holds them. A statement in none of them is checked as a read, which refuses whatever is not one.

| What is sent | What its account needs |
|---|---|
| A read | `SELECT` on each table and view it names, `EXECUTE` on each function |
| `SET VARIABLE` of one of the names lite uses: four of a deploy's, a numbered one of a question over Iceberg tables, and the one that counts a file's lines | what its value reads |
| The session's own temporary tables (`__made`, `__landed_<n>`, `__landed_<n>_unread`, `__landed_<n>_unmarked`, `__batch`, `__read`, `__rows`): made, filled, dropped | what fills one reads |
| `CREATE SCHEMA IF NOT EXISTS` | `CREATE` on the schema |
| `CREATE TABLE IF NOT EXISTS` with columns and their types alone; `ALTER TABLE ... ADD COLUMN IF NOT EXISTS` | `CREATE` on its schema |
| `CREATE OR REPLACE VIEW ... AS` a read; `CREATE OR REPLACE MACRO ... AS TABLE` a read; `COMMENT ON` one; `DROP` of a view, a function or a table | `CREATE` on its schema, and what the read names |
| `INSERT INTO` a table, its columns named, from a read | `INSERT` on the table, and what the read names |
| `UPDATE` of a table by an alias, with `SET` and `WHERE` | `UPDATE` on the table; `SELECT` on it, and on whatever its values and its condition read |
| The joining of an Iceberg table's small files after a load | `INSERT` on the table |
| Several of these between `BEGIN TRANSACTION` and `COMMIT` or `ROLLBACK` | each statement's own |

**What these statements read that a reader's do not.**

- **DuckDB's own lists of what is there** (`duckdb_tables()`, `duckdb_views()`, `duckdb_functions()`,
  `duckdb_columns()`). Each is given like any function, `EXECUTE` on its name, and `rights` prints the line.
- **What a thing's columns are** (`DESCRIBE` of a table, a view or a read). It needs `SELECT` on what it names.
- **The session's own temporary tables,** by their bare names or as `temp.<name>`: those above, and the two that
  DuckDB's reader of text writes the rows it cannot read to. Nothing that lasts may be made with one of those names.
- **A load's file.** The file is the statement's parameter, which the server binds to the file that the account sent
  it: its rows (`read_csv`, `read_json`, `read_parquet`), its bytes (`read_blob`) or what a Parquet file says its
  columns are (`parquet_schema`). A statement that names a file itself is refused.
- **A text kept in a variable and run** (`query(getvariable(...))`). Doing without it was tried and it stays: a
  deploy asks a table that may not be there yet whether it is as its model declares it, and on a catalog the other
  way (make the tables first, then ask) would leave tables behind a deploy that is then refused. Only two variables'
  texts are run. The text is read back on the connection, as the statement that runs it is about to run, and checked
  as the read it is: a text that reads what the account may not is refused there.

**A view's read and a function's read none of these.** The database keeps such a read and runs it later, for whoever
reads the view or calls the function, on their connection. A view that ran a kept text would run whatever the
variable holds on the day it is read, which anybody sets: so a read that is kept runs no kept text, reads no
temporary table and no file, and asks no thing's columns. The review showed an account reading a table it was never
given, and the record of rights itself, through such a view; it is refused now as the view is made. For the same
reason `query` written with a schema is somebody's function and is refused, and no function is made in the file's
`main` under the name of one of DuckDB's own table functions: DuckDB would call it wherever a statement names its
own.

**Each statement of a text of several is checked as it is about to run,** and sent by itself. A deploy keeps a text
in one statement and runs it in the next of the same text, so a check of the whole text before any of it ran would
check the text that the variable held before. The server's DuckDB is told each statement alone, so it runs what was
checked and no more.

**`rights` prints this database's lists.** The deploying account: `CREATE` on each schema, `EXECUTE` on the four
lists, `SELECT` on each table and on each view it makes (there are no owners here, so a deploy that asks what it made
before needs the right like anybody). Each account that loads or refreshes: `EXECUTE` on the list of tables, and
`SELECT`, `INSERT` and `UPDATE` on its ingest's tables and on those its views read, as each is used. Such an account
has no `CREATE`, so it makes nothing lasting (9.3), and a load's record says who ran it by the name in their ticket
(9.12).

**One right was missing from the list on a catalog, on every database that lands in one.** There a table's key is
read from the record of its batches, and that read was not written down with a batch's others: whoever refreshes a
view was not told to be given `SELECT` on the record of each table the view reads. The first refresh through the
server by an account holding its list alone found it. The read is written down now where the check is planned, so
the list of a refreshing account has the line, on Snowflake's Iceberg tables too.

**Closing DuckDB off was tried, and is not built here.** With DuckDB told to open nothing but the catalog's address
and the folders of the test (`allowed_directories`, then `enable_external_access = false`), every case of the
server's test passed, a deploy and a load over Iceberg among them. Without the catalog's address in that list the
catalog is not reached. To build it, the server must know as it starts where each catalog keeps its tables' files
and which key signs it in, so that every catalog is opened before the lock: three more words in `--iceberg`. It turns
no step of the 55, so by the trial's rule it is put to the user: its own pull request, next after this one.

**The downsides.**

- **A view reads what its maker could read on the day it was made.** The maker's right to the tables under a view is
  checked as the view is made, and a reader's right is to the view. Taking the maker's right away afterwards stops
  the next deploy, and not the view. On Postgres the view would stop too.
- **A statement refused in the middle of a text leaves the ones before it run,** inside the transaction that the text
  opened. The connection then closes and DuckDB undoes them. Before, a refused text ran none of itself. On a catalog
  nothing changes: its tables are made outside such texts, after everything has been asked.
- **One more question of the database for each kept text that is run,** and the record is asked for each statement
  of a deploy and a load as it is for a read.
- **`DELETE` is a right that nothing uses yet.** Only a load into the server's own file sends one: its form comes with
  the fifth pull request.

**The proof:** a deploy, a load and a refresh sent to the server by accounts that hold exactly their lists, and refused
before; the loading account refused a deploy, the deploying account refused a load, and an account given nothing
refused a refresh; the load's record naming its account;
each form held to its head and its one read; a text set and run inside one text refused by what it reads; a file
named in a statement refused; a Parquet file, JSON with a delete mark and a CSV with a header of two lines each
loaded by an account holding its list alone, plainly and by its rows, and a wrong row told by its line; a view and a
function that run a kept text or read a temporary table refused as they are made; a function named `query` in
another schema refused, and one made in `main` refused.

### The order of work to version 1

Version 1 is the five pull requests of "Tier and landing" above: at its end the desk's week is played through lite's
server on its DuckDB, over Iceberg tables and over the server's own file, by a test that every pull request runs. The
door that speaks Postgres's protocol, and roles, come after it. Each pull request lands on the user's yes. Where the
work would leave this page, it stops: what stops no step of the 55 is one line in the piece's list of things for
later, and what changes this page is put to the user first.

1. **People, reading and entitlements** (#818), in this order: the record and its check; `SELECT` and `EXECUTE` as
   two rights; `GRANT` and `REVOKE` planned and run on the query's road; the handler, the text file and the memory's
   copy removed; the proof above; then continuous integration, one review, and the user's yes.
2. **Deploy, load and refresh as the person.** It starts from the count of every statement that a deploy and a load
   send (made on 2 January: 253 and 783 statements), tries to do without the kept text, and brings the user the list
   of forms (the section above, asked and not signed). It adds the rights to add to and change a table and to make
   things in a schema. Closing DuckDB off was tried there and is asked as a pull request of its own, next after it.
3. **A query names what is deployed as the database does.**
4. **The week as a test on every pull request,** over Iceberg tables.
5. **The same week over the server's own file.**
