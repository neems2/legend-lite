import com.legend.Compiler;
import com.legend.compiler.element.PureModelContext;
import java.nio.file.*;
import java.util.regex.*;
/** Where each query a model asks of itself is refused. */
public class Stack {
    public static void main(String[] a) throws Exception {
        String text = Files.readString(Path.of(a[0]));
        PureModelContext ctx = (PureModelContext) Compiler.compileModel(text);
        Matcher rt = Pattern.compile("(?m)^\\s*Runtime ([\\w:]+)").matcher(text); rt.find();
        for (Matcher q = Pattern.compile("(?m)^//\\? (.*)$").matcher(text); q.find();) {
            try { Compiler.query(ctx, q.group(1)).plan(rt.group(1)); System.out.println("answered " + q.group(1)); }
            catch (Throwable e) { System.out.println("refused " + q.group(1) + "\n  " + e); for (int i = 0; i < Math.min(Integer.getInteger("n", 20), e.getStackTrace().length); i++) System.out.println("    at " + e.getStackTrace()[i]); }
        }
    }
}
