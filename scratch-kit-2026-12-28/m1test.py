p='/tmp/claude-0/s/042001204567/scratchpad/wt/p633/core/src/test/java/com/legend/integration/FilterThroughJoinsTest.java'
s=open(p).read()
old='''                Filter Late(ORDERS.ALLOC > 15)
            )
'''
assert s.count(old)==1
s=s.replace(old,'''                Filter Late(ORDERS.ALLOC > 15)
                Filter Joined(@Alloc | ORDERS.ID = 10)
            )
''')
old='''    /** A join on either of two columns, neither of them the other row's where it is null. */
'''
assert s.count(old)==1
s=s.replace(old,'''    /** A condition that takes a join a column takes too, and names another table's column there: the one the join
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

    /** A join on either of two columns, neither of them the other row's where it is null. */
''')
open(p,'w').write(s)
