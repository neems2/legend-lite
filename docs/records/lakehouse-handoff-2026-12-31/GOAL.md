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
| People | Seven accounts, each in a session of its own: the desk's `desk_deploy`, `desk_load`, `desk_ann`; RISK's `risk_deploy`, `risk_load`, `risk_bob`; Finance's `fin_cat`. Each has the rights that lite's `rights` prints for it, and only the company's entitlements account gives them. One right is not on lite's list: RISK's analyst reads RISK's own tables |
| Teams | Each has its own model. RISK holds the desk's public file, and never sees the desk's feeds, views or rules |
| Files | CSV and Parquet on disk, up to 60 in one load |
| Databases | A Postgres server, the Snowflake test account, and DuckDB: a file, and lite's server over it where people need accounts |
| Roads | From Python. Through lite's server, each person signed in as themselves. From the browser, in DataCube, where a person would do that step in a page. What is SQL by nature, such as "is refused when it tries to make a table", stays SQL on every road, and is asked again on each |
| Right answers | Worked out in plain Python (`story/week.py`), which asks neither lite nor a database, and compared value by value |
| What does not count | A way round. A step that a database, or a road, cannot do is not passed |

**A step passes when that person can do that thing.** Never by an easier check, a stand-in, a right too many, or a command that is there and does
nothing. A check may only come to ask for more.

## Where it stands

Played from Python on 31 December, by `story/play.sh`. **Through lite's server and from the browser the week has never been played.**

| Of 55 | DuckDB | Postgres | Snowflake |
|---|---|---|---|
| **`main`, 31 December (adba593a28)** | **25** | **27** | **26** |
| after step 1 of the seven | 27 | 29 | 28 |
| after step 2 | 31 | 34 | 35 |
| after step 3 | 34 | 37 | 38 |
| after step 4 | 37 | 40 | 41 |
| after step 5 | 39 | 42 | 43 |
| after steps 6 and 7 | 44 | 47 | 48 |

Each line but `main`'s is what `main` should pass once that step is on it. On DuckDB and Postgres every line was played, with the package that CI built of
that step. On Snowflake `main` and the last line were, and the ones between are worked out. **After each landing, play the week again with `main`'s own
package, and write what it says here.** Only what is on `main` counts as done. A lower number than this table's: something broke, so stop and find it.

## The 55 steps

"Waits for" says what makes it pass: nothing (it passes on `main` today), a step of the seven, or a piece of the list below. The numbers are the
script's. It also shows a few ways round and wishes, which are not counted.

| Step | Who | What they do, and what must be true | Waits for |
|---|---|---|---|
| | | **Monday 23 November: the desk brings in its feed** | |
| 9.1 | Administrator | Asks lite which rights each account needs, and gets a list for each: who deploys, loads, refreshes, reads | |
| 9.2 | desk_deploy | Deploys two feeds, a view that joins them, and a product | |
| 9.3 | desk_load | Is refused when it tries to make a table of its own | On DuckDB, piece 4 |
| 9.4 | desk_load | Loads four weeks of trades: 60 CSV files in one load, 240 rows | Step 2 |
| 9.5 | desk_load | Loads four weeks of prices: 20 Parquet files in one load, 60 rows (CSV on Postgres until piece 8) | Step 2 |
| 9.6 | desk_ann | Reads the product: the view has followed by itself, and every number is right | |
| 9.7 | desk_load | Loads Monday evening's three files of trades in one load | Step 2 |
| 9.10 | desk_ann | Reads Monday in the product | |
| 9.11 | desk_load | Runs the evening's job again by mistake: nothing lands twice | |
| 9.12 | desk_load | Sees what has landed: when, from which file, how many rows, by which account | Step 2 (DuckDB has it) |
| | | **Tuesday morning: RISK wants to rely on it** | |
| 9.13 | risk_bob | Finds the product in the database, and what each of its columns means | Piece 7 |
| 9.14 | risk_bob | Holding the desk's public file and nothing else, asks the desk's class | Step 5 |
| 9.14c | risk_bob | That file has none of the desk's feeds, views or rules in it | Step 5 |
| 9.15 | risk_bob | Asks by the name of the desk's data space alone | Step 3 |
| 9.16 | risk_bob | Is refused the desk's own tables, by SQL | On DuckDB, piece 4 |
| 9.17 | risk_bob | Is refused them by lite too | On DuckDB, piece 4 |
| 9.18 | risk_deploy, risk_load | Deploy RISK's model beside the desk's public file, and load RISK's limits | |
| 9.19 | risk_bob | Joins RISK's class to the desk's, and asks what is over its limit | Step 3 |
| 9.20 | risk_deploy | Keeps that answer as a view, with a product and a data space on it | Step 4 |
| 9.21 | risk_load | Asks lite whether Monday is complete, so that its job may start | Step 6 |
| 9.22 | risk_load | RISK's scheduled job brings its view up to date | Step 4 |
| 9.23 | fin_cat | Reads RISK's product in SQL | |
| 9.24 | fin_cat | Asks RISK's data space, by RISK's class, in Python | Step 3 |
| 9.25 | fin_cat | Asks lite whether that number is Monday's | Step 6 |
| 9.26 | fin_cat | Is refused the desk's product, which nobody has given them yet. After this step the desk does | On DuckDB, piece 4 |
| | | **Tuesday evening: New York's file does not come until Wednesday morning** | |
| 9.27 | desk_load | The evening's last load says what the day still waits for | |
| 9.28 | risk_load | At 06:00 is told that the last complete day is Monday, and does not start | Step 6 |
| 9.29 | desk_ann | Reads Monday still, and never half of Tuesday | |
| 9.30 | desk_load | The desk's own job of 06:00 fails, naming the feed and the day, so that its scheduler tells somebody | Piece 5 |
| 9.31 | All three teams | 09:10, the file lands: the desk's product, RISK's and the third number are Tuesday's, and right | |
| 9.32 | fin_cat | Lite says that it is Tuesday's | Step 6 |
| | | **Wednesday evening: the file of prices is empty** | |
| 9.33 | desk_load | The load is stopped, unless the desk says that the file may be empty | Step 1 |
| 9.34 | desk_ann | Nobody is shown Wednesday's trades at Tuesday's prices | Step 1 |
| 9.35 | All three teams | The right file comes: every number is Wednesday's, and right | |
| | | **Thursday 26 November: New York is shut** | |
| 9.37 | All three teams | The day is complete without it: every number is Thursday's, and right | |
| | | **Friday evening: London's file is cut in half** | |
| 9.38 | desk_load | The file is refused whole, by its name and the line | On Snowflake, step 2 |
| 9.38b | desk_load | So is half a Parquet file, as a broken file | On Snowflake, step 2. On Postgres, piece 8 |
| 9.39 | desk_ann | Goes on reading Thursday | |
| 9.41 | All three teams | The file comes whole: every number is Friday's, and right | |
| | | **Monday 30 November, month end: one price is ten times too high, and is reported on Tuesday morning** | |
| 9.42 | fin_cat | Reads the report, with the wrong price in it | |
| 9.43 | desk_load | Takes the delivery back: the prices are as they were before it | Piece 6 |
| 9.44 | All three teams | The right file comes: all three numbers are right again | |
| 9.45 | risk_load, fin_cat | Are told that Monday has changed since they read it: a number that went up | Step 4 |
| | | **Tuesday 1 December: the desk's files have a new column, VENUE** | |
| 9.46 | desk_load | The evening goes on, and the load says that it did not read VENUE | Step 2 |
| 9.47 | desk_deploy | Adds VENUE to the feed and the product, and deploys | |
| 9.48 | All three teams | Nobody was given a right again, and every number is Tuesday's, and right | |
| | | **Wednesday 2 December: the desk wants VALUE to be called USD** | |
| 9.49 | desk_deploy | Renames it: refused, since others read it | |
| 9.50 | desk_deploy | Puts the new name beside the old, and moves its class to it: deployed | |
| 9.51 | risk_bob, fin_cat | Change nothing, and all they ask is still right | |
| 9.52 | The desk | Asks who still reads VALUE, before it takes it away | Piece 7 |
| | | **Thursday 3 December: "the positions at 30 November, as we reported them on 1 December"** | |
| 9.53 | fin_cat | Asks the desk's product as it stood at that hour, in Python | Piece 9 |
| 9.54 | fin_cat | The same in SQL | Piece 9 |
| 9.55 | fin_cat | RISK's product, as it stood then | Piece 9 |
| 9.57 | fin_cat | Today's numbers are still today's | |
| 9.58 | risk_load, fin_cat | On every other morning too, lite told both which day they had: 14 questions | Step 6 |

## The work, in this order, and nothing else

The counts are what `main` should pass from Python once that piece is on it. What there is for each piece is in `HANDOFF.md`, sections 6 and 7.

| | Piece | Turns | DuckDB | Postgres | Snowflake | From the owner first |
|---|---|---|---|---|---|---|
| **1** | **Land the seven steps,** in order | All that wait for a step | 44 | 47 | 48 | The yes to `DECISIONS.md` |
| **2** | **The week through lite's server:** Postgres, then Snowflake | The server's road | 44 | 47 | 48 | For Snowflake, the token |
| **3** | **The week from the browser,** on all three | The browser's road | 44 | 47 | 48 | Which steps a person does in a page |
| **4** | **DuckDB for several people,** through lite's server | 9.3 9.16 9.17 9.26, and the server's road on DuckDB | 48 | 47 | 48 | A page to sign (#686, brought up to date) |
| **5** | **A late file is told** | 9.30 | 49 | 48 | 49 | Points 3 to 6 of step 6's page, in `DECISIONS.md` |
| **6** | **Taking a delivery back** | 9.43 | 50 | 49 | 50 | Five decisions, on a page that is written |
| **7** | **What a column means, and who still reads it** | 9.13 9.52 | 52 | 51 | 52 | A page, not written yet |
| **8** | **Parquet files on Postgres** | 9.38b | 52 | 52 | 52 | A page, not written yet |
| **9** | **The past, as it was reported.** Last, as the owner said on 30 December | 9.53 9.54 9.55 | **55** | **55** | **55** | A page that is written |

**From piece 4 on, a piece is for all three roads at once:** its steps pass from Python, through the server, and in a page where a person does them there.

**One thing is not on this list, and the owner may put it there:** a class with no dates still counts old and corrected rows together (`LATER.md`, first
item). It turns none of the 55. If they say yes to it in their first message, it comes right after piece 1. If not, leave it.

**A piece is done when all of this is true:**

1. Its steps were written, and seen to fail, before it was built.
2. They pass on all three databases with the package that CI built, and no other step has stopped passing.
3. Tests in the repository hold them, so that they stay so.
4. It is reviewed, green with the cloud databases, and merged.
5. The week was played again with `main`'s own package, and "Where it stands" above says the new numbers.

## How to stay on it

1. **One piece at a time, in this order.** The next one starts when the last one is on `main`.
2. **Before you start anything, name the step it turns,** on which database and by which road. If you cannot, do not start it.
3. **What you find on the way.** Does it stop one of the 55, or make a number in it wrong? Then it belongs to the piece in hand: mend its cause there.
   Anything else, be it a fault elsewhere, an idea, a slow test or an untidy file, is one line in `LATER.md`, and you go on. No branch, no trial, no
   pull request for it.
4. **You do the work.** No other sessions, no builder agents, nothing in parallel. One independent reviewer for each pull request, and that is all.
5. **While you wait** for CI, a review or the owner: write the next piece's failing steps, or its page. When that is done, end your turn. Waiting is no
   reason to begin something else.
6. **A page comes before a build** where the table says so: one page, all its questions together, and for each your recommendation and its downside.
   Ask once.
7. **When the same piece turns out wrong a third time, stop.** The rule itself is wrong: think it through again, as if from nothing.
8. `AGENTS.md` lets an agent open follow-up pull requests and run trials without asking. **In this work it does not:** only what this list names.
9. **Every report begins** with the piece you are on, and how many of the 55 pass on `main`, on each database and by each road.
10. **When all 55 pass, on all three, by all three roads, in one build of `main`:** say so, show the output, and stop. The owner chooses what comes next.
