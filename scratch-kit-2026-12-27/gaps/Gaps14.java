import com.legend.Compiler;
import java.util.*;
/** One unsupported line in each kind of set: what the compile says and what each query answers. */
public class Gaps14 {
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
        Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), CODE INTEGER, WORKS INTEGER, STREET VARCHAR(100), DEPT VARCHAR(10))
        Table OTHER (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), CODE INTEGER, WORKS INTEGER, STREET VARCHAR(100), DEPT VARCHAR(10))
        Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(100), CODE INTEGER)
        Join PersonFirm(PERSON.WORKS = FIRM.ID)
        Join PersonDept(PERSON.DEPT = FIRM.LEGAL)
        Join FirmFirm(FIRM.ID = {target}.ID)
        Join OtherFirm(OTHER.WORKS = FIRM.ID)
        Join OddFirm(chr(PERSON.CODE) = FIRM.LEGAL)
        Filter Odd(chr(PERSON.CODE) = 'a')
        View ODDVIEW (NAME: PERSON.NAME, LETTER: chr(PERSON.CODE))
      )
      ###Mapping
      """;
  record Case(String title, String mapping, String... queries) {}
  static String p(String body) { return "Mapping test::M ( " + body + " )"; }
  static String q(String cls, String path) { return "|test::" + cls + ".all()->project(~[v: p|$p." + path + "])->from(test::M, test::R)"; }
  static final String FIRM = " *test::Firm[f]: Relational { ~mainTable [test::Db]FIRM legal: [test::Db]FIRM.LEGAL }";
  static final Case[] CASES = {
    new Case("both links written", p("test::Person: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, firm: [test::Db]@PersonFirm, address ( street: [test::Db]PERSON.STREET, firm: [test::Db]@PersonDept ) }" + FIRM), q("Person","name"), q("Person","firm.legal"), q("Person","address.firm.legal"), "|test::Person.all()->filter(p|$p.firm->isEmpty())->project(~[v: p|$p.name])->from(test::M, test::R)", "|test::Person.all()->filter(p|$p.address.firm->isEmpty())->project(~[v: p|$p.name])->from(test::M, test::R)", "|test::Person.all()->filter(p|$p.firm.legal == 'x')->project(~[v: p|$p.name])->from(test::M, test::R)", "|test::Person.all()->filter(p|$p.firm->exists(f|$f.legal == 'x'))->project(~[v: p|$p.name])->from(test::M, test::R)", "|test::Person.all()->graphFetch(#{test::Person{name,firm{legal}}}#)->serialize(#{test::Person{name,firm{legal}}}#)->from(test::M, test::R)", "|test::Person.all()->graphFetch(#{test::Person{name,address{firm{legal}}}}#)->serialize(#{test::Person{name,address{firm{legal}}}}#)->from(test::M, test::R)", "|test::Person.all()->project(~[v: p|$p.firm->map(f|$f.legal)])->from(test::M, test::R)", "|test::Person.all()->project(~[v: p|$p.firm->size()])->from(test::M, test::R)", "|test::Person.all().firm->project(~[v: f|$f.legal])->from(test::M, test::R)"),
    new Case("the outer one cannot be written", p("test::Person: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, firm: [test::Db]@OddFirm, address ( street: [test::Db]PERSON.STREET, firm: [test::Db]@PersonDept ) }" + FIRM), q("Person","name"), q("Person","firm.legal"), q("Person","address.firm.legal"), "|test::Person.all()->filter(p|$p.firm->isEmpty())->project(~[v: p|$p.name])->from(test::M, test::R)", "|test::Person.all()->filter(p|$p.address.firm->isEmpty())->project(~[v: p|$p.name])->from(test::M, test::R)", "|test::Person.all()->filter(p|$p.firm.legal == 'x')->project(~[v: p|$p.name])->from(test::M, test::R)", "|test::Person.all()->filter(p|$p.firm->exists(f|$f.legal == 'x'))->project(~[v: p|$p.name])->from(test::M, test::R)", "|test::Person.all()->graphFetch(#{test::Person{name,firm{legal}}}#)->serialize(#{test::Person{name,firm{legal}}}#)->from(test::M, test::R)", "|test::Person.all()->graphFetch(#{test::Person{name,address{firm{legal}}}}#)->serialize(#{test::Person{name,address{firm{legal}}}}#)->from(test::M, test::R)", "|test::Person.all()->project(~[v: p|$p.firm->map(f|$f.legal)])->from(test::M, test::R)", "|test::Person.all()->project(~[v: p|$p.firm->size()])->from(test::M, test::R)", "|test::Person.all().firm->project(~[v: f|$f.legal])->from(test::M, test::R)"),
    new Case("the inner one cannot be written", p("test::Person: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, firm: [test::Db]@PersonFirm, address ( street: [test::Db]PERSON.STREET, firm: [test::Db]@OddFirm ) }" + FIRM), q("Person","name"), q("Person","firm.legal"), q("Person","address.firm.legal"), "|test::Person.all()->filter(p|$p.firm->isEmpty())->project(~[v: p|$p.name])->from(test::M, test::R)", "|test::Person.all()->filter(p|$p.address.firm->isEmpty())->project(~[v: p|$p.name])->from(test::M, test::R)", "|test::Person.all()->filter(p|$p.firm.legal == 'x')->project(~[v: p|$p.name])->from(test::M, test::R)", "|test::Person.all()->filter(p|$p.firm->exists(f|$f.legal == 'x'))->project(~[v: p|$p.name])->from(test::M, test::R)", "|test::Person.all()->graphFetch(#{test::Person{name,firm{legal}}}#)->serialize(#{test::Person{name,firm{legal}}}#)->from(test::M, test::R)", "|test::Person.all()->graphFetch(#{test::Person{name,address{firm{legal}}}}#)->serialize(#{test::Person{name,address{firm{legal}}}}#)->from(test::M, test::R)", "|test::Person.all()->project(~[v: p|$p.firm->map(f|$f.legal)])->from(test::M, test::R)", "|test::Person.all()->project(~[v: p|$p.firm->size()])->from(test::M, test::R)", "|test::Person.all().firm->project(~[v: f|$f.legal])->from(test::M, test::R)"),
    new Case("only the inner one is there", p("test::Person: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, address ( street: [test::Db]PERSON.STREET, firm: [test::Db]@PersonDept ) }" + FIRM), q("Person","name"), q("Person","firm.legal"), q("Person","address.firm.legal"), "|test::Person.all()->filter(p|$p.firm->isEmpty())->project(~[v: p|$p.name])->from(test::M, test::R)", "|test::Person.all()->filter(p|$p.address.firm->isEmpty())->project(~[v: p|$p.name])->from(test::M, test::R)", "|test::Person.all()->filter(p|$p.firm.legal == 'x')->project(~[v: p|$p.name])->from(test::M, test::R)", "|test::Person.all()->filter(p|$p.firm->exists(f|$f.legal == 'x'))->project(~[v: p|$p.name])->from(test::M, test::R)", "|test::Person.all()->graphFetch(#{test::Person{name,firm{legal}}}#)->serialize(#{test::Person{name,firm{legal}}}#)->from(test::M, test::R)", "|test::Person.all()->graphFetch(#{test::Person{name,address{firm{legal}}}}#)->serialize(#{test::Person{name,address{firm{legal}}}}#)->from(test::M, test::R)", "|test::Person.all()->project(~[v: p|$p.firm->map(f|$f.legal)])->from(test::M, test::R)", "|test::Person.all()->project(~[v: p|$p.firm->size()])->from(test::M, test::R)", "|test::Person.all().firm->project(~[v: f|$f.legal])->from(test::M, test::R)"),
    new Case("only the outer one is there", p("test::Person: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, firm: [test::Db]@PersonFirm, address ( street: [test::Db]PERSON.STREET ) }" + FIRM), q("Person","name"), q("Person","firm.legal"), q("Person","address.firm.legal"), "|test::Person.all()->filter(p|$p.firm->isEmpty())->project(~[v: p|$p.name])->from(test::M, test::R)", "|test::Person.all()->filter(p|$p.address.firm->isEmpty())->project(~[v: p|$p.name])->from(test::M, test::R)", "|test::Person.all()->filter(p|$p.firm.legal == 'x')->project(~[v: p|$p.name])->from(test::M, test::R)", "|test::Person.all()->filter(p|$p.firm->exists(f|$f.legal == 'x'))->project(~[v: p|$p.name])->from(test::M, test::R)", "|test::Person.all()->graphFetch(#{test::Person{name,firm{legal}}}#)->serialize(#{test::Person{name,firm{legal}}}#)->from(test::M, test::R)", "|test::Person.all()->graphFetch(#{test::Person{name,address{firm{legal}}}}#)->serialize(#{test::Person{name,address{firm{legal}}}}#)->from(test::M, test::R)", "|test::Person.all()->project(~[v: p|$p.firm->map(f|$f.legal)])->from(test::M, test::R)", "|test::Person.all()->project(~[v: p|$p.firm->size()])->from(test::M, test::R)", "|test::Person.all().firm->project(~[v: f|$f.legal])->from(test::M, test::R)"),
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
