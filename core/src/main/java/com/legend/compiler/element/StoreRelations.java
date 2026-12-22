// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler.element;

import com.legend.compiler.ModelBuilder;
import com.legend.error.CompileKind;
import com.legend.error.LegendCompileException;
import com.legend.error.ModelException;
import com.legend.model.DatabaseDefinition;
import com.legend.model.RelationalOperation;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * THE RELATIONS A DATABASE REACHES, COUNTED: its own and those of the databases it includes, each database once. A
 * reference to a name the closure declares more than once names no one relation, and both upstream compilers refuse it
 * (legend-pure's {@code Database.findTable}, legend-engine's {@code HelperRelationalBuilder.findRelation}); a
 * relation declared twice that nothing reads is no error of either.
 */
final class StoreRelations {

    private final ModelBuilder model;
    /** Whether a tabular function is one of the relations counted: legend-engine's rule, legend-pure's names tables and
     *  views alone. */
    private final boolean functions;
    private final Map<String, Map<String, Integer>> closures = new HashMap<>();

    private StoreRelations(ModelBuilder model, boolean functions) {
        this.model = model;
        this.functions = functions;
    }

    /** The refusal of the first reference of {@code db}'s joins and filters to a relation found more than once in the
     *  database it is looked up in, or null. */
    static @com.legend.base.Nullable ModelException foundTwice(ModelBuilder model, DatabaseDefinition db) {
        return new StoreRelations(model, false).foundTwice(db, conditions(db));
    }

    /** The references legend-engine alone refuses: a view's, and any to a tabular function ({@code functions}: whether
     *  the model has one). */
    static @com.legend.base.Nullable ModelException foundTwiceByLegendEngine(ModelBuilder model, DatabaseDefinition db,
            boolean functions) {
        List<RelationalOperation> reads = functions ? conditions(db) : new ArrayList<>();
        for (var v : db.views()) {
            v.columnMappings().forEach(c -> reads.add(c.expression()));
            reads.addAll(v.groupByColumns());
        }
        return new StoreRelations(model, functions).foundTwice(db, reads);
    }

    private static List<RelationalOperation> conditions(DatabaseDefinition db) {
        List<RelationalOperation> ops = new ArrayList<>();
        db.joins().forEach(j -> ops.add(j.operation()));
        db.filters().forEach(f -> ops.add(f.condition()));
        db.multiGrainFilters().forEach(f -> ops.add(f.condition()));
        return ops;
    }

    private @com.legend.base.Nullable ModelException foundTwice(DatabaseDefinition db, List<RelationalOperation> ops) {
        // where the database's own closure declares no relation twice, a reference naming no other finds none twice
        boolean ownTwice = (functions || !db.includes().isEmpty())
                && closure(db.qualifiedName()).values().stream().anyMatch(n -> n > 1);
        for (RelationalOperation op : ops) {
            for (RelationalOperation o : op.descendants()) {
                if (!(o instanceof RelationalOperation.ColumnRef cr) || cr.databaseName() == null && !ownTwice) {
                    continue;
                }
                String target = cr.databaseName() != null ? cr.databaseName() : db.qualifiedName();
                int dot = cr.table().lastIndexOf('.');
                String schema = dot < 0 ? "default" : cr.table().substring(0, dot);
                String table = dot < 0 ? cr.table() : cr.table().substring(dot + 1);
                int found = closure(target).getOrDefault(key(schema, table), 0);
                if (found > 1) {
                    return new ModelException(LegendCompileException.Phase.MODEL,
                            CompileKind.RELATION_FOUND_MORE_THAN_ONCE,
                            List.of(table, String.valueOf(found), schema, target), db.qualifiedName());
                }
            }
        }
        return null;
    }

    /** How many of {@code dbFqn}'s closure declare each relation, by schema and name: the top level once a database,
     *  each schema block once. Counted once a database. */
    private Map<String, Integer> closure(String dbFqn) {
        Map<String, Integer> known = closures.get(dbFqn);
        if (known != null) {
            return known;
        }
        Map<String, Integer> counts = new HashMap<>();
        Set<String> seen = new HashSet<>();
        ArrayDeque<String> todo = new ArrayDeque<>(List.of(dbFqn));
        while (!todo.isEmpty()) {
            String next = todo.removeFirst();
            DatabaseDefinition d = seen.add(next) ? model.findDatabase(next).orElse(null) : null;
            if (d == null) {
                continue;
            }
            Set<String> topLevel = new HashSet<>();
            d.defaultSchemaTables().forEach(t -> topLevel.add(t.name()));
            d.defaultSchemaViews().forEach(v -> topLevel.add(v.name()));
            if (functions) {
                d.defaultSchemaFunctions().forEach(f -> topLevel.add(f.name()));
            }
            topLevel.forEach(name -> counts.merge(key("default", name), 1, Integer::sum));
            for (DatabaseDefinition.SchemaDefinition schema : d.schemas()) {
                Set<String> names = new HashSet<>();
                schema.tables().forEach(t -> names.add(t.name()));
                schema.views().forEach(v -> names.add(v.name()));
                if (functions) {
                    schema.tabularFunctions().forEach(f -> names.add(f.name()));
                }
                names.forEach(name -> counts.merge(key(schema.name(), name), 1, Integer::sum));
            }
            todo.addAll(d.includes());
        }
        closures.put(dbFqn, counts);
        return counts;
    }

    private static String key(String schema, String name) {
        return schema + "\u0000" + name;
    }
}
