package com.legend.integration;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** Scratch: typing time of every function of the user's module, by kind; never committed. */
public final class KindTime {
    public static void main(String[] args) throws Exception {
        String text = Files.readString(Path.of(args[0]));
        int passes = Integer.parseInt(args[1]);
        var ctx = com.legend.Compiler.compileModel(text);
        List<com.legend.compiler.element.TypedFunction> fns = new ArrayList<>();
        List<String> kinds = new ArrayList<>();
        for (String f : new TreeSet<>(ctx.functionFqns())) {
            if (f.startsWith("meta::")) {
                continue;
            }
            int a = f.indexOf('$');
            int b = a < 0 ? -1 : f.indexOf('$', a + 1);
            String kind = a < 0 ? "a function the user wrote" : b < 0 ? "?" : f.substring(a, b + 1);
            for (var tf : ctx.findFunction(f)) {
                if (tf.body().isEmpty()) {
                    continue;
                }
                fns.add(tf);
                kinds.add(kind);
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
        Map<String, double[]> by = new TreeMap<>();
        double total = 0;
        for (int i = 0; i < fns.size(); i++) {
            double[] a = by.computeIfAbsent(kinds.get(i), k -> new double[2]);
            a[0]++; a[1] += best[i] / 1000.0;
            total += best[i] / 1000.0;
        }
        final double tot = total;
        System.out.println(String.format(Locale.ROOT, "functions %d, typing %.1f ms", fns.size(), total / 1000));
        by.forEach((k, a) -> System.out.println(String.format(Locale.ROOT, "  %-28s %5.0f functions %7.1f ms %4.0f%%", k, a[0], a[1] / 1000, 100 * a[1] / tot)));
    }
}
