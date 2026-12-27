import com.legend.Compiler;
import java.util.*;
/** One unsupported line in each kind of set: what the compile says and what each query answers. */
public class Gaps {
  static final String CONN = """

      ###Connection
      RelationalDatabaseConnection test::C { store: test::Db; type: DuckDB; specification: DuckDB { path: '/tmp/x'; }; auth: Test; }
      ###Runtime
      Runtime test::R { mappings: [test::M]; connections: [ test::Db: [ c1: test::C ] ]; }
      """;
  static final String CLASSES = """
      Class test::Person { name: String[1]; initial: String[0..1]; code: Integer[0..1]; address: test::Address[0..1]; }
      Class test::Address { street: String[0..1]; zone: String[0..1]; }
      Class test::Firm { legal: String[1]; mark: String[0..1]; }
      Association test::Employment { firm: test::Firm[0..1]; employees: test::Person[*]; }
      Class test::Staff extends test::Person { badge: String[0..1]; }
      Class test::Target { label: String[0..1]; letter: String[0..1]; }
      Enum test::Kind { A, B }
      Class test::Dept { dept: String[1]; total: Integer[0..1]; odd: Integer[0..1]; firm: test::Firm[0..1]; address: test::Address[0..1]; }
      ###Relational
      Database test::Db (
        Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), CODE INTEGER, FIRM INTEGER, STREET VARCHAR(100), DEPT VARCHAR(10))
        Table OTHER (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), CODE INTEGER, FIRM INTEGER, STREET VARCHAR(100), DEPT VARCHAR(10))
        Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(100), CODE INTEGER)
        Join PersonFirm(PERSON.FIRM = FIRM.ID)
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
    new Case("column", p("test::Person: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, initial: chr([test::Db]PERSON.CODE), code: [test::Db]PERSON.CODE }"),
      q("Person","name"), q("Person","initial"), "|test::Person.all()->filter(p|$p.initial == 'a')->project(~[v: p|$p.name])->from(test::M, test::R)",
      "|test::Person.all()->project(~[v: p|$p.name])->distinct()->from(test::M, test::R)",
      "|test::Person.all()->graphFetch(#{test::Person{name}}#)->serialize(#{test::Person{name}}#)->from(test::M, test::R)",
      "|test::Person.all()->graphFetch(#{test::Person{name,initial}}#)->serialize(#{test::Person{name,initial}}#)->from(test::M, test::R)"),
    new Case("embedded", p("test::Person: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, address ( street: [test::Db]PERSON.STREET, zone: chr([test::Db]PERSON.CODE) ) }"),
      q("Person","name"), q("Person","address.street"), q("Person","address.zone"),
      "|test::Person.all()->graphFetch(#{test::Person{name,address{street}}}#)->serialize(#{test::Person{name,address{street}}}#)->from(test::M, test::R)",
      "|test::Person.all()->filter(p|$p.address->isNotEmpty())->project(~[v: p|$p.name])->from(test::M, test::R)"),
    new Case("inline", p("test::Person: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, address () Inline[a] } test::Address[a]: Relational { ~mainTable [test::Db]PERSON street: [test::Db]PERSON.STREET, zone: chr([test::Db]PERSON.CODE) }"),
      q("Person","name"), q("Person","address.street"), q("Person","address.zone"), q("Address","street"), q("Address","zone")),
    new Case("grouped: an aggregate of an aggregate", p("test::Dept: Relational { ~groupBy([test::Db]PERSON.DEPT) ~mainTable [test::Db]PERSON dept: [test::Db]PERSON.DEPT, total: sum([test::Db]PERSON.CODE), odd: sum(max([test::Db]PERSON.CODE)) }"),
      q("Dept","dept"), q("Dept","total"), q("Dept","odd")),
    new Case("grouped: an unsupported function in an aggregate", p("test::Dept: Relational { ~groupBy([test::Db]PERSON.DEPT) ~mainTable [test::Db]PERSON dept: [test::Db]PERSON.DEPT, total: sum([test::Db]PERSON.CODE), odd: max(chr([test::Db]PERSON.CODE)) }"),
      q("Dept","dept"), q("Dept","total"), q("Dept","odd")),
    new Case("grouped: an unsupported function in a key", p("test::Dept: Relational { ~groupBy(chr([test::Db]PERSON.CODE)) ~mainTable [test::Db]PERSON dept: chr([test::Db]PERSON.CODE), total: sum([test::Db]PERSON.CODE) }"),
      q("Dept","dept"), q("Dept","total")),
    new Case("grouped: an embedded block", p("test::Dept: Relational { ~groupBy([test::Db]PERSON.DEPT) ~mainTable [test::Db]PERSON dept: [test::Db]PERSON.DEPT, total: sum([test::Db]PERSON.CODE), address ( street: [test::Db]PERSON.STREET ) }"),
      q("Dept","dept"), q("Dept","total"), q("Dept","address.street")),
    new Case("grouped: a navigation that is not on a key", p("test::Dept: Relational { ~groupBy([test::Db]PERSON.DEPT) ~mainTable [test::Db]PERSON dept: [test::Db]PERSON.DEPT, total: sum([test::Db]PERSON.CODE), firm[f]: [test::Db]@PersonFirm }" + FIRM),
      q("Dept","dept"), q("Dept","total"), q("Dept","firm.legal")),
    new Case("distinct: a computed value", p("test::Person: Relational { ~distinct ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, initial: chr([test::Db]PERSON.CODE) }"),
      q("Person","name"), q("Person","initial")),
    new Case("a join's column", p("test::Person: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, initial: [test::Db]@OddFirm | FIRM.LEGAL, code: [test::Db]@PersonFirm | FIRM.CODE }"),
      q("Person","name"), q("Person","initial"), q("Person","code")),
    new Case("a navigation", p("test::Person: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, firm[f]: [test::Db]@OddFirm }" + FIRM),
      q("Person","name"), q("Person","firm.legal"), q("Person","firm.mark"), q("Firm","legal"),
      "|test::Person.all()->filter(p|$p.firm->isEmpty())->project(~[v: p|$p.name])->from(test::M, test::R)",
      "|test::Person.all()->graphFetch(#{test::Person{name}}#)->serialize(#{test::Person{name}}#)->from(test::M, test::R)",
      "|test::Person.all()->graphFetch(#{test::Person{name,firm{legal}}}#)->serialize(#{test::Person{name,firm{legal}}}#)->from(test::M, test::R)"),
    new Case("reached through another class", p("test::Person: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, firm[f]: [test::Db]@PersonFirm } test::Firm[f]: Relational { ~mainTable [test::Db]FIRM legal: [test::Db]FIRM.LEGAL, mark: chr([test::Db]FIRM.CODE) }"),
      q("Person","name"), q("Person","firm.legal"), q("Person","firm.mark")),
    new Case("filter", p("test::Person: Relational { ~filter [test::Db]Odd ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME }"), q("Person","name")),
    new Case("a view's column", p("test::Person: Relational { ~mainTable [test::Db]ODDVIEW name: [test::Db]ODDVIEW.NAME, initial: [test::Db]ODDVIEW.LETTER }"), q("Person","name"), q("Person","initial")),
    new Case("extends", p("test::Person[p]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, initial: chr([test::Db]PERSON.CODE) } test::Staff[s] extends [p]: Relational { ~mainTable [test::Db]PERSON badge: [test::Db]PERSON.DEPT }"),
      q("Person","name"), q("Person","initial"), q("Staff","name"), q("Staff","badge"), q("Staff","initial")),
    new Case("extends, the line overridden", p("test::Person[p]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, initial: chr([test::Db]PERSON.CODE) } test::Staff[s] extends [p]: Relational { ~mainTable [test::Db]PERSON initial: [test::Db]PERSON.DEPT }"),
      q("Staff","name"), q("Staff","initial")),
    new Case("union", p("*test::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) } test::Person[a]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, initial: chr([test::Db]PERSON.CODE), code: [test::Db]PERSON.CODE } test::Person[b]: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME, initial: [test::Db]OTHER.DEPT, code: [test::Db]OTHER.CODE }"),
      q("Person","name"), q("Person","initial"), q("Person","code")),
    new Case("union, a navigation", p("*test::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) } test::Person[a]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, firm[f]: [test::Db]@OddFirm } test::Person[b]: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME, firm[f]: [test::Db]@OtherFirm }" + FIRM),
      q("Person","name"), q("Person","firm.legal")),
    new Case("union, embedded", p("*test::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) } test::Person[a]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, address ( street: [test::Db]PERSON.STREET, zone: chr([test::Db]PERSON.CODE) ) } test::Person[b]: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME, address ( street: [test::Db]OTHER.STREET, zone: [test::Db]OTHER.DEPT ) }"),
      q("Person","name"), q("Person","address.street"), q("Person","address.zone")),
    new Case("union, a type mistake in a member", p("*test::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) } test::Person[a]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, initial: substring([test::Db]PERSON.NAME, 'x') } test::Person[b]: Relational { ~mainTable [test::Db]OTHER name: [test::Db]OTHER.NAME, initial: [test::Db]OTHER.DEPT }"),
      q("Person","name"), q("Person","initial")),
    new Case("inheritance", p("*test::Person: Operation { meta::pure::router::operations::inheritance_OperationSetImplementation_1__SetImplementation_MANY_() } test::Staff[s]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, badge: chr([test::Db]PERSON.CODE), initial: chr([test::Db]PERSON.CODE) }"),
      q("Person","name"), q("Person","initial"), q("Staff","badge"), q("Staff","name")),
    new Case("model to model over it", p("test::Person: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, initial: chr([test::Db]PERSON.CODE) } test::Target: Pure { ~src test::Person label: $src.name, letter: $src.initial }"),
      q("Target","label"), q("Target","letter")),
    new Case("model to model: a local of a property's name", p("test::Person: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, initial: [test::Db]PERSON.DEPT } test::Target: Pure { ~src test::Person +letter: String[1]: $src.name, label: $src.name }"),
      q("Target","label"), q("Target","letter")),
    new Case("model to model: the same, and the property's own line", p("test::Person: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, initial: [test::Db]PERSON.DEPT } test::Target: Pure { ~src test::Person +letter: String[1]: $src.name, letter: $src.initial, label: $src.name }"),
      q("Target","label"), q("Target","letter")),
    new Case("model to model: an explosion", p("test::Person: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, initial: [test::Db]PERSON.DEPT } test::Target: Pure { ~src test::Person letter*: $src.initial, label: $src.name }"),
      q("Target","label"), q("Target","letter")),
    new Case("model to model: an explosion beside a mistake", p("test::Person: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, initial: [test::Db]PERSON.DEPT } test::Target: Pure { ~src test::Person letter*: $src.initial, label: $src.code }"),
      q("Target","label"), q("Target","letter")),
    new Case("relational: a gap beside a mistake", p("test::Person: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.CODE, initial: chr([test::Db]PERSON.CODE), code: [test::Db]PERSON.CODE }"),
      q("Person","name"), q("Person","initial"), q("Person","code")),
    new Case("local", p("test::Person[p]: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, +key: String[0..1]: chr([test::Db]PERSON.CODE) } test::Firm[f]: Relational { ~mainTable [test::Db]FIRM legal: [test::Db]FIRM.LEGAL, +fkey: String[0..1]: [test::Db]FIRM.LEGAL } test::Employment: XStore { firm[p, f]: $this.key == $that.fkey, employees[f, p]: $this.fkey == $that.key }"),
      q("Person","name"), q("Person","firm.legal"), q("Firm","legal"), q("Firm","employees.name")),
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
