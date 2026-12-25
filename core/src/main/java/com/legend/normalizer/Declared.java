// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.normalizer;

import com.legend.base.Nullable;
import com.legend.compiler.ModelBuilder;
import com.legend.model.ClassDefinition;
import com.legend.model.PropertyMapping;
import com.legend.protocol.TypeExpression;

import java.util.List;
import java.util.Objects;

/**
 * What a class declares of the property each of a run of mapping lines names: found once, where the lines' names
 * are first checked, and read by every later step. For each line, the property's declared type (a stored property's,
 * or an association end's), null where the class declares no property of the name; and the stored property of the
 * name, null where there is none.
 */
final class Declared {
    private final ClassDefinition owner;
    private final List<PropertyMapping> lines;
    private final com.legend.protocol.@Nullable TypeExpression[] types;
    private final ClassDefinition.@Nullable PropertyDefinition[] stored;

    private Declared(ClassDefinition owner, List<PropertyMapping> lines,
            com.legend.protocol.@Nullable TypeExpression[] types,
            ClassDefinition.@Nullable PropertyDefinition[] stored) {
        this.owner = owner;
        this.lines = lines;
        this.types = types;
        this.stored = stored;
    }

    /** {@code lines} of a set or a block of {@code owner}, none resolved yet ({@link #resolve}). */
    Declared(ClassDefinition owner, List<PropertyMapping> lines) {
        this(owner, lines, new TypeExpression[lines.size()],
                new ClassDefinition.PropertyDefinition[lines.size()]);
    }

    /** Every line of {@code lines} resolved against {@code owner}. */
    static Declared of(ClassDefinition owner, List<PropertyMapping> lines, ModelBuilder model) {
        Declared declared = new Declared(owner, lines);
        for (int i = 0; i < lines.size(); i++) {
            declared.resolve(i, model);
        }
        return declared;
    }

    /**
     * What {@code owner} declares of {@code lines}, taken from what the class of the set it extends declares of
     * them ({@code parent}): the two sets hold the same lines, and {@code owner} is the parent's class or extends
     * it alone, so each property is the parent's but one {@code owner} declares itself. Null where that does not
     * hold.
     */
    static @Nullable Declared extending(ClassDefinition owner, List<PropertyMapping> lines, Declared parent,
            ModelBuilder model) {
        if (!ResolvedSet.sameLines(lines, parent.lines)) {
            return null;
        }
        if (owner == parent.owner) {
            return new Declared(owner, lines, parent.types, parent.stored);
        }
        if (!model.knowledge().extendsOnly(owner, parent.owner)) {
            return null;
        }
        com.legend.protocol.@Nullable TypeExpression[] types = parent.types;
        ClassDefinition.@Nullable PropertyDefinition[] stored = parent.stored;
        for (int i = 0; i < types.length; i++) {
            String name = lines.get(i).propertyName();
            if (model.knowledge().declaresItself(owner, name)) {
                if (types == parent.types) {
                    types = parent.types.clone();
                    stored = parent.stored.clone();
                }
                types[i] = null;
                stored[i] = null;
                model.knowledge().declared(owner, name, types, stored, i);
            }
        }
        return new Declared(owner, lines, types, stored);
    }

    /** Whether line {@code at}'s property is the one {@code parent}'s class has of the name. */
    boolean inherits(Declared parent, int at) {
        return types[at] == parent.types[at] && stored[at] == parent.stored[at];
    }

    /** What {@code set}'s class declares of its lines: {@code found} where it is of these lines, else found now;
     *  null where the model has no class of the set's. */
    static @Nullable Declared ofSet(com.legend.model.ClassMapping.Relational set, @Nullable Declared found,
            ModelBuilder model) {
        if (found != null && found.lines == set.propertyMappings()) {
            return found;
        }
        java.util.Optional<ClassDefinition> owner = model.knowledge().hierarchyClass(set.className());
        return owner.isPresent() ? of(owner.get(), set.propertyMappings(), model) : null;
    }

    /** Line {@code at}'s property, resolved; its declared type. */
    @Nullable TypeExpression resolve(int at, ModelBuilder model) {
        model.knowledge().declared(owner, lines.get(at).propertyName(), types, stored, at);
        return types[at];
    }

    /** The class whose properties the lines name. */
    ClassDefinition owner() {
        return owner;
    }

    /** The lines these are the declarations of. */
    List<PropertyMapping> lines() {
        return lines;
    }

    /** The declared type of line {@code at}'s property; null where the class declares none of the name. */
    @Nullable TypeExpression type(int at) {
        return types[at];
    }

    /** The stored property line {@code at} names; null where there is none of the name. */
    ClassDefinition.@Nullable PropertyDefinition stored(int at) {
        return stored[at];
    }

    /** Whether {@code other}'s class declares the property of each line as this one's does: the same type, and the
     *  same stored property where it is one. Both are of the same lines. */
    boolean alike(Declared other) {
        if (owner == other.owner || types == other.types && stored == other.stored) {
            return true;
        }
        for (int i = 0; i < types.length; i++) {
            if (!Objects.equals(types[i], other.types[i]) || stored[i] != other.stored[i]) {
                return false;
            }
        }
        return true;
    }

    /** These declarations of the lines {@code kept} alone, {@code read} the lines as they are read. */
    Declared select(int[] kept, List<PropertyMapping> read) {
        com.legend.protocol.@Nullable TypeExpression[] keptTypes = new TypeExpression[kept.length];
        ClassDefinition.@Nullable PropertyDefinition[] keptStored =
                new ClassDefinition.PropertyDefinition[kept.length];
        for (int i = 0; i < kept.length; i++) {
            keptTypes[i] = types[kept[i]];
            keptStored[i] = stored[kept[i]];
        }
        return new Declared(owner, read, keptTypes, keptStored);
    }
}
