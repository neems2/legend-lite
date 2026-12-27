import com.legend.Compiler;
import java.util.*;
/** Every way of reading a link lite cannot write is refused, whatever else in its set has the link's name. */
public class Forms {
  static final String HEAD = """
      Class test::Person { name: String[1]; code: Integer[0..1]; address: test::Address[0..1]; firm: test::Firm[0..1]; firms: test::Firm[*]; legalOf() { $this.firm.legal->toOne() }: String[1]; }
      Class test::Address { street: String[0..1]; firm: test::Firm[0..1]; firms: test::Firm[*]; }
      Class test::Firm { legal: String[1]; mark: String[0..1]; boss: test::Person[0..1]; }
      Class test::Big extends test::Firm { size: Integer[0..1]; }
      Class test::Shown { label: String[0..1]; letter: String[0..1]; firm: test::ShownFirm[0..1]; }
      Class test::ShownFirm { legal: String[0..1]; }
      ###Relational
      Database test::Db (
        Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), CODE INTEGER, WORKS INTEGER, STREET VARCHAR(100), DEPT VARCHAR(10))
        Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(100), CODE INTEGER, BOSS INTEGER)
        Join PersonFirm(PERSON.WORKS = FIRM.ID)
        Join PersonDept(PERSON.DEPT = FIRM.LEGAL)
        Join OddFirm(chr(PERSON.CODE) = FIRM.LEGAL)
        Join Boss(FIRM.BOSS = PERSON.ID)
      )
      ###Mapping
      """;
  static final String TAIL = """

      ###Connection
      RelationalDatabaseConnection test::C { store: test::Db; type: DuckDB; specification: DuckDB { path: '/tmp/x'; }; auth: Test; }
      ###Runtime
      Runtime test::R { mappings: [test::M]; connections: [ test::Db: [ c1: test::C ] ]; }
      """;
  static final String FIRM = " *test::Firm: Relational { ~mainTable [test::Db]FIRM legal: [test::Db]FIRM.LEGAL, mark: [test::Db]FIRM.LEGAL, boss: [test::Db]@Boss } *test::Shown: Pure { ~src test::Person label: $src.name, letter: $src.%L.legal, firm: $src.%L } *test::ShownFirm: Pure { ~src test::Firm legal: $src.legal }";
  static final String[] FORMS = {
    "|test::Person.all()->filter(p|$p.%L->isEmpty())->project(~[v: p|$p.name])",
    "|test::Person.all()->filter(p|$p.%L->isNotEmpty())->project(~[v: p|$p.name])",
    "|test::Person.all()->filter(p|!$p.%L->isEmpty())->project(~[v: p|$p.name])",
    "|test::Person.all()->filter(p|$p.%L->exists(f|$f.legal == 'x'))->project(~[v: p|$p.name])",
    "|test::Person.all()->filter(p|$p.%L->forAll(f|$f.legal == 'x'))->project(~[v: p|$p.name])",
    "|test::Person.all()->filter(p|$p.%L->filter(f|$f.legal == 'x')->isEmpty())->project(~[v: p|$p.name])",
    "|test::Person.all()->filter(p|$p.%L->size() == 1)->project(~[v: p|$p.name])",
    "|test::Person.all()->filter(p|$p.%L.legal == 'x')->project(~[v: p|$p.name])",
    "|test::Person.all()->filter(p|$p.%L.legal->isEmpty())->project(~[v: p|$p.name])",
    "|test::Person.all()->filter(p|$p.%L.legal->in(['x','y']))->project(~[v: p|$p.name])",
    "|test::Person.all()->filter(p|$p.%L.boss.name == 'x')->project(~[v: p|$p.name])",
    "|test::Person.all()->filter(p|$p.%L.boss->isEmpty())->project(~[v: p|$p.name])",
    "|test::Person.all()->filter(p|$p.%L.boss->exists(b|$b.name == 'x'))->project(~[v: p|$p.name])",
    "|test::Person.all()->project(~[v: p|$p.%L.legal])",
    "|test::Person.all()->project(~[v: p|$p.%L->map(f|$f.legal)])",
    "|test::Person.all()->project(~[v: p|$p.%L->size()])",
    "|test::Person.all()->project(~[v: p|$p.%L->count()])",
    "|test::Person.all()->project(~[v: p|$p.%L->isEmpty()])",
    "|test::Person.all()->project(~[v: p|$p.%L->exists(f|$f.legal == 'x')])",
    "|test::Person.all()->project(~[v: p|$p.%L->filter(f|$f.legal == 'x').legal])",
    "|test::Person.all()->project(~[v: p|$p.%L->filter(f|$f.legal == 'x').mark->joinStrings(',')])",
    "|test::Person.all()->project(~[v: p|$p.%L.legal->joinStrings(',')])",
    "|test::Person.all()->project(~[v: p|$p.%L->first().legal])",
    "|test::Person.all()->project(~[v: p|$p.%L->toOne().legal])",
    "|test::Person.all()->project(~[v: p|$p.%L->sortBy(f|$f.legal)->first().legal])",
    "|test::Person.all()->project(~[v: p|if($p.%L->isEmpty(), |'none', |'some')])",
    "|test::Person.all()->project(~[v: p|$p.%L.boss.name])",
    "|test::Person.all()->project(~[v: p|$p.%L.boss.address.street])",
    "|test::Person.all()->project(~[v: p|$p.%L.boss.firm.legal])",
    "|test::Person.all()->project(~[v: p|$p.%L->concatenate($p.%L).legal])",
    "|test::Person.all()->project(~[v: p|$p.%L == $p.%L])",
    "|test::Person.all()->project([p|$p.name, p|$p.%L.legal], ['n','v'])",
    "|test::Person.all()->sortBy(p|$p.%L.legal)->project(~[v: p|$p.name])",
    "|test::Person.all()->sortBy(p|$p.%L->size())->project(~[v: p|$p.name])",
    "|test::Person.all()->groupBy([p|$p.%L.legal], [agg(p|$p.code, y|$y->sum())], ['n','c'])",
    "|test::Person.all()->groupBy([p|$p.name], [agg(p|$p.%L.legal, y|$y->count())], ['n','c'])",
    "|test::Person.all().%L->project(~[v: f|$f.legal])",
    "|test::Person.all()->map(p|$p.%L)->project(~[v: f|$f.legal])",
    "|test::Person.all().%L.legal->distinct()",
    "|test::Person.all()->map(p|$p.%L.legal)",
    "|test::Person.all()->filter(p|$p.name == 'x').%L->filter(f|$f.legal == 'x')->project(~[v: f|$f.legal])",
    "|test::Person.all()->graphFetch(#{test::Person{name,%G}}#)->serialize(#{test::Person{name,%G}}#)",
    "|test::Person.all()->project(~[v: p|$p.legalOf()])",
    "|test::Shown.all()->project(~[v: s|$s.letter])",
    "|test::Shown.all()->project(~[v: s|$s.firm.legal])",
    "|test::Shown.all()->filter(s|$s.firm->isEmpty())->project(~[v: s|$s.label])",
    "|test::Shown.all()->filter(s|$s.firm->exists(f|$f.legal == 'x'))->project(~[v: s|$s.label])",
    "|test::Shown.all()->graphFetch(#{test::Shown{label,firm{legal}}}#)->serialize(#{test::Shown{label,firm{legal}}}#)",
    "|test::Firm.all()->project(~[v: f|$f.boss.%L.legal])",
    "|test::Firm.all()->filter(f|$f.boss.%L->isEmpty())->project(~[v: f|$f.legal])",
    "|test::Firm.all()->filter(f|$f.boss->exists(b|$b.%L->isEmpty()))->project(~[v: f|$f.legal])",
    "|test::Firm.all()->filter(f|$f.boss->exists(b|$b.%L.legal == 'x'))->project(~[v: f|$f.legal])",
  };
  static String lines(String top, String inner, String prop) {
    return "Mapping test::M ( *test::Person: Relational { ~mainTable [test::Db]PERSON name: [test::Db]PERSON.NAME, code: [test::Db]PERSON.CODE"
      + (top.isEmpty() ? "" : ", " + prop + ": [test::Db]@" + top) + ", address ( street: [test::Db]PERSON.STREET" + (inner.isEmpty() ? "" : ", " + prop + ": [test::Db]@" + inner) + " ) }" + FIRM + " )";
  }
  public static void main(String[] a) {
    String[][] models = {{"PersonFirm","PersonDept"},{"OddFirm","PersonDept"},{"PersonFirm","OddFirm"},{"OddFirm","OddFirm"},{"OddFirm",""},{"","OddFirm"},{"PersonFirm",""},{"","PersonDept"}};
    int width = a.length > 0 ? Integer.parseInt(a[0]) : 200;
    for (String prop : List.of("firm", "firms")) for (String path : List.of(prop, "address." + prop)) {
      Map<String, String> can = new HashMap<>();
      for (int m = models.length - 1; m >= 0; m--) {
        String line = path.startsWith("address") ? models[m][1] : models[m][0];
        String model = HEAD + lines(models[m][0], models[m][1], prop).replace("%L", path) + TAIL;
        com.legend.compiler.element.ModelContext ctx;
        try { ctx = Compiler.compileModel(model.replace("$this.firm.legal", "$this." + path + ".legal").replace("firm: $src.firms", "firm: $src.firms->first()").replace("firm: $src.address.firms", "firm: $src.address.firms->first()")); } catch (RuntimeException e) { System.out.println("MODEL REFUSED " + e.getMessage()); continue; }
        int refusedWell = 0, refusedOther = 0, answered = 0, none = 0;
        for (String form : FORMS) {
          String q = form.replace("%G", path.startsWith("address") ? "address{" + prop + "{legal}}" : prop + "{legal}").replace("%L", path);
          if (prop.equals("firms")) q = q.replace("->toOne()", "->at(0)");
          String said; boolean ok;
          try { said = String.valueOf(Compiler.query(ctx, q).plan("test::R")).replaceAll("\\s+", " ").replaceAll(".*?statement=(.*?), slots.*", "$1"); ok = true; }
          catch (RuntimeException e) { said = e.getClass().getSimpleName() + " " + e.getMessage(); ok = false; }
          boolean alone = path.startsWith("address") ? models[m][0].isEmpty() : models[m][1].isEmpty();
          if (alone && !line.isEmpty() && !line.equals("OddFirm")) can.put(q, ok ? said : "");
          boolean refusedLine = line.equals("OddFirm") || path.startsWith("address") && !models[m][0].isEmpty() && !line.isEmpty();
          String show = said.length() > width ? said.substring(0, width) : said;
          String at = "[" + models[m][0] + "|" + models[m][1] + "] ";
          if (line.isEmpty()) { if (ok) System.out.println("ANSWERED WITH NO LINE " + at + q + "\n    " + show); none++; continue; }
          if (refusedLine) {
            if (ok) { System.out.println("ANSWERED, REFUSED LINE " + at + q + "\n    " + show); answered++; }
            else if (said.contains("is not supported: ")) refusedWell++;
            else { refusedOther++; if (!can.getOrDefault(q, "").isEmpty()) System.out.println("no reason " + at + q + "\n    " + show); }
          } else if (!ok && !can.getOrDefault(q, "").isEmpty()) System.out.println("REFUSED, ANSWERS ALONE " + at + q + "\n    " + show);
        }
        System.out.println("-- " + path + " [" + models[m][0] + "|" + models[m][1] + "] refused with the reason " + refusedWell + ", refused otherwise " + refusedOther + ", answered " + answered + ", no line " + none);
      }
    }
  }
}
