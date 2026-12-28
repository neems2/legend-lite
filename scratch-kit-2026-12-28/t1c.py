def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b,*n in pairs:
        n=n[0] if n else 1
        assert s.count(a)==n,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
T='core/src/test/java/com/legend/'
sub(T+'error/RefusalFeatureTest.java',[
('''    void aWithheldMappingsRefusalNamesIt() {
        assertEquals(CatalogFeature.DYNAFUNCTION, of("|f::Row.all()->project(~[id: x|$x.id])", "f::R"));
    }
''','''    void aWithheldMappingsRefusalNamesIt() {
        assertEquals(CatalogFeature.DYNAFUNCTION, of(MODEL
                .replace(" Join J(", " Filter Best(array_max(T.NAME) = 'a') Join J(")
                .replace("*f::Row: Relational { ", "*f::Row: Relational { ~filter [f::DB] Best "),
                "|f::Row.all()->project(~[id: x|$x.id])", "f::R"));
    }

    @Test
    void anUnsupportedLinesRefusalNamesIt() {
        assertEquals(CatalogFeature.DYNAFUNCTION, of("|f::Row.all()->project(~[best: x|$x.best])", "f::R"));
    }
'''),
])
sub(T+'normalizer/MappingCheckedAsPureTest.java',[
('''            new Probe("g2_groupby_nav_connected", "a ~groupBy key through a join from the set's table (a control)",
                    false, null,
                    "    ~mainTable [w::DB] PERSON\\n",
                    "    ~groupBy([w::DB] @PersonFirm | FIRM.LEGAL)\\n"
                        + "    ~mainTable [w::DB] PERSON\\n"),
''','''            new Probe("g2_groupby_nav_connected", "a ~groupBy key through a join from the set's table (a control)",
                    false, null,
                    "    ~mainTable [w::DB] PERSON\\n",
                    "    ~groupBy([w::DB] @PersonFirm | FIRM.LEGAL)\\n"
                        + "    ~mainTable [w::DB] PERSON\\n",
                    "    name: [w::DB] PERSON.NAME,\\n"
                        + "    age: [w::DB] PERSON.AGE,\\n"
                        + "    born: [w::DB] PERSON.BORN,\\n"
                        + "    kind: EnumerationMapping KM: [w::DB] PERSON.K,\\n",
                    "    name: max([w::DB] PERSON.NAME),\\n"),
            new Probe("g3_groupby_line_not_grouped", "a line of a ~groupBy set that is neither a key nor an aggregate",
                    false, "relation has no column 'name'",
                    "    ~mainTable [w::DB] PERSON\\n",
                    "    ~groupBy([w::DB] @PersonFirm | FIRM.LEGAL)\\n"
                        + "    ~mainTable [w::DB] PERSON\\n"),
'''),
])
