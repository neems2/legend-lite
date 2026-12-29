# The scripts of 2026-12-28, as they stood

Each expects its folder at `S` (its second or third line): change that path. `B` is `S/bench` (its builds and models: the
older kit beside this one). None is ever merged.

- `cc.sh <tree> <out> 60`: a plain compile, about 24 s. `nc.sh`: the null checker. `full.sh` and `s2/check.sh <name>`:
  both large models, then 3,614 random ones, against `main`'s answers (5 minutes).
- `unit/all.sh <classes> <tree> <out>`: the core's tests compiled; `unit/run.sh <classes> <tree> <out> <regex> [jvms]` runs
  them (it needs DuckDB's library and the test resources, unpacked from Bazel's outputs); `unit/guards.sh`: the guards.
- `dump/run.sh <classes> <out> <tree>`, `dump/cmp.py <a> <b> 12 12`: the typed code of every generated function of the stress
  corpus, two builds compared.
- `s2/jvmtime.sh <name> <commit> <base> 3`: a commit timed on the JVM in lite mode. `bench/turns/turns.sh`, `sum.py`: two
  builds in one JVM. `bench/pairs2.sh`: the same in Chromium. `jfr/prof.sh`: a sampled profile.
- `s2/fill.py`, `gold*.py`, `c2*.py` to `c5*.py`: one-time edits, applied; not to be run again.

## Model joins (2026-12-28, pull request 743)

| Tool | What it does |
|---|---|
| `joins/gen.py <classes> <sets a class> <table or model> <out>` | a project of classes in a ring, two joins each, by table joins or by model joins |
| `joins/genr.py <classes> <sets a class> <out>` | the same over relation functions, each set with keys of its own |
| `joins/ab.sh <classes before> <classes after> <launches> <runs> <models…>` | one compile check, lite's and legend-engine's modes, the two builds in turn; run nothing beside it |
| `mj/judge.sh <classes> <models…>` | what a compile refuses, in order, in lite's, legend-pure's and legend-engine's editions |
| `mj/plans.sh <classes> <models…>` | the refusals and the SQL of three queries that cross the association `m::A` |
| `mj/genm.py`, `mj/genm2.py` | random mappings with a model join: the second aims at types and multiplicities |
| `mj/ToJson.java <out folder> <models…>` | a model's text as legend-engine's JSON, compiled once to see it holds |
| `mj/chrome.sh` | an edit in Chromium, `main` against a change, taking turns in one tab: the join models and the two large ones, both modes (743's answers: `mj/chrome-743.txt`) |
| `mj/two.sh` | the two large models on the JVM, by pairs (743's answers: `mj/two-743.txt`) |
| `mj/Loop.java`, `Shares.java`, `Under.java` | a profile of one model's edits; two profiles side by side, method by method; the tree under one method |
| `mj/class-form` | the trial of a model join written over its two classes: the patch (against `8cea8549f7`; run `plans.sh` with `-Dtrial=1`), and the mappings `main` gets wrong |
| `mj/forms`, `mj/sample` | the usual ways to write one, and two models of each set the change was held to |

## Associations over their two classes (2026-12-29, pull request 746)

| Tool | What it does |
|---|---|
| `mj/data.sh <classes> <models…>` | each association on rows, both ways, against pairs made apart from it (`SHOW=1`: every answer). `mj/sets.sh <classes> <tag> <jvms>`: every hand-written set, `hand4` to `hand15`; `one` holds conditions that read themselves |
| `mj/askall.py`, `mj/askk.py`, `mj/ask.py`, `mj/pair.py` | read what `data.sh` printed: each model of a kind against its plain one; two builds against each other |
| `mj/sql.sh <classes> <models…>`, `mj/sqlcmp.py <old> <new>` | the SQL of each query a model asks of itself (a line `//? <query>`), and which grew. `mj/stack.sh`: where one is refused |
| `mj/upstream.py` | each of legend-engine's tests of a model join as a model of its own, for `sql.sh` |
| `mj/assoc.sh`, `mj/cmp.py` | the refusals and the SQL of four queries an end, two builds compared |
| `mj/jcmp.py`, `mj/jnew.py` | what `judge.sh` printed, two builds compared, every change by its form |
| `unit/recompile.sh <classes> <tree> <tests> <regex>`, `unit/one.sh`, `unit/some.sh` | a few of the core's tests, by hand, without Bazel (`OPTS=-Dlegend.test.lane=h2`) |
| `cifail2.sh <full sha>`, `failed.py <its folder>`, `applyci.py <its folder> <tree>` | the failed jobs of a run downloaded; each failing test named; each generated list the run found out of date brought to what it printed |
| `mj/time-746.txt` | 746's times on the JVM |

Compare two builds by running each over the same models and `cmp` on the two outputs; break the rule on purpose once, to see
that the models notice.
