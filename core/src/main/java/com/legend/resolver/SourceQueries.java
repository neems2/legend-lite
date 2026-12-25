// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.resolver;

import static com.legend.resolver.SourceExprs.empty;
import static com.legend.resolver.SourceExprs.over;
import static com.legend.resolver.SourceExprs.path;
import static com.legend.resolver.SourceExprs.reads;
import static com.legend.resolver.SourceExprs.toOne;
import static com.legend.resolver.SourceExprs.typed;

import com.legend.builtin.Pure;
import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Multiplicity;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedAggCol;
import com.legend.compiler.spec.typed.TypedCollection;
import com.legend.compiler.spec.typed.TypedDistinct;
import com.legend.compiler.spec.typed.TypedDrop;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedFrom;
import com.legend.compiler.spec.typed.TypedFuncCol;
import com.legend.compiler.spec.typed.TypedGetAll;
import com.legend.compiler.spec.typed.TypedGraphFetch;
import com.legend.compiler.spec.typed.TypedGraphTree;
import com.legend.compiler.spec.typed.TypedGroupBy;
import com.legend.compiler.spec.typed.TypedIf;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedLimit;
import com.legend.compiler.spec.typed.TypedMap;
import com.legend.compiler.spec.typed.TypedMilestonedAccess;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedNewInstance;
import com.legend.compiler.spec.typed.TypedNewInstanceCast;
import com.legend.compiler.spec.typed.TypedProject;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedRefusal;
import com.legend.compiler.spec.typed.TypedSerialize;
import com.legend.compiler.spec.typed.TypedSerializeGraph;
import com.legend.compiler.spec.typed.TypedSlice;
import com.legend.compiler.spec.typed.TypedSortBy;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedVariable;
import com.legend.error.CatalogFeature;
import com.legend.error.MappingResolutionException;
import com.legend.error.NotImplementedException;
import com.legend.model.FunctionId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.IntSupplier;

/** A query over a class mapped in Pure, written as the same query over the class it maps from: each read of a
 *  property is the set's own transform of it, over the source. */
final class SourceQueries {

    /** What this cannot write over the source: a refusal, once a class mapped in Pure is known to be read. */
    static final class Cannot extends RuntimeException {
        private final CatalogFeature feature;
        private final String what;

        Cannot(String what) {
            this(CatalogFeature.M2M_TRANSFORM, what);
        }

        Cannot(CatalogFeature feature, String what) {
            super(what, null, false, false);
            this.feature = feature;
            this.what = what;
        }
    }

    sealed interface Val permits Plain, Mapped, Several {}

    /** Objects of several sets, put together part by part. */
    record Several(List<Mapped> parts) implements Val {}

    /** A value as it is. */
    record Plain(TypedSpec n) implements Val {}

    /** Values of the class a set maps from, each seen through the set. */
    record Mapped(TypedSpec base, ClassSources.PureSet set, @com.legend.base.Nullable TypedSpec when,
            @com.legend.base.Nullable TypedSpec shown, List<TypedSpec> at) implements Val {
        Mapped(TypedSpec base, ClassSources.PureSet set) {
            this(base, set, null, null, List.of());
        }

        /** Objects read at the dates {@code at}: what a dated property of theirs is read at where it names none. */
        Mapped(TypedSpec base, ClassSources.PureSet set, List<TypedSpec> at) {
            this(base, set, null, null, at);
        }

        /** The values as a graph fetch's child is written: with their filter. */
        TypedSpec child() {
            return shown == null ? base : shown;
        }
    }

    record Written(TypedSpec query, StoreResolver.Context context) {}

    private final ClassSources sources;
    private final AssociationJoins joins;
    private final IntSupplier fresh;
    private final java.util.function.Function<ClassSource, String> held;
    private final BiFunction<StoreResolver.Context, String, String> dispatch;
    private final StoreResolver.Context context;
    private StoreResolver.@com.legend.base.Nullable Context sourceContext;
    private final SourceExprs exprs;
    private final OwnerConditions conditions;
    private final ObjectClass classes;
    private final ExplodedSets exploded;
    private final MergedSets merges;
    /** Whether the source read is a JSON connection's records, each of which has a number and a text. */
    private boolean ofRecords;

    SourceQueries(ClassSources sources, AssociationJoins joins, IntSupplier fresh,
            java.util.function.Function<ClassSource, String> held,
            BiFunction<StoreResolver.Context, String, String> dispatch, StoreResolver.Context context) {
        this(sources, joins, fresh, held, dispatch, context, Set.of());
    }

    private SourceQueries(ClassSources sources, AssociationJoins joins, IntSupplier fresh,
            java.util.function.Function<ClassSource, String> held,
            BiFunction<StoreResolver.Context, String, String> dispatch, StoreResolver.Context context,
            Set<String> checkedMerges) {
        this.context = context;
        this.joins = joins;
        this.held = held;
        this.dispatch = dispatch;
        this.sources = sources;
        this.fresh = fresh;
        this.exprs = new SourceExprs(sources.ctx());
        this.conditions = new OwnerConditions(exprs, fresh);
        this.classes = new ObjectClass(sources.ctx(), fresh);
        this.exploded = new ExplodedSets(sources, context, fresh, this::sourceOf);
        this.merges = new MergedSets(sources, context, fresh, new MergedSets.Source() {
            @Override
            public TypedSpec written(TypedSpec n, TypedVariable object, Map<String, TypedSpec> env) {
                Map<String, Val> in = new HashMap<>(Map.of(A_SETS_CODE, new Plain(object)));
                env.forEach((name, value) -> in.put(name, new Plain(value)));
                return plain(n, in);
            }

            @Override
            public TypedSpec holds(TypedSpec value, TypedFilter filter, ClassSources.PureSet set) {
                return SourceQueries.this.holds(value, filter, set);
            }

            @Override
            public ClassSource of(ClassSources.PureSet set) {
                return sourceOf(set);
            }
        }, checkedMerges);
    }

    /** {@code once}, what {@code write} wrote; written again where it reads a merge's other sources, its objects then
     *  checked to have one record of each that is read. */
    private @com.legend.base.Nullable Written merging(@com.legend.base.Nullable Written once,
            java.util.function.Function<SourceQueries, @com.legend.base.Nullable Written> write) {
        Set<String> read = merges.toCheck();
        return read.isEmpty() ? once
                : write.apply(new SourceQueries(sources, joins, fresh, held, dispatch, context, read));
    }

    /** {@code n}, a terminal over an object chain, over the source of the set its root class is mapped by; null where
     *  its root class is not mapped in Pure. */
    @com.legend.base.Nullable Written of(TypedSpec n) {
        TypedGetAll root = root(n);
        if (root == null || context.isNone()) {
            return null;
        }
        try {
            Val v = eval(n, Map.of());
            // the class's whole objects are its set's own rows
            return merging(sourceContext != null && v instanceof Plain p ? new Written(p.n(), sourceContext) : null,
                    again -> again.of(n));
        } catch (Cannot why) {
            if (sourceContext == null) {
                return null;   // no class mapped in Pure is read
            }
            throw new NotImplementedException(why.feature, "a query over a class mapped in Pure, '"
                    + root.classFqn() + "', reads " + why.what + ", which is not supported yet");
        }
    }

    /** {@code n}, a chain that ends in objects and is the query itself, over the source: the objects of a class
     *  mapped in Pure are written with the values its set gives one of; null where no class mapped in Pure is read. */
    @com.legend.base.Nullable Written ofObjects(TypedSpec n) {
        TypedGetAll root = root(n);
        if (root == null || context.isNone() || n instanceof TypedSerialize || n instanceof TypedGraphFetch) {
            return null;
        }
        try {
            Val v = eval(n, Map.of());
            if (sourceContext == null) {
                return null;
            }
            if (v instanceof Mapped m) {
                Tree tree = tree(sources.scalarTree(m.set()), m.set(), null, m.at());
                return merging(new Written(new TypedSerialize(new TypedGraphFetch(m.child(), tree.nodes(),
                        m.child().info(), false, m.set().classFqn(), null), tree.nodes(), java.util.Optional.empty(),
                        ExprType.one(Type.Primitive.STRING)), sourceContext), again -> again.ofObjects(n));
            }
            return merging(new Written(((Plain) v).n(), sourceContext), again -> again.ofObjects(n));
        } catch (Cannot why) {
            if (sourceContext == null) {
                return null;
            }
            throw new NotImplementedException(why.feature, "a query over a class mapped in Pure, '"
                    + root.classFqn() + "', reads " + why.what + ", which is not supported yet");
        }
    }

    /** The properties of {@code classFqn} a query over it in {@code in} reads; null where no one Pure set is the
     *  class's there. */
    @com.legend.base.Nullable List<String> readable(String classFqn) {
        TypedGetAll all = new TypedGetAll(classFqn, List.of(), false, false,
                new ExprType(new Type.ClassType(classFqn), Multiplicity.Bounded.ZERO_MANY), null);
        Val whole = unlessRefused(all);
        if (whole == null) {
            return List.of();
        }
        if (!(whole instanceof Mapped m)) {
            return null;
        }
        List<String> read = new ArrayList<>();
        for (String property : m.set().ctor().properties().keySet()) {
            if (answers(m, property)) {
                read.add(property);
            }
        }
        return read;
    }

    /** The objects {@code all} is; null where a query over them is refused, whatever it reads. */
    private @com.legend.base.Nullable Val unlessRefused(TypedGetAll all) {
        try {
            return extent(all);
        } catch (NotImplementedException refused) {
            return null;
        }
    }

    private boolean answers(Mapped m, String property) {
        try {
            read(m, property);
            return true;
        } catch (Cannot | NotImplementedException | MappingResolutionException refused) {
            return false;
        }
    }

    /** The refusal of {@code property}, whose transform reads what {@code why} names. */
    private static NotImplementedException refused(ClassSources.PureSet set, String property, String why) {
        return refused(set, property, new Cannot(why));
    }

    private static NotImplementedException refused(ClassSources.PureSet set, String property, Cannot why) {
        return new NotImplementedException(why.feature, "property '" + property + "' of '" + set.classFqn()
                + "' is not supported: its transform in '" + set.mappingFqn() + "' reads " + why.what);
    }

    /** {@code e}, the transform of {@code property}; null where it only passes on a property its source's own set
     *  leaves out, and is as unmapped. One that computes with such a property is refused. */
    private @com.legend.base.Nullable TypedSpec mapped(ClassSources.PureSet set, String property,
            @com.legend.base.Nullable TypedSpec e) {
        if (e == null || sourceContext == null) {
            return e;
        }
        if (sources.sumsWhatMayBeNone(set, e, context)) {
            throw new NotImplementedException(CatalogFeature.M2M_TRANSFORM_OVER_TO_MANY, "property '" + property
                    + "' of '" + set.classFqn() + "' is not supported: its transform in '" + set.mappingFqn()
                    + "' sums values of its source that may be none");
        }
        String out = sources.leftOut(set, e, sourceContext);
        if (out == null) {
            return e;
        }
        if (e instanceof TypedPropertyAccess) {
            return null;
        }
        throw refused(set, property, "'$" + set.srcVar() + "." + out + "', a property of source class '"
                + set.from().fqn() + "' its own mapping leaves out");
    }

    private static @com.legend.base.Nullable TypedGetAll root(TypedSpec n) {
        TypedSpec cur = n;
        while (true) {
            if (cur instanceof TypedGetAll g) {
                return g;
            }
            if (cur.children().isEmpty()) {
                return null;
            }
            cur = cur.children().get(0);
        }
    }

    // ---- values ----------------------------------------------------------

    private TypedSpec plain(TypedSpec n, Map<String, Val> env) {
        Val v = eval(n, env);
        if (v instanceof Plain p) {
            return p.n();
        }
        throw new Cannot("a whole object of " + (v instanceof Several s ? s.parts().get(0) : (Mapped) v).set().classFqn()
                + " in " + n.getClass().getSimpleName());
    }

    /** {@code values} put together, in order. */
    private Val together(List<Val> values) {
        if (values.size() == 1) {
            return values.get(0);
        }
        List<Mapped> parts = new ArrayList<>();
        for (Val v : values) {
            switch (v) {
                case Mapped m -> {
                    if (!empty(m.base())) {
                        parts.add(m);
                    }
                }
                case Several s -> parts.addAll(s.parts());
                case Plain p -> {
                    if (!empty(p.n())) {
                        return plains(values);
                    }
                }
            }
        }
        if (parts.isEmpty()) {
            return values.get(0);
        }
        for (Mapped m : parts) {
            Set<String> others = new java.util.LinkedHashSet<>();
            parts.forEach(p -> others.addAll(p.set().ctor().properties().keySet()));
            others.removeAll(m.set().ctor().properties().keySet());
            leftOut.computeIfAbsent(m.set(), k -> new java.util.LinkedHashSet<>()).addAll(others);
        }
        return parts.size() == 1 ? parts.get(0) : new Several(parts);
    }

    /** Whether {@code n} puts objects together. */
    private static boolean concatenates(TypedSpec n) {
        return n instanceof TypedNativeCall c && Pure.AT_COLLECTION_CONCATENATE.contains(c.callee().id())
                && Type.asClassType(c.info().type()) instanceof Type.ClassType;
    }

    private static Val plains(List<Val> values) {
        List<TypedSpec> each = new ArrayList<>();
        for (Val v : values) {
            if (!(v instanceof Plain p)) {
                throw new Cannot("objects of a set beside objects of the source");
            }
            if (!empty(p.n())) {
                each.add(p.n());
            }
        }
        return each.size() == 1 ? new Plain(each.get(0)) : new Plain(new TypedCollection(each, new ExprType(each.get(0).info().type(),
                Multiplicity.Bounded.ZERO_MANY)));
    }

    /** What {@code ask} answers of the objects {@code of} are: of several parts, each part's answer. */
    private Val each(Val of, java.util.function.UnaryOperator<Val> ask) {
        return of instanceof Several s ? together(s.parts().stream().map(p -> ask.apply(p)).toList()) : ask.apply(of);
    }

    /** The values of several parts, as one collection of them. */
    private final Set<TypedSpec> severals = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    /** The properties a part's set leaves out and another part's maps: empty of its objects. */
    private final Map<ClassSources.PureSet, Set<String>> leftOut = new java.util.IdentityHashMap<>();

    private static final String PART = "\u0000part";

    /** {@code n}, which asks something of the objects its first child is, where they are of several parts. */
    private Val ofParts(TypedSpec n, Several of, Map<String, Val> env) {
        List<TypedSpec> children = new ArrayList<>(n.children());
        children.set(0, new TypedVariable(PART, children.get(0).info()));
        TypedSpec ofPart = n.withChildren(children);
        List<Val> each = new ArrayList<>();
        for (Mapped part : of.parts()) {
            Map<String, Val> in = new HashMap<>(env);
            in.put(PART, part);
            each.add(eval(ofPart, in));
        }
        if (!(n instanceof TypedNativeCall c)) {
            Val all = together(each);
            if (all instanceof Plain p && each.size() > 1) {
                severals.add(p.n());
            }
            return all;
        }
        FunctionId id = c.callee().id();
        List<TypedSpec> answers = each.stream().map(v -> ((Plain) v).n()).toList();
        boolean all = Pure.AT_COLLECTION_IS_EMPTY.contains(id) || Pure.AT_COLLECTION_FOR_ALL.contains(id);
        if (all || Pure.AT_COLLECTION_IS_NOT_EMPTY.contains(id) || Pure.AT_COLLECTION_EXISTS.contains(id)) {
            var both = new Callees(sources.ctx()).bool(all ? "and" : "or");
            return new Plain(answers.stream().reduce((a, b) -> new TypedNativeCall(both, List.of(a, b), n.info()))
                    .orElseThrow());
        }
        var plus = sources.ctx().findFunction("meta::pure::functions::math::plus").stream().filter(f ->
                f.parameters().size() == 1 && f.parameters().get(0).type().equals(Type.Primitive.INTEGER)).findFirst()
                .orElseThrow();
        return new Plain(new TypedNativeCall(plus, List.of(new TypedCollection(answers, new ExprType(
                Type.Primitive.INTEGER, Multiplicity.Bounded.ZERO_MANY))), n.info()));
    }

    private Val eval(TypedSpec n, Map<String, Val> env) {
        return switch (n) {
            case TypedVariable v -> env.getOrDefault(v.name(), new Plain(v));
            case TypedGetAll g -> env.containsKey(SOURCE) ? new Plain(g) : extent(g);
            case TypedFrom f -> {
                if (Type.asClassType(f.info().type()) instanceof Type.ClassType) {
                    yield eval(f.source(), env);
                }
                throw new Cannot("a from() inside");
            }
            case TypedFilter f -> {
                Val s = eval(f.source(), env);
                if (s instanceof Several of) {
                    yield ofParts(f, of, env);
                }
                if (s instanceof Mapped m && toOne(m.base())) {
                    Map<String, Val> in = new HashMap<>(env);
                    in.put(f.predicate().parameters().get(0), new Mapped(m.base(), m.set(), m.at()));
                    yield new Mapped(m.base(), m.set(), exprs.and(m.when(), plain(f.predicate().body().get(0), in)),
                            new TypedFilter(m.child(), bound(f.predicate(), m, m.child(), env), m.child().info(),
                                    f.stamp()), m.at());
                }
                TypedLambda keep = s instanceof Mapped && env.isEmpty() ? sources.placed(f.predicate()) : f.predicate();
                yield withBase(s, base -> filter(base, bound(keep, s, base, env), base.info(), f.stamp()));
            }
            case TypedSortBy sb -> {
                Val s = eval(sb.source(), env);
                yield withBase(s, base -> new TypedSortBy(base, bound(sb.key(), s, base, env), sb.ascending(),
                        sb.keyAlias(), base.info()));
            }
            case TypedLimit l -> withBase(eval(l.source(), env), b -> new TypedLimit(b, l.count(), at(b, l.info())));
            case TypedDrop d -> withBase(eval(d.source(), env), b -> new TypedDrop(b, d.count(), at(b, d.info())));
            case TypedSlice s -> withBase(eval(s.source(), env),
                    b -> new TypedSlice(b, s.start(), s.stop(), at(b, s.info()), s.function()));
            case TypedDistinct d -> withBase(eval(d.source(), env),
                    b -> new TypedDistinct(b, d.columns(), at(b, d.info())));
            case TypedMap m -> map(m, env);
            case TypedProject p -> {
                Val s = eval(p.source(), env);
                TypedSpec base = base(s);
                List<TypedFuncCol> cols = new ArrayList<>();
                for (TypedFuncCol c : p.columns()) {
                    TypedLambda fn = bound(c.fn(), s, base, env);
                    if (severals.contains(fn.body().get(fn.body().size() - 1))) {
                        throw new Cannot("the values of objects of several sets put together, as a column");
                    }
                    cols.add(new TypedFuncCol(c.name(), fn, c.documentation()));
                }
                yield new Plain(new TypedProject(base, cols, p.info()));
            }
            case TypedGroupBy g -> {
                Val s = eval(g.source(), env);
                TypedSpec base = base(s);
                List<TypedGroupBy.GroupKey> keys = new ArrayList<>();
                for (TypedGroupBy.GroupKey k : g.keys()) {
                    keys.add(new TypedGroupBy.GroupKey(k.column(), k.fn().map(fn -> bound(fn, s, base, env))));
                }
                List<TypedAggCol> aggs = new ArrayList<>();
                for (TypedAggCol a : g.aggs()) {
                    aggs.add(new TypedAggCol(a.name(), bareOrBound(a.map(), s, base, env), a.reduce(),
                            a.order().stream().map(o -> new TypedAggCol.AggOrder(bound(o.key(), s, base, env),
                                    o.ascending(), o.nullOrder())).toList()));
                }
                yield new Plain(new TypedGroupBy(base, keys, aggs, g.info()));
            }
            case TypedSerialize sz -> {
                TypedSpec src = sz.source();
                TypedGraphFetch fetch = src instanceof TypedGraphFetch gf ? gf : null;
                boolean checked = fetch != null && fetch.checked();
                Val s = eval(fetch != null ? fetch.source() : src, env);
                if (!(s instanceof Mapped m)) {
                    // the source's own objects: a fetch of them, whatever of theirs a set mapped in Pure gives
                    TypedSpec own = base(s);
                    List<TypedGraphTree> tree = Type.asClassType(own.info().type()) instanceof Type.ClassType c
                            ? plainTree(sz.tree(), c.fqn()) : sz.tree();
                    yield new Plain(new TypedSerialize(new TypedGraphFetch(own, tree, own.info(), checked,
                            fetch == null ? null : fetch.as(), fetch == null ? null : fetch.rules()), tree,
                            sz.config(), sz.info(), sz.readThroughExecuteValues()));
                }
                Object under = fetch != null && fetch.rules() != null ? fetch.rules()
                        : checked ? CheckedObject.root() : null;
                Tree tree = tree(sz.tree(), m.set(), under, m.at());
                List<TypedGraphTree> nodes = checked ? withSource(tree.nodes(), tree.rules(), m.set()) : tree.nodes();
                TypedSpec out = new TypedSerialize(new TypedGraphFetch(m.child(), nodes, m.child().info(),
                        checked, fetch != null && fetch.as() != null ? fetch.as() : m.set().classFqn(),
                        tree.rules()), nodes, sz.config(), sz.info(), sz.readThroughExecuteValues());
                yield new Plain(out);
            }
            case TypedPropertyAccess pa -> {
                Val s = eval(pa.source(), env);
                if (s instanceof Several of) {
                    yield ofParts(pa, of, env);
                }
                if (s instanceof Mapped m) {
                    TypedSpec date = ownDate(m, pa.property(), pa.info());
                    yield date != null ? where(m.when(), new Plain(date)) : read(m, pa.property());
                }
                if (empty(((Plain) s).n())) {
                    // a property of nothing is nothing
                    yield new Plain(new TypedCollection(List.of(), new ExprType(pa.info().type(),
                            Multiplicity.Bounded.ZERO_ONE)));
                }
                Val to = linkedFrom(((Plain) s).n(), pa.property(), List.of(), false);
                TypedSpec of = ((Plain) s).n();
                if (Type.asClassType(of.info().type()) instanceof Type.ClassType owner) {
                    merges.read(owner.fqn(), pa.property());
                }
                String property = env.containsKey(JSON) && Type.asClassType(of.info().type()) instanceof Type.ClassType c
                        && !pa.property().startsWith("u_") ? JsonSourceFrame.asked(sources.ctx(), c.fqn(), pa.property())
                        : pa.property();
                TypedSpec lists = to != null || Pipelines.unwrapToOne(of) instanceof TypedVariable ? null
                        : inOne(of, property, pa.info().type());
                yield to != null ? to : new Plain(lists != null ? lists
                        : new TypedPropertyAccess(of, property, through(of, pa.info())));
            }
            case TypedMilestonedAccess ma -> {
                Val s = eval(ma.source(), env);
                if (s instanceof Several of) {
                    yield ofParts(ma, of, env);
                }
                List<TypedSpec> dates = ma.dates().stream().map(d -> plain(d, env)).toList();
                if (s instanceof Mapped m) {
                    Val to = m.set().ctor().properties().containsKey(ma.property()) ? null
                            : linked(m.base(), m.set().mappingFqn(), m.set().classFqn(), m.set(), ma.property(),
                                    dates, ma.sweep());
                    yield to != null ? where(m.when(), to) : read(m, ma.property(), at(m.set(), ma.property(), dates, ma.sweep()));
                }
                Val to = linkedFrom(((Plain) s).n(), ma.property(), dates, ma.sweep());
                yield to != null ? to : new Plain(new TypedMilestonedAccess(((Plain) s).n(), ma.property(), dates,
                        ma.sweep(), ma.info()));
            }
            case TypedNativeCall c when env.containsKey(JSON) && c.args().size() == 2
                    && com.legend.builtin.NativeFn.SubtypeForm.of(c.callee().id()).orElse(null)
                            == com.legend.builtin.NativeFn.SubtypeForm.INSTANCE_OF
                    && Substitution.typeTargetFqn(c.args().get(1)) instanceof String fqn ->
                    new Plain(classes.isA(plain(c.args().get(0), env), fqn));
            case com.legend.compiler.spec.typed.TypedCast c when env.containsKey(JSON)
                    && Type.asClassType(c.target()) instanceof Type.ClassType as
                    && Type.asClassType(c.source().info().type()) instanceof Type.ClassType ->
                    new Plain(classes.cast(plain(c.source(), env), as));
            case com.legend.compiler.spec.typed.TypedMatchRuntime m when env.containsKey(JSON) && m.extra().isEmpty()
                    && m.dynamicArms().isEmpty()
                    && Type.asClassType(m.input().info().type()) instanceof Type.ClassType -> match(m, env);
            case TypedNewInstanceCast c when c.source() instanceof TypedNewInstance made ->
                    new Plain(c.withChildren(List.of(made.mapChildren(k -> plain(k, env)))));
            case TypedNewInstanceCast c -> throw new Cannot("a cast outside a transform");
            case TypedRefusal r -> throw r.atUse();
            case TypedIf i -> choice(i, env);
            case TypedNativeCall c -> call(c, env);
            case TypedLambda l -> new Plain(inner(l, env));
            default -> new Plain(n.mapChildren(k -> plain(k, env)));
        };
    }

    /** {@code info}, a property's, read of {@code source}: it may lack what its source may, and be as many. */
    private static ExprType through(TypedSpec source, ExprType info) {
        if (!(source.info().multiplicity() instanceof Multiplicity.Bounded s)
                || !(info.multiplicity() instanceof Multiplicity.Bounded p) || s.isToOne() && s.lower() > 0) {
            return info;
        }
        return new ExprType(info.type(), s.isToOne() && p.isToOne() ? Multiplicity.Bounded.ZERO_ONE
                : Multiplicity.Bounded.ZERO_MANY);
    }

    private static ExprType at(TypedSpec base, ExprType info) {
        return new ExprType(base.info().type(), info.multiplicity());
    }

    private static TypedSpec base(Val v) {
        return switch (v) {
            case Mapped m -> m.base();
            case Plain p -> p.n();
            case Several s -> throw new Cannot("objects of several sets put together, sorted, cut or fetched");
        };
    }

    private static Val withBase(Val v, java.util.function.UnaryOperator<TypedSpec> f) {
        return v instanceof Mapped m ? new Mapped(f.apply(m.base()), m.set(), m.when(),
                m.shown() == null ? null : f.apply(m.shown()), m.at()) : new Plain(f.apply(((Plain) v).n()));
    }

    /** {@code l} over an element of {@code of}, whose values are now {@code base}'s. */
    private TypedLambda bound(TypedLambda l, Val of, TypedSpec base, Map<String, Val> env) {
        return lambda(l, of, base, env, false);
    }

    private TypedLambda bareOrBound(TypedLambda l, Val of, TypedSpec base, Map<String, Val> env) {
        return lambda(l, of, base, env, true);
    }

    private TypedLambda lambda(TypedLambda l, Val of, TypedSpec base, Map<String, Val> env, boolean bare) {
        String p = l.parameters().get(0);
        String name = env.isEmpty() ? p : "_s" + fresh.getAsInt();
        TypedVariable v = new TypedVariable(name, ExprType.one(base.info().type()));
        Map<String, Val> in = new HashMap<>(env);
        in.put(p, of instanceof Mapped m ? new Mapped(v, m.set(), m.at()) : new Plain(v));
        List<TypedSpec> body = new ArrayList<>();
        for (TypedSpec b : l.body()) {
            Val bv = eval(b, in);
            if (bv instanceof Mapped bm) {
                if (!bare || bm.base() != v) {
                    throw new Cannot("a whole object of " + bm.set().classFqn() + " from a lambda");
                }
                body.add(v);
            } else {
                body.add(((Plain) bv).n());
            }
        }
        return typedAs(name, base, body, l);
    }

    private static TypedLambda typedAs(String name, TypedSpec base, List<TypedSpec> body, TypedLambda of) {
        TypedSpec last = body.get(body.size() - 1);
        var fn = new Type.FunctionType(List.of(new Type.Param(base.info().type(), Multiplicity.Bounded.ONE)),
                new Type.Param(last.info().type(), of.functionType().result().multiplicity()));
        List<String> params = new ArrayList<>(of.parameters());
        params.set(0, name);
        if (params.size() > 1) {
            throw new Cannot("a lambda of " + params.size() + " parameters");
        }
        return new TypedLambda(params, body, ExprType.one(fn), of.quoted());
    }

    /** A lambda no object chain of the class gives its parameter. */
    private TypedLambda inner(TypedLambda l, Map<String, Val> env) {
        Map<String, Val> in = new HashMap<>(env);
        List<String> params = new ArrayList<>();
        for (int i = 0; i < l.parameters().size(); i++) {
            String p = l.parameters().get(i);
            if (env.isEmpty()) {
                params.add(p);
                in.remove(p);
                continue;
            }
            String name = "_s" + fresh.getAsInt();
            params.add(name);
            var pt = l.functionType().params().get(i);
            in.put(p, new Plain(new TypedVariable(name, new ExprType(pt.type(), pt.multiplicity()))));
        }
        return new TypedLambda(params, l.body().stream().map(b -> plain(b, in)).toList(), l.info(), l.quoted());
    }

    private Val map(TypedMap m, Map<String, Val> env) {
        Val s = eval(m.source(), env);
        if (s instanceof Several of) {
            return ofParts(m, of, env);
        }
        if (s instanceof Mapped o && toOne(o.base()) && m.mapper().body().size() == 1) {
            Map<String, Val> in = new HashMap<>(env);
            in.put(m.mapper().parameters().get(0), new Mapped(o.base(), o.set(), o.at()));
            return where(exprs.and(o.when(), there(o.base())), eval(m.mapper().body().get(0), in));
        }
        TypedSpec base = base(s);
        TypedLambda l = m.mapper();
        String p = l.parameters().get(0);
        String name = env.isEmpty() ? p : "_s" + fresh.getAsInt();
        TypedVariable v = new TypedVariable(name, ExprType.one(base.info().type()));
        Map<String, Val> in = new HashMap<>(env);
        in.put(p, s instanceof Mapped sm ? new Mapped(v, sm.set(), sm.at()) : new Plain(v));
        if (l.body().size() != 1) {
            throw new Cannot("a mapper of several statements");
        }
        return each(eval(l.body().get(0), in), b -> mapped(m, s, name, b));
    }

    private Val mapped(TypedMap m, Val s, String name, Val b) {
        TypedSpec base = base(s);
        TypedLambda l = m.mapper();
        TypedSpec body = base(b);
        if (b instanceof Plain && Type.asClassType(body.info().type()) instanceof Type.ClassType) {
            // the objects themselves, or those of them a test keeps
            if (body instanceof TypedVariable v && v.name().equals(name)) {
                return new Plain(base.withInfo(new ExprType(v.info().type(), base.info().multiplicity())));
            }
            if (body instanceof TypedFilter f && f.source() instanceof TypedVariable v && v.name().equals(name)) {
                TypedSpec keep = renamed(f.predicate().body().get(0), f.predicate().parameters().get(0),
                        new TypedVariable(name, ExprType.one(base.info().type())));
                return new Plain(filter(base, typed(name, base, List.of(keep)), new ExprType(f.info().type(),
                        base.info().multiplicity()), f.stamp()));
            }
        }
        if (b instanceof Plain && !toOne(body) && Type.asClassType(base.info().type()) instanceof Type.ClassType of
                && ofARecord(of.fqn()) && !(Type.asClassType(body.info().type()) instanceof Type.ClassType)) {
            TypedSpec lists = body instanceof TypedPropertyAccess pa && Pipelines.unwrapToOne(pa.source())
                    instanceof TypedVariable x && x.name().equals(name) ? inOne(base, pa.property(), body.info().type()) : null;
            if (lists == null) {
                throw new Cannot("the lists each of its objects gives, put together in one");
            }
            return new Plain(lists);
        }
        TypedMap out = new TypedMap(base, typedAs(name, base, List.of(body), l),
                new ExprType(b instanceof Mapped ? body.info().type() : m.info().type(), m.info().multiplicity()));
        if (b instanceof Mapped bm) {
            return new Mapped(out, bm.set(), bm.at());
        }
        if (s instanceof Mapped && !toOne(base) && !reads(body, name)) {
            // the objects are what says how many values there are
            throw new Cannot("a value that reads nothing of its object, for each object of a navigation to many");
        }
        return new Plain(out);
    }

    private Val choice(TypedIf i, Map<String, Val> env) {
        TypedSpec c = plain(i.condition(), env);
        Val t = classes.where(c, () -> eval(LiteralFolds.unthunk(i.thenBranch()), env));
        Val e = i.elseBranch().map(b -> eval(LiteralFolds.unthunk(b), env)).orElse(null);
        boolean none = e == null || e instanceof Plain q && empty(q.n());
        if (t instanceof Plain p && Type.asClassType(p.n().info().type()) instanceof Type.ClassType && none
                && !empty(p.n())) {
            return new Plain(conditions.kept(p.n(), c));   // the objects, where the condition holds
        }
        if (!(t instanceof Plain) || !none && (!(e instanceof Plain q)
                || Type.asClassType(q.n().info().type()) instanceof Type.ClassType)) {
            throw new Cannot("an object chosen by an if");
        }
        return new Plain(new TypedIf(c, rethunk(i.thenBranch(), ((Plain) t).n()),
                i.elseBranch().map(b -> rethunk(b, ((Plain) java.util.Objects.requireNonNull(e)).n())), i.info()));
    }

    // ---- the class of an object a JSON record holds ----------------------

    /** In the environment of a set whose source is a JSON record's object. */
    private static final String JSON = "\u0000json";

    private Map<String, Val> envOf(ClassSources.PureSet set, String name, Val value) {
        Map<String, Val> env = new HashMap<>(Map.of(name, value));
        boolean json;
        try {
            StoreResolver.Context in = sources.contextOf(set, context);
            json = in == null || !sources.binds(dispatch.apply(in, set.from().fqn()), set.from().fqn());
        } catch (MappingResolutionException unmapped) {
            json = true;   // no mapping gives its objects: a record's holds them
        }
        if (json) {
            env.put(JSON, value);
        }
        return env;
    }

    private Val match(com.legend.compiler.spec.typed.TypedMatchRuntime m, Map<String, Val> env) {
        TypedSpec input = plain(m.input(), env);
        ExprType bool = ExprType.one(Type.Primitive.BOOLEAN);
        boolean objects = Type.asClassType(m.info().type()) instanceof Type.ClassType;
        List<TypedSpec> whens = new ArrayList<>();
        List<TypedSpec> values = new ArrayList<>();
        for (var arm : m.arms()) {
            TypedSpec is = classes.isA(input, arm.typeFqn());
            boolean any = arm.typeFqn().equals(com.legend.compiler.element.type.PlatformTypes.ANY);
            Map<String, Val> in = new HashMap<>(env);
            in.put(arm.param(), new Plain(any ? input : input.withInfo(new ExprType(new Type.ClassType(arm.typeFqn()),
                    input.info().multiplicity()))));
            values.add(classes.where(is, () -> plain(arm.body(), in)));
            whens.add(is);
            if (is instanceof com.legend.compiler.spec.typed.TypedCBoolean b && b.value()) {
                break;
            }
        }
        if (objects) {
            List<Val> kept = new ArrayList<>();
            TypedSpec before = null;
            for (int i = 0; i < values.size(); i++) {
                if (!empty(values.get(i))) {
                    TypedSpec when = before == null ? whens.get(i)
                            : java.util.Objects.requireNonNull(exprs.and(exprs.not(before), whens.get(i)));
                    kept.add(new Plain(conditions.kept(values.get(i), when)));
                }
                var or = new Callees(sources.ctx()).bool("or");
                before = before == null ? whens.get(i)
                        : new TypedNativeCall(or, List.of(before, whens.get(i)), bool);
            }
            return together(kept);
        }
        int last = values.size() - 1;
        boolean total = whens.get(last) instanceof com.legend.compiler.spec.typed.TypedCBoolean b && b.value();
        TypedSpec out = total ? values.get(last) : ChainDispatch.typeRaise(com.legend.sql.RaiseKind.MATCH_FAILURE, "row",
                m.arms().stream().map(a -> a.typeFqn()).collect(java.util.stream.Collectors.joining(", ")), m.info());
        for (int i = total ? last - 1 : last; i >= 0; i--) {
            out = new TypedIf(whens.get(i), values.get(i), java.util.Optional.of(out), m.info());
        }
        return new Plain(out);
    }

    private static TypedSpec rethunk(TypedSpec was, TypedSpec now) {
        return was instanceof TypedLambda l && l.parameters().isEmpty()
                ? new TypedLambda(List.of(), List.of(now), l.info(), l.quoted()) : now;
    }

    // ---- a graph fetch's tree --------------------------------------------

    /** A tree written over a set's source, and the rules its objects are checked by (null for none). */
    private record Tree(List<TypedGraphTree> nodes, @com.legend.base.Nullable List<TypedGraphTree.Rule> rules) {}

    /** {@code nodes}, a tree of {@code set}'s class, written over the class the set maps from. {@code under} is how
     *  its objects are checked: a {@link CheckedObject} for the class's own constraints, the rules an earlier layer
     *  wrote, or null. */
    private Tree tree(List<TypedGraphTree> nodes, ClassSources.PureSet set, @com.legend.base.Nullable Object under,
            List<TypedSpec> at) {
        Tree each = eachNode(nodes, set, under, at);
        Map<String, Integer> keys = new HashMap<>();
        each.nodes().forEach(t -> keys.merge(key(t), 1, Integer::sum));
        if (keys.values().stream().allMatch(n -> n == 1)) {
            return each;
        }
        // one property asked twice under one key, each time as another subtype's: what each asks, in one list
        Map<String, List<TypedGraphTree>> there = new HashMap<>();
        each.nodes().stream().filter(t -> !isNothing(t)).forEach(t -> there.computeIfAbsent(key(t),
                k -> new ArrayList<>()).add(t));
        Set<String> kept = new java.util.HashSet<>();
        List<TypedGraphTree> out = new ArrayList<>();
        for (TypedGraphTree t : each.nodes()) {
            if (there.containsKey(key(t)) ? !isNothing(t) : kept.add(key(t))) {
                out.add(t);
            }
        }
        for (TypedGraphTree t : nodes) {
            List<TypedGraphTree> same = there.getOrDefault(key(t), List.of());
            if (same.size() > 1 && nodes.stream().filter(n -> key(n).equals(key(t))).count() > 1 && sources.ctx()
                    .findProperty(set.classFqn(), t.property()).filter(p -> p.multiplicity()
                            instanceof Multiplicity.Bounded b && b.isToOne()).isPresent()) {
                throw new Cannot("one object asked for as of several subtypes that may each be its own");
            }
        }
        return new Tree(out, each.rules());
    }

    private static String key(TypedGraphTree t) {
        return t.alias() != null ? t.alias() : t.property();
    }

    /** Whether {@code t} holds no value: a property its set gives nothing. */
    private static boolean isNothing(TypedGraphTree t) {
        return t.value() != null && empty(t.value().body().get(0));
    }

    private Tree eachNode(List<TypedGraphTree> nodes, ClassSources.PureSet set, @com.legend.base.Nullable Object under,
            List<TypedSpec> at) {
        List<TypedGraphTree> out = new ArrayList<>();
        if (under instanceof List<?> given) {
            for (TypedGraphTree t : nodes) {
                out.addAll(t.value() == null ? node(t, set, null, at) : again(t, set));
            }
            List<TypedGraphTree.Rule> rules = new ArrayList<>();
            for (Object r : given) {
                rules.add(again((TypedGraphTree.Rule) r, set));
            }
            return new Tree(out, rules);
        }
        CheckedObject object = (CheckedObject) under;
        if (object == null) {
            for (TypedGraphTree t : nodes) {
                out.addAll(t.value() == null ? node(t, set, null, at) : again(t, set));
            }
            return new Tree(out, null);
        }
        CheckedObject.Checks checks = object.checks(set.classFqn(), nodes, sources.ctx(),
                sources::constraintFunctions);
        for (TypedGraphTree t : nodes) {
            if (t.value() != null) {
                out.addAll(again(t, set));
                continue;
            }
            CheckedObject below = object.child(set.classFqn(), t.property(), true, checks.read(), sources.ctx());
            String target = ConstraintReads.targetOf(set.classFqn(), t.property(), sources.ctx());
            out.addAll(node(t, set, below != null && target != null
                    && CheckedObject.constrained(target, below.added(), t.children(), sources.ctx()) ? below : null,
                    at));
        }
        List<TypedGraphTree.Rule> rules = new ArrayList<>();
        for (CheckedObject.Check check : checks.own()) {
            var con = check.constraint();
            rules.add(new TypedGraphTree.Rule(con.name(), con.externalId().orElse(null),
                    con.level() == com.legend.compiler.element.TypedConstraint.EnforcementLevel.WARN ? "Warn" : "Error",
                    check.definer(), rule(sources.constraintBody(con.predicateFqn()), set),
                    con.messageFqn().map(f -> rule(sources.constraintBody(f), set)).orElse(null)));
        }
        // the objects only the constraints read: their defects are answered, their values are not
        for (var read : checks.read().children().entrySet()) {
            String property = read.getKey();
            CheckedObject child = nodes.stream().anyMatch(t -> t.property().equals(property)) ? null
                    : object.child(set.classFqn(), property, false, checks.read(), sources.ctx());
            String target = ConstraintReads.targetOf(set.classFqn(), property, sources.ctx());
            if (child == null || target == null
                    || !CheckedObject.constrained(target, read.getValue(), List.of(), sources.ctx())) {
                continue;
            }
            if (checks.read().dated(property)) {
                throw new NotImplementedException(CatalogFeature.GRAPH_FETCH, "a checked graph fetch of '"
                        + set.classFqn() + "' whose constraints read '" + property + "' at a date of their own");
            }
            List<TypedGraphTree> each = node(new TypedGraphTree(property, List.of()), set, child, at);
            TypedGraphTree built = each.get(0);
            if (!ruled(built)) {
                continue;
            }
            if (child.shared()) {
                throw new NotImplementedException(CatalogFeature.GRAPH_FETCH,
                        "a checked graph fetch whose constraints read '" + property + "' of '" + set.classFqn()
                                + "', where two objects may have the same one");
            }
            out.add(built.written(built.valueClass(), built.rules(), true));
        }
        return new Tree(out, rules);
    }

    /** {@code nodes} with the checked object of the source {@code set} makes its objects from: what the lines and the
     *  rules read of it and what its own constraints read, and the record it was read from where it was one. It goes
     *  beside the nodes, or under the source an earlier layer wrote. */
    private List<TypedGraphTree> withSource(List<TypedGraphTree> nodes,
            @com.legend.base.Nullable List<TypedGraphTree.Rule> rules, ClassSources.PureSet set) {
        if (merges.made(set)) {
            throw new Cannot("the source a merged object is made from, which is of several records");
        }
        ExplodedSets.Exploded explosion = exploded.of(set);
        Type.ClassType source = explosion == null ? set.from() : explosion.written().from();
        String from = source.fqn();
        if (!ofRecords && !mappedInPure(from)) {
            // read from a store that has no record: legend-engine's tests say nothing of a source there, so none
            return nodes.stream().filter(t -> !TypedSerializeGraph.SOURCE.equals(t.property())).toList();
        }
        ConstraintReads reads = new ConstraintReads();
        read(nodes, rules, List.of(reads));
        if (explosion != null) {
            // whatever is asked of an exploded object, its source shows what each line of its set reads
            reads = explosion.ofOwner(reads);
            for (TypedSpec line : explosion.written().ctor().properties().values()) {
                ConstraintReads.read(over(new TypedVariable(explosion.written().srcVar(), ExprType.one(source)),
                        sources.callsInlined(line)), List.of(reads));
            }
        }
        reads.add(CheckedObject.root().checks(from, List.of(), sources.ctx(), sources::constraintFunctions).read());
        List<TypedGraphTree> kids = new ArrayList<>(asked(reads, from));
        if (ofRecords) {
            kids.add(itself(TypedSerializeGraph.RECORD, source, List.of(
                    new TypedGraphTree(TypedSerializeGraph.RECORD_NUMBER, List.of(), "number"),
                    new TypedGraphTree(TypedSerializeGraph.RECORD_TEXT, List.of(), "record"))));
        }
        TypedVariable x = new TypedVariable("_g" + fresh.getAsInt(), ExprType.one(set.from()));
        return under(nodes, new TypedGraphTree(TypedSerializeGraph.SOURCE, kids, TypedSerializeGraph.SOURCE, List.of(),
                false, null, over(x, explosion == null ? x : new TypedPropertyAccess(x, explosion.owner(),
                        ExprType.one(source))), null, null, false));
    }

    /** Whether the class a set maps from is itself made by a set, where it is read. */
    private boolean mappedInPure(String classFqn) {
        StoreResolver.Context in = java.util.Objects.requireNonNull(sourceContext);
        try {
            return sources.pureSet(dispatch.apply(in, classFqn), classFqn, null, in) != null;
        } catch (MappingResolutionException unmapped) {
            return false;
        }
    }

    /** {@code nodes} with {@code source} under the innermost source they hold, or beside them where they hold none. */
    private static List<TypedGraphTree> under(List<TypedGraphTree> nodes, TypedGraphTree source) {
        List<TypedGraphTree> out = new ArrayList<>();
        boolean placed = false;
        for (TypedGraphTree t : nodes) {
            if (TypedSerializeGraph.SOURCE.equals(t.property())) {
                placed = true;
                out.add(new TypedGraphTree(t.property(), under(t.children(), source), t.alias(), t.args(), t.sweep(),
                        t.subTypeFqn(), t.value(), t.valueClass(), t.rules(), t.defectsOnly()));
            } else {
                out.add(t);
            }
        }
        if (!placed) {
            out.add(source);
        }
        return out;
    }

    /** An object written under {@code key} over the same row, with {@code kids}. */
    private TypedGraphTree itself(String key, Type.ClassType of, List<TypedGraphTree> kids) {
        TypedVariable x = new TypedVariable("_g" + fresh.getAsInt(), ExprType.one(of));
        return new TypedGraphTree(key, kids, key, List.of(), false, null, over(x, x), null, null, false);
    }

    /** What {@code nodes} and {@code rules}, written over the objects {@code of}, read of them. */
    private static void read(List<TypedGraphTree> nodes, @com.legend.base.Nullable List<TypedGraphTree.Rule> rules,
            List<ConstraintReads> of) {
        if (rules != null) {
            for (TypedGraphTree.Rule r : rules) {
                ConstraintReads.read(r.predicate(), of);
                if (r.message() != null) {
                    ConstraintReads.read(r.message(), of);
                }
            }
        }
        for (TypedGraphTree t : nodes) {
            TypedLambda value = t.value();
            if (value == null) {
                read(t.children(), t.rules(), of.stream().map(o -> o.child(t.property())).toList());
            } else if (GraphEmission.ownObject(value)) {
                read(t.children(), t.rules(), of);
            } else {
                read(t.children(), t.rules(), ConstraintReads.read(value, of));
            }
        }
    }

    /** {@code reads} of {@code classFqn} as a tree of its own properties: what is read of an object, as it holds it. */
    private List<TypedGraphTree> asked(ConstraintReads reads, String classFqn) {
        List<TypedGraphTree> out = new ArrayList<>();
        for (var read : reads.children().entrySet()) {
            var p = sources.ctx().findProperty(classFqn, read.getKey()).orElse(null);
            if (!(p instanceof com.legend.compiler.element.Property.Stored) || reads.dated(read.getKey())) {
                continue;
            }
            String target = ConstraintReads.targetOf(classFqn, read.getKey(), sources.ctx());
            List<TypedGraphTree> below = target == null ? List.of() : asked(read.getValue(), target);
            if (target == null || !below.isEmpty()) {
                out.add(new TypedGraphTree(read.getKey(), below));
            }
        }
        return out;
    }

    private static boolean ruled(TypedGraphTree node) {
        return node.rules() != null && !node.rules().isEmpty() || node.children().stream().anyMatch(SourceQueries::ruled);
    }

    /** A constraint's function of an object {@code set} makes, over the object it makes it of. */
    private TypedLambda rule(ClassSources.Derived d, ClassSources.PureSet set) {
        TypedVariable v = new TypedVariable("_g" + fresh.getAsInt(), ExprType.one(set.from()));
        Map<String, Val> env = new HashMap<>(Map.of(A_SETS_CODE, new Plain(v), d.thisVar(), new Mapped(v, set)));
        return over(v, plain(d.body(), env));
    }

    /** A rule an earlier layer wrote, read through the next mapping. */
    private TypedGraphTree.Rule again(TypedGraphTree.Rule r, ClassSources.PureSet set) {
        TypedLambda message = r.message();
        return new TypedGraphTree.Rule(r.id(), r.externalId(), r.level(), r.definer(), again(r.predicate(), set),
                message == null ? null : again(message, set));
    }

    private TypedLambda again(TypedLambda l, ClassSources.PureSet set) {
        TypedVariable v = new TypedVariable("_g" + fresh.getAsInt(), ExprType.one(set.from()));
        return over(v, plain(l.body().get(0), new HashMap<>(Map.of(A_SETS_CODE, new Plain(v),
                l.parameters().get(0), new Mapped(v, set)))));
    }

    /** A node an earlier layer wrote: its value, read through the next mapping. */
    private List<TypedGraphTree> again(TypedGraphTree t, ClassSources.PureSet set) {
        TypedLambda l = java.util.Objects.requireNonNull(t.value());
        TypedVariable v = new TypedVariable("_g" + fresh.getAsInt(), ExprType.one(set.from()));
        Val value = eval(l.body().get(0), new HashMap<>(Map.of(A_SETS_CODE, new Plain(v),
                l.parameters().get(0), new Mapped(v, set))));
        if (value instanceof Mapped m && TypedSerializeGraph.SOURCE.equals(t.property())) {
            // a source that is itself made by a set: its class's own checks, over what it is made from
            Tree kids = tree(t.children(), m.set(), t.rules() != null ? t.rules() : CheckedObject.root(), m.at());
            List<TypedGraphTree.Rule> rules = kids.rules() == null ? List.of() : kids.rules();
            return List.of(TypedGraphTree.of(t.property(), over(v, v), m.set().classFqn(), kids.nodes())
                    .written(t.valueClass() != null ? t.valueClass() : m.set().classFqn(), rules, false));
        }
        List<TypedGraphTree> out = new ArrayList<>();
        for (Val part : parts(value, set, t)) {
            if (part instanceof Mapped m) {
                Tree kids = tree(t.children(), m.set(), t.rules(), m.at());
                out.add(written(t.property(), v, m, t.valueClass(), kids.nodes(), kids.rules(), t.defectsOnly()));
            } else {
                out.add(written(t.property(), v, part, t.valueClass(), t.children(), t.rules(), t.defectsOnly()));
            }
        }
        return out;
    }

    /** The parts of a node's value: a node each, under the one key. */
    private List<? extends Val> parts(Val value, ClassSources.PureSet set, TypedGraphTree t) {
        if (!(value instanceof Several s)) {
            return List.of(value);
        }
        var p = sources.ctx().findProperty(set.classFqn(), t.property()).orElse(null);
        if (p != null && p.multiplicity() instanceof Multiplicity.Bounded b && b.isToOne()) {
            throw new Cannot("one object that several lines, or several members of a union, may each give");
        }
        return s.parts();
    }

    /** The nodes of {@code t}: one, or one for each part of its value. */
    private List<TypedGraphTree> node(TypedGraphTree t, ClassSources.PureSet set, @com.legend.base.Nullable CheckedObject under,
            List<TypedSpec> at) {
        if (t.subTypeFqn() != null) {
            // the objects of one set are all of its class: the tree is theirs, or none of it is
            if (!sources.ctx().isSubtype(set.classFqn(), t.subTypeFqn())) {
                return List.of();
            }
            return tree(t.children(), set, under, at).nodes();
        }
        TypedVariable v = new TypedVariable("_g" + fresh.getAsInt(), ExprType.one(set.from()));
        List<TypedSpec> passed = t.args().isEmpty() && !t.sweep() ? passed(set, at, t.property()) : List.of();
        Val value = asked(t, property(t, set, v, at, passed));
        String key = t.alias() != null ? t.alias() : passedKey(set, t, passed);
        if (value instanceof Several s) {
            if (under != null || t.rules() != null) {
                throw new Cannot("a checked property that several lines, or several members of a union, give");
            }
            List<TypedGraphTree> each = new ArrayList<>();
            for (Val part : parts(s, set, t)) {
                Mapped m = (Mapped) part;
                Tree kids = tree(t.children().isEmpty() ? sources.scalarTree(m.set()) : t.children(), m.set(), null,
                        m.at());
                each.add(written(key, v, m, m.set().classFqn(), kids.nodes(), kids.rules(), t.defectsOnly()));
            }
            return each;
        }
        if (empty(base(value)) && sources.ctx().findProperty(set.classFqn(), t.property()).isPresent()) {
            return List.of(nothing(t, key, set, v));
        }
        boolean list = t.args().isEmpty() && !t.sweep() && sources.ctx().findProperty(set.classFqn(), t.property())
                .filter(p -> !(p.multiplicity() instanceof Multiplicity.Bounded b && b.isToOne())).isPresent();
        if (value instanceof Mapped m) {
            List<TypedGraphTree> asked = t.children().isEmpty() ? sources.scalarTree(m.set()) : t.children();
            Tree kids = tree(asked, m.set(), t.rules() != null ? t.rules() : under, m.at());
            return List.of(written(key, v, value, t.valueClass() != null ? t.valueClass() : m.set().classFqn(),
                    kids.nodes(), kids.rules(), t.defectsOnly(), list));
        }
        TypedSpec n = ((Plain) value).n();
        String cls = Type.asClassType(n.info().type()) instanceof Type.ClassType c ? c.fqn() : null;
        if (cls == null && !t.children().isEmpty()) {
            throw new Cannot("a tree below a value of no class");
        }
        if (cls == null && list) {
            // one value of a property that holds many is its list
            value = new Plain(toOne(n) ? listOf(n) : n);
        }
        return List.of(written(key, v, value, t.valueClass(), cls == null ? List.of() : plainTree(t.children(), cls),
                t.rules(), t.defectsOnly(), cls != null && list));
    }

    /** The list of the one value {@code n} is, empty where it is not there. */
    private TypedSpec listOf(TypedSpec n) {
        ExprType many = new ExprType(n.info().type(), Multiplicity.Bounded.ZERO_MANY);
        TypedSpec list = new TypedCollection(List.of(n.withInfo(ExprType.one(n.info().type()))), many);
        return n.info().multiplicity() instanceof Multiplicity.Bounded b && b.lower() > 0 ? list
                : new TypedIf(new TypedNativeCall(new Callees(sources.ctx()).isNotEmpty(), List.of(n),
                        ExprType.one(Type.Primitive.BOOLEAN)), list, java.util.Optional.of(new TypedCollection(List.of(), many)), many);
    }

    /** Of {@code value}, the objects of the classes {@code t} asks for. */
    private Val asked(TypedGraphTree t, Val value) {
        if (value instanceof Several s) {
            List<Mapped> asked = s.parts().stream().filter(p -> askedOf(t, p.set())).toList();
            return asked.isEmpty() ? new Plain(new TypedCollection(List.of(), s.parts().get(0).base().info()))
                    : asked.size() == 1 ? asked.get(0) : new Several(asked);
        }
        return value instanceof Mapped m && !askedOf(t, m.set()) ? new Plain(new TypedCollection(List.of(), m.base().info()))
                : value;
    }

    /** Whether {@code t} asks for objects of the class {@code set} maps: where it asks for those of subtypes alone, one of
     *  theirs. */
    private boolean askedOf(TypedGraphTree t, ClassSources.PureSet set) {
        return t.children().isEmpty() || t.children().stream().anyMatch(k -> k.subTypeFqn() == null
                || sources.ctx().isSubtype(set.classFqn(), k.subTypeFqn()));
    }

    /** The values of the plain lists {@code objects}, held by a JSON record, each hold under {@code property}, in one;
     *  null where the property is no such list. */
    private @com.legend.base.Nullable TypedSpec inOne(TypedSpec objects, String property, Type value) {
        if (!(Type.asClassType(objects.info().type()) instanceof Type.ClassType of) || !ofARecord(of.fqn()) || made(objects)
                || Type.asClassType(value) instanceof Type.ClassType || sources.ctx().findProperty(of.fqn(), property)
                        .filter(p -> !(p.multiplicity() instanceof Multiplicity.Bounded b && b.isToOne())).isEmpty()) {
            return null;
        }
        ExprType each = new ExprType(new Type.ClassType(com.legend.compiler.element.type.PlatformTypes.ANY),
                Multiplicity.Bounded.ZERO_MANY);
        TypedSpec rows = new TypedPropertyAccess(objects, JsonSourceFrame.EACH + property, each);
        TypedVariable e = new TypedVariable("_e" + fresh.getAsInt(), ExprType.one(each.type()));
        TypedSpec one = new TypedPropertyAccess(e, JsonSourceFrame.VALUE, ExprType.one(value));
        // an object with an empty list has no value there
        return new TypedMap(new TypedFilter(rows, over(e, new TypedNativeCall(new Callees(sources.ctx()).isNotEmpty(),
                List.of(one.withInfo(new ExprType(value, Multiplicity.Bounded.ZERO_ONE))),
                ExprType.one(Type.Primitive.BOOLEAN))), each, TypedFilter.Stamp.NONE), over(e, one),
                new ExprType(value, Multiplicity.Bounded.ZERO_MANY));
    }

    /** Whether {@code objects} are of a transform's own making, not of the source. */
    private static boolean made(TypedSpec objects) {
        return objects instanceof TypedNewInstance || !objects.children().isEmpty() && made(objects.children().get(0));
    }

    /** Whether the objects of {@code classFqn} the source reaches are held by its JSON records. */
    private boolean ofARecord(String classFqn) {
        try {
            return ofRecords && !sources.binds(dispatch.apply(java.util.Objects.requireNonNull(sourceContext), classFqn),
                    classFqn);
        } catch (MappingResolutionException unmapped) {
            return true;
        }
    }

    /** The node of {@code value}, an expression over {@code v}: the source's own node where the value is one of its
     *  properties and all below it is read off the rows that property reaches; else a node that holds the value. */
    private TypedGraphTree written(String key, TypedVariable v, Val value, @com.legend.base.Nullable String as,
            List<TypedGraphTree> kids, @com.legend.base.Nullable List<TypedGraphTree.Rule> rules, boolean defects) {
        return written(key, v, value, as, kids, rules, defects, false);
    }

    private TypedGraphTree written(String key, TypedVariable v, Val value, @com.legend.base.Nullable String as,
            List<TypedGraphTree> kids, @com.legend.base.Nullable List<TypedGraphTree.Rule> rules, boolean defects,
            boolean list) {
        boolean own = value instanceof Mapped o && Pipelines.unwrapToOne(o.base()) instanceof TypedVariable;
        TypedSpec n = value instanceof Mapped m ? own && m.when() != null ? new TypedIf(m.when(),
                Pipelines.unwrapToOne(m.base()), java.util.Optional.empty(), new ExprType(m.base().info().type(),
                        Multiplicity.Bounded.ZERO_ONE)) : m.child() : ((Plain) value).n();
        if (list && toOne(n)) {
            // one object under a property of many is a list of one
            String cls = as != null ? as : ((Type.ClassType) java.util.Objects.requireNonNull(
                    Type.asClassType(n.info().type()))).fqn();
            own |= Pipelines.unwrapToOne(n) instanceof TypedVariable;
            TypedSpec many = own ? n : conditions.conditioned(n.withInfo(new ExprType(n.info().type(),
                    Multiplicity.Bounded.ZERO_MANY)), v);
            return new TypedGraphTree(key, kids, key, List.of(), own, null, over(v, many), cls, rules, defects);
        }
        TypedSpec read = Pipelines.unwrapToOne(n);
        // the source's own node is written as the source declares it: one that its class declares otherwise is held
        boolean plain = (rules == null || rules.isEmpty()) && kids.stream().allMatch(SourceQueries::readOffItsRows)
                && toOne(read) == toOne(n) && !(read instanceof TypedPropertyAccess pa
                        && Type.asClassType(pa.source().info().type()) instanceof Type.ClassType of
                        && toOne(n) != sources.ctx().findProperty(of.fqn(), pa.property())
                                .map(p -> p.multiplicity() instanceof Multiplicity.Bounded b && b.isToOne())
                                .orElse(toOne(n)));
        // what orders the objects is held beside them, never one of their own leaves
        if (plain && !key.startsWith(UnionQueries.KEY) && read instanceof TypedPropertyAccess pa && pa.source() == v) {
            return new TypedGraphTree(pa.property(), kids, key, List.of(), false, null, null, as, rules, defects);
        }
        String cls = as != null ? as : Type.asClassType(n.info().type()) instanceof Type.ClassType c ? c.fqn() : null;
        return TypedGraphTree.of(key, over(v, own || cls == null && GraphEmission.ofOnes(n) ? n : conditions.conditioned(n, v)), cls, kids)
                .written(cls, rules, defects);
    }

    /** Whether {@code node} is read off the rows its owner's property reaches with no value computed of them: a
     *  plain node, and an object written under a key whose own nodes all are. */
    private static boolean readOffItsRows(TypedGraphTree node) {
        TypedLambda value = node.value();
        return value == null || GraphEmission.ownObject(value) && GraphEmission.there(value) == null && (node.rules() == null || node.rules().isEmpty())
                && node.children().stream().allMatch(SourceQueries::readOffItsRows);
    }

    /** {@code nodes}, a tree of the plain class {@code classFqn}: each association it reaches a set mapped in Pure
     *  through is written over that set's source; the rest is as it was. */
    private List<TypedGraphTree> plainTree(List<TypedGraphTree> nodes, String classFqn) {
        if (context.isNone()) {
            return nodes;
        }
        List<TypedGraphTree> out = new ArrayList<>();
        boolean changed = false;
        for (TypedGraphTree t : nodes) {
            TypedGraphTree now = t;
            if (t.value() == null && t.subTypeFqn() == null) {
                TypedVariable v = new TypedVariable("_g" + fresh.getAsInt(), ExprType.one(new Type.ClassType(classFqn)));
                Val to = linkedFrom(v, t.property(), t.args(), t.sweep());
                String target = ConstraintReads.targetOf(classFqn, t.property(), sources.ctx());
                if (to instanceof Mapped m) {
                    Tree kids = tree(t.children().isEmpty() ? sources.scalarTree(m.set()) : t.children(), m.set(),
                            null, m.at());
                    now = written(t.alias() != null ? t.alias() : sources.graphKey(classFqn, t), v, to,
                            m.set().classFqn(), kids.nodes(), kids.rules(), t.defectsOnly());
                } else if (target != null && !t.children().isEmpty()) {
                    List<TypedGraphTree> kids = plainTree(t.children(), target);
                    now = kids == t.children() ? t : new TypedGraphTree(t.property(), kids, t.alias(), t.args(),
                            t.sweep(), t.subTypeFqn(), null, t.valueClass(), t.rules(), t.defectsOnly());
                }
            }
            changed |= now != t;
            out.add(now);
        }
        return changed ? out : nodes;
    }

    /** A property whose transform is {@code []}: no value, and no object whatever its tree. */
    private TypedGraphTree nothing(TypedGraphTree t, String key, ClassSources.PureSet set, TypedVariable v) {
        var p = sources.ctx().findProperty(set.classFqn(), t.property()).orElseThrow();
        Type type = Type.asClassType(p.type()) instanceof Type.ClassType ? Type.Primitive.STRING : p.type();
        boolean one = p.multiplicity() instanceof Multiplicity.Bounded b && b.isToOne();
        return TypedGraphTree.of(key, over(v, new TypedCollection(List.of(),
                new ExprType(type, one ? Multiplicity.Bounded.ZERO_ONE : Multiplicity.Bounded.ZERO_MANY))), null,
                List.of());
    }

    /** The key of a dated property written with no date, of objects read at one: the date it is read at, as the
     *  relational graph writes it. */
    private String passedKey(ClassSources.PureSet set, TypedGraphTree t, List<TypedSpec> passed) {
        var p = sources.ctx().findProperty(set.classFqn(), t.property()).orElse(null);
        if (!passed.isEmpty() && p != null && Type.asClassType(p.type()) instanceof Type.ClassType c) {
            var target = com.legend.compiler.element.Temporal.strategyOf(sources.ctx(), c.fqn());
            TypedSpec date = passed.get(passed.size() == 2
                    && target != com.legend.compiler.element.MilestoningStrategy.PROCESSING ? 1 : 0);
            if (date instanceof com.legend.compiler.spec.typed.TypedCDate cd) {
                return t.property() + "(%" + cd.value().canonicalText() + ")";
            }
        }
        return sources.graphKey(set.classFqn(), t);
    }

    private Val property(TypedGraphTree t, ClassSources.PureSet set, TypedVariable v, List<TypedSpec> at,
            List<TypedSpec> passed) {
        TypedSpec e = mapped(set, t.property(), set.ctor().properties().get(t.property()));
        if (e != null) {
            if (!t.args().isEmpty() || t.sweep()) {
                e = at(set, t.property(), t.args(), t.sweep());
            } else if (!passed.isEmpty() && passesOnADatedProperty(set, e)) {
                e = at(set, t.property(), passed, false);
            }
            try {
                return new Transforms(set, t.property(), v, several -> asked(t, several)).of(e);
            } catch (Cannot why) {
                throw refused(set, t.property(), why);
            }
        }
        ClassSources.Derived d = sources.derived(set.classFqn(), t.property(), t.args().size());
        if (d != null) {
            Map<String, Val> env = new HashMap<>();
            env.put(A_SETS_CODE, new Plain(v));
            env.put(d.thisVar(), new Mapped(v, set, at));
            for (int i = 0; i < t.args().size(); i++) {
                env.put(d.params().get(i), new Plain(t.args().get(i)));
            }
            return eval(d.body(), env);
        }
        Val to = linked(v, set.mappingFqn(), set.classFqn(), set, t.property(),
                t.args().isEmpty() && !t.sweep() ? passed : t.args(), t.sweep());
        if (to != null) {
            return to;
        }
        TypedSpec date = ownDate(new Mapped(v, set, at), t.property(), ExprType.one(Type.Primitive.DATE));
        if (date != null) {
            return new Plain(date);
        }
        var p = sources.ctx().findProperty(set.classFqn(), t.property()).orElse(null);
        if (p == null || !(p.multiplicity() instanceof Multiplicity.Bounded b) || b.lower() > 0) {
            throw new Cannot("property " + t.property() + " has no transform");
        }
        return new Plain(new TypedCollection(List.of(), new ExprType(p.type(), Multiplicity.Bounded.ZERO_ONE)));
    }

    /** The natives that hand on the objects they are given: some of them, or all in another order. */
    private static final Set<FunctionId> KEEPS = ids(Pure.AT_COLLECTION_FIRST, Pure.AT_COLLECTION_HEAD,
            Pure.AT_COLLECTION_LAST, Pure.AT_COLLECTION_AT, Pure.AT_MULTIPLICITY_TO_ONE,
            Pure.AT_MULTIPLICITY_TO_ONE_MANY, Pure.AT_COLLECTION_TAKE, Pure.AT_COLLECTION_DROP,
            Pure.AT_COLLECTION_SLICE, Pure.AT_COLLECTION_LIMIT, Pure.AT_COLLECTION_INIT, Pure.AT_COLLECTION_TAIL,
            Pure.AT_COLLECTION_REVERSE, Pure.AT_COLLECTION_REMOVE_DUPLICATES, Pure.AT_COLLECTION_DISTINCT,
            Pure.AT_COLLECTION_SORT, Pure.AT_COLLECTION_SORT_BY);
    /** The natives that answer one value of the objects they are given. */
    private static final Set<FunctionId> SUMS = ids(Pure.AT_COLLECTION_SIZE, Pure.AT_COLLECTION_COUNT,
            Pure.AT_COLLECTION_IS_EMPTY, Pure.AT_COLLECTION_IS_NOT_EMPTY, Pure.AT_COLLECTION_EXISTS,
            Pure.AT_COLLECTION_FOR_ALL);

    @SafeVarargs
    private static Set<FunctionId> ids(List<FunctionId>... natives) {
        Set<FunctionId> out = new java.util.LinkedHashSet<>();
        for (List<FunctionId> n : natives) {
            out.addAll(n);
        }
        return java.util.Collections.unmodifiableSet(out);
    }

    private Val call(TypedNativeCall c, Map<String, Val> env) {
        if (c.args().isEmpty()) {
            return new Plain(c);
        }
        if (concatenates(c)) {
            List<Val> each = c.args().stream().map(a -> eval(a, env)).toList();
            if (each.stream().anyMatch(v -> !(v instanceof Plain))) {
                return together(each);
            }
        }
        Val head = eval(c.args().get(0), env);
        if (head instanceof Plain h) {
            List<TypedSpec> args = new ArrayList<>();
            args.add(h.n());
            for (TypedSpec a : c.args().subList(1, c.args().size())) {
                args.add(plain(a, env));
            }
            return new Plain(c.withChildren(args));
        }
        if (head instanceof Several of) {
            if (!SUMS.contains(c.callee().id())) {
                throw new Cannot("objects of several sets put together, given to " + c.callee().qualifiedName());
            }
            return ofParts(c, of, env);
        }
        Mapped m = (Mapped) head;
        String name = c.callee().qualifiedName();
        if (name.equals(Pure.LEGACY_LOCAL_PROPERTY_FQN) && c.args().size() == 2
                && c.args().get(1) instanceof com.legend.compiler.spec.typed.TypedCString local) {
            return read(m, local.value());
        }
        FunctionId id = c.callee().id();
        if (Pipelines.unwrapToOne(m.base()) instanceof TypedVariable && SUMS.contains(id)) {
            TypedSpec own = ofOne(c, m, env);
            if (own != null) {
                return new Plain(own);
            }
        }
        boolean keeps = KEEPS.contains(id);
        if (!keeps && !SUMS.contains(id)) {
            throw new Cannot("an object of " + m.set().classFqn() + " given to " + name);
        }
        List<TypedSpec> args = new ArrayList<>();
        args.add(m.base());
        for (TypedSpec a : c.args().subList(1, c.args().size())) {
            args.add(a instanceof TypedLambda l ? bound(l, m, m.base(), env) : plain(a, env));
        }
        if (toOne(m.base()) && args.size() == 1 && keeps) {
            return m;
        }
        TypedSpec there = exprs.and(m.when(), there(m.base()));
        TypedSpec out = c.withChildren(args);
        boolean isThere = Pure.AT_COLLECTION_IS_NOT_EMPTY.contains(id);
        if (toOne(m.base()) && args.size() == 1 && (isThere || Pure.AT_COLLECTION_IS_EMPTY.contains(id))) {
            TypedSpec is = there == null ? new com.legend.compiler.spec.typed.TypedCBoolean(true,
                    ExprType.one(Type.Primitive.BOOLEAN)) : there;
            return new Plain(isThere ? is : exprs.not(is));
        }
        if (m.when() != null) {
            if (Pure.AT_COLLECTION_EXISTS.contains(id)) {
                return new Plain(java.util.Objects.requireNonNull(exprs.and(m.when(), out)));
            }
            throw new Cannot("a filtered object given to " + name);
        }
        return keeps ? new Mapped(out.withInfo(at(m.base(), c.info())), m.set(), m.at()) : new Plain(out);
    }

    /** What {@code c} answers of the one object {@code m}, a variable's own; null where it is asked below. */
    private @com.legend.base.Nullable TypedSpec ofOne(TypedNativeCall c, Mapped m, Map<String, Val> env) {
        FunctionId id = c.callee().id();
        if (c.args().size() == 1 && (Pure.AT_COLLECTION_SIZE.contains(id) || Pure.AT_COLLECTION_COUNT.contains(id))) {
            TypedSpec one = new com.legend.compiler.spec.typed.TypedCInteger(1L, c.info());
            return m.when() == null ? one : new TypedIf(m.when(), one, java.util.Optional.of(
                    new com.legend.compiler.spec.typed.TypedCInteger(0L, c.info())), c.info());
        }
        if (c.args().size() != 2 || !(c.args().get(1) instanceof TypedLambda l) || l.body().size() != 1) {
            return null;
        }
        Map<String, Val> in = new HashMap<>(env);
        in.put(l.parameters().get(0), new Mapped(m.base(), m.set(), m.at()));
        TypedSpec holds = plain(l.body().get(0), in);
        return Pure.AT_COLLECTION_EXISTS.contains(id) ? exprs.and(m.when(), holds) : m.when() == null ? holds
                : new TypedIf(m.when(), holds, java.util.Optional.of(new com.legend.compiler.spec.typed.TypedCBoolean(
                        true, ExprType.one(Type.Primitive.BOOLEAN))), c.info());
    }

    // ---- the mapping -----------------------------------------------------

    /** In an environment where a set's own source is read: a class there is the source's, read as it is. */
    private static final String SOURCE = "\u0000source";
    /** In an environment where a set's own code is read: a lambda's parameter there is named afresh, so that none
     *  is read as a variable of the query around it. */
    private static final String A_SETS_CODE = "\u0000transform";

    private Val extent(TypedGetAll g) {
        if (g.setId() != null && g.setId().startsWith("\u0000")) {
            return new Plain(g);
        }
        String mapping;
        try {
            mapping = dispatch.apply(context, g.classFqn());
        } catch (MappingResolutionException unmapped) {
            // no one mapping is the class's here, so no Pure set is: whatever reads it there says so
            return new Plain(g);
        }
        ClassSources.PureSet set = setOf(mapping, g.classFqn(), g.setId());
        if (set == null) {
            return new Plain(g);
        }
        ExplodedSets.Exploded explosion = exploded.of(set);
        ClassSources.PureSet written = explosion == null ? set : explosion.written();
        StoreResolver.Context in = sources.contextOf(written, context);
        TypedSpec extent = set.extent();
        if (in == null) {
            in = context;
            extent = rooted(extent, held.apply(sources.jsonSource(written, context)));
            ofRecords = true;
        }
        if (sourceContext != null && !sourceContext.equals(in)) {
            throw new Cannot("two contexts");
        }
        sourceContext = in;
        boolean datedClass = com.legend.compiler.element.Temporal.strategyOf(sources.ctx(), g.classFqn()) != null;
        if (!g.milestoning().isEmpty() || g.versionSweep() || g.forEachDate()) {
            extent = dated(extent, g);
        } else if (!datedClass) {
            extent = everyVersion(extent);
        }
        TypedSpec base = ((Plain) evalIn(extent, envOf(written, SOURCE, new Plain(g)))).n();
        return new Mapped(base, set, datedClass && !g.versionSweep() && !g.forEachDate() ? g.milestoning()
                : List.of());
    }

    /** {@code extent}, the source's, read by a class that keeps no dates: every version of a source that does. */
    private TypedSpec everyVersion(TypedSpec extent) {
        return switch (extent) {
            case TypedGetAll s when s.milestoning().isEmpty() && !s.versionSweep() && !s.forEachDate()
                    && com.legend.compiler.element.Temporal.strategyOf(sources.ctx(), s.classFqn()) != null ->
                    new TypedGetAll(s.classFqn(), List.of(), true, false, s.info(), s.setId());
            case TypedFilter f -> new TypedFilter(everyVersion(f.source()), f.predicate(), f.info(), f.stamp());
            default -> extent;
        };
    }

    /** {@code extent}, the source's, read at the dates {@code g} reads the class at; a source that keeps no dates
     *  has the one version, whatever the date. */
    private TypedSpec dated(TypedSpec extent, TypedGetAll g) {
        return switch (extent) {
            case TypedGetAll s -> {
                var kept = com.legend.compiler.element.Temporal.strategyOf(sources.ctx(), s.classFqn());
                if (kept == null) {
                    yield s;
                }
                if (kept != com.legend.compiler.element.Temporal.strategyOf(sources.ctx(), g.classFqn())) {
                    throw new Cannot("a source that keeps other dates than its class");
                }
                yield new TypedGetAll(s.classFqn(), g.milestoning(), g.versionSweep(), g.forEachDate(), s.info(),
                        s.setId());
            }
            case TypedFilter f -> new TypedFilter(dated(f.source(), g), f.predicate(), f.info(), f.stamp());
            default -> throw new Cannot("a dated extent over " + extent.getClass().getSimpleName());
        };
    }

    /** The transform of the dated {@code property}, a dated property of the source passed on, read at {@code dates} or
     *  for every version. An object that keeps no dates is a version at none. */
    private TypedSpec at(ClassSources.PureSet set, String property, List<TypedSpec> dates, boolean sweep) {
        TypedSpec e = set.ctor().properties().get(property);
        if (e instanceof TypedRefusal r) {
            throw r.atUse();
        }
        if (!(e instanceof TypedNewInstanceCast cast)) {
            throw new Cannot("a dated read of a property that is not the source's own, passed on");
        }
        TypedSpec from = cast.source();
        boolean versions = from instanceof TypedMilestonedAccess ma && ma.sweep() && ma.dates().isEmpty();
        TypedSpec of = from instanceof TypedPropertyAccess pa ? pa.source()
                : versions ? ((TypedMilestonedAccess) from).source() : from;
        if (of == from || !(of instanceof TypedVariable v) || !v.name().equals(set.srcVar())) {
            throw new Cannot("a dated read of a property that is not the source's own, passed on");
        }
        boolean every = sweep && dates.isEmpty();
        TypedSpec read;
        if (com.legend.compiler.element.Temporal.strategyOf(sources.ctx(),
                ((Type.ClassType) java.util.Objects.requireNonNull(Type.asClassType(from.info().type()))).fqn()) == null) {
            if (!every && set.versions().contains(property)) {
                // a version is picked by its own date, and an object that keeps none has none to be picked by
                return new TypedCollection(List.of(), cast.info());
            }
            read = from;
        } else {
            String named = from instanceof TypedPropertyAccess pa ? pa.property()
                    : ((TypedMilestonedAccess) from).property();
            read = new TypedMilestonedAccess(of, named, dates, sweep, from.info());
        }
        return new TypedNewInstanceCast(cast.classFqn(), read, cast.info(), cast.targetSetId());
    }

    private static TypedSpec rooted(TypedSpec n, String id) {
        return n instanceof TypedGetAll g ? new TypedGetAll(g.classFqn(), g.milestoning(), g.versionSweep(),
                g.forEachDate(), g.info(), id) : n.mapChildren(k -> rooted(k, id));
    }

    /** The mapping's own code, read with its own variables. */
    private Val evalIn(TypedSpec transform, Map<String, Val> env) {
        return new Transforms(env).of(transform);
    }

    private Val read(Mapped m, String property) {
        TypedSpec e = m.set().ctor().properties().get(property);
        List<TypedSpec> passed = passed(m.set(), m.at(), property);
        if (e == null) {
            Val to = linked(m.base(), m.set().mappingFqn(), m.set().classFqn(), m.set(), property, passed, false);
            if (to != null) {
                return where(m.when(), to);
            }
            return unmapped(m.set(), property);
        }
        if (!passed.isEmpty() && passesOnADatedProperty(m.set(), e)) {
            return read(m, property, at(m.set(), property, passed, false));
        }
        if (mapped(m.set(), property, e) == null) {
            return unmapped(m.set(), property);   // it passes on a property its source's own mapping leaves out
        }
        try {
            return read(m, property, e);
        } catch (Cannot why) {
            throw refused(m.set(), property, why);
        }
    }

    /** A property {@code set} gives no line is nothing. */
    private Val unmapped(ClassSources.PureSet set, String property) {
        var p = sources.ctx().findProperty(set.classFqn(), property).orElse(null);
        if (p == null) {
            throw new MappingResolutionException("property '" + property + "' of class '" + set.classFqn()
                    + "' is not mapped in mapping '" + set.mappingFqn() + "'", set.classFqn());
        }
        return new Plain(new TypedCollection(List.of(), new ExprType(p.type(), Multiplicity.Bounded.ZERO_ONE)));
    }

    /** The transform {@code e} of {@code property} in {@code m}'s set, over what {@code m} is. */
    private Val read(Mapped m, String property, TypedSpec e) {
        TypedSpec base = m.base();
        String src = m.set().srcVar();
        boolean one = toOne(base);
        if (one && path(base) || path(e, src)) {
            Val v = new Transforms(m.set(), property, base).of(e);
            // a path over an object that is not there is empty of itself
            return each(v, part -> where(!one || path(e, src) ? m.when() : exprs.and(m.when(), there(base)), part));
        }
        TypedVariable v = new TypedVariable("_s" + fresh.getAsInt(), ExprType.one(base.info().type()));
        return each(new Transforms(m.set(), property, v).of(e), body -> read(m, v, body));
    }

    /** {@code body}, a value of the object {@code v} is, of each object {@code m} is. */
    private Val read(Mapped m, TypedVariable v, Val body) {
        TypedSpec base = m.base();
        boolean one = toOne(base);
        TypedSpec bodyN = base(body);
        var fn = new Type.FunctionType(List.of(new Type.Param(base.info().type(), Multiplicity.Bounded.ONE)),
                new Type.Param(bodyN.info().type(), bodyN.info().multiplicity()));
        TypedMap out = new TypedMap(base, new TypedLambda(List.of(v.name()), List.of(bodyN), ExprType.one(fn)),
                new ExprType(bodyN.info().type(), one ? bodyN.info().multiplicity() : Multiplicity.Bounded.ZERO_MANY));
        if (body instanceof Mapped bm) {
            return where(m.when(), new Mapped(out, bm.set(), bm.at()));
        }
        if (path(bodyN)) {
            return where(m.when(), new Plain(out));
        }
        if (!one && !reads(bodyN, v.name())) {
            // the objects are what says how many values there are
            throw new Cannot("nothing of its source, and is read through a navigation to many");
        }
        // a property of an object that is not there is not there, which a computed value does not say of itself
        return where(exprs.and(m.when(), any(base)), new Plain(out));
    }

    /** What says there is one of {@code objects} at least; null where there always is. */
    private @com.legend.base.Nullable TypedSpec any(TypedSpec objects) {
        return objects.info().multiplicity() instanceof Multiplicity.Bounded b && b.lower() > 0 ? null
                : new TypedNativeCall(new Callees(sources.ctx()).isNotEmpty(), List.of(objects),
                        ExprType.one(Type.Primitive.BOOLEAN));
    }

    /** {@code base->filter(keep)}, a filter of a filter written as one. */
    private TypedSpec filter(TypedSpec base, TypedLambda keep, ExprType info, TypedFilter.Stamp stamp) {
        if (!(base instanceof TypedFilter g) || g.source() instanceof TypedGetAll || g.predicate().body().size() != 1
                || keep.body().size() != 1 || g.stamp() != stamp) {
            return new TypedFilter(base, keep, info, stamp);
        }
        String p = g.predicate().parameters().get(0);
        var pt = g.predicate().functionType().params().get(0);
        TypedSpec also = renamed(keep.body().get(0), keep.parameters().get(0),
                new TypedVariable(p, new ExprType(pt.type(), pt.multiplicity())));
        return new TypedFilter(g.source(), typed(p, g.source(),
                List.of(java.util.Objects.requireNonNull(exprs.and(g.predicate().body().get(0), also)))), info, stamp);
    }

    private static TypedSpec renamed(TypedSpec n, String from, TypedVariable to) {
        return n instanceof TypedVariable v && v.name().equals(from) ? to : n.mapChildren(k -> renamed(k, from, to));
    }

    /** What says {@code object}, one at most, is there; null where it always is. */
    private @com.legend.base.Nullable TypedSpec there(TypedSpec object) {
        return Pipelines.unwrapToOne(object) instanceof TypedVariable || !toOne(object)
                || ((Multiplicity.Bounded) object.info().multiplicity()).lower() > 0 ? null
                : new TypedNativeCall(new Callees(sources.ctx()).isNotEmpty(), List.of(object),
                        ExprType.one(Type.Primitive.BOOLEAN));
    }

    /** {@code v} where {@code when} holds, and nothing where it does not. */
    private Val where(@com.legend.base.Nullable TypedSpec when, Val v) {
        if (when == null) {
            return v;
        }
        if (v instanceof Mapped m) {
            TypedLambda kept = typed("_w" + fresh.getAsInt(), m.child(), List.of(when));
            return new Mapped(m.base(), m.set(), exprs.and(when, m.when()),
                    new TypedFilter(m.child(), kept, m.child().info(), TypedFilter.Stamp.NONE), m.at());
        }
        TypedSpec value = ((Plain) v).n();
        return new Plain(new TypedIf(when, value, java.util.Optional.empty(), new ExprType(value.info().type(),
                toOne(value) ? Multiplicity.Bounded.ZERO_ONE : Multiplicity.Bounded.ZERO_MANY)));
    }

    /** The set {@code classFqn} is mapped by, or the one its merge makes; null where neither is of Pure sets. */
    private ClassSources.@com.legend.base.Nullable PureSet setOf(String mappingFqn, String classFqn,
            @com.legend.base.Nullable String setId) {
        ClassSources.PureSet set = sources.pureSet(mappingFqn, classFqn, setId, context);
        var merge = set != null ? null : sources.mergeOf(mappingFqn, classFqn);
        if (merge == null && (set == null || set.exploded().isEmpty())) {
            return set;
        }
        try {
            if (merge == null) {
                return exploded.exploded(java.util.Objects.requireNonNull(set));
            }
            return merges.merged(mappingFqn, classFqn, merge);
        } catch (Cannot why) {
            throw new NotImplementedException(why.feature, "class '" + classFqn + "' as '" + mappingFqn
                    + (merge != null ? "' merges it" : "' explodes it") + " is not supported yet: " + why.what);
        }
    }

    // ---- an association between sets ---------------------------------------

    /** {@code values} seen through {@code to}, kept by its own ~filter. */
    private Val seen(TypedSpec values, ClassSources.PureSet to) {
        List<TypedSpec> at = Pipelines.unwrapToOne(values) instanceof TypedMilestonedAccess ma && !ma.sweep()
                ? ma.dates() : List.of();
        if (to.extent() instanceof TypedFilter f) {
            TypedSpec shown = filtered(values, f, to);
            return toOne(values) ? new Mapped(values, to, holds(values, f, to), shown, at) : new Mapped(shown, to, at);
        }
        return new Mapped(values, to, at);
    }

    /** The dates a dated property of the objects {@code set} makes, read at {@code at}, is read at where it names
     *  none: theirs, where its class keeps the same dates. */
    private List<TypedSpec> passed(ClassSources.PureSet set, List<TypedSpec> at, String property) {
        if (at.isEmpty()) {
            return List.of();
        }
        var p = sources.ctx().findProperty(set.classFqn(), property).orElse(null);
        if (p == null || !(Type.asClassType(p.type()) instanceof Type.ClassType c)) {
            return List.of();
        }
        var target = com.legend.compiler.element.Temporal.strategyOf(sources.ctx(), c.fqn());
        var own = com.legend.compiler.element.Temporal.strategyOf(sources.ctx(), set.classFqn());
        if (target == null || own == null) {
            return List.of();
        }
        if (target == own) {
            return at;
        }
        if (own == com.legend.compiler.element.MilestoningStrategy.BITEMPORAL && at.size() == 2) {
            return List.of(at.get(target == com.legend.compiler.element.MilestoningStrategy.PROCESSING ? 0 : 1));
        }
        return List.of();
    }

    /** Whether {@code e} passes on a dated property of the source, every version of it or as the source reads it. */
    private static boolean passesOnADatedProperty(ClassSources.PureSet set, @com.legend.base.Nullable TypedSpec e) {
        if (!(e instanceof TypedNewInstanceCast cast)) {
            return false;
        }
        TypedSpec from = cast.source();
        TypedSpec of = from instanceof TypedPropertyAccess pa ? pa.source()
                : from instanceof TypedMilestonedAccess ma && ma.sweep() && ma.dates().isEmpty() ? ma.source() : null;
        return of instanceof TypedVariable v && v.name().equals(set.srcVar());
    }

    private static boolean generatedDate(String property) {
        return property.equals("businessDate") || property.equals("processingDate");
    }

    /** The date {@code property}, one a dated class has of itself, is for the objects {@code m}; null where it is
     *  not such a property of theirs. */
    private @com.legend.base.Nullable TypedSpec ownDate(Mapped m, String property, ExprType info) {
        var own = com.legend.compiler.element.Temporal.strategyOf(sources.ctx(), m.set().classFqn());
        if (!generatedDate(property) || own == null || m.set().ctor().properties().containsKey(property)) {
            return null;
        }
        if (com.legend.compiler.element.Temporal.strategyOf(sources.ctx(), m.set().from().fqn()) == own) {
            return new TypedPropertyAccess(m.base(), property, through(m.base(), info));
        }
        if (m.at().isEmpty()) {
            return null;
        }
        boolean processing = property.equals("processingDate");
        return m.at().size() == 2 ? m.at().get(processing ? 0 : 1)
                : processing == (own == com.legend.compiler.element.MilestoningStrategy.PROCESSING) ? m.at().get(0)
                : null;
    }

    /** What {@code property} reaches from the plain objects {@code parent}, where it is an association's end whose
     *  other set is mapped in Pure; null where it is not. */
    private @com.legend.base.Nullable Val linkedFrom(TypedSpec parent, String property, List<TypedSpec> dates,
            boolean sweep) {
        if (!(Type.asClassType(parent.info().type()) instanceof Type.ClassType c)
                || sources.associationOf(c.fqn(), property).isEmpty() || context.isNone()) {
            return null;
        }
        String mapping;
        try {
            mapping = dispatch.apply(context, c.fqn());
        } catch (MappingResolutionException unmapped) {
            return null;
        }
        Val to = linked(parent, mapping, c.fqn(), null, property, dates, sweep);
        if (to != null && sourceContext == null) {
            sourceContext = context;
        }
        return to;
    }

    /** What {@code property}, an end of an association between two sets, reaches from {@code parent}: a navigation
     *  between the classes the sets' rows are read from, matched by the association's condition with each property
     *  of a Pure set written as its transform. Null where {@code property} is no such end. */
    private @com.legend.base.Nullable Val linked(TypedSpec parent, String mappingFqn, String classFqn,
            ClassSources.@com.legend.base.Nullable PureSet from, String property, List<TypedSpec> dates,
            boolean sweep) {
        var association = sources.associationOf(classFqn, property).orElse(null);
        if (association == null) {
            return null;
        }
        var end = association.property1().propertyName().equals(property) ? association.property1()
                : association.property2();
        String targetClass = end.targetClassFqn();
        // a link an earlier layer wrote is read through this one as the mapping's own associations are
        ClassSources.SourceLink earlier = sources.linkOf(association);
        AssociationJoins.PredMaterial pm = earlier != null
                ? new AssociationJoins.PredMaterial(earlier.condition(), false, true, null, null)
                : joins.propertyMaterial(mappingFqn, classFqn, association, property, targetClass);
        if (pm == null) {
            return null;
        }
        ClassSources.PureSet to = setOf(mappingFqn, targetClass, pm.targetSetId());
        if (from == null && to == null) {
            return null;
        }
        if (from != null && pm.parentSetId() != null && !pm.parentSetId().equals(from.setId())) {
            throw new MappingResolutionException("property '" + property + "' of class '" + classFqn
                    + "' is not mapped in set '" + from.setId() + "' of mapping '" + mappingFqn
                    + "': its association maps it for set '" + pm.parentSetId() + "'", classFqn);
        }
        String owner = from != null ? from.from().fqn() : classFqn;
        String target = to != null ? to.from().fqn() : targetClass;
        var declared = sources.propertyOf(classFqn, property).orElseThrow();
        ClassSources.SourceLink link = sources.sourceLink(
                List.of(mappingFqn, classFqn, from == null ? "" : String.valueOf(from.setId()), property, context),
                owner, property, target, declared.multiplicity(), association,
                () -> condition(pm, owner, from, target, to),
                () -> to != null ? sourceOf(to) : earlier != null ? earlier.target()
                        : sources.get(mappingFqn, targetClass, pm.targetSetId(), context));
        ExprType reached = new ExprType(new Type.ClassType(target),
                sweep ? Multiplicity.Bounded.ZERO_MANY : declared.multiplicity());
        TypedSpec values = dates.isEmpty() && !sweep
                ? new TypedPropertyAccess(parent, link.property(), through(parent, reached))
                : new TypedMilestonedAccess(parent, link.property(), dates, sweep, reached);
        return to == null ? new Plain(values) : seen(values, to);
    }

    /** The association's condition over the two classes the sets' rows are read from. */
    private TypedLambda condition(AssociationJoins.PredMaterial pm, String owner,
            ClassSources.@com.legend.base.Nullable PureSet from, String target,
            ClassSources.@com.legend.base.Nullable PureSet to) {
        TypedLambda cond = pm.cond();
        TypedVariable a = new TypedVariable("_a" + fresh.getAsInt(), ExprType.one(new Type.ClassType(owner)));
        TypedVariable b = new TypedVariable("_b" + fresh.getAsInt(), ExprType.one(new Type.ClassType(target)));
        Map<String, Val> env = new HashMap<>();
        env.put(A_SETS_CODE, new Plain(a));
        env.put(cond.parameters().get(pm.reverse() ? 1 : 0), from != null ? new Mapped(a, from) : new Plain(a));
        env.put(cond.parameters().get(pm.reverse() ? 0 : 1), to != null ? new Mapped(b, to) : new Plain(b));
        TypedSpec body = plain(sources.callsInlined(cond.body().get(cond.body().size() - 1)), env);
        return new TypedLambda(List.of(a.name(), b.name()), List.of(body), ExprType.one(new Type.FunctionType(
                List.of(new Type.Param(a.info().type(), Multiplicity.Bounded.ONE),
                        new Type.Param(b.info().type(), Multiplicity.Bounded.ONE)),
                new Type.Param(Type.Primitive.BOOLEAN, Multiplicity.Bounded.ONE))));
    }

    /** The rows {@code set} maps from. */
    private ClassSource sourceOf(ClassSources.PureSet set) {
        StoreResolver.Context in = sources.contextOf(set, context);
        if (in == null) {
            return sources.jsonSource(set, context);
        }
        return sources.get(dispatch.apply(in, set.from().fqn()), set.from().fqn(), null, in);
    }

    /** What the target set's own ~filter says of the one value it is given. */
    private TypedSpec holds(TypedSpec value, TypedFilter f, ClassSources.PureSet to) {
        Map<String, Val> in = envOf(to, A_SETS_CODE, new Plain(value));
        in.put(f.predicate().parameters().get(0), new Plain(value));
        TypedSpec here = plain(f.predicate().body().get(0), in);
        return f.source() instanceof TypedFilter g ? java.util.Objects.requireNonNull(exprs.and(holds(value, g, to), here))
                : here;
    }

    /** The target set's own ~filter on the values it is given. */
    private TypedSpec filtered(TypedSpec values, TypedFilter f, ClassSources.PureSet to) {
        TypedSpec of = f.source() instanceof TypedFilter g ? filtered(values, g, to) : values;
        if (!(f.source() instanceof TypedFilter || f.source() instanceof TypedGetAll)) {
            throw new Cannot("a target set over " + f.source().getClass().getSimpleName());
        }
        TypedLambda keep = inner(f.predicate(), envOf(to, A_SETS_CODE, new Plain(values)));
        Multiplicity m = of.info().multiplicity() instanceof Multiplicity.Bounded b && b.isToOne()
                ? Multiplicity.Bounded.ZERO_ONE : Multiplicity.Bounded.ZERO_MANY;
        return filter(of, keep, new ExprType(of.info().type(), m), f.stamp());
    }

    /** The evaluation of one set's own code. */
    private final class Transforms {
        private final Map<String, Val> env;
        private final ClassSources.@com.legend.base.Nullable PureSet set;
        /** What the code is the transform of. */
        private final @com.legend.base.Nullable String property;
        /** Of the objects its lines give, those that are read. */
        private final java.util.function.UnaryOperator<Val> asked;

        Transforms(ClassSources.PureSet set, String property, TypedSpec source) {
            this(set, property, source, java.util.function.UnaryOperator.identity());
        }

        Transforms(ClassSources.PureSet set, String property, TypedSpec source, java.util.function.UnaryOperator<Val> asked) {
            this.set = set;
            this.property = property;
            this.asked = asked;
            this.env = envOf(set, set.srcVar(), new Plain(source));
        }

        Transforms(Map<String, Val> env) {
            this.set = null;
            this.property = null;
            this.asked = java.util.function.UnaryOperator.identity();
            this.env = new HashMap<>(env);
            this.env.put(A_SETS_CODE, new Plain(new TypedVariable("", ExprType.one(Type.Primitive.BOOLEAN))));
        }

        private void lines(TypedSpec n, List<TypedSpec> out) {
            if (concatenates(n)) {
                n.children().forEach(k -> lines(k, out));
            } else {
                out.add(n);
            }
        }

        /** Of a property's several lines, those to a set the root of the property's class is or puts together, where any
         *  is: the others are no value of the property. */
        private List<TypedSpec> toTheRoot(List<TypedSpec> lines) {
            Type declared = property == null || set == null ? null
                    : sources.ctx().findProperty(set.classFqn(), property).map(p -> p.type()).orElse(null);
            List<TypedSpec> kept = new ArrayList<>();
            for (TypedSpec line : lines) {
                if (Pipelines.unwrapToOne(line) instanceof TypedNewInstanceCast c && c.targetSetId() != null) {
                    Set<String> root = sources.rootSets(java.util.Objects.requireNonNull(set).mappingFqn(),
                            declared != null && Type.asClassType(declared) instanceof Type.ClassType of ? of.fqn()
                                    : c.classFqn(), context);
                    if (root != null && !root.contains(c.targetSetId())) {
                        continue;
                    }
                }
                kept.add(line);
            }
            return kept.isEmpty() ? lines : kept;
        }

        Val of(TypedSpec e) {
            TypedSpec all = Pipelines.unwrapToOne(e);
            if (all != e && concatenates(all)) {
                Val v = asked.apply(of(all));
                if (v instanceof Several) {
                    throw new Cannot("one object that several of its lines may each give");
                }
                return v;
            }
            TypedSpec n = e instanceof TypedNativeCall c && Pipelines.unwrapToOne(c) instanceof TypedNewInstanceCast in
                    ? in : e;
            if (n instanceof TypedNewInstanceCast cast) {
                Val v = of(cast.source());
                if (!(v instanceof Plain p)) {
                    throw new Cannot("a cast of a cast");
                }
                ClassSources.PureSet to = setOf(java.util.Objects.requireNonNull(set).mappingFqn(), cast.classFqn(),
                        cast.targetSetId());
                if (to == null && Type.asClassType(p.n().info().type()) instanceof Type.ClassType value) {
                    List<ClassSources.PureSet> union = sources.unionAsOne(
                            java.util.Objects.requireNonNull(set).mappingFqn(), cast.classFqn(), value.fqn(), context);
                    if (union != null && union.size() > 1) {
                        return together(union.stream().map(member -> seen(p.n(), member)).toList());
                    }
                    to = union == null ? null : union.get(0);
                }
                if (to == null) {
                    if (Type.asClassType(p.n().info().type()) instanceof Type.ClassType is
                            && sources.ctx().isSubtype(is.fqn(), cast.classFqn())) {
                        return p;   // the source's own objects, passed on as they are
                    }
                    // one mapped to another class by a set of sets
                    throw new Cannot(CatalogFeature.M2M_NESTED_SET,
                            "a target set that is not mapped in Pure: " + cast.classFqn());
                }
                ExplodedSets.Exploded explosion = exploded.of(to);
                if (explosion != null) {
                    // the elements of the object's own list
                    TypedSpec list = com.legend.compiler.spec.typed.TypedSubst.apply(explosion.list(),
                            Map.of(explosion.written().srcVar(), p.n()));
                    return new Mapped(plain(list, envOf(explosion.written(), A_SETS_CODE, p)), to);
                }
                if (Type.asClassType(p.n().info().type()) instanceof Type.ClassType from
                        && !sources.ctx().isSubtype(from.fqn(), to.from().fqn())) {
                    throw new Cannot("a value of " + from.fqn() + " for a set from " + to.from().fqn());
                }
                return seen(p.n(), to);
            }
            if (concatenates(n)) {
                List<TypedSpec> lines = new ArrayList<>();
                lines(n, lines);
                return together(toTheRoot(lines).stream().map(this::of).toList());
            }
            return eval(n, env);
        }

    }
}
