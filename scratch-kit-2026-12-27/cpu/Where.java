import java.nio.file.*; import java.util.*; import jdk.jfr.consumer.*;
/** Where <compiles> <a.jfr>..: ms a compile spends in each part of a check, a sample counted under the innermost part it stands in. */
public class Where {
    static final Map<String, String> PARTS = new LinkedHashMap<>();
    static void p(String m, String n) { PARTS.put(m, n); }
    static String name(RecordedFrame fr) { String c = fr.getMethod().getType().getName(); return c.substring(c.lastIndexOf('.') + 1) + "." + fr.getMethod().getName(); }
    public static void main(String[] a) throws Exception {
        p("ModelNormalizer.normalize", "load of the mappings"); p("MappingNormalizer$LegacyExpansion.expand", "writing a mapping's functions");
        p("ExtendedSet.shared", "a set against its parent, compared"); p("ExtendedSet.sameRows", "a set against its parent, compared"); p("ExtendedSet.parentOf", "a set against its parent, compared");
        p("SetTyper.direct", "SET"); p("SetChecker.check", "SET"); p("SpecCompiler.checkBody", "other functions typed");
        p("SpecCompiler.checkEveryBody", "around the functions' typing"); p("NameResolver.resolve", "names resolved"); p("ModelBuilder.from", "index built"); p("PureModelContext.from", "model built and checked");
        p("Compiler.parseModel", "text read"); p("Compiler.compileFailures", "rest of the check");
        double per = Double.parseDouble(a[0]); Map<String, Double> out = new HashMap<>(); Map<String, Double> self = new HashMap<>(); double all = 0;
        for (int k = 1; k < a.length; k++) try (RecordingFile r = new RecordingFile(Path.of(a[k]))) { while (r.hasMoreEvents()) { RecordedEvent e = r.readEvent();
            if (!e.getEventType().getName().equals("jdk.CPUTimeSample")) continue; RecordedThread th = e.getThread("eventThread"); RecordedStackTrace s = e.getStackTrace(); double ms = 4.0 / per / (a.length - 1);
            if (s == null || th == null || !"check".equals(th.getJavaName())) { out.merge("(other threads: collector, compiler)", ms, Double::sum); continue; }
            all += ms; List<RecordedFrame> fs = s.getFrames(); String part = null; int at = -1;
            for (int i = 0; i < fs.size() && part == null; i++) { part = PARTS.get(name(fs.get(i))); at = i; }
            if ("SET".equals(part)) { boolean lines = false, node = true; String what = null;
                for (int i = fs.size() - 1; i >= 0; i--) { String n = name(fs.get(i)); if (n.equals("SetChecker.check")) { what = "a set's lines and construction typed"; break; } if (n.equals("SetTyper.direct")) { what = i + 1 < fs.size() ? "a set's rows typed, and other sets' functions" : null; break; } }
                part = what; }
            out.merge(part == null ? "(outside)" : part, ms, Double::sum);
        } }
        double total = all; out.entrySet().stream().sorted((x, y) -> Double.compare(y.getValue(), x.getValue())).forEach(x -> System.out.printf("%7.2f ms %5.1f%%  %s%n", x.getValue(), 100 * x.getValue() / total, x.getKey()));
        System.out.printf("%7.2f ms on the checking thread%n", total);
    }
}
