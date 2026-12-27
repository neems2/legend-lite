import com.legend.Compiler;
import java.util.*;
/** One unsupported line in each kind of set: what the compile says and what each query answers. */
public class Gaps5 {
  static final String CONN = """

      ###Connection
      RelationalDatabaseConnection test::C { store: test::Db; type: DuckDB; specification: DuckDB { path: '/tmp/x'; }; auth: Test; }
      ###Runtime
      Runtime test::R { mappings: [test::M]; connections: [ test::Db: [ c1: test::C ] ]; }
      """;
  static final String CLASSES = """
      Class test::Person { name: String[1]; initial: String[0..1]; code: Integer[0..1]; address: test::Address[0..1]; }
      Class test::Address { street: String[0..1]; zone: String[0..1]; owner: test::Firm[0..1]; firm: test::Firm[0..1]; }
      Class test::Checked [ ok: $this.name->length() > 1 ] { name: String[1]; initial: String[0..1]; both() { $this.name + $this.initial->toOne() }: String[1]; twice() { $this.name + $this.name }: String[1]; }
      Class test::Firm { legal: String[1]; mark: String[0..1]; }
      Association test::Employment { firm: test::Firm[0..1]; employees: test::Person[*]; }
      Class test::Staff extends test::Person { badge: String[0..1]; }
      Class test::Guest extends test::Person { }
      Class test::Target { label: String[0..1]; letter: String[0..1]; }
      Enum test::Kind { A, B }
      Class test::Dept { dept: String[1]; total: Integer[0..1]; odd: Integer[0..1]; firm: test::Firm[0..1]; other: test::Firm[0..1]; address: test::Address[0..1]; }
      ###Relational
      Database test::Db (
        Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), CODE INTEGER, FIRM INTEGER, STREET VARCHAR(100), DEPT VARCHAR(10))
        Table OTHER (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), CODE INTEGER, FIRM INTEGER, STREET VARCHAR(100), DEPT VARCHAR(10))
        Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(100), CODE INTEGER)
        Join PersonFirm(PERSON.FIRM = FIRM.ID)
        Join PersonDept(PERSON.DEPT = FIRM.LEGAL)
        Join FirmFirm(FIRM.ID = {target}.ID)
        Join OtherFirm(OTHER.FIRM = FIRM.ID)
        Join OddFirm(chr(PERSON.CODE) = FIRM.LEGAL)
        Filter Odd(chr(PERSON.CODE) = 'a')
        View ODDVIEW (NAME: PERSON.NAME, LETTER: chr(PERSON.CODE))
      )
      ###Mapping
      """;
  record Case(String title, String mapping, String... queries) {}
  static String p(String body) { return "Mapping test::M ( " + body + " )"; }
  static String q(String cls, String path) { return "|test::" + cls + ".all()->project(~[v: p|$p." + path + "])->from(test::M, test::R)"; }
  static final String FIRM = " test::Firm[f]: Relational { ~mainTable [test::Db]FIRM legal: [test::Db]FIRM.LEGAL }";
  static final Case[] CASES = {
    new Case("the root cannot be written, another set can", p("*test::Person[a]: Relational { ~filter [test::Db]Odd ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME } test::Person[b]: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME }"), q("Person","name")),
    new Case("the root cannot be written, a link goes to it", p("*test::Person[a]: Relational { ~filter [test::Db]Odd ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME } test::Person[b]: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME } test::Firm[f]: Relational { ~mainTable [test::Db]FIRM legal: [test::Db]FIRM.LEGAL, employees[a]: [test::Db]@PersonFirm }"), q("Firm","legal"), q("Firm","employees.name")),
    new Case("no root, one of two cannot be written", p("test::Person[a]: Relational { ~filter [test::Db]Odd ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME } test::Person[b]: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME }"), q("Person","name")),
    new Case("no root, both can be written", p("test::Person[a]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME } test::Person[b]: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME }"), q("Person","name")),
    new Case("the root can be written, another cannot", p("*test::Person[a]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME } test::Person[b]: Relational { ~filter [test::Db]Odd ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME }"), q("Person","name")),
    new Case("three sets, the root and another cannot be written", p("*test::Person[a]: Relational { ~filter [test::Db]Odd ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME } test::Person[b]: Relational { ~filter [test::Db]Odd ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME } test::Person[c]: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME }"), q("Person","name")),
    new Case("in an included mapping", "Mapping test::Inner ( *test::Person[a]: Relational { ~filter [test::Db]Odd ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME } test::Person[b]: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME } ) Mapping test::M ( include test::Inner )", q("Person","name")),
    new Case("the including mapping's cannot be written, the included's can", "Mapping test::Inner ( test::Person[b]: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME } ) Mapping test::M ( include test::Inner *test::Person[a]: Relational { ~filter [test::Db]Odd ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME } )", q("Person","name")),
    new Case("mixed union in an included mapping", "Mapping test::Inner ( *test::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) } test::Person[a]: Relational { ~filter [test::Db]Odd ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME } test::Person[b]: Pure { ~src test::Firm name: $src.legal } test::Firm: Relational { ~mainTable [test::Db]FIRM legal: [test::Db]FIRM.LEGAL } ) Mapping test::M ( include test::Inner )", q("Person","name")),
    new Case("a line that names a set nobody writes", p("test::Person: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, firm[nope]: [test::Db]@PersonFirm }" + FIRM), q("Person","name"), q("Person","firm.legal")),
    new Case("two lines, one names a set nobody writes", p("test::Person: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, firm[nope]: [test::Db]@PersonFirm, firm[f]: [test::Db]@PersonDept }" + FIRM), q("Person","name"), q("Person","firm.legal")),
    new Case("mixed union in an included mapping, nothing withheld", "Mapping test::Inner ( *test::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) } test::Person[a]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME } test::Person[b]: Pure { ~src test::Firm name: $src.legal } test::Firm: Relational { ~mainTable [test::Db]FIRM legal: [test::Db]FIRM.LEGAL } ) Mapping test::M ( include test::Inner )", q("Person","name")),
    new Case("mixed union: a member's filter lite cannot write", p("*test::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) } test::Person[a]: Relational { ~filter [test::Db]Odd ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME } test::Person[b]: Pure { ~src test::Firm name: $src.legal }" + FIRM), q("Person","name")),
    new Case("two included mappings, the later's cannot be written", "Mapping test::One ( test::Person[a]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME } ) Mapping test::Two ( *test::Person[b]: Relational { ~filter [test::Db]Odd ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME } ) Mapping test::M ( include test::One include test::Two )", q("Person","name")),
    new Case("the root of an included mapping cannot be written, a link goes to it, and the mapping has its own root", "Mapping test::Inner ( *test::Person[a]: Relational { ~filter [test::Db]Odd ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME } ) Mapping test::M ( include test::Inner *test::Person[m]: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME } test::Firm[f]: Relational { ~mainTable [test::Db]FIRM legal: [test::Db]FIRM.LEGAL, employees[a]: [test::Db]@PersonFirm } )", q("Person","name"), q("Firm","employees.name")),
    new Case("nested includes, the later's cannot be written", "Mapping test::One ( test::Person[a]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME } ) Mapping test::Two ( *test::Person[b]: Relational { ~filter [test::Db]Odd ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME } ) Mapping test::Three ( include test::Two ) Mapping test::M ( include test::One include test::Three )", q("Person","name")),
  };
  static String shorten(String s, int n) { s = String.valueOf(s).replaceAll("\\s+", " "); return s.length() > n ? s.substring(0, n) : s; }
  public static void main(String[] a) {
    int n = a.length > 0 ? Integer.parseInt(a[0]) : 230;
    for (Case c : CASES) {
      System.out.println("== " + c.title());
      try {
        var ctx = Compiler.compileModel(CLASSES + c.mapping() + CONN);
        try { var failures = Compiler.compileFailures(CLASSES + c.mapping() + CONN, com.legend.compiler.spec.edition.Edition.LITE);
          System.out.println(failures.isEmpty() ? "  check: passes" : "  check: " + failures.size() + " " + shorten(String.valueOf(failures.get(0)), n)); }
        catch (RuntimeException e) { System.out.println("  check: raised " + e.getClass().getSimpleName() + " " + shorten(e.getMessage(), n)); }
        for (String query : c.queries()) {
          String what = query.replaceAll("\\s+", " ").replace("->from(test::M, test::R)", "").replace("test::", "");
          try {
            var plan = Compiler.query(ctx, query).plan("test::R");
            System.out.println("  " + what + "\n     answered  " + shorten(String.valueOf(plan).replaceAll("\\s+", " ").replaceAll("(?s).*?sql=(.*)", "$1"), n));
          } catch (RuntimeException e) { System.out.println("  " + what + "\n     refused  " + e.getClass().getSimpleName() + " " + shorten(e.getMessage(), n)); }
        }
      } catch (RuntimeException e) { System.out.println("  model refused: " + shorten(e.getMessage(), n)); }
    }
  }
}
