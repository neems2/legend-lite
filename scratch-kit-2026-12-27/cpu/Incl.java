import java.nio.file.*;
import java.util.*;
import jdk.jfr.consumer.*;

/** Incl <compiles> <a.jfr>.. -- <b.jfr>.. : ms a compile spends under each method, in A's runs and in B's, the furthest apart first. */
public class Incl {
    static Map<String, double[]> read(List<String> files, double per) throws Exception {
        Map<String, double[]> out = new HashMap<>();
        for (String f : files) try (RecordingFile r = new RecordingFile(Path.of(f))) {
            while (r.hasMoreEvents()) {
                RecordedEvent e = r.readEvent();
                if (!e.getEventType().getName().equals("jdk.CPUTimeSample")) continue;
                RecordedThread th = e.getThread("eventThread");
                String kind = th == null ? "?" : th.getJavaName() == null ? "(vm " + String.valueOf(th.getOSName()).replaceAll("[0-9#]+", "") + ")" : th.getJavaName();
                double ms = 4.0 / per / files.size();
                out.computeIfAbsent("THREAD " + kind, k -> new double[2])[0] += ms;
                RecordedStackTrace s = e.getStackTrace();
                if (s == null || !"check".equals(kind)) continue;
                Set<String> seen = new HashSet<>(); boolean top = true;
                for (RecordedFrame fr : s.getFrames()) {
                    RecordedMethod m = fr.getMethod(); String c = m.getType().getName(); String n = c.substring(c.lastIndexOf('.') + 1) + "." + m.getName(); if (n.startsWith("0x")) continue;
                    double[] v = out.computeIfAbsent(n, k -> new double[2]);
                    if (top) { v[1] += ms; top = false; }
                    if (seen.add(n)) v[0] += ms;
                }
            }
        }
        return out;
    }
    public static void main(String[] a) throws Exception {
        double per = Double.parseDouble(a[0]); int sep = Arrays.asList(a).indexOf("--"); int rows = Integer.getInteger("rows", 45);
        var x = read(Arrays.asList(a).subList(1, sep), per); var y = read(Arrays.asList(a).subList(sep + 1, a.length), per);
        Set<String> names = new TreeSet<>(x.keySet()); names.addAll(y.keySet()); double[] z = new double[2];
        for (int k = 0; k < 2; k++) { final int i = k; System.out.println(k == 0 ? "UNDER" : "ITSELF");
            names.stream().sorted(Comparator.comparingDouble(n -> -Math.abs(y.getOrDefault(n, z)[i] - x.getOrDefault(n, z)[i]))).limit(rows)
                .forEach(n -> System.out.printf("%+7.2f  %7.2f -> %7.2f  %s%n", y.getOrDefault(n, z)[i] - x.getOrDefault(n, z)[i], x.getOrDefault(n, z)[i], y.getOrDefault(n, z)[i], n)); }
    }
}
