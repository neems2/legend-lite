# Lite's server with one DuckDB inside it, for several people, each with their own rights (2027-01-01)

Not yet signed off.

Asked for by the user, 2027-01-01: "Ideally we would do through lite server starting with embedded duckdb so we get a real
deployable duckdb server with lite that can enforce permissions". And before, 2026-12-26: "I guess it doesn't even need to be
single tenant lite server if we have user identity - we use the identity in the current user filter?", then "that is exactly
right we don't want to two hops (lite and warehouse) for this specific usecase".

This replaces the page of 26 December on #686 (`2026-12-26-one-duckdb-many-people.md`, never signed). That page knew an owner,
who may do everything, and readers. Two days later the user signed four kinds of account
(`2026-12-28-who-makes-and-who-loads.md`), and by the old page a team that loads would be an owner and could read and change
every team's tables. This page follows the four kinds. It leaves Iceberg tables out.

## The problem

- **A DuckDB file has no accounts.** Whoever opens it may do everything. So five steps of the desk's week cannot be done on
  DuckDB at all (9.3, 9.12, 9.16, 9.17, 9.26: a loader refused a table of its own, who loaded what, RISK refused the desk's
  tables, Finance refused the desk's product), and `rights` answers "DuckDB has no accounts".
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

Whoever runs the machine starts the server with its one DuckDB and names the entitlements account:

```
java -jar server_deploy.jar --duckdb /data/lake.duckdb --entitlements security --user security:... --user desk_deploy:...
```

The model says what any model says. New is only that a DuckDB connection may open as the person who asks. It is written as
it is on Postgres, with no new grammar; the word says Kerberos, and here it means whoever signed in, by whichever way:

```
RelationalDatabaseConnection desk::Lake
{ store: desk::Store; type: DuckDB; specification: DuckDB { path: '/data/lake.duckdb'; }; auth: DelegatedKerberos; }
```

Then the week goes as it does on Postgres, each person signed in as themselves:

1. `legend-lite rights` prints each account's list for this database, and `security` gives them.
2. `desk_deploy` deploys; `desk_load` loads and refreshes; `desk_ann` reads.
3. `risk_bob` asks the desk's product through lite or with a SQL tool of his own, and is refused the desk's tables by both.
4. `fin_cat` is refused the desk's product until `security` gives it.

## The rulings it rests on

- `2026-12-28-who-makes-and-who-loads.md`: the accounts, and "the invariant is that only the entitlements service cans do any
  entitlements no matter what". "No modes: one rule on every database".
- `2026-12-29-lite-reads-a-product-as-it-is-deployed.md`: `#P{ }` reads the deployed view or function. On this DuckDB too.
- The user, 2026-12-24, on the sign-in: "what's the dumbest most simple we can do ... but with some interface/abstraction to
  plug in real".
- `docs/SERVER_PROGRAM_2026_09_26.md`: always the person's own identity, no service accounts; the server allows or refuses a
  statement and never rewrites one. **One of its rulings changes:** "Entitlements live in the warehouse. Not in legend-lite."
  For this DuckDB they live in lite's server, because it is the database.
- The roads rule: every feature works through lite's server.

## The approach

1. **One DuckDB, named as the server starts.** On a server started with `--duckdb`, a model that names any other database
   inside the server (another DuckDB file, one in memory, H2, SQLite) is refused by name, and so is the server's own DuckDB
   with another `auth`. The rule stands where the server opens a database, so it holds whatever way a request came in.
2. **Everybody is themselves.** Each request has a connection of its own, and on it `current_user` is the name the person
   signed in with, fixed for the connection's life. Nobody signed in, no answer. So a load records who ran it (9.12), and a
   product filtered by `currentUserId()` gives each reader their own rows.
3. **The four kinds of account, by grants, and no owner who may do everything.** The server keeps who may read, add to and
   change each table, read each view, call each function, and make things in each schema. `rights` prints each account's list
   for this database as it does for Postgres and Snowflake. Only the entitlements account gives and takes away, and it is
   named as the server starts. The grants stand in a small DuckDB file of their own beside the lake's, which no model, load or
   deploy can name.
4. **Every statement is checked before it runs, in one of two ways.**
   - **A statement a person wrote, or a query lite planned for them:** one `SELECT`, and every table, view and function in it
     was given to them, read from DuckDB's own parse of the text. This is the warehouse's check. It moves into a library that
     both programs use, never a copy.
   - **A statement of a deploy, a load or a refresh:** the server planned it itself from the model. Lite already tells from
     those statements which tables each reads, adds to and changes, and what a deploy makes: that is how `rights` makes its
     lists. Each is checked against the account's grants before anything runs. SQL text that a model carries inside such a
     statement is checked by DuckDB's parse where it is a `SELECT`, and refused by name otherwise.

   Behind both, DuckDB itself is closed off: it opens no file, address or database but the folder a load is read from.
5. **A deployed function is given values, never a column or a query.** DuckDB writes what a function is given into the
   function's own text, so a column named there would be read from the function's own tables, hidden rows too. The check
   refuses it, and the compiler refuses a `#P{ }` whose value comes from each row on this database.
6. **A door for a person's own SQL.** The warehouse's SQL calls (`/sql/v1`, which its JDBC driver speaks) are served by lite's
   server over this DuckDB, by the same sign-in and the same check. Without it nobody could use a tool of their own here, and
   six steps of the week are SQL by nature (9.3, 9.16, 9.23, 9.26, 9.54, 9.55).

**Why the existing mechanisms cannot do it.** A DuckDB file cannot say no. The warehouse can, for readers, and holds no
compiler; lite's server in front of it would be the two hops the user ruled out. Postgres's own grants do the checking there;
here the server is the database, so the server checks.

## For the owner to decide

| | Decision | Recommended | Its downside |
|---|---|---|---|
| 1 | Who may write | The four signed kinds, by grants, checked per statement. No owner who may do everything | More to build and to get right than "owners write, others read". But with owners, one team's loader could read and change every team's tables |
| 2 | How people sign in first | The warehouse's way, which is there: a name and a password given as the server starts, then a token. Kerberos plugs in at the same one place when the week is played through the server on Postgres, which needs it | Passwords in the server's start-up are for trying it and for small teams, not for a company. A name must mean the same person in both ways. The model's word for it stays `DelegatedKerberos` |
| 3 | A person's own SQL | Yes: the warehouse's SQL calls and JDBC driver on lite's server (point 6). The old page said no | A second API on lite's server to keep. After this lite's server does all the warehouse program does, and the warehouse program stays as it is until you say otherwise |
| 4 | Iceberg tables | Left out of this page. They turn none of the 55 steps, and have their own page | A lake on this server is DuckDB's own file until that page is built |
| 5 | Other databases inside a shared server | Refused on a server started with `--duckdb` (point 1). A server started without it behaves as today, so no test's answer moves | A server with a Kerberos key and no `--duckdb` still answers a model that names a DuckDB in memory. The old page closed that too; it is in `LATER.md` |

## On each road

| Road | What a person sees |
|---|---|
| Lite's server | All of it, from Python (`server=`) and with a SQL tool |
| The browser | DataCube reaches it as it reaches Postgres through the server. Which of the week's steps a person does in a page is the browser piece's own page |
| A page's own DuckDB; Python by itself | As today: no accounts. A connection that opens as the person asking is refused there by name, and why |
| Postgres, Snowflake | As today: their own rights decide |

## The downsides

- **Our code does the protecting.** DuckDB has no users, and its makers call its own locks no replacement for a sandbox. The
  server should run under an account that can read nothing else.
- **The server can read everything in it,** as any database's server can.
- **One machine for all:** its memory and its processors. As many queries run at once as the server is told; the rest wait.
- **A reader gets what was last deployed,** not what the model in front of them says.
- **While the server runs, no other program opens the file.** Every load goes through the server.
- **A grant on a whole schema covers what is added to it later.** A grant on one view or function does not.

## What it will not do

- Iceberg tables, a server for each person, limits for each person, or two servers on one file.
- Tables that lite did not load itself: refused by name, as on every deployment.
- Change Postgres or Snowflake.
- Retire the warehouse program, or change what it does.

## The proof

- **The desk's week, played through lite's server on this DuckDB by its seven accounts,** as a test in the repository that
  every pull request runs: 48 of the 55 steps, the five that a DuckDB file cannot do among them. The seven that wait for later
  pieces fail there as they do on Postgres.
- **No right too many:** each right of `rights`' lists taken away in turn makes something fail (`story/no_right_too_many.py`).
- **A model that lies:** another file, H2, another `auth`, the product with its filter taken out, an ingest that names another
  team's schema. Each is refused, or gets the deployed rows and no more.
- Two people, one query, each their own rows: by a view, by a function with a parameter, by a class over it.
- The warehouse's own tests of the check pass on the library as they pass today, its list of DuckDB's functions among them.
- Tried on 26 December for the old page, not tried again: eight people at once on one statement got no row of another's; a
  reader's statement is checked in 1.5 ms; a connection of one's own opens in under 1 ms.

## Tier and landing

Tier 2. Three pull requests, each useful alone; none needs `run-cloud`.

1. **People and reading.** `--duckdb`, the sign-in, the check as a library, grants by the entitlements account, `rights` for
   this database, products read as deployed, the SQL door. Turns 9.1, 9.16, 9.17, 9.23 and 9.26 on DuckDB through the server.
2. **Deploy, load and refresh as the person,** each statement checked. Turns 9.3 and 9.12, and lets the rest of the week be
   played there.
3. **The week as a test** on every pull request, through the server on DuckDB.

One new register row (on this database the server checks every statement, and `#P{ }` takes values alone), and two amended:
`deployment-element` and `access-points-as-views`. No test's answer moves. Any that would goes to the user first.
