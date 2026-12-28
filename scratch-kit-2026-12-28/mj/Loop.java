import com.legend.Compiler; import java.nio.file.*; import java.util.*;
public class Loop { static volatile Object keep;
  public static void main(String[] a) throws Exception { Class<?> ed = Class.forName("com.legend.compiler.spec.edition.Edition"); Object e = ed.getField(a[0]).get(null); var m = Compiler.class.getMethod("compileFailures", String.class, ed);
    String s = Files.readString(Path.of(a[1])); int warm = Integer.parseInt(a[2]), runs = Integer.parseInt(a[3]); for (int i = 0; i < warm; i++) keep = m.invoke(null, s, e);
    var rec = new jdk.jfr.Recording(); rec.enable("jdk.ExecutionSample").withPeriod(java.time.Duration.ofMillis(5)); rec.start(); double[] t = new double[runs];
    for (int i = 0; i < runs; i++) { long x = System.nanoTime(); keep = m.invoke(null, s, e); t[i] = (System.nanoTime() - x) / 1e6; }
    rec.stop(); rec.dump(Path.of(a[4])); Arrays.sort(t); System.out.printf("%s %s middle %.1f ms fastest %.1f%n", a[0], Path.of(a[1]).getFileName(), t[runs / 2], t[0]); } }
