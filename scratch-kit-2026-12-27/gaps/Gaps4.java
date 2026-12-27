import com.legend.Compiler;
import java.util.*;
/** One unsupported line in each kind of set: what the compile says and what each query answers. */
public class Gaps4 {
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
    new Case("grouped: one link on a key", p("test::Dept: Relational { ~groupBy([test::Db]PERSON.FIRM) ~mainTable [test::Db]PERSON total: sum([test::Db]PERSON.CODE), firm[f]: [test::Db]@PersonFirm }" + FIRM),
      q("Dept","total"), q("Dept","firm.legal")),
    new Case("grouped: one link on a key, beside a column", p("test::Dept: Relational { ~groupBy([test::Db]PERSON.FIRM, [test::Db]PERSON.DEPT) ~mainTable [test::Db]PERSON dept: [test::Db]PERSON.DEPT, total: sum([test::Db]PERSON.CODE), firm[f]: [test::Db]@PersonFirm }" + FIRM),
      q("Dept","total"), q("Dept","firm.legal")),
    new Case("grouped: one link on a mapped key", p("test::Dept: Relational { ~groupBy([test::Db]PERSON.DEPT) ~mainTable [test::Db]PERSON dept: [test::Db]PERSON.DEPT, total: sum([test::Db]PERSON.CODE), other[f]: [test::Db]@PersonDept }" + FIRM),
      q("Dept","total"), q("Dept","other.legal")),
    new Case("grouped: one link on a mapped key, then a gap", p("test::Dept: Relational { ~groupBy([test::Db]PERSON.DEPT) ~mainTable [test::Db]PERSON dept: [test::Db]PERSON.DEPT, total: sum([test::Db]PERSON.CODE), other[f]: [test::Db]@PersonDept, firm[f]: [test::Db]@PersonFirm }" + FIRM),
      q("Dept","total"), q("Dept","other.legal"), q("Dept","firm.legal")),
    new Case("grouped: a gap, then one link on a mapped key", p("test::Dept: Relational { ~groupBy([test::Db]PERSON.DEPT) ~mainTable [test::Db]PERSON dept: [test::Db]PERSON.DEPT, total: sum([test::Db]PERSON.CODE), firm[f]: [test::Db]@PersonFirm, other[f]: [test::Db]@PersonDept }" + FIRM),
      q("Dept","total"), q("Dept","other.legal"), q("Dept","firm.legal")),
    new Case("mixed union: a member's filter lite cannot write", p("*test::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) } test::Person[a]: Relational { ~filter [test::Db]Odd ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME } test::Person[b]: Pure { ~src test::Firm name: $src.legal }" + FIRM),
      q("Person","name")),
    new Case("relational union: a member's filter lite cannot write", p("*test::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) } test::Person[a]: Relational { ~filter [test::Db]Odd ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME } test::Person[b]: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME }"),
      q("Person","name")),
    new Case("mixed union: a model-to-model member with no source", p("*test::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) } test::Person[a]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME } test::Person[b]: Pure { name: 'x' }"),
      q("Person","name")),
    new Case("inheritance: one of two subclasses' filter", p("*test::Person: Operation { meta::pure::router::operations::inheritance_OperationSetImplementation_1__SetImplementation_MANY_() } test::Staff[s]: Relational { ~filter [test::Db]Odd ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME } test::Guest[g]: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME }"),
      q("Person","name")),
  };
  static String shorten(String s, int n) { s = String.valueOf(s).replaceAll("\\s+", " "); return s.length() > n ? s.substring(0, n) : s; }
  public static void main(String[] a) {
    int n = a.length > 0 ? Integer.parseInt(a[0]) : 230;
    for (Case c : CASES) {
      System.out.println("== " + c.title());
      try {
        var ctx = Compiler.compileModel(CLASSES + c.mapping() + CONN);
        try { Compiler.compileAllBodies(ctx); System.out.println("  check: passes"); }
        catch (RuntimeException e) { System.out.println("  check: " + e.getClass().getSimpleName() + " " + shorten(e.getMessage(), n)); }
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
