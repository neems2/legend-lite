// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0
package com.legend.normalizer;

import com.legend.base.Nullable;
import com.legend.compiler.ModelBuilder;
import com.legend.compiler.RelationalKinds;
import com.legend.model.ClassDefinition;
import com.legend.model.DatabaseDefinition;

/**
 * A set's class and main table as its lines ask about them: what a property is declared as and what kind a column
 * holds. Nearly every line of a set is a property of the set's class read from the set's main table, so the two are
 * found once for the set, where its first line asks; a line of another class (an embedded mapping's) or another
 * table asks the model as before.
 */
final class Declared {

    private final ModelBuilder model;
    private final String classFqn;
    private final @Nullable String db;
    private final String table;
    private @Nullable ClassDefinition owner;
    private boolean ownerAsked;
    private DatabaseDefinition.@Nullable TableDefinition main;
    private boolean mainAsked;

    /** {@code table}: the main table as the set spells it, the spelling a line of it is matched by. */
    Declared(String classFqn, @Nullable String db, String table, ModelBuilder model) {
        this.model = model;
        this.classFqn = classFqn;
        this.db = db;
        this.table = table;
    }

    /** The class {@code fqn} of the model, null where it has none. */
    @Nullable ClassDefinition owner(String fqn) {
        if (!fqn.equals(classFqn)) {
            return MissProbe.knownMiss(model.knowledge().hierarchyClass(fqn));
        }
        if (!ownerAsked) {
            owner = MissProbe.knownMiss(model.knowledge().hierarchyClass(fqn));
            ownerAsked = true;
        }
        return owner;
    }

    /** {@link com.legend.compiler.KnowledgeLayer#columnKind}. */
    @Nullable String columnKind(String db, String table, String column) {
        if (table.equals(this.table) && db.equals(this.db)) {
            if (!mainAsked) {
                main = model.knowledge().table(db, table).orElse(null);
                mainAsked = true;
            }
            DatabaseDefinition.ColumnDefinition held = main == null ? null : model.knowledge().columnOf(main, column);
            if (held != null) {
                return RelationalKinds.pureKindOf(held.dataType());
            }
        }
        return model.knowledge().columnKind(db, table, column);
    }
}
