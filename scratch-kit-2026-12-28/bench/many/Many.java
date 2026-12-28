import java.lang.reflect.*; import java.net.*; import java.nio.file.*; import java.util.*;
/** Several builds in one JVM, each in a class loader of its own, taking turns on one model: Many <json|lite> <model> <warm rounds> <rounds> <name>=<class path> ...
 *  Prints each build's median, and the middle of its times against the first one's of the same round. */
public final class Many {
    static String call(String name, Class<?>[] of, Object... a) throws Exception { Method m = Class.forName("OneCheck").getDeclaredMethod(name, of); m.setAccessible(true); return (String) m.invoke(null, a); }
    public static void main(String[] a) throws Exception {
        boolean lite = a[0].equals("lite"); String text = Files.readString(Path.of(a[1])); int warm = Integer.parseInt(a[2]), n = Integer.parseInt(a[3]), k = a.length - 4;
        Method[] ask = new Method[k]; ClassLoader[] own = new ClassLoader[k]; String[] name = new String[k];
        for (int i = 0; i < k; i++) { int eq = a[4 + i].indexOf('='); name[i] = a[4 + i].substring(0, eq); List<URL> at = new ArrayList<>();
            for (String p : a[4 + i].substring(eq + 1).split(":")) if (!p.isEmpty()) at.add(Path.of(p).toUri().toURL());
            own[i] = new URLClassLoader(at.toArray(URL[]::new), ClassLoader.getPlatformClassLoader()); ask[i] = own[i].loadClass("Ask").getMethod(lite ? "lite" : "json", String.class); }
        double[][] ms = new double[k][n]; Exception[] failed = new Exception[1]; Object[] last = new Object[k];
        Thread t = new Thread(null, () -> { try { for (int r = 0; r < warm + n; r++) {
            String body = lite ? "{\"model\":" + call("quote", new Class<?>[] {String.class}, text + "\n// run " + r + "\n") + "}" : call("ofRun", new Class<?>[] {String.class, int.class}, text, r);
            for (int j = 0; j < k; j++) { int w = (r % 2 == 0 ? j + r / 2 : k - 1 - j + r / 2) % k; String mine = new String(body.toCharArray()); Thread.currentThread().setContextClassLoader(own[w]);
                long from = System.nanoTime(); last[w] = ask[w].invoke(null, mine); if (r >= warm) ms[w][r - warm] = (System.nanoTime() - from) / 1e6; } } } catch (Exception e) { failed[0] = e; } }, "main2", 1L << 28);
        t.start(); t.join(); if (failed[0] != null) throw failed[0];
        for (int w = 0; w < k; w++) { double[] d = new double[n]; for (int i = 0; i < n; i++) d[i] = 100 * (ms[w][i] / ms[0][i] - 1); double[] x = ms[w].clone(); Arrays.sort(x); Arrays.sort(d);
            System.out.printf(Locale.ROOT, "%-14s %7.1f %+7.2f %s%n", name[w], x[n / 2], d[n / 2], String.valueOf(last[w]).equals(String.valueOf(last[0])) ? "" : "other answer (" + String.valueOf(last[w]).length() + ")"); }
    }
}
