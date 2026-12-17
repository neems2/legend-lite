package normbench;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** SCRATCH (typer hotspots, 2026-12-16): the typer's cost by kind, per node, its worst functions, its JFR, and the
 *  query typing of the lambda routes. A scratch target's source: no target of the repository builds it.
 *  kinds <pmcd> <reps> <edition>; worst <pmcd> <edition> <n>; prof <pmcd> <reps> <out.jfr> <edition> <kind regex>;
 *  query <pmcd> <reps> <queries file>; qprof <pmcd> <reps> <out.jfr> <queries file>; errors <pmcd> <edition>. */
public final class TyperBench {
    static Object sink;

    static com.legend.protocol.Protocol.PureModelContextData records(String pmcdPath) throws Exception {
        String pmcd = Files.readString(Path.of(pmcdPath), StandardCharsets.UTF_8);
        return com.legend.protocol.ModelReader.read((com.legend.json.Json.Obj) com.legend.json.Json.parse(pmcd, new com.legend.json.Json.Config(4096)));
    }

    static com.legend.compiler.spec.edition.Edition ed(String s) {
        return s.equals("engine") ? com.legend.compiler.spec.edition.Edition.ENGINE : com.legend.compiler.spec.edition.Edition.LITE;
    }

    static String kindOf(String fqn) {
        int d = fqn.indexOf('$');
        if (d < 0) return "user";
        int e = fqn.indexOf('$', d + 1);
        return e < 0 ? fqn.substring(d + 1) : fqn.substring(d + 1, e);
    }

    /** ValueSpecification nodes under {@code o}, by reflection over records and lists. */
    static int nodes(Object o) {
        if (o == null) return 0;
        if (o instanceof Optional<?> op) return op.map(TyperBench::nodes).orElse(0);
        if (o instanceof List<?> l) {
            int n = 0;
            for (Object x : l) n += nodes(x);
            return n;
        }
        if (!(o instanceof com.legend.protocol.spec.ValueSpecification) || !o.getClass().isRecord()) return 0;
        int n = 1;
        for (var rc : o.getClass().getRecordComponents()) {
            Class<?> t = rc.getType();
            if (t.isPrimitive() || t == String.class) continue;
            try {
                n += nodes(rc.getAccessor().invoke(o));
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
        }
        return n;
    }

    record Fn(String fqn, String kind, com.legend.model.FunctionId id) {
    }

    static List<com.legend.compiler.element.TypedFunction> bodies(com.legend.compiler.element.ModelContext ctx, String kindRe) {
        List<com.legend.compiler.element.TypedFunction> out = new ArrayList<>();
        for (String fqn : new TreeSet<>(ctx.functionFqns())) {
            if (fqn.startsWith("meta::")) continue;
            if (!kindOf(fqn).matches(kindRe)) continue;
            List<com.legend.compiler.element.TypedFunction> overloads;
            try {
                overloads = ctx.findFunction(fqn);
            } catch (RuntimeException e) {
                continue;
            }
            for (var tf : overloads) {
                if (tf.body().isEmpty() || com.legend.compiler.spec.RelationGenerics.of(tf)) continue;
                out.add(tf);
            }
        }
        return out;
    }

    public static void main(String[] a) throws Exception {
        String mode = a[0];
        var records = records(a[1]);
        switch (mode) {
            case "kinds" -> kinds(records, Integer.parseInt(a[2]), ed(a[3]));
            case "worst" -> worst(records, ed(a[2]), Integer.parseInt(a[3]));
            case "prof" -> prof(records, Integer.parseInt(a[2]), Path.of(a[3]), ed(a[4]), a[5]);
            case "query" -> query(records, Integer.parseInt(a[2]), Path.of(a[3]), null);
            case "qprof" -> query(records, Integer.parseInt(a[2]), Path.of(a[4]), Path.of(a[3]));
            case "errors" -> errors(records, ed(a[2]));
            case "tables" -> tables(records, Integer.parseInt(a[2]));
            case "routes" -> routes(a[2], a[3], a[4], a[5]);
            default -> throw new IllegalArgumentException(mode);
        }
    }

    static void kinds(com.legend.protocol.Protocol.PureModelContextData records, int reps, com.legend.compiler.spec.edition.Edition ed) {
        Map<String, double[]> ms = new TreeMap<>();
        Map<String, long[]> cnt = new TreeMap<>();   // ok, refused, nodes
        int warm = reps / 2;
        for (int i = 0; i < reps; i++) {
            var ctx = com.legend.Compiler.compileModel(records);
            var specs = new com.legend.compiler.spec.SpecCompiler(ctx, ed);
            for (var tf : bodies(ctx, ".*")) {
                String k = kindOf(tf.qualifiedName());
                long t0 = System.nanoTime();
                boolean ok = true;
                try {
                    specs.compile(tf);
                } catch (RuntimeException e) {
                    ok = false;
                }
                double d = (System.nanoTime() - t0) / 1e6;
                if (i >= warm) ms.computeIfAbsent(k, x -> new double[1])[0] += d;
                if (i == 0) {
                    long[] c = cnt.computeIfAbsent(k, x -> new long[3]);
                    c[ok ? 0 : 1]++;
                    c[2] += nodes(tf.body());
                }
            }
        }
        System.out.printf("%-12s %6s %6s %8s %9s %9s%n", "kind", "ok", "refused", "nodes", "ms/run", "us/node");
        ms.forEach((k, v) -> {
            long[] c = cnt.get(k);
            double m = v[0] / (reps - warm);
            System.out.printf("%-12s %6d %6d %8d %9.2f %9.3f%n", k, c[0], c[1], c[2], m, 1000 * m / c[2]);
        });
    }

    static void worst(com.legend.protocol.Protocol.PureModelContextData records, com.legend.compiler.spec.edition.Edition ed, int n) {
        Map<String, double[]> best = new HashMap<>();
        Map<String, Integer> size = new HashMap<>();
        for (int i = 0; i < 12; i++) {
            var ctx = com.legend.Compiler.compileModel(records);
            var specs = new com.legend.compiler.spec.SpecCompiler(ctx, ed);
            for (var tf : bodies(ctx, "(?!class|assoc).*")) {
                long t0 = System.nanoTime();
                try {
                    specs.compile(tf);
                } catch (RuntimeException e) {
                    // counted all the same
                }
                double d = (System.nanoTime() - t0) / 1e6;
                String key = tf.id().qualified();
                double[] b = best.computeIfAbsent(key, x -> new double[]{Double.MAX_VALUE});
                if (i >= 4) b[0] = Math.min(b[0], d);
                size.computeIfAbsent(key, x -> nodes(tf.body()));
            }
        }
        List<Map.Entry<String, double[]>> l = new ArrayList<>(best.entrySet());
        l.sort((x, y) -> Double.compare(y.getValue()[0], x.getValue()[0]));
        double total = 0;
        for (var e : l) total += e.getValue()[0];
        System.out.printf("total (min per function) %.2f ms over %d functions%n", total, l.size());
        for (int i = 0; i < Math.min(n, l.size()); i++) {
            var e = l.get(i);
            int s = size.get(e.getKey());
            System.out.printf("%8.3f ms %5d nodes %7.1f us/node  %s%n", e.getValue()[0], s, 1000 * e.getValue()[0] / s, e.getKey());
        }
    }

    static void prof(com.legend.protocol.Protocol.PureModelContextData records, int reps, Path out, com.legend.compiler.spec.edition.Edition ed, String kindRe) throws Exception {
        List<com.legend.compiler.element.ModelContext> ctxs = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            var ctx = com.legend.Compiler.compileModel(records);
            var specs = new com.legend.compiler.spec.SpecCompiler(ctx, ed);
            for (var tf : bodies(ctx, kindRe)) {
                try {
                    specs.compile(tf);
                } catch (RuntimeException e) {
                    // warm
                }
            }
        }
        // the models first, the recording over the typing alone
        for (int i = 0; i < reps; i++) ctxs.add(com.legend.Compiler.compileModel(records));
        jdk.jfr.Recording r = new jdk.jfr.Recording();
        r.enable("jdk.ExecutionSample").withPeriod(java.time.Duration.ofMillis(1));
        r.enable("jdk.ObjectAllocationSample").with("throttle", "1000/s");
        r.enable("jdk.GarbageCollection");
        if (System.getenv("EXC") != null) r.enable("jdk.JavaExceptionThrow").withStackTrace();
        r.start();
        double[] ms = new double[reps];
        for (int i = 0; i < reps; i++) {
            var ctx = ctxs.get(i);
            long t0 = System.nanoTime();
            var specs = new com.legend.compiler.spec.SpecCompiler(ctx, ed);
            for (var tf : bodies(ctx, kindRe)) {
                try {
                    specs.compile(tf);
                } catch (RuntimeException e) {
                    // counted
                }
            }
            ms[i] = (System.nanoTime() - t0) / 1e6;
        }
        r.stop();
        r.dump(out);
        Arrays.sort(ms);
        System.out.printf("typing %s: median %.1f ms, min %.1f ms%n", kindRe, ms[ms.length / 2], ms[0]);
    }

    /** Each line of the queries file is a query's text; each is typed over a fresh model each round. */
    static void query(com.legend.protocol.Protocol.PureModelContextData records, int reps, Path queriesFile, Path jfr) throws Exception {
        List<String> qs = new ArrayList<>();
        for (String l : Files.readAllLines(queriesFile)) if (!l.isBlank() && !l.startsWith("#")) qs.add(l);
        double[][] ms = new double[qs.size()][reps];
        double[] modelMs = new double[reps];
        jdk.jfr.Recording r = null;
        for (int i = 0; i < reps; i++) {
            if (jfr != null && i == reps / 2) {
                r = new jdk.jfr.Recording();
                r.enable("jdk.ExecutionSample").withPeriod(java.time.Duration.ofMillis(1));
                r.start();
            }
            long c0 = System.nanoTime();
            var ctx = com.legend.Compiler.compileModel(records);
            modelMs[i] = (System.nanoTime() - c0) / 1e6;
            for (int q = 0; q < qs.size(); q++) {
                long t0 = System.nanoTime();
                try {
                    sink = com.legend.Compiler.query(ctx, qs.get(q)).resultType();
                } catch (RuntimeException e) {
                    if (i == 0) System.out.println("query " + q + " failed: " + String.valueOf(e.getMessage()).split("\n")[0]);
                }
                ms[q][i] = (System.nanoTime() - t0) / 1e6;
            }
        }
        if (r != null) {
            r.stop();
            r.dump(jfr);
        }
        System.out.printf("compileModel  median %.1f ms%n", med(modelMs));
        for (int q = 0; q < qs.size(); q++) {
            double[] w = Arrays.copyOfRange(ms[q], reps / 2, reps);
            Arrays.sort(w);
            System.out.printf("q%-2d median %7.2f ms  min %7.2f ms  first %7.2f ms  %s%n", q, w[w.length / 2], w[0], ms[q][0],
                    qs.get(q).length() > 100 ? qs.get(q).substring(0, 100) + "..." : qs.get(q));
        }
    }

    static void tables(com.legend.protocol.Protocol.PureModelContextData records, int reps) {
        var all = com.legend.builtin.Pure.all();
        var regs = com.legend.lowering.PlatformRegistrations.current();
        double[] d = new double[reps], b = new double[reps], full = new double[reps];
        for (int i = 0; i < reps; i++) {
            long t0 = System.nanoTime();
            var dt = com.legend.platform.DeclarationTable.of(all);
            long t1 = System.nanoTime();
            sink = com.legend.platform.ImplementationTable.build(dt, regs);
            long t2 = System.nanoTime();
            d[i] = (t1 - t0) / 1e6;
            b[i] = (t2 - t1) / 1e6;
            var ctx = com.legend.Compiler.compileModel(records);
            long t3 = System.nanoTime();
            sink = ctx.implementations();
            full[i] = (System.nanoTime() - t3) / 1e6;
        }
        var c0 = com.legend.Compiler.compileModel(records);
        System.out.printf("a model's declaration table: %d ids (the catalog's %d)%n", c0.declarations().size(), all.size());
        System.out.printf("catalog %d declarations: DeclarationTable.of %.2f ms, ImplementationTable.build %.2f ms; a model's both %.2f ms%n",
                all.size(), med(d), med(b), med(full));
    }

    /** The five routes' answers, each written whole to {@code out}/<route>.txt. */
    static void routes(String pmcdPath, String textPath, String relPath, String out) throws Exception {
        String pmcd = Files.readString(Path.of(pmcdPath), StandardCharsets.UTF_8);
        String text = Files.readString(Path.of(textPath), StandardCharsets.UTF_8);
        String rel = Files.readString(Path.of(relPath), StandardCharsets.UTF_8);
        Files.createDirectories(Path.of(out));
        for (String r : List.of("compile", "text", "j2g", "ltype", "rtype")) {
            Files.writeString(Path.of(out, r + ".txt"), NormBench.route(r, pmcd, text, rel), StandardCharsets.UTF_8);
        }
    }

    static double med(double[] x) {
        double[] w = Arrays.copyOfRange(x, x.length / 2, x.length);
        Arrays.sort(w);
        return w[w.length / 2];
    }

    static void errors(com.legend.protocol.Protocol.PureModelContextData records, com.legend.compiler.spec.edition.Edition ed) {
        var ctx = com.legend.Compiler.compileModel(records);
        var specs = new com.legend.compiler.spec.SpecCompiler(ctx, ed);
        Map<String, List<String>> byShape = new TreeMap<>();
        for (var tf : bodies(ctx, ".*")) {
            try {
                specs.compile(tf);
            } catch (RuntimeException e) {
                String m = String.valueOf(e.getMessage()).replace('\n', ' ');
                String shape = m.replaceAll("'[^']*'", "'_'").replaceAll("\\d+", "N");
                if (shape.length() > 160) shape = shape.substring(0, 160);
                byShape.computeIfAbsent(kindOf(tf.qualifiedName()) + " | " + shape, x -> new ArrayList<>()).add(m);
            }
        }
        byShape.forEach((k, v) -> {
            System.out.println(v.size() + "x  " + k);
            System.out.println("      e.g. " + (v.get(0).length() > 400 ? v.get(0).substring(0, 400) + "..." : v.get(0)));
        });
    }
}
