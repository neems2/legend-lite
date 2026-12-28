import java.nio.file.*; import java.util.*;
/** ClkCheck <lite|json> <model> <warm> <runs>: the clock's sections over the last runs */
public final class ClkCheck {
    public static void main(String[] a) throws Exception {
        String text = Files.readString(Path.of(a[1])); int warm = Integer.parseInt(a[2]), runs = Integer.parseInt(a[3]);
        Thread t = new Thread(null, () -> { double[] ms = new double[runs]; for (int r = 0; r < warm + runs; r++) { if (r == warm) com.legend.base.Clk.on = true;
            String body = a[0].equals("json") ? OneCheck.ofRun(text, r) : "{\"model\":" + OneCheck.quote(text + "\n// run " + r + "\n") + "}"; long at = System.nanoTime();
            String answer = a[0].equals("lite") ? planner.Boundary.modelCheck(body) : String.valueOf(com.legend.edge.wasm.EdgeBoundary.pureV1("/api/pure/v1/compilation/compile", "", body));
            if (r >= warm) ms[r - warm] = (System.nanoTime() - at) / 1e6; if (r == warm) System.out.println(answer.substring(0, Math.min(120, answer.length()))); }
            Arrays.sort(ms); System.out.printf("median %.1f ms a check%n", ms[ms.length / 2]); com.legend.base.Clk.print(runs); }, "check", 512L << 20);
        t.start(); t.join();
    }
}
