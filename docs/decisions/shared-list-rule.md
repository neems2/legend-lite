# The shared-list rule: no new shared lists, no new typed totals (2026-12-24)

**Signed off:** the user, 2026-12-24, of a rule to "add no new shared lists or totals" as put to them: "We should
definitely add agents.MD to not add new shared lists for sure".

- **A shared list** is one file that unrelated changes each add to: an allowlist, a ledger, recorded results with a line
  a test, a log, a list of tests. Two changes that add a line in the same place clash, however different they are.
- **A typed total** is a number in a file that unrelated changes each retype: a ceiling, a count, a size.
- **Instead of a list,** a folder with one file an entry, named by what the entry is about, its reason and date inside.
  `docs/register/` and `docs/gates/log/` are the pattern.
- **Instead of a total,** add the entries up. Where there is no list of entries, record it in parts that unrelated
  changes do not share: a number a source file, each in its own file.
- **A guard's limit is never computed from the code it limits:** it would then pass whatever is added. Its entries, or
  its numbers a source file, are what is recorded and held exactly; only their sum is computed.
- **The test:** would two unrelated changes both edit this file? Then it is a shared list, whatever its format.
- **What exists is not covered:** an entry added to an existing list is not a new list. Splitting the existing lists and
  totals takes a design of its own.

**Why.** Measured 2026-12-24, by replaying every merge of `main` into a branch since 2026-08-14 (463). The register
clashed in 21 of the 151 before 2026-12-09, the day it became one file a row, and in 4 of the 312 from that day on; the
gates' log, split the same day, in 19, then 2. From 1 to 24 December such merges had 251 file clashes, 117 of them in
shared lists, recorded results or guard tests. Three new lists landed on 2026-12-23 (`scripts/corpus/parity/`), and two
of them had clashed within a day.
