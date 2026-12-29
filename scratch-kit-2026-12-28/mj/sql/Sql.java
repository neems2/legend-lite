import com.legend.Compiler;
import com.legend.compiler.element.PureModelContext;
import java.nio.file.*;
import java.util.regex.*;
/** The SQL (or refusal) of each query a model asks of itself, on a line "//? <query>". */
public class Sql {
    public static void main(String[] a) throws Exception {
        for (String f : a) {
            String text = Files.readString(Path.of(f)); String name = Path.of(f).getFileName().toString();
            PureModelContext ctx;
            try { ctx = (PureModelContext) Compiler.compileModel(text); } catch (RuntimeException e) { System.out.println("SQL " + name + " model\t" + msg(e)); continue; }
            Matcher rt = Pattern.compile("(?m)^\\s*Runtime ([\\w:]+)").matcher(text); rt.find();
            for (Matcher q = Pattern.compile("(?m)^//\\? (.*)$").matcher(text); q.find();) {
                String out;
                try { out = String.valueOf(Compiler.query(ctx, q.group(1)).plan(rt.group(1))).replaceAll("\\s+", " "); int i = out.indexOf("statement="), e = out.indexOf(", slots=", Math.max(i, 0)); out = i < 0 ? out : out.substring(i + 10, e < 0 ? out.length() : e); }
                catch (RuntimeException e) { out = msg(e); }
                System.out.println("SQL " + name + " " + q.group(1) + "\t" + out);
            }
        }
    }
    static String msg(Throwable e) { return e.getClass().getSimpleName() + ": " + String.valueOf(e.getMessage()).replace('\n', ' '); }
}
