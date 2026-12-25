// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.resolver;

import static com.legend.resolver.SourceExprs.conjuncts;
import static com.legend.resolver.SourceExprs.either;
import static com.legend.resolver.SourceExprs.notOne;
import static com.legend.resolver.SourceExprs.over;
import static com.legend.resolver.SourceExprs.reads;
import static com.legend.resolver.SourceExprs.toOne;

import com.legend.builtin.Pure;
import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Multiplicity;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedGetAll;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedNewInstance;
import com.legend.compiler.spec.typed.TypedNewInstanceCast;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedSubst;
import com.legend.compiler.spec.typed.TypedVariable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntSupplier;

/** Sets a mapping merges ({@code merge_...}), each as one set over its first member's source, from which the others are
 *  reached by what the merge's condition says. */
final class MergedSets {

    /** What a merge asks of the query it is read in. */
    interface Source {
        /** {@code n}, code of the mapping's over {@code env}, written over the source {@code object} is of. */
        TypedSpec written(TypedSpec n, TypedVariable object, Map<String, TypedSpec> env);

        /** What {@code set}'s own ~filter says of {@code value}. */
        TypedSpec holds(TypedSpec value, TypedFilter filter, ClassSources.PureSet set);

        /** The rows {@code set} maps from. */
        ClassSource of(ClassSources.PureSet set);
    }

    private final ClassSources sources;
    private final SourceExprs exprs;
    private final StoreResolver.Context context;
    private final IntSupplier fresh;
    private final Source source;
    private final Set<ClassSources.PureSet> made = Collections.newSetFromMap(new IdentityHashMap<>());
    /** The links the merges reach their other sources by, those the query reads, and those that an object of the merge is
     *  checked to have one record of, each {@code owner.property}. */
    private final Set<String> links = new HashSet<>();
    private final Set<String> read = new HashSet<>();
    private final Set<String> checked;

    MergedSets(ClassSources sources, StoreResolver.Context context, IntSupplier fresh, Source source,
            Set<String> checked) {
        this.sources = sources;
        this.exprs = new SourceExprs(sources.ctx());
        this.context = context;
        this.fresh = fresh;
        this.source = source;
        this.checked = checked;
    }

    /** Whether {@code set} is a merge's one set. */
    boolean made(ClassSources.PureSet set) {
        return made.contains(set);
    }

    /** {@code property} of the class {@code owner} is read. */
    void read(String owner, String property) {
        if (links.contains(owner + "." + property)) {
            read.add(owner + "." + property);
        }
    }

    /** The links to check, those the query reads and those checked already; none where all it reads are. */
    Set<String> toCheck() {
        if (checked.containsAll(read)) {
            return Set.of();
        }
        Set<String> all = new HashSet<>(checked);
        all.addAll(read);
        return all;
    }

    /** A set of a merge, and what its {@code $src} is of the merge's first source. */
    private record Part(ClassSources.PureSet set, TypedSpec source) {}

    /** The merge of {@code classFqn} as one set over the first member's source: each other member's source is reached
     *  from it by what the merge's condition says of the two, and each property is its member's line. */
    ClassSources.PureSet merged(String mappingFqn, String classFqn,
            com.legend.model.MappingDefinition.PureMerge merge) {
        var condition = sources.mergeCondition(merge.condition());
        List<ClassSources.PureSet> sets = new ArrayList<>();
        for (String id : merge.sets()) {
            ClassSources.PureSet member = sources.pureSet(mappingFqn, classFqn, id, context);
            if (member == null) {
                throw new SourceQueries.Cannot("its set '" + id + "' is not mapped in Pure");
            }
            sets.add(member);
        }
        ClassSources.PureSet first = sets.get(0);
        TypedVariable src = new TypedVariable(first.srcVar(), ExprType.one(first.from()));
        List<TypedSpec> said = new ArrayList<>();
        conjuncts(sources.callsInlined(condition.body().get(condition.body().size() - 1)), said);
        Map<String, TypedSpec> reached = new java.util.LinkedHashMap<>();
        List<Part> parts = new ArrayList<>();
        TypedSpec extent = first.extent();
        for (ClassSources.PureSet set : sets) {
            String param = condition.signature().parameters().stream().filter(p -> !reached.containsKey(p.name())
                    && p.type().equals(set.from())).findFirst().map(p -> p.name()).orElseThrow(
                            () -> new SourceQueries.Cannot("its condition reads no object of " + set.from().fqn()));
            if (set == first) {
                reached.put(param, src);
                parts.add(new Part(set, src));
                continue;
            }
            List<TypedSpec> of = said.stream().filter(c -> reads(c, param) && condition.signature().parameters().stream()
                    .allMatch(p -> p.name().equals(param) || reached.containsKey(p.name()) || !reads(c, p.name())))
                    .toList();
            if (of.isEmpty()) {
                throw new SourceQueries.Cannot("its condition does not tie " + set.from().fqn() + " to the sets before it");
            }
            said.removeAll(of);
            var link = sources.sourceLink(List.of("merge", mappingFqn, classFqn, param, context), first.from().fqn(),
                    "merged", set.from().fqn(), Multiplicity.Bounded.ZERO_ONE,
                    com.legend.model.AssociationDefinition.toOne("merge." + classFqn, "merged", first.from().fqn(),
                            set.from().fqn()),
                    () -> tie(of, reached, src, param, set), () -> source.of(set));
            TypedSpec object = new TypedPropertyAccess(src, link.property(), new ExprType(set.from(),
                    Multiplicity.Bounded.ZERO_ONE));
            reached.put(param, object);
            parts.add(new Part(set, object));
            String known = first.from().fqn() + "." + link.property();
            links.add(known);
            if (checked.contains(known)) {
                extent = new TypedFilter(extent, over(src, oneOf(object)), extent.info(), TypedFilter.Stamp.NONE);
            }
        }
        if (!said.isEmpty()) {
            throw new SourceQueries.Cannot("its condition says something of one of its sources alone");
        }
        ClassSources.PureSet one = new ClassSources.PureSet(mappingFqn, classFqn, null, extent, first.srcVar(),
                together(mappingFqn, classFqn, parts, src), first.from());
        made.add(one);
        return one;
    }

    /** True where {@code object}, what a merge's condition finds of a source, is one record; none or several raise. */
    private TypedSpec oneOf(TypedSpec object) {
        ExprType whole = ExprType.one(Type.Primitive.INTEGER);
        TypedSpec count = new TypedNativeCall(new Callees(sources.ctx()).size(), List.of(object.withInfo(new ExprType(object.info().type(),
                Multiplicity.Bounded.ZERO_MANY))), whole);
        return either(exprs.same(count, new com.legend.compiler.spec.typed.TypedCInteger(1L, whole)),
                either(exprs.same(count, new com.legend.compiler.spec.typed.TypedCInteger(0L, whole)), notOne("0"),
                        notOne("2 or more")));
    }

    /** Whether the one object {@code parts} make of {@code classFqn} is there: where one of them is, the rest are too
     *  and the merge's condition ties them, or it raises. */
    private TypedLambda whole(List<Part> parts, com.legend.model.MappingDefinition.PureMerge merge, TypedVariable src) {
        var condition = sources.mergeCondition(merge.condition());
        Map<String, TypedSpec> of = new HashMap<>();
        TypedSpec none = null;
        for (Part part : parts) {
            condition.signature().parameters().stream().filter(p -> !of.containsKey(p.name())
                    && p.type().equals(part.set().from())).findFirst().ifPresent(p -> of.put(p.name(), part.source()));
            none = exprs.and(none, exprs.not(new TypedNativeCall(new Callees(sources.ctx()).isNotEmpty(), List.of(part.source()),
                    ExprType.one(Type.Primitive.BOOLEAN))));
        }
        TypedSpec ties = TypedSubst.apply(sources.callsInlined(
                condition.body().get(condition.body().size() - 1)), of);
        TypedSpec one = either(ties, notOne("0"));
        // the source's own object is there
        return over(src, parts.stream().anyMatch(p -> Pipelines.unwrapToOne(p.source()) instanceof TypedVariable) ? one
                : either(java.util.Objects.requireNonNull(none),
                        new com.legend.compiler.spec.typed.TypedCBoolean(false, ExprType.one(Type.Primitive.BOOLEAN)),
                        one));
    }

    /** What ties an object of {@code set} to one of the first source. */
    private TypedLambda tie(List<TypedSpec> of, Map<String, TypedSpec> reached, TypedVariable src, String param,
            ClassSources.PureSet set) {
        TypedVariable a = new TypedVariable("_a" + fresh.getAsInt(), src.info());
        TypedVariable b = new TypedVariable("_b" + fresh.getAsInt(), ExprType.one(set.from()));
        Map<String, TypedSpec> env = new HashMap<>(Map.of(param, b));
        reached.forEach((p, object) -> {
            if (!p.equals(param)) {
                env.put(p, TypedSubst.apply(object, Map.of(src.name(), a)));
            }
        });
        TypedSpec all = null;
        for (TypedSpec c : of) {
            all = exprs.and(all, source.written(c, a, env));
        }
        if (set.extent() instanceof TypedFilter f) {
            all = exprs.and(all, source.holds(b, f, set));
        }
        return new TypedLambda(List.of(a.name(), b.name()), List.of(java.util.Objects.requireNonNull(all)),
                ExprType.one(new Type.FunctionType(List.of(new Type.Param(a.info().type(), Multiplicity.Bounded.ONE),
                        new Type.Param(b.info().type(), Multiplicity.Bounded.ONE)),
                        new Type.Param(Type.Primitive.BOOLEAN, Multiplicity.Bounded.ONE))));
    }

    /** One object of {@code parts}: a property is the line of the member that maps it; one that several map is their
     *  objects merged in turn, where the objects' sets are a merge's too. */
    private TypedNewInstance together(String mappingFqn, String classFqn, List<Part> parts, TypedVariable src) {
        Set<String> names = new java.util.LinkedHashSet<>();
        parts.forEach(p -> names.addAll(p.set().ctor().properties().keySet()));
        Map<String, TypedSpec> lines = new java.util.LinkedHashMap<>();
        for (String property : names) {
            List<TypedSpec> each = parts.stream().filter(p -> p.set().ctor().properties().containsKey(property))
                    .map(p -> TypedSubst.apply(java.util.Objects.requireNonNull(
                            p.set().ctor().properties().get(property)), Map.of(p.set().srcVar(), p.source()))).toList();
            if (each.size() == 1) {
                lines.put(property, each.get(0));
                continue;
            }
            List<Part> below = new ArrayList<>();
            String target = null;
            com.legend.model.MappingDefinition.PureMerge of = null;
            for (TypedSpec line : each) {
                TypedSpec one = Pipelines.unwrapToOne(line);
                ClassSources.PureSet set = one instanceof TypedNewInstanceCast c
                        ? sources.pureSet(mappingFqn, c.classFqn(), c.targetSetId(), context) : null;
                var merge = set == null ? null : sources.mergeOf(mappingFqn, set.classFqn());
                if (set == null || merge == null || !merge.sets().contains(set.setId())) {
                    throw new SourceQueries.Cannot("several of its sets map property " + property);
                }
                if (!toOne(one)) {
                    throw new SourceQueries.Cannot("several of its sets map property " + property + ", a list");
                }
                target = set.classFqn();
                of = merge;
                below.add(new Part(set, ((TypedNewInstanceCast) one).source()));
            }
            String id = "\u0000merged" + fresh.getAsInt();
            TypedSpec all = new TypedGetAll(((Type.ClassType) src.info().type()).fqn(), List.of(), false, false,
                    new ExprType(src.info().type(), Multiplicity.Bounded.ZERO_MANY), null);
            sources.made.put(id, new ClassSources.PureSet(mappingFqn, java.util.Objects.requireNonNull(target), id,
                    new TypedFilter(all, whole(below, java.util.Objects.requireNonNull(of), src), all.info(), TypedFilter.Stamp.NONE), src.name(),
                    together(mappingFqn, target, below, src), (Type.ClassType) src.info().type()));
            lines.put(property, new TypedNewInstanceCast(target, src, each.get(0).info(), id));
        }
        TypedNewInstance first = parts.get(0).set().ctor();
        return new TypedNewInstance(classFqn, lines, first.info(), first.evaluation());
    }
}
