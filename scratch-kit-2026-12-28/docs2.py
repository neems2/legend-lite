def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b in pairs:
        assert s.count(a)==1,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
R='docs/records/mapping-compile-2026-12-25/'
sub(R+'HANDOVER.md',[
("""## Faults of `main`'s, found and left

""","""## Faults of `main`'s, found and left

The first four give wrong rows; the others refuse what could be answered, or refuse in words that say nothing.

- **Links of one name in two places of a set** (a class embedded in itself with a link of one name in both places; an
  Inline of a set whose link has the name of another link) share one step, so one is read through the other's join: a
  link's step is named and found by its property's name (`JoinChainEmission.navSlotFor`, `Pipeline.navSlotByProp`). The
  switch gives each line a step of its own.
- **A union's rows are multiplied by a join to many of a member's line the query does not read.** A set alone is not.
- A class's property joined twice to one set: `DIFFERENCES_FROM_LEGEND_ENGINE.md`, section 42.
- In a union, an Otherwise block's own lines are passed over for its join (seen in SQL, not looked into).
- Two sets of a hierarchy on one table, one extending the other, each with a link and a local property, reached by a link
  that names both: "resolver bug: the arms of the single-table hierarchy … differently". `StackBuilder.collapseOntoOneScan`
  compares the first arm's readings as they stand with the others' moved onto its row; moving the first's too ends it.
- An Otherwise block whose property is named as a column of the set's table, whatever the case (property `firm`, column
  `FIRM`), is refused "relation has no column 'firm'" and fails lite's check: the step is then `firm_nav`, and
  `SetWalk.read` looks for the block's by the property's name. In a union a block's link so named meets an
  "IsolationWall" (`StackBuilder.collectLeaves`).
- An Inline line that takes in an included mapping's set whose lines take joins no other line carries is refused
  "relation has no column 'y'". A `~groupBy` set's link on a key no line maps, "relation has no column 'firm'".
- A line of a class's own property that names a set nothing has is passed over, and the property refused as not mapped,
  without the reason; an association's property gets it.
- A query over model-to-model sets whose sources form a ring goes round until the stack runs out.
"""),
])
