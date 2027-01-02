package com.legend.lowering;

import com.legend.Compiler; import com.legend.compiler.element.ModelContext;
import java.nio.file.*; import java.util.*;

/** TdsProbe <model.pure> <queries.tsv: name \t - \t query>: each table query lowered once, with no runtime. */
public class TdsProbe {
    public static void main(String[] a) throws Exception {
        ModelContext ctx = Compiler.compileModel(Files.readString(Path.of(a[0])));
        var dialect = com.legend.testbackend.TestBackends.platform().dialect();
        for (String l : Files.readAllLines(Path.of(a[1]))) {
            String[] p = l.split("\t", 3);
            System.err.println("Q\t" + p[0] + "\t" + p[2]);
            try {
                String text = p[2].replace("\\n", "\n");
                var tq = Compiler.query(ctx, text.startsWith("|") ? text : "|" + text);
                List<com.legend.compiler.spec.typed.TypedSpec> body = text.contains("let ") ? List.copyOf(new com.legend.compiler.spec.UserCallInliner(tq.specs()).inlineBody(new ArrayList<>(tq.body()))) : List.of(tq.expression());
                var low = new Lowerer(PlatformRegistrations.catalogTable()).withTarget(dialect::facts).lower(body);
                if (Boolean.getBoolean("probe.sql")) { System.err.println("SQL\t" + dialect.renderStatement(low).sql().replace('\n', ' ').replaceAll(" +", " ")); }
            } catch (Throwable t) {
                System.err.println("ERR\t" + t.getClass().getSimpleName() + ": " + String.valueOf(t.getMessage()).replace('\n', ' '));
            }
        }
    }
}
