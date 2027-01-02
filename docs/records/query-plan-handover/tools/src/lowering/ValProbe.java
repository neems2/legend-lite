package com.legend.lowering;

import com.legend.Compiler; import com.legend.compiler.element.ModelContext;
import com.legend.compiler.spec.typed.*; import com.legend.compiler.element.type.Type; import com.legend.sql.OutputCol;
import java.nio.file.*; import java.util.*;

/** ValProbe <model.pure> <queries.tsv>: as TdsProbe, T_PERSON's read swapped (-Dprobe.swap=held|deployed) for a held table or a deployed read. */
public class ValProbe {
    static TypedSpec VALUE; static final String SWAP = System.getProperty("probe.swap", "");
    static TypedSpec swap(TypedSpec s) {
        if (s instanceof TypedTableReference t && t.table().equals("T_PERSON")) {
            Type.RelationType rows = Type.schemaView(t.info().type());
            List<OutputCol> cols = new ArrayList<>();
            for (var c : rows.columns()) { cols.add(new OutputCol(c.name(), PureSql.type(c.type()), true, OutputCol.Origin.PHYSICAL)); }
            return SWAP.equals("held") ? new TypedHeldTable("kept_person", cols, t.info())
                    : new TypedDeployedRead("ap.people", "dep", "sch", "people", false, false, List.of(com.legend.sql.SqlType.Scalar.BIGINT), List.of(VALUE), cols, t.info());
        }
        return s.mapChildren(ValProbe::swap);
    }
    static TypedSpec inner(TypedSpec s) {
        if (s instanceof TypedTableReference t && t.table().equals("T_PERSON")) {
            Type.RelationType rows = Type.schemaView(t.info().type());
            List<OutputCol> cols = new ArrayList<>();
            for (var c : rows.columns()) { cols.add(new OutputCol(c.name(), PureSql.type(c.type()), true, OutputCol.Origin.PHYSICAL)); }
            return new TypedDeployedRead("ap.inner", "dep", "sch", "inner", false, false, List.of(), List.of(), cols, t.info());
        }
        return s.mapChildren(ValProbe::inner);
    }
    public static void main(String[] a) throws Exception {
        ModelContext ctx = Compiler.compileModel(Files.readString(Path.of(a[0])));
        VALUE = Compiler.query(ctx, "|" + System.getProperty("probe.value")).expression(); if (Boolean.getBoolean("probe.inner")) { VALUE = inner(VALUE); } var dialect = com.legend.testbackend.TestBackends.platform().dialect();
        for (String l : Files.readAllLines(Path.of(a[1]))) {
            String[] p = l.split("\t", 3);
            System.err.println("Q\t" + p[0] + "\t" + p[2]);
            try {
                String text = p[2].replace("\\n", "\n");
                var tq = Compiler.query(ctx, text.startsWith("|") ? text : "|" + text);
                List<TypedSpec> body = text.contains("let ") ? List.copyOf(new com.legend.compiler.spec.UserCallInliner(tq.specs()).inlineBody(new ArrayList<>(tq.body()))) : List.of(tq.expression());
                if (!SWAP.isEmpty()) { List<TypedSpec> swapped = new ArrayList<>(); for (TypedSpec b : body) { swapped.add(swap(b)); } body = swapped; }
                var low = new Lowerer(PlatformRegistrations.catalogTable()).withTarget(dialect::facts).lower(body);
                if (Boolean.getBoolean("probe.sql")) {
                    String rec = String.valueOf(low);
                    if (Boolean.getBoolean("probe.full")) { System.err.println("SQL\t" + rec.replace('\n', ' ')); }
                    else { java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-1"); System.err.println("SQL\t" + java.util.HexFormat.of().formatHex(md.digest(rec.getBytes(java.nio.charset.StandardCharsets.UTF_8))) + ":" + rec.length()); }
                }
            } catch (Throwable t) {
                System.err.println("ERR\t" + t.getClass().getSimpleName() + ": " + String.valueOf(t.getMessage()).replace('\n', ' '));
            }
        }
    }
}
