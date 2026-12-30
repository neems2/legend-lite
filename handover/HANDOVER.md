# Handover: teams use each other's data (2026-12-30)

## Where the code is

- Step 1 on `main` alone: `local/step1-alone`, e17da555bb90283d7bb203a75fa5d6af57ec32e6 = 527b9be38a (reviewed) + `main` 3dd2ede672 + two commits of mine + `main` 655488251f (#768).
  - 55be35429d: an access point whose function says only `Relation<Any>` was deployed and then could not be read.
  - b18bce5a27: on DuckDB a class with dates over a product is worked out from the tables, as `main` does.
- Step 2: `local/step2`, code at cfede866aa6440685e35d7c0e59618491e7126ce, on top of #752's OLD code. This folder is one commit above it. `step2-own-changes.patch` is step 2 without #752 (its base is f21078dc9aad6230f6a7b924b1fbd905188d5bbe).
- #757 on GitHub: 852a84fcd4, untouched, still holds #752's old code.

## Step 1: what ran on e17da555bb

GREEN: `//core:guardrails`, `//core:census`, `//core:update_generated_4_test`, `//parser-equivalence:update_ratchets_test`, `:parser_parity`; every `core_tests_*` group that was reached (architecture, builtin, cache, compiler, deephaven, ide, lexer, lineage, lowering, model, normalizer, parser, planner, platform, protocol, resolver, root, server, setup, sql, testdatagen, testing); integration on H2 and SQLite; `//core:deployed_access_points_test`; `//core:history_loads_test`; the three team stories on Snowflake (each OK, by hand).

RED, ONE CAUSE, NOT MENDED: `//core:guardrails_edge` and `//compatibility/test-runner:guardrails` (both shards). The planner's entry `DataProducts.served` got a parameter (`boolean dated`), and ArchitectureTest's list of entries names it by its full signature. Mend: in `core/src/test/java/com/legend/ArchitectureTest.java`, the entry `planner.DataProducts#served(...)`: add `boolean` between `TypedAccessPointRead` and `String`, with a dated note; its caller is the same. No new entry and no other failure in the three logs.

NOT RUN on this commit: `//core:core_tests_exec` (its one failure as root is the container's: `KeptDuckDbFilesTest.aFileThatMayNotBeWrittenIsOpenedReadOnly_andRead`), DuckDB/other integration lanes, `//core:deployment_cases_test`, `//engine-client:deployment_cases_test`, `//datacube:bundle_budget_test`, `//tools/ci:shards_test`, `//tools/guards:lanes_sorted_test`, `//tools/format:all`, `//python:teams_test` (I CHANGED its dated story for DuckDB and have not run it), and everything on Postgres: `deployed_access_points_postgres_test`, `history_loads_postgres_test`, `account_rights_postgres_test`, `teams_postgres_test`. No CI. The comparison below was run on b18bce5a27, before #768 was merged.

UNREVIEWED: 55be35429d, b18bce5a27 and the merges. 527b9be38a passed its review (comment 8202201841 on #757).

## The comparison with `main` (folder `dates/`)

Two native libraries, DuckDB files of their own, same model and loads. Dated: 572 + 341 + 48 questions, none different, refusals' words included. Without dates: 86, those that differ are the ones in the table (`pr-text-step1-alone.md`); `what-main-answers-and-757-refused.md` is the older list, from before b18bce5a27: its part A no longer holds.
`run.sh <library> <tree> <folder> <script>`, all of them by `allprobes.sh`, held together by `cmpall.py`. The paths in the scripts are this machine's scratch folder. `probe.py` makes the data, the others need the file it leaves (`keep.duckdb`).

## Step 2

GREEN at cfede866aa's code or just before it (#752's old code beneath): nine stories on DuckDB (one is skipped there), Postgres and Snowflake; made-up graphs of 3 to 6 teams on DuckDB and Postgres; deployed access points; history loads on DuckDB and Postgres; the named guards; the bundle budget. Local review passed at 64233925c7; what came after (the merge of #752's newer code) is unreviewed.
NOT RUN: history suites on Snowflake and on Iceberg, browser tests, CI.

### To stand on step 1 alone

`git merge-tree --merge-base=f21078dc9a local/step1-alone local/step2` lists the conflicts. DO NOT simply merge `local/step2`: it carries #752's old code, which would come along without a conflict. Take the patch: `git apply --3way handover/step2-own-changes.patch` on step 1.

| File | Places | What it is |
|---|---|---|
| `planner/AccessPointPlanner.java` | 3 | the hard one: step 2 beside #752's past; keep `others`, `noState`, the lock first (`DeployedTables.locked()`); drop the view over another's past; keep step 1's `dated` in `asDeployed` |
| `planner/DeploymentPlanner.java` | 4 | drop what names a past |
| `sql/dialect/DeployedViews.java` | 2 | keep `ownersRights()`, new in step 1 |
| `planner/DataProducts.java`, `HistoryPlanner.java`, `compiler/spec/AccessPointReads.java`, `error/ErrorKind.java` | 1 each | step 2's side, without a past |
| `exec/DeployedAccessPoints.java` | 5 | expected answers name no past |
| `exec/DeployedAccessPointsPostgresTest.java`, `planner/AccessPointPlannerTest.java` | 3 each | the same |
| `server/DeployCommandTest.java`, `engine-client/test/fixtures/deployment-cases.json` | 1, 3 | the `past` column goes |
| `python/tests/teams.py`, `test_teams.py`, `test_teams_postgres.py`, `README.md` | 2, 1, 1, 1 | step 2's side, and step 1's new dated story |
| `exec/DeployedAccessPointsPast.java`, `docs/register/access-points-past.md` | whole | #752's: leave out |

After it: `bazel run //core:update_generated`; take out the "no past over another team's" rule and its words; the raise kinds that only a past used. Two of us guessed 2 to 4 hours of an agent's time; nothing of it was tried.
Not in step 2, waiting for the user's yes: a barrier's row for another team's access point, its `batch_attributes`, and rule 5 (it counts once caught up), one later piece.

## What is not written down elsewhere

- The branch: #752's old commits count as merged in #757. Reverting them there would hide them from a later merge of past dates. I would open a new branch and a new pull request from step 1 alone, and close #757. The user has not chosen.
- `DuckDB, own class with dates over a product written over a class with dates` is refused again, as on `main`; the signed page has it as "to fix". Agreed with the lead: past dates.
- A class made from another class (model to model) over a product ignores the date it is asked with, on `main` and here, and tells nobody: `Pure { ~src t::U ... }`, asked at any day, gives every row (`probe11.py`, A1). I found it on the last day and changed nothing. I do not know whether legend-engine does the same.
- 38 of the 572 are WRONG on `main` on DuckDB, and stay so: a business date over an access point that joins, ranks or looks at the row before (`cmp2.py` says which).
- `ColumnMissing`, `main`'s friendlier words where a table lacks a column of the model, went away with #757; a dated class on DuckDB would now show the database's own words there. Not tried.
- A deploy as root in a container cannot start the embedded Postgres: `--strategy=TestRunner=standalone "--run_under=<repo>/tools/postgres/as_unprivileged.sh ..."`. One Bazel server at a time in 15 GB; the test-runner's guardrails take 6 minutes.
- `ratchets.tsv` and `PeRatchets.java` hold the same notes in the same order.
- After a merge that touches natives, `native-claims.tsv` is made again by `bazel run //core:update_generated`.

## What I would do next

1. Mend the entry's signature; run what did not run, `teams_test` first.
2. One review of the whole difference from `main`.
3. The user's choice of branch, the table to them, CI, one run of the cloud lanes.
4. Then step 2 by the patch.
