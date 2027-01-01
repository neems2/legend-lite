// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

import com.legend.compiler.element.type.Type;
import com.legend.sql.OutputCol;
import com.legend.sql.SqlAgg;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlFn;
import com.legend.sql.SqlSelect;

import java.util.List;

/**
 * The graph envelope's building blocks: its type names, its null-stripping object, its object reference. (Its
 * scalar-position fold to one string by legend-engine's JsonBuilder cardinality rule moved to the edge 2026-11-18,
 * edge.EdgeLoweringForms.oneBare, the orchestrator's ruling on L6, and out of SQL 2026-12-02, the executeValues spike:
 * printed in Java at the edge, compat.PrintedSides.oneBare; lite's own serialize results stay arrays, the user's
 * ruling of 2026-11-03.)
 */
final class SnapshotEnvelope {

    private SnapshotEnvelope() {
    }

    /** Simple type name; the FQN when fullyQualifiedTypePath is set. */
    static String typeName(String classFqn, boolean fq) {
        int cut = classFqn.lastIndexOf("::");
        return fq || cut < 0 ? classFqn : classFqn.substring(cut + 2);
    }

    /** {@code pairs}, an object's of {@code g}, its class's name first where the fetch asks for one. */
    static java.util.List<SqlExpr> typed(com.legend.compiler.spec.typed.TypedSerializeGraph g,
            java.util.List<SqlExpr> pairs) {
        if (g.typeKeyName() == null || g.classFqn() == null || g.bareValue()) {
            return pairs;
        }
        java.util.List<SqlExpr> out = new java.util.ArrayList<>();
        out.add(new SqlExpr.StringLit(g.typeKeyName()));
        out.add(new SqlExpr.StringLit(typeName(g.classFqn(), g.fqTypePath())));
        out.addAll(pairs);
        return out;
    }

    // (foldedAggregate: gone 2026-11-18, L-A.foldedAggregate -- VerdictSql.graphCount reads a value's own structure,
    // never the edge's fold)

    // (fold: moved to edge.EdgeLoweringForms.oneBare 2026-11-18, the orchestrator's ruling on L6 -- legend-engine's
    // JsonBuilder cardinality rule is the edge's; printed in Java there since census C12c, 2026-12-03,
    // compat.PrintedSides.oneBare)

    /** An object of {@code g}'s from its {@code pairs}, a key and its value each. Under a remove option it is a JSON
     * merge patch (RFC 7386), which adds each key of a value in the order given and takes a key of none out. */
    static SqlExpr object(com.legend.compiler.spec.typed.TypedSerializeGraph g, java.util.List<SqlExpr> pairs) {
        return object(g, pairs, null);
    }

    /** {@link #object(com.legend.compiler.spec.typed.TypedSerializeGraph, java.util.List)} of an object of the
     *  subtype {@code of}, whose own keys {@code pairs} holds after its class's. */
    static SqlExpr object(com.legend.compiler.spec.typed.TypedSerializeGraph g, java.util.List<SqlExpr> pairs,
            com.legend.compiler.spec.typed.TypedSerializeGraph.@com.legend.base.Nullable SubTypePatch of) {
        if (!g.removeNullKeys() && !g.removeEmptySets()) {
            return new SqlExpr.JsonObject(pairs);
        }
        java.util.Set<String> lists = new java.util.HashSet<>();
        if (g.removeEmptySets()) {
            lists(g.leaves(), g.nested(), lists);
            if (of != null) {
                lists(of.leaves(), of.children(), lists);
            }
        }
        java.util.List<SqlExpr> pieces = new java.util.ArrayList<>(pairs.size() / 2 + 1);
        // a patch cannot add a key of no value: where those stay, the object is whole and only its lists are patched
        pieces.add(new SqlExpr.JsonObject(g.removeNullKeys() ? java.util.List.of() : pairs));
        for (int i = 0; i < pairs.size(); i += 2) {
            SqlExpr k = pairs.get(i);
            SqlExpr v = pairs.get(i + 1);
            boolean list = k instanceof SqlExpr.StringLit sl && lists.contains(sl.value());
            if (g.removeNullKeys()) {
                pieces.add(new SqlExpr.JsonObject(
                        java.util.List.of(k, list ? whereOfNothing(v, new SqlExpr.NullLit(), v) : v)));
            } else if (list) {
                pieces.add(whereOfNothing(v, new SqlExpr.JsonObject(java.util.List.of(k, new SqlExpr.NullLit())),
                        new SqlExpr.JsonObject(java.util.List.of())));
            }
        }
        return pieces.size() == 1 ? pieces.get(0) : new SqlExpr.Call(com.legend.sql.SqlFn.JSON_MERGE_PATCH, pieces);
    }

    /** The names of the {@code leaves} and of the {@code children} that are lists, into {@code names}. */
    private static void lists(java.util.List<com.legend.compiler.spec.typed.TypedFuncCol> leaves,
            java.util.List<com.legend.compiler.spec.typed.TypedSerializeGraph.Child> children,
            java.util.Set<String> names) {
        leaves.stream().filter(l -> l.fn().functionType().result().multiplicity().isMany())
                .forEach(l -> names.add(l.name()));
        children.stream().filter(c -> c.node().arrayWrap()).forEach(c -> names.add(c.property()));
    }

    /** {@code then} where {@code list} holds no item, {@code otherwise} where it holds one. */
    private static SqlExpr whereOfNothing(SqlExpr list, SqlExpr then, SqlExpr otherwise) {
        return new SqlExpr.Case(java.util.List.of(new SqlExpr.Case.When(
                SqlExpr.Call.of(com.legend.sql.SqlFn.EQUAL,
                        new SqlExpr.Cast(list, com.legend.sql.SqlType.Scalar.VARCHAR, SqlExpr.Reason.CARRIER),
                        new SqlExpr.StringLit("[]")),
                then)), otherwise, SqlExpr.Reason.CARRIER);
    }

    /** The ASOR objectReference wrap (Lowerer.serializeGraph): the
     * per-row pk json appends to the resolver-built static prefix and
     * base64-encodes IN SQL (padding stripped). Loud where the row shows
     * no primary key, never a silent partial reference. */
    static SqlExpr asorWrap(
            com.legend.compiler.spec.typed.TypedSerializeGraph.ObjectReference reference,
            String connection,
            SqlExpr obj,
            java.util.function.Function<com.legend.compiler.spec.typed
                    .TypedFuncCol, SqlExpr> scalar) {
        java.util.List<SqlExpr> parts = new java.util.ArrayList<>();
        parts.add(new SqlExpr.StringLit("{"));
        int i = 0;
        for (var k : reference.primaryKey()) {
            // STRING pks json-quote; numerics stay bare ({"pk$_0":"A"})
            boolean strPk = k.fn() instanceof
                    com.legend.compiler.spec.typed.TypedLambda kl
                    && !kl.body().isEmpty()
                    && kl.body().get(kl.body().size() - 1).info().type()
                            == com.legend.compiler.element.type
                                    .Type.Primitive.STRING;
            parts.add(new SqlExpr.StringLit(
                    (i > 0 ? "," : "") + "\"pk$_" + i + "\":"
                            + (strPk ? "\"" : "")));
            parts.add(new SqlExpr.Cast(scalar.apply(k),
                    com.legend.sql.SqlType.Scalar.VARCHAR, SqlExpr.Reason.CARRIER));
            if (strPk) {
                parts.add(new SqlExpr.StringLit("\""));
            }
            i++;
        }
        if (i == 0) {
            throw new IllegalStateException("an object reference names its object by the row's primary key, and the"
                    + " fetched rows show none");
        }
        parts.add(new SqlExpr.StringLit("}"));
        SqlExpr pkJson = new SqlExpr.Call(com.legend.sql.SqlFn.CONCAT, parts);
        SqlExpr full = new SqlExpr.Call(com.legend.sql.SqlFn.CONCAT,
                java.util.List.of(
                        // the head, then the connection segment, the door's connection data (the audit's J12;
                        // census C12d)
                        new SqlExpr.StringLit(reference.prefix() + String.format(java.util.Locale.ROOT,
                                "%0" + com.legend.model.AsorRef.SEG_LEN_WIDTH + "d:%s:", connection.length(),
                                connection)),
                        SqlExpr.Call.of(com.legend.sql.SqlFn.LPAD,
                                new SqlExpr.Cast(
                                        SqlExpr.Call.of(com.legend.sql
                                                .SqlFn.LENGTH, pkJson),
                                        com.legend.sql.SqlType.Scalar.VARCHAR, SqlExpr.Reason.CARRIER),
                                new SqlExpr.IntLit(
                                com.legend.model.AsorRef.SEG_LEN_WIDTH),
                                new SqlExpr.StringLit("0")),
                        new SqlExpr.StringLit(":"), pkJson));
        SqlExpr asor = new SqlExpr.Call(com.legend.sql.SqlFn.CONCAT,
                java.util.List.of(
                        new SqlExpr.StringLit(
                                com.legend.model.AsorRef.MARKER),
                        SqlExpr.Call.of(com.legend.sql.SqlFn.RTRIM,
                                SqlExpr.Call.of(com.legend.sql.SqlFn
                                        .ENCODE_BASE64, full),
                                new SqlExpr.StringLit("="))));
        return new SqlExpr.JsonObject(java.util.List.of(
                new SqlExpr.StringLit("objectReference"), asor,
                new SqlExpr.StringLit("value"), obj));
    }
}
