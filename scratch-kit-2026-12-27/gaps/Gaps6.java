import com.legend.Compiler;
import java.util.*;
/** One unsupported line in each kind of set: what the compile says and what each query answers. */
public class Gaps6 {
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
    new Case("a cast over a link, a leaf one of two sets cannot write", p("*test::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) } *test::Staff[a]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, badge: [test::Db]PERSON.DEPT, address ( street: [test::Db]PERSON.STREET, zone: chr([test::Db]PERSON.CODE) ) } test::Staff[b]: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME, badge: [test::Db]OTHER.DEPT, address ( street: [test::Db]OTHER.STREET, zone: [test::Db]OTHER.DEPT ) } test::Firm[f]: Relational { ~mainTable [test::Db]FIRM legal: [test::Db]FIRM.LEGAL, employees[a]: [test::Db]@PersonFirm, employees[b]: [test::Db]@OtherFirm }"),
      q("Person","name"), "|test::Firm.all()->project(~[v: f|$f.employees->subType(@test::Staff).name])->from(test::M, test::R)", "|test::Firm.all()->project(~[v: f|$f.employees->subType(@test::Staff).address.street])->from(test::M, test::R)", "|test::Firm.all()->project(~[v: f|$f.employees->subType(@test::Staff).address.zone])->from(test::M, test::R)"),
    new Case("the same, nothing unsupported", p("*test::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) } *test::Staff[a]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, badge: [test::Db]PERSON.DEPT, address ( street: [test::Db]PERSON.STREET, zone: [test::Db]PERSON.DEPT ) } test::Staff[b]: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME, badge: [test::Db]OTHER.DEPT, address ( street: [test::Db]OTHER.STREET, zone: [test::Db]OTHER.DEPT ) } test::Firm[f]: Relational { ~mainTable [test::Db]FIRM legal: [test::Db]FIRM.LEGAL, employees[a]: [test::Db]@PersonFirm, employees[b]: [test::Db]@OtherFirm }"),
      q("Person","name"), "|test::Firm.all()->project(~[v: f|$f.employees->subType(@test::Staff).name])->from(test::M, test::R)", "|test::Firm.all()->project(~[v: f|$f.employees->subType(@test::Staff).address.street])->from(test::M, test::R)", "|test::Firm.all()->project(~[v: f|$f.employees->subType(@test::Staff).address.zone])->from(test::M, test::R)"),
    new Case("one property's link routed under two classes", p("test::Person[p]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, firm[f]: [test::Db]@PersonFirm, firm[g]: [test::Db]@PersonDept, address ( street: [test::Db]PERSON.STREET, firm[f]: [test::Db]@PersonFirm, firm[g]: [test::Db]@PersonDept ) } *test::Firm[f]: Relational { ~mainTable [test::Db]FIRM legal: [test::Db]FIRM.LEGAL } test::Firm[g]: Relational { ~mainTable [test::Db]FIRM legal: [test::Db]FIRM.LEGAL }"),
      q("Person","name"), q("Person","address.street"), q("Person","firm.legal"), q("Person","address.firm.legal")),
    new Case("the same, one route each", p("test::Person[p]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, firm[f]: [test::Db]@PersonFirm, address ( street: [test::Db]PERSON.STREET, firm[g]: [test::Db]@PersonDept ) } *test::Firm[f]: Relational { ~mainTable [test::Db]FIRM legal: [test::Db]FIRM.LEGAL } test::Firm[g]: Relational { ~mainTable [test::Db]FIRM legal: [test::Db]FIRM.LEGAL }"),
      q("Person","name"), q("Person","address.street"), q("Person","firm.legal"), q("Person","address.firm.legal")),
    new Case("an aggregation-aware set, its main set's line", p("test::Person[p]: AggregationAware { Views: [ ( ~modelOperation: { ~canAggregate true, ~groupByFunctions ( $this.name ), ~aggregateValues ( ( ~mapFn: $this.code, ~aggregateFn: $mapped->sum() ) ) }, ~aggregateMapping: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME, code: [test::Db]OTHER.CODE } ) ], ~mainMapping: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, code: [test::Db]PERSON.CODE, initial: chr([test::Db]PERSON.CODE) } }"),
      q("Person","name"), q("Person","initial"), "|test::Person.all()->groupBy([p|$p.name], [agg(p|$p.code, y|$y->sum())], ['n','c'])->from(test::M, test::R)"),
    new Case("an aggregation-aware set, its view's line", p("test::Person[p]: AggregationAware { Views: [ ( ~modelOperation: { ~canAggregate true, ~groupByFunctions ( $this.name ), ~aggregateValues ( ( ~mapFn: $this.code, ~aggregateFn: $mapped->sum() ) ) }, ~aggregateMapping: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME, code: [test::Db]OTHER.CODE, initial: chr([test::Db]OTHER.CODE) } ) ], ~mainMapping: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, code: [test::Db]PERSON.CODE } }"),
      q("Person","name"), "|test::Person.all()->groupBy([p|$p.name], [agg(p|$p.code, y|$y->sum())], ['n','c'])->from(test::M, test::R)"),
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
