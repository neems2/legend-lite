// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.resolver;

import com.legend.compiler.element.ModelContext;
import com.legend.compiler.spec.typed.TypedConcatenate;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedTableReference;
import com.legend.error.LakehouseFeature;
import com.legend.error.MappingResolutionException;
import com.legend.error.NotImplementedException;

import java.util.ArrayList;
import java.util.List;

/**
 * A class's rows that are an append-only dataset's, read from a history target: every arrival of a row is kept there,
 * so two rows are told apart by the dataset's key and the batch each came in. A read that tells them apart by a key
 * without the batch would take two arrivals for one row, and is refused by name.
 */
final class AppendedRows {

    private AppendedRows() {
    }

    /** Refuses a read that tells {@code cs}'s rows apart by {@code key} where a history target keeps them and the key,
     *  or the row, has not the batch a row came in. */
    static void toldApartBy(ClassSource cs, List<String> key, ModelContext ctx) {
        List<TypedTableReference> tables = new ArrayList<>();
        startingFrom(cs.pipeline(), tables);
        for (TypedTableReference table : tables) {
            String arrival = ctx.arrivalOfAppended(table.store(), table.table()).orElse(null);
            if (arrival == null || key.contains(arrival)
                    && cs.rowType().columns().stream().anyMatch(c -> c.name().equals(arrival))) {
                continue;
            }
            String read = "the class " + cs.classFqn() + " is read through the mapping " + cs.mappingFqn() + " from the"
                    + " table " + table.table() + " of " + table.store() + ", an append-only dataset's, where every"
                    + " arrival of a row is kept: a filter or a total over one of its properties that reads its own"
                    + " values tells its rows apart, by the dataset's key and the batch a row came in";
            if (ctx.findTableDefinition(table.store(), table.table()).orElseThrow().columns().stream()
                    .noneMatch(c -> c.primaryKey())) {
                throw new MappingResolutionException(read + ". The dataset declares no key: declare it (pk=[ ... ])",
                        cs.classFqn());
            }
            throw new NotImplementedException(LakehouseFeature.READS, read + ", which this mapping's rows do not carry"
                    + " (it names a key of its own, is a union of sets, or keeps the table's declared columns alone):"
                    + " not built for such a mapping yet");
        }
    }

    /** The tables a pipeline's rows start from: the first source of each step, each side of a union. */
    private static void startingFrom(TypedSpec n, List<TypedTableReference> out) {
        if (n instanceof TypedTableReference table) {
            out.add(table);
        } else if (n instanceof TypedConcatenate union) {
            startingFrom(union.left(), out);
            startingFrom(union.right(), out);
        } else if (!n.children().isEmpty()) {
            startingFrom(n.children().get(0), out);
        }
    }
}
