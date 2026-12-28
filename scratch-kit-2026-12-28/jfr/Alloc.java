import java.nio.file.*; import java.util.*;
public final class Alloc {
    public static void main(String[] a) throws Exception {
        String text = Files.readString(Path.of(a[1])); int warm = Integer.parseInt(a[2]), runs = Integer.parseInt(a[3]);
        Thread t = new Thread(null, () -> { try { var mx = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean(); long at = 0;
            for (int r = 0; r < warm + runs; r++) {
                String body = a[0].equals("json") ? OneCheck.ofRun(text, r) : "{\"model\":" + OneCheck.quote(text + "\n// run " + r + "\n") + "}";
                long before = mx.getThreadAllocatedBytes(Thread.currentThread().getId());
                Object answer = a[0].equals("lite") ? planner.Boundary.modelCheck(body) : com.legend.edge.wasm.EdgeBoundary.pureV1("/api/pure/v1/compilation/compile", "", body);
                if (r >= warm) at += mx.getThreadAllocatedBytes(Thread.currentThread().getId()) - before; }
            System.out.printf("%s %.2f MB a check%n", a[1].replaceAll(".*/", ""), at / 1e6 / runs); } catch (Exception e) { throw new RuntimeException(e); } }, "check", 512L << 20);
        t.start(); t.join(); }
}
