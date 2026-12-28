R='/tmp/claude-0/s/042001204567/scratchpad/wt/p633/core/src/main/java/com/legend/normalizer/'
def edit(name, pairs, root=R):
    p=root+name; s=open(p).read()
    for old,new in pairs:
        assert s.count(old)==1,(name,s.count(old),old[:90])
        s=s.replace(old,new)
    open(p,'w').write(s)
edit('Pipeline.java',[
('''    /** The slot of each physical chain, as it is written. */
    private final Map<Written, String> slotOfChain = new java.util.HashMap<>();
''',''),
('''    /** The physical chain {@code chain} is carried, its last hop's sub-row in {@code slot}. */
    void hoisted(ResolvedSet.Chain chain, String slot) {
        slotOfChain.put(new Written(java.util.Objects.requireNonNull(chain.db(), "a chain the pipeline carries"),
                chain.written()), slot);
    }

    /** An expression over the rows takes {@code chain}, and is translated after this. The chain is not carried for it:
     *  one no line carries is a gap where the expression reads it. */
''','''    /** An expression over the rows takes {@code chain}, and is translated after this. The chain is not carried for it:
     *  one whose joins no other carries is a gap where the expression reads it. */
'''),
('''                Written written = new Written(db != null ? db : main.db(), chain);
                String slot = slotOfChain.get(written);
                if (slot == null) {
                    throw notHoisted(chain);
                }
                return new RelOpTranslator.Hoisted(slot, java.util.Objects.requireNonNull(
                        aliasToTargetTable.get(slot), "a slot reads a table"), java.util.Objects.requireNonNull(
                                navigated.get(written), "a chain an expression takes is resolved at load").end());
''','''                ResolvedSet.Chain resolved = java.util.Objects.requireNonNull(navigated.get(new Written(
                        db != null ? db : main.db(), chain)), "a chain an expression takes is resolved at load");
                String slot = slotAfter(resolved, chain.size());
                return new RelOpTranslator.Hoisted(slot, java.util.Objects.requireNonNull(
                        aliasToTargetTable.get(slot), "a slot reads a table"), resolved.end());
'''),
])
edit('JoinChainEmission.java',[
('''        if (pipeline != null && targetClassFqn == null) {
            pipeline.hoisted(chain, Objects.requireNonNull(prevAlias, "a chain has a hop"));
        }
''',''),
])
T='/tmp/claude-0/s/042001204567/scratchpad/wt/p633/core/src/test/java/com/legend/integration/'
edit('FilterThroughJoinsTest.java',[
('''    /** A condition that takes a join a column takes too, and names another table's column there: the one the join
     *  ends at has a column of the name, and the condition reads it. */
    @Test
    void aConditionReadsTheRowOfAJoinAColumnTakes() {
        for (String type : List.of("(OUTER) ", "")) {
            String filter = "~filter [store::DB] " + type + "@Spare | [store::DB] Joined";
            assertEquals("[[1, 100]]", rows(MODEL.replace("~filter [store::DB] NoAccount", filter)
                    .replace("id: [store::DB] ORDERS.ID", "id: [store::DB] ORDERS.ID, alloc: [store::DB] @Alloc | ALLOC.ACCOUNT"),
                    "id: o | $o.id, alloc: o | $o.alloc"), type);
            assertEquals("[[1, 100]]", viewRows(filter + " id: ORDERS.ID PRIMARY KEY, alloc: @Alloc | ALLOC.ACCOUNT"), type);
        }
    }
''','''    /** A condition takes a join of its own, one a column takes too or begins with, and names another table's column at
     *  its end: the table there has a column of the name, and the condition reads it. */
    @Test
    void aConditionReadsTheRowOfAJoinAColumnTakes() {
        for (String type : List.of("(OUTER) ", "")) {
            String filter = "~filter [store::DB] " + type + "@Spare | [store::DB] Joined";
            for (String column : List.of("@Alloc | ALLOC.ACCOUNT", "@Alloc > @Account | ACCOUNT.ID")) {
                assertEquals("[[1, 100]]", rows(MODEL.replace("~filter [store::DB] NoAccount", filter)
                        .replace("id: [store::DB] ORDERS.ID", "id: [store::DB] ORDERS.ID, alloc: [store::DB] " + column),
                        "id: o | $o.id, alloc: o | $o.alloc"), type + column);
                assertEquals("[[1, 100]]", viewRows(filter + " id: ORDERS.ID PRIMARY KEY, alloc: " + column), type + column);
            }
        }
    }

    /** So of the joins the filter itself goes through. */
    @Test
    void aConditionReadsTheRowOfItsFiltersFirstJoin() {
        for (String type : List.of("(INNER)", "(OUTER)", "")) {
            assertEquals("[[1]]", orders(through(type, null, "Joined")), type);
            assertEquals("[[1]]", orders(through(type, type, "Joined")), type);
        }
    }
'''),
], T)
