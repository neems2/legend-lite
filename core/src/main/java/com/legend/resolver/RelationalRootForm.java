// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.resolver;

import com.legend.compiler.element.ModelContext;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedTableReference;
import com.legend.model.MappingDefinition;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The PRIMARY-KEY RULE of a class root, legend-engine's resolvePrimaryKey order: the mapping's declared
 * {@code ~primaryKey} columns first, the root table's PRIMARY KEY flags only when the mapping declares none (audit 19:
 * the mapping's declared keys come FIRST). The product resolver's key rule on executed paths: an object reference's
 * keys and its decode, a class source's keys and a correlated subselect's.
 *
 * <p>Its flat relational form of a bare class root ({@code apply}, the SELECT legend-engine assembles objects from:
 * {@code pk_0}.. plus the property leaves), which only legend-engine's {@code toSQLString} text read, was deleted with
 * that text (A2 of the compatibility program, 2026-11-19, CP-4: upstream's SQL text is never promised).
 */
public final class RelationalRootForm {

    private RelationalRootForm() {
    }

    /** The primary key columns of {@code classFqn}'s rows, {@code source} its relation; none where neither declares one. */
    static List<String> primaryKeyColumns(@com.legend.base.Nullable String classFqn, TypedSpec source,
            @com.legend.base.Nullable String mappingFqn, ModelContext ctx) {
        return keyOf(namedByItsMapping(classFqn, mappingFqn, ctx), source, ctx);
    }

    /** The key of the rows {@code source}: {@code named}, what their mapping names, else their main table's. An appended
     *  table as a history target keeps it holds a key of the dataset's once for each batch that brought it, so there a
     *  key that has the dataset's whole one tells the rows apart with the batch each came in, which it then has too,
     *  where the rows carry it. */
    static List<String> keyOf(List<String> named, TypedSpec source, ModelContext ctx) {
        TypedSpec cur = source;
        TypedTableReference tref = null;
        while (tref == null) {
            if (cur instanceof TypedTableReference tr) {
                tref = tr;
            } else if (cur.children().isEmpty()) {
                return named;
            } else {
                cur = cur.children().get(0);
            }
        }
        String arrival = ctx.arrivalOfAppended(tref.store(), tref.table()).orElse(null);
        if (!named.isEmpty() && arrival == null) {
            return named;
        }
        List<String> declared = new ArrayList<>();
        ctx.findTableDefinition(tref.store(), tref.table()).ifPresent(td -> td.columns().stream()
                .filter(c -> c.primaryKey()).forEach(c -> declared.add(c.name())));
        List<String> key = named.isEmpty() ? declared : new ArrayList<>(named);
        var row = com.legend.compiler.element.type.Type.relationSchema(source.info().type());
        if (arrival != null && tref.key().contains(arrival) && row != null && AppendedRows.carries(row, arrival)
                && key.stream().map(RelationalRootForm::stripQ).toList().containsAll(declared)) {
            key.add(arrival);
        }
        return key;
    }

    /** The columns {@code classFqn}'s mapping names as its key ({@code ~primaryKey}); none where it names none. */
    private static List<String> namedByItsMapping(@com.legend.base.Nullable String classFqn,
            @com.legend.base.Nullable String mappingFqn, ModelContext ctx) {
        if (mappingFqn == null || classFqn == null) {
            return List.of();
        }
        var mapping = ctx.findMapping(mappingFqn).orElse(null);
        if (mapping == null) {
            return List.of();
        }
        // through the INCLUDES (own first): a class bound by an
        // included mapping declares its ~primaryKey there, and this
        // walked the queried mapping's own bindings only — the
        // fourth "find the binding" rule of audit 2026-09-15 P2-3
        for (MappingDefinition.ClassBinding cb
                : com.legend.compiler.element.MappingIncludes.ofClass(ctx, mapping, classFqn)) {
            if (!cb.primaryKeyColumns().isEmpty()) {
                return dedup(cb.primaryKeyColumns());
            }
        }
        return List.of();
    }

    /** Quote-bearing row columns match their bare store pk spelling. */
    static String stripQ(String n) {
        return n.length() > 1 && n.startsWith("\"") && n.endsWith("\"")
                ? n.substring(1, n.length() - 1) : n;
    }

    private static List<String> dedup(List<String> names) {
        Set<String> seen = new LinkedHashSet<>(names);
        return new ArrayList<>(seen);
    }
}
