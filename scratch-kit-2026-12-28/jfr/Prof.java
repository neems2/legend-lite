import java.nio.file.*; import java.util.*; import jdk.jfr.*;
public final class Prof {
    public static void main(String[] a) throws Exception {
        String text = Files.readString(Path.of(a[1])); int warm = Integer.parseInt(a[2]), runs = Integer.parseInt(a[3]);
        Thread t = new Thread(null, () -> { try { Recording rec = new Recording(Configuration.create(Path.of(a[4])));
            for (int r = 0; r < warm + runs; r++) { if (r == warm) rec.start();
                String body = a[0].equals("json") ? OneCheck.ofRun(text, r) : "{\"model\":" + OneCheck.quote(text + "\n// run " + r + "\n") + "}";
                Object answer = a[0].equals("lite") ? planner.Boundary.modelCheck(body) : com.legend.edge.wasm.EdgeBoundary.pureV1("/api/pure/v1/compilation/compile", "", body); }
            rec.stop(); rec.dump(Path.of(a[5])); } catch (Exception e) { throw new RuntimeException(e); } }, "check", 512L << 20);
        t.start(); t.join();
        // own samples by frame, by the frame of the package below a marked method, and all below each method
        Map<String, Integer> self = new HashMap<>(), all = new HashMap<>(); int n = 0, in = 0; Map<String, Map<String, Integer>> callers = new HashMap<>();
        Set<String> marks = Set.of("SpecCompiler.written");
        for (var e : jdk.jfr.consumer.RecordingFile.readAllEvents(Path.of(a[5]))) { var st = e.getStackTrace(); if (st == null) continue; if (!"check".equals(e.getThread("sampledThread").getJavaName())) continue; n++;
            var fr = st.getFrames(); boolean inside = false; for (var f : fr) if (marks.contains(name(f))) { inside = true; break; } if (!inside) continue; in++;
            String leaf = name(fr.get(0)); self.merge(leaf, 1, Integer::sum); String mine = null; Set<String> seen = new HashSet<>();
            for (var f : fr) { String s = name(f); if (mine == null && f.getMethod().getType().getName().startsWith("com.legend")) mine = s; if (seen.add(s)) all.merge(s, 1, Integer::sum); if (marks.contains(s)) break; }
            if (mine != null) callers.computeIfAbsent(mine, k -> new HashMap<>()).merge(leaf, 1, Integer::sum); }
        System.out.println(n + " samples, " + in + " inside the writing of functions"); int total = in;
        System.out.println("-- own time by our nearest method (and what it was in)"); callers.entrySet().stream().sorted((x, y) -> sum(y.getValue()) - sum(x.getValue())).limit(45).forEach(e -> System.out.printf("%5.1f%% %-55s %s%n", 100.0 * sum(e.getValue()) / total, e.getKey(), top(e.getValue(), total)));
        System.out.println("-- with all below"); all.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(70).forEach(e -> System.out.printf("%5.1f%% %s%n", 100.0 * e.getValue() / total, e.getKey()));
    }
    static int sum(Map<String, Integer> m) { return m.values().stream().mapToInt(i -> i).sum(); }
    static String top(Map<String, Integer> m, int total) { StringBuilder b = new StringBuilder(); m.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(3).forEach(e -> b.append(String.format("%s %.1f, ", e.getKey(), 100.0 * e.getValue() / total))); return b.toString(); }
    static String name(jdk.jfr.consumer.RecordedFrame f) { String c = f.getMethod().getType().getName(); return c.substring(c.lastIndexOf('.') + 1) + "." + f.getMethod().getName(); }
}
