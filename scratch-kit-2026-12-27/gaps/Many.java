import com.legend.Compiler;
/** A union's member with a line that reads through a join to many rows, and queries that do not read that line. */
public class Many {
  public static void main(String[] a) {
    String model = """
      Class test::Person { name: String[1]; note: String[0..1]; }
      ###Relational
      Database test::Db ( Table A (ID INTEGER PRIMARY KEY, NAME VARCHAR(10)) Table B (ID INTEGER PRIMARY KEY, NAME VARCHAR(10))
        Table NOTE (ID INTEGER PRIMARY KEY, OF_A INTEGER, TEXT VARCHAR(10)) Join Notes(A.ID = NOTE.OF_A) )
      ###Mapping
      Mapping test::M (
        *test::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) }
        test::Person[a]: Relational { ~mainTable [test::Db]A name: [test::Db]A.NAME, note: [test::Db]@Notes | NOTE.TEXT }
        test::Person[b]: Relational { ~mainTable [test::Db]B name: [test::Db]B.NAME, note: [test::Db]B.NAME }
      )
      Mapping test::One ( *test::Person: Relational { ~mainTable [test::Db]A name: [test::Db]A.NAME, note: [test::Db]@Notes | NOTE.TEXT } )
      ###Connection
      RelationalDatabaseConnection test::C { store: test::Db; type: DuckDB; specification: DuckDB { path: '/tmp/x'; }; auth: Test; }
      ###Runtime
      Runtime test::R { mappings: [test::M]; connections: [ test::Db: [ c1: test::C ] ]; }
      ###Runtime
      Runtime test::R1 { mappings: [test::One]; connections: [ test::Db: [ c1: test::C ] ]; }
      """;
    var ctx = Compiler.compileModel(model);
    for (String rt : new String[]{"test::R", "test::R1"}) for (String q : new String[]{"|test::Person.all()->project(~[v: p|$p.name])", "|test::Person.all()->project(~[v: p|$p.note])"})
      try { System.out.println(rt + " " + q + "\n   " + String.valueOf(Compiler.query(ctx, q).plan(rt)).replaceAll("\\s+", " ").replaceAll(".*?statement=(.*?), slots.*", "$1")); }
      catch (RuntimeException e) { System.out.println(rt + " " + q + "\n   " + e); }
  }
}
