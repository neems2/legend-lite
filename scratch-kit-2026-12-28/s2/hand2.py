D='/tmp/claude-0/s/042001204567/scratchpad/wt/ops/docs/records/mapping-compile-2026-12-25/'
p=D+'HANDOVER.md'; s=open(p,encoding='utf-8').read()
def r(a,b):
    global s
    assert s.count(a)==1,(s.count(a),a[:90]); s=s.replace(a,b)
a=s.index("   own property, not its class. Built, timed (level), CI green on `aef6ca04`."); b=s.index("2. **Item 2.1b, branch")
s=s[:a]+'''   own property, not its class. Built, timed (level). Its review found one fault, M1, fixed in `bc3ea6c3`: the joins of a
   `~groupBy` set's lines are under its grouping, so every aggregate is of the rows they make, and a gap in such a line has
   to stay the whole class's, as `~distinct`'s and an explosion's are (`SetWalk.unwritten`). What it still needs: a second
   look at that fix, a green CI, then the user's word, as tests' answers move: the table in the pull request's description
   is what they are to be shown.
'''+s[b:]
r('''**What item 2.1b still needs.** Merge 729's fix in (`SetWalk` and `GroupBySynthesis` differ in shape there); run the
targets under "How a change is checked", the corpus boards and the edge tests; bring `FallbackLedgerTest`'s row for
`MappingNormalizer.java` down, if it says so, with a dated note; time it against 729's head; then a draft pull request on
top of 729's.''','''**What item 2.1b still needs.** The targets under "How a change is checked", the corpus boards and the edge tests, whole;
its timing against 729's head; then a draft pull request on top of 729's. 729's fix is merged in.''')
r('''- *Much is registered before it is known to be read*''','''- *Ask of every kind of gap whether it decides the set's rows* before its refusal is narrowed to a property. Two did and
  were missed at first, an explosion and a join under a `~groupBy`; both gave wrong answers in silence. The corpus boards
  found one, the review the other.
- *Much is registered before it is known to be read*''')
open(p,'w',encoding='utf-8').write(s)
