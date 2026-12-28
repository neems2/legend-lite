import java.lang.reflect.*; import java.net.*; import java.nio.file.*; import java.util.*;
/** Two builds in one JVM, each in a class loader of its own, taking turns on one model: Turns <json|lite> <model> <warm pairs> <pairs> <class path of A> <class path of B>.
 *  Prints each build's median and how B's times stand to A's, over the pairs after the warm-up. */
public final class Turns {
    static String quote(String s) throws Exception { Method m = Class.forName("OneCheck").getDeclaredMethod("quote", String.class); m.setAccessible(true); return (String) m.invoke(null, s); }
    static String ofRun(String s, int r) throws Exception { Method m = Class.forName("OneCheck").getDeclaredMethod("ofRun", String.class, int.class); m.setAccessible(true); return (String) m.invoke(null, s, r); }
    interface Door { Object ask(String body) throws Exception; }
    static Door door(boolean lite, String cp) throws Exception {
        List<URL> at = new ArrayList<>(); for (String p : cp.split(":")) if (!p.isEmpty()) at.add(Path.of(p).toUri().toURL());
        ClassLoader own = new URLClassLoader(at.toArray(URL[]::new), ClassLoader.getPlatformClassLoader());
        Class<?> c = own.loadClass("Ask"); Method m = c.getMethod(lite ? "lite" : "json", String.class);
        return body -> { Thread.currentThread().setContextClassLoader(own); return m.invoke(null, body); };
    }
    public static void main(String[] a) throws Exception {
        boolean lite = a[0].equals("lite"); String text = Files.readString(Path.of(a[1])); int warm = Integer.parseInt(a[2]), n = Integer.parseInt(a[3]);
        Door[] doors = {door(lite, a[4]), door(lite, a[5])}; double[][] ms = new double[2][n]; Object[] last = new Object[2]; Exception[] failed = new Exception[1];
        Thread t = new Thread(null, () -> { try { for (int r = 0; r < warm + n; r++) { String body = lite ? "{\"model\":" + quote(text + "\n// run " + r + "\n") + "}" : ofRun(text, r);
            for (int k = 0; k < 2; k++) { int w = (r + k) & 1; String own = new String(body.toCharArray()); long from = System.nanoTime(); last[w] = doors[w].ask(own); double took = (System.nanoTime() - from) / 1e6; if (r >= warm) ms[w][r - warm] = took; } } } catch (Exception e) { failed[0] = e; } }, "check", 512L << 20);
        t.start(); t.join(); if (failed[0] != null) throw failed[0];
        if (!String.valueOf(last[0]).equals(String.valueOf(last[1]))) System.out.println("ANSWERS DIFFER");
        StringBuilder parts = new StringBuilder(); for (int q = 0; q < 4; q++) { double[] p = Arrays.copyOfRange(ms[0], q * n / 4, (q + 1) * n / 4), o = Arrays.copyOfRange(ms[1], q * n / 4, (q + 1) * n / 4); Arrays.sort(p); Arrays.sort(o); parts.append(String.format(Locale.ROOT, " %.0f/%.0f", p[p.length / 2], o[o.length / 2])); }
        double[] d = new double[n]; double sa = 0, sb = 0; for (int i = 0; i < n; i++) { d[i] = 100 * (ms[1][i] / ms[0][i] - 1); sa += ms[0][i]; sb += ms[1][i]; }
        double[] x = ms[0].clone(), y = ms[1].clone(); Arrays.sort(x); Arrays.sort(y); Arrays.sort(d);
        System.out.printf(Locale.ROOT, "median %.1f %.1f %+.2f pair %+.2f mean %.1f %.1f %+.2f quarters%s%n", x[n / 2], y[n / 2], 100 * (y[n / 2] / x[n / 2] - 1), d[n / 2], sa / n, sb / n, 100 * (sb / sa - 1), parts);
    }
}
