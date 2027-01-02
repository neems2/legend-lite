package com.legend.planner;

import com.legend.Compiler; import com.legend.compiler.element.ModelContext; import com.legend.lowering.ObjectSites;
import java.nio.file.*; import java.util.*;

/** LowerBenchR <model.pure> <runtime> <queries.tsv> <warm s> <measure s>: a resolved statement's lowering alone, µs each. */
public class LowerBenchR {
    public static void main(String[] a) throws Exception {
        ModelContext ctx = Compiler.compileModel(Files.readString(Path.of(a[0])));
        List<com.legend.TypedQuery> qs = new ArrayList<>(); List<Prepared.Planned> ps = new ArrayList<>();
        for (String l : Files.readAllLines(Path.of(a[2]))) {
            String[] p = l.split("\t", 3); var q = Compiler.query(ctx, p[2]);
            qs.add(q); ps.add(ProductStatements.planned(ProductStatements.prepare(q, q.body(), a[1], null, Set.of())));
        }
        long sink = 0;
        long end = System.nanoTime() + Long.parseLong(a[3]) * 1_000_000_000L;
        while (System.nanoTime() < end) { for (int i = 0; i < qs.size(); i++) { sink += ProductStatements.lower(qs.get(i), ps.get(i), false, List.of(), new ObjectSites()).hashCode(); } }
        long[] ns = new long[qs.size()]; int rounds = 0; end = System.nanoTime() + Long.parseLong(a[4]) * 1_000_000_000L;
        while (System.nanoTime() < end) {
            for (int i = 0; i < qs.size(); i++) { long t = System.nanoTime(); for (int k = 0; k < 20; k++) { sink += ProductStatements.lower(qs.get(i), ps.get(i), false, List.of(), new ObjectSites()).hashCode(); } ns[i] += System.nanoTime() - t; }
            rounds++;
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < qs.size(); i++) { b.append(String.format("%.1f\t", ns[i] / 1e3 / rounds / 20)); }
        System.out.println(b + (sink == 0 ? "" : ""));
    }
}
