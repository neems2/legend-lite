// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0
package com.legend.compiler.element;

import com.legend.model.MappingDefinition;
import com.legend.model.MappingDefinition.ClassBinding;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A MAPPING WITH THE MAPPINGS IT INCLUDES, by name, and for each class and each association the mappings of them that
 * map it: worked out the first time a model is asked for a mapping's and kept with the model
 * ({@link ModelContext#derived}), which does not change. It is read from each mapping's record where the mapping
 * waits for its expansion ({@link com.legend.model.MappingExpansion}) and from its binding table where it is
 * expanded, and expands none: a lookup expands the mappings that map what it asks for, and walks no include.
 *
 * <p>The order is {@link MappingDefinition#withIncludes}'s, the one walk: the mapping first, then its includes depth
 * first, each once. It is an enumeration, never the rule that picks a class's set
 * ({@code ClassSources.findBinding}).
 */
public final class MappingIncludes {

    private final Map<String, Closed> byMapping = new ConcurrentHashMap<>();

    private MappingIncludes() {
    }

    /** A mapping's closure by name: what each mapping's record says it maps, so a lookup by class or by association
     *  expands only the mappings that map it. */
    private static final class Closed {
        final MappingDefinition root;
        final List<String> names;
        final Map<String, List<String>> mappingsByClass;
        final Map<String, List<String>> mappingsByAssociation;
        final Map<String, List<String>> includesByMapping;
        final boolean unresolved;
        final Map<String, List<ClassBinding>> byClass = new ConcurrentHashMap<>();
        volatile @com.legend.base.Nullable List<MappingDefinition> mappings;
        volatile @com.legend.base.Nullable List<ClassBinding> bindings;

        Closed(MappingDefinition root, List<String> names, Map<String, List<String>> mappingsByClass,
                Map<String, List<String>> mappingsByAssociation, Map<String, List<String>> includesByMapping,
                boolean unresolved) {
            this.includesByMapping = includesByMapping;
            this.unresolved = unresolved;
            this.root = root;
            this.names = names;
            this.mappingsByClass = mappingsByClass;
            this.mappingsByAssociation = mappingsByAssociation;
        }
    }

    /** Every class binding of {@code mapping} and its includes, each mapping's in its declaration order. */
    public static List<ClassBinding> bindings(ModelContext ctx, MappingDefinition mapping) {
        Closed c = closed(ctx, mapping);
        List<ClassBinding> all = c.bindings;
        if (all == null) {
            List<ClassBinding> out = new ArrayList<>();
            for (MappingDefinition m : mappings(ctx, c)) {
                out.addAll(m.classBindings());
            }
            all = List.copyOf(out);
            c.bindings = all;
        }
        return all;
    }

    private static List<MappingDefinition> mappings(ModelContext ctx, Closed c) {
        List<MappingDefinition> all = c.mappings;
        if (all == null) {
            List<MappingDefinition> out = new ArrayList<>();
            for (String name : c.names) {
                out.add(ctx.findMapping(name).orElseThrow());
            }
            all = List.copyOf(out);
            c.mappings = all;
        }
        return all;
    }

    /** {@code classFqn}'s bindings in {@code mapping} and its includes; empty when none. */
    public static List<ClassBinding> ofClass(ModelContext ctx, MappingDefinition mapping, String classFqn) {
        Closed c = closed(ctx, mapping);
        List<ClassBinding> hit = c.byClass.get(classFqn);
        if (hit == null) {
            List<String> names = c.mappingsByClass.get(classFqn);
            if (names == null) {
                return List.of();
            }
            List<ClassBinding> out = new ArrayList<>();
            for (String name : names) {
                out.addAll(ctx.findMapping(name).orElseThrow().bindings().ofClass(classFqn));
            }
            hit = List.copyOf(out);
            c.byClass.put(classFqn, hit);
        }
        return hit;
    }

    /** The mappings of {@code mapping}'s closure that map {@code classFqn}, by name, in the closure's order. */
    public static List<String> mappingsOfClass(ModelContext ctx, MappingDefinition mapping, String classFqn) {
        List<String> names = closed(ctx, mapping).mappingsByClass.get(classFqn);
        return names == null ? List.of() : names;
    }

    /** The mappings of {@code mapping}'s closure that map the association {@code associationFqn}, by name, in the
     *  closure's order. */
    public static List<String> mappingsOfAssociation(ModelContext ctx, MappingDefinition mapping,
            String associationFqn) {
        List<String> names = closed(ctx, mapping).mappingsByAssociation.get(associationFqn);
        return names == null ? List.of() : names;
    }

    /** Whether a mapping of {@code mapping}'s closure includes a mapping the model does not hold: what that mapping
     *  maps is unknown, so a rule that picks a class's set walks the includes and refuses at it. */
    public static boolean hasUnresolvedInclude(ModelContext ctx, MappingDefinition mapping) {
        return closed(ctx, mapping).unresolved;
    }

    /** The mappings that {@code name}, a mapping of {@code mapping}'s closure, includes, by name, as written: one
     *  the model does not hold among them. */
    public static List<String> includesOf(ModelContext ctx, MappingDefinition mapping, String name) {
        List<String> included = closed(ctx, mapping).includesByMapping.get(name);
        return included == null ? List.of() : included;
    }

    /** The bindings of any class in {@code classes}: each mapping's in its declaration order. */
    public static List<ClassBinding> ofClasses(ModelContext ctx, MappingDefinition mapping,
            Collection<String> classes) {
        if (classes.isEmpty()) {
            return List.of();
        }
        Closed c = closed(ctx, mapping);
        java.util.Set<String> mapsIt = new java.util.HashSet<>();
        for (String cls : classes) {
            List<String> names = c.mappingsByClass.get(cls);
            if (names != null) {
                mapsIt.addAll(names);
            }
        }
        List<ClassBinding> out = new ArrayList<>();
        for (String name : c.names) {
            if (mapsIt.contains(name)) {
                out.addAll(ctx.findMapping(name).orElseThrow().bindings().ofClasses(classes));
            }
        }
        return out;
    }

    private static Closed closed(ModelContext ctx, MappingDefinition mapping) {
        Map<String, Closed> kept = ctx.derived(MappingIncludes.class, c -> new MappingIncludes()).byMapping;
        Closed hit = kept.get(mapping.qualifiedName());
        if (hit != null && hit.root == mapping) {
            return hit;
        }
        List<String> names = new ArrayList<>();
        Map<String, List<String>> byClass = new HashMap<>();
        Map<String, List<String>> byAssociation = new HashMap<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        seen.add(mapping.qualifiedName());
        Map<String, List<String>> includes = new HashMap<>();
        boolean[] unresolved = {false};
        collect(ctx, mapping.qualifiedName(), names, byClass, byAssociation, includes, unresolved, seen);
        Closed closed = new Closed(mapping, List.copyOf(names), byClass, byAssociation, includes, unresolved[0]);
        kept.put(mapping.qualifiedName(), closed);
        return closed;
    }

    /** {@link MappingDefinition#withIncludes}'s walk over names: the mapping, then its includes depth first. */
    private static void collect(ModelContext ctx, String name, List<String> names, Map<String, List<String>> byClass,
            Map<String, List<String>> byAssociation, Map<String, List<String>> includesByMapping,
            boolean[] unresolved, java.util.Set<String> seen) {
        names.add(name);
        com.legend.model.MappingExpansion waiting = ctx.unexpandedMapping(name);
        List<com.legend.model.MappingInclude> includes;
        java.util.Set<String> classes = new java.util.LinkedHashSet<>();
        java.util.Set<String> associations = new java.util.LinkedHashSet<>();
        if (waiting != null) {
            includes = waiting.includes();
            classes.addAll(waiting.boundClasses());
            associations.addAll(waiting.mappedAssociations());
        } else {
            MappingDefinition md = ctx.findMapping(name).orElseThrow();
            includes = md.includes();
            for (ClassBinding cb : md.classBindings()) {
                classes.add(cb.classFqn());
            }
            for (MappingDefinition.AssociationBinding ab : md.associationBindings()) {
                associations.add(ab.associationFqn());
            }
        }
        for (String c : classes) {
            byClass.computeIfAbsent(c, k -> new ArrayList<>()).add(name);
        }
        for (String a : associations) {
            byAssociation.computeIfAbsent(a, k -> new ArrayList<>()).add(name);
        }
        List<String> included = new ArrayList<>();
        includesByMapping.put(name, included);
        for (com.legend.model.MappingInclude inc : includes) {
            String path = MappingDefinition.includedPath(name, inc, ctx::hasMapping);
            included.add(path);
            if (!ctx.hasMapping(path)) {
                // the model holds no such mapping: nothing says what it maps, so the index answers for no class past it
                unresolved[0] = true;
                continue;
            }
            if (seen.add(path)) {
                collect(ctx, path, names, byClass, byAssociation, includesByMapping, unresolved, seen);
            }
        }
    }
}
