# `run-platforms` runs the other platforms as the night does; a label event re-tests nothing green (2026-12-21)

**Signed off:** the user, 2026-12-21: "Yes do both CI fixes please" (the two fixes as described to them: the label runs
macOS, Windows and Linux arm64 like the nightly, and taking a label off after a green labelled run on the same commit
skips the re-run; asked for first as "After merging let's fix the label so runs platforms like nightly", and "see if
there is way to not rerun again when take label off?")

## The problem
- **The label ran the other platforms the slow way.** `run-platforms` ran macOS and Windows as one job per lane, so the
  slowest lane set the run's length. On #405 the labelled run (50691956889) took 34.9 minutes: one Windows lane job
  took 34.5 of them, and macOS's slowest 25.5. The nightly runs the same platforms as a build stage, early shards and
  late shards, packed from each platform's measured times (`tools/ci/shards-<platform>.json`). The night of 2026-12-20
  (50626755971) ran macOS's 42 jobs in 17.5 minutes, Windows' 33 in 18.6, and Linux arm64's 32 in 10.2, every test
  afresh.
- **Linux arm64 ran four lanes on a PR**, `corpus_duckdb`, `pct_duckdb`, `pct_h2` and `warehouse`, not its suite. A
  labelled PR checked less on arm64 than the night does: the night of 2026-12-20 found a 13-byte bundle budget
  difference there (`datacube/test/bundle-budget.test.ts`, fixed by #408), which no PR's label could have shown.
- **Taking a label off tested the same commit again.** The gate runs on `unlabeled` (2026-12-09, so removing
  `run-heavy` runs again without it), and AGENTS.md has a label taken off when its run ends. On #405, removing
  `run-platforms` after its green run started run 50695641293: 56 jobs, 3.9 minutes, for a commit already green.

## The rulings it rests on
- The merge flow (`docs/decisions/merge-flow-2026-12-10.md`, section 1): CI policy starts from a signed-off design.
- AGENTS.md's dev loop: labels are one-shot, on for one run and off when it ends; `run-platforms` is for rare changes.
  Unchanged: what changes is what the label runs, and what taking it off costs.
- The simple nightly (`docs/records/ci-clean-sheet-2026-12-07/NIGHTLY-SIMPLE.md`): PRs never read the night, and the
  cache is the one link. Unchanged: the labelled jobs use the PR's cache and never run afresh.
- `gates green` fails closed (`//tools/guards:ci_policy_test`). Kept: it needs every new job, and a skip is intended
  only where the plan did not ask for it.

## The approach
1. **Each other platform runs as the nightly runs it.** In `gate.yml`, the single `linux-arm`, `macos` and `windows`
   jobs become three each, as in `nightly.yml`:
   - `<p>-build`: the build stage;
   - `<p>-early`: the shards that read no piece of the stage;
   - `<p>`: the late shards and whole lanes.

   They read the same platform maps the night does, which `//tools/ci:shards_test` already holds to each platform's
   suite. The late shards follow the stage by `needs` with `!cancelled()`, as the night's do, not by Linux's wait
   step. A job waiting on `needs` holds no runner, so late shards never sit on a macOS or Windows runner while the stage
   queues for one. A build job that fails leaves its pieces for the shards to build, and reds the run itself. The
   runners are unchanged: `ubuntu-24.04-arm`, `macos-15` with `low-memory`, `windows-2022`. No job cap: the account runs
   180 jobs at once, and a labelled run is about 163. A dispatch keeps the lanes mode, since it names lanes.
   - *Why not the lanes mode:* one job per lane means the slowest lane sets the time. The shard maps exist to fix that.
2. **A label event tests nothing that already passed.** On a `labeled` or `unlabeled` event, the plan
   (`tools/ci/pr_plan.py`) reads the green runs of `gate.yml` on the PR's head commit, for this PR. It checks whether
   one ran every part the labels now ask for: Linux x86-64 always, and each platform, `run-heavy`'s jobs and
   `run-cloud`'s as asked. A run "ran a part" when each of the part's calling jobs ran a job that succeeded. If one did,
   `tests` is false, every job but the plan skips, and `gates green` reports in about a minute, with a notice naming the
   run. A read that fails tests everything, as the plan already does.
   - *Why not tell people to leave the label on:* a label left on runs its platforms again on every later push, which
     is what one-shot labels avoid.
   - *Why not drop `unlabeled` from the triggers:* removing a label after a red labelled run should still give a
     verdict without it. It still does, since no green run covers that commit.
3. **The Linux late shards' wait reads every page of the run's jobs.** A labelled run is about 163 jobs, or about 183
   with `run-heavy` and `run-cloud` too. The wait read 200 at most, and a stage job it could not see would have failed
   the shard as a stale map. Up to 200 jobs it makes the same calls as before.

## What it will not do
- **Not a re-test against a newer `main`.** A label event's skip stands on the head commit's green run, just as a green
  PR's verdict stands today while `main` moves. A push, or the merge queue once it is on, tests the new combination.
- **No partial runs.** A label that asks for more than ran runs everything; Linux answers from the cache.
- **Forks.** A fork's PR never skips: GitHub lists no pull request on a fork's run. A fork's labelled run gets no disk
  cache from its other platforms' stage: the fork-run sharing is tied to Linux's wait step, as
  `docs/designs/2026-12-13-fork-run-sharing.md` says for platforms and `run-heavy` jobs.
- **A re-run of a skipped run skips again.** To test again, push.
- **No change to the nightly,** to what the labels mean, or to when to use them.

## The proof
- Locally: `//tools/ci:night_test` (the new plan cases, and a check that the plan's parts name `gate.yml`'s callers and
  that `gates green` needs each one), `//tools/guards:ci_policy_test`, `//tools/guards:workflows_test` (actionlint,
  bite-checked with a planted error), `//tools/ci:shards_test`, zizmor, and `gates green`'s script on planted results.
- On the PR itself:
  - With the label on, the three platforms run as their three jobs each, from their maps, and go green.
  - With the label then off, the plan finds that green run, skips, and `gates green` reports in about a minute.

## Tier and landing
Tier xhigh (`.github/`, `tools/`, `gates/`). One PR, an audit at that tier, and the label once, for the proof above.
