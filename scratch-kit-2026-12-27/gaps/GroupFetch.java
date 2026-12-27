import com.legend.Compiler;
public class GroupFetch {
    public static void main(String[] a) {
        String m = """
###Pure
Class a::P { name: String[1]; total: Integer[1]; }
###Relational
Database a::DB ( Table T ( ID INTEGER PRIMARY KEY, NAME VARCHAR(20), V INTEGER ) )
###Mapping
Mapping a::M ( a::P: Relational { ~groupBy ( [a::DB]T.NAME ) ~mainTable [a::DB]T name: [a::DB]T.NAME, total: sum([a::DB]T.V) } )
###Connection
RelationalDatabaseConnection a::C { store: a::DB; type: DuckDB; specification: DuckDB { path: ''; }; auth: DefaultH2 {}; }
###Runtime
Runtime a::R { mappings: [ a::M ]; connections: [ a::DB: [ c: a::C ] ]; }
""";
        for (String q : new String[]{"|a::P.all()->graphFetch(#{a::P{name,total}}#)->serialize(#{a::P{name,total}}#)->from(a::M, a::R)"}) {
            try { System.out.println(Compiler.query(Compiler.compileModel(m), q).plan("a::R").toString().replaceAll("\\s+"," ").substring(0,300)); }
            catch (Throwable t) { System.out.println("!! "+t.getClass().getSimpleName()+": "+t.getMessage()); }
        }
    }
}
