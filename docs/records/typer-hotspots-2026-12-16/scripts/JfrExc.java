import jdk.jfr.consumer.*;
import java.nio.file.*;
import java.util.*;
public class JfrExc {
    public static void main(String[] a) throws Exception {
        int up = Integer.parseInt(a[1]); Map<String,Integer> m = new HashMap<>(); int tot = 0;
        try (RecordingFile rf = new RecordingFile(Path.of(a[0]))) {
            while (rf.hasMoreEvents()) {
                RecordedEvent e = rf.readEvent();
                if (!e.getEventType().getName().equals("jdk.JavaExceptionThrow")) continue;
                RecordedClass c = e.getClass("thrownClass"); tot++;
                StringBuilder sb = new StringBuilder(c == null ? "?" : c.getName().replaceAll(".*\\.",""));
                var st = e.getStackTrace(); int k = 0;
                if (st != null) for (var f : st.getFrames()) {
                    String n = f.getMethod().getType().getName()+"::"+f.getMethod().getName();
                    if (n.startsWith("java.") || n.startsWith("jdk.") || n.contains("<init>") || n.contains("lambda")) continue;
                    sb.append(" <- ").append(n.replaceAll(".*\\.","")).append(":").append(f.getLineNumber());
                    if (++k >= up) break;
                }
                m.merge(sb.toString(), 1, Integer::sum);
            }
        }
        System.out.println("exceptions " + tot);
        m.entrySet().stream().sorted((x,y)->y.getValue()-x.getValue()).limit(25).forEach(en -> System.out.println(en.getValue() + "  " + en.getKey()));
    }
}
