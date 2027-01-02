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
| **`main` now: all seven steps and step 7's proofs are on it (4db0f8a33d, 1 January 16:48 UTC), played with its own package on all three. Piece 1 is done** | **43** | **47** | **48** |

**On DuckDB over Iceberg tables, from Python: 41 of 55,** played on 1 January with the package of 4db0f8a33d and a catalog of the play's own (`story/play.sh <package> iceberg`, with `STORY_POLARIS` naming `bazel-bin/testing/polaris`). It is the first play of the week over Iceberg tables from anywhere. Two fewer than on DuckDB's own file, both of one cause: 9.14 and 9.15, where RISK holds the desk's published file and nothing else. `publish` writes `history: desk::Con;` and leaves out that the tables are Iceberg tables and the catalog's connection, so the reader's session is never signed in to the catalog. Every other step answers as on the file.

**Through lite's server: none played yet. From the browser: none played yet.** Parts of it are tested there (`HANDOFF.md`, section 13).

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
| **4** | **DuckDB for several people,** through lite's server and from the browser | On DuckDB: 9.3 9.12 9.16 9.17 9.26, and both those roads | 48 | 47 | 48 | The page is signed and on `main` (#809, 1 January; amended by #817 the same day with the two statement forms that reading needs, on the owner's "Yes, amend with just the two forms", merged as 0bcdf5e6a9), and replaces #686's. Over Iceberg tables first, then DuckDB's own file. Five pull requests. The first is the draft #818 (`claude/duckdb-server-people-and-reading`, head 5c509b2316). Its second CI round was green on a4b7d4ce3d (2 January). Its one review then failed it on that commit: `currentUserId()` answered `duckdb` for everybody, and a `GRANT` with a line break after its first word was refused; four lesser findings. Fixed in 1d4059ce4a, which the reviewer's second look passed (2 January, no must-fix) and whose CI, the third round, was green (63 passed, none failed): the connection is told who asks as it opens, so two people read one product and each gets their own rows; the gate for a `GRANT` asks nothing of its layout; the server opens its file by its own spelling of the path, so one engine signs in to each catalog once; an account is one by its exact name. On this machine, 2 January: `//core:one_duckdb_server_test` passes (10 cases: the shipped server, Kerby's tickets, Polaris), the server's cases of `//core:history_loads_iceberg_test` pass (5), and so do every guard suite, the tool guards, parser parity, the warehouse's tests and the server package's tests (50 of 50). The server's setting and the grants are in `com.legend.caller.Shared`, the check in DuckDB's own session classes, nothing on `Execution`. **Waits on the owner's word** (the first three asked 1 January, unanswered): the grants in a text file beside the database's, one line added for each right given or taken, where the signed page says a DuckDB file (the page carries the amendment, marked not signed); one row in `SystemArchitectureTest.STATIC_STATE`; exec reaching `//duckdb:duckdb_check` (the layers file's line and `ArchitectureTest.EXEC_MAY_REACH`'s entry); two rows of the parser-equivalence ratchet for its two new test files; and, from the review, closing DuckDB itself off behind the check moving to the second pull request. From the second look, a sixth: exec sends statements that are in no plan on this server's DuckDB (the check's questions, and the one that tells a connection who asks), a fifth thing beside the four of the charter's clause A3, to be written into the charter on the owner's word. The six were put to the owner on 2 January. **Their answers, 2 January:** the text file, "1 fine to start" (asked whether a text file works for tens of thousands of grants: as built, 10,000 given one at a time took 19 s, each change re-reading the whole record, which never shrank; mended in 9da19ebc6b, where the record is read once at the start, a change costs the same at any size, a start leaves only what is given and a line cut short by a failed write is taken off again: 10,000 given in 1.2 s, 50,000 in 5.0 s, 50,000 checked in 26 ms, measured on this machine; the server's test has 11 cases); the shared check, "3 okay but then better be small code" (two classes, 216 lines of code); the ratchet's rows, "4 okay"; closing DuckDB off in the second pull request, "5 okay". **Still open, asked 2 January and not to be asked again:** the one row of static state (their question: "why is our stuff static? Should we wrap it at least in the right object/API for this until we backport it everywhere or bad idea?"; answered: it is an object with a small API already, the one slot stays until exec's doors become an object, a later piece) and the charter's fifth thing (their questions answered: the parse question knows nobody, DuckDB offers its parser only as a SQL function; the connection is told who asks by a temporary macro of its own). The owner then asked of the sixth, "Why can't both of these be in the plan with parameters? Or bad idea": answered that parameters are right (the parse question is one already; the name of who asks is bound now, in 827333a87f, as two fixed statements, DuckDB 2.0.1 refusing a parameter inside a macro) and that a query's plan is the wrong home (a plan does not know who asks or where it runs, and a check carried by what it checks guards only plans that carry it). They then asked "Is point 6 the right expert clean sheet design now?": answered that the guard is right but sat in the wrong place, called by the run code where a clean sheet has it inside the connection, and asked whether to move it in #818, which drops the sixth point. **"Yes on 6"** (2 January). Done in 5c509b2316: the binding's connection asks its guard before it sends any text, the guard of a person's connection (`PersonGuard`) makes the check, and the run code only puts it on; the charter is not amended. The server's test (11), the Iceberg cases, the binding's tests (26) and 49 guard and library targets pass on this machine. **Only the second point is open** (the one row of static state; they asked "What does 2 send that's process wide again?", answered: nothing is sent, it is one slot that holds the server's setting). 9da19ebc6b, 827333a87f and 5c509b2316 are not yet reviewed: their diff is read with the page's signing commit, in one review. What the review left for later is in `LATER.md` (2 January). `rights` lists readers only in this pull request, so 9.1 is whole with the second |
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
