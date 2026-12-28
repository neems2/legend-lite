import com.legend.Compiler;
import com.legend.compiler.element.PureModelContext;
import java.nio.file.*;
import java.util.*;
public class Plans {
    public static void main(String[] a) throws Exception {
        String[] qs = {"|m::P.all()->project(~[n: p|$p.n, l: p|$p.firm.n])", "|m::F.all()->project(~[n: f|$f.n, l: f|$f.staff.n])", "|m::P.all()->filter(p|$p.firm.n == 'x')->project(~[n: p|$p.n])"};
        for (String f : a) {
            String text = Files.readString(Path.of(f));
            for (String e : List.of("LITE", "ENGINE")) {
                Object ed = Class.forName("com.legend.compiler.spec.edition.Edition").getField(e).get(null);
                try { List<?> r = (List<?>) Compiler.class.getMethod("compileFailures", String.class, ed.getClass()).invoke(null, text, ed); System.out.println(name(f) + " " + e + " " + r.stream().map(x -> msg((Throwable) x)).toList()); }
                catch (Exception x) { System.out.println(name(f) + " " + e + " raised " + msg(x.getCause() == null ? x : x.getCause())); }
            }
            PureModelContext ctx;
            try { ctx = (PureModelContext) Compiler.compileModel(text); } catch (RuntimeException e) { System.out.println(name(f) + " model " + msg(e)); continue; }
            for (String q : qs) {
                String out;
                try { out = String.valueOf(Compiler.query(ctx, q).plan("m::RT")).replaceAll("\\s+", " "); int i = out.indexOf("statement="); int e = out.indexOf(", slots=", Math.max(i, 0)); out = i < 0 ? out : out.substring(i, e < 0 ? out.length() : e); }
                catch (RuntimeException e) { out = msg(e); }
                System.out.println(name(f) + " " + q + " => " + out);
            }
        }
    }
    static String name(String f) { return Path.of(f).getFileName().toString(); }
    static String msg(Throwable e) { return e.getClass().getSimpleName() + ": " + String.valueOf(e.getMessage()).replace('\n', ' '); }
}
