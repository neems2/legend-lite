// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.resolver;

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
    private static final class Cannot extends RuntimeException {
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

    /** One value given to a union several of whose members may keep it: the object each member makes of it. Their
     *  values are read, each member's and then the next's; nothing else is. */
    record Several(String classFqn, List<Mapped> of) implements Val {
        Cannot refused() {
            return new Cannot(CatalogFeature.M2M_NESTED_SET, "an object of the union that maps '" + classFqn
                    + "', several of whose members may keep it, other than by a value of its properties");
        }
    }

    /** A value as it is. {@code when}: what says there is an object at all that the values are computed of, which a
     *  row of the navigation has to ask, and which a call given all the values together must not be given.
     *  {@code each}: the values, each asking it of its own object, where that can be asked. */
    record Plain(TypedSpec values, @com.legend.base.Nullable TypedSpec when,
            @com.legend.base.Nullable TypedSpec each) implements Val {
        Plain(TypedSpec n) {
            this(n, null, null);
        }

        Plain(TypedSpec values, @com.legend.base.Nullable TypedSpec when) {
            this(values, when, null);
        }

        TypedSpec n() {
            return each != null ? each : when == null ? values : new TypedIf(when, values, java.util.Optional.empty(),
                    new ExprType(values.info().type(), toOne(values) ? Multiplicity.Bounded.ZERO_ONE
                            : Multiplicity.Bounded.ZERO_MANY));
        }
    }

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
    /** The objects of the source each variable is one of. */
    private final Map<String, TypedSpec> objectsOf = new HashMap<>();

    SourceQueries(ClassSources sources, AssociationJoins joins, IntSupplier fresh,
            java.util.function.Function<ClassSource, String> held,
            BiFunction<StoreResolver.Context, String, String> dispatch, StoreResolver.Context context) {
        this.context = context;
        this.joins = joins;
        this.held = held;
        this.dispatch = dispatch;
        this.sources = sources;
        this.fresh = fresh;
    }

    /** {@code n}, a terminal over an object chain, over the source of the set its root class is mapped by; null where
     *  its root class is not mapped in Pure. {@code written}: it is itself such a query over a source, whose reads
     *  are a set's own and not a query's. */
    @com.legend.base.Nullable Written of(TypedSpec n, boolean written) {
        TypedGetAll root = root(n);
        if (root == null || context.isNone()) {
            return null;
        }
        if (!written) {
            refuseWhatAListAnswersOtherwise(n);
        }
        try {
            Val v = eval(n, Map.of());
            // the class's whole objects are its set's own rows
            return sourceContext != null && v instanceof Plain p ? new Written(p.n(), sourceContext) : null;
        } catch (Cannot why) {
            if (sourceContext == null) {
                return null;   // no class mapped in Pure is read
            }
            throw new NotImplementedException(why.feature, "a query over a class mapped in Pure, '"
                    + root.classFqn() + "', reads " + why.what + ", which is not supported yet");
        }
    }

    private void refuseWhatAListAnswersOtherwise(TypedSpec query) {
        String read = sources.answeredOtherwise(query, context);
        if (read != null) {
            throw new NotImplementedException(CatalogFeature.M2M_TRANSFORM_OVER_TO_MANY, read + " is not supported yet");
        }
    }

    /** {@code n}, a chain that ends in objects and is the query itself, over the source: the objects of a class
     *  mapped in Pure are written with the values its set gives one of; null where no class mapped in Pure is read. */
    @com.legend.base.Nullable Written ofObjects(TypedSpec n, boolean written) {
        TypedGetAll root = root(n);
        if (root == null || context.isNone() || n instanceof TypedSerialize || n instanceof TypedGraphFetch) {
            return null;
        }
        if (!written) {
            refuseWhatAListAnswersOtherwise(n);
        }
        try {
            Val v = eval(n, Map.of());
            if (sourceContext == null) {
                return null;
            }
            if (v instanceof Mapped m) {
                Tree tree = tree(sources.scalarTree(m.set()), m.set(), null, null, m.at());
                return new Written(new TypedSerialize(new TypedGraphFetch(m.child(), tree.nodes(), m.child().info(),
                        false, m.set().classFqn(), null), tree.nodes(), java.util.Optional.empty(),
                        ExprType.one(Type.Primitive.STRING)), sourceContext);
            }
            return new Written(((Plain) v).n(), sourceContext);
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
        if (!(extent(all) instanceof Mapped m)) {
            return null;
        }
        List<String> read = new ArrayList<>();
        for (String property : m.set().ctor().properties().keySet()) {
            if (reads(m, property)) {
                read.add(property);
            }
        }
        return read;
    }

    private boolean reads(Mapped m, String property) {
        try {
            if (mapped(m.set(), property, m.set().ctor().properties().get(property)) == null) {
                return false;   // it passes on a property its source's own mapping leaves out
            }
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
        throw new Cannot("a whole object of " + ((Mapped) v).set().classFqn() + " in "
                + n.getClass().getSimpleName());
    }

    private Val eval(TypedSpec n, Map<String, Val> env) {
        Val v = evalAny(n, env);
        if (v instanceof Several several) {
            throw several.refused();
        }
        return v;
    }

    /** {@link #eval}, for what reads a value of each of {@link Several}. */
    private Val evalAny(TypedSpec n, Map<String, Val> env) {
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
                if (s instanceof Mapped m && ofARow(m.base())) {
                    Map<String, Val> in = new HashMap<>(env);
                    in.put(f.predicate().parameters().get(0), new Mapped(m.base(), m.set(), m.at()));
                    in.put(A_FILTERS_CONDITION, MARK);
                    yield new Mapped(m.base(), m.set(), and(m.when(), plain(f.predicate().body().get(0), in)),
                            new TypedFilter(m.child(), condition(f.predicate(), m, m.child(), env), m.child().info(),
                                    f.stamp()), m.at());
                }
                TypedLambda keep = s instanceof Mapped && env.isEmpty() ? sources.placed(f.predicate()) : f.predicate();
                yield withBase(s, base -> filter(base, condition(keep, s, base, env), base.info(), f.stamp()));
            }
            case TypedSortBy sb -> {
                Val s = eval(sb.source(), env);
                yield withBase(together(s, env), base -> new TypedSortBy(base, bound(sb.key(), s, base, env),
                        sb.ascending(), sb.keyAlias(), base.info()));
            }
            case TypedLimit l -> withBase(together(eval(l.source(), env), env),
                    b -> new TypedLimit(b, l.count(), at(b, l.info())));
            case TypedDrop d -> withBase(together(eval(d.source(), env), env),
                    b -> new TypedDrop(b, d.count(), at(b, d.info())));
            case TypedSlice s -> withBase(together(eval(s.source(), env), env),
                    b -> new TypedSlice(b, s.start(), s.stop(), at(b, s.info()), s.function()));
            case TypedDistinct d -> withBase(together(eval(d.source(), env), env),
                    b -> new TypedDistinct(b, d.columns(), at(b, d.info())));
            case TypedMap m -> map(m, env);
            case TypedProject p -> {
                Val s = eval(p.source(), env);
                TypedSpec base = base(s);
                List<TypedFuncCol> cols = new ArrayList<>();
                for (TypedFuncCol c : p.columns()) {
                    cols.add(new TypedFuncCol(c.name(), bound(c.fn(), s, base, env), c.documentation()));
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
                Tree tree = tree(sz.tree(), m.set(), checked ? CheckedObject.root() : null,
                        fetch == null ? null : fetch.rules(), m.at());
                TypedSpec out = new TypedSerialize(new TypedGraphFetch(m.child(), tree.nodes(), m.child().info(),
                        checked, fetch != null && fetch.as() != null ? fetch.as() : m.set().classFqn(),
                        tree.rules()), tree.nodes(), sz.config(), sz.info(), sz.readThroughExecuteValues());
                yield new Plain(out);
            }
            case TypedPropertyAccess pa -> {
                Val s = evalAny(pa.source(), env);
                if (s instanceof Several several) {
                    yield valuesOf(several, pa.property());
                }
                if (s instanceof Mapped m) {
                    if (com.legend.model.ClassMapping.isPrimaryKeyBinding(pa.property())) {
                        yield new Plain(new TypedPropertyAccess(m.base(), pa.property(), pa.info()));
                    }
                    TypedSpec date = ownDate(m, pa.property(), pa.info());
                    yield date != null ? where(m.when(), new Plain(date)) : read(m, pa.property(), env);
                }
                if (empty(((Plain) s).n())) {
                    // a property of nothing is nothing
                    yield new Plain(new TypedCollection(List.of(), new ExprType(pa.info().type(),
                            Multiplicity.Bounded.ZERO_ONE)));
                }
                TypedSpec objects = ((Plain) s).n();
                if (!path(objects) && ofAClass(objects) && ofADocument(objects) && !toOne(objects.children().get(0))) {
                    throw new Cannot(CatalogFeature.M2M_TRANSFORM_OVER_TO_MANY, "a value of some of the objects of a list"
                            + " inside a JSON record");
                }
                Val to = linkedFrom(objects, pa.property(), List.of(), false);
                yield to != null ? to : new Plain(new TypedPropertyAccess(objects, pa.property(),
                        through(objects, pa.info())));
            }
            case TypedMilestonedAccess ma -> {
                Val s = eval(ma.source(), env);
                List<TypedSpec> dates = ma.dates().stream().map(d -> plain(d, env)).toList();
                if (s instanceof Mapped m) {
                    Val to = m.set().ctor().properties().containsKey(ma.property()) ? null
                            : linked(m.base(), m.set().mappingFqn(), m.set().classFqn(), m.set(), ma.property(),
                                    dates, ma.sweep());
                    yield to != null ? where(m.when(), to) : read(m, at(m.set(), ma.property(), dates, ma.sweep()));
                }
                Val to = linkedFrom(((Plain) s).n(), ma.property(), dates, ma.sweep());
                yield to != null ? to : new Plain(new TypedMilestonedAccess(((Plain) s).n(), ma.property(), dates,
                        ma.sweep(), ma.info()));
            }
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
    static ExprType through(TypedSpec source, ExprType info) {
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
        if (v instanceof Several several) {
            throw several.refused();
        }
        return v instanceof Mapped m ? m.base() : ((Plain) v).n();
    }

    /** The values of {@code property} of each member's object, one member's after another's. */
    private Val valuesOf(Several several, String property) {
        TypedSpec all = null;
        for (Mapped m : several.of()) {
            if (!(read(m, property) instanceof Plain p)) {
                throw several.refused();
            }
            ExprType many = new ExprType(p.n().info().type(), Multiplicity.Bounded.ZERO_MANY);
            all = all == null ? p.n() : new TypedNativeCall(new Callees(sources.ctx()).concatenate(),
                    List.of(all, p.n()), many);
        }
        return new Plain(java.util.Objects.requireNonNull(all));
    }

    private static Val withBase(Val v, java.util.function.UnaryOperator<TypedSpec> f) {
        return v instanceof Mapped m ? new Mapped(f.apply(m.base()), m.set(), m.when(),
                m.shown() == null ? null : f.apply(m.shown()), m.at())
                : v instanceof Plain p && p.each() != null ? new Plain(f.apply(p.values()), null, f.apply(p.each()))
                : new Plain(f.apply(((Plain) v).values()), ((Plain) v).when());
    }

    /** {@code l} over an element of {@code of}, whose values are now {@code base}'s. */
    private TypedLambda bound(TypedLambda l, Val of, TypedSpec base, Map<String, Val> env) {
        return lambda(l, of, base, env, false, false);
    }

    private TypedLambda bareOrBound(TypedLambda l, Val of, TypedSpec base, Map<String, Val> env) {
        return lambda(l, of, base, env, true, false);
    }

    /** {@code l}, a filter's condition, bound as {@link #bound}: what it asks is asked to keep an object. */
    private TypedLambda condition(TypedLambda l, Val of, TypedSpec base, Map<String, Val> env) {
        return lambda(l, of, base, env, false, true);
    }

    private TypedLambda lambda(TypedLambda l, Val of, TypedSpec base, Map<String, Val> env, boolean bare,
            boolean condition) {
        String p = l.parameters().get(0);
        String name = env.isEmpty() ? p : "_s" + fresh.getAsInt();
        TypedVariable v = oneOf(base, name);
        Map<String, Val> in = new HashMap<>(env);
        in.put(p, of instanceof Mapped m ? new Mapped(v, m.set(), m.at()) : new Plain(v));
        if (condition) {
            in.put(A_FILTERS_CONDITION, MARK);
        }
        List<TypedSpec> body = new ArrayList<>();
        for (TypedSpec b : l.body()) {
            Val bv = eval(b, in);
            if (bv instanceof Mapped bm) {
                if (!bare || bm.base() != v) {
                    throw new Cannot("a whole object of " + bm.set().classFqn() + " from a lambda");
                }
                body.add(v);
            } else {
                TypedSpec value = ((Plain) bv).n();
                body.add(of instanceof Mapped m ? ofOneThere(value, v, m, condition) : value);
            }
        }
        return typed(name, base, body, l);
    }

    private static TypedLambda typed(String name, TypedSpec base, List<TypedSpec> body, TypedLambda of) {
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

    /** {@code value}, computed of {@code v}, one of {@code of}: nothing where the query's own objects lead to
     *  {@code of} and {@code v} is the row of one that leads to none, which its key says. {@code condition}, whether
     *  it is asked to keep the object. */
    private TypedSpec ofOneThere(TypedSpec value, TypedVariable v, Mapped of, boolean condition) {
        TypedSpec there = ofOthers(value, v, of) ? hasKey(v, of.base()) : null;
        return there == null ? value : condition ? java.util.Objects.requireNonNull(and(there, value))
                : new Plain(value, there).n();
    }

    /** What says {@code one} of {@code objects} is there: that its table's key has a value. Null where the table has
     *  no key, or they are rows of no one table. */
    private @com.legend.base.Nullable TypedSpec hasKey(TypedSpec one, TypedSpec objects) {
        ClassSource of = tableOf(objects);
        if (of == null || sources.stackLeaves(of) != null) {
            return null;
        }
        for (Map.Entry<String, TypedSpec> read : of.bindings().entrySet()) {
            if (com.legend.model.ClassMapping.isPrimaryKeyBinding(read.getKey())) {
                TypedSpec key = new TypedPropertyAccess(one, read.getKey(), new ExprType(read.getValue().info().type(),
                        Multiplicity.Bounded.ZERO_ONE));
                return new TypedNativeCall(new Callees(sources.ctx()).isNotEmpty(), List.of(key),
                        ExprType.one(Type.Primitive.BOOLEAN));
            }
        }
        return null;
    }

    /** What {@code objects}, the source's, are the rows of; null where that is not one table's set. */
    private @com.legend.base.Nullable ClassSource tableOf(TypedSpec objects) {
        TypedSpec n = Pipelines.unwrapToOne(objects);
        if (n instanceof TypedVariable v) {
            TypedSpec of = objectsOf.get(v.name());
            return of == null ? null : tableOf(of);
        }
        if (n instanceof TypedGetAll all) {
            return tableOf(all);
        }
        if (n instanceof TypedPropertyAccess || n instanceof TypedMilestonedAccess) {
            ClassSource from = tableOf(n.children().get(0));
            return from == null ? null : sources.sourceAt(from, List.of(navigated(n)));
        }
        // what filters, sorts, cuts or joins objects hands on the ones it is given
        ClassSource of = null;
        for (TypedSpec k : n.children()) {
            if (k.info().type().equals(n.info().type())) {
                ClassSource one = tableOf(k);
                if (one == null || of != null && of != one) {
                    return null;
                }
                of = one;
            }
        }
        return of;
    }

    private @com.legend.base.Nullable ClassSource tableOf(TypedGetAll all) {
        if (sourceContext == null || all.setId() != null && all.setId().startsWith("\u0000")) {
            return null;
        }
        String mapping;
        try {
            mapping = dispatch.apply(sourceContext, all.classFqn());
        } catch (MappingResolutionException unmapped) {
            return null;   // whatever reads the class says so
        }
        return sources.pureSet(mapping, all.classFqn(), all.setId(), sourceContext) != null
                || sources.unionIn(mapping, all.classFqn(), sourceContext) != null ? null
                : sources.get(mapping, all.classFqn(), all.setId(), sourceContext);
    }

    /** Whether {@code value} is computed of {@code v}, one of what the query's own objects lead to. */
    private static boolean ofOthers(TypedSpec value, TypedVariable v, Mapped of) {
        return !path(value) && reads(value, v.name()) && root(of.base()) != null && navigates(of.base());
    }

    /** {@code value} of what each of the query's own objects leads to, where {@code of}'s objects have no rows of
     *  their own to read it of: a union's, each there once for every member that keeps it, or those of objects kept or
     *  put in order by what they lead to. Null elsewhere. */
    private @com.legend.base.Nullable Val ofEachOwn(Mapped of, java.util.function.Function<Mapped, Val> value) {
        TypedSpec own = of.base();
        boolean numbered = false;
        while (own instanceof TypedPropertyAccess pa) {
            numbered |= joins.synthetics().numberedBranches(pa.property()) != null;
            own = pa.source();
        }
        if (of.when() != null || own == of.base() || navigates(own) || !numbered && !asksOthers(own)
                || FlattenOps.rowCountOpBelow(own)) {
            return null;
        }
        TypedVariable one = oneOf(own, "_s" + fresh.getAsInt());
        TypedSpec body = base(value.apply(new Mapped(ofOne(of.base(), own, one), of.set(), of.at())));
        var fn = new Type.FunctionType(List.of(new Type.Param(own.info().type(), Multiplicity.Bounded.ONE)),
                new Type.Param(body.info().type(), body.info().multiplicity()));
        return new Plain(new TypedMap(own, new TypedLambda(List.of(one.name()), List.of(body), ExprType.one(fn)),
                new ExprType(body.info().type(), Multiplicity.Bounded.ZERO_MANY)));
    }

    /** {@code values}, one computed of each object of a navigation: there is none of an object that is not there. */
    private Plain computed(TypedMap values) {
        TypedSpec of = values.source();
        String name = values.mapper().parameters().get(0);
        TypedSpec there = values.mapper().body().size() != 1 || root(of) != null ? null : hasKey(oneOf(of, name), of);
        return there == null ? new Plain(values, any(of)) : new Plain(values, null, new TypedMap(of, typed(name, of,
                List.of(new Plain(values.mapper().body().get(0), there).n()), values.mapper()), values.info()));
    }

    /** {@code name}, one of {@code objects}. */
    private TypedVariable oneOf(TypedSpec objects, String name) {
        objectsOf.put(name, objects);
        return new TypedVariable(name, ExprType.one(objects.info().type()));
    }

    /** {@code path}, property steps from {@code own}, from {@code one} of them. */
    private TypedSpec ofOne(TypedSpec path, TypedSpec own, TypedVariable one) {
        if (path == own) {
            return one;
        }
        TypedPropertyAccess pa = (TypedPropertyAccess) path;
        TypedSpec from = ofOne(pa.source(), own, one);
        var p = sources.propertyOf(((Type.ClassType) java.util.Objects.requireNonNull(Type.asClassType(
                pa.source().info().type()))).fqn(), SyntheticHeads.realHead(pa.property())).orElseThrow();
        return new TypedPropertyAccess(from, pa.property(), through(from, new ExprType(pa.info().type(),
                p.multiplicity())));
    }

    /** Whether something in {@code n} is read of what an object leads to. */
    private static boolean asksOthers(TypedSpec n) {
        return (n instanceof TypedPropertyAccess || n instanceof TypedMilestonedAccess)
                && Type.asClassType(n.info().type()) instanceof Type.ClassType
                || n.children().stream().anyMatch(SourceQueries::asksOthers);
    }

    /** Whether {@code objects} are what others lead to. */
    private static boolean navigates(TypedSpec objects) {
        return (objects instanceof TypedPropertyAccess || objects instanceof TypedMilestonedAccess
                || objects instanceof TypedMap) || !objects.children().isEmpty() && navigates(objects.children().get(0));
    }

    private Val map(TypedMap m, Map<String, Val> env) {
        return map(eval(m.source(), env), m, env);
    }

    private Val map(Val s, TypedMap m, Map<String, Val> env) {
        TypedLambda l = m.mapper();
        TypedSpec objects = s instanceof Mapped o ? o.base() : s instanceof Plain p && env.containsKey(A_SETS_CODE)
                && ofAClass(p.values()) ? p.values() : null;
        if (objects != null && ofARow(objects) && l.body().size() == 1) {
            Map<String, Val> in = new HashMap<>(env);
            in.put(l.parameters().get(0), s instanceof Mapped o ? new Mapped(objects, o.set(), o.at()) : new Plain(objects));
            Val value = eval(l.body().get(0), in);
            return where(and(s instanceof Mapped o ? o.when() : ((Plain) s).when(), there(objects, value)), value);
        }
        if (s instanceof Plain of && ofEach(of.values()) instanceof TypedMap inner && inner.mapper().body().size() == 1
                && l.body().size() == 1 && navigationOf(inner.source()) != null) {
            // a value computed of each value of an object is computed of the object
            TypedSpec each = inner.mapper().body().get(0);
            TypedSpec there = each instanceof TypedIf i && i.elseBranch().isEmpty() ? i.condition() : null;
            each = there == null ? each : ((TypedIf) each).thenBranch();
            if (!(each.info().multiplicity() instanceof Multiplicity.Bounded b && b.isToOne() && b.lower() > 0)) {
                throw new Cannot("a value computed of each value of '" + navigationOf(inner.source())
                        + "' that may not be there");
            }
            Map<String, Val> in = new HashMap<>(env);
            in.put(l.parameters().get(0), new Plain(each));
            TypedSpec body = new Plain(plain(l.body().get(0), in), there).n();
            TypedMap out = new TypedMap(inner.source(), typed(inner.mapper().parameters().get(0), inner.source(),
                    List.of(body), l), m.info());
            return of.when() == null ? computed(out) : new Plain(out, of.when());
        }
        TypedSpec base = s instanceof Plain own ? own.values() : base(s);
        String p = l.parameters().get(0);
        String name = env.isEmpty() ? p : "_s" + fresh.getAsInt();
        TypedVariable v = oneOf(base, name);
        Map<String, Val> in = new HashMap<>(env);
        in.put(p, s instanceof Mapped sm ? new Mapped(v, sm.set(), sm.at()) : new Plain(v));
        if (l.body().size() != 1) {
            throw new Cannot("a mapper of several statements");
        }
        Val b = eval(l.body().get(0), in);
        if (b instanceof Plain && s instanceof Mapped of && ofOthers(base(b), v, of)
                && ofEachOwn(of, each -> map(each, m, env)) instanceof Val each) {
            return each;
        }
        TypedSpec body = b instanceof Plain && s instanceof Mapped of ? ofOneThere(base(b), v, of, false) : base(b);
        TypedMap out = new TypedMap(base, typed(name, base, List.of(body), l),
                new ExprType(b instanceof Mapped ? body.info().type() : m.info().type(), m.info().multiplicity()));
        if (b instanceof Mapped bm) {
            return new Mapped(out, bm.set(), bm.at());
        }
        if (objects == null || s instanceof Plain own && own.when() != null) {
            return new Plain(out, ((Plain) s).when());
        }
        if (!toOne(base) && !reads(body, name)) {
            // the objects are what says how many values there are
            throw new Cannot("a value that reads nothing of its object, for each object of a navigation to many");
        }
        if (!path(body) && ofADocument(base)) {
            throw ofEachInADocument();
        }
        // a value of an object that is not there is not there, which a computed one does not say of itself
        return toOne(base) || path(body) ? new Plain(out) : computed(out);
    }

    /** {@code values}, a property that each object of a navigation to many always has, as a map of the objects; any
     *  other values as they are. */
    private TypedSpec ofEach(TypedSpec values) {
        if (!(values instanceof TypedPropertyAccess pa) || sourceContext == null || toOne(pa.source())
                || navigationOf(pa.source()) == null || ofADocument(pa.source())
                || !(Type.asClassType(pa.source().info().type()) instanceof Type.ClassType of)
                || Type.asClassType(pa.info().type()) instanceof Type.ClassType
                || sources.propertyOf(of.fqn(), pa.property()).filter(p -> p.multiplicity().equals(
                        Multiplicity.Bounded.ONE)).isEmpty()) {
            return values;
        }
        String name = "_s" + fresh.getAsInt();
        TypedSpec read = new TypedPropertyAccess(new TypedVariable(name, ExprType.one(pa.source().info().type())),
                pa.property(), ExprType.one(pa.info().type()));
        var fn = new Type.FunctionType(List.of(new Type.Param(pa.source().info().type(), Multiplicity.Bounded.ONE)),
                new Type.Param(read.info().type(), Multiplicity.Bounded.ONE));
        return new TypedMap(pa.source(), new TypedLambda(List.of(name), List.of(read), ExprType.one(fn)), pa.info());
    }

    private Val choice(TypedIf i, Map<String, Val> env) {
        TypedSpec c = plain(i.condition(), env);
        Val t = eval(LiteralFolds.unthunk(i.thenBranch()), env);
        Val e = i.elseBranch().map(b -> eval(LiteralFolds.unthunk(b), env)).orElse(null);
        if (t instanceof Mapped || e instanceof Mapped) {
            throw new Cannot("an object chosen by an if");
        }
        return new Plain(new TypedIf(c, rethunk(i.thenBranch(), ((Plain) t).n()),
                i.elseBranch().map(b -> rethunk(b, ((Plain) java.util.Objects.requireNonNull(e)).n())), i.info()));
    }

    private static TypedSpec rethunk(TypedSpec was, TypedSpec now) {
        return was instanceof TypedLambda l && l.parameters().isEmpty()
                ? new TypedLambda(List.of(), List.of(now), l.info(), l.quoted()) : now;
    }

    // ---- a graph fetch's tree --------------------------------------------

    /** A tree written over a set's source, and the rules its objects are checked by (null for none). */
    private record Tree(List<TypedGraphTree> nodes, @com.legend.base.Nullable List<TypedGraphTree.Rule> rules) {}

    /** {@code nodes}, a tree of {@code set}'s class, written over the class the set maps from. Its objects are
     *  checked by {@code given}, the rules an earlier layer wrote, where there are any; else by {@code object}, the
     *  class's own constraints; by nothing where both are null. */
    private Tree tree(List<TypedGraphTree> nodes, ClassSources.PureSet set,
            @com.legend.base.Nullable CheckedObject object, @com.legend.base.Nullable List<TypedGraphTree.Rule> given,
            List<TypedSpec> at) {
        List<TypedGraphTree> out = new ArrayList<>();
        if (given != null) {
            for (TypedGraphTree t : nodes) {
                out.add(t.value() == null ? node(t, set, null, at) : again(t, set));
            }
            List<TypedGraphTree.Rule> rules = new ArrayList<>();
            for (TypedGraphTree.Rule r : given) {
                rules.add(again(r, set));
            }
            return new Tree(out, rules);
        }
        if (object == null) {
            for (TypedGraphTree t : nodes) {
                out.add(t.value() == null ? node(t, set, null, at) : again(t, set));
            }
            return new Tree(out, null);
        }
        CheckedObject.Checks checks = object.checks(set.classFqn(), nodes, sources.ctx(),
                sources::constraintFunctions);
        for (TypedGraphTree t : nodes) {
            if (t.value() != null) {
                out.add(again(t, set));
                continue;
            }
            CheckedObject below = object.child(set.classFqn(), t.property(), true, checks.read(), sources.ctx());
            String target = ConstraintReads.targetOf(set.classFqn(), t.property(), sources.ctx());
            out.add(node(t, set, below != null && target != null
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
            TypedGraphTree built = node(new TypedGraphTree(property, List.of()), set, child, at);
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
    private TypedGraphTree again(TypedGraphTree t, ClassSources.PureSet set) {
        TypedLambda l = java.util.Objects.requireNonNull(t.value());
        TypedVariable v = new TypedVariable("_g" + fresh.getAsInt(), ExprType.one(set.from()));
        Val value = eval(l.body().get(0), new HashMap<>(Map.of(A_SETS_CODE, new Plain(v),
                l.parameters().get(0), new Mapped(v, set))));
        if (value instanceof Mapped m) {
            Tree kids = tree(t.children(), m.set(), null, t.rules(), m.at());
            return written(t.property(), v, value, t.valueClass(), kids.nodes(), kids.rules(), t.defectsOnly());
        }
        return written(t.property(), v, value, t.valueClass(), t.children(), t.rules(), t.defectsOnly());
    }

    private TypedGraphTree node(TypedGraphTree t, ClassSources.PureSet set, @com.legend.base.Nullable CheckedObject under,
            List<TypedSpec> at) {
        if (t.subTypeFqn() != null) {
            throw new Cannot("a subtype's tree");
        }
        TypedVariable v = new TypedVariable("_g" + fresh.getAsInt(), ExprType.one(set.from()));
        List<TypedSpec> passed = t.args().isEmpty() && !t.sweep() ? passed(set, at, t.property()) : List.of();
        Val value = property(t, set, v, at, passed);
        String key = t.alias() != null ? t.alias() : passedKey(set, t, passed);
        if (empty(base(value)) && sources.ctx().findProperty(set.classFqn(), t.property()).isPresent()) {
            return nothing(t, key, set, v);
        }
        boolean list = t.args().isEmpty() && !t.sweep() && sources.ctx().findProperty(set.classFqn(), t.property())
                .filter(p -> !(p.multiplicity() instanceof Multiplicity.Bounded b && b.isToOne())).isPresent();
        if (value instanceof Mapped m) {
            List<TypedGraphTree> asked = t.children().isEmpty() ? sources.scalarTree(m.set()) : t.children();
            Tree kids = tree(asked, m.set(), under, t.rules(), m.at());
            return written(key, v, listed(value, list), t.valueClass() != null ? t.valueClass() : m.set().classFqn(),
                    kids.nodes(), kids.rules(), t.defectsOnly());
        }
        TypedSpec n = ((Plain) value).n();
        String cls = Type.asClassType(n.info().type()) instanceof Type.ClassType c ? c.fqn() : null;
        if (cls == null && !t.children().isEmpty()) {
            throw new Cannot("a tree below a value of no class");
        }
        // one value of a property that holds many is written as its list
        boolean oneOfAList = cls == null && list && toOne(n);
        return written(key, v, cls == null ? new Plain(ofNone(n, v.name())) : listed(value, list), t.valueClass(),
                cls == null ? List.of() : plainTree(t.children(), cls), t.rules(), t.defectsOnly(), oneOfAList);
    }

    /** {@code n}, a value of the fetched object {@code row}: what a call answers of no values, where the database
     *  answers no value, is what Pure answers. */
    private TypedSpec ofNone(TypedSpec n, String row) {
        TypedSpec now = n.mapChildren(k -> ofNone(k, row));
        if (!(now instanceof TypedNativeCall c) || !sources.ofRowsThatMayBeNone(c, row,
                java.util.Objects.requireNonNull(sourceContext))) {
            return now;
        }
        FunctionId id = c.callee().id();
        ExprType bool = ExprType.one(Type.Primitive.BOOLEAN);
        TypedSpec none = null;
        if (Pure.AT_COLLECTION_AND.contains(id) || Pure.AT_COLLECTION_OR.contains(id)) {
            none = new com.legend.compiler.spec.typed.TypedCBoolean(Pure.AT_COLLECTION_AND.contains(id), bool);
        } else if (Pure.AT_STRING_JOIN_STRINGS.contains(id)) {
            ExprType text = ExprType.one(Type.Primitive.STRING);
            // the prefix and the suffix, where it is given them
            none = c.args().size() == 4 ? new TypedNativeCall(GraphEmission.stringPlusCallee(sources.ctx()), List.of(
                    new TypedCollection(List.of(c.args().get(1), c.args().get(3)),
                            new ExprType(Type.Primitive.STRING, new Multiplicity.Bounded(2, 2)), false)), text)
                    : new com.legend.compiler.spec.typed.TypedCString("", text);
        }
        return none == null ? now : new TypedNativeCall(new Callees(sources.ctx()).coalesce(), List.of(now, none), c.info());
    }

    /** {@code value}, one object, as the list of one a property of many holds; itself where it is the row's own
     *  object, which the builder writes under its key as it is. */
    private static Val listed(Val value, boolean list) {
        TypedSpec n = value instanceof Mapped m ? m.child() : ((Plain) value).n();
        if (!list || !toOne(n) || Pipelines.unwrapToOne(n) instanceof TypedVariable) {
            return value;
        }
        TypedSpec many = n.withInfo(new ExprType(n.info().type(), Multiplicity.Bounded.ZERO_MANY));
        return value instanceof Mapped m ? new Mapped(m.shown() == null ? many : m.base(), m.set(), m.when(),
                m.shown() == null ? null : many, m.at()) : new Plain(many);
    }

    /** The node of {@code value}, an expression over {@code v}: the source's own node where the value is one of its
     *  properties and all below it is read off the rows that property reaches; else a node that holds the value. */
    private TypedGraphTree written(String key, TypedVariable v, Val value, @com.legend.base.Nullable String as,
            List<TypedGraphTree> kids, @com.legend.base.Nullable List<TypedGraphTree.Rule> rules, boolean defects) {
        return written(key, v, value, as, kids, rules, defects, false);
    }

    /** {@code oneOfAList}: the value is one value of a property its class declares a list, and is held as one. */
    private TypedGraphTree written(String key, TypedVariable v, Val value, @com.legend.base.Nullable String as,
            List<TypedGraphTree> kids, @com.legend.base.Nullable List<TypedGraphTree.Rule> rules, boolean defects,
            boolean oneOfAList) {
        TypedSpec n = value instanceof Mapped m ? m.child() : ((Plain) value).n();
        TypedSpec read = Pipelines.unwrapToOne(n);
        // the source's own node is written as the source declares it: one that its class declares otherwise is held
        boolean plain = !oneOfAList && (rules == null || rules.isEmpty())
                && kids.stream().allMatch(SourceQueries::readOffItsRows)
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
        if (!toOne(n) && !(value instanceof Mapped && own(n)) && inALambda(n, v.name())) {
            throw new Cannot("a list by what its objects and their owner say together");
        }
        // a value its class declares a list says so, and the object that holds it writes the list of it
        TypedLambda holds = oneOfAList ? over(v, n, Multiplicity.Bounded.ZERO_MANY) : over(v, n);
        return TypedGraphTree.of(key, holds, cls, kids).written(cls, rules, defects);
    }

    private static boolean own(TypedSpec n) {
        return Pipelines.unwrapToOne(n) instanceof TypedVariable;
    }

    /** Whether a lambda of {@code n} reads the variable {@code name}. */
    private static boolean inALambda(TypedSpec n, String name) {
        return n.children().stream().anyMatch(k -> k instanceof TypedLambda l && !l.parameters().isEmpty() ? reads(l, name)
                : inALambda(k, name));
    }

    /** Whether {@code node} is read off the rows its owner's property reaches with no value computed of them: a
     *  plain node, and an object written under a key whose own nodes all are. */
    private static boolean readOffItsRows(TypedGraphTree node) {
        TypedLambda value = node.value();
        return value == null || GraphEmission.ownObject(value) && (node.rules() == null || node.rules().isEmpty())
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
                            null, null, m.at());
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

    private static boolean empty(TypedSpec n) {
        return n instanceof TypedCollection c && c.elements().isEmpty()
                || n instanceof com.legend.compiler.spec.typed.TypedCast cast && empty(cast.source());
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
                return new Transforms(set, v).of(e);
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
        refuseHeldBack(set, t.property());
        var p = sources.ctx().findProperty(set.classFqn(), t.property()).orElse(null);
        if (p == null || !(p.multiplicity() instanceof Multiplicity.Bounded b) || b.lower() > 0) {
            throw noBinding(set, t.property(), ": its class requires it, and its set gives it no line");
        }
        return new Plain(new TypedCollection(List.of(), new ExprType(p.type(), Multiplicity.Bounded.ZERO_ONE)));
    }

    private static TypedLambda over(TypedVariable v, TypedSpec body) {
        return over(v, body, body.info().multiplicity());
    }

    /** {@code body} over {@code v}, declared to answer {@code values}. */
    private static TypedLambda over(TypedVariable v, TypedSpec body, Multiplicity values) {
        return new TypedLambda(List.of(v.name()), List.of(body), ExprType.one(new Type.FunctionType(
                List.of(new Type.Param(v.info().type(), v.info().multiplicity())),
                new Type.Param(body.info().type(), values))));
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
        Val head = eval(c.args().get(0), env);
        if (head instanceof Plain h) {
            boolean condition = env.containsKey(A_FILTERS_CONDITION);
            if (Pipelines.unwrapToOne(c) != c) {
                return condition ? new Plain(c.withChildren(List.of(ofTheRow(h.values()))))
                        : new Plain(c.withChildren(List.of(h.values())), h.when(),
                                h.each() == null ? null : c.withChildren(List.of(h.each())));
            }
            List<TypedSpec> args = new ArrayList<>();
            args.add(toOne(h.values()) ? h.n() : h.values());
            for (TypedSpec a : c.args().subList(1, c.args().size())) {
                Val v = eval(a, env);
                args.add(v instanceof Plain p && !toOne(p.values()) ? p.values() : plain(a, env));
            }
            // a list that is the query's own is asked as one
            if (sourceContext == null || env.isEmpty() || Pure.AT_COLLECTION_CONCATENATE.contains(c.callee().id())) {
                return new Plain(c.withChildren(args));
            }
            TypedSpec asked = askedOfTheirObjects(c, args);
            if (asked != null) {
                return new Plain(asked);
            }
            if (com.legend.builtin.Comparisons.EQUAL.contains(c.callee().id())
                    && args.stream().anyMatch(SourceQueries::toOne)) {
                // legend-engine compares each of the values with the one
                return new Plain(c.withChildren(condition ? args.stream().map(this::ofTheRow).toList() : args));
            }
            boolean reduces = CorrelatedSubselects.isAggregate((TypedNativeCall) c.withChildren(args));
            for (int i = 0; !reduces && i < args.size(); i++) {
                args.set(i, toOne(c.args().get(i)) ? ofOne(args.get(i)) : args.get(i));
            }
            for (TypedSpec a : args) {
                String each = aRowForEachValue(a, reduces);
                if (each != null) {
                    throw new Cannot(CatalogFeature.M2M_TRANSFORM_OVER_TO_MANY, each);
                }
            }
            return new Plain(c.withChildren(args));
        }
        Mapped m = (Mapped) head;
        String name = c.callee().qualifiedName();
        if (name.equals(Pure.LEGACY_LOCAL_PROPERTY_FQN) && c.args().size() == 2
                && c.args().get(1) instanceof com.legend.compiler.spec.typed.TypedCString local) {
            return read(m, local.value());
        }
        if (env.isEmpty() && Pipelines.isClassDistinct(c)) {
            if (navigates(m.base())) {
                throw new Cannot("the distinct ones of the objects others lead to");
            }
            if (!sources.keyOf(m.set(), context).isEmpty()) {
                return m;   // objects with a key are distinct
            }
        }
        FunctionId id = c.callee().id();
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
        TypedSpec there = and(m.when(), there(m.base()));
        TypedSpec out = c.withChildren(args);
        boolean isThere = Pure.AT_COLLECTION_IS_NOT_EMPTY.contains(id);
        if (ofARow(m.base()) && args.size() == 1 && (isThere || Pure.AT_COLLECTION_IS_EMPTY.contains(id))) {
            TypedSpec is = there == null ? new com.legend.compiler.spec.typed.TypedCBoolean(true,
                    ExprType.one(Type.Primitive.BOOLEAN)) : there;
            return new Plain(isThere ? is : not(is));
        }
        if (ofARow(m.base()) && args.size() == 1 && there != null
                && (Pure.AT_COLLECTION_SIZE.contains(id) || Pure.AT_COLLECTION_COUNT.contains(id))) {
            // one object at most: it counts where it is there and its set keeps it
            ExprType integer = ExprType.one(Type.Primitive.INTEGER);
            return new Plain(new TypedIf(there, new com.legend.compiler.spec.typed.TypedCInteger(1L, integer),
                    java.util.Optional.of(new com.legend.compiler.spec.typed.TypedCInteger(0L, integer)), integer));
        }
        if (m.when() != null) {
            if (Pure.AT_COLLECTION_EXISTS.contains(id)) {
                return new Plain(java.util.Objects.requireNonNull(and(m.when(), out)));
            }
            throw new Cannot("a filtered object given to " + name);
        }
        return keeps ? new Mapped(out.withInfo(at(m.base(), c.info())), m.set(), m.at()) : new Plain(out);
    }

    /** {@code v}, to be cut or put in another order: values read through a navigation, which the source's own query
     *  has a row each of, are not a list there. */
    private Val together(Val v, Map<String, Val> env) {
        if (v instanceof Plain p && sourceContext != null && !env.isEmpty()) {
            String each = aRowForEachValue(p.values(), false);
            if (each != null) {
                throw new Cannot(CatalogFeature.M2M_TRANSFORM_OVER_TO_MANY, each);
            }
        }
        return v;
    }

    /** {@code values}, a value computed of each object of a navigation to many, as a filter asks something of one:
     *  computed of the object whose row the filter is at. Any other expression as it is. */
    private TypedSpec ofTheRow(TypedSpec values) {
        if (!(values instanceof TypedMap m) || toOne(values) || navigationOf(m.source()) == null) {
            return values;
        }
        TypedSpec body = m.mapper().body().get(0);
        String object = m.mapper().parameters().get(0);
        if (m.mapper().body().size() != 1 || !readsOne(body, object)) {
            throw new Cannot(CatalogFeature.M2M_TRANSFORM_OVER_TO_MANY, "the values computed of '"
                    + navigationOf(m.source()) + "' one by one in a filter, each of more than its object's own values");
        }
        return ofObjects(body, object, m.source());
    }

    /** Whether {@code n} computes with the values of the one object {@code v} alone. */
    private static boolean readsOne(TypedSpec n, String v) {
        return switch (n) {
            case TypedLambda l -> l.parameters().isEmpty() && l.body().stream().allMatch(b -> readsOne(b, v));
            case TypedVariable x -> !x.name().equals(v);
            case TypedPropertyAccess pa when Pipelines.unwrapToOne(pa.source()) instanceof TypedVariable x
                    && x.name().equals(v) -> toOne(pa) && !(Type.asClassType(pa.info().type()) instanceof Type.ClassType);
            default -> n.children().stream().allMatch(k -> readsOne(k, v));
        };
    }

    private static TypedSpec ofObjects(TypedSpec n, String v, TypedSpec objects) {
        return n instanceof TypedPropertyAccess pa && Pipelines.unwrapToOne(pa.source()) instanceof TypedVariable x
                && x.name().equals(v) ? new TypedPropertyAccess(objects, pa.property(), through(objects, pa.info()))
                : n.mapChildren(k -> ofObjects(k, v, objects));
    }

    /** A question of several values, one of each object at most, asked of the objects: whether one of the values is
     *  so, or all of them are. The source's own query answers that, and has a row for each of the values read through
     *  a navigation. Null where {@code c} asks no such question of such values. */
    private @com.legend.base.Nullable TypedSpec askedOfTheirObjects(TypedNativeCall c, List<TypedSpec> args) {
        FunctionId called = c.callee().id();
        boolean none = Pure.AT_COLLECTION_IS_EMPTY.contains(called);
        boolean any = none || Pure.AT_COLLECTION_IS_NOT_EMPTY.contains(called);
        boolean in = Pure.AT_COLLECTION_IN.contains(called);
        boolean all = Pure.AT_COLLECTION_FOR_ALL.contains(called);
        TypedLambda holds = (all || Pure.AT_COLLECTION_EXISTS.contains(called)) && args.size() == 2
                && args.get(1) instanceof TypedLambda l && l.parameters().size() == 1 && l.body().size() == 1 ? l : null;
        if (!(any && args.size() == 1) && holds == null
                && !((in || Pure.AT_COLLECTION_CONTAINS.contains(called)) && args.size() == 2)) {
            return null;
        }
        TypedSpec values = args.get(in ? 1 : 0);
        TypedSpec objects = values instanceof TypedMap m && m.mapper().body().size() == 1 ? m.source()
                : values instanceof TypedPropertyAccess pa ? pa.source() : null;
        if (objects == null || toOne(objects) || root(objects) != null || ofADocument(objects)
                || !(Type.asClassType(objects.info().type()) instanceof Type.ClassType of)
                || Type.asClassType(values.info().type()) instanceof Type.ClassType) {
            return null;
        }
        String name = "_s" + fresh.getAsInt();
        TypedVariable each = new TypedVariable(name, ExprType.one(objects.info().type()));
        TypedSpec value = values instanceof TypedMap m
                ? renamed(m.mapper().body().get(0), m.mapper().parameters().get(0), each)
                : new TypedPropertyAccess(each, ((TypedPropertyAccess) values).property(), sources.propertyOf(of.fqn(),
                        ((TypedPropertyAccess) values).property()).map(p -> new ExprType(values.info().type(),
                                p.multiplicity())).orElse(values.info()));
        if (!toOne(value)) {
            return null;
        }
        Callees callees = new Callees(sources.ctx());
        ExprType is = ExprType.one(Type.Primitive.BOOLEAN);
        TypedSpec there = !any && ((Multiplicity.Bounded) value.info().multiplicity()).lower() > 0 ? null
                : new TypedNativeCall(callees.isNotEmpty(), List.of(value), is);
        TypedSpec asked = there;
        if (holds != null) {
            TypedSpec so = com.legend.compiler.spec.typed.TypedSubst.apply(holds.body().get(0),
                    Map.of(holds.parameters().get(0), value));
            asked = and(there, all ? not(so) : so);
        } else if (!any) {
            asked = new TypedNativeCall(java.util.Objects.requireNonNull(callees.equalities()).of().apply(called),
                    List.of(value, args.get(in ? 0 : 1)), is);
        }
        TypedSpec one = new TypedNativeCall(callees.exists(), List.of(objects, typed(name, objects,
                List.of(java.util.Objects.requireNonNull(asked)))), is);
        return none || all ? not(one) : one;
    }

    /** The values {@code n} is, or is made of value by value, of which the source's own query asks one by one what
     *  a call asks of them together; null where it is none. One that reduces them: a list its class's mapping reads
     *  through a join, and values read through a navigation to many behind one to one. One that does not: the
     *  values of any navigation. One value of such a list is not the list. */
    private @com.legend.base.Nullable String aRowForEachValue(TypedSpec n, boolean reduced) {
        if (toOne(n)) {
            return null;
        }
        TypedSpec objects = n instanceof TypedPropertyAccess pa ? pa.source() : n instanceof TypedMap m ? m.source() : null;
        if (objects != null && !(Type.asClassType(n.info().type()) instanceof Type.ClassType) && !ofADocument(objects)) {
            String values = "the values " + (n instanceof TypedPropertyAccess pa ? "of '" + pa.property() + "'" : "of a map")
                    + " together, ";
            TypedSpec of = Pipelines.unwrapToOne(objects);
            if (reduced && n instanceof TypedPropertyAccess pa && Type.asClassType(of.info().type()) instanceof Type.ClassType
                    owner && sources.readThroughAJoin(owner.fqn(), pa.property(),
                            java.util.Objects.requireNonNull(sourceContext))) {
                return values + "a list that its class's mapping reads through a join";
            }
            if (reduced && aManyBehindAOne(of)) {
                return values + "read through a navigation to many behind one to one";
            }
            TypedSpec from = someOf(of);
            if (!reduced && !toOne(of) && (from instanceof TypedPropertyAccess || from instanceof TypedMilestonedAccess)) {
                return values + "read through a navigation, by a function that does not reduce them to one";
            }
        }
        if (n instanceof TypedMap m && !reduced && !toOne(m.source()) && navigationOf(m.source()) != null
                && !ofADocument(m.source())) {
            return "the values computed of '" + navigationOf(m.source()) + "' together, by a function that does not"
                    + " reduce them to one";
        }
        for (TypedSpec k : n.children()) {
            String each = aRowForEachValue(k instanceof TypedLambda l ? l.body().get(l.body().size() - 1) : k, reduced);
            if (each != null) {
                return each;
            }
        }
        return null;
    }

    private static boolean ofAClass(TypedSpec values) {
        return Type.asClassType(values.info().type()) instanceof Type.ClassType of
                && !com.legend.compiler.element.type.PlatformTypes.isVariant(of);
    }

    private boolean ofADocument(TypedSpec objects) {
        return sourceContext != null && sources.ofADocument(objects, sourceContext);
    }

    /** {@code read}, of a query's own objects, as it is of one of them. */
    private static TypedSpec ofOneOfThem(TypedSpec read) {
        if (read instanceof TypedGetAll all) {
            return new TypedVariable("_o", ExprType.one(all.info().type()));
        }
        List<TypedSpec> of = new ArrayList<>(read.children());
        if (!of.isEmpty()) {
            of.set(0, ofOneOfThem(of.get(0)));
        }
        return read.withChildren(of);
    }

    /** What {@code objects} are some of, or all in another order. */
    private static TypedSpec someOf(TypedSpec objects) {
        return switch (Pipelines.unwrapToOne(objects)) {
            case TypedFilter f -> someOf(f.source());
            case TypedSortBy s -> someOf(s.source());
            case TypedLimit l -> someOf(l.source());
            case TypedDrop d -> someOf(d.source());
            case TypedSlice s -> someOf(s.source());
            case TypedDistinct d -> someOf(d.source());
            case TypedSpec s -> s;
        };
    }

    /** Whether {@code objects}, several, are read through a navigation whose first step is to one. */
    private static boolean aManyBehindAOne(TypedSpec objects) {
        TypedSpec head = someOf(objects);
        boolean behind = false;
        while (true) {
            TypedSpec from = head instanceof TypedPropertyAccess pa ? pa.source()
                    : head instanceof TypedMilestonedAccess ma ? ma.source() : null;
            from = from == null ? null : someOf(from);
            if (!(from instanceof TypedPropertyAccess || from instanceof TypedMilestonedAccess)) {
                break;
            }
            head = from;
            behind = true;
        }
        return behind && !toOne(objects) && toOne(head);
    }

    // ---- the mapping -----------------------------------------------------

    /** In an environment where a set's own source is read: a class there is the source's, read as it is. */
    private static final String SOURCE = "\u0000source";
    /** In an environment where a set's own code is read: a lambda's parameter there is named afresh, so that none
     *  is read as a variable of the query around it. */
    private static final String A_SETS_CODE = "\u0000transform";
    /** In an environment where a filter's condition is read. */
    private static final String A_FILTERS_CONDITION = "\u0000filter";
    private static final Val MARK = new Plain(new TypedVariable("", ExprType.one(Type.Primitive.BOOLEAN)));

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
        ClassSources.PureSet set = sources.pureSet(mapping, g.classFqn(), g.setId(), context);
        if (set == null) {
            return new Plain(g);
        }
        StoreResolver.Context in = sources.contextOf(set, context);
        TypedSpec extent = set.extent();
        if (in == null) {
            in = context;
            extent = rooted(extent, held.apply(sources.jsonSource(set, context)));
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
        TypedSpec base = ((Plain) evalIn(extent, Map.of(SOURCE, new Plain(g)))).n();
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

    private Val read(Mapped m, String property, Map<String, Val> env) {
        if (property.equals(SyntheticHeads.BRANCH)) {
            return new Plain(new TypedPropertyAccess(m.base(), property, ExprType.one(Type.Primitive.INTEGER)));
        }
        return joins.synthetics().numberedBranches(property) instanceof List<TypedLambda> branches
                ? branched(m, property, branches, env) : read(m, property);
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
            return read(m, at(m.set(), property, passed, false));
        }
        if (mapped(m.set(), property, e) == null) {
            throw noBinding(m.set(), property, ": its line passes on a property that its source's own mapping"
                    + " leaves out");
        }
        try {
            return read(m, e);
        } catch (Cannot why) {
            throw refused(m.set(), property, why);
        }
    }

    /** A property {@code set} gives no line is nothing, where it may be: one its class requires is refused, and so
     *  is an end of an association the mapping holds back. */
    private Val unmapped(ClassSources.PureSet set, String property) {
        refuseHeldBack(set, property);
        var p = sources.ctx().findProperty(set.classFqn(), property).orElse(null);
        if (p == null) {
            throw new MappingResolutionException("property '" + property + "' of class '" + set.classFqn()
                    + "' is not mapped in mapping '" + set.mappingFqn() + "'", set.classFqn());
        }
        if (p.multiplicity() instanceof Multiplicity.Bounded b && b.lower() > 0) {
            throw noBinding(set, property, ": its class requires it, and its set gives it no line");
        }
        return new Plain(new TypedCollection(List.of(), new ExprType(p.type(), Multiplicity.Bounded.ZERO_ONE)));
    }

    /** Only a property with no line is nothing: an association's end whose lines the mapping holds back is refused
     *  for the reason it recorded. */
    private void refuseHeldBack(ClassSources.PureSet set, String property) {
        var association = sources.associationOf(set.classFqn(), property).orElse(null);
        RuntimeException held = association == null ? null : joins.heldBack(set.mappingFqn(), association);
        if (held != null) {
            throw held;
        }
    }

    private static MappingResolutionException noBinding(ClassSources.PureSet set, String property, String why) {
        return new MappingResolutionException("property '" + property + "' of class '" + set.classFqn()
                + "' has no binding in mapping '" + set.mappingFqn() + "'" + why, set.classFqn());
    }

    /** The transform {@code e} of {@code m}'s set, over what {@code m} is. */
    private Val read(Mapped m, TypedSpec e) {
        TypedSpec base = m.base();
        String src = m.set().srcVar();
        boolean one = toOne(base);
        if (one && path(base) || path(e, src)) {
            Val v = new Transforms(m.set(), base).of(e);
            // a path over an object that is not there is empty of itself
            return where(!one || path(e, src) ? m.when() : and(m.when(), there(base, v)), v);
        }
        TypedVariable v = oneOf(base, "_s" + fresh.getAsInt());
        Val body = new Transforms(m.set(), v).of(e);
        TypedSpec bodyN = base(body);
        String combined = severalSteps(base) ? combinedNavigation(bodyN) : null;
        if (combined != null) {
            throw new Cannot(CatalogFeature.M2M_TRANSFORM_OVER_TO_MANY, "the values of '" + combined
                    + "' together, of objects more than one step from the query's own");
        }
        if (body instanceof Plain) {
            if (ofOthers(bodyN, v, m) && ofEachOwn(m, x -> read(x, e)) instanceof Val ofOwn) {
                return ofOwn;
            }
            bodyN = ofOneThere(bodyN, v, m, false);
        }
        var fn = new Type.FunctionType(List.of(new Type.Param(base.info().type(), Multiplicity.Bounded.ONE)),
                new Type.Param(bodyN.info().type(), bodyN.info().multiplicity()));
        TypedMap out = new TypedMap(base, new TypedLambda(List.of(v.name()), List.of(bodyN), ExprType.one(fn)),
                one ? through(base, bodyN.info()) : new ExprType(bodyN.info().type(), Multiplicity.Bounded.ZERO_MANY));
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
        if (!one && ofADocument(base)) {
            throw ofEachInADocument();
        }
        // a property of an object that is not there is not there, which a computed value does not say of itself
        return one || m.when() != null ? where(and(m.when(), any(base)), new Plain(out)) : computed(out);
    }

    private static Cannot ofEachInADocument() {
        return new Cannot(CatalogFeature.M2M_TRANSFORM_OVER_TO_MANY, "a value computed of each object of a list inside a"
                + " JSON record");
    }

    private static boolean reads(TypedSpec e, String name) {
        return e instanceof TypedVariable v && v.name().equals(name)
                || e.children().stream().anyMatch(k -> reads(k, name));
    }

    /** What says there is one of {@code objects} at least; null where there always is, and where they are the query's
     *  own, whose rows are theirs. */
    private @com.legend.base.Nullable TypedSpec any(TypedSpec objects) {
        return objects.info().multiplicity() instanceof Multiplicity.Bounded b && b.lower() > 0
                || root(objects) != null ? null
                : new TypedNativeCall(new Callees(sources.ctx()).isNotEmpty(), List.of(objects),
                        ExprType.one(Type.Primitive.BOOLEAN));
    }

    /** {@code objects}, a navigation to many of the source's, each once for every one of {@code members} that keeps
     *  it, seen through the one set whose lines are that member's; null where they are no such navigation. */
    private @com.legend.base.Nullable Val branched(TypedSpec objects, String mapping, String classFqn,
            List<ClassSources.PureSet> members) {
        TypedSpec from = counted(objects instanceof TypedFilter f ? f.source() : objects, Multiplicity.Bounded.ZERO_MANY);
        TypedSpec each = numbered(from, members.stream().map(m -> ((Mapped) seen(from, m)).base()).toList());
        return each == null ? null : new Mapped(keptAs(objects, each), sources.byBranch(mapping, classFqn, members));
    }

    /** {@code nav}, a navigation, of {@code many} objects; anything else as it is. */
    private static TypedSpec counted(TypedSpec nav, Multiplicity many) {
        ExprType info = new ExprType(nav.info().type(), many);
        return nav instanceof TypedPropertyAccess pa ? new TypedPropertyAccess(pa.source(), pa.property(), info)
                : nav instanceof TypedMilestonedAccess ma ? new TypedMilestonedAccess(ma.source(), ma.property(),
                        ma.dates(), ma.sweep(), info) : nav;
    }

    /** Whether {@code objects} are the one that a property gives, there once for every member of a union that keeps
     *  it. */
    private boolean oneOfAUnion(TypedSpec objects) {
        TypedSpec nav = objects instanceof TypedFilter f ? f.source() : objects;
        TypedSpec of = nav instanceof TypedPropertyAccess pa ? pa.source() : nav instanceof TypedMilestonedAccess ma
                ? ma.source() : null;
        return of != null && !toOne(nav) && Type.asClassType(of.info().type()) instanceof Type.ClassType owner
                && joins.synthetics().numberedBranches(navigated(nav)) != null
                && sources.propertyOf(owner.fqn(), SyntheticHeads.realHead(navigated(nav))).filter(p ->
                        p.multiplicity() instanceof Multiplicity.Bounded b && b.isToOne()).isPresent();
    }

    /** {@code values}, read or computed of such an object, as what asks it of one value has it: a row for each. */
    private TypedSpec ofOne(TypedSpec values) {
        if (values instanceof TypedPropertyAccess pa && oneOfAUnion(pa.source())) {
            return new TypedPropertyAccess(counted(pa.source(), Multiplicity.Bounded.ZERO_ONE), pa.property(),
                    new ExprType(pa.info().type(), Multiplicity.Bounded.ZERO_ONE));
        }
        if (!(values instanceof TypedMap m) || !oneOfAUnion(m.source()) || m.mapper().body().size() != 1) {
            return values;
        }
        TypedSpec object = counted(m.source(), Multiplicity.Bounded.ZERO_ONE);
        String name = m.mapper().parameters().get(0);
        TypedSpec body = m.mapper().body().get(0);
        return !readsOne(body, name) ? values : ((Plain) where(there(object, new Plain(object)),
                new Plain(ofObjects(body, name, object)))).n();
    }

    /** {@code property} of {@code m}'s source, a navigation whose rows say which of {@code branches} gave them: they
     *  are of the objects {@code m}'s set reaches, and each branch keeps those its condition holds of. */
    private Val branched(Mapped m, String property, List<TypedLambda> branches, Map<String, Val> env) {
        if (!(read(new Mapped(m.base(), m.set(), m.at()), SyntheticHeads.realHead(property)) instanceof Mapped all)
                || all.when() != null) {
            throw new Cannot(CatalogFeature.M2M_NESTED_SET, "objects of a union several of whose members may keep one,"
                    + " through a property that is not the source's own, passed on");
        }
        TypedSpec from = all.base() instanceof TypedFilter f ? f.source() : all.base();
        TypedSpec each = numbered(from, branches.stream().map(keep -> keep == null ? from
                : new TypedFilter(from, condition(keep, all, from, Map.of()), from.info(), TypedFilter.Stamp.NONE))
                .toList());
        if (each == null) {
            throw new Cannot(CatalogFeature.M2M_NESTED_SET, "a union several of whose members may keep one object, of"
                    + " such a union");
        }
        each = keptAs(all.base(), each);
        TypedLambda joined = joins.synthetics().correlatedPred(property);
        return where(m.when(), new Mapped(joined == null ? each : filter(each, condition(joined, all, each, env),
                each.info(), TypedFilter.Stamp.NONE), all.set(), all.at()));
    }

    /** {@code each}, objects of {@code objects} or of what it is a filter of, kept as {@code objects} are. */
    private TypedSpec keptAs(TypedSpec objects, TypedSpec each) {
        return objects instanceof TypedFilter f ? filter(each, f.predicate(), new ExprType(f.info().type(),
                each.info().multiplicity()), f.stamp()) : each;
    }

    /** {@code nav}, a navigation of its own, whose objects are each there once for every one of {@code kept}, some of
     *  them, that it is in; null where it is no such navigation. */
    private @com.legend.base.Nullable TypedSpec numbered(TypedSpec nav, List<TypedSpec> kept) {
        if (!(nav instanceof TypedPropertyAccess || nav instanceof TypedMilestonedAccess)
                || joins.synthetics().numberedBranches(navigated(nav)) != null) {
            return null;
        }
        List<TypedLambda> keeps = new ArrayList<>();
        for (TypedSpec some : kept) {
            TypedLambda keep = some instanceof TypedFilter f && f.source() == nav ? f.predicate() : null;
            if (some != nav && (keep == null || !SyntheticHeads.predClosedOverParam(keep))) {
                return null;
            }
            keeps.add(keep);
        }
        return branches(nav, navigated(nav), keeps, null);
    }

    /** {@code nav}, a navigation, whose objects are each there once for every one of {@code keeps} that keeps it, and
     *  that {@code joined} keeps for the object they are read of. */
    private TypedSpec branches(TypedSpec nav, String property, List<TypedLambda> keeps,
            @com.legend.base.Nullable TypedLambda joined) {
        if (nav instanceof TypedMilestonedAccess ma) {
            return new TypedMilestonedAccess(ma.source(), joins.synthetics().parkBranches(property,
                    List.of(ma.dates(), ma.sweep()), keeps, joined), ma.dates(), ma.sweep(), ma.info());
        }
        return new TypedPropertyAccess(((TypedPropertyAccess) nav).source(), joins.synthetics().parkBranches(property,
                List.of(), keeps, joined), nav.info());
    }

    /** The property {@code nav}, a navigation, reads. */
    private static String navigated(TypedSpec nav) {
        return nav instanceof TypedMilestonedAccess ma ? ma.property() : ((TypedPropertyAccess) nav).property();
    }

    /** {@code nav}'s objects, of a union several of whose members may keep one, that {@code keep} keeps. */
    private TypedSpec ofBranches(TypedSpec nav, List<TypedLambda> branches, TypedLambda keep) {
        TypedLambda joined = joins.synthetics().correlatedPred(navigated(nav));
        if (!SyntheticHeads.predClosedOverParam(keep)) {
            return branches(nav, SyntheticHeads.realHead(navigated(nav)), branches, both(joined, keep));
        }
        List<TypedLambda> kept = new ArrayList<>();
        for (int i = 0; i < branches.size(); i++) {
            int branch = i;
            kept.add(both(branches.get(i), new TypedLambda(keep.parameters(), keep.body().stream()
                    .map(b -> ofBranch(b, branch)).toList(), keep.info(), keep.quoted())));
        }
        return branches(nav, SyntheticHeads.realHead(navigated(nav)), kept, joined);
    }

    /** The condition that {@code own}, where there is one, and {@code also} both hold. */
    private TypedLambda both(@com.legend.base.Nullable TypedLambda own, TypedLambda also) {
        if (own == null) {
            return also;
        }
        if (own.body().size() != 1 || also.body().size() != 1) {
            throw new Cannot("a condition of several statements");
        }
        String p = own.parameters().get(0);
        var pt = own.functionType().params().get(0);
        return new TypedLambda(own.parameters(), List.of(java.util.Objects.requireNonNull(and(own.body().get(0),
                renamed(also.body().get(0), also.parameters().get(0), new TypedVariable(p, new ExprType(pt.type(),
                        pt.multiplicity())))))), own.info(), own.quoted());
    }

    /** {@code n} of an object its union's member {@code branch} keeps. */
    private static TypedSpec ofBranch(TypedSpec n, int branch) {
        if (n instanceof TypedIf i && i.condition() instanceof TypedNativeCall c && c.args().size() == 2
                && c.args().get(0) instanceof TypedPropertyAccess pa && pa.property().equals(SyntheticHeads.BRANCH)
                && c.args().get(1) instanceof com.legend.compiler.spec.typed.TypedCInteger is) {
            return ofBranch(is.value().longValue() == branch ? i.thenBranch() : i.elseBranch().orElseThrow(), branch);
        }
        return n.mapChildren(k -> ofBranch(k, branch));
    }

    /** {@code base->filter(keep)}, a filter of a filter written as one. */
    private TypedSpec filter(TypedSpec base, TypedLambda keep, ExprType info, TypedFilter.Stamp stamp) {
        if ((base instanceof TypedPropertyAccess || base instanceof TypedMilestonedAccess)
                && joins.synthetics().numberedBranches(navigated(base)) instanceof List<TypedLambda> branches) {
            return ofBranches(base, branches, keep);
        }
        if (!(base instanceof TypedFilter g) || g.source() instanceof TypedGetAll || g.predicate().body().size() != 1
                || keep.body().size() != 1 || g.stamp() != stamp) {
            return new TypedFilter(base, keep, info, stamp);
        }
        String p = g.predicate().parameters().get(0);
        var pt = g.predicate().functionType().params().get(0);
        TypedSpec also = renamed(keep.body().get(0), keep.parameters().get(0),
                new TypedVariable(p, new ExprType(pt.type(), pt.multiplicity())));
        return new TypedFilter(g.source(), typed(p, g.source(),
                List.of(java.util.Objects.requireNonNull(and(g.predicate().body().get(0), also)))), info, stamp);
    }

    private static TypedSpec renamed(TypedSpec n, String from, TypedVariable to) {
        return n instanceof TypedVariable v && v.name().equals(from) ? to : n.mapChildren(k -> renamed(k, from, to));
    }

    static boolean toOne(TypedSpec n) {
        return n.info().multiplicity() instanceof Multiplicity.Bounded b && b.isToOne();
    }

    /** Whether {@code object} is one at most, read in a row of the query. The query's own objects are its rows,
     *  however many they are, and there are none where there is no object. */
    private static boolean ofARow(TypedSpec object) {
        return toOne(object) && root(object) == null;
    }

    /** What says {@code object}, one at most that {@code value} is read of, is there: its key, which the join that
     *  the value reads has. Null where it always is. */
    private @com.legend.base.Nullable TypedSpec there(TypedSpec object, Val value) {
        TypedSpec there = there(object);
        TypedSpec key = there != null && toOne(Pipelines.unwrapToOne(object)) && value instanceof Plain p
                && mentions(p.values(), object) ? hasKey(object, object) : null;
        return key != null ? key : there;
    }

    private static boolean mentions(TypedSpec n, TypedSpec what) {
        return n.equals(what) || n.children().stream().anyMatch(k -> mentions(k, what));
    }

    /** What says {@code object}, one at most, is there; null where it always is. */
    private @com.legend.base.Nullable TypedSpec there(TypedSpec object) {
        TypedSpec of = Pipelines.unwrapToOne(object);
        if (of != object && !toOne(of)) {
            return any(of);
        }
        return of instanceof TypedVariable || !toOne(object) || root(object) != null
                || ((Multiplicity.Bounded) object.info().multiplicity()).lower() > 0 ? null
                : new TypedNativeCall(new Callees(sources.ctx()).isNotEmpty(), List.of(object),
                        ExprType.one(Type.Primitive.BOOLEAN));
    }

    private @com.legend.base.Nullable TypedSpec and(@com.legend.base.Nullable TypedSpec a,
            @com.legend.base.Nullable TypedSpec b) {
        return a == null ? b : b == null ? a : new TypedNativeCall(new Callees(sources.ctx()).and(), List.of(a, b),
                ExprType.one(Type.Primitive.BOOLEAN));
    }

    private TypedSpec not(TypedSpec a) {
        var fn = sources.ctx().findFunction("meta::pure::functions::boolean::not").get(0);
        return new TypedNativeCall(fn, List.of(a), ExprType.one(Type.Primitive.BOOLEAN));
    }

    /** {@code v} where {@code when} holds, and nothing where it does not. */
    private Val where(@com.legend.base.Nullable TypedSpec when, Val v) {
        if (when == null) {
            return v;
        }
        if (v instanceof Several several) {
            return new Several(several.classFqn(), several.of().stream().map(m -> (Mapped) where(when, m)).toList());
        }
        if (v instanceof Mapped m) {
            TypedLambda kept = typed("_w" + fresh.getAsInt(), m.child(), List.of(when));
            return new Mapped(m.base(), m.set(), and(when, m.when()),
                    new TypedFilter(m.child(), kept, m.child().info(), TypedFilter.Stamp.NONE), m.at());
        }
        return new Plain(new Plain(((Plain) v).n(), when).n());
    }

    private static TypedLambda typed(String name, TypedSpec base, List<TypedSpec> body) {
        return new TypedLambda(List.of(name), body, ExprType.one(new Type.FunctionType(
                List.of(new Type.Param(base.info().type(), Multiplicity.Bounded.ONE)),
                new Type.Param(Type.Primitive.BOOLEAN, Multiplicity.Bounded.ONE))));
    }

    private static boolean path(TypedSpec n) {
        return n instanceof TypedVariable || n instanceof TypedPropertyAccess pa && path(pa.source())
                || Pipelines.unwrapToOne(n) != n && path(Pipelines.unwrapToOne(n));
    }

    /** Whether {@code objects} are more than one navigation from where they start. */
    static boolean severalSteps(TypedSpec objects) {
        TypedSpec n = Pipelines.unwrapToOne(objects);
        TypedSpec from = n instanceof TypedPropertyAccess pa ? pa.source()
                : n instanceof TypedMilestonedAccess ma ? ma.source() : null;
        from = from == null ? null : Pipelines.unwrapToOne(from);
        return from instanceof TypedPropertyAccess || from instanceof TypedMilestonedAccess;
    }

    /** The navigation whose values {@code n} says something of together, a call given the list of them; null where
     *  it has none. The source's own query answers a row for each of them where its objects are several steps away. */
    static @com.legend.base.Nullable String combinedNavigation(TypedSpec n) {
        if (n instanceof TypedNativeCall c && Pipelines.unwrapToOne(c) == c) {
            for (TypedSpec a : c.args()) {
                String through = toOne(a) ? null : navigationOf(a);
                if (through != null) {
                    return through;
                }
            }
        }
        for (TypedSpec k : n.children()) {
            String through = combinedNavigation(k);
            if (through != null) {
                return through;
            }
        }
        return null;
    }

    private static @com.legend.base.Nullable String navigationOf(TypedSpec n) {
        if (n instanceof TypedPropertyAccess pa && !toOne(pa)
                && Type.asClassType(pa.info().type()) instanceof Type.ClassType) {
            return SyntheticHeads.realHead(pa.property());
        }
        if (n instanceof TypedMilestonedAccess ma && !toOne(ma)
                && Type.asClassType(ma.info().type()) instanceof Type.ClassType) {
            return SyntheticHeads.realHead(ma.property());
        }
        for (TypedSpec k : n.children()) {
            String through = navigationOf(k);
            if (through != null) {
                return through;
            }
        }
        return null;
    }

    private static boolean path(TypedSpec e, String srcVar) {
        TypedSpec n = Pipelines.unwrapToOne(e);
        return n instanceof TypedVariable v && v.name().equals(srcVar)
                || n instanceof TypedPropertyAccess pa && path(pa.source(), srcVar)
                || n instanceof TypedNewInstanceCast c && path(c.source(), srcVar);
    }


    // ---- an association between sets ---------------------------------------

    /** {@code values} seen through {@code to}, kept by its own ~filter. */
    private Val seen(TypedSpec values, ClassSources.PureSet to) {
        List<TypedSpec> at = Pipelines.unwrapToOne(values) instanceof TypedMilestonedAccess ma && !ma.sweep()
                ? ma.dates() : List.of();
        if (to.extent() instanceof TypedFilter f) {
            TypedSpec shown = filtered(values, f, to);
            return toOne(values) ? new Mapped(values, to, holds(values, f), shown, at) : new Mapped(shown, to, at);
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
        ClassSources.PureSet to = sources.pureSet(mappingFqn, targetClass, pm.targetSetId(), context);
        if (from == null && to == null) {
            return null;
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
        TypedSpec body = plain(sources.conditionInlined(cond.body().get(cond.body().size() - 1)), env);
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
    private TypedSpec holds(TypedSpec value, TypedFilter f) {
        Map<String, Val> in = new HashMap<>(Map.of(A_SETS_CODE, new Plain(value)));
        in.put(f.predicate().parameters().get(0), new Plain(value));
        TypedSpec here = plain(f.predicate().body().get(0), in);
        return f.source() instanceof TypedFilter g ? java.util.Objects.requireNonNull(and(holds(value, g), here))
                : here;
    }

    /** The target set's own ~filter on the values it is given. */
    private TypedSpec filtered(TypedSpec values, TypedFilter f, ClassSources.PureSet to) {
        TypedSpec of = f.source() instanceof TypedFilter g ? filtered(values, g, to) : values;
        if (!(f.source() instanceof TypedFilter || f.source() instanceof TypedGetAll)) {
            throw new Cannot("a target set over " + f.source().getClass().getSimpleName());
        }
        TypedLambda keep = inner(f.predicate(), new HashMap<>(Map.of(A_SETS_CODE, new Plain(values))));
        Multiplicity m = of.info().multiplicity() instanceof Multiplicity.Bounded b && b.isToOne()
                ? Multiplicity.Bounded.ZERO_ONE : Multiplicity.Bounded.ZERO_MANY;
        return filter(of, keep, new ExprType(of.info().type(), m), f.stamp());
    }

    /** The evaluation of one set's own code. */
    private final class Transforms {
        private final Map<String, Val> env;
        private final ClassSources.@com.legend.base.Nullable PureSet set;

        Transforms(ClassSources.PureSet set, TypedSpec source) {
            this.set = set;
            this.env = new HashMap<>(Map.of(set.srcVar(), new Plain(source), A_SETS_CODE, MARK));
        }

        Transforms(Map<String, Val> env) {
            this.set = null;
            this.env = new HashMap<>(env);
            this.env.put(A_SETS_CODE, MARK);
        }

        Val of(TypedSpec e) {
            TypedSpec n = e instanceof TypedNativeCall c && Pipelines.unwrapToOne(c) instanceof TypedNewInstanceCast in
                    ? in : e;
            if (n instanceof TypedNewInstanceCast cast) {
                Val v = of(cast.source());
                if (!(v instanceof Plain p)) {
                    throw new Cannot("a cast of a cast");
                }
                String mapping = java.util.Objects.requireNonNull(set).mappingFqn();
                ClassSources.PureSet to = sources.pureSet(mapping, cast.classFqn(), cast.targetSetId(), context);
                if (to == null && Type.asClassType(p.n().info().type()) instanceof Type.ClassType value) {
                    List<ClassSources.PureSet> members = sources.unionMembersOf(mapping, cast.classFqn(), value.fqn(),
                            context);
                    to = members == null ? null : sources.asOne(mapping, cast.classFqn(), members);
                    if (members != null && to == null) {
                        if (ofADocument(ofOneOfThem(p.n()))) {
                            throw new Cannot(CatalogFeature.M2M_NESTED_SET, "objects inside a JSON record, of the union"
                                    + " that maps '" + cast.classFqn() + "', several of whose members may keep one");
                        }
                        Val branched = branched(p.n(), mapping, cast.classFqn(), members);
                        if (branched == null && toOne(p.n())) {
                            return new Several(cast.classFqn(), members.stream().map(m -> (Mapped) seen(p.n(), m))
                                    .toList());
                        }
                        if (branched == null) {
                            throw new Cannot(CatalogFeature.M2M_NESTED_SET, "the objects of the union that maps '"
                                    + cast.classFqn() + "', several of whose members may keep one, other than by a"
                                    + " property of its source");
                        }
                        return branched;
                    }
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
                if (Type.asClassType(p.n().info().type()) instanceof Type.ClassType from
                        && !sources.ctx().isSubtype(from.fqn(), to.from().fqn())) {
                    throw new Cannot("a value of " + from.fqn() + " for a set from " + to.from().fqn());
                }
                return seen(p.n(), to);
            }
            return eval(n, env);
        }

    }
}
