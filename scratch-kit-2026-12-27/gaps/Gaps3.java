import com.legend.Compiler;
import java.util.*;
/** One unsupported line in each kind of set: what the compile says and what each query answers. */
public class Gaps3 {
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
    new Case("union: a local a member cannot write", p("*test::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) } test::Person[a]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, +key: String[0..1]: chr([test::Db]PERSON.CODE) } test::Person[b]: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME, +key: String[0..1]: [test::Db]OTHER.DEPT } test::Firm[f]: Relational { ~mainTable [test::Db]FIRM legal: [test::Db]FIRM.LEGAL, +fkey: String[0..1]: [test::Db]FIRM.LEGAL } test::Employment: XStore { firm[a, f]: $this.key == $that.fkey, firm[b, f]: $this.key == $that.fkey }"),
      q("Person","name"), q("Person","firm.legal")),
    new Case("union of subtypes: an embedded leaf", p("*test::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) } test::Staff[a]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, badge: chr([test::Db]PERSON.CODE), address ( street: [test::Db]PERSON.STREET, zone: chr([test::Db]PERSON.CODE) ) } test::Person[b]: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME, address ( street: [test::Db]OTHER.STREET, zone: [test::Db]OTHER.DEPT ) }"),
      q("Person","name"), q("Person","address.street"), q("Person","address.zone"),
      "|test::Person.all()->project(~[v: p|$p->subType(@test::Staff).badge])->from(test::M, test::R)",
      "|test::Person.all()->project(~[v: p|$p->subType(@test::Staff).name])->from(test::M, test::R)",
      "|test::Person.all()->project(~[v: p|$p->subType(@test::Staff).address.street])->from(test::M, test::R)",
      "|test::Person.all()->project(~[v: p|$p->subType(@test::Staff).address.zone])->from(test::M, test::R)"),
    new Case("union: the only leaf of a block", p("*test::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) } test::Person[a]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, address ( zone: chr([test::Db]PERSON.CODE) ) } test::Person[b]: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME, address ( zone: [test::Db]OTHER.DEPT ) }"),
      q("Person","name"), q("Person","address.zone"), q("Person","address.street")),
    new Case("union: a link in a block", p("*test::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) } test::Person[a]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, address ( street: [test::Db]PERSON.STREET, owner[f]: [test::Db]@OddFirm ) } test::Person[b]: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME, address ( street: [test::Db]OTHER.STREET, owner[f]: [test::Db]@OtherFirm ) }" + FIRM),
      q("Person","name"), q("Person","address.street"), q("Person","address.owner.legal")),
    new Case("union with a model-to-model member", p("*test::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) } test::Person[a]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, initial: chr([test::Db]PERSON.CODE) } test::Person[b]: Pure { ~src test::Firm name: $src.legal, initial: $src.mark }" + " test::Firm[f]: Relational { ~mainTable [test::Db]FIRM legal: [test::Db]FIRM.LEGAL, mark: [test::Db]FIRM.LEGAL }"),
      q("Person","name"), q("Person","initial")),
    new Case("union with a model-to-model member's explosion", p("*test::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) } test::Person[a]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, initial: [test::Db]PERSON.DEPT } test::Person[b]: Pure { ~src test::Firm name: $src.legal, initial*: $src.mark }" + " test::Firm[f]: Relational { ~mainTable [test::Db]FIRM legal: [test::Db]FIRM.LEGAL, mark: [test::Db]FIRM.LEGAL }"),
      q("Person","name"), q("Person","initial")),
    new Case("a link to a union with a gap", p("test::Firm[f]: Relational { ~mainTable [test::Db]FIRM legal: [test::Db]FIRM.LEGAL, employees[a]: [test::Db]@PersonFirm, employees[b]: [test::Db]@OtherFirm } *test::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) } test::Person[a]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, initial: chr([test::Db]PERSON.CODE) } test::Person[b]: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME, initial: [test::Db]OTHER.DEPT }"),
      q("Firm","legal"), q("Firm","employees.name"), q("Firm","employees.initial")),
    new Case("grouped: two links, one of them on a key", p("test::Dept: Relational { ~groupBy([test::Db]PERSON.FIRM) ~mainTable [test::Db]PERSON total: sum([test::Db]PERSON.CODE), firm[f]: [test::Db]@PersonFirm, other[f]: [test::Db]@PersonDept }" + FIRM),
      q("Dept","total"), q("Dept","firm.legal"), q("Dept","other.legal"), "|test::Dept.all()->project(~[v: p|$p.firm.legal, w: p|$p.other.legal])->from(test::M, test::R)"),
    new Case("grouped: a link of two joins", p("test::Dept: Relational { ~groupBy([test::Db]PERSON.FIRM) ~mainTable [test::Db]PERSON total: sum([test::Db]PERSON.CODE), firm[f]: [test::Db]@PersonFirm > @FirmFirm }" + FIRM),
      q("Dept","total"), q("Dept","firm.legal")),
    new Case("one property's link routed under two classes", p("test::Person[p]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, firm[f]: [test::Db]@PersonFirm, firm[g]: [test::Db]@PersonDept, address ( street: [test::Db]PERSON.STREET, firm[f]: [test::Db]@PersonFirm, firm[g]: [test::Db]@PersonDept ) } test::Firm[f]: Relational { ~mainTable [test::Db]FIRM legal: [test::Db]FIRM.LEGAL } test::Firm[g]: Relational { ~mainTable [test::Db]FIRM legal: [test::Db]FIRM.LEGAL }"),
      q("Person","name"), q("Person","address.street"), q("Person","firm.legal"), q("Person","address.firm.legal")),
    new Case("a constraint and a derived property over it", p("test::Checked: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, initial: chr([test::Db]PERSON.CODE) }"),
      q("Checked","name"), q("Checked","both"), q("Checked","twice")),
    new Case("a relation function's set", p("test::Person: Relation { ~func test::rows():Relation<Any>[1] name: NAME, initial: DEPT }"), q("Person","name")),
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
