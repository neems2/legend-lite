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
