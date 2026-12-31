# Draft of the gates-log entry for step 3 (#774)

For `docs/gates/log/`, with the day it lands in its name. It belongs to `bazel run //spec:update_reference_lane`, and only after the owner has said yes to the grown records (`../DECISIONS.md`, step 3).

# 2026-12-30: the reference lane re-blessed, a data space's `get`

`meta::pure::metamodel::dataSpace::get` (by its context's name), `from(T[m], DataSpace[1])` and `from(T[m],
DataSpaceExecutionContext[1])` are platform functions now, with upstream's `DataSpace` and the classes it names in the
prelude. One of upstream's bodies, `get`'s, is no longer ours.

So `our functions` 16,886 to 16,885, `our bodies typed` 17,991 to 17,990, `ours only` 4,779 to 4,778. No other line moved.
