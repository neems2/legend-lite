import com.legend.Compiler;
/** A union, or a link's target, one of whose sets lite cannot write the rows of. */
public class Gaps15 {
  static String model(String mapping) {
    return """
      Class test::Person { name: String[1]; age: Integer[0..1]; firm: test::Firm[0..1]; }
      Class test::Firm { legal: String[1]; }
      ###Relational
      Database test::Db ( Table P (ID INTEGER PRIMARY KEY, NAME VARCHAR(10), AGE INTEGER, FIRM INTEGER) Table F (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(10), N INTEGER)
        Table G (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(10), N INTEGER)
        Join PF(P.FIRM = F.ID) Join PG(P.FIRM = G.ID) Filter Un(chr(F.N) = 'x') Filter Up(chr(P.AGE) = 'x') )
      ###Mapping
      """ + mapping + """

      ###Connection
      RelationalDatabaseConnection test::C { store: test::Db; type: DuckDB; specification: DuckDB { path: '/tmp/x'; }; auth: Test; }
      ###Runtime
      Runtime test::R { mappings: [test::M]; connections: [ test::Db: [ c1: test::C ] ]; }
      """;
  }
  static final String UNION = "meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_";
  public static void main(String[] a) {
    String f = "test::Firm[f]: Relational { ~filter [test::Db]Un ~mainTable [test::Db]F legal: [test::Db]F.LEGAL }\n";
    String g = "test::Firm[g]: Relational { ~mainTable [test::Db]G legal: [test::Db]G.LEGAL }\n";
    String u = "*test::Firm[u]: Operation { " + UNION + "(f, g) }\n";
    String p = "*test::Person[p]: Relational { ~mainTable [test::Db]P name: [test::Db]P.NAME, age: [test::Db]P.AGE, firm[f]: [test::Db]@PF, firm[g]: [test::Db]@PG }\n";
    String p1 = "*test::Person[p]: Relational { ~mainTable [test::Db]P name: [test::Db]P.NAME, age: [test::Db]P.AGE, firm[f]: [test::Db]@PF }\n";
    String pr = "*test::Person[p]: Relational { ~mainTable [test::Db]P name: [test::Db]P.NAME, age: [test::Db]P.AGE, firm: [test::Db]@PF }\n";
    String[][] models = {
      {"the union first, its member after", "Mapping test::M (\n" + u + f + g + p + ")"},
      {"the members first", "Mapping test::M (\n" + f + g + u + p + ")"},
      {"the members in an included mapping", "Mapping test::I (\n" + f + g.replace("test::Firm[g]", "*test::Firm[g]") + ")\nMapping test::M (\ninclude mapping test::I\n" + u + p + ")"},
      {"a link to the withheld set alone, of two", "Mapping test::M (\n" + f + g.replace("test::Firm[g]", "*test::Firm[g]") + p1 + ")"},
      {"a link to the class's only set", "Mapping test::M (\n" + f.replace("test::Firm[f]", "test::Firm") + pr + ")"},
      {"a link to the class's only set, by its id", "Mapping test::M (\n" + f.replace("test::Firm[f]", "*test::Firm[f]") + p1 + ")"},
      {"a union of Persons, one with a filter lite cannot write", "Mapping test::M (\n*test::Person[u]: Operation { " + UNION + "(p, q) }\n" + p1.replace("*test::Person", "test::Person")
          + p1.replace("*test::Person[p]: Relational {", "test::Person[q]: Relational { ~filter [test::Db]Up") + f.replace("test::Firm[f]", "*test::Firm[f]").replace("~filter [test::Db]Un ", "") + ")"},
      {"a union of Persons, linked to a union with a set lite cannot write", "Mapping test::M (\n*test::Person[u]: Operation { " + UNION + "(p, q) }\n" + p.replace("*test::Person", "test::Person")
          + p.replace("*test::Person[p]", "test::Person[q]") + f + g + u.replace("[u]", "[v]") + ")"},
      {"a union of Persons, each linked to a set of its own, one of them withheld", "Mapping test::M (\n*test::Person[u]: Operation { " + UNION + "(p, q) }\n" + p1.replace("*test::Person", "test::Person")
          + p1.replace("*test::Person[p]", "test::Person[q]").replace("firm[f]: [test::Db]@PF", "firm[g]: [test::Db]@PG") + f + g + u.replace("[u]", "[v]") + ")"},
      {"a union of Persons, each linked to a set of its own, one of them withheld, the other the root", "Mapping test::M (\n*test::Person[u]: Operation { " + UNION + "(p, q) }\n" + p1.replace("*test::Person", "test::Person")
          + p1.replace("*test::Person[p]", "test::Person[q]").replace("firm[f]: [test::Db]@PF", "firm[g]: [test::Db]@PG") + f + g.replace("test::Firm[g]", "*test::Firm[g]") + ")"},
      {"an association to a union with a set lite cannot write", "Mapping test::M (\n" + u + f + g + "*test::Person[p]: Relational { ~mainTable [test::Db]P name: [test::Db]P.NAME, age: [test::Db]P.AGE }\n"
          + "test::Assoc: Relational { AssociationMapping ( firm[p, f]: [test::Db]@PF, firm[p, g]: [test::Db]@PG, staff[f, p]: [test::Db]@PF, staff[g, p]: [test::Db]@PG ) }\n)"},
      {"a union that merges, one member withheld", "Mapping test::M (\n" + u.replace("union_OperationSetImplementation_1__SetImplementation_MANY_(f, g)", "merge_OperationSetImplementation_1__SetImplementation_MANY_([f, g], {f:test::Firm[1], g:test::Firm[1]|$f.legal == $g.legal})") + f + g + p + ")"},
      {"an inheritance, one of whose sets lite cannot write", "Mapping test::M (\n*test::Person[u]: Operation { meta::pure::router::operations::inheritance_OperationSetImplementation_1__SetImplementation_MANY_() }\n"
          + "*test::Worker[w]: Relational { ~filter [test::Db]Up ~mainTable [test::Db]P name: [test::Db]P.NAME }\n*test::Boss[b]: Relational { ~mainTable [test::Db]P name: [test::Db]P.NAME }\n)"},
    };
    String[] queries = {"|test::Firm.all()->project(~[v: x|$x.legal])", "|test::Person.all()->project(~[v: x|$x.name])", "|test::Person.all()->project(~[v: x|$x.firm.legal])",
        "|test::Person.all()->filter(x|$x.firm->isEmpty())->project(~[v: x|$x.name])"};
    for (String[] m : models) {
      System.out.println("== " + m[0]);
      String text = model(m[1]);
      if (m[1].contains("test::Assoc")) text = text.replace("; firm: test::Firm[0..1]; }", "; }").replace("###Relational\nDatabase", "Association test::Assoc { firm: test::Firm[0..1]; staff: test::Person[*]; }\n###Relational\nDatabase");
      if (m[1].contains("Worker")) text = text.replace("###Relational\nDatabase", "Class test::Worker extends test::Person { }\nClass test::Boss extends test::Person { }\n###Relational\nDatabase");
      try { Compiler.compileFailures(text, com.legend.compiler.spec.edition.Edition.LITE).forEach(v -> System.out.println("  CHECK " + String.valueOf(v).replaceAll("\\s+", " "))); }
      catch (RuntimeException e) { System.out.println("  CHECK THREW " + String.valueOf(e.getMessage()).replaceAll("\\s+", " ")); }
      try {
        var ctx = Compiler.buildModule(Compiler.parseModel(text)).context();
        for (String q : queries)
          try { System.out.println("  " + q + "\n     " + String.valueOf(Compiler.query(ctx, q).plan("test::R")).replaceAll("\\s+", " ").replaceAll(".*?statement=(.*?), slots.*", "$1")); }
          catch (RuntimeException e) { System.out.println("  " + q + "\n     " + e.getClass().getSimpleName() + ": " + String.valueOf(e.getMessage()).replaceAll("\\s+", " ")); }
      } catch (RuntimeException e) { System.out.println("  BUILD " + String.valueOf(e.getMessage()).replaceAll("\\s+", " ")); }
    }
  }
}
