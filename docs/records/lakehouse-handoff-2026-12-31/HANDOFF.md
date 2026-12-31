# Taking over the lakehouse work in legend-lite

Written on 31 December 2026 for a new account that has never seen this work. Everything it needs is in this folder, in the
repository, or named in section 2 as something only the owner can give. "The owner" is the owner of `neems2/legend-lite`.

**There is one goal, and `GOAL.md` is it: read that first.** All 55 steps of a trading desk's week work for real on DuckDB, Postgres and Snowflake, from
Python, through lite's server and from the browser. It has the 55 steps, the nine pieces of work in their order, and the rules for staying on them.
This page is how to do that work. Everything else waits, in `LATER.md`.

**Where it stands.**

| Database | `main` | The seven steps, not yet on `main` |
|---|---|---|
| DuckDB | 14 of 55 pass | 43 of 55 |
| Postgres | 17 of 55 | 47 of 55 |
| Snowflake | 16 of 55 | 48 of 55 |

Played on 31 December. **All of it from Python.** Through lite's server and from the browser, parts are tested and the story is not:
section 13 has the table.

All three are out of the same 55. With the seven steps **the same seven fail on each:** 9.13 9.30 9.43 9.52 9.53 9.54 9.55. What else does not pass
cannot be done on that database yet, and counts against it. On DuckDB that is five steps about separate accounts (9.3 9.12 9.16 9.17 9.26), since a
DuckDB file has none: lite's own DuckDB server has them (section 7, piece 4). On Postgres it is one about a Parquet file
(9.38b), which Postgres does not read.

The seven steps are eight draft pull requests, each on top of the one before. All are built and reviewed, but for the rest of the seventh, which was
to play the story through the server and from the browser too. **None is merged: they wait for the owner's yes** to the answers they change
(`DECISIONS.md`).

**What is next.** Piece 1 of `GOAL.md`: the owner's yes, and then the seven steps land, in order (section 6).

| In this folder | |
|---|---|
| `GOAL.md` | **The one goal:** the 55 steps, the work in its order, how to stay on it |
| `DECISIONS.md` | The answers that change with each of the seven steps, for the owner to say yes or no to |
| `LATER.md` | What is not worked on now, and the place for what you find on the way |
| `story/` | The desk's week as a script, and the three teams' models |
| `tools/` | Four scripts, for testing and for watching CI without much waiting |
| `unsigned/` | Three design pages that wait for the owner |
| `work/` | What was made and is nowhere else: four branches in one bundle, the checks of past dates, an approved change that is not built, where to start on the story through the server, two texts, the patch to Polaris |
| `background/` | A trial of the built programs, a designer's page on past dates, facts for one later decision, small leftovers, a reminder |

## 1. Your first hour

1. Read `GOAL.md`, then this page whole, then `DECISIONS.md`, then `AGENTS.md` at the root of the repository: its rules bind every change.
2. Get this folder out of its branch (a new session's checkout is `main`, which does not have it):

   ```bash
   mkdir -p /tmp/handoff && git fetch origin claude/gifted-mccarthy-363y7h
   git archive FETCH_HEAD docs/records/lakehouse-handoff-2026-12-31 | tar -x -C /tmp/handoff --strip-components=3
   ```

3. See that nothing has moved since this was written (section 5 has the numbers to compare with):

   ```bash
   for n in 755 770 774 775 776 782 783 784; do gh api repos/neems2/legend-lite/pulls/$n --jq \
     '"#\(.number) \(.state) draft=\(.draft) merged=\(.merged) \(.head.sha[0:10]) on \(.base.ref)"'; done
   git fetch origin main && git log -1 --format='%h %ad %s' FETCH_HEAD      # adba593a28 on 31 December
   ```

4. Play the story once, with the package that CI built of the last step. You then know that it works where you are:

   ```bash
   gh api repos/neems2/legend-lite/actions/artifacts/18294571479/zip > /tmp/lite-784.zip    # 90 MB; CI keeps it until 30 March 2027
   /tmp/handoff/story/play.sh /tmp/lite-784.zip duckdb postgres                             # 33 seconds here
   ```

   Expect 43 of 55 passed on DuckDB and 47 of 55 on Postgres. The same seven fail on both, 9.13 9.30 9.43 9.52 9.53 9.54 9.55, and what the
   database cannot do is named after them. The exit code is 1 because not every step passes.
5. Look for the owner's answers to `DECISIONS.md` in their first message.
   - **Answered yes:** go to section 6.
   - **Not answered:** ask once, with the question at the top of `DECISIONS.md`, then wait. Merge nothing, and push nothing but these pages. What you
     may prepare meanwhile is in `GOAL.md`, "How to stay on it", 5.
   - **Answered no, or with a change:** make that change on the lowest step it belongs to, and merge it upwards.
   - **The line about the token left empty:** ask when you come to that piece (piece 2, on Snowflake), not before.
   - **The line about a class with no dates:** on a yes, do it right after piece 1. On anything else leave it in `LATER.md`, and do not ask.

## 2. What the owner sets up for the new account

1. **GitHub.** Connect the same GitHub account as before, at https://claude.ai/connect-github, with the Claude GitHub App on
   `neems2/legend-lite`. With another account the merges are refused (each passes over `main`'s rule of one approving review, which only an
   administrator of the repository may), and the record lines of reviews may not count (`tools/ci/audit_gate.py`).
2. **The environment.** At claude.ai/code, before the first message, choose "New environment" under the message box. Network access: **Full** (a
   new one starts at Limited). Environment variables: `DB_AWS_ACCESS_KEY_ID` and `DB_AWS_SECRET_ACCESS_KEY`, with the values that the old
   account's environment has (there: a session's ⋯ menu, "Edit environment"). Type them there, never in a chat. They are read when a session
   starts. Only the Snowflake runs by hand need them: CI has its own. The old environment's setup script is not needed:
   `tools/cloud-lane-credentials.sh` writes the same keys (section 8). The session itself starts on `neems2/legend-lite`, branch `main`.
3. **Stop the old sessions.** A pull request's events go to one session at a time, and the old ones hold them. Archive "Lakehouse End to
   End", "Getting data in" and "Teams use each other's data": all their work is on GitHub or in this folder. Leave "Model to Model" and
   "Compiler Optimization", which work on other things. The older sessions named "Lakehouse ..." have been idle for days, and this work needs
   nothing of theirs. Only "Lakehouse Constructs in Lite" says that it holds something never pushed: scripts of its first Iceberg trials.
4. **One reminder** lives in the old account: move lite to DuckDB 2.0.2, on 13 January 2027. Leave it there: it is no part of this work. It then runs
   in a session of its own and opens one draft pull request. To be rid of it, delete it there (`background/reminder-duckdb-2.0.2.md`).
5. **Three private pages** (the matrix of what lite can really do, reading Iceberg tables across catalogs, and what was tried for that) are
   not in this folder, because the repository is public. The owner has them as files, and gives them to the new session if they want.
6. **The first message.** It says the one goal, what may not be started, and which branches the new session may push to, which it may not unless it is
   told. Fill in the answers at its end. The first, left empty: nothing lands, and the new session asks once. The second: it asks when it gets there. The
   third: it is not done.

   ```
   Take over the lakehouse work in neems2/legend-lite. There is one goal, and nothing else is to be worked on:

   All 55 steps of the trading desk's week work end to end, for real, on DuckDB, Postgres and Snowflake: from Python, through lite's
   server, and from the browser. Real files, each person with their own account and only their own rights, and nobody using a way round.

   GOAL.md has the 55 steps and nine pieces of work. Do them in that order, one at a time, yourself: no other sessions, no builder agents,
   nothing in parallel. Before you start anything, name the step of the 55 that it makes pass, on which database, and from where:
   Python, the server or the browser. If it makes none pass, do not start it: write one line in LATER.md and go on.
   Nothing lands on main without my yes: ask once for each piece, when it is ready.

   First run, in the checkout:
     mkdir -p /tmp/handoff && git fetch origin claude/gifted-mccarthy-363y7h
     git archive FETCH_HEAD docs/records/lakehouse-handoff-2026-12-31 | tar -x -C /tmp/handoff --strip-components=3
   Then read GOAL.md, HANDOFF.md and DECISIONS.md in /tmp/handoff, each whole and in that order, and go on from there.
   Begin every report with the piece you are on, and how many of the 55 pass on main on each database.

   You may push to these branches: claude/getting-data-in, claude/a-product-only-grows, claude/another-teams-product,
   claude/built-on-another-teams-product, claude/a-team-publishes-its-data-space, claude/barriers-across-teams,
   claude/a-data-space-with-no-runtime, claude/the-teams-story-through-the-server, claude/gifted-mccarthy-363y7h,
   and to new claude/... branches that you make for a fix, a revert or the next piece.

   My answers (yes, no, or what should change; empty means not decided):
   - Everything DECISIONS.md lists, so that the seven steps land on main in order:
   - A one-day token on my Snowflake user, for its second role only and removed after each run, to test the teams through lite's server:
   - Fix a class with no dates right after the seven steps, though it makes none of the 55 pass (LATER.md, first item):
   ```

## 3. The words used here

**lite** (this repository) compiles models and queries written in Pure, the language of FINOS Legend, to SQL, and the database does the
work. It runs as a server (Java), from Python, and in a browser page called **DataCube**, with one compiler behind all three.

| Word | What it means |
|---|---|
| Ingest | A feed: one or more tables (**datasets**, written `#I{desk::Trades.TRADE}#`) that lite loads files into, and keeps the history of |
| Batch, delivery | One load of an ingest. It lands whole or not at all, and has a number. **Batch attributes** are what a load says of itself, such as its business date |
| Materialized view | A query whose rows lite keeps in a table. It follows its feeds by itself after a load |
| Barrier | A view's own condition for going on, such as "all three files of the evening are in" |
| Data product, access point | What a team shows to others. Each access point is one query, deployed as a view or a function, written `#P{desk::Book.positions}#` |
| Deployment | Says which ingests, views and products go to which database. `deploy` makes everything, `load` and `refresh` only fill it |
| Data space | A named way in to a team's data: its mapping, and where to run. In a query, `->from(desk::Space)` |
| Public file | What a team gives to others so that they can use its product without seeing how it is made (step 5) |
| Edition | Whose rules a model is read by: `lite`, `pure` or `engine` |
| Register row | A file in `docs/register/`: one deliberate difference from legend-engine. A new one needs the owner's word |
| Recorded numbers | Sizes and counts the tests hold (plan sizes, parser counts). They may shrink freely, and grow only on the owner's word (section 4 has two standing ones) |
| The stack | The eight pull requests, each branch holding all of the one below |
| Record line, carry line | A comment on a pull request by which CI knows that a commit was reviewed, or that an earlier review still holds for it |
| `run-cloud` | A label that also runs the cloud databases in CI, once |

## 4. What the owner wants

**The order in force**, 30 December: "I want you to pause any other sessions and stop them from doing more work / Then I want you to bring
everything back here and do everything one at a time here expertly until we have the whole end to end working properly / I want you also to
put the past days stuff on hold until we get the whole end to end happy path working end to end in real way across duckdb snowflake and
postgres / I want you to work carefully and expertly in the right order to get step by step done provably - and I want it all to be real
like real teams would do". The same evening, "Keep PR stacking and keep going": each step its own pull request on the one below. That is no
yes to merging.

**And on 31 December,** asked whether these pages keep a session on the goal: "Yeah I want focus on end to end 55 - end to end working for real".

So: one session does the work, one piece after another, and only what turns one of the 55 steps. The only help from outside is one independent
review of each pull request. `GOAL.md` has the rules.

**Decisions that hold.** Do not reopen them, and do not build against them:

- Views and products run on lite's ordinary query path. Nothing is built beside it for them.
- **A team never sees or uses another team's ingests, only its data products.** Products form one graph across teams, and what stands on a
  product must be able to know when it was refreshed.
- Barriers across teams are the barriers lite has already, not a second mechanism. (What is said of a business day, and of a central
  database, is in the unsigned page of step 6: proposed, not decided.)
- Whoever runs the platform deploys, and people make nothing. That people cannot make things outside the platform matters more than how
  little the platform's own account may do. **Only the entitlements service gives or takes rights, ever.** Lite prints what is needed.
- One table is loaded by one engine; different tables may have different ones. Each ingest has its own lock and record, so that many load
  at once.
- A deployed product may change its logic and gain columns at the end. Any other change is refused.
- **Current rows by default,** and Legend's own ways for an older version. A class with no dates does not do this yet (`LATER.md`, first item).
- No new work for BigQuery. Databricks for tests only. Ask in one line before using a database other than DuckDB, Snowflake or Postgres.
- One Java code or one for each language, for running plans: to be decided with the owner after everything here is finished. The facts are in
  `background/one-java-or-one-per-language.md`.
- **Two standing yeses**, each still with its dated note: counts of the parser's tests may grow with new tests ("parser bumps are always
  okay", 24 November), and the browser page's download limit may rise where it must ("Bump the download limits if needed", 19 December).
  Sizes of SQL and of plans have none: they grow only when the owner says so for that change.

**How to tell them things.** Short, plain English. Start with the piece we are on and how many of the 55 pass. Count only what is on
`main` as done. Say where something was run. Never give a number that was not measured. Give an honest opinion, with the downside. Ask one
question at a time, last, in its own paragraph, and never the same one twice in new words. Never ask to merge what is not ready. (The counts
that `AGENTS.md` wants first in every report belong in the text of a pull request.)

## 5. Where each step stands

Looked up on GitHub on 31 December, 16:12 UTC. `main` was adba593a28, all green. All eight are drafts. #755 and #770 are based on `main`, every other on
the branch of the one before it. A full sha: `gh api repos/neems2/legend-lite/pulls/<n> --jq .head.sha`.

| Step | Pull request, branch | Head | What people get |
|---|---|---|---|
| 1 | #755 `claude/getting-data-in` | 22958a8a70 | An empty file is refused, not loaded without a word |
| 2 | #770 `claude/a-product-only-grows` | ad628c2d38 | Many files in one load, columns read by name, who loaded what, the line of a bad row |
| 3 | #774 `claude/another-teams-product` | 7273c96092 | A team asks another team's product, by the name of its data space, with nothing of its own deployed |
| 4 | #775 `claude/built-on-another-teams-product` | 371427ce0b | A team keeps a view on another's product and shares it on; a view on its views knows when to refresh |
| 5 | #776 `claude/a-team-publishes-its-data-space` | c7d8029f32 | One small public file is all that another team needs |
| 6 | #782 `claude/barriers-across-teams` | 05081920a3 | A view waits for another team's product by its barrier; a product says which day it holds |
| 7 | #783 `claude/a-data-space-with-no-runtime` | c3ac19b5ea | DataCube opens such a data space; SQL reads `p('desk::Book.positions')` |
| 7 | #784 `claude/the-teams-story-through-the-server` | 5802425013 | The proof, in part: the teams' 19 tests through lite's server on Postgres, each team a person of its own, and a data space opened in a browser |

| Pull request | Last passing review | CI on that head | CI's package |
|---|---|---|---|
| #755 | of the head | all green | artifact 18250338853 |
| #770 | carried to the head | all green, the cloud databases too | 18270541257 |
| #774 | of the head | red: the eight tests of recorded numbers; `guard pins shrink only`; and `//test-runner:runner_tests_testexec`, which the commit named in section 6 mends | 18276076406 |
| #775 | carried | red: the eight | 18289230171 |
| #776 | carried | red: the eight, and `guard pins shrink only` | 18288371196 |
| #782 | of the head | red: the eight | 18288378364 |
| #783 | of the head | red: the eight, and two of `main`'s | 18292754919 |
| #784 | carried | the same | 18294571479 |

`Carried` means that the review was of an earlier commit, and the later ones only fixed what it asked for.

- **The eight** hold numbers that step 3 makes larger, because lite now knows Legend's own data space classes. Every step above inherits
  them. No answer is wrong. They are `//core:lean_sql_baseline_test`, `//core:query_capture_test`, `//parser-equivalence:parser_parity`,
  `//parser-equivalence:update_ratchets_test`, `//pct:pct_channel_b_lite_grammar`, `//spec:spec_tests`, `//spec:update_ratchets_test`,
  `//spec:update_reference_lane_test`.
- **They may be recorded only after the owner's yes.** An attempt to write them before it was refused by the session's permission check,
  rightly. Do not look for a way round.
- **`main` is green** since #786 landed on 31 December, 14:23 UTC. It mended `//core:iq_parity_test` and `//core:iq_parity_postgres_test`, a case
  about the calendar that fails from that day on: they are the "two of `main`'s" above, and pass again once `main` is merged in. The nightly
  also had `//duckdb:duckdb_test` and `//core:javaclasses_test` time out on Windows.
- **Older pages of the same,** both on #784's branch in `docs/records/lakehouse-end-to-end-2026-12-30/`: `PLAN.md` (the list) and `STORY.md` (every
  step, with its result on each database). `GOAL.md` takes their place. Their counts are older, out of 51, 54 and 53, and `STORY.md` says that
  the script is not in the repository. It is: `story/` here, out of 55.

## 6. Landing the seven steps

Only after the owner's yes to the step in hand. The rules in full: `AGENTS.md`, "Landing a change"; `docs/decisions/merge-flow-2026-12-10.md`.

**Before anything:** see that `main` is green, as it was on 31 December. Otherwise nobody can tell whether a merge broke something. Is it red, and not by you?
A job that timed out may be run again, once, there and on a pull request. For anything else tell the owner, and wait: mending it is not this work. And fetch
enough history: a cloud session's checkout holds only the last 50 commits, and a merge is refused ("unrelated histories") once `main` has moved on
further than that. Where `git rev-parse --is-shallow-repository` says true: `git fetch --shallow-since=2026-12-20 origin main` (8 seconds here).

**Step 1, #755.** Its CI ran on an older `main`. Merge `main` in, push, and wait for green: a clean merge keeps the review. Then:

```bash
gh api -X POST repos/neems2/legend-lite/pulls/755/ccr/ready_for_review
gh api -X PUT repos/neems2/legend-lite/pulls/755/merge -f merge_method=merge -f sha=<the full sha of its head>
```

Then watch `main`'s CI. If it turns red: a simple fix within the hour, else a revert, by a pull request from a new `claude/...` branch, and
tell the owner either way. The same if a step of the week that passed before no longer does. **The owner's yes to a step covers this:** mending what its own
landing broke, or taking it back, waits for no other. Then 8 below.

**Every later step, in this order, one at a time:**

1. Wait until the step below is on `main` and `main` is green. Set the pull request's base:
   `gh api -X PATCH repos/neems2/legend-lite/pulls/<n> -f base=main`.
2. Get its branch, which a cloud checkout does not have, and merge `main` into it (#774: first its fast-forward, in the table below). Never rebase or squash: the branches above hold these commits.
   `git fetch origin <branch> && git checkout -B <branch> FETCH_HEAD`, then `git fetch origin main && git merge --no-edit FETCH_HEAD`.
3. Do what the table below says for this step.
4. Run the checks near what changed (section 8), push once, and wait for CI. Never push while its CI runs, except to fix that run. Then play the week with
   the package that this CI built, on DuckDB and Postgres: half a minute. Snowflake is played after the last step.
5. One new reviewer reads the whole difference against `main` (section 8, "Reviews"). A stacked pull request needs this, whatever reviews it had
   before. **No check tells you that it is missing:** `independent audit` is green on all eight already, and stays so after a clean merge.
6. Fix what the review found, and push once. Then, on that last commit, put the label `run-cloud` on, for one pull request at a time:
   `gh api -X POST repos/neems2/legend-lite/issues/<n>/labels -f 'labels[]=run-cloud'`. When its run has ended, take it off:
   `gh api -X DELETE repos/neems2/legend-lite/issues/<n>/labels/run-cloud`. Each of the two starts a run by itself, and both must end green.
   #770 has had it.
7. Mark it ready and merge, with the full sha of the head, as for step 1.
8. Play the week with `main`'s own package and hold it against the table in `GOAL.md`, which says what each step should bring. Write the result there.
   Then tell the owner in two lines: what landed, and how many of the 55 pass on `main` now.

| Step | What it still needs, after the merge of `main` |
|---|---|
| 2, #770 | Nothing |
| 3, #774 | Before that merge, move its branch forward by one mended test, which is in #775's branch already: `git fetch origin claude/built-on-another-teams-product && git merge --ff-only 7d5f5d04eb33bb32f25e2bfbe890505f36a88134`. Then the recorded numbers, below. Then the owner's words, in two places: `docs/register/asked-through-a-data-space.md`, where it says "are for the user with the pull request that brings them", and `docs/records/lite-api-v1-2026-11-17.md`, at "The runtime a request leaves out" ("for the owner: it amends ruling 2") |
| 4, #775 | One conflict: `compatibility/test-runner/src/test/java/com/legend/SqlFnSortedTest.java`, a list of names. Keep both sides |
| 5, #776 | Three conflicts, all with what you wrote in step 3. The register row `asked-through-a-data-space.md` is one long line: take the branch's, and write the owner's words into it again. `PeRatchets.java`: keep both sides, and end the first one with `",` where it has `");`, or it does not compile. The parser's `ratchets.tsv`: take either, the command writes it again. Then the parser's counts, and the owner's words in `docs/register/published-access-point.md`, where it says "Not yet ruled" |
| 6, #782 | The page `unsigned/2026-12-30-barriers-across-teams.md` goes into `docs/designs/`, with the owner's words as its sign-off, for the points they said yes to. It says "Nothing of this page is built": points 1 and 2 are, by #782 |
| 7, #783 | One conflict, in the same register row: the same way. Then the parser's counts, and the owner's words in the amendment at the end of `docs/designs/2026-12-18-deephaven-landing-phase-5.md`, which says "not yet" |
| 7, #784 | Take `PLAN.md` and `STORY.md` out of it (`docs/records/lakehouse-end-to-end-2026-12-30/`): `GOAL.md` has their place, and there is to be one list. `PLAN.md` also says that the teams' tests ran through the server on DuckDB, which they did not |

**If a step had to be reverted,** do not merge `main` into the next one: that takes the reverted step's code out of it as well, without a word (tried
with step 2: no conflict, and two source files gone) or with many conflicts (with step 3: 14). First bring the step back: a new branch from
`main`, `git revert <the revert>`, the mend on top, its own pull request. When that has landed, go on as above.

**The recorded numbers of step 3.** Run each command on its branch after the merge of `main`, and look at what moved:

| Command | What should move, and nothing else |
|---|---|
| `bazel run //core:update_lean_sql_baseline` | 21 rows, and in each only the plan's size, up by 5,714 or a multiple of it: that much for each question about lite's own list of classes. The size of the SQL does not move |
| `bazel run //pct:update_ratchets` | `channel_b.grammar.judge.plan` 7,383,065 to 7,388,779, with a dated note in `PctRatchets.java` |
| `bazel run //spec:update_ratchets` | `implementation.kinds.Intrinsic` 854 to 855, `upstream.paths` 92 to 94, `engine.extensions.undeclared` 27 to 25. That last one is also `UNDECLARED_EXTENSION_IDS_MAX` in `DynaFnRegistryTest.java`: lower it by hand, with the reason |
| `bazel run //spec:update_reference_lane` | Three counts, each one lower: 16,886 to 16,885, 17,991 to 17,990, 4,779 to 4,778. It wants an entry in `docs/gates/log/`: the draft is `work/step-3-gates-log-entry.md` |
| `bazel run //parser-equivalence:update_ratchets` | The parser's counts of test models, in the next table |

**The parser's counts** move again with steps 5 and 7. A file's "rejected" count that rises needs a line in `PeRatchets.HISTORY` that names the
file and bears the day you write it. A line dated before the branch's first commit (30 December) does not count, and two are:

| Step | Test file | Matched | Rejected | The line |
|---|---|---|---|---|
| 3 | `DeployedAccessPoints.java` | | 1 to 2 | To be written |
| 3 | `AnotherTeamsProductTest.java` | | 0 to 1 | There, dated 29 December: give it your day |
| 5 | `PublicFileTest.java` | 1 to 2 | 5 to 10 | There, for all three files of step 5, dated 29 December: give it your day, and 10 in place of 5 |
| 5 | `OtherTeamsTest.java`, `PublishCommandTest.java` | 1, new, for the first | 3 and 4, as recorded | The same line |
| 7, #783 | `AskedThroughADataSpaceTest.java` | 1 to 2 | 1 to 3 | To be written |
| 7, #783 | `KeptBaseTest.java` | 3, new | | None needed |

Once the step below is on `main`, `python3 tools/guards/shrink_only.py --base origin/main --head HEAD` names each larger number that lacks its dated
line, in three seconds and without Bazel. (Before that it may find nothing, since the notes of the step below count too.) A number that moves and is in neither table: stop and find out why. Then run the eight tests, and push.

**The owner's words in a design** go in one form, which CI reads: `**Signed off:** the user, 2027-01-02: "<their words>"`.
Their words are the line of their message with its answer, as they sent it, such as "Everything DECISIONS.md lists, so that the seven steps land on
main in order: yes".

**After the last one:** play the week on all three databases with `main`'s own package, write the counts into `GOAL.md`, and close #757, an earlier
try at step 3 whose session is gone. Then piece 2.

## 7. After the seven steps: what there is for each piece

`GOAL.md` has the order of the pieces, what each turns, and when it is done. This is where the material of each is. A piece that needs a design goes to
the owner as a page first, before it is built. Everything else is in `LATER.md`, and waits.

| Piece | What there is |
|---|---|
| **2. The week through lite's server,** and **3. from the browser** | Not built, so nobody knows what they will find. `work/story-through-the-server.md` says what there is to build on, the first piece, and what to settle with the owner. The table in section 13 says what is tested already. On Snowflake it takes one token for the user's second role, which holds one person's rights at a time (`story/lakes.py`). The owner was asked for it on 31 December: make it only on their yes |
| **4. DuckDB for several people:** lite's server with one DuckDB inside it that knows who is asking, each with their own rights and their own rows | The owner's idea of 26 December. Nothing is built, and the page is not signed: #686, `docs/designs/2026-12-26-one-duckdb-many-people.md` on `claude/deephaven-duckdb-with-people`. **Bring the page up to date, on a new branch from `main`, before asking for the signature.** It knows an owner, who may do anything, and readers. Two days later the owner of this repository signed four kinds of account (`docs/designs/2026-12-28-who-makes-and-who-loads.md`). By the page as it is, a team that loads would be an owner, and could read and change every team's tables. It also says that lite reads a product from its tables on Postgres and Snowflake, which is no longer so. **What is there today** is lite's own DuckDB server, the warehouse (`warehouse/`, on `main`, designed in `docs/SERVER_PROGRAM_2026_09_26.md`): people sign in with a password, an owner gives rights, a reader reads what they were given and no more, each their own rows. A page's own code can deploy, load, refresh and ask there (`runsOnWarehouse`). Python and lite's server cannot, and a team cannot load, since only an owner writes. `story/duckserver.sh` tries four of the five steps there in half a minute, over the products that the week deployed: 9.16 9.17 9.26 pass, and 9.3 does not |
| **5. A late file is told** | Point 5 of `unsigned/2026-12-30-barriers-across-teams.md`, a refresh that is told which day to expect. Not built: it waits for the yes in `DECISIONS.md`. Points 3, 4 and 6 of that page turn none of the 55: leave them, whatever the answer (`LATER.md`). **Half of it works today** (tried on 31 December on DuckDB and Postgres): where some of the evening's files have come, a `refresh` at 06:00 fails and says that the views wait at their barrier, over the last batches of `desk::Trades` and `desk::Prices`. Where none has come it ends well, and nobody is told |
| **6. Taking a delivery back** | `unsigned/2026-12-30-taking-a-delivery-back.md`, with five decisions for the owner. Not built. Tried by hand on DuckDB and Postgres |
| **7. What a column means, and who still reads it** | No design. For the first, the model has the words: a text for each access point, and one for each property of the class over it (`desk::Position.value`, "The quantity at the last close, in dollars"). In the database the columns have none. The page has to say where the text of a column comes from. For the second, `refreshed_from` says which products stand on which access point; nothing says who reads a column. Snowflake keeps a record of what was read, which may take an administrator, and Postgres and DuckDB keep none: not tried |
| **8. Parquet files on Postgres** | No design. Postgres reads none by itself. The owner's rule of 9 November, that a database reads a file with its own reader and never through Java, stands against lite reading it and sending its rows: the page asks about that first. The other way is an extension that a company installs in its Postgres: not tried |
| **9. The past, as it was reported** | Two parts, in this order. **First, a filter after a window runs before it:** `main` gives a wrong rank, total or previous value, on every database. The owner ruled on it on 13 December: their words are in #290's text. `main`'s register row S16 says the opposite until this lands. It is built: `handoff/window-land` in the bundle below, text in `work/window-fix-pull-request.md`. Not run: PCT, `core_tests_exec`, Postgres, the clouds. It replaces #290. **Then the past itself.** Agreed since 29 December: each product is deployed twice from its one query, as it is now and as a function of a time. The new design, `unsigned/2026-12-30-asking-for-a-past-date.md`, replaces what #752 and `handoff/products-as-of` built, and waits for the owner's yes. The checks that found the faults, and what each is: `work/past-dates-checks.md` |

**The bundle** `work/unpushed-work.bundle` holds four branches that are nowhere else. Piece 9 needs `handoff/window-land`, and its new design replaces
`handoff/products-as-of`. The other two are of `LATER.md`. To read it, in a checkout:

```bash
git fetch --shallow-since=2026-12-25 origin main claude/gifted-mccarthy-363y7h      # first, or the bundle is refused
git fetch /tmp/handoff/work/unpushed-work.bundle 'refs/heads/handoff/*:refs/heads/handoff/*'
```

They are of 29 and 30 December and conflict with the stack in 2 to 26 files each: bring one in when its turn comes, not before.

## 8. Working here

**A new container.** Run `tools/cloud-distdir.sh` first: it installs Bazel and the shared cache. The traps are in `docs/CLOUD_SESSIONS.md`.
Four cores, 16 GB, and little disk: stop a build before 3 GB are left. Never run `javac` beside a build of the native image.

**Where these pages are kept.** On the branch `claude/gifted-mccarthy-363y7h`. Write the counts into `GOAL.md` and what you find into `LATER.md` there, not in
`/tmp/handoff` alone, which goes with the container:

```bash
git fetch origin claude/gifted-mccarthy-363y7h && git worktree add -B claude/gifted-mccarthy-363y7h /tmp/pages FETCH_HEAD     # 330 MB
cd /tmp/pages/docs/records/lakehouse-handoff-2026-12-31                    # change the page, commit, and then:
git push origin claude/gifted-mccarthy-363y7h
```

It is also the branch of #752, which is on hold: push pages to it, and never merge it. The repository is public, and so is every word in them.

**The short loops.** `story/` and `tools/` here are this folder's, in `/tmp/handoff`; each was run on 31 December, but the last with a list alone:

| What | Command | Time here |
|---|---|---|
| The story | `story/play.sh <package> duckdb postgres` | 33 s |
| ... on Snowflake | the same with `snowflake`, below | 16 min 45 s |
| The rights between teams on lite's own DuckDB server | `story/duckserver.sh <a checkout> <package>`, after `play.sh` with the same package | 38 s |
| Java tests with no Bazel, at a checkout's root, once Bazel has built `//core:core_tests_planner` and `//core:core_tests_exec` there | `tools/java-tests.sh build`, then `tools/java-tests.sh run com.legend.planner.KeptBaseTest` | 1 min 39 s, then seconds |
| Python tests with no Bazel, on a fresh Postgres | `tools/python-tests.sh <package> test_teams test_teams_postgres` | 81 s |
| CI of a commit | `tools/wait-for-ci.sh <full sha>`, in the background | |
| Before a push, at a checkout's root | `tools/checks-before-a-push.sh`, or with a word to run a part of them | |

`<package>` is a folder that holds `legend_lite`, a `.whl`, or a CI artifact's `.zip`. CI keeps one for each commit whose Python tests passed:
`gh api "repos/neems2/legend-lite/actions/artifacts?name=legend-lite-wheel-linux&per_page=100" --jq '.artifacts[]|"\(.id) \(.workflow_run.head_branch) \(.workflow_run.head_sha[0:10])"'`.
Your own: `bazel build //python:wheel`. As root, the tests that start Postgres need `tools/postgres/as_unprivileged.sh`
(`docs/CLOUD_SESSIONS.md`, "Root").

**Snowflake.** Fetch the test account's key with the repository's own script, into a home of its own, and never print it:

```bash
mkdir -p /tmp/snow && HOME=/tmp/snow bash tools/cloud-lane-credentials.sh snowflake
LEGENDLITE_PCT_CLOUD_PROPERTIES=/tmp/snow/.legendlite/cloud-pct.properties /tmp/handoff/story/play.sh /tmp/lite-784.zip snowflake
```

It works in schemas and roles named `LITE_WEEK_...`, all inside the test database, and drops them. **Each person of the story is such a role.** Nobody can
sign in as a role that a database holds, so the user's second role holds one person's at a time (`story/lakes.py`). `story/no_right_too_many.py` takes each of the loading account's 21 rights away in turn: something was
refused every time, so none is too many (31 December).

For live tests through Bazel add two lines to `~/.bazelrc`:
`test --test_env=LEGENDLITE_PCT_CLOUD_PROPERTIES=/tmp/snow/.legendlite/cloud-pct.properties` and
`test --test_env=JAVA_TOOL_OPTIONS --test_env=HTTPS_PROXY --test_env=https_proxy --test_env=NO_PROXY --test_env=no_proxy`.

**Who gives the rights, in the story.** On Postgres and Snowflake each person has the rights that lite's `rights` prints for their account, and no others.
On Postgres they sign in with accounts of their own, and one more account, `security`, stands for the entitlements service and gives them. On Snowflake the test user's
first role does that. One right is given by hand on both: RISK's analyst may read RISK's own tables, which lite's list does not have.

**GitHub.** In a cloud session only `gh api` with REST works (`gh pr` and the like are refused). A pull request's events reach the session
that subscribed to it. A failed job's log: `gh api repos/neems2/legend-lite/actions/jobs/<id>/logs`.

**Reviews.** One for each pull request, when its CI is done: a fresh agent on Opus at medium effort, given `tools/ci/AUDIT_BRIEF.md` filled in and
nothing else. Post its report as a comment whose first line is
`independent-audit sha=<head> tier=<n> effort=medium verdict=<pass|fail> design=<page>`, each sha with all its 40 characters, or the line does
not count. Fix everything it finds in one go; the same reviewer looks again within the hour. A later commit that only fixes what was asked for
carries it: `independent-audit-carry sha=<head> from=<reviewed> why=<...>`. Before a third round, stop patching and find the cause.

**A fix to a lower step** is an added commit on that step's branch, then merged upwards through every branch above it.

## 9. Where the code is

Paths on #784's branch. The authority on layers is `AGENTS.md` ("Layer ownership") and `core/README.md`.

| What | Where |
|---|---|
| What a deploy makes; a load and a refresh | `core/src/main/java/com/legend/planner/`: `DeploymentPlanner`, `AccessPointPlanner`, `DataProducts`, `HistoryPlanner`, `RefreshedView`, `IngestBarrier` |
| Where a query runs; another team's product | the same folder: `PlanMaker`, `OthersRead`, `TableUses`; `core/.../compiler/OtherTeams.java` |
| Reading `#I{..}#` and `#P{..}#`, and dates | `core/.../compiler/spec/`: `IngestReads`, `AccessPointReads`, `DatedReads`; `core/.../resolver/`: `TemporalFrame`, `StagedRows` |
| Each database's own SQL | `core/.../sql/dialect/`: `DeployedViews`, `StoredReads`, `...BatchLanding` |
| The commands and the server's API | `core/.../server/`: `DeployCommand`, `LoadCommand`, `RefreshCommand`, `RightsCommand`, `PublishCommand`, `CheckCommand`, `LiteV1Api` |
| Python | `python/legend_lite/`: `deployment.py`, `queries.py`, `rules.py`, `compiler.py`, `server.py` |
| The browser | `datacube/src/runtime-engines.ts`, `saved-queries.ts`, `app/project-picks.ts`; `engine-client/src/doors/` |
| The teams' tests | `python/tests/teams.py`, `graphs.py` and the `test_teams*`, `test_graphs*` beside them; `core/src/test/java/com/legend/planner/AnotherTeamsProductTest.java`, `OtherTeamsTest.java`; `core/.../server/KerberosTeamsPostgresTest.java` |

**The designs**, all signed, in `docs/designs/`: `2026-12-22-lakehouse-end-to-end` (the whole), `2026-12-24-materialized-views-and-availability`,
`2026-12-26-any-query-as-a-view-or-a-product`, `2026-12-26-bitemporal-milestoning`, `2026-12-27-iceberg-tables`, `2026-12-28-who-makes-and-who-loads`,
`2026-12-29-data-products-are-the-public-interface`, `2026-12-29-lite-reads-a-product-as-it-is-deployed`,
`2026-12-29-teams-use-each-others-models`, and `2026-12-29-getting-data-in` (from #755's branch up).

## 10. Never

- Never merge or push to `main` without the owner's yes, nor push to a branch that the first message does not allow. (To mend or take back what your own
  landing broke, the yes to that landing is enough.)
- Never record a larger number, move a guard's list or change a test's answer without their yes. Never skip a test to get green.
- Never print, paste or commit a key, an e-mail address or an account number. **The repository is public.**
- Never make a token, a user or a role on a cloud account, or change the test bucket's rules, without asking. Roles inside the Snowflake test
  database, which the tests make and drop, are no such thing.
- Never drop a Snowflake schema you did not make without looking and asking.
- Never merge `claude/handover-teams-step-2`, and never touch another session's pull request.

## 11. What is left outside the repository

- **The Snowflake test database** had 374 schemas on 31 December. This work's old tests left most of them: names that start with `LITE_HL`
  (221), `LITE_AP` (66), `LITE_WS` (30), `LL_DUCKSF` (13), `LITE_PAGE` (6), and a few more `LITE_...`. They cost little. Dropping them needs
  the owner's word. Names such as `FIRM_SCHEMA` or `INTEGRATION_SCHEMA1` belong to others.
- **Three handover branches** of the sessions that built steps 2 to 5. The notes on two of them hold more detail than this page:
  `claude/handover-data-steps-2-4` (`handover/README.md`) and `claude/handover-teams-step-2` (`handover/HANDOVER.md`). The third,
  `claude/handover-teams-step-1`, is code alone.
  One thing there is no fault: a dated class made from a class with no dates gives the same rows at every date. The signed page
  `2026-12-24-model-to-model-whole` says so.
- **#752** is on hold: it holds the past dates that the new design replaces, and this folder. It conflicts with `main`, so CI runs no tests on it.
  Do not mend that and do not merge it. **#733** is another
  session's: leave it. **#686** is the unsigned design of piece 4.

## 12. What went wrong before, so that it does not again

- **Several pieces were built at once,** and none was finished. One at a time.
- **Things were called working that no person could use:** for a week, "a product can be queried" was true only for whoever could read the
  tables under it. Play the story, as separate people with separate rights, before saying that something works.
- **An ordinary case was called narrow.** If it is what the feature is for, it is the main case.
- **Reviews were used to find the design.** Past dates went through six, each finding one more wrong answer, because the rule itself
  guessed. Step back at the third.
- **The owner was asked to merge things that were not ready,** and asked again. Be ready first, then ask once.
- **A change the owner had approved fell off the list,** and three signed pieces with it. There is one list now, `GOAL.md`. What is signed and not on it is in
  `LATER.md`, where the owner can see it.

## 13. What was checked for this page, and what was not

**Checked on 31 December, at the end of that day's work,** with `main` at adba593a28: the heads, bases and checks on GitHub, and CI's packages; that each
branch holds the one below; every merge with `main`, tried without making it; that every file and branch named here exists.

**The week, played from this folder the same day.** On DuckDB and Postgres with the package of `main` and with that of each of the seven steps, by the script as
it is here: every count of `GOAL.md` for these two, and every "waits for" in its table, is what a run said. On Snowflake with the last step's package: 48, by the
script before its last change, which moves nothing there. `main`'s count there is worked out from a run of its package of the evening before
(e7f6fd4350): 26 passed, ten of them on a copy.

**The script was made stricter that day,** three times over:

- Each check was held against the words of its step, and six now ask for more: 9.1 9.30 9.43 9.45 9.46, and 9.40, a wish
  that is not counted.
- Postgres's accounts had more rights than lite prints. Now they have those, given by an account that stands for the entitlements service.
- What stands on a copy made by hand no longer passes: ten steps on `main`, and 9.24 with step 3. Nor does 9.12 on DuckDB, where nothing says who loaded.
  **So `main`'s counts are lower than the 26, 28 and 27 that the old session had told the owner.** Nothing in lite changed.
- Last of all, Thursday's order: the desk's job calls Tokyo's file the last at once, where the script had tried it without and sent the file again. Played again
  on DuckDB and Postgres with `main` and with the last step: the same counts.

**Checked once:** the reviews on GitHub; both test scripts; the bundle, in a fresh clone; that every command's target exists; a class with no dates, on
DuckDB; every signed page of this work, for what it promises and the code does not have. **Three fresh agents worked from these pages with nothing else to go by.**
Two followed the commands, one after the other, in clones of their own, without Bazel or Snowflake, the second as far as every merge of section 6. The third
read the first message, `GOAL.md` and the rest, said what it would do and what it would turn down, and looked for contradictions. What they found is mended.
**Never tried,** since both need the owner's yes: writing step 3's recorded numbers, and a merge itself.

**What is tested from where.** "CI" is #784's head, 31 December. "Cloud" is the cloud databases' run on #770's head (step 2), 30 December, and
nothing since. All of these passed.

| | From Python | Through lite's server | From the browser |
|---|---|---|---|
| The desk's week | DuckDB, Postgres, Snowflake, by hand | No | No |
| One team: files in, views kept, a product shown, all of it asked | DuckDB and Postgres, CI: `//python:deployment_test`, `deployment_postgres_test`. Snowflake, cloud: `deployment_snowflake_live_test` | Postgres, CI: `//core:kerberos_deployment_test`, `//python:server_kerberos_test`. Snowflake, cloud: `//engine-client:snowflake_server_live_test`. Not DuckDB | The page's own DuckDB, CI: `//datacube:browser_history_test`. Postgres through the server, CI: `kerberos_datacube_test`. Snowflake without the server and through it, cloud: `snowflake_live_test`, `snowflake_server_live_test` |
| Several teams that use each other's products | DuckDB and Postgres, CI: `//python:teams_test`, `teams_postgres_test`. Snowflake, by hand: `teams_snowflake_live_test` | Postgres, CI: `//python:teams_server_kerberos_test`. Not DuckDB, not Snowflake | Only that a data space over a product opens: on the page's own DuckDB (`//datacube:verify_live_desk_test`) and on Postgres through the server (`kerberos_datacube_test`), CI. Not a view kept on another team's product, nor a barrier that waits for it, nor their public file |

**Not shown by anything yet:**

- Steps 3 to 7 on the cloud databases in CI (`run-cloud` ran on step 2 only). The story and the teams' live tests were run on Snowflake by
  hand.
- Several teams through lite's server on Snowflake. One person's work is, by a token that the test makes for itself and takes away.
- Two people of different names on Snowflake. The rights of each account are shown there, but Snowflake sees one user whatever role they hold. So a
  product that gives each reader their own rows was read there by one person only, and a load says the same name whoever it was. It takes a second
  user, which only an administrator of the account can make: none of this user's roles may.
- Two teams that deploy and refresh at the same moment on Snowflake. It is tested on Postgres (`teams_postgres_test`), and can be done with the user's
  two roles.
- Several people on one DuckDB through lite's server: not built (piece 4).
- The story through the server or from the browser: it is played from Python alone.
- The recorded numbers in section 6: they are what CI printed on 30 and 31 December, before the merge of `main`.
- Older stories (1 to 8) stop at rules that came after them. They were left out, and are not needed.
