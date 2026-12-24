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
import com.legend.compiler.spec.typed.TypedProject;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedSelect;
import com.legend.compiler.spec.typed.TypedSerialize;
import com.legend.compiler.spec.typed.TypedSerializeGraph;
import com.legend.compiler.spec.typed.TypedSlice;
import com.legend.compiler.spec.typed.TypedSort;
import com.legend.compiler.spec.typed.TypedSortBy;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedVariable;
import com.legend.error.CatalogFeature;
import com.legend.error.NotImplementedException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.IntSupplier;

/** SPIKE, not for merging. A query over a class whose set is a union with members mapped in Pure: each member answers
 *  it from its own source, and the rows are put together. What a sort, a cut or a filter above a cut reads of an object
 *  is a column of each member's own answer, so those are done over the rows. */
final class UnionQueries {

    /** A column a graph's object carries beside itself: what the query orders or keeps it by. */
    static final String KEY = "u_said_";
    private static final String RESULT = "result";
    private static final String ROW = "u_row";
    private static final String MEMBER = "u_member";

    private final ClassSources sources;
    private final BiFunction<StoreResolver.Context, String, String> dispatch;
    private final BiFunction<TypedSpec, StoreResolver.Context, TypedSpec> resolve;
    private final IntSupplier fresh;

    UnionQueries(ClassSources sources, BiFunction<StoreResolver.Context, String, String> dispatch,
            BiFunction<TypedSpec, StoreResolver.Context, TypedSpec> resolve, IntSupplier fresh) {
        this.sources = sources;
        this.dispatch = dispatch;
        this.resolve = resolve;
        this.fresh = fresh;
    }

    private static NotImplementedException unsolved(String what) {
        return new NotImplementedException(CatalogFeature.M2M_NESTED_SET, "UNION SPIKE, not solved: " + what);
    }

    /** What is done to the objects, each member's own and then the rows'. */
    private record Chain(TypedSpec perMember, List<TypedSpec> overRows, TypedGetAll root) {}

    private static @com.legend.base.Nullable Chain chain(TypedSpec of) {
        List<TypedSpec> down = new ArrayList<>();
        TypedSpec at = of;
        while (!(at instanceof TypedGetAll)) {
            if (at instanceof TypedNativeCall nc && com.legend.builtin.Pure.AT_COLLECTION_FIRST.contains(nc.callee().id())) {
                down.add(0, new TypedLimit(nc.args().get(0), new TypedCInteger(1L, ExprType.one(Type.Primitive.INTEGER)),
                        nc.info()));
                at = nc.args().get(0);
                continue;
            }
            boolean step = at instanceof TypedFilter || at instanceof TypedSortBy || at instanceof TypedLimit
                    || at instanceof TypedDrop || at instanceof TypedSlice
                    || at instanceof com.legend.compiler.spec.typed.TypedDistinct
                    || (at instanceof TypedPropertyAccess || at instanceof TypedMap)
                            && Type.asClassType(at.info().type()) instanceof Type.ClassType;
            if (!step) {
                return null;
            }
            down.add(0, at);
            at = at.children().get(0);
        }
        TypedSpec per = at;
        List<TypedSpec> rows = new ArrayList<>();
        for (TypedSpec op : down) {
            boolean each = op instanceof TypedFilter || op instanceof TypedPropertyAccess || op instanceof TypedMap;
            if (rows.isEmpty() && each) {
                per = op;
            } else {
                rows.add(op);
            }
        }
        return new Chain(per, rows, (TypedGetAll) at);
    }

    /** {@code n}'s rows, a terminal over a union's objects; null where it is none. */
    @com.legend.base.Nullable TypedSpec of(TypedSpec n, StoreResolver.Context context) {
        TypedSpec from = n instanceof TypedSerialize s && s.source() instanceof TypedGraphFetch f ? f.source()
                : n.children().isEmpty() ? null : n.children().get(0);
        if (from == null || n instanceof TypedFilter || n instanceof TypedSortBy
                || Type.asClassType(from.info().type()) == null) {
            return null;
        }
        Chain c = chain(from);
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
            case TypedNativeCall nc when nc.args().size() == 1
                    && (com.legend.builtin.Pure.AT_COLLECTION_SIZE.contains(nc.callee().id())
                            || com.legend.builtin.Pure.AT_COLLECTION_COUNT.contains(nc.callee().id())) ->
                    size(nc, c, members, context);
            case TypedMap m when m.mapper().body().size() == 1 -> values(m, c, members, context);
            case TypedPropertyAccess pa when Type.asClassType(pa.info().type()) == null ->
                    values(pa, c, members, context);
            default -> null;
        };
    }

    /** {@code chain} over the objects of {@code m} alone. */
    private TypedSpec of(TypedSpec chain, TypedGetAll root, ClassSources.Member m, List<ClassSources.Member> all) {
        if (chain == root) {
            return new TypedGetAll(m.classFqn(), root.milestoning(), root.versionSweep(), root.forEachDate(),
                    new ExprType(new Type.ClassType(m.classFqn()), root.info().multiplicity()), m.setId());
        }
        List<TypedSpec> kids = new ArrayList<>(chain.children());
        kids.set(0, of(kids.get(0), root, m, all));
        for (int i = 1; i < kids.size(); i++) {
            kids.set(i, read(kids.get(i), root.classFqn(), m, all));
        }
        return chain.withChildren(kids);
    }

    /** {@code n}, code that reads the union's objects, over {@code m}'s: a property {@code m} does not map and another
     *  member does is nothing there. */
    private TypedSpec read(TypedSpec n, String union, ClassSources.Member m, List<ClassSources.Member> all) {
        if (n instanceof TypedPropertyAccess pa && Type.asClassType(pa.source().info().type()) instanceof Type.ClassType c
                && c.fqn().equals(union) && !m.maps().contains(pa.property())
                && all.stream().anyMatch(o -> o.maps().contains(pa.property()))) {
            return new TypedCollection(List.of(), new ExprType(pa.info().type(), Multiplicity.Bounded.ZERO_ONE));
        }
        return n.mapChildren(k -> read(k, union, m, all));
    }

    private List<TypedFuncCol> read(List<TypedFuncCol> columns, String union, ClassSources.Member m,
            List<ClassSources.Member> all) {
        return columns.stream().map(k -> new TypedFuncCol(k.name(), (TypedLambda) read(k.fn(), union, m, all),
                k.documentation())).toList();
    }

    /** What the rows' operations read of an object, a column each. */
    private static List<TypedFuncCol> said(Chain c) {
        List<TypedFuncCol> out = new ArrayList<>();
        for (TypedSpec op : c.overRows()) {
            TypedLambda reads = op instanceof TypedFilter f ? f.predicate() : op instanceof TypedSortBy s ? s.key()
                    : null;
            if (reads != null) {
                if (reads.body().size() != 1) {
                    throw unsolved("a lambda of several statements above a cut");
                }
                out.add(new TypedFuncCol(KEY + out.size(), reads));
            }
        }
        return out;
    }

    private TypedSpec project(TypedProject p, Chain c, List<ClassSources.Member> members, StoreResolver.Context context) {
        List<TypedFuncCol> said = said(c);
        boolean cut = c.overRows().stream().anyMatch(o -> !(o instanceof TypedSortBy));
        if (cut && p.columns().stream().anyMatch(k -> !toOne(k.fn()))) {
            throw unsolved("a list projected of objects that were cut first");
        }
        List<TypedFuncCol> columns = new ArrayList<>(p.columns());
        columns.addAll(said);
        TypedSpec rows = over(c, together(c, columns, members, context, p.info()), List.of());
        return said.isEmpty() ? rows : new TypedSelect(rows, p.columns().stream().map(TypedFuncCol::name).toList(),
                p.info());
    }

    /** Each member's projection to {@code columns}, put together. */
    private TypedSpec together(Chain c, List<TypedFuncCol> columns, List<ClassSources.Member> members, StoreResolver.Context context,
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
        ExprType info = ExprType.one(Type.relation(new Type.RelationType(schema)));
        TypedSpec all = null;
        for (ClassSources.Member id : members) {
            TypedSpec one = resolve.apply(new TypedProject(of(c.perMember(), c.root(), id, members),
                    read(columns, c.root().classFqn(), id, members), info), context);
            all = all == null ? one : new TypedConcatenate(all, one, info);
        }
        return Objects.requireNonNull(all);
    }

    /** What the query does above its first cut, over {@code rows}. */
    private TypedSpec over(Chain c, TypedSpec rows, List<TypedSort.TypedSortKey> last) {
        TypedSpec at = rows;
        List<TypedSort.TypedSortKey> order = new ArrayList<>();
        int said = 0;
        for (TypedSpec op : c.overRows()) {
            if (op instanceof TypedSortBy s) {
                order.add(0, new TypedSort.TypedSortKey(KEY + said++, s.ascending(), null));
                continue;
            }
            if (!(op instanceof TypedFilter) || !order.isEmpty()) {
                order.addAll(last);   // which rows a cut keeps is the union's order where nothing else says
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
                default -> throw unsolved(op.getClass().getSimpleName() + " over a union's objects");
            };
        }
        return sorted(at, order);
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
                throw unsolved("an aggregate of a union with an order of its own");
            }
            columns.add(new TypedFuncCol("u_by_" + columns.size(), whole(a.map()) ? one(a.map()) : a.map()));
        }
        columns.addAll(said(c));
        TypedSpec rows = over(c, together(c, columns, members, context, null), List.of());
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
        List<TypedFuncCol> columns = new ArrayList<>(List.of(new TypedFuncCol("u_one", each)));
        columns.addAll(said(c));
        var size = sources.ctx().findFunction("meta::pure::functions::relation::size").get(0);
        return new TypedNativeCall(size, List.of(over(c, together(c, columns, members, context, null), List.of())), nc.info());
    }

    /** One value an object, or a list of them. */
    private TypedSpec values(TypedSpec n, Chain c, List<ClassSources.Member> members, StoreResolver.Context context) {
        if (!c.overRows().isEmpty()) {
            throw unsolved("the values of objects that were sorted or cut");
        }
        TypedSpec all = null;
        for (ClassSources.Member id : members) {
            List<TypedSpec> kids = new ArrayList<>(n.children());
            kids.set(0, of(kids.get(0), c.root(), id, members));
            for (int i = 1; i < kids.size(); i++) {
                kids.set(i, read(kids.get(i), c.root().classFqn(), id, members));
            }
            TypedSpec one = resolve.apply(n.withChildren(kids), context);
            all = all == null ? one : new TypedConcatenate(all, one, Type.isRelation(one.info().type())
                    ? TypedConcatenate.unionInfo(all, one, n.info().multiplicity()) : n.info());
        }
        return Objects.requireNonNull(all);
    }

    // ---- a graph fetch ------------------------------------------------------

    private TypedSpec serialize(TypedSerialize s, Chain c, List<ClassSources.Member> members, StoreResolver.Context context) {
        if (s.config().isPresent()) {
            throw unsolved("a serialize config");
        }
        boolean checked = s.source() instanceof TypedGraphFetch f && f.checked();
        List<TypedFuncCol> said = said(c);
        List<TypedSerializeGraph> graphs = new ArrayList<>();
        for (ClassSources.Member id : members) {
            TypedSpec from = of(c.perMember(), c.root(), id, members);
            List<TypedGraphTree> tree = forMember(s.tree(), id);
            if (!said.isEmpty()) {
                tree = new ArrayList<>(id.pure() ? tree : itself(tree, from.info().type()));
                for (TypedFuncCol k : read(said, c.root().classFqn(), id, members)) {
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

    /** A relational member's tree, each node its value: the same tree, which can hold one more. */
    private List<TypedGraphTree> itself(List<TypedGraphTree> nodes, Type of) {
        List<TypedGraphTree> out = new ArrayList<>();
        String cls = ((Type.ClassType) Objects.requireNonNull(Type.asClassType(of))).fqn();
        for (TypedGraphTree t : nodes) {
            var p = sources.ctx().findProperty(cls, t.property()).orElse(null);
            if (!(p instanceof com.legend.compiler.element.Property.Stored) || !t.args().isEmpty() || t.subTypeFqn() != null) {
                throw unsolved("a relational member's node " + t.property() + " beside a sort or a cut");
            }
            TypedVariable v = new TypedVariable("u_v" + fresh.getAsInt(), ExprType.one(of));
            TypedSpec value = new TypedPropertyAccess(v, t.property(), new ExprType(p.type(), p.multiplicity()));
            Type child = Type.asClassType(p.type());
            out.add(TypedGraphTree.of(t.alias() != null ? t.alias() : t.property(), new TypedLambda(List.of(v.name()),
                    List.of(value), ExprType.one(new Type.FunctionType(List.of(new Type.Param(of, Multiplicity.Bounded.ONE)),
                    new Type.Param(p.type(), p.multiplicity())))), child == null ? null : ((Type.ClassType) child).fqn(),
                    child == null ? List.of() : itself(t.children(), child)));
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
                    .findFirst().orElseThrow(() -> unsolved("a member that does not say " + name)).fn().functionType()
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
        TypedSpec put = over(c, Objects.requireNonNull(all), last);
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
