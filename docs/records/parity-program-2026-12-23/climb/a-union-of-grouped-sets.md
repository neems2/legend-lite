# A union of `~groupBy` sets

**What named it.** `CM_Union_GroupBy_Where_Relation` of the class-mapping generator: "union key thread 'ID_0' reads column
'ID', which no arm's row carries".

**What was wrong.** A union's row carries its members' table keys, to tell one member's rows from another's. A grouped set's
rows are its groups, not its table's, and hold no table key; the union read one all the same.

**What changed.** A grouped member brings no table key.

**Left, refused.** A union of `~distinct` sets that do not map the key, for the same reason. Legend-engine 4.145.0 answers
it without the distinct (finding F140): every row, the repeated ones too, where the set read alone is distinct.

**Tests.** `UnionOfGroupedSetsTest`: two grouped sets, a grouped one beside a plain one of the same table, a filter on the
key and on the aggregate.
