package com.legend.planner;

import com.legend.Compiler; import com.legend.compiler.element.ModelContext; import com.legend.lowering.ObjectSites;
import java.nio.file.*; import java.util.*;

/** WhyProbe <model.pure> <queries.tsv: name \t runtime \t query> : each statement lowered once; the counter's line says its road. */
public class WhyProbe {
    public static void main(String[] a) throws Exception {
        ModelContext ctx = Compiler.compileModel(Files.readString(Path.of(a[0])));
        for (String l : Files.readAllLines(Path.of(a[1]))) {
            String[] p = l.split("\t", 3);
            System.err.println("Q\t" + p[0] + "\t" + p[2]);
            try {
                var q = Compiler.query(ctx, p[2].startsWith("|") ? p[2] : "|" + p[2]);
                var planned = ProductStatements.planned(ProductStatements.prepare(q, q.body(), p[1], null, Set.of()));
                if (a.length > 2 && p[0].equals(a[2])) { System.err.println("TREE\t" + String.valueOf(planned).replace('\n', ' ')); }
                var low = ProductStatements.lower(q, planned, false, List.of(), new ObjectSites());
                if (Boolean.getBoolean("probe.sql")) { System.err.println("SQL\t" + com.legend.testbackend.TestBackends.platform().dialect().renderStatement(low).sql().replace('\n', ' ').replaceAll(" +", " ")); }
            } catch (Throwable t) {
                System.err.println("ERR\t" + t.getClass().getSimpleName() + ": " + String.valueOf(t.getMessage()).replace('\n', ' '));
            }
        }
    }
}
