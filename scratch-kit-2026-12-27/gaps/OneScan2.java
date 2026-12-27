import com.legend.Compiler;
/** Sets of a hierarchy on one table, each with a local property of one name, reached through a link that reads another property. */
public class OneScan2 {
  public static void main(String[] a) {
    String head = """
      Class test::Person { name: String[1]; }
      Class test::Base { b: String[0..1]; e: String[0..1]; }
      Class test::Sub extends test::Base { up: test::Person[0..1]; }
      Association test::Of { o: test::Base[0..1]; n: test::Person[0..1]; }
      ###Relational
      Database test::Db ( Table P (ID INTEGER PRIMARY KEY, NAME VARCHAR(10), K INTEGER) Table T (ID INTEGER PRIMARY KEY, S VARCHAR(10), U VARCHAR(10), K INTEGER)
        Join PT(P.K = T.ID) Join TP(T.K = P.ID) )
      """;
    String tail = """
      ###Connection
      RelationalDatabaseConnection test::C { store: test::Db; type: DuckDB; specification: DuckDB { path: '/tmp/x'; }; auth: Test; }
      ###Runtime
      Runtime test::R { mappings: [test::M]; connections: [ test::Db: [ c1: test::C ] ]; }
      """;
    String[][] sets = {
      {"the same local in both", "+loc: String[0..1]: [test::Db]T.S,", "+loc: String[0..1]: [test::Db]T.S,", ""},
      {"the same local, one extends the other", "+loc: String[0..1]: [test::Db]T.S,", "+loc: String[0..1]: [test::Db]T.S,", " extends [s1]"},
      {"one local, inherited", "+loc: String[0..1]: [test::Db]T.S,", "", " extends [s1]"},
      {"locals of one name, two columns", "+loc: String[0..1]: [test::Db]T.S,", "+loc: String[0..1]: [test::Db]T.U,", ""},
      {"no local", "", "", ""} };
    for (String[] s : sets) {
      String model = head + """
        ###Mapping
        Mapping test::M (
          *test::Person: Relational { ~mainTable [test::Db]P name: [test::Db]P.NAME, o[s1]: [test::Db]@PT, o[s2]: [test::Db]@PT }
          *test::Base[i]: Operation { meta::pure::router::operations::inheritance_OperationSetImplementation_1__SetImplementation_MANY_() }
          *test::Sub[s1]: Relational { ~mainTable [test::Db]T %s up: [test::Db]@TP, b: [test::Db]T.S }
          test::Sub[s2]%s: Relational { ~mainTable [test::Db]T %s up: [test::Db]@TP, b: [test::Db]T.S }
        )
        """.formatted(s[1], s[3], s[2]) + tail;
      System.out.println("== " + s[0]);
      var ctx = Compiler.buildModule(Compiler.parseModel(model)).context();
      for (String q : new String[]{"|test::Person.all()->project(~[v: p|$p.o.b])", "|test::Person.all()->graphFetch(#{ test::Person { name, o { b } } }#)->serialize(#{ test::Person { name, o { b } } }#)", "|test::Base.all()->project(~[v: p|$p.b])"})
        try { System.out.println("   " + q.substring(0, Math.min(70, q.length())) + "\n      " + String.valueOf(Compiler.query(ctx, q).plan("test::R")).replaceAll("\\s+", " ").replaceAll(".*?statement=(.*?), slots.*", "$1")); }
        catch (RuntimeException e) { System.out.println("   " + q.substring(0, Math.min(70, q.length())) + "\n      " + String.valueOf(e).replaceAll("\\s+", " ").substring(0, Math.min(230, String.valueOf(e).length()))); }
    }
  }
}
