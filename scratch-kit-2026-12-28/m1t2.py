p='/tmp/claude-0/s/042001204567/scratchpad/wt/p633/core/src/test/java/com/legend/integration/DistinctMappingIntegrationTest.java'
s=open(p).read()
old='''    /** Legend-engine answers two rows, other and staff, and cannot run the second query (register
     *  distinct-embedded-line). */
    @Test
    @DisplayName("a join inside an embedded mapping counts by its key")
'''
assert s.count(old)==1
s=s.replace(old,'''    /** The value names another table's column at the end of a join its owner's line takes: FIRM, where the join ends, has a
     *  column of the name. */
    @Test
    @DisplayName("a set of an included mapping is inlined with its value through a join")
    void byAnIncludedSetsValueThroughAJoin() {
        String included = MODEL
                .replace("name: concat([d::DB]PERSON.KIND, 'x'), inner()", "name: [d::DB]@PF | [d::DB]FIRM.NAME, inner()")
                .replace("  d::Inner[in1]: Relational { ~mainTable [d::DB]PERSON name: [d::DB]PERSON.KIND }", "")
                .replace("Mapping d::M\\n(", """
                        Mapping d::Base
                        (
                          d::Inner[in1]: Relational { ~mainTable [d::DB]PERSON
                            name: case(greaterThan([d::DB]@PF | [d::DB]PERSON.ID, 2), 'late', 'early') }
                        )
                        Mapping d::M
                        (
                          include mapping d::Base""");
        String query = "d::Inlined.all()->project(~[name: x|$x.name, k: x|$x.inner.name])";
        assertEquals("[[Acme, early], [Bolt, early], [Bolt, late], [null, early]]", rows(included, query));
        assertEquals("[[Acme, early], [Acme, early], [Bolt, early], [Bolt, early], [Bolt, late], [null, early]]",
                rows(included.replace("*d::Inlined: Relational { ~distinct", "*d::Inlined: Relational {"), query));
    }

'''+old)
old='''    private String answer(String filter, String query) {
        return Lean.run(MODEL.replace("*d::Plain: Relational {", "*d::Plain: Relational { " + filter), query, "d::RT", connection).rows().stream()
                .map(String::valueOf).sorted().toList().toString();
    }
'''
assert s.count(old)==1
s=s.replace(old,'''    private String answer(String filter, String query) {
        return rows(MODEL.replace("*d::Plain: Relational {", "*d::Plain: Relational { " + filter), query);
    }

    private String rows(String model, String query) {
        return Lean.run(model, query, "d::RT", connection).rows().stream().map(String::valueOf).sorted().toList().toString();
    }
''')
open(p,'w').write(s)
