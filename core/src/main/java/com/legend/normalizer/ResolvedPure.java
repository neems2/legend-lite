// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0
package com.legend.normalizer;

import com.legend.base.Nullable;
import com.legend.compiler.ModelBuilder;
import com.legend.error.CatalogFeature;
import com.legend.error.UnsupportedMappingException;
import com.legend.model.ClassDefinition;
import com.legend.model.ClassMapping;
import com.legend.model.EnumerationMapping;
import com.legend.protocol.TypeExpression;
import com.legend.protocol.spec.AppliedProperty;
import com.legend.protocol.spec.ValueSpecification;
import com.legend.protocol.spec.Variable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A Pure set's lines as the load step resolved them, in their order. They end at the first line lite cannot expand
 * yet, which is where the set's function stops being written. {@code target}: the set's class, null where the model
 * has none of its name. {@code mappedAgain}: the properties more than one of its lines maps, by the names they are
 * kept under (a milestoned property and its all-versions sweep are one): a union of the lines' values, which the
 * constructor of its function has one place for, so a query that reads one is refused
 * ({@code resolver.ClassSources}). {@code taken}: the properties no line gives, whose value is the source's of the
 * same name. {@code unfilled}: the properties its class requires that no line gives and it does not take. A set of
 * no {@code ~src} expands nothing, and has no lines here.
 */
record ResolvedPure(@Nullable ClassDefinition target, List<Line> lines, List<String> mappedAgain, List<String> taken,
        List<String> unfilled, List<String> ends) implements Resolved {

    /** One line, and what the set's class declares of it. */
    sealed interface Line {
        ClassMapping.Pure.PropertyBinding written();
    }

    /** A local of the mapping. {@code collides}: the class has a property of its name, a gap of lite's. */
    record Local(ClassMapping.Pure.PropertyBinding written, boolean collides) implements Line {
    }

    /**
     * A starred line: the set has one object for each item of a list of its source's, and the line gives it a value
     * of the item. {@code key}: the property it is kept under. {@code list}: the properties that lead from the source
     * to the list. {@code steps}: those that lead from an item to the value. {@code one}: the property holds exactly
     * one, so the value is given as one whether the item has it or not, as legend-engine gives it. {@code decode}:
     * the enumeration mapping the value is read through, null where it names none. {@code valueClass}: the
     * property's class, where its value is an object of a class of the model. {@code gap}: why lite does not expand
     * the line, null where it does.
     */
    record Explosion(ClassMapping.Pure.PropertyBinding written, String key, List<String> list, List<String> steps,
            boolean one, @Nullable EnumerationMapping decode, @Nullable String valueClass, @Nullable String gap)
            implements Line {
    }

    /**
     * A property's value. {@code key}: the property it is kept under. {@code decode}: the enumeration mapping it is
     * read through, null where it names none. {@code valueClass}: the property's class, where its value is an
     * object of a class of the model. {@code several}: the property holds more than one.
     */
    record Value(ClassMapping.Pure.PropertyBinding written, String key, @Nullable EnumerationMapping decode,
            @Nullable String valueClass, boolean several) implements Line {
    }

    /**
     * {@code pcm}'s lines, each decided: its enumeration mapping is one the mapping or its includes hold, its class
     * declares the property.
     */
    static ResolvedPure of(ClassMapping.Pure pcm, ResolvedMapping md, ModelBuilder model) {
        MappingReferences.enumerationMappingsFound(pcm, md);
        if (pcm.sourceClass() == null) {
            return new ResolvedPure(null, List.of(), List.of(), List.of(), List.of(), List.of());
        }
        ClassDefinition tgt = MissProbe.knownMiss(model.knowledge().hierarchyClass(pcm.className()));
        ClassDefinition from = MissProbe.knownMiss(model.knowledge().hierarchyClass(pcm.sourceClass()));
        List<Line> lines = new ArrayList<>(pcm.propertyBindings().size());
        Set<String> mapped = new HashSet<>();
        List<String> again = new ArrayList<>(0);
        Set<String> gaps = new HashSet<>(0);
        for (ClassMapping.Pure.PropertyBinding pb : pcm.propertyBindings()) {
            // a local is decided first, so a name it shares with a declared, inherited or association property
            // never retargets it (legend-engine keeps a mapping's local properties distinct)
            if (pb.local()) {
                boolean collides = model.knowledge().propertyType(tgt, pb.propertyName()) != null;
                lines.add(new Local(pb, collides));
                if (collides) {
                    gaps.add(pb.propertyName());
                }
                if (!mapped.add(pb.propertyName()) && !collides) {
                    again.add(pb.propertyName());
                }
                continue;
            }
            EnumerationMapping em = null;
            if (pb.enumMappingId() != null) {
                MappingNormalizer.EnumDecode decode = MappingNormalizer.enumDecode(pb.propertyName(),
                        pb.enumMappingId(), md, pcm.className(), model);
                if (decode.refusal() != null) {
                    throw MappingReferences.refused(decode.refusal());
                }
                em = java.util.Objects.requireNonNull(decode.mapping());
            }
            java.util.function.Predicate<String> declared = b -> model.knowledge().propertyType(tgt, b) != null;
            String key = M2mRouteGuards.declaredKey(pb, tgt, declared);
            if (key == null) {
                throw MappingReferences.refused(java.util.Objects.requireNonNull(
                        M2mRouteGuards.undeclaredBinding(pb, tgt, md, declared)));
            }
            if (!mapped.add(key) && !gaps.contains(key)) {
                again.add(key);
            }
            if (pb.explode()) {
                lines.add(explosion(pb, key, from, tgt, em, model));
                continue;
            }
            // a class-typed property whose class no set maps is no name to decide: the value passes through as
            // written, and the typer checks its type against the property's where the set's function is typed
            lines.add(new Value(pb, key, em, em != null ? null : MappingNormalizer.m2mTargetClass(pb, tgt, model),
                    several(tgt, key, model)));
        }
        Set<String> given = new HashSet<>(mapped);
        List<String> taken = taken(from, tgt, mapped, model);
        given.addAll(taken);
        return new ResolvedPure(tgt, lines, again, taken, unfilled(tgt, given, model), ends(tgt, given, model));
    }

    /** The properties {@code target} requires that are not among {@code given} and have no default value: a class
     *  {@code target} extends may state the default, as for an object that is written. */
    private static List<String> unfilled(@Nullable ClassDefinition target, Set<String> given, ModelBuilder model) {
        if (target == null) {
            return List.of();
        }
        Set<String> defaulted = new HashSet<>();
        for (ClassDefinition declaring : model.knowledge().lineage(target.qualifiedName())) {
            for (ClassDefinition.PropertyDefinition p : declaring.properties()) {
                if (p.defaultValue() != null) {
                    defaulted.add(p.name());
                }
            }
        }
        List<String> unfilled = new ArrayList<>(0);
        for (ClassDefinition.PropertyDefinition p : model.knowledge().storedProperties(target.qualifiedName())) {
            if (!given.contains(p.name()) && !defaulted.contains(p.name())
                    && com.legend.compiler.element.type.Multiplicity.from(p.multiplicity())
                    instanceof com.legend.compiler.element.type.Multiplicity.Bounded held && held.lower() > 0) {
                unfilled.add(p.name());
            }
        }
        return unfilled;
    }

    /** The ends that associations give {@code target}, or a class it extends, that are not among {@code given}. */
    private static List<String> ends(@Nullable ClassDefinition target, Set<String> given, ModelBuilder model) {
        if (target == null) {
            return List.of();
        }
        List<String> ends = new ArrayList<>(0);
        for (ClassDefinition declaring : model.knowledge().lineage(target.qualifiedName())) {
            for (String end : model.everyAssociationProperty(declaring.qualifiedName())) {
                if (!given.contains(end) && !ends.contains(end)) {
                    ends.add(end);
                }
            }
        }
        return ends;
    }

    /** Whether the property {@code name} of {@code target} is known to hold more than one. */
    private static boolean several(@Nullable ClassDefinition target, String name, ModelBuilder model) {
        com.legend.protocol.Multiplicity declared = model.knowledge().propertyHolds(target, name);
        return declared != null && com.legend.compiler.element.type.Multiplicity.from(declared).isMany();
    }

    /**
     * The starred line {@code pb} of a set from {@code source}, kept under {@code key}: a path of properties from the
     * source that comes to a list at one step. Legend-engine works a starred line out with every value that is not
     * there kept as nothing in its place, which a path through one list is and no other expression is known to be.
     */
    private static Explosion explosion(ClassMapping.Pure.PropertyBinding pb, String key,
            @Nullable ClassDefinition source, @Nullable ClassDefinition target, @Nullable EnumerationMapping decode,
            ModelBuilder model) {
        ClassDefinition.PropertyDefinition given = model.knowledge().propertyDef(target, key);
        boolean one = given != null && com.legend.compiler.element.type.Multiplicity.Bounded.ONE.equals(
                com.legend.compiler.element.type.Multiplicity.from(given.multiplicity()));
        String valueClass = decode != null ? null : MappingNormalizer.m2mTargetClass(pb, target, model);
        List<String> path = new ArrayList<>();
        ValueSpecification at = pb.expression();
        while (at instanceof AppliedProperty read) {
            path.add(0, read.property());
            at = read.receiver();
        }
        String gap = at instanceof Variable src && "src".equals(src.name()) ? null : "is no path of properties from $src";
        int list = -1;
        ClassDefinition of = source;
        for (int i = 0; gap == null && i < path.size(); i++) {
            String name = path.get(i);
            com.legend.protocol.Multiplicity held = model.knowledge().propertyHolds(of, name);
            TypeExpression to = model.knowledge().propertyType(of, name);
            if (held == null || to == null) {
                gap = "reads '" + name + "', which is no property or association end its class declares";
                break;
            }
            if (com.legend.compiler.element.type.Multiplicity.from(held).isMany()) {
                gap = list < 0 ? null : "reads a list of each item of a list";
                list = i;
            }
            of = MissProbe.knownMiss(model.knowledge().hierarchyClass(TypeExpression.rawClassName(to)));
        }
        if (gap == null && list < 0) {
            gap = "reads no list";
        }
        return gap != null ? new Explosion(pb, key, List.of(), List.of(), one, decode, valueClass, gap)
                : new Explosion(pb, key, List.copyOf(path.subList(0, list + 1)),
                        List.copyOf(path.subList(list + 1, path.size())), one, decode, valueClass, null);
    }

    /** The line that gives a property the objects of a set of {@code md} with no starred line; null where none
     *  does. Such an object is read through its set, which an object made for each item of a list is not yet. */
    @Nullable Line handsAPlainSet(ResolvedMapping md) {
        for (Line line : lines) {
            String of = switch (line) {
                case Value value -> value.valueClass();
                case Explosion starred -> starred.valueClass();
                case Local local -> null;
            };
            if (of == null) {
                continue;
            }
            String setId = M2mRouteGuards.handedTo(line.written(), of);
            if (md.writes(setId) && !(md.set(setId) instanceof ClassMapping.Pure to && starred(to))) {
                return line;
            }
        }
        return null;
    }

    /** Whether {@code set} has a starred line: as it is written, so of a set of any mapping. */
    static boolean starred(ClassMapping.Pure set) {
        return set.propertyBindings().stream().anyMatch(line -> !line.local() && line.explode());
    }

    /**
     * The list its starred lines each read a value of an item of: the properties that lead to it from the source. Null
     * where it has no starred line. A set whose starred lines lite does not expand is refused here, by name.
     */
    @Nullable List<String> items(String setClass, String mapping) {
        List<String> list = null;
        for (Line line : lines) {
            if (!(line instanceof Explosion starred)) {
                continue;
            }
            String gap = starred.gap() != null ? starred.gap() : list != null && !list.equals(starred.list())
                    ? "reads another list than the starred lines before it" : null;
            if (gap != null) {
                throw new UnsupportedMappingException(CatalogFeature.M2M_TRANSFORM_OVER_TO_MANY, "the starred line '"
                        + starred.written().propertyName() + "*' of '" + setClass + "' in mapping '" + mapping + "' "
                        + gap + ": lite makes one object for each item of one list of the source's, of which every"
                        + " starred line reads a value, and no other yet");
            }
            list = starred.list();
        }
        return list;
    }

    /**
     * What a set of {@code target} takes of its class of origin, {@code source}, beside the properties {@code given} by
     * its lines: each property of a data type that {@code source} itself declares and {@code target} has one of the same
     * name for, which can hold its values. As legend-engine (noMappingPassThruSourceProperty) and Pure's own executor
     * have it.
     */
    private static List<String> taken(@Nullable ClassDefinition from, @Nullable ClassDefinition target,
            Set<String> given, ModelBuilder model) {
        if (from == null || target == null) {
            return List.of();
        }
        List<String> taken = new ArrayList<>();
        for (ClassDefinition.PropertyDefinition p : from.properties()) {
            ClassDefinition.PropertyDefinition to = given.add(p.name())
                    ? model.knowledge().propertyDef(target, p.name()) : null;
            if (to != null && model.knowledge().holdsData(to, p)) {
                taken.add(p.name());
            }
        }
        return taken;
    }
}
