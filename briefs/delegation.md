# Your task: design how lite's server runs each request in the database as the caller (auth delegation)

A design only: one short page with the choices for the user. No product code before the user signs it (`AGENTS.md`,
"Design first"). After the sign-off, which the lead will pass on with the user's own words, this session builds it.

## The user's words (2026-12-24)

On `currentUserId()` in deployed views and functions: "I mean we need currentUserId in views and udtfs that how we do
row level permissions no!". Then: "We need views and functions to respond with the rows of the user that is querying -
a lot of our code queries from wasm and python build in on client side / Server needs to do auth delegation as the
original user".

So: row-level permissions are written with `currentUserId()` in the database's own views and functions, and they hold
when the database session is the user's. A client that plans in the browser or in Python and sends the SQL on the
user's own connection already is that user. Lite's server is not: today every request it runs is lite's own database
user. That is what this page fixes.

## What exists (read it, do not take this from me)

- **Step 3, access points as views and functions:** draft pull request #562, branch
  `claude/deephaven-access-point-views`, session `session_01XmdJ7mQP7e6p5exsTok3L5`. It is making `currentUserId()`
  answer "the database user of the session that runs the query". On Postgres a deployed function keeps its owner's
  rights on the tables and reads the reader as `session_user`; that session is measuring what a view and a function
  answer after a direct sign-in, after `SET ROLE` and after `SET SESSION AUTHORIZATION`. Its measurements are a
  constraint on you: ask the lead for them rather than repeat them. Expect: on Postgres the delegated session has to
  be signed in as the user, since a role taken with `SET ROLE` is not seen by such a function.
- **The clients:** the planner compiled for the browser (`//wasm:engine_planner`, `engine-client/`) and the Python
  package (`python/legend_lite/`). Find out how each reaches a database: on a connection of the user's own, or
  through lite's server. Say exactly which paths already run as the user and which go through the server.
- **The server:** `core/src/main/java/com/legend/server/` and how exec makes every session (`AGENTS.md`, the
  execution tenet; `JdbcSurfaceCensusTest.REGISTER`; `com.legend.database.Databases`). What a request carries today,
  what the server reads of a model's connection (its authentication), and where it would learn who is calling. The
  phase's signed page says "lite's server does not know who is calling" and that loading is a command.
- **Upstream, read and not recalled:** how legend-engine signs in to a database as the caller. In the pinned sources
  look for the authentication strategies of a relational connection (delegated Kerberos, OAuth, middle-tier user and
  password, Snowflake's key pair, Google's workload identity and default credentials) and the newer credential and
  connection-factory modules. Write down what each says in a model and what the engine does with it. Which of them
  lite's parser already reads, refuses by name, or ignores.

## What the page must answer, each choice with a recommendation and its downside

1. **How the server learns who is calling:** what a request carries (a bearer token of the user's single sign-on, a
   Kerberos ticket), who checks it, and what a request without one does. Invent no sign-in system of lite's own.
2. **How the server becomes that user at each database lite lands history on and deploys views to:** Snowflake,
   BigQuery, Postgres, Databricks (its loads wait on a test account), and what DuckDB and Deephaven, which have no
   users, answer for `currentUserId()` and whether a row-level access point is refused there by name. For each:
   what the database needs set up, what the user's token must be, what it costs a request (measure a sign-in by hand
   where a test account allows; label what you could not measure). The session must be the user's in the way the
   views session measured, or the row-level filter is wrong: that rules mechanisms in or out.
3. **Sessions:** one session a user, how long it is kept, what is shared between users and what never is. A plan
   stays SQL and data only and names no user (`AGENTS.md`, G4 and G11); say where the user enters and that nothing
   planned or cached for one user can answer another.
4. **What is not delegated:** `load`, `deploy`, `refresh`, `check`, `publish` are commands an operator runs as
   themselves. Say so, or say why not.
5. **Secrets:** a token is never in a model, a plan, a log or an error's text; where it lives and for how long.
6. **The smallest first version** that gives the user row-level permissions through the server, and what is refused
   by name until later. Phases the user can stop after.
7. **The proof:** what is tested with two users on Postgres here, and what a cloud test account with one user can
   and cannot show.

Also bring, for the lead to ask the user: what you need to know about their setup that changes the design (their
single sign-on, which databases first), each with what you would assume if they do not say.

## Deliverable

`docs/designs/2026-12-24-server-auth-delegation.md`: one page in the form of `docs/designs/README.md`, with an example
a user can read, plain English, wrapped at 120 columns, "Not yet signed off." in the sign-off line. One draft pull
request on your branch that holds only the page. Once its CI is green, the one review. Then report to the lead: the
choices as a numbered list, each with its downside and your recommendation, and the questions for the user. Then wait
for the sign-off before any product code. Keep it lean: the user reads this page.
