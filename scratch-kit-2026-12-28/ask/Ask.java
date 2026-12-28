import com.legend.Compiler;
import com.legend.compiler.element.PureModelContext;
import java.nio.file.*;
import java.util.*;
/** Ask <frames> <runtime> <model.pure> <query...>: each query's SQL, or its refusal with the first frames of where it was raised. */
public class Ask {
    public static void main(String[] a) throws Exception {
        int frames = Integer.parseInt(a[0]);
        PureModelContext ctx = (PureModelContext) Compiler.compileModel(Files.readString(Path.of(a[2])));
        for (int i = 3; i < a.length; i++) {
            try { var p = Compiler.query(ctx, a[i]).plan(a[1]); System.out.println(a[i] + "\n    " + String.valueOf(p).replaceAll("\\s+", " ").replaceAll(".*?(statement=|Sql\\[)", "").substring(0, 0) + sql(p)); }
            catch (RuntimeException e) { System.out.println(a[i] + "\n    " + e.getClass().getSimpleName() + ": " + String.valueOf(e.getMessage()).replace('\n', ' '));
                int n = 0; for (var f : e.getStackTrace()) { if (n++ < frames) System.out.println("        " + f.getFileName() + ":" + f.getLineNumber() + " " + f.getMethodName()); } }
        }
    }
    static String sql(Object p) { String t = String.valueOf(p).replaceAll("\\s+", " "); int i = t.indexOf("statement="); int e = t.indexOf(", slots=", Math.max(i, 0)); return i < 0 ? t.substring(0, Math.min(400, t.length())) : t.substring(i, Math.min(i + 700, e < 0 ? t.length() : e)); }
}
