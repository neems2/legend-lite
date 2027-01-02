# The one goal: the desk's week, all 55 steps, working for real

**All 55 steps of the trading desk's week pass on DuckDB, on Postgres and on Snowflake: from Python, through lite's server, and from the browser,
in one build of `main`. Until they do, nothing else is worked on.**

The owner, 31 December 2026: "Yeah I want focus on end to end 55 - end to end working for real". And the day before: "I want you to work carefully
and expertly in the right order to get step by step done provably - and I want it all to be real like real teams would do".

## The week, in short

A trading desk gets three files of trades and one of prices every evening. Lite loads them, a view joins them, and the desk publishes a data product.
**RISK**, a second team, relies on that product every morning: it joins its own limits to it, keeps the answer as a view, and publishes a product of
its own. **A third person**, in Finance, reads RISK's number. Then the week goes as weeks go: a file is late, one is empty, New York is shut, one is cut
in half, a price is wrong, the files get a new column, a column is renamed, and somebody asks for the month end as it was reported.

## What "for real" means

| | |
|---|---|
| People | Seven accounts, each in a session of its own: the desk's `desk_deploy`, `desk_load`, `desk_ann`; RISK's `risk_deploy`, `risk_load`, `risk_bob`; Finance's `fin_cat`. Each has the rights that lite's `rights` prints for it, and only the company's entitlements account gives them. One right is not on lite's list: RISK's analyst reads RISK's own tables. On Snowflake the seven are roles of the one test user, each with its own rights: more users take an administrator of that account, which the owner is not |
| Teams | Each has its own model. RISK holds the desk's public file, and never sees the desk's feeds, views or rules |
| Files | CSV and Parquet on disk, up to 60 in one load |
| Databases | A Postgres server, the Snowflake test account, and DuckDB: a file, and lite's server over it where people need accounts |
| Roads | From Python. Through lite's server, each person signed in as themselves. From the browser, in DataCube, where a person would do that step in a page. What nobody does by that road is done as it is done in life, within the same week, and counts: SQL sent with a tool of one's own, the administrator's list, a scheduler's job |
| Right answers | Worked out in plain Python (`story/week.py`), which asks neither lite nor a database, and compared value by value |
| What does not count | A way round, and what stands on a copy made by hand. A step that a database, or a road, cannot do is not passed |

**A step passes when that person can do that thing.** Never by an easier check, a stand-in, a right too many, or a command that is there and does
nothing. A check may only come to ask for more.

## Where it stands

**From Python,** played by `story/play.sh`, `main`'s lines with steps 2 to 7 on 1 January, the others on 31 December:

| Of 55 | DuckDB | Postgres | Snowflake |
|---|---|---|---|
| `main` before the seven steps (adba593a28) | 14 | 17 | 16 |
| `main` with step 1 on it (ed66446901, 31 December 18:35 UTC), played with its own package on all three | 16 | 19 | 18 |
| `main` with step 2 on it (9ce3583aef, 1 January 00:38 UTC), played with its own package on all three | 20 | 24 | 25 |
| `main` with step 3 on it (3234dd8026, 1 January 03:19 UTC), played with its own package on all three | 22 | 26 | 27 |
| `main` with step 4 on it (bdde410d2b, 1 January 12:16 UTC), played with its own package on all three | 36 | 40 | 41 |
| `main` with step 5 on it (e20a01267e, 1 January 14:23 UTC), played with its own package on all three | 38 | 42 | 43 |
| `main` with step 6 on it (8f36c67f5c, 1 January 15:18 UTC), played with its own package on all three | 43 | 47 | 48 |
| `main` with step 7 on it (37fbabe70e, 1 January 16:34 UTC), played with its own package on all three. It turns no step from Python | 43 | 47 | 48 |
| `main` with all seven steps and step 7's proofs on it (4db0f8a33d, 1 January 16:48 UTC), played with its own package on all three. Piece 1 is done | 43 | 47 | 48 |
| **`main` now: piece 4's first pull request is on it (#818, 40e8ef0edd, 2 January), played with its own package on all three that day. It turns no step from Python: it is the server's road** | **43** | **47** | **48** |

**On DuckDB over Iceberg tables, from Python: 41 of 55,** played on 1 January with the package of 4db0f8a33d and a catalog of the play's own (`story/play.sh <package> iceberg`, with `STORY_POLARIS` naming `bazel-bin/testing/polaris`). It is the first play of the week over Iceberg tables from anywhere. Two fewer than on DuckDB's own file, both of one cause: 9.14 and 9.15, where RISK holds the desk's published file and nothing else. `publish` writes `history: desk::Con;` and leaves out that the tables are Iceberg tables and the catalog's connection, so the reader's session is never signed in to the catalog. Every other step answers as on the file.

**Through lite's server: none played yet. From the browser: none played yet.** Parts of it are tested there (`HANDOFF.md`, section 13).

**Lite's server on its own DuckDB, 2 January.** On `main` (#818, on the owner's "Yes land and keep going, this is excellent work, let's get it to done!"): a server started with `--duckdb`, `--entitlements`, `--iceberg` and a Kerberos keytab answers each person as themselves; a person reads a product only once it is given to them; the entitlements account gives and takes rights with `GRANT` and `REVOKE` in `#SQL{ }#`; the record of rights says who gave what and survives a restart; `rights` prints each reader's list. `main`'s CI was green after the landing (63 passed). In the draft #831, on top: a deploy, a load and a refresh sent to the server run as the person, each statement checked, by accounts that hold exactly the lists `rights` prints. The week itself is not played through the server until the fourth pull request, so the count there stays "none played".

Each line but `main`'s is what `main` should pass once that step is on it. On DuckDB and Postgres every line was played, with the package that CI built of
that step. On Snowflake `main`'s line and the last were played, and the lines between are worked out from what each step brought elsewhere.

Step 4 brings so many because until then RISK cannot keep a view on the desk's product. The script then makes a copy by hand, so that the rest of the week
can be played, and what stands on that copy counts as not passed.

**After each landing, play the week again with `main`'s own package, and write what it says here.** Only what is on `main` counts as done. If a number is
lower than this table's, something broke: stop and find it.

## The 55 steps

"Waits for" says what makes it pass: nothing (it passes on `main` today), a step of the seven, or a piece of the list below. The numbers are the
script's. It also shows a few ways round and one wish, which are not counted. Until step 5 there is no public file, so RISK's steps are played with the desk's
whole model in RISK's hands: 9.14 and 9.14c count for that.

| Step | Who | What they do, and what must be true | Waits for |
|---|---|---|---|
| | | **Monday 23 November: the desk brings in its feed** | |
| 9.1 | Administrator | Asks lite which rights each account needs, and gets a list for each: who deploys, loads, refreshes, reads | |
| 9.2 | desk_deploy | Deploys two feeds, a view that joins them, and a product | |
| 9.3 | desk_load | Is refused when it tries to make a table of its own | On DuckDB, piece 4 |
| 9.4 | desk_load | Loads four weeks of trades: 60 CSV files in one load, 240 rows | Step 2 |
| 9.5 | desk_load | Loads four weeks of prices: 20 files in one load, 60 rows. They are Parquet, and CSV on Postgres until piece 8, which 9.38b counts for | Step 2 |
| 9.6 | desk_ann | Reads the product: the view has followed by itself, and every number is right | |
| 9.7 | desk_load | Loads Monday evening's three files of trades in one load | Step 2 |
| 9.10 | desk_ann | Reads Monday in the product | |
| 9.11 | desk_load | Runs the evening's job again by mistake: nothing lands twice | |
| 9.12 | desk_load | Sees what has landed: when, from which file, how many rows, by which account | Step 2. On DuckDB, piece 4 |
| | | **Tuesday morning: RISK wants to rely on it** | |
| 9.13 | risk_bob | Finds the product in the database, and what each of its columns means | Piece 7 |
| 9.14 | risk_bob | Holding the desk's public file and nothing else, asks the desk's class | Step 5 |
| 9.14c | risk_bob | That file has none of the desk's feeds, views or rules in it | Step 5 |
| 9.15 | risk_bob | Asks by the name of the desk's data space alone | Step 3 |
| 9.16 | risk_bob | Is refused the desk's own tables, by SQL | On DuckDB, piece 4 |
| 9.17 | risk_bob | Is refused them by lite too | On DuckDB, piece 4 |
| 9.18 | risk_deploy, risk_load | Deploy RISK's own model beside what the desk gave them, and load RISK's limits | |
| 9.19 | risk_bob | Joins RISK's class to the desk's, and asks what is over its limit | Step 3 |
| 9.20 | risk_deploy | Keeps that answer as a view, with a product and a data space on it | Step 4 |
| 9.21 | risk_load | Asks lite whether Monday is complete, so that its job may start | Step 6 |
| 9.22 | risk_load | RISK's scheduled job brings its view up to date | Step 4 |
| 9.23 | fin_cat | Reads RISK's product in SQL | Step 4 |
| 9.24 | fin_cat | Asks RISK's data space, by RISK's class, in Python | Step 4 |
| 9.25 | fin_cat | Asks lite whether that number is Monday's | Step 6 |
| 9.26 | fin_cat | Is refused the desk's product, which they have no right to yet. After this step they are given it | On DuckDB, piece 4 |
| | | **Tuesday evening: New York's file does not come until Wednesday morning** | |
| 9.27 | desk_load | The evening's last load says what the day still waits for | |
| 9.28 | risk_load | At 06:00 is told that the last complete day is Monday, and does not start | Step 6 |
| 9.29 | desk_ann | Reads Monday still, and never half of Tuesday | |
| 9.30 | desk_load | The desk's own job of 06:00 fails, naming the feed and the day, so that its scheduler tells somebody | Piece 5 |
| 9.31 | All three teams | 09:10, the file lands: the desk's product, RISK's and the third number are Tuesday's, and right | Step 4 |
| 9.32 | fin_cat | Lite says that it is Tuesday's | Step 6 |
| | | **Wednesday evening: the file of prices is empty** | |
| 9.33 | desk_load | The load is stopped, unless the desk says that the file may be empty | Step 1 |
| 9.34 | desk_ann | Nobody is shown Wednesday's trades at Tuesday's prices | Step 1 |
| 9.35 | All three teams | The right file comes: every number is Wednesday's, and right | Step 4 |
| | | **Thursday 26 November: New York is shut** | |
| 9.37 | All three teams | The desk's job knows the calendar, and calls Tokyo's file the last. The day is complete: every number is Thursday's, and right | Step 4 |
| | | **Friday evening: London's file is cut in half** | |
| 9.38 | desk_load | The file is refused whole, by its name and the line | On Snowflake, step 2 |
| 9.38b | desk_load | So is half a Parquet file, as a broken file | On Snowflake, step 2. On Postgres, piece 8 |
| 9.39 | desk_ann | Goes on reading Thursday | |
| 9.41 | All three teams | The file comes whole: every number is Friday's, and right | Step 4 |
| | | **Monday 30 November, month end: one price is ten times too high, and is reported on Tuesday morning** | |
| 9.42 | fin_cat | Reads the report, with the wrong price in it | Step 4 |
| 9.43 | desk_load | Takes the delivery back: the prices are as they were before it | Piece 6 |
| 9.44 | All three teams | The right file comes: all three numbers are right again | Step 4 |
| 9.45 | risk_load, fin_cat | Are told that Monday has changed since they read it: a number that went up | Step 4 |
| | | **Tuesday 1 December: the desk's files have a new column, VENUE** | |
| 9.46 | desk_load | The evening goes on, and the load says that it did not read VENUE | Step 2 |
| 9.47 | desk_deploy | Adds VENUE to the feed and the product, and deploys | |
| 9.48 | All three teams | Nobody was given a right again, and every number is Tuesday's, and right | Step 4 |
| | | **Wednesday 2 December: the desk wants VALUE to be called USD** | |
| 9.49 | desk_deploy | Renames it: refused, since others read it | |
| 9.50 | desk_deploy | Puts the new name beside the old, and moves its class to it: deployed | |
| 9.51 | risk_bob, fin_cat | Change nothing, and all they ask is still right | Step 4 |
| 9.52 | The desk | Asks who still reads VALUE, before it takes it away | Piece 7 |
| | | **Thursday 3 December: "the positions at 30 November, as we reported them on 1 December"** | |
| 9.53 | fin_cat | Asks the desk's product as it stood at that hour, in Python | Piece 9 |
| 9.54 | fin_cat | The same in SQL | Piece 9 |
| 9.55 | fin_cat | RISK's product, as it stood then | Piece 9 |
| 9.57 | fin_cat | Today's numbers are still today's | Step 4 |
| 9.58 | risk_load, fin_cat | On every other morning too, lite told both which day they had: 14 questions | Step 6 |

## The work, in this order, and nothing else

**The order changed on 1 January, on the owner's word:** "Ideally we would do through lite server starting with embedded duckdb so we get a real
deployable duckdb server with lite that can enforce permissions". So the server's road starts with piece 4, DuckDB inside lite's server for several
people, whose page goes to the owner first. Pieces 2 and 3 (Postgres and Snowflake through the server, then the browser) come after it, and the
rest as the table has them. Piece 1 is done (above).

**And the owner's answers on that page, the same day:** "Can start with user/pass but let's make sure kerb works for real with same kerby setup? We
need duckdb to be first class"; "Lite's server already serves #sql - maybe we want a duckdb dialect of that but not a new mechanism"; "I would
prioritize iceberg over duckdb own file"; "Yes that's fine to refuse only with duckdb server flag"; and then "I mean if it simplifies let's only do
kerberos I'm fine with that" and "Why can't we do the grants and revokes in #sql?". And on the week's accounts: "Why do users have deploy
accounts? That's not allowed is it? We said only platform creates?" So: `desk_deploy` and `risk_deploy` are the platform's logins, one for each
app, which no person and no team holds, as signed on 28 December; where this page says "the desk's `desk_deploy`" it means the one that
deploys the desk's app. And: "So lite is going to feel like database server as much as possible right?", then, of the two things that would
make it so, "Put those two as follow ups of our plan for this": after piece 4's four pull requests come a query that names what is deployed as
the database does (`trades__desk.positions`), and a door on lite's server that speaks Postgres's protocol (JDBC, ODBC), which gets a page of
its own. Neither turns a step of the 55. Then the owner's own idea for what writes, "a SELECT that turns into a insert as select": a statement that
writes is a short head and one read, and the read is checked by DuckDB's own parse (tried on DuckDB 2.0.1). **The page is signed and on
`main`** (#809, merged 1 January as 3d850fecb3): "Let's do it", asked "Shall I move naming-as-tables ahead of the week's test, and do you
then sign the page?" So piece 4 is five pull requests, in this order: people and reading over Iceberg tables; deploy, load and refresh as
the person; a query names what is deployed as the database does; the week as a test through the server, over Iceberg tables, with Kerberos;
the same week over the server's own file. The Postgres-protocol door follows, with a page of its own. The page's one review passed with no
must-fix and one should-fix, which changes signed text and so goes to the owner as an amendment before the first pull request is built: the
closed list of statement forms leaves out three that lite sends over Iceberg tables today (a variable set from a read, a text run by
`query(getvariable(...))`, and the joining of an Iceberg table's small files).

The counts are what `main` should pass from Python once that piece is on it. What there is for each piece is in `HANDOFF.md`, sections 6 and 7.

| | Piece | Turns | DuckDB | Postgres | Snowflake | From the owner before it is built |
|---|---|---|---|---|---|---|
| **1** | **Land the seven steps,** in order | All that wait for a step | 43 | 47 | 48 | The yes to `DECISIONS.md` |
| **2** | **The week through lite's server:** Postgres, then Snowflake | All 55, by the server's road, less those that wait for a later piece | 43 | 47 | 48 | For Snowflake, the token |
| **3** | **The week from the browser:** Postgres, then Snowflake | The same, by the browser's road | 43 | 47 | 48 | Which steps a person does in a page |
| **4** | **DuckDB for several people,** through lite's server and from the browser | On DuckDB: 9.3 9.12 9.16 9.17 9.26, and both those roads | 48 | 47 | 48 | The page is signed and on `main` (#809, 1 January; amended by #817 the same day with the two statement forms that reading needs, on the owner's "Yes, amend with just the two forms", merged as 0bcdf5e6a9), and replaces #686's. Over Iceberg tables first, then DuckDB's own file. Five pull requests. The first is the draft #818 (`claude/duckdb-server-people-and-reading`). **On 2 January the owner asked for entitlements designed correctly from the start** ("What's the right clean sheet expert design of entitlements?"), was shown the design, and said "Now that we have the right design build it, keep going until we have a v1 duckdb as server" and "Make sure we write everything down first please so we don't deviate from design and plan". **It is written down first:** the page's section "Amended 2027-01-02: entitlements as a database keeps them" (pushed to #818 as 68ef0fdd9a, before any code). In short: the rights are one table of changes in a DuckDB file of their own beside the server's (`lite_entitlements.main.change`), which only grows and which the database fills with who and when; `GRANT` and `REVOKE` are planned into the one statement that adds a row and are carried by a door of their own; the connection's guard asks the record; `SELECT` and `EXECUTE` are two rights; only the entitlements account adds to the record; roles come after version 1. The text file, the copy in memory and the server's own handler go. **One pull request, not two** (the owner left it open: "Do whatever is best for building and landing"): without entitlements #818 could not pass the steps it names. The owner's words on #818's earlier points are in the same section (3, 4, 5, "Yes on 6", "I don't mind the server configs"). **The order of work to version 1** is the page's five pull requests, and is written at the section's end. What was built and checked before this (still in #818): people by Kerberos, a connection for each request told who asks with the name bound as a parameter, the check as the connection's own guard (5c509b2316, CI green on 2 January, 63 passed; its last three commits not yet reviewed). **Built on 2 January (3d9558c80c, pushed to #818 as fc1dda2f8e on a merge of `main`):** the record, the check that asks it, `SELECT` and `EXECUTE` as two rights, and `GRANT` and `REVOKE`; the text file, the copy in memory and the server's handler are gone. **One thing departs from the page and is asked with the landing:** a `GRANT` has no door of its own. Built with one, it added two calls into hooks that the one-seam scoreboard counts (its pins rise only on the owner's word), so it is a statement of lite's SQL that the compiler types and the planner plans on the query's road, as an `INSERT` there is; the page carries this as asked, not signed. One guard row is new (the planner's class register); the others are listed in #818's description. Checked on the session's machine: the server's test 12 of 12, its cases over Iceberg tables, the record's four new cases on DuckDB itself (30 of 30), the warehouse's tests, the compiler's, planner's and lowering's unit tests, every guard (49 of 49). CI was green on fc1dda2f8e (63 passed). **The review of the whole diff failed it** (two must-fix: a right taken away came back after the server's file was renamed; the register's rows were missing; and two should-fix). Fixed in one pass in 17d9c01fed: a row keeps no file's name, two register rows are new and one is amended, and a server file of the record's own name is refused. CI was green on 17d9c01fed (63 passed), and **the second look passed there** (no must-fix; its record is on #818). **#818 waits on the owner's yes,** asked on 2 January with the one departure from the page (a `GRANT` on the query's road). The owner answered "I'm fine with everything on 818 except explain what --entitlements does and why we need that"; it was explained, and the yes to land is asked again. Meanwhile `main` was merged in and the page now says what was built, with those words (197062e1ee): its CI and one review of the page's change come before the landing. **The second pull request** (deploy, load and refresh as the person; 9.3 and 9.12 on DuckDB through the server) is on `claude/duckdb-server-deploy-and-load`, on top of #818. A probe on 2 January showed that with one change (the command's road opens the server's DuckDB as the person) a deploy and a load run through the server and answer as the command line does: 45 and 23 statements, in 18 forms. What is left is the check: each form with its one thing and its one read, four more rights (`INSERT`, `UPDATE`, `DELETE` on a table, `CREATE` on a schema), what a writer's read names that a reader's does not (DuckDB's own lists of names, `DESCRIBE`, the load's file by a parameter, the kept text read back and checked), `rights` for this database, and DuckDB closed off. Doing without the kept text was tried on paper and costs more than it saves. The list of forms goes to the owner before the page is amended. **Later on 2 January:** #818's CI was green on 197062e1ee (63 passed) and the review of the page's change passed (no finding; its record is on #818); `main` moved and was merged in again (6f02ade00c), a clean merge, which the review carries across. #818 still waits on the owner's yes. **The second pull request now does it with the check on** (local commits to da087f2a99, then a merge of #818's head): a deploy and a load are sent to the server by accounts that hold exactly the lists that `rights` prints for this database, and are refused before; the loading account is refused a deploy and the deploying account a load; the load's record names its account. Found on the way and mended: a deploy keeps a text in one statement and runs it in the next of the same text, so a check of the whole text before any of it ran checked the old text. A guarded connection now asks about and sends each statement by itself as it is about to run. The focused tests pass (42 targets). The list of forms is in the page as a section asked and not signed. Left in this pull request: DuckDB closed off (no file or address but a load's folder and the server's catalogs), the catalog key's environment variables named at the server's start, then CI, one review, and the owner's yes on the list of forms. **#818 landed on 2 January** on the owner's yes (merged as 40e8ef0edd; `main`'s CI green after it; the week played with its package: 43 on DuckDB, 47 on Postgres, as before). **#831 is the second pull request,** a draft; its CI was green on its first head (a802af70fc, 58 passed). Since then, locally: a refresh through the server by an account holding the refresher's list alone (34 statements; two more temporary tables in the list of forms), which found a right missing from the list on a catalog (whoever refreshes a view reads the record of each table the view reads, to check its key; the read is now written down where the check is planned, for Snowflake's Iceberg tables too). **DuckDB's lock was tried once and works:** with DuckDB told to open only the catalog's address and the test's folders, all 14 cases passed. Building it needs three more words in `--iceberg` (where the catalog keeps its files, and the two names of its key) and every catalog opened as the server starts. It turns no step, so by the trial's rule it is put to the owner as a pull request of its own, next after #831. **#831's one review (2 January) failed it, rightly, on two things,** both mended with a test each: every Parquet load and every load asked to tell which row is wrong was refused, because the list of forms had been counted from one CSV load (each other kind of load was then written down the same way, 42 more statements, and the list holds them); and a view or a function could be made to run a text kept in a variable, so that whoever read it read tables they were never given (a read that the database keeps now reads nothing of the connection's own). Two smaller ones of the same kind are closed too: `query` written with a schema, and a function made in `main` under one of DuckDB's own names. The same reviewer takes a second look. |
| **5** | **A late file is told** | 9.30 | 49 | 48 | 49 | Point 5 of step 6's page, which is in `DECISIONS.md` |
| **6** | **Taking a delivery back** | 9.43 | 50 | 49 | 50 | Five decisions, on a page that is written |
| **7** | **What a column means, and who still reads it** | 9.13 9.52 | 52 | 51 | 52 | A page, not written yet |
| **8** | **Parquet files on Postgres** | 9.38b | 52 | 52 | 52 | A page, not written yet |
| **9** | **The past, as it was reported.** Last, as the owner said on 30 December | 9.53 9.54 9.55 | **55** | **55** | **55** | A page that is written |

**From piece 5 on, a piece is for all three roads at once,** on every database that it turns a step on.

**One thing is not on this list, and the owner may put it there:** a class with no dates still counts old and corrected rows together (`LATER.md`, first
item). It turns none of the 55. If they say yes to it in their first message, it comes right after piece 1. If not, leave it.

**A piece is done when all of this is true:**

1. Its steps were written, and seen to fail, before it was built.
2. They pass with the package that CI built, on the databases and by the roads that the piece names, and no other step has stopped passing.
3. Tests in the repository hold them, so that they stay so.
4. It is reviewed, and green with the cloud databases.
5. **The owner has said yes to it.** Ask once for each piece, when all of the above is true: what it changes, and which steps pass. Then merge. (For piece 1
   the yes to `DECISIONS.md` is that yes.)
6. The week was played again with `main`'s own package, and "Where it stands" above says the new numbers.

## How to stay on it

1. **One piece at a time, in this order.** The next one starts when the last one is on `main`.
2. **Before you start anything, name the step it turns,** on which database and by which road. If you cannot, do not start it.
3. **What you find on the way.** Does it stop one of the 55, or make a number in it wrong? Then it belongs to the piece in hand: mend its cause there.
   Anything else, be it a fault elsewhere, an idea, a slow test or an untidy file, is one line in `LATER.md`, and you go on. No branch, no trial, no
   pull request for it.
4. **You do the work.** No other sessions, no builder agents, nothing in parallel. The only help is the independent reviewer that every pull request needs.
5. **While you wait** for CI, a review or the owner, prepare what comes next, on your own machine: the next step merged with `main` and its checks run, or
   the next piece's failing steps, or its page. Push none of it before its turn. When that is done, end your turn. Waiting is no reason to begin
   something else.
6. **A page comes before a build** where the table says so: one page with everything the owner has to decide in it, and for each your recommendation and its
   downside. Send it once, with one question.
7. **When the same piece turns out wrong a third time, stop.** The rule itself is wrong: think it through again, as if from nothing.
8. `AGENTS.md` lets an agent open follow-up pull requests and run trials without asking. **In this work it does not:** only what this list names.
9. **Every report begins** with the piece you are on, and how many of the 55 pass on `main`, on each database and by each road. A number that was not played
   since the last landing, as Snowflake's often is, is given with its day.
10. **Keep this page and `LATER.md` on their branch,** not only in `/tmp`, which is lost with the container. `HANDOFF.md`, section 8, has the commands.
11. **When all 55 pass, on all three, by all three roads, in one build of `main`:** say so, show the output, and stop. The owner chooses what comes next.
