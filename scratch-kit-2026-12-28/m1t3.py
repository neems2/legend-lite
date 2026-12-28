p='/tmp/claude-0/s/042001204567/scratchpad/wt/p633/core/src/test/java/com/legend/integration/DistinctMappingIntegrationTest.java'
s=open(p).read()
def one(old,new):
    global s
    assert s.count(old)==1,(s.count(old),old[:80]); s=s.replace(old,new)
one('''            ###Mapping
            Mapping d::M
            (
''','''            ###Mapping
            Mapping d::Base
            (
              d::Inner[in2]: Relational { ~mainTable [d::DB]PERSON
                name: case(greaterThan([d::DB]@PF | [d::DB]PERSON.ID, 2), 'late', 'early') }
            )
            Mapping d::M
            (
              include mapping d::Base
''')
a=s.index('''        String included = MODEL
'''); b=s.index('''        String query = "d::Inlined.all()->project(~[name: x|$x.name, k: x|$x.inner.name])";''')
s=s[:a]+'''        String included = MODEL.replace("name: concat([d::DB]PERSON.KIND, 'x'), inner() Inline[in1]",
                "name: [d::DB]@PF | [d::DB]FIRM.NAME, inner() Inline[in2]");
'''+s[b:]
open(p,'w').write(s)
