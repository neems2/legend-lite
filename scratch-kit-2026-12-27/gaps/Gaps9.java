import com.legend.Compiler;
import java.util.*;
/** Is a column of another type a mistake for lite's own check, alone and beside a line lite cannot write? */
public class Gaps9 {
  public static void main(String[] a) {
    String m = """
      Class t::P { name: String[1]; initial: String[0..1]; code: Integer[0..1]; born: StrictDate[0..1]; }
      ###Relational
      Database t::D ( Table P (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), CODE INTEGER) )
      ###Mapping
      Mapping t::M ( t::P: Relational { ~mainTable [t::D]P %s } )
      """;
    for (String lines : List.of("name: [t::D]P.CODE", "name: [t::D]P.CODE, initial: chr([t::D]P.CODE)", "code: [t::D]P.NAME", "born: [t::D]P.NAME", "born: [t::D]P.NAME, initial: chr([t::D]P.CODE)", "name: length([t::D]P.NAME)", "name: length([t::D]P.NAME), initial: chr([t::D]P.CODE)")) {
      for (var ed : com.legend.compiler.spec.edition.Edition.values()) {
        String said;
        try { said = String.valueOf(Compiler.compileFailures(m.formatted(lines), ed)); } catch (RuntimeException e) { said = "raised " + e; }
        System.out.println(lines + "  " + ed + "  " + (said.length() > 170 ? said.substring(0, 170) : said));
      }
    }
  }
}
