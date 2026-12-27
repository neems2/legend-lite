import java.nio.file.*; import java.util.*; import jdk.jfr.consumer.*;
/** Below <Class.method> <compiles> <min ms> <a.jfr>.. -- <b.jfr>.. : the call tree under that method (the outermost), ms a compile in A and B. */
public class Below {
    static final class T { double a, b; final Map<String, T> kids = new HashMap<>(); }
    static String name(RecordedFrame fr) { String c = fr.getMethod().getType().getName(); String n = c.substring(c.lastIndexOf('.') + 1) + "." + fr.getMethod().getName(); return n.startsWith("0x") ? "" : n; }
    static void read(T root, String top, List<String> files, double per, boolean first) throws Exception {
        for (String f : files) try (RecordingFile r = new RecordingFile(Path.of(f))) { while (r.hasMoreEvents()) { RecordedEvent e = r.readEvent();
            if (!e.getEventType().getName().equals("jdk.CPUTimeSample")) continue; RecordedStackTrace s = e.getStackTrace(); if (s == null) continue; var fs = s.getFrames(); int at = -1;
            for (int i = fs.size() - 1; i >= 0; i--) if (name(fs.get(i)).equals(top)) { at = i; break; } if (at < 0) continue; double ms = 4.0 / per / files.size(); T t = root;
            if (first) t.a += ms; else t.b += ms; for (int i = at - 1; i >= 0; i--) { String n = name(fs.get(i)); if (n.isEmpty()) continue; t = t.kids.computeIfAbsent(n, k -> new T()); if (first) t.a += ms; else t.b += ms; } } }
    }
    static void show(String n, T t, int depth, double min) { if (Math.max(t.a, t.b) < min || depth > Integer.getInteger("depth", 7)) return; System.out.printf("%s%-60s %6.2f -> %6.2f%n", "  ".repeat(depth), n, t.a, t.b);
        t.kids.entrySet().stream().sorted(Comparator.comparingDouble(k -> -Math.max(k.getValue().a, k.getValue().b))).forEach(k -> show(k.getKey(), k.getValue(), depth + 1, min)); }
    public static void main(String[] a) throws Exception { double per = Double.parseDouble(a[1]), min = Double.parseDouble(a[2]); int sep = Arrays.asList(a).indexOf("--"); T root = new T();
        read(root, a[0], Arrays.asList(a).subList(3, sep), per, true); read(root, a[0], Arrays.asList(a).subList(sep + 1, a.length), per, false); show(a[0], root, 0, min); }
}
