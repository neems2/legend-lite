
import java.nio.file.*; import java.util.*; import jdk.jfr.consumer.*;
/** Callers <Class.method> <compiles> <a.jfr>.. -- <b.jfr>.. : ms a compile spends with that method on top, by its nearest callers of com.legend's (two of them). */
public class Callers {
    static Map<String, Double> read(String top, List<String> files, double per) throws Exception {
        Map<String, Double> out = new HashMap<>();
        for (String f : files) try (RecordingFile r = new RecordingFile(Path.of(f))) { while (r.hasMoreEvents()) { RecordedEvent e = r.readEvent();
            if (!e.getEventType().getName().equals("jdk.CPUTimeSample")) continue; RecordedStackTrace s = e.getStackTrace(); if (s == null || s.getFrames().isEmpty()) continue;
            String n = name(s.getFrames().get(0)); int from = 0; if (top.startsWith("*")) { from = -1; for (int i = 0; i < s.getFrames().size(); i++) if (name(s.getFrames().get(i)).equals(top.substring(1))) from = i; if (from < 0) continue; } else if (!n.equals(top)) continue; List<String> by = new ArrayList<>();
            for (RecordedFrame fr : s.getFrames().subList(from, s.getFrames().size())) { if (fr.getMethod().getType().getName().startsWith("com.legend") && !name(fr).startsWith("0x")) { by.add(name(fr)); if (by.size() == 3) break; } }
            out.merge(String.join(" < ", by), 4.0 / per / files.size(), Double::sum); } }
        return out;
    }
    static String name(RecordedFrame fr) { String c = fr.getMethod().getType().getName(); return c.substring(c.lastIndexOf('.') + 1) + "." + fr.getMethod().getName(); }
    public static void main(String[] a) throws Exception {
        double per = Double.parseDouble(a[1]); int sep = Arrays.asList(a).indexOf("--");
        var x = read(a[0], Arrays.asList(a).subList(2, sep), per); var y = read(a[0], Arrays.asList(a).subList(sep + 1, a.length), per); Set<String> names = new TreeSet<>(x.keySet()); names.addAll(y.keySet());
        System.out.printf("%s %.2f -> %.2f%n", a[0], x.values().stream().mapToDouble(d -> d).sum(), y.values().stream().mapToDouble(d -> d).sum());
        names.stream().sorted(Comparator.comparingDouble(n -> -Math.abs(y.getOrDefault(n, 0.0) - x.getOrDefault(n, 0.0)))).limit(16).forEach(n -> System.out.printf("%+6.2f  %6.2f -> %6.2f  %s%n", y.getOrDefault(n, 0.0) - x.getOrDefault(n, 0.0), x.getOrDefault(n, 0.0), y.getOrDefault(n, 0.0), n));
    }
}
