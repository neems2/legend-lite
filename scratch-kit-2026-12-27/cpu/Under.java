import java.nio.file.*; import java.util.*; import jdk.jfr.consumer.*;
/** Under <compiles> <a.jfr> <depth> <Type.method> [not:<Type.method>..]: ms a compile under that method, by the frames below it, to a depth; a sample that also stands in one of the others is left out. */
public class Under {
    static String name(RecordedFrame fr) { String c = fr.getMethod().getType().getName(); return c.substring(c.lastIndexOf('.') + 1) + "." + fr.getMethod().getName(); }
    public static void main(String[] a) throws Exception {
        double per = Double.parseDouble(a[0]); int depth = Integer.parseInt(a[2]); String at = a[3]; Set<String> not = new HashSet<>(); for (int i = 4; i < a.length; i++) not.add(a[i].substring(4));
        Map<String, Double> out = new TreeMap<>(); double all = 0;
        try (RecordingFile r = new RecordingFile(Path.of(a[1]))) { while (r.hasMoreEvents()) { RecordedEvent e = r.readEvent();
            if (!e.getEventType().getName().equals("jdk.CPUTimeSample")) continue; RecordedThread th = e.getThread("eventThread"); RecordedStackTrace s = e.getStackTrace(); if (s == null || th == null || !"check".equals(th.getJavaName())) continue;
            List<RecordedFrame> fs = s.getFrames(); int i = fs.size() - 1; while (i >= 0 && !name(fs.get(i)).equals(at)) i--; if (i < 0) continue;
            boolean skip = false; for (int k = i - 1; k >= 0; k--) if (not.contains(name(fs.get(k)))) skip = true; if (skip) continue;
            all += 4.0 / per; String path = ""; for (int d = 1; d <= depth && i - d >= 0; d++) { path += (d > 1 ? " > " : "") + name(fs.get(i - d)); out.merge(path, 4.0 / per, Double::sum); } } }
        double total = all; System.out.printf("%s: %.2f ms%n", at, total);
        print(out, "", 0, depth);
    }
    static void print(Map<String, Double> out, String under, int level, int depth) {
        if (level == depth) return;
        out.entrySet().stream().filter(x -> (under.isEmpty() ? !x.getKey().contains(" > ") : x.getKey().startsWith(under + " > ") && !x.getKey().substring(under.length() + 3).contains(" > ")))
            .sorted((x, y) -> Double.compare(y.getValue(), x.getValue())).filter(x -> x.getValue() >= 0.8).limit(level == 0 ? 14 : 6).forEach(x -> { System.out.printf("%s%6.2f  %s%n", "    ".repeat(level + 1), x.getValue(), x.getKey().substring(x.getKey().lastIndexOf(" > ") < 0 ? 0 : x.getKey().lastIndexOf(" > ") + 3)); print(out, x.getKey(), level + 1, depth); });
    }
}
