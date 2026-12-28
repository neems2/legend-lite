D='/tmp/claude-0/s/042001204567/scratchpad/wt/ops/docs/records/mapping-compile-2026-12-25/'
p=D+'HANDOVER.md'; s=open(p,encoding='utf-8').read()
a=s.index("Part 2: pull request 729 is item 2.1a. It moves tests' answers, so it lands on the user's word."); b=s.index("**How each lands:**")
s=s[:a]+'''Part 2 is three steps, in this order:

1. **Item 2.1a, pull request 729** (branch `claude/part-one-closed-1798375995`): a line lite does not support refuses its
   own property, not its class. Built, timed (level), CI green on `aef6ca04`. Its review found one fault, M1 (the report is
   on the pull request): on a `~groupBy` set an aggregate that takes a join decides the rows the other aggregates are of, so
   a gap in such a line has to stay the whole class's, as `~distinct`'s and an explosion's are. The rule belongs in `SetWalk`
   (`unwritten`, and the `catch` around the carried chains), and `RefusalInvariantTest` needs a `~groupBy` shape. After the
   fix: the corpus boards regenerated, a second look, a green CI, then the user's word, as tests' answers move: the table
   in the pull request's description is what they are to be shown.
2. **Item 2.1b, branch `claude/building-operations-1798386729`**, cut from 729's: every generated function written through
   `BodyBuilder`, output identical. No pull request yet. "What item 2.1b still needs", below.
3. **The switch**, items 2.2 to 2.7 in one pull request. Not started. The speed is expected here and nowhere before, and
   is not measured: say what it gives, or that it gives nothing, before anything merges.

**What item 2.1b still needs.** Merge 729's fix in (`SetWalk` and `GroupBySynthesis` differ in shape there); run the
targets under "How a change is checked", the corpus boards and the edge tests; bring `FallbackLedgerTest`'s row for
`MappingNormalizer.java` down, if it says so, with a dated note; time it against 729's head; then a draft pull request on
top of 729's. Held to 729's head, `compare.sh` finds the projects model identical, and on the trading model 24 functions
that differ by one claim made once instead of twice (`trustOne(trustOne(x))`), with no plan different. Of 2,714 random
models 14 differ, and only in which of two true reasons is named: a link of a `~groupBy` set to a set that does not exist
(a mistake the compile reports either way), and a line with two gaps at once (the view it lands on, and `chr` in its
join).

**To put to the user with 729**, beside the moved answers:

- legend-engine refuses a graph fetch over a `~groupBy` set ("Store group by not allowed in graph fetch flow",
  `relationalGraphFetch.pure`, beside `~distinct`'s). lite answers it, on `main` too, and no register row says so.
  `docs/register/distinct-set-graph-fetch.md` is its twin; the same ruling is recommended.
- `main`'s own faults, listed below under "Faults of `main`'s": three look like one-line fixes. They are offered, not made.
- `main` answers from another set's rows, or another mapping's, where the class's own set cannot be written. 729 refuses
  with the reason instead, or answers from the right set.

'''+s[b:]
open(p,'w',encoding='utf-8').write(s)
