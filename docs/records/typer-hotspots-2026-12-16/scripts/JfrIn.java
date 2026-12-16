import jdk.jfr.consumer.*;
import java.nio.file.*;
import java.util.*;
/** inclusive share (of ALL samples) per method, for samples under root and not under excl; top N matching a regex */
public class JfrIn {
    public static void main(String[] a) throws Exception {
        String root = a[1], excl = a[2], only = a[3]; int top = Integer.parseInt(a[4]);
        Map<String,Integer> m = new HashMap<>(); int total = 0, under = 0;
        try (RecordingFile rf = new RecordingFile(Path.of(a[0]))) {
            while (rf.hasMoreEvents()) {
                RecordedEvent e = rf.readEvent();
                if (!e.getEventType().getName().equals("jdk.ExecutionSample")) continue;
                RecordedThread t = e.getThread("sampledThread");
                if (t == null || !"main".equals(t.getJavaName())) continue;
                var st = e.getStackTrace(); if (st == null) continue; total++;
                List<String> ns = new ArrayList<>();
                for (var f : st.getFrames()) ns.add(f.getMethod().getType().getName()+"::"+f.getMethod().getName());
                if (ns.stream().noneMatch(n -> n.matches(root))) continue;
                if (ns.stream().anyMatch(n -> n.matches(excl))) continue;
                under++;
                for (String n : new HashSet<>(ns)) if (n.matches(only)) m.merge(n, 1, Integer::sum);
            }
        }
        System.out.printf("total %d, under %d (%.1f%%)%n", total, under, 100.0*under/total);
        final int T = total;
        m.entrySet().stream().sorted((x,y)->y.getValue()-x.getValue()).limit(top)
          .forEach(en -> System.out.printf("%5.1f%%  %s%n", 100.0*en.getValue()/T, en.getKey()));
    }
}
