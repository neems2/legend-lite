# Lite's server with one DuckDB for many people, each seeing their own rows, over Iceberg tables too (2026-12-26)

Not yet signed off.

Asked for by the user, 2026-12-26: "I guess it doesn't even need to be single tenant lite server if we have user
identity - we use the identity in the current user filter?", and then: "that is exactly right we don't want to two hops
(lite and warehouse) for this specific usecase".

## The problem

- **DuckDB does not know who is asking.** A data product filtered by `currentUserId()` answers each person their own
  rows on Postgres and on Snowflake. On lite's server with DuckDB everybody is `duckdb` (tried 2026-12-26), so it
  answers nobody theirs.
- **An Iceberg table has no row rules at all.** Whoever may read its files reads every row. Legend Studio's own DataCube
  reads one that way: it signs in as the person and copies the whole table into their browser
  (`LegendDataCubeDuckDBEngine.ingestIcebergTable`).
- **Lite's warehouse knows people but holds no compiler,** so lite's server in front of it would be two hops.
- **A load into a DuckDB file through lite's server is refused:** the last gap in "everything through the server"
  (step 7 of `2026-12-26-query-from-anywhere.md`).
- **A database inside a server that many people reach is a way into that server.** A model may name any DuckDB file, and
  the set-up SQL that an H2 connection carries runs as written (tried 2026-12-26). That is right on one's own computer,
  the only one the server listens to unless told otherwise. It is not right on a shared one.

## What people do with it

An owner starts the server with its DuckDB and, where the tables shall be Iceberg tables, with their catalog:

```
java -jar server_deploy.jar --kerberos-keytab lite.keytab --duckdb /data/desk.duckdb --owner alice \
  --iceberg 'uri=https://catalog.example.com/api/catalog warehouse=desk'
```

The model says what any model says. New is only how the connection signs in, as the person who asks:

```
RelationalDatabaseConnection trades::Server
{ store: trades::Store; type: DuckDB; specification: DuckDB { path: '/data/desk.duckdb'; }; auth: DelegatedKerberos; }

DataProduct trades::Desk
{
  title: 'Desk'
  accessPoints: [
    tables ('Its tables') [
      mine ('My positions'): LH(|#I{trades::Trades.POSITION}#->latest()->filter(p|$p.TRADER == currentUserId()))
    ]
  ]
}

Deployment trades::OnServer
{
  deploys: [ trades::Trades, trades::Desk ];
  history: trades::Server as Iceberg(catalog=trades::Lake, namespace='desk');
}
```

`trades::Trades` is an ingest like any other, which owners load by the calls they have on Postgres. `as Iceberg` and the
catalog's connection are those of `2026-12-27-iceberg-tables.md`. Without them the tables stand in the server's own
DuckDB file, and the rest is the same.

alice deploys it once and says who may read it: `GRANT SELECT ON SCHEMA trades__desk TO desk_readers`. From then on
carol asks for `#P{trades::Desk.mine}#`, or for a class mapped over it, in DataCube, from Python or from a page's own
code, and gets carol's rows. dave gets dave's. Someone who was given nothing is refused, by name.

## The rulings it rests on

- The user's two answers above; "users are not going to be able to create stuff" (2026-12-25); and for the sign-in
  "what's the dumbest most simple we can do ... but with some interface/abstraction to plug in real" (2026-12-24).
- 2026-12-26: "We should refuse matview and data product on anything we don't own/load ourselves that should stay an
  invariant". So the tables here are those that lite loads, in DuckDB's own file or as Iceberg tables.
- `docs/SERVER_PROGRAM_2026_09_26.md`: always the person's own identity, no service accounts; what a person may see is a
  view, and the server never rewrites a statement. **One of its rulings changes:** "Entitlements live in the warehouse.
  Not in legend-lite." For this DuckDB they live in lite's server, because it is the database.
- The roads rule. This replaces step 7 of the page on querying from anywhere.

## The approach

1. **One DuckDB, named as the server starts, and no other database inside the server for a model to name.** Another
   DuckDB file, one in memory, H2 or SQLite is refused by name, and so is the server's own with another `auth`. The rule
   stands where the server opens a database, so it holds whatever way a request came in. It holds without `--duckdb` too
   as soon as the server is shared: it has a Kerberos key, or listens to more than its own computer. A page has its own
   DuckDB for what those were for.
2. **Everybody is themselves.** Each request has a connection of its own (under 1 ms to open), and on it `current_user`
   is the name in the caller's Kerberos ticket, without its realm where that is the server's own. Names are exact, as
   they are in a ticket: `carol` and `Carol` are two people, for the filter and for what was granted alike. No ticket,
   no answer. Another way to sign in plugs in at that one place. The name is fixed for the connection's life. That is
   new: the warehouse's is asked again for each row, so DuckDB cannot use it to skip other people's data. It is the
   difference between 1.7 s and 20 ms below.
3. **What was deployed answers, never what a request says.** The model travels with each request, so anyone can send any
   model. On this database `#P{ }` therefore reads the deployed view or function, for owners too. One that is not
   deployed is refused by name, never worked out from the request instead. The connection in the model tells the
   compiler so (a DuckDB with `auth: DelegatedKerberos`), and no setting of the server's reaches it.
4. **Each statement of a reader is checked before it runs:** one SELECT, and every table, view and function in it was
   given to them. This is the warehouse's check. It moves into a library both programs use, never a copy. Behind it
   DuckDB itself is closed off: it opens no file, address or database but the folder a load is read from and the lakes
   it was started with.
5. **A deployed function is given values, never a column or a query.** DuckDB writes what a function is given into the
   function's own text, so a column named there is read from the function's own tables, its hidden rows too. The check
   refuses it. The compiler refuses it as well, for owners too: a `#P{ }` whose value comes from each row
   (`#P{trades::Desk.since($p.QTY)}#`) would get a wrong answer from this database, so it is refused by name here.
6. **Owners say who may read,** in Postgres's manner: `CREATE ROLE`, `GRANT desk_readers TO carol`,
   `GRANT SELECT ON ...`, `REVOKE`, `SHOW GRANTS`. The warehouse has them already. New is one call that takes such a
   statement from an owner, with a command and a Python function for it. As in Postgres, a name written without quotes
   is in small letters, so Carol is granted as `"Carol"`. A name that is no role's is a person's, and never both: a
   ticket with a role's name is refused, and no role takes a name that holds a grant. The grants stand in a small DuckDB
   file of their own beside the server's, which no model, load or deploy can name. A tag in the model was not chosen, as
   people change more often than models. Nor was "everybody who signs in", which would open a product with no filter to
   all.
7. **Owners load, refresh and deploy** by the calls they have on Postgres. Everyone else only reads. The tables
   themselves (`#I{ }`, a class mapped straight onto a table) are the owners'; a class is a reader's where it is mapped
   over a data product.
8. **Iceberg tables, by the catalogs the server was started with.** It signs in with its own key, from its environment,
   whatever variables a model names for one. A model that names another catalog is refused by name, so the key never
   goes to an address that a model says. The catalog tells DuckDB which version is the newest and hands it a short-lived
   key to that table's files. Reading by the files' own path is not offered: it is twenty times slower, and DuckDB has
   to guess the newest version. A deployed view over several such tables could show one a batch behind the other while a
   load lands. Here the server asks for the last batches first and leaves them on the request's connection, where the
   view finds them. Which ingests it asks, in which order and where their records stand, is kept beside the view when an
   owner deploys it, written by the deploy's plan. A request's model has no say in it, and like the name of who is
   asking these statements are the server's own, so the check of point 4 is about the reader's statement alone. The
   connection lives for one request, so what the view finds there is never old.
9. **"My desk's rows"** needs a table of who is on which desk. It is a dataset like any other, which owners load, and
   the filter asks it with `exists`.

## Tried, 2026-12-26

A table of 20 million rows in ten files on S3, a reader's own part 20,000 of them; DuckDB 2.0.1, four processors. The
first query of a new server took 0.9 to 2.3 s; these are the ones after it.

| Tried | Got |
|---|---|
| My rows, by the catalog | 11 to 15 ms |
| My rows, by the files' path | 230 to 280 ms; 450 to 480 ms with the name asked for each row |
| My desk's rows, over 20,006 members | 14 to 31 ms; 1.6 to 1.9 s with the name asked for each row |
| A catalog that takes 50 ms to answer | 115 to 119 ms |
| Eight people at once, one same statement, 60 times each | nobody got another's row; the middle one 51 ms, the slowest 91 ms |
| The check of a reader's statement | 1.5 ms |
| A local file, another folder of the bucket, another address, another database | DuckDB refuses each itself. The catalog's own address only the check refuses |
| Over a view, a reader's own condition that fails on a hidden row: 285 calls, 66 functions | none ran on one, so no error tells a hidden value |
| To a function, a value that names a column of its table | a whole hidden row came back in an error, until the check of point 5 refused it |
| A new version of the table | seen at once by a connection already open |
| A deployed view over two Iceberg tables that finds the last batch on its connection (2026-12-27) | right for each batch it was told; 33 ms, and 38 ms where it was told none and looked for itself |
| Loads into Iceberg tables from a DuckDB closed off as in point 4, on disk and on S3 (2026-12-27) | they land; another catalog's address, another folder of the bucket and a local file are refused by DuckDB itself |

The catalog was a stand-in on the same machine; for the last two rows it was a real one, Apache Polaris, there too.

## On each road

| Road | What a person sees |
|---|---|
| Lite's server | all of it, from DataCube, a page's own code and Python |
| A page's own DuckDB; Python by itself | a connection that opens as the person who asks is refused by name, and why: whoever holds the files reads every row |
| Postgres, Snowflake | as today: their own rights decide |

## The downsides

- **Our code does the protecting.** DuckDB has no users. Its makers call its locks no replacement for a sandbox, so the
  server should run under an account that can read nothing else.
- **The server can read everything in it,** as any database's server can, and it holds the catalog's key. Give that key
  a right to those tables alone.
- **One machine for all:** its memory and its processors. As many queries run at once as the server is told; the rest
  wait.
- **A reader gets what was last deployed,** not what the model in front of them says. A deploy after a change is a step
  to remember.
- **A grant on a whole product covers what is added to it later,** an access point with no filter too. A grant on one
  view or function does not.
- **The table of who is on which desk has to be kept right,** by whoever loads it.
- **While the server runs, no other program opens the file.** Every load goes through the server.
- **Every question asks the catalog for the newest files,** twice, so a slow catalog slows each one. Keeping its answer
  for a minute took 9 to 14 ms in place of 115 to 119, but two tables of one load could then be a minute apart.
- **About 86 MB more beside the server** for Iceberg tables: DuckDB's own three add-ons. Their other downsides are on
  their own page.

## What it will not do

- A server for each person. It would be no safer, as every one of them holds the same key. It only keeps heavy queries
  apart, and the same program can be started so later.
- Tables that lite did not load itself, Iceberg or not. The server refuses them by name, as every deployment does.
- Iceberg straight from a page or from Python by itself. That is on the page on Iceberg tables, and gives nobody rows of
  their own: whoever holds the files reads every row.
- Limits for each person, two servers on one file, or the warehouse's own SQL calls on lite's server.
- Change Postgres or Snowflake, where `#P{ }` goes on reading the tables, so a reader who was given the view alone is
  refused through lite. Point 3 would mend that too: its own step, on the user's word.

## The proof

- Two people, one query, each their own rows: by the view, by a function with a parameter, by a class over it, and by
  the desk's table; from DataCube, Python and a page's own code. Someone given nothing is refused; someone with no
  ticket too.
- A model that lies: another file, H2, another `auth`, the same product with its filter taken out. Refused, or the
  deployed rows and no more.
- Each row of the table above that ends in a refusal, as a test. A function whose parameter sits inside an `exists` is
  given a column in every way a reader could write one, and by a `#P{ }` in a filter. The check itself is tried with
  every function DuckDB has. (#685 closed the three holes that these trials found in the warehouse.)
- Two people whose names differ by a capital; a ticket with a role's name.
- One statement prepared on two people's connections, and many people at once.
- A load, a refresh and a deploy by an owner on this DuckDB, by the cases every other way of running them passes.
- The same two people over Iceberg tables with Apache Polaris, on every pull request. A deployed view over several of
  them is asked while loads land, and never shows two batches at once, nor an older one because a reader's model names
  other ingests or another namespace. A model that names a catalog of its own is refused, and no key goes there.

## Tier and landing

Tier 2, three pull requests, each useful alone; none needs `run-cloud`.

1. The server's DuckDB with people: point 1 first, then the sign-in, the check, products read as deployed, a deploy, who
   may read. DataCube, Python and a page's code reach it as they reach Postgres through the server.
2. Loads and refreshes by owners.
3. Iceberg tables, once DuckDB writes them (step 2 of their page).

One new row in the register (on this database `#P{ }` answers what was deployed, and takes values alone), and two
amended: `deployment-element`, and `access-points-as-views`, since a view deployed here leans on two things that the
server says on each request's connection: who is asking, and the last batches. One test's answer moves, by point 1: a
server with a Kerberos key answers a request on a DuckDB in memory today, with a ticket or without (`BusyTest`), and
will refuse it. Any other that moves goes to the user first.
