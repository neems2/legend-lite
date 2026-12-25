// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.resolver;

import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Multiplicity;
import com.legend.compiler.element.type.PlatformTypes;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedAggCol;
import com.legend.compiler.spec.typed.TypedCInteger;
import com.legend.compiler.spec.typed.TypedCollection;
import com.legend.compiler.spec.typed.TypedConcatenate;
import com.legend.compiler.spec.typed.TypedDrop;
import com.legend.compiler.spec.typed.TypedExtendWindow;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedFuncCol;
import com.legend.compiler.spec.typed.TypedGetAll;
import com.legend.compiler.spec.typed.TypedGraphFetch;
import com.legend.compiler.spec.typed.TypedGraphTree;
import com.legend.compiler.spec.typed.TypedGroupBy;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedLimit;
import com.legend.compiler.spec.typed.TypedMap;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedOver;
import com.legend.compiler.spec.typed.TypedProject;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedSelect;
import com.legend.compiler.spec.typed.TypedSerialize;
import com.legend.compiler.spec.typed.TypedSerializeGraph;
import com.legend.compiler.spec.typed.TypedSlice;
import com.legend.compiler.spec.typed.TypedSort;
import com.legend.compiler.spec.typed.TypedSortBy;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedSubst;
import com.legend.compiler.spec.typed.TypedVariable;
import com.legend.compiler.spec.typed.VarUse;
import com.legend.error.CatalogFeature;
import com.legend.error.NotImplementedException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.IntSupplier;

/** A query over a class whose set is a union with members mapped in Pure: each member answers it from its own source,
 *  and the rows are put together. What a sort, a cut or a filter above a cut reads of an object is a column of each
 *  member's own answer, so those are done over the rows. */
final class UnionQueries {

    /** A column a graph's object carries beside itself: what the query orders or keeps it by. */
    static final String KEY = "u_said_";
    private static final String RESULT = "result";
    private static final String ROW = "u_row";
    private static final String MEMBER = "u_member";

    private final ClassSources sources;
    private final Callees callees;
    private final BiFunction<StoreResolver.Context, String, String> dispatch;
    private final BiFunction<TypedSpec, StoreResolver.Context, TypedSpec> resolve;
    private final IntSupplier fresh;

    UnionQueries(ClassSources sources, BiFunction<StoreResolver.Context, String, String> dispatch,
            BiFunction<TypedSpec, StoreResolver.Context, TypedSpec> resolve, IntSupplier fresh) {
        this.sources = sources;
        this.callees = new Callees(sources.ctx());
        this.dispatch = dispatch;
        this.resolve = resolve;
        this.fresh = fresh;
    }

    private static NotImplementedException refused(String what) {
        return new NotImplementedException(CatalogFeature.M2M_NESTED_SET, "a query over a union with members mapped in"
                + " Pure reads " + what + ", which is not supported yet");
    }

    /** What is done to the objects, each member's own and then the rows'. */
    private record Chain(TypedSpec perMember, List<TypedSpec> overRows, TypedGetAll root) {}

    /** {@code of} taken apart; {@code ordered}, whether the order of its objects says something. */
    private static @com.legend.base.Nullable Chain chain(TypedSpec of, boolean ordered) {
        List<TypedSpec> down = new ArrayList<>();
        TypedSpec at = of;
        while (!(at instanceof TypedGetAll)) {
            TypedSpec onRows = at instanceof TypedNativeCall nc && !distinct(at) ? ClassSorts.onRows(nc) : null;
            if (onRows != null) {
                at = onRows;
                continue;
            }
            if (!cuts(at) && !(at instanceof TypedFilter) && !(at instanceof TypedSortBy)
                    && !distinct(at) && !navigates(at)) {
                return null;
            }
            ordered |= cuts(at);
            if (ordered || !(at instanceof TypedSortBy)) {
                down.add(0, at);
            }
            at = at.children().get(0);
        }
        TypedSpec per = at;
        List<TypedSpec> rows = new ArrayList<>();
        boolean own = true;   // each member's objects are its own, until a navigation leads two of them to one
        for (TypedSpec op : down) {
            boolean each = rows.isEmpty() || !navigates(op) && rows.stream().allMatch(TypedSortBy.class::isInstance);
            if (each && (op instanceof TypedFilter || navigates(op) || distinct(op) && own)) {
                List<TypedSpec> kids = new ArrayList<>(op.children());
                kids.set(0, per);
                per = op.withChildren(kids);
                own &= !navigates(op);
            } else {
                rows.add(op);
            }
        }
        return new Chain(per, rows, (TypedGetAll) at);
    }

    private static boolean navigated(TypedSpec chain) {
        return !(chain instanceof TypedGetAll) && (navigates(chain) || navigated(chain.children().get(0)));
    }

    private static boolean cuts(TypedSpec op) {
        return op instanceof TypedLimit || op instanceof TypedDrop || op instanceof TypedSlice;
    }

    private static boolean distinct(TypedSpec op) {
        return op instanceof TypedNativeCall nc && Pipelines.isClassDistinct(nc);
    }

    /** Whether {@code op} goes from the objects to others. */
    private static boolean navigates(TypedSpec op) {
        return (op instanceof TypedPropertyAccess || op instanceof TypedMap)
                && Type.asClassType(op.info().type()) instanceof Type.ClassType;
    }

    /** {@code read}, a lambda over the objects there are after {@code ops}, as one over those there are before them:
     *  what {@code ops} navigate is read off these. */
    private TypedLambda before(List<TypedSpec> ops, TypedLambda read) {
        if (read.body().size() != 1) {
            throw refused("a lambda of several statements above a cut");
        }
        List<TypedSpec> path = ops.stream().filter(UnionQueries::navigates).toList();
        if (path.isEmpty()) {
            return read;
        }
        TypedVariable x = new TypedVariable("u_x", ExprType.one(path.get(0).children().get(0).info().type()));
        TypedSpec at = x;
        for (TypedSpec step : path) {
            at = each(at, step instanceof TypedMap m ? m.mapper() : read((TypedPropertyAccess) step));
        }
        return over(x, each(at, read));
    }

    /** What {@code read} reads of {@code of}: of the object, or of each of several. */
    private static TypedSpec each(TypedSpec of, TypedLambda read) {
        TypedSpec body = read.body().get(0);
        String object = read.parameters().get(0);
        boolean one = of.info().multiplicity() instanceof Multiplicity.Bounded b && b.isToOne();
        if (one && (of instanceof TypedVariable || path(body, object))) {
            return TypedSubst.apply(body, Map.of(object, of)).withInfo(of instanceof TypedVariable ? body.info()
                    : new ExprType(body.info().type(), atMost(body.info().multiplicity())));
        }
        ExprType info = new ExprType(body.info().type(), one ? atMost(body.info().multiplicity())
                : Multiplicity.Bounded.ZERO_MANY);
        return body instanceof TypedPropertyAccess p && p.source() instanceof TypedVariable v
                && v.name().equals(object) ? new TypedPropertyAccess(of, p.property(), info)
                : new TypedMap(of, read, info);
    }

    /** Whether {@code n} is a property of {@code object}, or of what one leads to. */
    private static boolean path(TypedSpec n, String object) {
        return n instanceof TypedVariable v ? v.name().equals(object)
                : n instanceof TypedPropertyAccess pa && path(pa.source(), object);
    }

    private static Multiplicity atMost(Multiplicity m) {
        return m instanceof Multiplicity.Bounded b && b.isToOne() ? Multiplicity.Bounded.ZERO_ONE
                : Multiplicity.Bounded.ZERO_MANY;
    }

    /** {@code n}'s rows, a terminal over a union's objects; null where it is none. */
    @com.legend.base.Nullable TypedSpec of(TypedSpec n, StoreResolver.Context context) {
        TypedSpec from = n instanceof TypedSerialize s && s.source() instanceof TypedGraphFetch f ? f.source()
                : n.children().isEmpty() ? null : n.children().get(0);
        if (from == null || n instanceof TypedFilter || n instanceof TypedSortBy
                || Type.asClassType(from.info().type()) == null) {
            return null;
        }
        boolean counted = n instanceof TypedNativeCall nc && nc.args().size() == 1
                && (com.legend.builtin.Pure.AT_COLLECTION_SIZE.contains(nc.callee().id())
                        || com.legend.builtin.Pure.AT_COLLECTION_COUNT.contains(nc.callee().id()));
        Chain c = chain(from, !counted);
        if (c == null || c.root().setId() != null) {
            return null;
        }
        List<ClassSources.Member> members = sources.unionWithPure(c.root().classFqn(), context, dispatch);
        if (members == null) {
            return null;
        }
        return switch (n) {
            case TypedProject p -> project(p, c, members, context);
            case TypedGroupBy g -> groupBy(g, c, members, context);
            case TypedSerialize s -> serialize(s, c, members, context);
            case TypedNativeCall nc when counted -> size(nc, c, members, context);
            case TypedMap m when m.mapper().body().size() == 1 -> values(m, c, members, context);
            case TypedPropertyAccess pa when Type.asClassType(pa.info().type()) == null ->
                    // what the last step leads to is read off the objects it leaves
                    values(pa, c.overRows().isEmpty() && navigates(c.perMember()) ? new Chain(c.perMember().children()
                            .get(0), List.of(c.perMember()), c.root()) : c, members, context);
            default -> null;
        };
    }

    /** {@code chain} over the objects of {@code m} alone. */
    private TypedSpec of(TypedSpec chain, TypedGetAll root, ClassSources.Member m, List<ClassSources.Member> all,
            StoreResolver.Context context) {
        if (distinct(chain) && !sources.keyOf(dispatch.apply(context, root.classFqn()), m.classFqn(), m.setId(), context)
                .isEmpty()) {
            return of(chain.children().get(0), root, m, all, context);   // objects with a key are distinct
        }
        if (chain == root) {
            return new TypedGetAll(m.classFqn(), root.milestoning(), root.versionSweep(), root.forEachDate(),
                    new ExprType(new Type.ClassType(m.classFqn()), root.info().multiplicity()), m.setId());
        }
        List<TypedSpec> kids = new ArrayList<>(chain.children());
        kids.set(0, of(kids.get(0), root, m, all, context));
        for (int i = 1; i < kids.size(); i++) {
            kids.set(i, read(kids.get(i), new Type.ClassType(root.classFqn()), m, all));
        }
        return chain.withChildren(kids);
    }

    private static Type union(Chain c) {
        return new Type.ClassType(c.root().classFqn());
    }

    /** {@code n}, code that reads the union's objects, over {@code m}'s: a property {@code m} does not map and another
     *  member does is nothing there. */
    private TypedSpec read(TypedSpec n, Type union, ClassSources.Member m, List<ClassSources.Member> all) {
        if (n instanceof TypedPropertyAccess pa && union.equals(Type.asClassType(pa.source().info().type()))
                && !m.maps().contains(pa.property())
                && all.stream().anyMatch(o -> o.maps().contains(pa.property()))) {
            return new TypedCollection(List.of(), new ExprType(pa.info().type(), Multiplicity.Bounded.ZERO_ONE));
        }
        TypedSpec out = n.mapChildren(k -> read(k, union, m, all));
        return out instanceof TypedMap of && of.source() instanceof TypedCollection none && none.elements().isEmpty()
                ? new TypedCollection(List.of(), new ExprType(of.info().type(), Multiplicity.Bounded.ZERO_ONE)) : out;
    }

    private List<TypedFuncCol> read(List<TypedFuncCol> columns, Type union, ClassSources.Member m,
            List<ClassSources.Member> all) {
        return columns.stream().map(k -> new TypedFuncCol(k.name(), (TypedLambda) read(k.fn(), union, m, all),
                k.documentation())).toList();
    }

    /** What the rows' operations read of an object, a column each. */
    private List<TypedFuncCol> said(Chain c) {
        List<TypedFuncCol> out = new ArrayList<>();
        for (int i = 0; i < c.overRows().size(); i++) {
            TypedSpec op = c.overRows().get(i);
            TypedLambda reads = op instanceof TypedFilter f ? f.predicate() : op instanceof TypedSortBy s ? s.key()
                    : null;
            if (reads != null) {
                out.add(new TypedFuncCol(KEY + out.size(), before(c.overRows().subList(0, i), reads)));
            }
        }
        return out;
    }

    private TypedSpec project(TypedProject p, Chain c, List<ClassSources.Member> members, StoreResolver.Context context) {
        TypedSpec rows = rows(p.columns(), c, members, context, p.info());
        List<String> names = p.columns().stream().map(TypedFuncCol::name).toList();
        return names.size() == Type.requireRelationSchema(rows.info().type()).columns().size() ? rows
                : new TypedSelect(rows, names, p.info());
    }

    /** What {@code asked} reads of the query's objects, a column each, and beside them what orders or keeps the rows.
     *  A cut counts objects: where one it kept is several rows, each row says which it is of. */
    private TypedSpec rows(List<TypedFuncCol> asked, Chain c, List<ClassSources.Member> members,
            StoreResolver.Context context, @com.legend.base.Nullable ExprType like) {
        List<TypedSpec> ops = c.overRows();
        List<TypedFuncCol> read = new ArrayList<>(asked);
        if (asked.stream().noneMatch(k -> VarUse.reads(k.fn().body().get(0), k.fn().parameters().get(0)))
                && ofEachLedTo(ops, context) instanceof TypedFuncCol each) {
            read.add(each);
        }
        List<TypedFuncCol> columns = new ArrayList<>();
        boolean several = false;
        for (TypedFuncCol k : read) {
            columns.add(new TypedFuncCol(k.name(), before(ops, k.fn()), k.documentation()));
            for (int i = 0; i < ops.size(); i++) {
                several |= cuts(ops.get(i)) && !toOne(before(ops.subList(i + 1, ops.size()), k.fn()));
            }
        }
        columns.addAll(said(c));
        if (!several) {
            return over(c, together(c, columns, List.of(), members, context, like), List.of(), false);
        }
        String mapping = dispatch.apply(context, c.root().classFqn());
        List<Map<String, ExprType>> keys = new ArrayList<>();
        List<TypedSort.TypedSortKey> last = new ArrayList<>(List.of(new TypedSort.TypedSortKey(MEMBER, true, null)));
        for (ClassSources.Member m : members) {
            Map<String, ExprType> key = sources.keyOf(mapping, m.classFqn(), m.setId(), context);
            if (key.isEmpty() || navigated(c.perMember())
                    || ops.stream().takeWhile(o -> !cuts(o)).anyMatch(UnionQueries::navigates)) {
                throw refused("a list projected of objects that were cut first and have no key");
            }
            for (int k = 0; k < key.size(); k++) {
                last.add(new TypedSort.TypedSortKey(name(keys.size(), k), true, null));
            }
            keys.add(key);
        }
        return over(c, together(c, columns, keys, members, context, like), last, true);
    }

    /** A column read of what an object leads to by {@code ops}, for each of which there is a row though nothing asked
     *  reads it; null where that is one at most. */
    private @com.legend.base.Nullable TypedFuncCol ofEachLedTo(List<TypedSpec> ops, StoreResolver.Context context) {
        List<TypedSpec> path = ops.stream().filter(UnionQueries::navigates).toList();
        if (path.isEmpty()) {
            return null;
        }
        var to = (Type.ClassType) Objects.requireNonNull(Type.asClassType(path.get(path.size() - 1).info().type()));
        TypedVariable x = new TypedVariable("u_x", ExprType.one(to));
        if (toOne(before(ops, over(x, x)))) {
            return null;
        }
        var key = sources.unionWithPure(to.fqn(), context, dispatch) != null ? null : sources.keyOf(dispatch.apply(
                context, to.fqn()), to.fqn(), null, context).entrySet().stream().findFirst().orElse(null);
        if (key == null) {
            throw refused("nothing of the objects that sorted or cut ones lead to, which have no key");
        }
        return new TypedFuncCol("u_each", over(x, new TypedPropertyAccess(x, key.getKey(),
                new ExprType(key.getValue().type(), Multiplicity.Bounded.ZERO_ONE))));
    }

    /** Which object of its members a row is of: the member, and that one's {@code keys}. */
    private static List<TypedFuncCol> whose(List<Map<String, ExprType>> keys, int member, Type.ClassType of) {
        List<TypedFuncCol> out = new ArrayList<>();
        if (keys.isEmpty()) {
            return out;
        }
        TypedVariable x = new TypedVariable("u_x", ExprType.one(of));
        out.add(new TypedFuncCol(MEMBER, over(x, new TypedCInteger((long) member, ExprType.one(Type.Primitive.INTEGER)))));
        for (int m = 0; m < keys.size(); m++) {
            int at = 0;
            for (Map.Entry<String, ExprType> k : keys.get(m).entrySet()) {
                ExprType type = new ExprType(k.getValue().type(), Multiplicity.Bounded.ZERO_ONE);
                out.add(new TypedFuncCol(name(m, at++), over(x, m == member
                        ? new TypedPropertyAccess(x, k.getKey(), type) : new TypedCollection(List.of(), type))));
            }
        }
        return out;
    }

    /** Each member's projection to {@code columns}, put together; {@code keys} where the rows say whose they are. */
    private TypedSpec together(Chain c, List<TypedFuncCol> columns, List<Map<String, ExprType>> keys,
            List<ClassSources.Member> members, StoreResolver.Context context,
            @com.legend.base.Nullable ExprType like) {
        List<Type.Column> schema = new ArrayList<>();
        for (TypedFuncCol k : columns) {
            var r = k.fn().functionType().result();
            Multiplicity m = r.multiplicity() instanceof Multiplicity.Bounded b && b.isToOne() ? b
                    : Multiplicity.Bounded.ZERO_ONE;
            schema.add(new Type.Column(k.name(), r.type(), m));
        }
        Type.RelationType declared = like == null ? null : Type.relationSchema(like.type());
        if (declared != null) {
            for (int i = 0; i < declared.columns().size(); i++) {
                schema.set(i, declared.columns().get(i));
            }
        }
        for (TypedFuncCol k : whose(keys, 0, new Type.ClassType(c.root().classFqn()))) {
            var r = k.fn().functionType().result();
            schema.add(new Type.Column(k.name(), r.type(), r.multiplicity()));
        }
        ExprType info = ExprType.one(Type.relation(new Type.RelationType(schema)));
        TypedSpec all = null;
        for (int i = 0; i < members.size(); i++) {
            ClassSources.Member m = members.get(i);
            List<TypedFuncCol> own = new ArrayList<>(read(columns, union(c), m, members));
            own.addAll(whose(keys, i, new Type.ClassType(m.classFqn())));
            TypedSpec one = resolve.apply(new TypedProject(of(c.perMember(), c.root(), m, members, context), own, info), context);
            all = all == null ? one : new TypedConcatenate(all, one, info);
        }
        return Objects.requireNonNull(all);
    }

    private static TypedLambda over(TypedVariable x, TypedSpec body) {
        return new TypedLambda(List.of(x.name()), List.of(body), ExprType.one(new Type.FunctionType(
                List.of(new Type.Param(x.info().type(), Multiplicity.Bounded.ONE)),
                new Type.Param(body.info().type(), body.info().multiplicity()))));
    }

    /** What the query does above its first cut, over {@code rows}. Which rows a cut keeps is {@code last}, the
     *  union's order, where nothing else says; {@code ranked} where that tells the objects apart and one may be
     *  several rows. */
    private TypedSpec over(Chain c, TypedSpec rows, List<TypedSort.TypedSortKey> last, boolean ranked) {
        TypedSpec at = rows;
        List<TypedSort.TypedSortKey> order = new ArrayList<>();
        int said = 0;
        int ranks = 0;
        for (TypedSpec op : c.overRows()) {
            if (op instanceof TypedSortBy s) {
                order.add(0, new TypedSort.TypedSortKey(KEY + said++, s.ascending(), null));
                continue;
            }
            if (navigates(op)) {
                continue;   // read into the rows' own columns
            }
            if (distinct(op)) {
                throw refused("the distinct ones of objects that were cut first, or that others lead to");
            }
            if (ranked && cuts(op)) {
                List<TypedSort.TypedSortKey> places = new ArrayList<>(order);
                places.addAll(last);
                at = kept(at, places, op, "u_rank_" + ranks++);
                continue;
            }
            if (ranked) {
                Type.RelationType row = Type.requireRelationSchema(at.info().type());
                at = new TypedFilter(at, lambda(row, column(row, KEY + said++)), at.info(), TypedFilter.Stamp.NONE);
                continue;
            }
            if (!(op instanceof TypedFilter) || !order.isEmpty()) {
                order.addAll(last);
            }
            at = sorted(at, order);
            at = switch (op) {
                case TypedLimit l -> new TypedLimit(at, l.count(), at.info());
                case TypedDrop d -> new TypedDrop(at, d.count(), at.info());
                case TypedSlice s -> new TypedSlice(at, s.start(), s.stop(), at.info(), TypedSlice.OF_A_RELATION);
                case TypedFilter f -> {
                    Type.RelationType row = Type.requireRelationSchema(at.info().type());
                    yield new TypedFilter(at, lambda(row, column(row, KEY + said++)), at.info(),
                            TypedFilter.Stamp.NONE);
                }
                default -> throw new IllegalStateException("resolver bug: " + op.getClass().getSimpleName()
                        + " over a union's rows");
            };
        }
        return sorted(at, order);
    }

    /** The rows of the objects {@code cut} keeps: an object's place is its rank in {@code order}. */
    private TypedSpec kept(TypedSpec rows, List<TypedSort.TypedSortKey> order, TypedSpec cut, String place) {
        ExprType integer = ExprType.one(Type.Primitive.INTEGER);
        Type.RelationType row = Type.requireRelationSchema(rows.info().type());
        ExprType window = ExprType.one(new Type.GenericType(PlatformTypes.WINDOW, List.of(row)));
        List<TypedSpec> args = List.of(new TypedVariable("p", rows.info()), new TypedVariable("w", window),
                new TypedVariable("r", ExprType.one(row)));
        TypedLambda rank = new TypedLambda(List.of("p", "w", "r"), List.of(new TypedNativeCall(sources.ctx().findFunction(
                com.legend.builtin.Pure.DENSE_RANK__RELATION_1__WINDOW_1__T_1.qualifiedName()).get(0), args, integer)),
                ExprType.one(new Type.FunctionType(args.stream().map(a -> new Type.Param(a.info().type(),
                        Multiplicity.Bounded.ONE)).toList(), new Type.Param(integer.type(), integer.multiplicity()))));
        List<Type.Column> columns = new ArrayList<>(row.columns());
        columns.add(new Type.Column(place, integer.type(), integer.multiplicity()));
        Type.RelationType placed = new Type.RelationType(columns);
        TypedSpec all = new TypedExtendWindow(rows, new TypedOver(List.of(), order, java.util.Optional.empty(), window),
                List.of(new TypedFuncCol(place, rank)), List.of(), ExprType.one(Type.relation(placed)));
        TypedSpec from = cut instanceof TypedDrop d ? d.count() : cut instanceof TypedSlice s ? s.start() : null;
        TypedSpec to = cut instanceof TypedLimit l ? l.count() : cut instanceof TypedSlice s ? s.stop() : null;
        for (TypedSpec bound : java.util.Arrays.asList(from, to)) {
            if (bound != null) {
                all = new TypedFilter(all, lambda(placed, new TypedNativeCall(callees.integers(bound == from
                        ? "greaterThan" : "lessThanEqual"), List.of(column(placed, place), bound),
                        ExprType.one(Type.Primitive.BOOLEAN))), all.info(), TypedFilter.Stamp.NONE);
            }
        }
        return all;
    }

    private static TypedSpec sorted(TypedSpec rows, List<TypedSort.TypedSortKey> order) {
        if (order.isEmpty()) {
            return rows;
        }
        TypedSpec out = new TypedSort(rows, order, rows.info());
        order.clear();
        return out;
    }

    private TypedSpec groupBy(TypedGroupBy g, Chain c, List<ClassSources.Member> members, StoreResolver.Context context) {
        List<TypedFuncCol> columns = new ArrayList<>();
        for (TypedGroupBy.GroupKey k : g.keys()) {
            columns.add(new TypedFuncCol("u_by_" + columns.size(), k.fn().orElseThrow()));
        }
        for (TypedAggCol a : g.aggs()) {
            if (!a.order().isEmpty()) {
                throw refused("an aggregate of a union with an order of its own");
            }
            columns.add(new TypedFuncCol("u_by_" + columns.size(), whole(a.map()) ? one(a.map()) : a.map()));
        }
        TypedSpec rows = rows(columns, c, members, context, null);
        Type.RelationType row = Type.requireRelationSchema(rows.info().type());
        List<TypedGroupBy.GroupKey> keys = new ArrayList<>();
        List<TypedAggCol> aggs = new ArrayList<>();
        int at = 0;
        for (TypedGroupBy.GroupKey k : g.keys()) {
            keys.add(new TypedGroupBy.GroupKey(k.column(), java.util.Optional.of(lambda(row, column(row, "u_by_" + at++)))));
        }
        for (TypedAggCol a : g.aggs()) {
            aggs.add(new TypedAggCol(a.name(), lambda(row, column(row, "u_by_" + at++)), a.reduce(), List.of()));
        }
        return new TypedGroupBy(rows, keys, aggs, g.info());
    }

    /** {@code x|$x}, the object itself, which only a count reduces. */
    private static boolean whole(TypedLambda l) {
        return l.body().size() == 1 && l.body().get(0) instanceof TypedVariable v
                && v.name().equals(l.parameters().get(0));
    }

    private static TypedLambda one(TypedLambda of) {
        ExprType integer = ExprType.one(Type.Primitive.INTEGER);
        return new TypedLambda(of.parameters(), List.of(new TypedCInteger(1L, integer)), ExprType.one(
                new Type.FunctionType(of.functionType().params(), new Type.Param(integer.type(), integer.multiplicity()))));
    }

    private TypedSpec size(TypedNativeCall nc, Chain c, List<ClassSources.Member> members, StoreResolver.Context context) {
        ExprType integer = ExprType.one(Type.Primitive.INTEGER);
        TypedVariable x = new TypedVariable("u_x", ExprType.one(nc.args().get(0).info().type()));
        TypedLambda each = new TypedLambda(List.of(x.name()), List.of(new TypedCInteger(1L, integer)), ExprType.one(
                new Type.FunctionType(List.of(new Type.Param(x.info().type(), x.info().multiplicity())),
                        new Type.Param(integer.type(), integer.multiplicity()))));
        var size = sources.ctx().findFunction("meta::pure::functions::relation::size").get(0);
        return new TypedNativeCall(size, List.of(rows(List.of(new TypedFuncCol("u_one", each)), c, members, context,
                null)), nc.info());
    }

    /** One value an object, or a list of them: a column of the objects' rows, which holds nothing for one that has
     *  none, and is read off them so that those are left out. */
    private TypedSpec values(TypedSpec n, Chain c, List<ClassSources.Member> members, StoreResolver.Context context) {
        TypedProject p = ScalarValueReads.scalarMapAsProject(n.children().get(0), n instanceof TypedMap m ? m.mapper()
                : read((TypedPropertyAccess) n), n.info().multiplicity());
        if (navigated(c.perMember()) || c.overRows().stream().anyMatch(UnionQueries::navigates)) {
            Type.Column cell = Type.requireRelationSchema(p.info().type()).columns().get(0);
            p = (TypedProject) p.withInfo(new ExprType(Type.relation(new Type.RelationType(List.of(new Type.Column(
                    cell.name(), cell.type(), Multiplicity.Bounded.ZERO_ONE)))), p.info().multiplicity()));
        }
        TypedSpec rows = rows(p.columns(), c, members, context, p.info());
        Type.RelationType row = Type.requireRelationSchema(rows.info().type());
        String value = p.columns().get(0).name();
        return new TypedProject(rows, List.of(new TypedFuncCol(value, lambda(row, column(row, value)))), p.info());
    }

    /** {@code x|$x.p}, one object's own read. */
    private TypedLambda read(TypedPropertyAccess p) {
        Type of = p.source().info().type();
        TypedVariable x = new TypedVariable("u_x", ExprType.one(of));
        ExprType value = new ExprType(p.info().type(), sources.propertyOf(((Type.ClassType) Objects.requireNonNull(
                Type.asClassType(of))).fqn(), p.property()).map(k -> k.multiplicity()).orElse(p.info().multiplicity()));
        return new TypedLambda(List.of(x.name()), List.of(new TypedPropertyAccess(x, p.property(), value)), ExprType.one(
                new Type.FunctionType(List.of(new Type.Param(of, Multiplicity.Bounded.ONE)),
                        new Type.Param(value.type(), value.multiplicity()))));
    }

    // ---- a graph fetch ------------------------------------------------------

    private TypedSpec serialize(TypedSerialize s, Chain c, List<ClassSources.Member> members, StoreResolver.Context context) {
        if (s.config().isPresent()) {
            throw refused("a serialize config");
        }
        if (c.overRows().stream().anyMatch(UnionQueries::navigates)) {
            throw refused("the objects a sorted or cut one leads to, as a graph");
        }
        boolean checked = s.source() instanceof TypedGraphFetch f && f.checked();
        List<TypedFuncCol> said = said(c);
        List<TypedSerializeGraph> graphs = new ArrayList<>();
        for (ClassSources.Member id : members) {
            TypedSpec from = of(c.perMember(), c.root(), id, members, context);
            List<TypedGraphTree> tree = forMember(s.tree(), id);
            if (!said.isEmpty()) {
                tree = new ArrayList<>(tree);
                for (TypedFuncCol k : read(said, union(c), id, members)) {
                    tree.add(TypedGraphTree.of(k.name(), k.fn(), null, List.of()));
                }
            }
            graphs.add((TypedSerializeGraph) resolve.apply(new TypedSerialize(new TypedGraphFetch(from, tree,
                    from.info(), checked), tree, s.config(), s.info(), s.readThroughExecuteValues()), context));
        }
        return together(graphs, c, said.size(), (s.source() instanceof TypedGraphFetch g ? g.source() : s.source()).info()
                .multiplicity());
    }

    /** {@code nodes} with a subtype's own written where {@code m}'s objects are that subtype, and left out where not. */
    private List<TypedGraphTree> forMember(List<TypedGraphTree> nodes, ClassSources.Member m) {
        List<TypedGraphTree> out = new ArrayList<>();
        for (TypedGraphTree t : nodes) {
            if (t.subTypeFqn() == null) {
                out.add(t);
            } else if (sources.ctx().isSubtype(m.classFqn(), t.subTypeFqn())) {
                out.addAll(t.children());
            }
        }
        return out;
    }

    /** The members' objects as one answer, each member's in its own order below the query's. */
    private TypedSerializeGraph together(List<TypedSerializeGraph> members, Chain c, int said, Multiplicity of) {
        ExprType object = new ExprType(new Type.ClassType(PlatformTypes.VARIANT), Multiplicity.Bounded.ONE);
        List<Type.Column> columns = new ArrayList<>(List.of(new Type.Column(RESULT, object.type(),
                object.multiplicity())));
        for (int e = 0; e < said; e++) {
            String name = KEY + e;
            columns.add(new Type.Column(name, members.get(0).orderKeys().stream().filter(k -> k.name().equals(name))
                    .findFirst().orElseThrow(() -> refused("a member that does not say " + name)).fn().functionType()
                    .result().type(), Multiplicity.Bounded.ZERO_ONE));
        }
        columns.add(new Type.Column(MEMBER, Type.Primitive.INTEGER, Multiplicity.Bounded.ONE));
        for (int i = 0; i < members.size(); i++) {
            List<TypedFuncCol> own = own(members.get(i));
            for (int k = 0; k < own.size(); k++) {
                columns.add(new Type.Column(name(i, k), own.get(k).fn().functionType().result().type(),
                        Multiplicity.Bounded.ZERO_ONE));
            }
        }
        Type.RelationType row = new Type.RelationType(columns);
        ExprType rows = new ExprType(Type.relation(row), Multiplicity.Bounded.ONE);
        TypedSpec all = null;
        List<TypedFuncCol> order = new ArrayList<>(List.of(new TypedFuncCol(TypedSerializeGraph.PK_ORDER_PREFIX + MEMBER,
                lambda(row, column(row, MEMBER)))));
        List<TypedSort.TypedSortKey> last = new ArrayList<>(List.of(new TypedSort.TypedSortKey(MEMBER, true, null)));
        for (int i = 0; i < members.size(); i++) {
            List<TypedFuncCol> own = own(members.get(i));
            for (int k = 0; k < own.size(); k++) {
                last.add(new TypedSort.TypedSortKey(name(i, k), own.get(k).name().startsWith(
                        TypedSerializeGraph.PK_ORDER_PREFIX), null));
            }
            List<TypedFuncCol> read = new ArrayList<>();
            for (Type.Column col : columns) {
                ExprType type = new ExprType(col.type(), col.multiplicity());
                TypedSpec value = col.name().equals(RESULT) || col.name().startsWith(KEY)
                        ? new TypedPropertyAccess(row(row), col.name(), type)
                        : col.name().equals(MEMBER) ? new TypedCInteger((long) i, type)
                        : new TypedCollection(List.of(), type);
                for (int k = 0; k < own.size(); k++) {
                    if (col.name().equals(name(i, k))) {
                        value = new TypedPropertyAccess(row(row), own.get(k).name(), type);
                    }
                }
                read.add(new TypedFuncCol(col.name(), lambda(row, value)));
            }
            for (int k = 0; k < own.size(); k++) {
                order.add(new TypedFuncCol((own.get(k).name().startsWith(TypedSerializeGraph.PK_ORDER_PREFIX)
                        ? TypedSerializeGraph.PK_ORDER_PREFIX : "") + name(i, k), lambda(row, column(row, name(i, k)))));
            }
            TypedSpec objects = new TypedProject(members.get(i), read, rows);
            all = all == null ? objects : new TypedConcatenate(all, objects, rows);
        }
        int at = 0;
        List<TypedFuncCol> first = new ArrayList<>();
        for (TypedSpec op : c.overRows()) {
            if (op instanceof TypedSortBy s) {
                first.add(0, new TypedFuncCol((s.ascending() ? TypedSerializeGraph.PK_ORDER_PREFIX : "") + KEY + at,
                        lambda(row, column(row, KEY + at))));
            }
            at += op instanceof TypedSortBy || op instanceof TypedFilter ? 1 : 0;
        }
        first.addAll(order);
        TypedSerializeGraph one = members.get(0);
        TypedSpec put = over(c, Objects.requireNonNull(all), last, false);
        if (!c.overRows().isEmpty()) {
            put = new TypedProject(put, columns.stream().map(k -> new TypedFuncCol(k.name(),
                    lambda(row, column(row, k.name())))).toList(), rows);
        }
        return new TypedSerializeGraph(put, ROW, List.of(new TypedFuncCol(RESULT,
                lambda(row, column(row, RESULT)))), List.of(), one.arrayWrap(), true, one.classFqn(),
                new ExprType(one.info().type(), of), false,
                List.of(), first);
    }

    private static List<TypedFuncCol> own(TypedSerializeGraph member) {
        return member.orderKeys().stream().filter(k -> !k.name().startsWith(KEY)).toList();
    }

    private static String name(int member, int key) {
        return "u_key_" + member + "_" + key;
    }

    private static boolean toOne(TypedLambda l) {
        return l.functionType().result().multiplicity() instanceof Multiplicity.Bounded b && b.isToOne();
    }

    private static TypedVariable row(Type.RelationType row) {
        return new TypedVariable(ROW, ExprType.one(row));
    }

    private static TypedSpec column(Type.RelationType row, String name) {
        Type.Column c = row.columns().stream().filter(k -> k.name().equals(name)).findFirst().orElseThrow();
        return new TypedPropertyAccess(row(row), name, new ExprType(c.type(), c.multiplicity()));
    }

    private static TypedLambda lambda(Type.RelationType row, TypedSpec body) {
        return new TypedLambda(List.of(ROW), List.of(body), ExprType.one(new Type.FunctionType(
                List.of(new Type.Param(row, Multiplicity.Bounded.ONE)),
                new Type.Param(body.info().type(), body.info().multiplicity()))));
    }
}
