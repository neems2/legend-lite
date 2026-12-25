// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.resolver;

import com.legend.compiler.element.ModelContext;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedConcatenate;
import com.legend.compiler.spec.typed.TypedDistinct;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedGroupBy;
import com.legend.compiler.spec.typed.TypedNavigate;
import com.legend.compiler.spec.typed.TypedSort;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedTableReference;
import com.legend.error.LakehouseFeature;
import com.legend.error.MappingResolutionException;
import com.legend.error.NotImplementedException;
import com.legend.model.ClassMapping;

import java.util.ArrayList;
import java.util.List;

/**
 * A class's rows that are an append-only dataset's, read from a history target: every arrival of a row is kept there,
 * so two rows are told apart by the dataset's key and the batch each came in. What tells them apart (an object's
 * identity, and a read that joins an object back to its own row) is answered only where its key is known to: it has the
 * batch and the rows carry it, or the mapping makes its rows one for each value of columns of the key. Any other would
 * take two arrivals for one object, and is refused by name, here alone.
 */
final class AppendedRows {

    private AppendedRows() {
    }

    /** Refuses what tells {@code cs}'s rows apart by the columns {@code key}, where a history target keeps them and those
     *  columns are not known to: {@code key} is null or empty where none were found. */
    static void toldApartBy(ClassSource cs, @com.legend.base.Nullable List<String> key, ModelContext ctx) {
        RuntimeException unknown = unknown(cs, key, ctx);
        if (unknown != null) {
            throw unknown;
        }
    }

    /** Why the columns {@code key} are not known to tell {@code cs}'s rows apart: the refusal {@link #toldApartBy} throws.
     *  Null where they are, and of a class whose rows are not kept so. */
    static @com.legend.base.Nullable RuntimeException unknown(ClassSource cs,
            @com.legend.base.Nullable List<String> key, ModelContext ctx) {
        List<String> by = key == null ? List.of() : key;
        List<TypedTableReference> tables = new ArrayList<>();
        startingFrom(cs.pipeline(), tables);
        for (TypedTableReference table : tables) {
            String arrival = ctx.arrivalOfAppended(table.connectedStore(), table.table()).orElse(null);
            if (arrival == null || by.contains(arrival) && carries(cs.rowType(), arrival)
                    || onePerValueOf(cs.pipeline(), by)) {
                continue;
            }
            String read = "the class " + cs.classFqn() + " is read through the mapping " + cs.mappingFqn() + " from the"
                    + " table " + table.table() + " of " + table.store() + ", an append-only dataset's, where every"
                    + " arrival of a row is kept. Its objects are told apart (by their identity, and by a filter or a"
                    + " total over a property that reads the object's own values) by the dataset's key and the batch a"
                    + " row came in";
            // a declared key would be the class's, with the batch, only where the mapping reads its rows as the table's
            if (ctx.findTableDefinition(table.store(), table.table()).orElseThrow().columns().stream()
                    .noneMatch(c -> c.primaryKey()) && carries(cs.rowType(), arrival)
                    && RelationalRootForm.namedByItsMapping(cs.classFqn(), cs.mappingFqn(), ctx).isEmpty()) {
                return new MappingResolutionException(read + ". The dataset declares no key: declare it (pk=[ ... ])",
                        cs.classFqn());
            }
            return new NotImplementedException(LakehouseFeature.READS, read + ", which this mapping's rows are not known"
                    + " to be told apart by (it names a key without the dataset's, is a union of sets, has rows that are"
                    + " not the table's own, or substitutes the table's store): not built for such a mapping yet");
        }
        return null;
    }

    /** What {@code cs}'s key binds the batch its rows came in as, where that is of its key: a history target keeps
     *  every arrival of an append-only dataset's row, and an arrival is an object. Null of any other class. */
    static @com.legend.base.Nullable String arrivalBinding(ClassSource cs, ModelContext ctx) {
        List<TypedTableReference> tables = new ArrayList<>();
        startingFrom(cs.pipeline(), tables);
        return tables.stream().flatMap(t -> ctx.arrivalOfAppended(t.connectedStore(), t.table()).stream())
                .map(ClassMapping::primaryKeyBinding).filter(cs.bindings()::containsKey).findFirst().orElse(null);
    }

    static boolean carries(Type.RelationType row, String column) {
        return row.columns().stream().anyMatch(c -> RelationalRootForm.stripQ(c.name()).equals(column));
    }

    /** The tables a pipeline's rows start from: the first source of each step, each side of a union. */
    static void startingFrom(TypedSpec n, List<TypedTableReference> out) {
        if (n instanceof TypedTableReference table) {
            out.add(table);
        } else if (n instanceof TypedConcatenate union) {
            startingFrom(union.left(), out);
            startingFrom(union.right(), out);
        } else if (!n.children().isEmpty()) {
            startingFrom(n.children().get(0), out);
        }
    }

    /** Whether {@code n} makes its rows one for each value of columns that are all among {@code key}: its own
     *  {@code distinct} or grouping, under steps that keep each row as it is. */
    private static boolean onePerValueOf(TypedSpec n, List<String> key) {
        return switch (n) {
            case TypedFilter kept -> onePerValueOf(kept.source(), key);
            case TypedSort sorted -> onePerValueOf(sorted.source(), key);
            case TypedNavigate reached -> onePerValueOf(reached.source(), key);
            // a property that is another class's objects is no value of the row: it is reached from the row's own
            case TypedDistinct distinct -> among(Type.requireRelationSchema(distinct.info().type()).columns().stream()
                    .filter(c -> Type.asClassType(c.type()) == null).map(Type.Column::name).toList(), key);
            case TypedGroupBy grouped -> among(grouped.keys().stream().map(TypedGroupBy.GroupKey::column).toList(), key);
            default -> false;
        };
    }

    private static boolean among(List<String> columns, List<String> key) {
        return !columns.isEmpty() && bare(key).containsAll(bare(columns));
    }

    private static List<String> bare(List<String> columns) {
        return columns.stream().map(RelationalRootForm::stripQ).toList();
    }
}
