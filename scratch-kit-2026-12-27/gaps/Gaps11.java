import com.legend.Compiler;
import java.util.*;
/** An Otherwise block whose class no set maps. */
public class Gaps11 {
  public static void main(String[] a) {
    String m = """
      Class t::F { legal: String[1]; other: String[0..1]; }
      Class t::P { name: String[1]; firm: t::F[1]; }
      ###Relational
      Database t::D ( Table P (NAME VARCHAR(50), FIRM_ID INTEGER, FIRM_NAME VARCHAR(50)) Table F (ID INTEGER, LEGAL_NAME VARCHAR(50)) Join PF(P.FIRM_ID = F.ID) )
      ###Mapping
      Mapping t::M ( *t::P: Relational { ~mainTable [t::D] P name: P.NAME, firm ( legal: P.FIRM_NAME ) Otherwise ([firm_set1]: [t::D] @PF) } )
      ###Connection
      RelationalDatabaseConnection t::C { store: t::D; type: DuckDB; specification: DuckDB { }; auth: Test; }
      ###Runtime
      Runtime t::R { mappings: [ t::M ]; connections: [ t::D: [ c: t::C ] ]; }
      """;
    try { System.out.println("check " + Compiler.compileFailures(m, com.legend.compiler.spec.edition.Edition.LITE)); } catch (RuntimeException e) { System.out.println("check raised " + e); }
    var ctx = Compiler.compileModel(m);
    for (String read : List.of("name", "firm.legal", "firm.other")) {
      String said;
      try { said = "answered " + String.valueOf(Compiler.query(ctx, "|t::P.all()->project(~[v: p|$p." + read + "])").plan("t::R")).replaceAll("\\s+", " ").replaceAll(".*?statement=(.*?), slots.*", "$1"); }
      catch (RuntimeException e) { said = "refused " + e.getClass().getSimpleName() + " " + e.getMessage(); }
      System.out.println(read + "  " + (said.length() > 330 ? said.substring(0, 330) : said));
    }
  }
}
