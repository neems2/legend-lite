import com.legend.Compiler;
import com.legend.compiler.element.PureModelContext;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
/** What each association of each model answers, both ways: the refusals of a compile, then the SQL (or refusal) of four queries an end. */
public class Assoc {
    static final Pattern CLASS = Pattern.compile("(?m)^\\s*Class ([\\w:]+)(?: extends ([\\w:]+))?\\s*\\{([^}]*)\\}");
    static final Pattern ASSOC = Pattern.compile("(?m)^\\s*Association ([\\w:]+)\\s*\\{\\s*(\\w+):\\s*([\\w:]+)\\[[^\\]]*\\];\\s*(\\w+):\\s*([\\w:]+)\\[[^\\]]*\\];?\\s*\\}");
    static final Pattern PROP = Pattern.compile("(?:^|[;\\s])(\\w+)\\s*:\\s*(String|Integer|Float)\\[");
    public static void main(String[] a) throws Exception {
        for (String f : a) {
            String text = Files.readString(Path.of(f)); String name = Path.of(f).getFileName().toString();
            for (String e : List.of("LITE", "ENGINE")) {
                Object ed = Class.forName("com.legend.compiler.spec.edition.Edition").getField(e).get(null);
                try { List<?> r = (List<?>) Compiler.class.getMethod("compileFailures", String.class, ed.getClass()).invoke(null, text, ed); System.out.println(name + " " + e + " " + r.stream().map(x -> msg((Throwable) x)).toList()); }
                catch (Exception x) { System.out.println(name + " " + e + " raised " + msg(x.getCause() == null ? x : x.getCause())); }
            }
            PureModelContext ctx;
            try { ctx = (PureModelContext) Compiler.compileModel(text); } catch (RuntimeException e) { System.out.println(name + " model " + msg(e)); continue; }
            Map<String, String> prim = new LinkedHashMap<>(), up = new HashMap<>();
            Matcher c = CLASS.matcher(text);
            while (c.find()) { Matcher p = PROP.matcher(c.group(3)); if (c.group(2) != null) up.put(c.group(1), c.group(2)); String best = null; while (p.find()) if (best == null || p.group(2).equals("String") && best.startsWith("~")) best = (p.group(2).equals("String") ? "" : "~") + p.group(1); if (best != null) prim.put(c.group(1), best.replace("~", "")); }
            Matcher rt = Pattern.compile("(?m)^\\s*Runtime ([\\w:]+)").matcher(text); if (!rt.find()) { System.out.println(name + " no runtime"); continue; }
            Matcher s = ASSOC.matcher(text);
            while (s.find()) {
                ask(name, ctx, rt.group(1), prim, up, s.group(5), s.group(2), s.group(3));
                ask(name, ctx, rt.group(1), prim, up, s.group(3), s.group(4), s.group(5));
            }
        }
    }
    static String prim(Map<String, String> prim, Map<String, String> up, String c) { while (c != null && !prim.containsKey(c)) c = up.get(c); return c == null ? "id" : prim.get(c); }
    static void ask(String name, PureModelContext ctx, String rt, Map<String, String> prim, Map<String, String> up, String owner, String p, String target) {
        String n = prim(prim, up, owner), l = prim(prim, up, target);
        for (String q : List.of("|" + owner + ".all()->project(~[n: x|$x." + n + ", l: x|$x." + p + "." + l + "])",
                "|" + owner + ".all()->filter(x|$x." + p + "->exists(y|$y." + l + "->isNotEmpty()))->project(~[n: x|$x." + n + "])",
                "|" + owner + ".all()->project(~[n: x|$x." + n + ", c: x|$x." + p + "->count()])",
                "|" + owner + ".all()->graphFetch(#{" + owner + "{" + n + "," + p + "{" + l + "}}}#)->serialize(#{" + owner + "{" + n + "," + p + "{" + l + "}}}#)")) {
            String out;
            try { out = String.valueOf(Compiler.query(ctx, q).plan(rt)).replaceAll("\\s+", " "); int i = out.indexOf("statement="); int e = out.indexOf(", slots=", Math.max(i, 0)); out = i < 0 ? out : out.substring(i, e < 0 ? out.length() : e); }
            catch (RuntimeException e) { out = msg(e); } catch (StackOverflowError e) { out = "StackOverflowError"; }
            System.out.println(name + " " + q + " => " + out);
        }
    }
    static String msg(Throwable e) { return e.getClass().getSimpleName() + ": " + String.valueOf(e.getMessage()).replace('\n', ' '); }
}
