import com.legend.Compiler;
import com.legend.compiler.spec.edition.Edition;
import java.util.*;
/** A line lite cannot write beside a line that is a mistake, in both orders: what the compile says of the mistake. */
public class Order {
  static final String HEAD = """
      Enum t::Kind { A, B }
      Class t::Person { name: String[1]; other: String[0..1]; bad: String[0..1]; kind: t::Kind[0..1]; firm: t::Firm[0..1]; address: t::Address[0..1]; manager: t::Person[0..1]; }
      Class t::Address { street: String[0..1]; firm: t::Firm[0..1]; }
      Class t::Firm { legal: String[1]; }
      ###Relational
      Database t::DB ( Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(20), CODE INTEGER, FIRM_ID INTEGER, MGR INTEGER)
        Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(20))
        View PersonView (id: PERSON.ID PRIMARY KEY, name: PERSON.NAME)
        Join PersonFirm (PERSON.FIRM_ID = FIRM.ID) Join OddFirm (chr(PERSON.CODE) = FIRM.LEGAL) Join ToView (PERSON.MGR = PersonView.id) Join FirmFirm (FIRM.ID = {target}.ID) )
      ###Mapping
      Mapping t::M (
        *t::Person: Relational { ~mainTable [t::DB]PERSON name: [t::DB]PERSON.NAME, %s }
        *t::Firm[f]: Relational { ~mainTable [t::DB]FIRM legal: [t::DB]FIRM.LEGAL }
        t::Firm[g]: Relational { ~mainTable [t::DB]FIRM legal: [t::DB]FIRM.LEGAL }
      )
      ###Connection
      RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { path: '/tmp/x'; }; auth: Test; }
      ###Runtime
      Runtime t::R { mappings: [t::M]; connections: [ t::DB: [ c1: t::C ] ]; }
      """;
  public static void main(String[] a) {
    LinkedHashMap<String, String> gaps = new LinkedHashMap<>(), bad = new LinkedHashMap<>();
    gaps.put("none", "other: [t::DB]PERSON.NAME");
    gaps.put("chr", "other: chr([t::DB]PERSON.CODE)");
    gaps.put("a join by chr", "firm: [t::DB]@OddFirm");
    gaps.put("a table no join reaches", "other: concat([t::DB]PERSON.NAME, [t::DB]FIRM.LEGAL)");
    gaps.put("a view of its own table", "manager: [t::DB]@ToView");
    gaps.put("two owners routed", "firm[f]: [t::DB]@PersonFirm, address ( firm[g]: [t::DB]@PersonFirm )");
    gaps.put("two owners unrouted", "firm: [t::DB]@PersonFirm, address ( firm: [t::DB]@PersonFirm )");
    bad.put("a column nothing has", "bad: [t::DB]PERSON.NOPE");
    bad.put("a join nothing has", "bad: [t::DB]@Nope | FIRM.LEGAL");
    bad.put("a join from elsewhere", "bad: [t::DB]@FirmFirm | FIRM.LEGAL");
    bad.put("an enumeration mapping nothing has", "kind: EnumerationMapping em: [t::DB]PERSON.NAME");
    bad.put("a target outside a join", "bad: {target}.NAME");
    bad.put("a type", "bad: [t::DB]PERSON.CODE");
    bad.put("a function nothing has", "bad: noSuch([t::DB]PERSON.CODE)");
    bad.put("an inline of a set nothing has", "bad: 'x', address () Inline[zz]");
    for (var b : bad.entrySet()) {
      System.out.println("== " + b.getKey());
      for (var g : gaps.entrySet()) for (int order = 0; order < 2; order++) {
        if (g.getKey().equals("none") && order == 1) continue;
        if (b.getValue().contains("address") && g.getValue().contains("address")) continue;
        String lines = order == 0 ? g.getValue() + ", " + b.getValue() : b.getValue() + ", " + g.getValue();
        String model = HEAD.formatted(lines), failures, asked;
        try { failures = "" + Compiler.compileFailures(model, Edition.LITE); } catch (RuntimeException e) { failures = "THROWS " + e; }
        try { var ctx = Compiler.buildModule(Compiler.parseModel(model)).context(); Compiler.query(ctx, "|t::Person.all()->project(~[v: p|$p.name])").plan("t::R"); asked = "name answers"; }
        catch (RuntimeException e) { asked = "" + e; }
        System.out.println("  " + (order == 0 ? "gap first " : "gap after ") + g.getKey() + "\n      check: " + failures.replaceAll("\\s+", " ") + "\n      name:  " + asked.replaceAll("\\s+", " "));
      }
    }
  }
}
