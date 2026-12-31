# The week through lite's server and from the browser: where to start

For pieces 2 and 3 of `GOAL.md`. **Nothing here is built.** It was read from the code on 31 December, on #784's branch, and not tried.

## What there is to build on

- **A company in one test.** `//python:teams_server_kerberos_test` starts a login server, a Postgres that trusts it, lite's server, and signs three
  people in. The class is `core/src/test/java/com/legend/server/KerberosTeamsPostgresTest.java`: `EmbeddedKerberosPostgres` is the login server
  and the database, `Served.on(...)` is lite's server. It then runs a Python program, which finds in its environment `LITE_ADDRESS`,
  `LITE_POSTGRES_PORT` and, for each person, `TICKETS_OF_<NAME>`. It runs on Linux x86-64 alone.
- **A person's session.** `load`, `refresh`, `deploy` and `run_query` take `server=` where they take `opens=`. `python/tests/test_teams_server_kerberos.py`
  makes one from a person's tickets: `ll.LiteServer(address, signs_in=ticket)`. For Snowflake it is
  `ll.LiteServer(address, snowflake=lambda: ("PROGRAMMATIC_ACCESS_TOKEN", token))`.
- **A page.** DataCube has buttons on a deployment that load a file, refresh and deploy, and a person opens tables, products and data spaces in it.
  `datacube/test/snowflake/snowflake.mjs` drives that on Snowflake, with lite's server and without; `datacube/test/history/history.mjs` on the page's
  own DuckDB; `KerberosDataCubePostgresTest.java` drives queries on Postgres through the server.

## Piece 2, first on Postgres

1. The script hands a session over in ten places, seven in `story/s9.py` and three in `story/lakes.py`, each as `opens=L.opens(who)`. Give `Lake` one
   call that answers either `{'opens': ...}` or `{'server': ...}`, and use it in all ten. SQL that a person sends with a tool of their own (`L.sql`)
   stays as it is.
2. A second Postgres in `lakes.py`: its connection says `auth: DelegatedKerberos`, as `connection()` in `test_teams_server_kerberos.py` does.
3. The week's seven accounts as people, and the entitlements account, which gives rights by SQL. The login server knows alice, bob, carol and one more, by a list in
   `testing/src/main/java/com/legend/testing/EmbeddedKerberos.java`.
4. The script goes into the repository as a test, beside `teams_server_kerberos_test` in `python/BUILD.bazel`, so that what passes stays so.

Then Snowflake, through the server: the owner's yes to the token first. It is one token for the second role, which holds one person's rights at a time.
DuckDB is piece 4, through the server and from the browser: there the server runs no load, refresh or deploy today.

## Done means

`GOAL.md` says it: the same 55 steps on each database and by each road. A step that a road cannot do counts against it, as it does for a database. Postgres through the server is a test that every pull request runs; Snowflake is one of the cloud databases' lane.

## Piece 3: settle with the owner first

Which of the 55 steps a person does in a page. One page with the list, for their yes. A first proposal, for that page to improve:

- **In a page:** deploy (9.2 9.20 9.47 9.49 9.50); load (9.4 9.5 9.7 9.11 9.18 9.33 9.38 9.38b 9.46); see what has landed and what the day waits for
  (9.12 9.27); open the desk's and RISK's products and data spaces (9.6 9.10 9.14 9.15 9.19 9.24 9.29 9.31 9.34 9.35 9.37 9.39 9.41 9.42 9.44 9.48
  9.51 9.57); be refused what one may not read (9.17); refresh (9.22); see which day a product is of, and that it has changed (9.21 9.25 9.28 9.32 9.45
  9.58); and, once they are built, take a delivery back (9.43), read what a column means (9.13), and ask for the past (9.53).
- **Not in a page:** the administrator's list of rights (9.1), what is SQL by nature (9.3 9.16 9.23 9.26 9.54 9.55), the job that a scheduler runs
  (9.30), what a file must not have in it (9.14c), and, until its page says otherwise, who still reads a column (9.52). These are done as they are done in life, within the same
  week, and count.

What to look for early: whether the page takes 60 files in one load, and whether it shows which day a product is of. Its file field takes several
files (`datacube/src/ui/deployment-commands.ts`). Nothing in its code reads the day.
