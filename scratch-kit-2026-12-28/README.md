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
| `mj/forms`, `mj/sample` | the usual ways to write one, and two models of each set the change was held to |

Compare two builds by running each over the same models and `cmp` on the two outputs; break the rule on purpose once, to see
that the models notice.
