# The parity grid: legend-engine's answer for every combination of mapping features

**Status:** proposed 2026-12-22. **Not signed off.**

**In one line:** generate small models that cover every pair, then every triple, of mapping features; record what
legend-engine answers for each; compare lite with the record on every pull request; and let the list of differences,
not whoever is looking, decide what is worked on next.

## Why

The stress corpus has 6,202 tests and lite runs them in 76 seconds (2026-12-22, on PR #426's branch): 5,813 right, 57
wrong, 284 refused, 36 whose assertion our runner does not judge, 12 skipped. It crosses what a *property* can be with
what a *query* can ask. It does not cross how a *class* is mapped: several mappings of one class, one that extends
another, one written in an included mapping, an association line that names one of them.

That is where the wrong rows are. Two grids written by hand (43 small mappings, 88 queries) were asked of
legend-engine 4.145.0 and of main. Legend-engine answers 50 of the queries. Lite gives the same rows for 17, refuses 22,
and gives **wrong rows for 11**, from six shapes that no stress test catches.

## What it is

1. **The features,** one closed list with eight headings: how the class is mapped (8), how many mappings it has (3),
   what it extends (5), where it is written (4), how the property is mapped (12), the mapping's own filter and grouping
   (6), its dates (4), what the query asks (8). Combinations the grammar cannot write are left out by rule.
2. **The models,** generated from that list, each with its rows and one query. A first count: **118 models cover all
   1,006 pairs, and 948 cover all 10,731 triples.** Pairs first.
3. **Legend-engine's answers,** recorded in the repository: the rows, or its error. The mechanism exists
   (`//tools/engine-runner:update_batteries`, today one file of substring calls): this feeds it generated models. The
   nightly asks legend-engine again and fails if a recorded answer moved. No pull request runs legend-engine.
4. **The comparison,** on every pull request, on DuckDB and H2. Each model is one of: *same*; *refused*, legend-engine
   answers and lite says it cannot; *wrong*, both answer and the rows differ; *extra*, lite answers where legend-engine
   fails.
5. **The table,** generated: feature against feature, how many are the same, refused and wrong. It is the coverage
   report and the work list.

The 1,296 small models already asked of both compilers become the grid's compile half: whether a model compiles, by
edition.

## What fails a pull request

- A *wrong* or *extra* model that names no row of the register. The start list is what main does on the day it lands.
- Any model that was *same* and no longer is.
- A feature of the list that no model covers.

The *refused* list only shrinks.

## Who works on what

One list a lane, one session a lane. A lane takes its next group from its list and picks nothing else.

| Lane | Its list | Tests today | Code |
|---|---|---|---|
| 1. The grid | this page | 118 models, then 948 | `tools/engine-runner`, `compatibility` |
| 2. Services and the test runner | services with parameters (171), `EqualTo` (36), quoted cells in test data (15) | 222 | `test-runner` |
| 3. Model to model | a runtime that chains two mappings (35), then the grid's rows | 35 | `resolver`, the normalizer's model-to-model half |
| 4. How a class is mapped | the 11 wrong answers above, joins with a written type and `array_to_string` (16), then the grid's rows | 27 | the normalizer's relational half, `resolver` |
| 5. Functions and values | the 57 wrong answers, and 47 refusals in small groups | 104 | `builtin`, `lowering`, `sql` |

Lanes 1 and 2 share one file with the open pull requests (`TestKinds.java`, with #433 and #438) and can start at once.
Lanes 3 and 4 change what PR #426 and the two parked branches (`claude/class-read-from-its-own-main-mapping`,
`claude/a-set-that-extends-another`) change, so they start when those have landed. Lane 5 needs a third session, not a
wait.

## First, so that lanes do not collide

`ratchets.tsv` was changed by 79 commits in the last week, more than any other file. It and its Java twin are the only
conflicts with main today in #432, #434, #437 and #440. One file an entry, as the register and the gates log already are.

## Not in it

The stress corpus stays as it is: its expected answers come from its own calculator, never from an engine, and that is
worth keeping. Legend-pure's checks wait until this list is short. Speed is a separate test.
