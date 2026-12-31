# The story through lite's server and from the browser: where to start

For the second row of section 7 in `HANDOFF.md`. **Nothing here is built.** It was read from the code on 31 December, on #784's branch, and not tried.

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

## The first piece: Postgres, through the server

1. The script hands a session over in eight places, five in `story/s9.py` and three in `story/lakes.py`, each as `opens=L.opens(who)`. Give `Lake` one
   call that answers either `{'opens': ...}` or `{'server': ...}`, and use it in all eight. SQL that a person sends with a tool of their own (`L.sql`)
   stays as it is.
2. A second Postgres in `lakes.py`: its connection says `auth: DelegatedKerberos`, as `connection()` in `test_teams_server_kerberos.py` does.
3. The story's seven accounts as people. The login server knows alice, bob, carol and one more, by a list in
   `testing/src/main/java/com/legend/testing/EmbeddedKerberos.java`.
4. The script goes into the repository as a test, beside `teams_server_kerberos_test` in `python/BUILD.bazel`, so that what passes stays so.

Then Snowflake, through the server: the owner's yes to the token first. It is one token for the second role, which holds one person's rights at a time.
DuckDB is another row of section 7: there the server runs no load, refresh or deploy.

## Done means (a proposal: the owner has not been asked)

The same 55 steps are counted on each database and on each road: Python, the server, the browser. A step that a road cannot do counts against it, as
it does for a database. Postgres through the server is a test that every pull request runs; Snowflake is one of the cloud databases' lane.

## To settle with the owner before the browser's part

Which of the 55 steps a person does in a page. Some are SQL or Python by nature. One page with the list, for their yes.
