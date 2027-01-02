# The query plan: a hand-over kit

A scratch branch, never merged and never a pull request. It holds what a new session needs to carry on part one of
`docs/designs/2026-12-30-a-query-is-a-plan-of-steps.md` and cannot get from the pull requests: the measuring tools, the
probe sets, and how a piece is done. Written 2027-01-02, 11:30 UTC. The user's decisions and what they have been told
are not here: they are in the user's own notes file, which is not in this repository.

## Where the program is

- **The design**, signed: `docs/designs/2026-12-30-a-query-is-a-plan-of-steps.md` (on `main`). Its amendment, the plan
  of record for part one, is draft #792: nothing of part one lands before the pull request that deletes the old road is
  ready; part one lands as one merge; a two-hour trial and a pass mark fixed first for each piece; no tuning pass until
  the deletion.
- **The stack**, every pull request a draft, each based on the one before, the first on `main` (`adba593a28`):
  #772, #773, #778, #781, #787, #793, #795, #797, #798, #799, #800, #803, #804, #805, #806, #807, #812, #814, #816,
  #819, #821, #823, #827, #830. Beside it: #788 (the tuning pass, waits for the deletion, red on a size pin on
  purpose), #792 (the plan), #794 (a fix to today's code, by itself).
- **The count**, the program's one number: of the 39,023 statements that `//core:core_tests_integration`,
  `core_tests_normalizer` and `core_tests_planner` plan, the old road (the fold rules) still writes **1,439** at
  #830's head; the new code writes 96.3%. The target is 0, then the old road is deleted.
- **#830** (`claude/query-plan-own-selects`): its first review failed on three shapes the two roads wrote differently;
  the fix is `df6ed5630d`. It needs CI green, a second look by a new reviewer given the first report (posted on the
  pull request), and its description rewritten for the fixed head.
- **The next piece** is begun: `claude/query-plan-after-groups`, one work-in-progress commit on #830's first head
  (`c43e34c273`), to be rebased onto the fixed head. Steps after groups: a condition on them (in their select, as
  `HAVING`), a worked-out column that reads a total (over them), a choice of columns. Its first run moved 3,052 of its
  own 5,985 probe statements and wrote 190 differently, all one shape: a worked-out column over groups that holds a
  table query and reads a total. #830's fix for a list of columns (leave it to the fold rules) closes it the same way.
  Pass mark, fixed first: at least 80 of the counter's 119 "step after groups" statements planned, nothing written
  differently, the 22 targets passing.

## How a piece is done

1. **Pick by cause, not by size.** Run the counter on the head; its tally gives, for each statement the old road still
   writes, the reason the plan stopped and the statement's shape. Two reasons are often one cause.
2. **Fix the pass mark first** (how many of the statements aimed at must move; nothing written differently; the 22
   targets passing) and a two-hour box. A piece that misses stops and goes to the user.
3. **Read what the fold rules do** for the shape, and measure it on a debug build of the parent before writing
   anything: the rules decide by the select they have written, which a plan cannot always know.
4. **Write it.** Where the plan cannot tell what the fold rules would write, it returns null and the statement stays
   theirs. It never guesses, and today's code is never changed inside the stack.
5. **Compare** the parent's build and the changed build on every probe set (below): each statement's outcome, the SQL
   or the refusal's text. Every set must show 0 that differ.
6. `PlanTest` through Bazel, then the 22 targets (`tools/t19-wide.sh`), then the counter again on the committed tree.
7. Commit, push, CI, one review (`tools/ci/AUDIT_BRIEF.md`), the description. Every pull request of the stack leads
   with "Statements the old road still writes N -> M", says the worse result first, and quotes timing for the piece
   (12 rounds in each order; the timers' noise is about 6%).

## What went wrong before, and the rule each left

- A refusal raised by the plan's writer where today's code writes is not caught by the roads comparison: compare every
  probe statement's outcome between the parent's build and the changed build.
- The comparison runs the changed build with both roads written, so a statement the plan writes and today's code
  refuses shows today's refusal on both builds. `tools/compare/cmp0.py` runs both builds as the product does (one
  road) and shows them. Found on #830: a list of columns over groups, inside a value, that reads a column of the outer
  row which is itself a query, is refused by today's code and written by the plan.
- Hand-made grids miss what a random chain finds. Run `tools/random/rgen.py` and `rgen2.py` with fresh seeds before
  pushing (#830's review found three shapes in minutes this way).
- Probe both orders of every pair. The fold rules' failed first try takes table numbers: a table query written before
  the first read of a total makes every later name differ, and one written after it does not.
- "Is this select in an order" has to be asked of what the plan holds, not of the draft's steps: a select that begins
  at rows whose order is said again holds no `Order` step and is in an order.
- A shared node is recognised by identity. Neither the generators nor `PlanTest` holds a function: put each new step
  form into `UserFunctionIntegrationTest.STEPS_IN_FUNCTIONS`. Include nested queries whose inner step reads the outer
  row where both tables have a column of the same name. A new integration test runs on the H2 and SQLite lanes too.
- Never time while Bazel, a reviewer or a probe runs. Quote the aggregate against `main` as well as the step.

## The tools

They ran in one session's scratch folder and carry its paths: `S=/tmp/claude-0/s/729287805208/scratchpad` and the JDK
under Bazel's output base (`.../external/rules_java++toolchains+remotejdk25_linux/bin`). Replace both. `$S/wt` is a
git worktree of the branch being worked on.

| File | What it does |
|---|---|
| `tools/counter/t18-count.sh <out> <tsv name>` | The count. Patches the committed tree of `$S/wt` with the counter's lines (`apply-debug15.py`), runs the three targets, tallies (`t16-tally.py`), restores the tree. About 8 minutes; ends `COUNTDONE`. Refuses a dirty tree. The tsv: road, reason, the statement's shape outermost first, the test. |
| `tools/builds/mk3.sh <name> <tree>` | Compiles a tree's `com.legend.lowering` with `javac` into `$S/t1/<name>`, no Bazel, in seconds. |
| `tools/builds/dbgbuild20.sh` | The same for the committed `$S/wt` with the counter's lines in (a "debug build": it prints each statement's road and reason, and keeps the plan writer's refusal). |
| `tools/builds/classpath-jars.txt` | The 98 jars the probes run against, by name: `//core`'s test runtime classpath, copied once out of Bazel's output into `$S/cp/now`, their paths listed in `$S/cp/now.list`. The copying was not kept as a script. |
| `tools/probes/swap.sh <build> <model.pure> <queries.tsv> [true]` | Lowers each table query of a set on a build (`SwapProbe`); `BOTH=1` writes both roads and compares them; prints the road, the reason, and the SQL's hash and size or the refusal. `full.sh` prints the whole statement. `one.sh` is the same for class queries (`WhyProbe`). |
| `tools/compare/cmp.py <build a> <build b> <file list> [n]` | Every statement of a list of sets on the parent's build and on the changed build (its roads compared): totals, what moved to a plan by reason, what is left, and every statement whose outcome differs. `cmp0.py`: neither build compares its roads. |
| `tools/compare/final2.sh <tag>`, `q.sh`, `probes.sh`, `two-t19.py`, `two-t20.py`, `h-t20.sh` | The whole comparison of a piece, set by set (`B=<build>`); `fix.sh`, `fresh.sh`, `prod.sh` are #830's fix runs. |
| `tools/random/rgen.py <n> <seed>`, `rgen2.py` | Random chains of steps over three tables (`tds-model.pure`), a reviewer's; `ex.py` and `run.py` run statements on DuckDB. |
| `tools/timing/t16-timer.sh <set> <a> <b> <rounds>` | The lowering stage alone (`LowerBenchR`: a class query resolved once, then lowered in a loop), two builds, the order alternating, per-statement medians (`med.py`). It reads a large trading model that is not in this kit; the set used for #830 is in the probe sets as `t1/owns.tsv`. |
| `tools/t19-wide.sh` | The 22 targets a lowering change must pass before a push. |
| `tools/src/` | The probes' and the timer's Java sources, compiled with `javac` against the classpath and a build. |
| `probe-sets.tar.xz` | The probe sets that cannot be regenerated (613 files, 49 MB unpacked), under their scratch paths: #830's own 12,004 and nested 1,818, its edge sets, the next piece's 5,985, the earlier slices' table queries, views, class queries and worked-answers questions. |

## What is left, by the counter's reasons, at #830's head

In a value: a planned value 113; object fields 101; a join step 95; shared: a window column 89; a pivot 82; in a
value: a new instance 57; groups then a condition 56 (+3 shared); no reason recorded 50; a group step 43; an as-of
join 38; in a value: a fold 38; keyed rows then an aggregate 37; a declared type at a worked-out column 36 (+11
shared); a declared type at a join 59; a cast 33; `toOne` 30; a window column 29; groups then a worked-out column 28
(+4 shared); groups then a choice of columns 24; and smaller ones. The whole tail was sized once at about 30 pieces
by cause.
