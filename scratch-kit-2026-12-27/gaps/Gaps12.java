import com.legend.Compiler;
import java.util.*;
/** An Inline that returns to its set, over a relation function. */
public class Gaps12 {
  public static void main(String[] a) {
    String m = """
      Class m::P { n: String[1]; p: m::P[0..1]; }
      function m::f(): meta::pure::metamodel::relation::Relation<Any>[1] { #>{m::D0.T}# }
      ###Relational
      Database m::D0 ( Table T (N VARCHAR(50)) )
      ###Mapping
      Mapping m::M ( *m::P[p]: Relation { ~func m::f():Relation<Any>[1]  n: N, p () Inline[p] } )
      ###Connection
      RelationalDatabaseConnection m::C { store: m::D0; type: DuckDB; specification: DuckDB { }; auth: Test; }
      ###Runtime
      Runtime m::R { mappings: [ m::M ]; connections: [ m::D0: [ c: m::C ] ]; }
      """;
    var ctx = Compiler.compileModel(m);
    for (String read : List.of("n", "p.n", "p.p.n")) {
      String said;
      try { said = "answered " + String.valueOf(Compiler.query(ctx, "|m::P.all()->project(~[v: p|$p." + read + "])").plan("m::R")).replaceAll("\\s+", " ").replaceAll(".*?statement=(.*?), slots.*", "$1"); }
      catch (RuntimeException e) { said = "refused " + e.getClass().getSimpleName() + " " + e.getMessage(); }
      System.out.println(read + "  " + (said.length() > 330 ? said.substring(0, 330) : said));
    }
  }
}
