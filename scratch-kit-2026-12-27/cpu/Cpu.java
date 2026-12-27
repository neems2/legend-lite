import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import jdk.jfr.*;

/** Cpu <json|lite> <model> <warm compiles> <compiles> <out.jfr>: where the CPU time of a warm compile goes. */
public class Cpu {
    public static void main(String[] a) throws Exception {
        Thread t = new Thread(null, () -> { try { run(a); } catch (Exception e) { throw new RuntimeException(e); } }, "check", 512L << 20);
        t.start(); t.join();
    }
    static void run(String[] a) throws Exception {
        String text = Files.readString(Path.of(a[1])); boolean json = a[0].equals("json"); int warm = Integer.parseInt(a[2]), n = Integer.parseInt(a[3]);
        for (int r = 0; r < warm; r++) { one(text, json, r); }
        try (Recording rec = new Recording()) {
            rec.enable("jdk.CPUTimeSample").with("throttle", "500us").withStackTrace();
            rec.start(); long at = System.nanoTime(); double[] ms = new double[n];
            for (int r = 0; r < n; r++) { long b = System.nanoTime(); one(text, json, warm + r); ms[r] = (System.nanoTime() - b) / 1e6; }
            rec.stop(); rec.dump(Path.of(a[4])); Arrays.sort(ms); System.out.printf("median %.1f fastest %.1f%n", ms[n / 2], ms[0]);
        }
    }
    static void one(String text, boolean json, int r) {
        if (json) { com.legend.edge.wasm.EdgeBoundary.pureV1("/api/pure/v1/compilation/compile", "", OneCheck.ofRun(text, r)); }
        else { planner.Boundary.modelCheck("{\"model\":" + OneCheck.quote(text + "\n// run " + r + "\n") + "}"); }
    }
}
