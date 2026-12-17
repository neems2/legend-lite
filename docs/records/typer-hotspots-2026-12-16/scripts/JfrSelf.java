import jdk.jfr.consumer.*;
import java.nio.file.*;
import java.util.*;
/** self time attributed to the first frame matching a "home" regex (e.g. com.legend), samples under a root regex, excluding samples under an exclude regex */
public class JfrSelf {
    public static void main(String[] a) throws Exception {
        String root = a[1], excl = a[2], home = a[3]; int top = Integer.parseInt(a[4]);
        Map<String,Integer> m = new HashMap<>(); int total = 0, under = 0;
        try (RecordingFile rf = new RecordingFile(Path.of(a[0]))) {
            while (rf.hasMoreEvents()) {
                RecordedEvent e = rf.readEvent();
                if (!e.getEventType().getName().equals("jdk.ExecutionSample")) continue;
                RecordedThread t = e.getThread("sampledThread");
                if (t == null || !"main".equals(t.getJavaName())) continue;
                var st = e.getStackTrace(); if (st == null) continue; total++;
                var fr = st.getFrames(); List<String> ns = new ArrayList<>();
                for (var f : fr) ns.add(f.getMethod().getType().getName()+"::"+f.getMethod().getName());
                if (ns.stream().noneMatch(n -> n.matches(root))) continue;
                if (ns.stream().anyMatch(n -> n.matches(excl))) continue;
                under++;
                String self = ns.get(0), owner = null;
                for (String n : ns) if (n.matches(home) && !n.contains("Lambda") && !n.contains("lambda$")) { owner = n; break; }
                m.merge((owner == null ? "?" : owner) + (owner != null && owner.equals(self) ? "" : "  [" + self.replaceAll("^java\\.util\\.","") + "]"), 1, Integer::sum);
            }
        }
        System.out.printf("total %d, under root (not excluded) %d%n", total, under);
        final int T = total;
        m.entrySet().stream().sorted((x,y)->y.getValue()-x.getValue()).limit(top)
          .forEach(en -> System.out.printf("%5.1f%%  %s%n", 100.0*en.getValue()/T, en.getKey()));
    }
}
