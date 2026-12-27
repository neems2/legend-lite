import java.nio.file.*; import java.util.*; import jdk.jfr.consumer.*;
/** Total <compiles> <a.jfr> <within Type.method|-> <Type.method>..: ms a compile with that method anywhere on the stack below the first, each counted once. */
public class Total {
    static String name(RecordedFrame fr) { String c = fr.getMethod().getType().getName(); return c.substring(c.lastIndexOf('.') + 1) + "." + fr.getMethod().getName(); }
    public static void main(String[] a) throws Exception {
        double per = Double.parseDouble(a[0]); String within = a[2]; Map<String, Double> out = new LinkedHashMap<>(); for (int i = 3; i < a.length; i++) out.put(a[i], 0.0); double all = 0; Map<String, Double> self = new HashMap<>();
        try (RecordingFile r = new RecordingFile(Path.of(a[1]))) { while (r.hasMoreEvents()) { RecordedEvent e = r.readEvent();
            if (!e.getEventType().getName().equals("jdk.CPUTimeSample")) continue; RecordedThread th = e.getThread("eventThread"); RecordedStackTrace s = e.getStackTrace(); if (s == null || th == null || !"check".equals(th.getJavaName())) continue;
            List<RecordedFrame> fs = s.getFrames(); int top = fs.size() - 1; if (!within.equals("-")) { while (top >= 0 && !name(fs.get(top)).equals(within)) top--; if (top < 0) continue; }
            all += 4.0 / per; Set<String> seen = new HashSet<>(); String own = null;
            for (int k = 0; k <= top; k++) { String n = name(fs.get(k)); if (own == null && fs.get(k).getMethod().getType().getName().startsWith("com.legend")) own = n; if (seen.add(n)) out.computeIfPresent(n, (x, y) -> y + 4.0 / per); }
            if (own != null) self.merge(own, 4.0 / per, Double::sum); } }
        System.out.printf("%-60s %7.2f ms%n", within, all); out.forEach((k, v) -> System.out.printf("  %-58s %7.2f%n", k, v));
        System.out.println("  -- time in each method's own code and the platform's under it:"); self.entrySet().stream().sorted((x, y) -> Double.compare(y.getValue(), x.getValue())).limit(26).forEach(x -> System.out.printf("  %-58s %7.2f%n", x.getKey(), x.getValue()));
    }
}
