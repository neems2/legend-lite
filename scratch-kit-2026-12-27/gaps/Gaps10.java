import com.legend.Compiler;
import java.util.*;
/** A runtime of two mappings that both map a class, where lite cannot write one of the sets. */
public class Gaps10 {
  public static void main(String[] a) {
    String m = """
      Class t::P { name: String[1]; }
      ###Relational
      Database t::D ( Table P (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), CODE INTEGER) Table Q (ID INTEGER PRIMARY KEY, NAME VARCHAR(100)) Filter Odd(chr(P.CODE) = 'a') )
      ###Mapping
      Mapping t::One ( t::P: Relational { %s ~mainTable [t::D]P name: [t::D]P.NAME } )
      Mapping t::Two ( t::P: Relational { ~mainTable [t::D]Q name: [t::D]Q.NAME } )
      Mapping t::Over ( include t::One )
      ###Connection
      RelationalDatabaseConnection t::C { store: t::D; type: DuckDB; specification: DuckDB { }; auth: Test; }
      ###Runtime
      Runtime t::R { mappings: [ t::One, t::Two ]; connections: [ t::D: [ c: t::C ] ]; }
      Runtime t::S { mappings: [ t::One ]; connections: [ t::D: [ c: t::C ] ]; }
      Runtime t::U { mappings: [ t::Over, t::Two ]; connections: [ t::D: [ c: t::C ] ]; }
      """;
    for (String filter : List.of("", "~filter [t::D]Odd")) {
      var ctx = Compiler.compileModel(m.formatted(filter));
      for (String rt : List.of("t::R", "t::S", "t::U")) {
        String said;
        try { said = "answered " + String.valueOf(Compiler.query(ctx, "|t::P.all()->project(~[v: p|$p.name])").plan(rt)).replaceAll("\\s+", " ").replaceAll(".*?statement=(.*?), slots.*", "$1"); }
        catch (RuntimeException e) { said = "refused " + e.getClass().getSimpleName() + " " + e.getMessage(); }
        System.out.println((filter.isEmpty() ? "both written  " : "one withheld  ") + rt + "  " + (said.length() > 260 ? said.substring(0, 260) : said));
      }
    }
  }
}
