import com.legend.Compiler;
import com.legend.compiler.element.PureModelContext;
public class P {
    static final String HEAD = """
            Class w::Person { name: String[1]; age: Integer[0..1]; nicks: String[*]; }
            Class w::Firm { legal: String[0..1]; }
            Association w::PersonFirm { firm: w::Firm[0..1]; staff: w::Person[*]; }
            """;
    static final String TAIL = """
            ###Relational
            Database w::DB
            (
              Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(200), AGE INTEGER, FIRM_ID INTEGER)
              Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(200))
              Join PersonFirm(PERSON.FIRM_ID = FIRM.ID)
            )
            ###Connection
            RelationalDatabaseConnection w::Conn { store: w::DB; type: H2; specification: LocalH2 {}; auth: DefaultH2; }
            ###Runtime
            Runtime w::RT { mappings: [w::M]; connections: [w::DB: [c: w::Conn]]; }
            ###Mapping
            Mapping w::M
            (
            %s
            )
            """;
    static final String REL = "meta::pure::metamodel::relation::Relation<(ID:Integer, FIRM_ID:Integer)>";
    static final String SOME = "function w::some(): " + REL + "[0..1]\n{\n  #>{w::DB.PERSON}#->select(~[ID, FIRM_ID])\n}\n"
            + "function w::lots(): " + REL + "[*]\n{\n  #>{w::DB.PERSON}#->select(~[ID, FIRM_ID])\n}\n";
    static String set(String head, String... lines) {
        return "  " + head + ": Relational\n  {\n    ~groupBy([w::DB] PERSON.NAME)\n    ~mainTable [w::DB] PERSON\n    " + String.join(",\n    ", lines) + "\n  }\n";
    }
    static void ask(String at, String model, String... queries) {
        PureModelContext ctx;
        try { ctx = (PureModelContext) Compiler.compileModel(model); } catch (RuntimeException e) { System.out.println(at + " | MODEL " + e.getClass().getSimpleName() + ": " + e.getMessage()); return; }
        for (String q : queries) {
            try { var p = Compiler.query(ctx, q).plan("w::RT"); System.out.println(at + " | " + q + " | ok"); }
            catch (RuntimeException e) { System.out.println(at + " | " + q + " | " + e.getClass().getSimpleName() + ": " + e.getMessage()); }
        }
    }
    static void fn(String at, String body) {
        String model = HEAD + SOME + "function w::f(): Any[*]\n{\n  " + body + "\n}\n" + TAIL.formatted("");
        try {
            PureModelContext ctx = (PureModelContext) Compiler.compileModel(model);
            var fails = Compiler.compileAllBodies(ctx);
            System.out.println(at + " | " + String.valueOf(fails).replace('\n', ' '));
        } catch (RuntimeException e) { System.out.println(at + " | " + e.getClass().getSimpleName() + ": " + String.valueOf(e.getMessage()).replace('\n', ' ')); }
    }
    public static void main(String[] a) {
        String ages = "|w::Person.all()->project(~[age: p|$p.age])->from(w::M, w::RT)", names = "|w::Person.all()->project(~[name: p|$p.name])->from(w::M, w::RT)";
        String n = "name: [w::DB] PERSON.NAME", s = "age: sum([w::DB] PERSON.AGE)", m = "age: max([w::DB] PERSON.AGE)";
        ask("two aggregates", HEAD + TAIL.formatted(set("*w::Person", n, s, m)), ages, names);
        ask("two keys", HEAD + TAIL.formatted(set("*w::Person", n, n, s)), ages, names);
        ask("a key and an aggregate", HEAD + TAIL.formatted(set("*w::Person", n, "name: max([w::DB] PERSON.NAME)", s)), ages, names);
        ask("one key, one aggregate", HEAD + TAIL.formatted(set("*w::Person", n, s)), ages, names);
        String child = "  *w::Person[c0] extends [p0]: Relational\n  {\n    %s\n  }\n";
        ask("child replaces the two", HEAD + TAIL.formatted(set("w::Person[p0]", n, s, m) + child.formatted(s)), ages, names);
        ask("child keeps the two", HEAD + TAIL.formatted(set("w::Person[p0]", n, s, m) + child.formatted(n)), ages, names);
        ask("child replaces a key and an aggregate", HEAD + TAIL.formatted(set("w::Person[p0]", n, "name: max([w::DB] PERSON.NAME)", s) + child.formatted(n)), ages, names);
        String t = "#>{w::DB.PERSON}#", f = "#>{w::DB.FIRM}#", x = "w::Firm.all()", nav = "->meta::legend::lite::legacyNavigate(~firm: ", c = ", {p, g | $p.FIRM_ID == $g.ID})";
        fn("link ok", t + nav + x + ", " + f + c);
        fn("link target rows", t + nav + x + ", " + x + c);
        fn("link rows", "w::Person.all()" + nav + x + ", " + f + c);
        fn("link rows a string", "'a'" + nav + x + ", " + f + c);
        fn("link target rows a string", t + nav + x + ", 'a'" + c);
        fn("routes ok", t + nav + x + ", [meta::legend::lite::route(" + x + ", " + f + c + "])");
        fn("route target rows", t + nav + x + ", [meta::legend::lite::route(" + x + ", " + x + c + "])");
        fn("routes rows", "w::Person.all()" + nav + x + ", [meta::legend::lite::route(" + x + ", " + f + c + "])");
        fn("slot ok", t + "->join(~firm: " + f + c);
        fn("slot target", t + "->join(~firm: " + x + c);
        fn("slot source", "w::Person.all()->join(~firm: " + f + c);
        fn("assoc ok", "{a: w::Person[1], b: w::Firm[1] | meta::legend::lite::legacyAssocPredicate($a, $b, " + t + ", " + f + c + "}");
        fn("assoc first", "{a: w::Person[1], b: w::Firm[1] | meta::legend::lite::legacyAssocPredicate($a, $b, w::Person.all(), " + f + c + "}");
        String opt = "w::some()", many = "w::lots()", cc = ", {p, g | $p.FIRM_ID == $g.ID}";
        fn("link rows optional", opt + nav + x + ", " + f + c);
        fn("link rows many", many + nav + x + ", " + f + c);
        fn("link target optional", t + nav + x + ", " + opt + c);
        fn("link target many", t + nav + x + ", " + many + c);
        fn("routes rows optional", opt + nav + x + ", [meta::legend::lite::route(" + x + ", " + f + c + "])");
        fn("routes rows many", many + nav + x + ", [meta::legend::lite::route(" + x + ", " + f + c + "])");
        fn("route target optional", t + nav + x + ", [meta::legend::lite::route(" + x + ", " + opt + c + "])");
        fn("route target many", t + nav + x + ", [meta::legend::lite::route(" + x + ", " + many + c + "])");
        fn("a set's id", t + nav + x + ", " + f + cc + ", 'w_Firm')");
        fn("a set's id a number", t + nav + x + ", " + f + cc + ", 1)");
        fn("a set's id a call", t + nav + x + ", " + f + cc + ", 'a' + 'b')");
        fn("too many", t + nav + x + ", " + f + cc + ", 'a', 'b')");
        fn("too few", t + "->meta::legend::lite::legacyNavigate(~firm: " + x + ")");
        fn("no routes", t + nav + x + ", [])");
        fn("one route, no list", t + nav + x + ", meta::legend::lite::route(" + x + ", " + f + c + ")");
        fn("a route that is none", t + nav + x + ", ['a'])");
        fn("a list of a table", t + nav + x + ", [" + f + "])");
        fn("the condition no function", t + nav + x + ", " + f + ", true)");
        fn("a condition of one", t + nav + x + ", " + f + ", {p | $p.FIRM_ID == 1})");
        fn("a condition of three", t + nav + x + ", " + f + ", {p, g, h | $p.FIRM_ID == 1})");
        fn("a condition that is a number", t + nav + x + ", " + f + ", {p, g | $p.FIRM_ID})");
        fn("a condition of no such column", t + nav + x + ", " + f + ", {p, g | $p.NOPE == $g.ID})");
        fn("a condition that may be empty", t + nav + x + ", " + f + ", {p, g | [true, false]->first()})");
        fn("a condition of many", t + nav + x + ", " + f + ", {p, g | [true, false]})");
        fn("a route's condition of one", t + nav + x + ", [meta::legend::lite::route(" + x + ", " + f + ", {p | $p.FIRM_ID == 1})])");
        fn("a route's condition a number", t + nav + x + ", [meta::legend::lite::route(" + x + ", " + f + ", {p, g | $p.FIRM_ID})])");
        fn("the slot held already", t + "->meta::legend::lite::legacyNavigate(~NAME: " + x + ", " + f + c);
        fn("the slot held already, routes", t + "->meta::legend::lite::legacyNavigate(~NAME: " + x + ", [meta::legend::lite::route(" + x + ", " + f + c + "])");
        fn("the slot twice", t + nav + x + ", " + f + c + nav + x + ", " + f + c);
        fn("the extent a string", t + nav + "'a', " + f + c);
        fn("the extent a table", t + nav + f + ", " + f + c);
        fn("the extent a number of a function", t + nav + "1 + 1, " + f + c);
        fn("the extent of a class unmapped", t + nav + "w::Person.all(), " + f + c);
        fn("the extent in a filter", t + nav + "w::Firm.all()->filter(q | $q.legal == 'a'), " + f + c);
        fn("a slot of no function", t + "->meta::legend::lite::legacyNavigate(~firm, " + f + c);
        fn("a slot of a parameter", t + "->meta::legend::lite::legacyNavigate(~firm: z | " + x + ", " + f + c);
        fn("two slots", t + "->meta::legend::lite::legacyNavigate(~[firm: " + x + ", other: " + x + "], " + f + c);
        fn("read after", t + nav + x + ", " + f + c + "->map(r | $r.firm)");
        fn("read after, a column", t + nav + x + ", " + f + c + "->map(r | $r.NAME)");
        fn("read after, no column", t + nav + x + ", " + f + c + "->map(r | $r.NOPE)");
        fn("filtered after", t + nav + x + ", " + f + c + "->filter(r | $r.AGE > 1)");

    }
}
