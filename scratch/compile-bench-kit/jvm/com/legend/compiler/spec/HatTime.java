package com.legend.compiler.spec;

import com.legend.Compiler;
import com.legend.compiler.element.ModelContext;
import com.legend.compiler.element.TypedFunction;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Scratch: typing time of the generated functions of a model, by kind of generated function. */
public final class HatTime {
    public static void main(String[] args) throws Exception {
        int passes = Integer.parseInt(args[0]);
        for (int i = 1; i < args.length; i++) {
            ModelContext ctx = Compiler.compileModel(Files.readString(Path.of(args[i])));
            List<TypedFunction> fns = new ArrayList<>();
            for (String fqn : ctx.functionFqns()) {
                if (fqn.contains("$")) fns.addAll(ctx.findFunction(fqn));
            }
            Map<String, long[]> best = new TreeMap<>();
            long bestTotal = Long.MAX_VALUE;
            for (int p = 0; p < passes; p++) {
                SpecCompiler compiler = new SpecCompiler(ctx);
                Map<String, long[]> now = new TreeMap<>();
                long total = 0;
                for (TypedFunction fn : fns) {
                    String fqn = fn.qualifiedName();
                    String hat = fqn.substring(fqn.indexOf('$') + 1);
                    hat = hat.contains("$") ? hat.substring(0, hat.indexOf('$')) : hat;
                    long t0 = System.nanoTime();
                    try {
                        compiler.compile(fn);
                    } catch (RuntimeException e) {
                        // counted with its kind
                    }
                    long dt = System.nanoTime() - t0;
                    long[] acc = now.computeIfAbsent(hat, k -> new long[2]);
                    acc[0] += dt;
                    acc[1]++;
                    total += dt;
                }
                if (total < bestTotal) {
                    bestTotal = total;
                    best = now;
                }
            }
            System.out.println("== " + Path.of(args[i]).getFileName() + ": typing " + fns.size() + " generated functions, best pass "
                    + String.format("%.1f", bestTotal / 1e6) + " ms");
            for (Map.Entry<String, long[]> e : best.entrySet()) {
                System.out.println(String.format("  %-12s %5d functions  %7.1f ms  %4.1f%%", e.getKey(), e.getValue()[1],
                        e.getValue()[0] / 1e6, 100.0 * e.getValue()[0] / bestTotal));
            }
        }
    }
}
