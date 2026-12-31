# The story the plan is measured by: one desk's realistic week

A record. The story is played by a script, from Python, against a package built from the code under trial: each line is
one thing a person does, and passes or fails by what lite answers. It was run in a cloud session on 30 and 31 December
2026: on a DuckDB file, on a fresh Postgres cluster with an account for each person, and on the Snowflake test account
(one user there, with two roles: whoever deploys and loads, and whoever reads).

| Database | `main` at 655488251f, 30 December | The stack of seven steps, at 6bb635f5f0 of #784, 31 December |
|---|---|---|
| DuckDB | 26 of 51 | 44 of 51 |
| Postgres | 28 of 54 | 47 of 54 |
| Snowflake | 25 of 53 | 46 of 53 |

The seven that still fail on each are work the plan puts after step 7: what each column means, in the database (9.13);
being told that a file is late (9.30); taking a delivery back (9.43); who still reads a column (9.52); and a past date
(9.53, 9.54, 9.55).

How to read the table: **pass** and **fail** are counted. "way round" is a line that shows the same need met by hand
where lite could not (it disappears once lite can). "no meaning here" is a line the database cannot be asked (a DuckDB
file has no accounts; Postgres reads no Parquet file). "there" and "not there" are wishes, not counted.

| Step | What a person does (theme) | `main`: DuckDB | Postgres | Snowflake | The stack: DuckDB | Postgres | Snowflake |
|---|---|---|---|---|---|---|---|
| | **Monday 23 November: the desk brings in its feed: three files of trades and one of prices every evening, and four weeks of them to begin with** | | | | | | |
| 9.1 | the administrator asks lite what rights the desk's two service accounts need (rights) | pass | pass | pass | pass | pass | pass |
| 9.2 | the desk's service account deploys: two feeds, a view that joins them, a product (products) | pass | pass | pass | pass | pass | pass |
| 9.3 | the loading account may load, and cannot make a table of its own (rights) | no meaning here | pass | no meaning here | no meaning here | pass | no meaning here |
| 9.4 | four weeks of trades: 60 CSV files, given to one load (ingest) | **fail** | **fail** | **fail** | pass | pass | pass |
| 9.4b | ... joined into one file by hand (ingest) | way round | way round | way round |  |  |  |
| 9.5 | four weeks of prices: 20 Parquet files, given to one load (ingest) | **fail** | no meaning here | **fail** | pass | no meaning here | pass |
| 9.5b | ... joined into one file by hand (ingest) | way round | way round | way round |  |  |  |
| 9.5c | four weeks of prices: 20 CSV files, given to one load (ingest) |  | **fail** |  |  | pass |  |
| 9.6 | the view that joins the two feeds has followed by itself, and the product is right (matviews) | pass | pass | pass | pass | pass | pass |
| 9.7 | Monday evening: the evening's three files of trades, given to one load (ingest) | **fail** | **fail** | **fail** | pass | pass | pass |
| 9.8 | ... one after another: with two of the three in, readers still have Friday, whole (availability) | pass | pass | pass |  |  |  |
| 9.9 | ... the third says that it is the last (an attribute of the desk's own, which its view's barrier waits for) (ingest) | way round | way round | way round |  |  |  |
| 9.10 | ... and the product has Monday (products) | pass | pass | pass | pass | pass | pass |
| 9.11 | the evening's job is run a second time by mistake: nothing lands twice (ingest) | pass | pass | pass | pass | pass | pass |
| 9.12 | the desk looks at what has landed: when, from which file, how many rows, by which account (ingest) | pass | **fail** | **fail** | pass | pass | pass |
| | **Tuesday 24 November, morning: RISK, a second team, wants to rely on it** | | | | | | |
| 9.13 | RISK finds the product and what each of its columns means, in the database (products) | **fail** | **fail** | **fail** | **fail** | **fail** | **fail** |
| 9.14 | RISK holds what the desk publishes alone, and asks the class (query) | **fail** | **fail** | **fail** | pass | pass | pass |
| 9.14c | ... a file with none of the desk's feeds, views or rules in it (products) |  |  |  | pass | pass | pass |
| 9.15 | ... by the name of the data space alone (query) | **fail** | **fail** | **fail** | pass | pass | pass |
| 9.16 | RISK cannot read the desk's own tables, by SQL (rights) | no meaning here | pass | pass | no meaning here | pass | pass |
| 9.17 | ... or by lite (rights) | no meaning here | pass | pass | no meaning here | pass | pass |
| 9.18 | RISK deploys and loads its own limits, its text beside the desk's published model (ingest) | pass | pass | pass | pass | pass | pass |
| 9.19 | RISK includes the desk's data space, relates its own class to the desk's by a model join, and asks what is over its limit, on its own deployment (query) | **fail** | **fail** | **fail** | pass | pass | pass |
| 9.19b | ... on another deployment, written for reading, that names its limits and the desk's product (query) | way round | way round | way round |  |  |  |
| 9.20 | RISK keeps that answer as a view of its own, and publishes a product and a data space on it (matviews) | **fail** | **fail** | **fail** | pass | pass | pass |
| 9.20b | ... a copy in its place: a feed of RISK's own that its job fills from the product, and the product and data space on that (matviews) | way round | way round | way round |  |  |  |
| 9.21 | RISK asks, by what lite says of the product, whether Monday is complete and it may start (availability) | **fail** | **fail** | **fail** | pass | pass | pass |
| 9.21b | ... by an access point that the desk wrote for it, over a view of the last day (availability) | way round | way round | way round | way round | way round | way round |
| 9.22 | RISK's scheduled job brings its view up to date (availability) | **fail** | **fail** | **fail** | pass | pass | pass |
| 9.22b | ... by copying the answer (availability) | way round | way round | way round |  |  |  |
| 9.23 | a third person asks RISK's product, in SQL (products) | pass | pass | pass | pass | pass | pass |
| 9.24 | ... and its data space, by RISK's class, in Python (query) | **fail** | **fail** | **fail** | pass | pass | pass |
| 9.24b | ... naming the mapping and the deployment (query) | way round | way round | way round |  |  |  |
| 9.25 | ... and asks, by what lite says, whether the number is of Monday (availability) | **fail** | **fail** | **fail** | pass | pass | pass |
| 9.26 | the third person cannot read the desk's product, which nobody gave them (rights) | no meaning here | pass | no meaning here | no meaning here | pass | no meaning here |
| | **Tuesday evening: New York's file does not come. It comes on Wednesday morning** | | | | | | |
| 9.27 | the desk's last load of the evening says what the day still waits for (availability) | pass | pass | pass | pass | pass | pass |
| 9.28 | Wednesday, 06:00: RISK is told that the last complete day is Monday, so it does not start (availability) | **fail** | **fail** | **fail** | pass | pass | pass |
| 9.28b | ... by the desk's own access point (availability) | way round | way round | way round | way round | way round | way round |
| 9.29 | ... and nobody reads half of Tuesday (availability) | pass | pass | pass | pass | pass | pass |
| 9.30 | somebody is told that New York is late (availability) | **fail** | **fail** | **fail** | **fail** | **fail** | **fail** |
| 9.31 | 09:10: the file lands: the desk's product, RISK's and the third's number are of Tuesday, and right (availability) | pass | pass | pass | pass | pass | pass |
| 9.32 | ... and lite says that it is Tuesday's (availability) | **fail** | **fail** | **fail** | pass | pass | pass |
| | **Wednesday evening: the file of prices is empty** | | | | | | |
| 9.33 | the load of a file with no rows is stopped, unless the desk says that it may be empty (ingest) | **fail** | **fail** | **fail** | pass | pass | pass |
| 9.34 | nobody is shown Wednesday's trades at Tuesday's prices as if the day were complete (availability) | **fail** | **fail** | **fail** | pass | pass | pass |
| 9.34b | ... the desk's own access point says that the day is still Tuesday (availability) | way round | way round | way round | way round | way round | way round |
| 9.35 | the right file comes: every number is of Wednesday, and right (availability) | pass | pass | pass | pass | pass | pass |
| | **Thursday 26 November: New York is shut, and sends nothing** | | | | | | |
| 9.36 | the day is complete without New York, since it is a holiday there: nobody has to do anything (availability) | not there | not there | not there | not there | not there | not there |
| 9.36b | ... the desk's job knows the calendar, and says of London's or Tokyo's file that it is the last (here: Tokyo's sent again so, with an id of its own) (availability) | way round | way round | way round | way round | way round | way round |
| 9.37 | ... and every number is of Thursday, and right (availability) | pass | pass | pass | pass | pass | pass |
| | **Friday evening: London's file is cut in half on its way** | | | | | | |
| 9.38 | the file is refused whole, by its name and the line (ingest) | pass | pass | **fail** | pass | pass | pass |
| 9.38b | ... and so is a Parquet file cut in half, as a broken file (ingest) | pass |  | **fail** | pass |  | pass |
| 9.39 | ... and readers go on with Thursday (ingest) | pass | pass | pass | pass | pass | pass |
| 9.40 | cut between two lines, so that it looks whole: the load can be told how many rows were sent, and stops (ingest) | not there | not there | not there | there | there | there |
| 9.41 | the file is sent again, whole: every number is of Friday, and right (availability) | pass | pass | pass | pass | pass | pass |
| | **Monday 30 November, month end: AAA comes at ten times its price. It is seen on Tuesday, after the morning report** | | | | | | |
| 9.42 | what was reported on Tuesday morning, with the wrong price in it (products) | pass | pass | pass | pass | pass | pass |
| 9.43 | the desk takes the delivery back: the prices are as they were before it (ingest) | **fail** | **fail** | **fail** | **fail** | **fail** | **fail** |
| 9.44 | a corrected file goes through everything: the desk's product, RISK's, the third's number (availability) | pass | pass | pass | pass | pass | pass |
| 9.45 | ... and RISK and the third are told that Monday has changed since they read it (a number that went up) (availability) | **fail** | **fail** | **fail** | pass | pass | pass |
| | **Tuesday 1 December: the desk's files have a column more, VENUE** | | | | | | |
| 9.46 | the evening goes on: the columns that lite knows are read, and it says that there is one more (ingest) | **fail** | **fail** | **fail** | pass | pass | pass |
| 9.47 | the desk adds VENUE to its feed and its product, and deploys (ingest) | pass | pass | pass | pass | pass | pass |
| 9.48 | the files are in, nobody was given a right again, and every number is of Tuesday, and right (products) | pass | pass | pass | pass | pass | pass |
| | **Wednesday 2 December: the desk wants its column VALUE to be named USD** | | | | | | |
| 9.49 | renamed as one would: the deploy is refused, since others read it (products) | pass | pass | pass | pass | pass | pass |
| 9.50 | the new name beside the old, and the class moved to it: deployed (products) | pass | pass | pass | pass | pass | pass |
| 9.51 | RISK, whose text names the desk's class and no column of its product, changes nothing: its question, the desk's product by the old name, and the third's number (products) | pass | pass | pass | pass | pass | pass |
| 9.52 | the desk asks who still reads VALUE, before it takes it away (products) | **fail** | **fail** | **fail** | **fail** | **fail** | **fail** |
| | **Thursday 3 December: 'the positions at 30 November, as we reported them on 1 December'** | | | | | | |
| 9.53 | the third person asks the desk's product as it stood at that hour, in Python (query) | **fail** | **fail** | **fail** | **fail** | **fail** | **fail** |
| 9.54 | ... in SQL (query) | **fail** | **fail** | **fail** | **fail** | **fail** | **fail** |
| 9.55 | ... and RISK's, as it stood then (query) | **fail** | **fail** | **fail** | **fail** | **fail** | **fail** |
| 9.56 | ... by an access point that the desk writes for it: a class with a processing date, a mapping, and a function that takes the time (query) | way round | way round | way round | way round | way round | way round |
| 9.57 | today's numbers are still today's (products) | pass | pass | pass | pass | pass | pass |
| 9.58 | on every other morning too lite told RISK whether it may start, and the third person which day the number is of (14 questions) (availability) | **fail** | **fail** | **fail** | pass | pass | pass |

The script and its files live with the session that wrote them, not in the repository: its steps are covered, one by
one, by the tests the stack's pull requests add (`python/tests/teams.py` and the files beside it, on DuckDB, Postgres,
through the server with Kerberos, and live on Snowflake). Making the story itself a test of the repository is not done.
