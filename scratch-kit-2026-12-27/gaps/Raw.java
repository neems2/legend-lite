import com.legend.Compiler;
public class Raw {
  public static void main(String[] a) {
    String m = """
      Class test::Person { name: String[1]; age: Integer[0..1]; }
      ###Relational
      Database test::Db ( Table P (ID INTEGER PRIMARY KEY, NAME VARCHAR(10), AGE INTEGER) )
      ###Mapping
      Mapping test::M ( *test::Person[u]: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(p, q) }
        test::Person[p]: Relational { ~mainTable [test::Db]P name: [test::Db]P.NAME, age: [test::Db]P.AGE }
        test::Person[q]: Relational { ~mainTable [test::Db]P name: [test::Db]P.NAME, age: [test::Db]P.AGE } )
      ###Connection
      RelationalDatabaseConnection test::C { store: test::Db; type: DuckDB; specification: DuckDB { path: '/tmp/x'; }; auth: Test; }
      ###Runtime
      Runtime test::R { mappings: [test::M]; connections: [ test::Db: [ c1: test::C ] ]; }
      """;
    System.out.println(String.valueOf(Compiler.query(Compiler.compileModel(m), "|test::Person.all()->size()").plan("test::R")).replace("\n", "<NL>\n"));
  }
}
