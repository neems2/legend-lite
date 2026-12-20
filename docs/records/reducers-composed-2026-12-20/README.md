# What legend-engine answers for PR #362's reducer questions (2026-12-20)

PR #362 asked legend-engine 4.145.0 eighteen questions about reducers inside other functions. They were asked on
DuckDB through `tools/engine-runner`, on 2026-12-20. Two register rows cite this record:
`docs/register/reducers-composed-where-engine-fails.md` and `docs/register/lists-of-reducers-refused.md`.

- `engine-probe.pure`: the model, the data and one service for each question. Each service's expected rows are the
  answer Pure defines.
- `testables.txt`: the runner's arguments, one service a line.
- `engine-report.tsv`: the runner's report, one line a service: PASS, FAIL or ERROR, then the service, its suite, its
  test, the milliseconds and the error, cut short.
- `engine-errors.txt`: the first lines of the four errors the runner wrote out in full, which hold the SQL that
  legend-engine sent.

To ask again, from the repository's root:
`bazel run //tools/engine-runner:testable -- <this folder>/engine-probe.pure @<this folder>/testables.txt
--report=<a file> --dump=<a folder> --limit=300`, with absolute paths.

## The answers

The data: group `a` holds 10, 20 and 30, group `b` holds 100 and 200.

| Services | What they ask | legend-engine 4.145.0 |
|---|---|---|
| `WinSum`, `WinSumTimes`, `GroupSumPlus`, `GroupSumMax` | a reducer alone, or inside `* 2`, `+ 1` or the two-argument `max` | passes, with Pure's answer |
| `WinSumPlus` | `$y->sum() + 1` over a window | error: DuckDB refuses the SQL, `syntax error at or near "OVER"` |
| `GroupOneElementPlus` | `[$y->sum()]->plus()` in a `groupBy` | error: it writes `sum(sum("root".N))`, "aggregate function calls cannot be nested" |
| `GroupConstantJoined` | `'z'->joinStrings()` in a `groupBy` | error while writing the SQL: "Unused format args. [4] arguments provided to expression "string_agg(%s,%s)"" |
| `GroupListMax`, `GroupCountListMax`, `GroupListMedian`, `GroupListOfExtremesMin`, `GroupListAverage`, `GroupListJoined`, `WinListMax` | a function reading, as a list, a list that holds a reducer's value (`[$y->sum(), 100]->max()` and the like), in a group or over a window | error while writing the SQL: "Unused format args. [2] arguments provided to expression "max(%s)"", the same for `median(%s)`, `min(%s)` and `avg(1.0 * %s)`, and three for `string_agg(%s,%s)` |
| `GroupListDistinctSize`, `GroupListSortAt` | `removeDuplicates()->size()` and `sort()->at(1)` over such a list | error while writing the SQL: "dyna function [removeDuplicates] is not registered", the same for `at` |
| `GroupListContains`, `WinListContains` | `contains(300)` over such a list | error: it writes `sum("root".N) like '%10%'`, which DuckDB refuses |

So legend-engine answers none of the lists the user's ruling of 2026-12-19, "option A", refuses, and none of the three
compositions `reducers-composed-where-engine-fails` records.
