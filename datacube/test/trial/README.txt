THE TRIAL OF 2026-12-26: DATACUBE OVER POSTGRES AND SNOWFLAKE (docs/designs/2026-12-26-query-from-anywhere.md, "Tried by
hand"). A prototype to read and to run by hand, never to land: no test, no guard and no lane knows it.

The page, changed (the commit's own diff):
  datacube/src/runtime-connections.ts, runtime-engines.ts   where a grid runs is decided by its connection, in this one place
  datacube/src/app/sources.ts                               a deployment whose history is on one of the two is offered
  datacube/src/services/browser.ts, lite-planner.ts         a grid's query handed to a runner that is not the tab's DuckDB
  engine-client/src/snowflake-engine.ts                     Snowflake's SQL API from the page (its three ways of sending are what
                                                            the page's times compare; the real sender is engine-client/src/snowflake.ts)
  engine-client/src/doors/lite-server.ts                    lite's server asked by a page of its own origin, with the ticket
  core/.../database/Databases.java                          a page's planner plans such a deployment at all
  core/src/test/.../TrialGridCompanyTest.java               lite's server, Kerberos and a Postgres with alice's and bob's rows,
                                                            left running for the page (bazel run //core:trial_grid_company)

The scripts (each says what it does in its first lines; paths are this container's):
  model.mjs                 the model: an ingest, its history on the database, an access point, and a data space over the table
  site.mjs                  DataCube's own page served with that model
  pg.mjs                    the page in Firefox on Postgres, as alice or as bob, a click at a time, timed
  setup-snow.mjs, insert.py a million trades on the account, in a schema of its own: drop it afterwards, by name
  snow.mjs, again.mjs       the page in Chromium on Snowflake, timed; and the same queries with no page around them
  stopped.mjs, ended.mjs    a query stopped, and a token that has ended
The account's own name, user and key are read from ~/.legendlite as the live tests read them, and are in none of these files.
