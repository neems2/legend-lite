import jdk.jfr.consumer.*;
import java.nio.file.*;
import java.util.*;
/** callers chain (k frames up) of samples whose stack contains a method matching regex; share of all samples */
public class JfrCallers {
    public static void main(String[] a) throws Exception {
        String re = a[1]; int up = Integer.parseInt(a[2]); int top = Integer.parseInt(a[3]);
        String skip = a.length > 4 ? a[4] : "^$";
        Map<String,Integer> m = new HashMap<>(); int total = 0;
        try (RecordingFile rf = new RecordingFile(Path.of(a[0]))) {
            while (rf.hasMoreEvents()) {
                RecordedEvent e = rf.readEvent();
                if (!e.getEventType().getName().equals("jdk.ExecutionSample")) continue;
                RecordedThread t = e.getThread("sampledThread");
                if (t == null || !"main".equals(t.getJavaName())) continue;
                var st = e.getStackTrace(); if (st == null) continue; total++;
                var fr = st.getFrames();
                for (int i = 0; i < fr.size(); i++) {
                    var mm = fr.get(i).getMethod(); String n = mm.getType().getName()+"::"+mm.getName();
                    if (n.matches(re)) {
                        StringBuilder sb = new StringBuilder(n.replaceAll(".*\\.",""));
                        int k = 0;
                        for (int j = i+1; j < fr.size() && k < up; j++) {
                            var mj = fr.get(j).getMethod(); String nj = mj.getType().getName()+"::"+mj.getName();
                            if (nj.matches(skip) || nj.contains("$$Lambda") || nj.contains("lambda$") || nj.startsWith("java.")) continue;
                            sb.append(" <- ").append(nj.replaceAll(".*\\.","")).append(":").append(fr.get(j).getLineNumber()); k++;
                        }
                        m.merge(sb.toString(), 1, Integer::sum);
                        break;
                    }
                }
            }
        }
        final int T = total;
        m.entrySet().stream().sorted((x,y)->y.getValue()-x.getValue()).limit(top)
          .forEach(en -> System.out.printf("%5.1f%%  %s%n", 100.0*en.getValue()/T, en.getKey()));
    }
}
