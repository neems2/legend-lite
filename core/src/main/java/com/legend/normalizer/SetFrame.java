// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0
package com.legend.normalizer;

import com.legend.base.Nullable;
import com.legend.compiler.ModelBuilder;
import com.legend.error.ModelException;
import com.legend.model.ClassMapping;
import com.legend.model.FilterMapping;
import com.legend.model.LegacyMappingDefinition;

/**
 * What the load step finds of a relational set before it resolves its lines: the table its rows are read from, the
 * one it writes or the one its lines' columns name, and the chain of a filter it reads through joins. Found once
 * for each relational set of the mapping's view and kept whether or not the set's rules hold: the set's check, its
 * resolution and legend-pure's structure rules all read it. {@code refusal}: why the columns of a set that writes
 * no main table name none.
 */
record SetFrame(LegacyMappingDefinition.@Nullable TableReference main, @Nullable ModelException refusal,
        ResolvedSet.@Nullable Chain throughFilter) {

    static SetFrame of(ClassMapping.Relational set, ResolvedMapping md, ModelBuilder model) {
        LegacyMappingDefinition.TableReference main = set.mainTable();
        ModelException refusal = null;
        if (main == null) {
            MappingNormalizer.Inferred columns = MappingNormalizer.mainTableByColumns(set, model);
            main = columns.table();
            refusal = columns.refusal();
        }
        return new SetFrame(main, refusal, through(set, main == null ? null : main.database(), md, model));
    }

    /** The chain of the filter {@code set} reads through joins, a hop that names no database read in the filter's,
     *  else in {@code mainDb}; null for a set with no such filter. */
    static ResolvedSet.@Nullable Chain through(ClassMapping.Relational set, @Nullable String mainDb,
            ResolvedMapping md, ModelBuilder model) {
        return set.filter() instanceof FilterMapping.JoinMediated jm
                ? ResolvedSet.chain(jm.joins(), jm.sourceDb(), null, mainDb, model, md) : null;
    }

    /** The set's main table, null where it has none; the refusal raised. */
    LegacyMappingDefinition.@Nullable TableReference named() {
        if (refusal != null) {
            throw refusal;
        }
        return main;
    }
}
