package com.legend.integration;

import java.lang.reflect.RecordComponent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** Scratch: which calls each user class set is written with, weighted by its typing time; never committed. */
public final class Vocab {
    static TreeSet<String> names;

    public static void main(String[] args) throws Exception {
        String text = Files.readString(Path.of(args[0]));
        int passes = Integer.parseInt(args[1]);
        TreeSet<String> simple = new TreeSet<>(List.of(args[2].split(",")));
        var ctx = com.legend.Compiler.compileModel(text);
        List<com.legend.compiler.element.TypedFunction> fns = new ArrayList<>();
        List<TreeSet<String>> vocab = new ArrayList<>();
        for (String f : new TreeSet<>(ctx.functionFqns())) {
            if (!f.contains("$class$") || f.startsWith("meta::")) {
                continue;
            }
            for (var tf : ctx.findFunction(f)) {
                names = new TreeSet<>();
                tf.body().ifPresent(b -> b.forEach(Vocab::walk));
                fns.add(tf);
                vocab.add(names);
            }
        }
        long[] best = new long[fns.size()];
        java.util.Arrays.fill(best, Long.MAX_VALUE);
        for (int p = 0; p < passes; p++) {
            var sc = new com.legend.compiler.spec.SpecCompiler(ctx, com.legend.compiler.spec.edition.Edition.LITE);
            for (int i = 0; i < fns.size(); i++) {
                long t0 = System.nanoTime();
                try {
                    sc.compile(fns.get(i));
                } catch (RuntimeException e) {
                    // refused
                }
                best[i] = Math.min(best[i], System.nanoTime() - t0);
            }
        }
        double total = 0, inTime = 0;
        int in = 0;
        Map<String, double[]> extra = new TreeMap<>();
        Map<String, double[]> byName = new TreeMap<>();
        for (int i = 0; i < fns.size(); i++) {
            double us = best[i] / 1000.0;
            total += us;
            TreeSet<String> out = new TreeSet<>(vocab.get(i));
            out.removeAll(simple);
            for (String n : vocab.get(i)) {
                double[] a = byName.computeIfAbsent(n, k -> new double[2]);
                a[0]++; a[1] += us;
            }
            if (out.isEmpty()) {
                in++;
                inTime += us;
            } else {
                double[] a = extra.computeIfAbsent(String.join(" ", out), k -> new double[2]);
                a[0]++; a[1] += us;
            }
        }
        System.out.println(String.format(Locale.ROOT, "class sets %d, typing %.1f ms; within the vocabulary: %d sets, %.1f ms (%.0f%%)",
                fns.size(), total / 1000, in, inTime / 1000, 100 * inTime / total));
        System.out.println("-- sets that use each call (sets, ms, share of time)");
        final double tot = total;
        byName.entrySet().stream().sorted((x, y) -> Double.compare(y.getValue()[1], x.getValue()[1])).limit(45).forEach(e ->
                System.out.println(String.format(Locale.ROOT, "  %-28s %4.0f %7.1f %4.0f%%%s", e.getKey(), e.getValue()[0], e.getValue()[1] / 1000,
                        100 * e.getValue()[1] / tot, simple.contains(e.getKey()) ? "  *" : "")));
        System.out.println("-- what keeps a set outside (sets, ms)");
        extra.entrySet().stream().sorted((x, y) -> Double.compare(y.getValue()[1], x.getValue()[1])).limit(25).forEach(e ->
                System.out.println(String.format(Locale.ROOT, "  %4.0f %7.1f  %s", e.getValue()[0], e.getValue()[1] / 1000, e.getKey())));
    }

    static void walk(Object o) {
        if (o instanceof Record v) {
            if (v instanceof com.legend.protocol.spec.AppliedFunction af) {
                String n = af.function();
                int cut = n.lastIndexOf("::");
                names.add(cut < 0 ? n : n.substring(cut + 2));
            } else if (v instanceof com.legend.protocol.spec.ValueSpecification && !(v instanceof com.legend.protocol.spec.Variable)
                    && !(v instanceof com.legend.protocol.spec.LambdaFunction) && !(v instanceof com.legend.protocol.spec.AppliedProperty)
                    && !(v instanceof com.legend.protocol.spec.CString) && !(v instanceof com.legend.protocol.spec.ColSpec)) {
                names.add("#" + v.getClass().getSimpleName());
            }
            for (RecordComponent c : v.getClass().getRecordComponents()) {
                try {
                    walk(c.getAccessor().invoke(v));
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }
        } else if (o instanceof Collection<?> c) {
            c.forEach(Vocab::walk);
        } else if (o instanceof Map<?, ?> m) {
            m.values().forEach(Vocab::walk);
        }
    }
}
