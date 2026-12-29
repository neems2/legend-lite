// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.resolver;

import com.legend.base.Nullable;
import com.legend.builtin.Comparisons;
import com.legend.builtin.NativeFn;
import com.legend.builtin.Pure;
import com.legend.compiler.element.ModelContext;
import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Multiplicity;
import com.legend.compiler.element.type.PlatformTypes;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.Literals;
import com.legend.compiler.spec.typed.TypedAggCol;
import com.legend.compiler.spec.typed.TypedCast;
import com.legend.compiler.spec.typed.TypedConcatenate;
import com.legend.compiler.spec.typed.TypedCollection;
import com.legend.compiler.spec.typed.TypedDistinct;
import com.legend.compiler.spec.typed.TypedDrop;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedIf;
import com.legend.compiler.spec.typed.TypedJoin;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedLimit;
import com.legend.compiler.spec.typed.TypedMap;
import com.legend.compiler.spec.typed.TypedMilestonedAccess;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedSerialize;
import com.legend.compiler.spec.typed.TypedSlice;
import com.legend.compiler.spec.typed.TypedSortBy;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedSubQuery;
import com.legend.compiler.spec.typed.TypedSubst;
import com.legend.compiler.spec.typed.TypedVariable;
import com.legend.error.CatalogFeature;
import com.legend.error.NotImplementedException;
import com.legend.model.FunctionId;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * The questions a query asks about other objects than its own row's: how many there are, whether there is one, the
 * greatest of their values. Each is a query of its own over the objects the row leads to, so it is taken out of the
 * row's expressions here, before the row's joins are planned, and planned by the resolver as any query is
 * ({@link QuestionPlanner}). What stays on the row is what a joined row answers: a value of an object a to-one
 * path leads to, and a value for each object of a to-many one. A function of such an object is applied only where the
 * object is there.
 */
final class Questions {

    private final ModelContext ctx;
    private final Callees callees;
    private final Set<String> placesAround;

    /** {@code placesAround}: the names of the places in the questions around the one being asked. */
    Questions(ModelContext ctx, Callees callees, Set<String> placesAround) {
        this.ctx = ctx;
        this.callees = callees;
        this.placesAround = placesAround;
    }

    /** The places in a question where values of the row it is asked of go, each by a name neither the question nor one
     *  around it uses: two questions alike but for their variables' names have the same. */
    static final class Places {

        private final Set<String> used = new LinkedHashSet<>();
        private final List<String> names;
        private final List<TypedSpec> reads;

        private Places(TypedSpec question, List<String> names, List<TypedSpec> reads, Set<String> around) {
            variables(question, used);
            used.addAll(around);
            this.names = new ArrayList<>(names);
            this.reads = new ArrayList<>(reads);
        }

        static Places in(TypedSpec question, Set<String> around) {
            return new Places(question, List.of(), List.of(), around);
        }

        static Places of(TypedSubQuery q, Set<String> around) {
            return new Places(q.query(), q.holes(), q.reads(), around);
        }

        List<String> names() {
            return names;
        }

        /** The place of {@code read}. */
        TypedSpec of(TypedSpec read) {
            int same = reads.indexOf(read);
            if (same < 0) {
                same = reads.size();
                int n = 0;
                while (!used.add("_q" + n)) {
                    n++;
                }
                names.add("_q" + n);
                reads.add(read);
            }
            return new TypedVariable(names.get(same), read.info());
        }

        /** The question {@code planned} is, asked of {@code row}. */
        TypedSubQuery question(String row, TypedSpec planned, ExprType info) {
            return new TypedSubQuery(row, planned, names, reads, info);
        }

        /** The variables {@code n} reads or gives a name, into {@code out}. */
        static void variables(TypedSpec n, Set<String> out) {
            if (n instanceof TypedVariable v) {
                out.add(v.name());
            }
            if (n instanceof TypedLambda l) {
                out.addAll(l.parameters());
            }
            n.children().forEach(c -> variables(c, out));
        }
    }

    /**
     * {@code chain} with each question its lambdas ask taken out. {@code enclosing}: the variables the enclosing
     * queries' rows are read through; {@code inTheRow}: whether the object a read leads to is held in its owner's row,
     * which is then no row of its own to filter; {@code ofTables}: whether the rows a list is read off are a table's.
     */
    TypedSpec taken(TypedSpec chain, Set<String> enclosing, Predicate<TypedSpec> inTheRow,
            Predicate<TypedSpec> ofTables) {
        if (chain instanceof TypedLambda || chain.children().isEmpty()) {
            // a function a program holds as data
            return chain;
        }
        TypedSpec source = chain.children().get(0);
        Lists lists = Lists.shown(inTheRow, ofTables, chain.children().stream().filter(c -> c != source && c instanceof TypedLambda f
                && f.parameters().size() == 1 && ofOneObject(f)).map(c -> apart((TypedLambda) c, enclosing)).toList());
        return chain.mapChildren(c -> {
            if (c == source) {
                return taken(c, enclosing, inTheRow, ofTables);
            }
            return c instanceof TypedLambda f && f.parameters().size() == 1 && ofOneObject(f)
                    ? ofEach(f, enclosing, lists) : c;
        });
    }

    /** {@code written}, a function of one object, with each question it asks taken out. */
    TypedLambda ofEach(TypedLambda written, Set<String> enclosing, Predicate<TypedSpec> inTheRow,
            Predicate<TypedSpec> ofTables) {
        return ofEach(written, enclosing, Lists.shown(inTheRow, ofTables, List.of()));
    }

    private TypedLambda ofEach(TypedLambda written, Set<String> enclosing, Lists lists) {
        TypedLambda l = apart(written, enclosing);
        return (TypedLambda) l.mapChildren(b -> of(ofTheOne(b, lists), Set.of(l.parameters().get(0)), enclosing, lists));
    }

    /** Which lists a condition of the row may keep: those of rows of their own, not held in their owner's row
     *  ({@code inTheRow}); nor, of the lists shown a row each, one that is joined whole for what else is shown
     *  ({@code joined}), whose rows the two share. */
    record Lists(Predicate<TypedSpec> inTheRow, Predicate<TypedSpec> ofTables,
            Predicate<TypedSpec> joined) {
        private static final Predicate<TypedSpec> NONE = list -> false;

        /** Of lists shown a row each beside the others {@code shown} shows. A list of values that a line reads through a
         *  join is joined whole always. */
        static Lists shown(Predicate<TypedSpec> inTheRow, Predicate<TypedSpec> ofTables, List<TypedLambda> shown) {
            Lists asked = new Lists(inTheRow, ofTables, NONE);
            return new Lists(inTheRow, ofTables, list -> !(Type.asClassType(list.info().type()) instanceof Type.ClassType)
                    || shown.size() > 1 && shown.stream().filter(l -> asked.shows(l.body(), pathOf(list, inTheRow)))
                            .limit(2).count() > 1);
        }

        /** Of a list something is asked of, which is no row of what is shown. */
        Lists asked() {
            return new Lists(inTheRow, ofTables, NONE);
        }

        boolean areAsked() {
            return joined == NONE;
        }

        boolean mayKeep(TypedSpec list) {
            return isRead(list) && (Type.asClassType(list.info().type()) instanceof Type.ClassType
                    || list.info().multiplicity().isMany()) && !inTheRow.test(list) && !joined.test(list);
        }

        /** Whether some of the objects {@code list} leads to may be kept from it, and not of what else is shown. */
        boolean mayKeepSome(TypedSpec list) {
            TypedSpec read = list;
            while (read instanceof TypedFilter f) {
                read = f.source();
            }
            return !joined.test(list) && !(isRead(read) && inTheRow.test(read));
        }

        /** Whether one of {@code of} shows, a row each, what the steps {@code path} lead to from the row. */
        private boolean shows(List<TypedSpec> of, List<String> path) {
            return of.stream().anyMatch(n -> isRead(n) && path.equals(pathOf(n, inTheRow))
                    || !asks(n) && !(n instanceof TypedFilter) && shows(n.children(), path));
        }

        /** The properties {@code list} is read by, from the row's object on. */
        private static List<String> pathOf(TypedSpec list, Predicate<TypedSpec> inTheRow) {
            List<String> path = new ArrayList<>();
            for (TypedSpec cur = list; cur != null && !isThere(cur); cur = stepFrom(cur)) {
                if (!(cur instanceof TypedFilter f && (isThere(f.source())
                        || isRead(f.source()) && inTheRow.test(f.source())))) {
                    path.add(0, isRead(cur) ? propertyOf(cur) : "");
                }
            }
            return path;
        }
    }

    /** {@code n}, each function it maps over one object that is there applied to it: a list it leads to is then read as
     *  any other of that object's. One value of such an object, where filters keep it, is its value where they do. */
    private TypedSpec ofTheOne(TypedSpec n, Lists lists) {
        return n.rewriteNodes(c -> (lists.areAsked() || !asks(c)) && ofThoseWhere(c, lists) == null, c -> {
            if (!lists.areAsked() && asks(c)) {
                return ofTheOne(c, lists.asked());
            }
            if (ofThoseWhere(c, lists) instanceof TypedSpec where) {
                return ofTheOne(where, lists);
            }
            TypedSpec one = c instanceof TypedMap m && isThere(m.source()) && ofEachObject(m)
                    ? applied(m.mapper(), m.source()) : whereKept(c, lists);
            return one == c ? listWhere(c, lists) : one;
        });
    }

    /** {@code n}, the lists an {@code if} gives for each of several objects, without the {@code if} in it: those of the
     *  objects it holds for, where it gives no other list; or an {@code if} of all of them, where the row alone tells
     *  which it gives. Null for any other. */
    private @Nullable TypedSpec ofThoseWhere(TypedSpec n, Lists lists) {
        if (lists.areAsked() && n instanceof TypedMap around && ofOneMap(around) instanceof TypedSpec one) {
            return one;
        }
        if (!(n instanceof TypedMap m) || !ofEachObject(m) || isThere(m.source())
                || !(m.mapper().body().get(0) instanceof TypedIf either) || !either.info().multiplicity().isMany()
                || !lists.mayKeepSome(m.source())) {
            return null;
        }
        TypedSpec then = either.thenBranch();
        TypedSpec other = either.elseBranch().orElse(null);
        if (other == null || isNone(other)) {
            return ofThose(m, then, either.condition(), true);
        }
        if (isNone(then)) {
            return ofThose(m, other, either.condition(), false);
        }
        return !m.source().info().multiplicity().isMany()
                || com.legend.compiler.spec.typed.VarUse.reads(either.condition(), m.mapper().parameters().get(0)) ? null
                : new TypedIf(either.condition(), of(m.source(), then, m), Optional.of(of(m.source(), other, m)), m.info());
    }

    /** {@code m}, where a map within it gives the list an {@code if} chooses for each of the objects that steps lead to
     *  from each of its own, as the one map of all of those; null where that one reads the object the steps are from. */
    private static @Nullable TypedMap ofOneMap(TypedMap m) {
        if (!ofEachObject(m) || isThere(m.source()) || !(m.mapper().body().get(0) instanceof TypedMap inner)
                || !givesEither(inner)) {
            return null;
        }
        String own = m.mapper().parameters().get(0);
        TypedSpec cur = inner.source();
        while (isRead(cur) || cur instanceof TypedFilter) {
            cur = Objects.requireNonNull(stepFrom(cur));
        }
        return cur instanceof TypedVariable each && each.name().equals(own)
                && !com.legend.compiler.spec.typed.VarUse.reads(inner.mapper(), own)
                && ofAll(inner.source(), each, m.source()) instanceof TypedSpec all
                && !com.legend.compiler.spec.typed.VarUse.reads(all, own)
                ? new TypedMap(all, inner.mapper(), m.info()) : null;
    }

    private static boolean givesEither(TypedMap m) {
        return ofEachObject(m) && (m.mapper().body().get(0) instanceof TypedMap inner ? givesEither(inner)
                : m.mapper().body().get(0) instanceof TypedIf either && either.info().multiplicity().isMany());
    }

    /** {@code list} of each of the objects {@code m} is of that {@code condition} holds for, or, for false, does not. */
    private TypedMap ofThose(TypedMap m, TypedSpec list, TypedSpec condition, boolean holds) {
        ExprType objects = m.source().info();
        return of(isNoneUnless(list, condition, holds) ? m.source() : new TypedFilter(m.source(),
                new TypedLambda(m.mapper().parameters(), List.of(holds ? condition : otherwise(condition)),
                        ofACondition(objects.type())), objects, TypedFilter.Stamp.NONE), list, m);
    }

    /** {@code value} of each of {@code objects}, by the parameter of {@code m}. */
    private static TypedMap of(TypedSpec objects, TypedSpec value, TypedMap m) {
        return new TypedMap(objects, new TypedLambda(m.mapper().parameters(), List.of(value), m.mapper().info()), m.info());
    }

    /** {@code m}, what steps and filters lead to from each of several objects, as those steps from all of them; null
     *  where it is more than that. */
    private static @Nullable TypedSpec ofAll(TypedMap m) {
        if (!ofEachObject(m) || !m.source().info().multiplicity().isMany()) {
            return null;
        }
        String each = m.mapper().parameters().get(0);
        boolean filters = false;
        TypedSpec cur = m.mapper().body().get(0);
        while (isRead(cur) || cur instanceof TypedFilter f
                && !com.legend.compiler.spec.typed.VarUse.reads(f.predicate(), each)) {
            filters |= cur instanceof TypedFilter;
            cur = Objects.requireNonNull(stepFrom(cur));
        }
        return filters && cur instanceof TypedVariable v && v.name().equals(each)
                ? ofAll(m.mapper().body().get(0), v, m.source()) : null;
    }

    private static TypedSpec ofAll(TypedSpec steps, TypedVariable each, TypedSpec all) {
        if (steps == each) {
            return all;
        }
        TypedSpec from = Objects.requireNonNull(stepFrom(steps));
        return replaced(steps, from, ofAll(from, each, all)).withInfo(
                new ExprType(steps.info().type(), Multiplicity.Bounded.ZERO_MANY));
    }

    private TypedSpec whereKept(TypedSpec value, Lists lists) {
        if (Type.asClassType(value.info().type()) instanceof Type.ClassType || !isOne(value)) {
            return value;
        }
        TypedSpec cur = value;
        while (!isThere(cur)) {
            TypedSpec from = cur.children().get(0);
            if (cur instanceof TypedFilter kept && isThere(from)) {
                return new TypedIf(applied(kept.predicate(), from), ofTheOne(unfiltered(value, kept), lists), Optional.empty(),
                        new ExprType(value.info().type(), Multiplicity.Bounded.ZERO_ONE));
            }
            cur = from;
        }
        return value;
    }

    /** {@code n}, a list there is only where something of the row holds, as the list that a filter keeps there: a branch
     *  of an {@code if}, the list for a value there may be, one of an object that a filter keeps. The row is then as many
     *  as what is kept, and not as the list. */
    private TypedSpec listWhere(TypedSpec n, Lists lists) {
        TypedSpec kept = null;
        TypedSpec cut = cutToTheFirst(n);
        TypedSpec all = cut == null ? null : withRepeats(cut);
        if (cut != null && all != null && all != cut) {
            return listWhere(replaced(n, cut, all), lists);
        } else if (n instanceof TypedIf either && n.info().multiplicity().isMany()) {
            TypedSpec other = either.elseBranch().orElse(null);
            boolean first = other == null || isNone(other);
            TypedSpec only = first ? either.thenBranch() : isNone(either.thenBranch()) ? other : null;
            kept = only == null || isNoneUnless(only, either.condition(), first) ? only
                    : keptWhere(only, first ? either.condition() : otherwise(either.condition()), lists);
        } else if (n instanceof TypedFilter f && f.predicate().body().size() == 1
                && f.source() instanceof TypedCollection c && c.elements().size() == 1
                && isAWrittenValue(c.elements().get(0))) {
            kept = new TypedIf(applied(f.predicate(), c.elements().get(0)), c.elements().get(0), Optional.empty(),
                    new ExprType(n.info().type(), Multiplicity.Bounded.ZERO_ONE));
        } else if (n instanceof TypedFilter f) {
            kept = ofAnotherAlone(f) ? keptWhere(f.source(), f.predicate().body().get(0), lists) : asOne(f);
        } else if (n instanceof TypedMap m && m.info().multiplicity().isMany() && ofEachObject(m)
                && ofAKeptOne(m.source(), lists) instanceof TypedSpec one) {
            return listWhere(new TypedMap(one, m.mapper(), m.info()), lists);
        } else if (n instanceof TypedMap m && m.source() instanceof TypedFilter f && isOne(f) && ofEachObject(m)
                && m.mapper().body().get(0).info().multiplicity().isMany() && !leadsFrom(m)
                && (lists.areAsked() || !eitherLeadsFrom(m))) {
            // of the object itself, where the filter keeps it
            TypedSpec body = m.mapper().body().get(0);
            TypedVariable each = new TypedVariable(m.mapper().parameters().get(0), ExprType.one(f.source().info().type()));
            TypedSpec where = listWhere(new TypedIf(applied(f.predicate(), each), body,
                    Optional.of(new TypedCollection(List.of(), body.info())), body.info()), lists);
            return listWhere(new TypedMap(f.source(), new TypedLambda(m.mapper().parameters(), List.of(where),
                    m.mapper().info()), m.info()), lists);
        } else if (n instanceof TypedMap m && !m.source().info().multiplicity().isMany()
                && m.mapper().body().size() == 1 && m.mapper().parameters().size() == 1
                && m.mapper().body().get(0).info().multiplicity().isMany() && !leadsFrom(m)
                && (lists.areAsked() || !eitherLeadsFrom(m))) {
            TypedSpec list = applied(m.mapper(), m.source());
            kept = keptWhere(list, held(m.source()), lists);
            if (kept == null && (eitherOf(list) != null || stepsToMany(list) == 0)) {
                kept = new TypedIf(held(m.source()), list, Optional.of(new TypedCollection(List.of(), m.info())), m.info());
            }
        } else if (n instanceof TypedMap m && Multiplicity.Bounded.ZERO_ONE.equals(m.source().info().multiplicity())
                && m.mapper().body().size() == 1 && m.mapper().parameters().size() == 1
                && !m.mapper().body().get(0).info().multiplicity().isMany() && readsAnObject(m.mapper().body().get(0))
                && !(Type.asClassType(m.info().type()) instanceof Type.ClassType)
                && !com.legend.compiler.spec.typed.VarUse.reads(m.mapper().body().get(0), m.mapper().parameters().get(0))) {
            // what is read of another object stands only where the value does
            kept = whereThere(held(m.source()), m.mapper().body().get(0));
        } else if (n instanceof TypedMap m && lists.areAsked() && ofAll(m) instanceof TypedSpec steps) {
            kept = steps;
        } else if (n instanceof TypedNativeCall c && Comparisons.EQUAL.contains(c.callee().id())
                && c.args().stream().anyMatch(Questions::isFalse)) {
            TypedSpec asked = c.args().get(isFalse(c.args().get(0)) ? 1 : 0);
            kept = !Substitution.keepsNothing(asked) ? null
                    : new TypedNativeCall(callees.of(Pure.NOT__BOOLEAN_1), List.of(asked), c.info());
        } else if (isRead(n) && declared(n).isMany()) {
            kept = ofTheOwner(n, lists);
        } else if (n instanceof TypedNativeCall c && asks(c) && eitherLists(listOf(c), lists) instanceof TypedSpec both
                && both != listOf(c)) {
            kept = replaced(c, listOf(c), both);
        } else if (n instanceof TypedNativeCall c && Pure.AT_COLLECTION_TAIL.contains(c.callee().id())
                && c.args().get(0).info().multiplicity().isMany()) {
            kept = withoutFirst(c.args().get(0), c.info());
        } else if (n instanceof TypedNativeCall c && isOfOneItself(c.callee().id())
                && !c.args().get(0).info().multiplicity().isMany()
                && !(Type.asClassType(n.info().type()) instanceof Type.ClassType)) {
            kept = c.args().get(0);
        } else if (cutOfOne(n) instanceof TypedSpec left) {
            kept = left;
        } else if (n instanceof TypedNativeCall c && Pure.AT_COLLECTION_REVERSE.contains(c.callee().id())
                && c.args().get(0).info().multiplicity().isMany()) {
            kept = otherWayRound(c.args().get(0));
        }
        return kept == null ? n : kept;
    }

    /** The one object that steps lead to from one a filter keeps, as the object they lead to, kept where that one is;
     *  null for any other. */
    private @Nullable TypedSpec ofAKeptOne(TypedSpec n, Lists lists) {
        if (n instanceof TypedFilter f && !isThere(f.source())) {
            TypedSpec kept = ofAKeptOne(f.source(), lists);
            return kept == null ? null : listWhere(replaced(n, f.source(), kept), lists);
        }
        if (!isRead(n) || !(Type.asClassType(n.info().type()) instanceof Type.ClassType) || declared(n).isMany()) {
            return null;
        }
        TypedSpec from = Objects.requireNonNull(stepFrom(n));
        if (!(from instanceof TypedFilter f)) {
            TypedSpec kept = ofAKeptOne(from, lists);
            return kept == null ? null : replaced(n, from, kept);
        }
        TypedSpec step = replaced(n, f, f.source());
        return !isThere(f.source()) || !ofOneObject(f.predicate()) || !lists.mayKeepSome(step) ? null
                : new TypedFilter(step, new TypedLambda(List.of("_k"), List.of(applied(f.predicate(), f.source())),
                        ofACondition(step.info().type())), n.info(), TypedFilter.Stamp.NONE);
    }

    /** The list {@code n} is the first of; null where it is no such cut. */
    private static @Nullable TypedSpec cutToTheFirst(TypedSpec n) {
        return n instanceof TypedNativeCall c && ClassSorts.isFirstLike(c) ? c.args().get(0)
                : n instanceof TypedLimit l && isNumber(l.count(), 1) ? l.source()
                : n instanceof TypedSlice s && isNumber(s.start(), 0) && isNumber(s.stop(), 1) ? s.source() : null;
    }

    /** {@code list}, with the repeats a {@code distinct()} leaves out of it: its first is the same with them and
     *  without. */
    private static TypedSpec withRepeats(TypedSpec list) {
        if (list instanceof TypedNativeCall c && Pipelines.isClassDistinct(c)) {
            return withRepeats(c.args().get(0));
        }
        boolean ofEachInTurn = isRead(list) || list instanceof TypedFilter || list instanceof TypedSortBy
                || list instanceof TypedMap || list instanceof TypedNativeCall c && c.args().size() == 1
                        && Pure.AT_COLLECTION_SORT.contains(c.callee().id());
        TypedSpec from = ofEachInTurn ? stepFrom(list) : null;
        return from == null ? list : replaced(list, from, withRepeats(from));
    }

    /** The {@code if} with a list on both sides that {@code list} is made from; null where it is from none. */
    private static @Nullable TypedIf eitherOf(TypedSpec list) {
        TypedSpec cur = list;
        while (stepFrom(cur) instanceof TypedSpec from) {
            cur = from;
        }
        return cur instanceof TypedIf either && either.info().multiplicity().isMany()
                && either.elseBranch().isPresent() ? either : null;
    }

    /** {@code list}, each {@code if} it is made from, or a list joined in it is, as {@link #eitherList} has it. */
    private TypedSpec eitherLists(TypedSpec list, Lists lists) {
        if (joinsLists(list) != null) {
            return list.mapChildren(l -> eitherLists(l, lists));
        }
        TypedSpec from = stepFrom(list);
        TypedSpec made = from != null ? eitherLists(from, lists) : list instanceof TypedIf either && eitherOf(list) != null
                && eitherList(either, lists) instanceof TypedSpec both ? both : list;
        return from == null ? made : made == from ? list : replaced(list, from, made);
    }

    /** The list {@code either} is, as the two joined, each kept where it is the one; null where neither is a list a row
     *  leads to. */
    private @Nullable TypedSpec eitherList(TypedIf either, Lists lists) {
        TypedSpec then = either.thenBranch();
        TypedSpec other = either.elseBranch().orElseThrow();
        then = eitherLists(then, lists);
        other = eitherLists(other, lists);
        TypedSpec keptThen = keptWhere(then, either.condition(), lists);
        TypedSpec keptOther = keptWhere(other, otherwise(either.condition()), lists);
        if (isNone(then) || isNone(other)) {
            return isNone(then) ? keptOther : keptThen;
        }
        return keptThen == null && keptOther == null ? null : new TypedNativeCall(
                callees.of(Pure.CONCATENATE__T_MANY__T_MANY), List.of(
                        keptThen != null ? keptThen : onlyWhere(then, either.condition()),
                        keptOther != null ? keptOther : onlyWhere(other, otherwise(either.condition()))), either.info());
    }

    /** {@code n}, read a row a value of an {@code if} with a list on both sides, as the {@code if} of the two lists, each
     *  kept where it is the one: the row is as many as that one, and not as both. */
    private TypedSpec eitherRows(TypedSpec n, Lists lists) {
        TypedIf either = n.info().multiplicity().isMany() ? eitherOf(n) : null;
        if (either == null) {
            return n;
        }
        TypedSpec then = either.thenBranch();
        TypedSpec other = either.elseBranch().orElseThrow();
        if (either.condition() instanceof com.legend.compiler.spec.typed.TypedCBoolean known) {
            return eitherRows(replaced(n, either, known.value() ? then : other), lists);
        }
        if (rowsShown(then, Multiplicity.Bounded.ZERO_ONE).equals(rowsShown(other, Multiplicity.Bounded.ZERO_ONE))) {
            return n;   // as many either way
        }
        return new TypedIf(either.condition(), replaced(n, either, isNoneUnless(then, either.condition(), true)
                ? then : armWhere(then, either.condition(), lists)),
                Optional.of(replaced(n, either, isNoneUnless(other, either.condition(), false) ? other
                        : armWhere(other, otherwise(either.condition()), lists))), n.info());
    }

    /** {@code list}, without the reads at its end of a value or object that each has one of, or, for {@code ZERO_ONE},
     *  may have one of: it is shown in as many rows. */
    private TypedSpec rowsShown(TypedSpec list, Multiplicity.Bounded each) {
        TypedSpec cur = list;
        while (isRead(cur) && (Multiplicity.Bounded.ONE.equals(declared(cur)) || each.equals(declared(cur)))) {
            cur = readOf(cur);
        }
        return cur;
    }

    /** Whether {@code condition} is that a list {@code arm} leads through has any, or has none where it is not to hold
     *  ({@code holds}): the row leads to nothing there without it. */
    private boolean isNoneUnless(TypedSpec arm, TypedSpec condition, boolean holds) {
        if (!(condition instanceof TypedNativeCall c) || !(holds ? Pure.AT_COLLECTION_IS_NOT_EMPTY
                : Pure.AT_COLLECTION_IS_EMPTY).contains(c.callee().id())) {
            return false;
        }
        TypedSpec asked = rowsShown(c.args().get(0), Multiplicity.Bounded.ONE);
        for (TypedSpec cur = arm; cur != null; cur = stepFrom(cur)) {
            // what a function is applied to is typed as there
            if (cur.equals(asked) || isRead(cur) && isRead(asked) && cur.withInfo(asked.info()).equals(asked)) {
                return true;
            }
        }
        return false;
    }

    /** {@code arm} of an {@code if}, each list it leads to kept where {@code condition} says. */
    private TypedSpec armWhere(TypedSpec arm, TypedSpec condition, Lists lists) {
        if (eitherOf(arm) == null && stepsToMany(arm) == 0) {
            return arm;   // no more rows than there are without it
        }
        if (eitherOf(arm) instanceof TypedIf inner) {
            return replaced(arm, inner, new TypedIf(inner.condition(), armWhere(inner.thenBranch(), condition, lists),
                    Optional.of(armWhere(inner.elseBranch().orElseThrow(), condition, lists)), inner.info()));
        }
        TypedSpec kept = keptWhere(arm, condition, lists);
        return kept == null ? arm : kept;
    }

    /** {@code values}, of the row itself or written, where {@code condition} holds, and none where it does not. */
    private TypedSpec onlyWhere(TypedSpec values, TypedSpec condition) {
        if (values.info().multiplicity().isMany() && stepsToMany(values) == 0) {
            // no rows of a table to keep: the list, or none
            return new TypedIf(condition, values, Optional.of(none(values)), values.info());
        }
        return values.info().multiplicity().isMany() ? new TypedFilter(values, new TypedLambda(List.of("_k"),
                List.of(condition), ofACondition(values.info().type())), values.info(), TypedFilter.Stamp.NONE)
                : whereThere(condition, values);
    }

    /** {@code list}, a filter of an object that its owner's row holds, on the way to it, made one of the owner, whose
     *  row it is; null where there is none. */
    private @Nullable TypedSpec ofTheOwner(TypedSpec list, Lists lists) {
        for (TypedSpec cur = readOf(list); isRead(cur) || cur instanceof TypedFilter;
                cur = Objects.requireNonNull(stepFrom(cur))) {
            if (!(cur instanceof TypedFilter f) || f.predicate().body().size() != 1) {
                continue;
            }
            TypedSpec object = f.source();
            if (isThere(object)) {
                return keptWhere(replaced(list, f, object), applied(f.predicate(), object), lists);
            }
            if (isRead(object) && lists.inTheRow().test(object)) {
                TypedSpec owner = readOf(object);
                TypedVariable each = new TypedVariable(f.predicate().parameters().get(0),
                        ExprType.one(owner.info().type()));
                TypedSpec kept = new TypedFilter(owner, new TypedLambda(List.of(each.name()), List.of(applied(f.predicate(),
                        replaced(object, owner, each))), ofACondition(each.info().type())), owner.info(), f.stamp());
                TypedSpec read = replaced(list, f, replaced(object, owner, kept));
                TypedSpec ofIt = ofTheOwner(read, lists);
                return ofIt == null ? read : ofIt;
            }
        }
        return null;
    }

    /** How many of the steps {@code list} takes lead from one object to several. */
    private long stepsToMany(TypedSpec list) {
        return java.util.stream.Stream.iterate(list, Objects::nonNull, Questions::stepFrom)
                .filter(s -> isRead(s) && declared(s).isMany() || s instanceof TypedMap m && stepped(m).isMany()).count();
    }

    private static TypedSpec withoutFirst(TypedSpec list, ExprType info) {
        return new TypedDrop(list, new com.legend.compiler.spec.typed.TypedCInteger(1L, ExprType.one(Type.Primitive.INTEGER)),
                info);
    }

    /** The sorted list {@code list} the other way round; null where it is in no order that says so. */
    private @Nullable TypedSpec otherWayRound(TypedSpec list) {
        if (Type.asClassType(list.info().type()) instanceof Type.ClassType) {
            return ChainNormalizer.reversed(list);
        }
        if (list instanceof TypedFilter f) {
            return otherWayRound(f.source()) instanceof TypedSpec from ? f.rebuilt(from, f.predicate(), f.info()) : null;
        }
        Boolean ascending = ClassSorts.valuesAscend(list);
        return ascending == null ? null : ClassSorts.valuesSorted(list.children().get(0), !ascending, callees);
    }

    /** The sorted list {@code list} without its last; null where it is in no order that says which that is. */
    private @Nullable TypedSpec withoutLast(TypedSpec list, ExprType info) {
        if (Type.asClassType(list.info().type()) instanceof Type.ClassType) {
            return ChainNormalizer.withoutLast(list, info);
        }
        Boolean ascending = ClassSorts.valuesAscend(list);
        return ascending == null ? null : ClassSorts.valuesSorted(withoutFirst(ClassSorts.valuesSorted(
                list.children().get(0), !ascending, callees), info), ascending, callees);
    }

    /** {@code list}, each of its cuts that leaves the last out made one that leaves the first out: of the list the other
     *  way round, and of the list as it is where only how many are left is asked ({@code number}). */
    private TypedSpec withoutInit(TypedSpec list, boolean number) {
        if (!(stepFrom(list) instanceof TypedSpec from)) {
            return list;
        }
        boolean init = list instanceof TypedNativeCall c && Pure.AT_COLLECTION_INIT.contains(c.callee().id())
                && from.info().multiplicity().isMany();
        if (init && number) {
            return withoutFirst(withoutInit(from, false), list.info());
        }
        TypedSpec of = withoutInit(from, number && list instanceof TypedMap);
        if (!init) {
            return of == from ? list : replaced(list, from, of);
        }
        TypedSpec left = withoutLast(of, list.info());
        if (left == null) {
            throw new NotImplementedException(CatalogFeature.FUNCTION_OVER_A_LIST, "init() of a list is supported where it"
                    + " is sorted: in no order none of it is the last");
        }
        return left;
    }

    private static boolean isFalse(TypedSpec n) {
        return n instanceof com.legend.compiler.spec.typed.TypedCBoolean b && !b.value();
    }

    private static boolean isNone(TypedSpec n) {
        return n instanceof TypedCollection c && c.elements().isEmpty()
                || n.info().multiplicity().isMany() && stepFrom(n) instanceof TypedSpec from && isNone(from);
    }

    /** Whether {@code condition}, of which nothing is as good as false, does not hold. */
    private static TypedSpec otherwise(TypedSpec condition) {
        return new TypedIf(condition, bool(false), Optional.of(bool(true)), ExprType.one(Type.Primitive.BOOLEAN));
    }

    private static ExprType ofACondition(Type each) {
        return ExprType.one(new Type.FunctionType(List.of(new Type.Param(each, Multiplicity.Bounded.ONE)),
                new Type.Param(Type.Primitive.BOOLEAN, Multiplicity.Bounded.ONE)));
    }

    /** Whether {@code n} is one value a program writes. */
    private static boolean isAWrittenValue(TypedSpec n) {
        return n.children().isEmpty() && !(n instanceof TypedVariable)
                && Multiplicity.Bounded.ONE.equals(n.info().multiplicity());
    }

    /** Whether {@code f} asks nothing of the objects it is of. */
    private static boolean ofAnotherAlone(TypedFilter f) {
        return Type.asClassType(f.info().type()) instanceof Type.ClassType && f.predicate().body().size() == 1
                && !com.legend.compiler.spec.typed.VarUse.reads(f.predicate().body().get(0), f.predicate().parameters().get(0));
    }

    /** {@code f}, and the filter of the same objects it is of, as one filter by both. */
    private TypedFilter asOne(TypedFilter f) {
        if (!(f.source() instanceof TypedFilter first) || f.stamp() != first.stamp() || f.predicate().body().size() != 1
                || first.predicate().body().size() != 1 || !(Type.asClassType(f.info().type()) instanceof Type.ClassType)) {
            return f;
        }
        TypedVariable each = new TypedVariable(f.predicate().parameters().get(0),
                ExprType.one(first.source().info().type()));
        return new TypedFilter(first.source(), new TypedLambda(f.predicate().parameters(), List.of(new TypedNativeCall(
                callees.of(Pure.AND__BOOLEAN_1__BOOLEAN_1), List.of(applied(first.predicate(), each),
                        f.predicate().body().get(0)), ExprType.one(Type.Primitive.BOOLEAN))), f.predicate().info()),
                f.info(), f.stamp());
    }

    /** {@code list}, the first of its steps to rows of their own filtered by {@code condition}, which is of the row and
     *  not of them; null where it is no list a row leads to. */
    private @Nullable TypedSpec keptWhere(TypedSpec list, TypedSpec condition, Lists lists) {
        if (joinsLists(list) instanceof TypedNativeCall c) {
            List<TypedSpec> each = c.args().stream().map(a -> keptWhere(a, condition, lists)).toList();
            return each.stream().allMatch(Objects::isNull) ? null : c.withChildren(java.util.stream.IntStream.range(0,
                    each.size()).mapToObj(i -> each.get(i) != null ? each.get(i) : onlyWhere(c.args().get(i), condition)).toList());
        }
        TypedSpec from = stepFrom(list);
        if (from == null || isNoneUnless(list, condition, true)) {
            return from == null ? null : list;
        }
        TypedSpec kept = keptWhere(from, condition, lists);
        if (kept != null) {
            TypedSpec by = replaced(list, from, kept);
            return by instanceof TypedFilter f ? asOne(f) : by;
        }
        return !lists.mayKeep(list) ? null : new TypedFilter(list, new TypedLambda(List.of("_k"), List.of(condition),
                ofACondition(list.info().type())), list.info(), TypedFilter.Stamp.NONE);
    }

    /** Whether {@code n} is read of an object there by steps to one value or object each, whatever its type says of what
     *  a filter on the way leaves out. */
    private boolean isOne(TypedSpec n) {
        return switch (n) {
            case TypedFilter f -> f.predicate().body().size() == 1 && isOne(f.source());
            case TypedMap m -> isOne(m.source()) && ofEachObject(m) && !stepped(m).isMany();
            default -> isThere(n) || isRead(n) && isOne(readOf(n)) && !stepped(n).isMany();
        };
    }

    /** Whether the list {@code m} gives for each object is read of that object, step by step. */
    private static boolean leadsFrom(TypedMap m) {
        return ofEachObject(m) && leadsFrom(m.mapper().body().get(0), m.mapper().parameters().get(0));
    }

    /** Whether {@code m} gives, for each object, one of two lists that both are read of that object, which tells
     *  which. */
    private static boolean eitherLeadsFrom(TypedMap m) {
        if (!ofEachObject(m) || !(m.mapper().body().get(0) instanceof TypedIf either) || either.elseBranch().isEmpty()) {
            return false;
        }
        String each = m.mapper().parameters().get(0);
        List<TypedVariable> others = new ArrayList<>();
        objectsRead(either.condition(), Set.of(each), others);
        return others.isEmpty() && either(either).allMatch(b -> leadsFrom(b, each));
    }

    private static boolean leadsFrom(TypedSpec list, String each) {
        TypedSpec cur = list;
        while (stepFrom(cur) instanceof TypedSpec from) {
            cur = from;
        }
        return cur instanceof TypedVariable v && v.name().equals(each);
    }

    /** How many values or objects the step {@code n} leads to from one. */
    private Multiplicity stepped(TypedSpec n) {
        return n instanceof TypedMap m ? m.mapper().body().get(0).info().multiplicity()
                : n instanceof TypedMilestonedAccess versions && versions.sweep() ? Multiplicity.Bounded.ZERO_MANY
                : isRead(n) ? declared(n) : Multiplicity.Bounded.ZERO_ONE;
    }

    /** {@code n}, read of what {@code kept} keeps, read of the object itself, and typed as it then is. */
    private TypedSpec unfiltered(TypedSpec n, TypedFilter kept) {
        if (n == kept) {
            return kept.source();
        }
        TypedSpec from = n.children().get(0);
        TypedSpec of = unfiltered(from, kept);
        TypedSpec read = replaced(n, from, of);
        return n instanceof TypedFilter || of.info().multiplicity().isMany() ? read
                : read.withInfo(new ExprType(n.info().type(), Multiplicity.Bounded.ONE.equals(of.info().multiplicity())
                        ? stepped(n) : Multiplicity.Bounded.ZERO_ONE));
    }

    /** Whether {@code n} is an object a row is, or is made of. */
    private static boolean isThere(TypedSpec n) {
        return n instanceof TypedVariable v && Multiplicity.Bounded.ONE.equals(v.info().multiplicity())
                && Type.asClassType(v.info().type()) instanceof Type.ClassType;
    }

    /** {@code l}, its parameter under a name no row of {@code enclosing} is read by. */
    private static TypedLambda apart(TypedLambda l, Set<String> enclosing) {
        String own = l.parameters().get(0);
        if (!enclosing.contains(own)) {
            return l;
        }
        Set<String> used = new LinkedHashSet<>(enclosing);
        Places.variables(l, used);
        int n = 1;
        while (used.contains(own + n)) {
            n++;
        }
        TypedVariable each = new TypedVariable(own + n, ExprType.one(l.functionType().params().get(0).type()));
        return new TypedLambda(List.of(each.name()), l.body().stream().map(b -> TypedSubst.apply(b, Map.of(own, each)))
                .toList(), l.info());
    }

    private static boolean ofOneObject(TypedLambda l) {
        Type.Param p = l.functionType().params().get(0);
        return Type.asClassType(p.type()) instanceof Type.ClassType && Multiplicity.Bounded.ONE.equals(p.multiplicity());
    }

    /** {@code row}: the variables of this query's own row, its parameter's and those of the objects joined to it. */
    private TypedSpec of(TypedSpec n, Set<String> row, Set<String> enclosing, Lists lists) {
        TypedSpec shown = shown(n, row, enclosing, lists);
        requireWhole(shown, lists);
        return shown;
    }

    private TypedSpec shown(TypedSpec written, Set<String> row, Set<String> enclosing, Lists lists) {
        if (written instanceof TypedSubQuery) {
            return written;
        }
        TypedSpec n = eitherRows(written, lists);
        if (n instanceof TypedLambda l) {
            if (l.parameters().isEmpty()) {
                return l.mapChildren(c -> of(c, row, enclosing, lists));
            }
            l.body().forEach(b -> requireWholeWithin(b, lists));   // none of its questions is planned
            return l;
        }
        if (n instanceof TypedNativeCall c && asks(c)) {
            TypedSpec list = listOf(c);
            TypedSpec cut = withoutInit(list, isHowMany(c));
            if (cut != list) {
                return of(replaced(c, list, cut), row, enclosing, lists);
            }
            if (list instanceof TypedNativeCall itself && isOfOneItself(itself.callee().id())
                    && !(Type.asClassType(list.info().type()) instanceof Type.ClassType)
                    && theOneIn(itself.args().get(0)) instanceof TypedSpec one) {
                return of(replaced(c, list, one), row, enclosing, lists);
            }
            TypedSpec value = theOneOf(list);
            TypedSpec any = value == null && inAnyOrder(c) ? unsorted(list) : list;
            TypedSpec plain = value != null ? askedOf(c, value) : any == list ? c : replaced(c, list, any);
            if (plain != c) {
                return of(plain, row, enclosing, lists);
            }
            TypedSpec ofEach = ofEachList(c, union(row, enclosing));
            if (ofEach != null) {
                return of(ofEach, row, enclosing, lists);
            }
        }
        if (n instanceof TypedMilestonedAccess at) {
            // the join a dated step is reads its date off a row, a first object's too
            return at.mapChildren(c -> c != at.source() && isOfTheFirst(c) ? c : of(c, row, enclosing, lists));
        }
        if (cutOfOne(n) instanceof TypedSpec left) {
            return of(left, row, enclosing, lists);
        }
        if (cutToOne(n) instanceof TypedSpec one) {
            return of(one, row, enclosing, lists);
        }
        if (n instanceof TypedNativeCall c && c.args().size() == 1 && isHowMany(c) && isFirst(c.args().get(0))
                && !CorrelatedSubselects.isCountFamily(c)) {
            // a list has a first where it has any
            return of(c.withChildren(List.of(((TypedNativeCall) c.args().get(0)).args().get(0))), row, enclosing, lists);
        }
        if (asks(n)) {
            Set<String> hops = rowsOf(listOf(n), union(row, enclosing));
            if (hops.size() == 1 && !onTheRow(n, row)) {
                return asked(n, hops.iterator().next(), row, enclosing, lists);
            }
        }
        if (n instanceof TypedMap m && ofEachObject(m) && hopOf(m.source(), row) != null) {
            Set<String> joined = union(row, Set.of(m.mapper().parameters().get(0)));
            TypedLambda each = (TypedLambda) m.mapper().mapChildren(c -> of(c, joined, enclosing, lists));
            return new TypedMap(of(m.source(), row, enclosing, lists), each, isOne(m.source()) && given(m.mapper()).isMany()
                    && !given(each).isMany() ? new ExprType(m.info().type(), Multiplicity.Bounded.ZERO_ONE) : m.info());
        }
        if (n instanceof TypedFilter f && ofOneObject(f.predicate()) && hopOf(f, row) != null) {
            TypedSpec source = of(f.source(), row, enclosing, lists);
            Set<String> each = union(row, new LinkedHashSet<>(f.predicate().parameters()));
            return f.mapChildren(c -> c == f.source() ? source : c.mapChildren(b -> of(b, each, enclosing, lists)));
        }
        boolean compares = comparesValues(n);
        TypedSpec made = n.mapChildren(c -> compares && c instanceof TypedNativeCall of && Pipelines.isClassDistinct(of)
                ? shown(c, row, enclosing, lists) : of(c, row, enclosing, lists));
        if (stepFrom(n) instanceof TypedSpec list && list.info().multiplicity().isMany()
                && stepFrom(made) instanceof TypedSpec one && !one.info().multiplicity().isMany()) {
            // the list turned out to be one value
            TypedSpec left = cutOfOne(made) instanceof TypedSpec cut ? cut : cutToOne(made);
            return left != null ? left : made;
        }
        // a list each way, cut to one value each way, is one value
        return made instanceof TypedIf now && n instanceof TypedIf was && givesAList(was) && !givesAList(now)
                ? either(now).allMatch(Questions::isNone) ? none(n)
                        : now.withInfo(new ExprType(now.info().type(), Multiplicity.Bounded.ZERO_ONE)) : made;
    }

    private static Multiplicity given(TypedLambda by) {
        return by.body().get(by.body().size() - 1).info().multiplicity();
    }

    private static boolean givesAList(TypedIf n) {
        return either(n).anyMatch(b -> b.info().multiplicity().isMany() && !isNone(b));
    }

    /** What {@code n} may give. */
    private static java.util.stream.Stream<TypedSpec> either(TypedIf n) {
        return java.util.stream.Stream.concat(java.util.stream.Stream.of(n.thenBranch()), n.elseBranch().stream())
                .map(b -> b instanceof TypedLambda l ? l.body().get(l.body().size() - 1) : b);
    }

    /** The list {@code n}, shown a row each, is the whole of the table's rows its steps lead to: they are joined to the
     *  row, none counted. */
    private void requireWhole(TypedSpec n, Lists lists) {
        if (!n.info().multiplicity().isMany()) {
            return;
        }
        if (isCut(n) && rowsRead(n, lists) != null) {
            throw new NotImplementedException(CatalogFeature.FUNCTION_OVER_A_LIST, "a list cut short, or without its"
                    + " repeats, is supported where one value is asked of it, as joinStrings(',') does: as a value a row"
                    + " each it is not supported yet");
        }
        if (!(Type.asClassType(n.info().type()) instanceof Type.ClassType) && joinsLists(n) != null
                && sources(n).stream().map(l -> Optional.ofNullable(rowsRead(l, lists))).distinct().count() > 1) {
            throw new NotImplementedException(CatalogFeature.FUNCTION_OVER_A_LIST, "lists joined together are supported"
                    + " where one value is asked of them, as joinStrings(',') does: as a value a row each they are not"
                    + " supported yet");
        }
    }

    /** Each list of {@code n}, what a function that is not planned gives, is whole ({@link #requireWhole}). */
    private void requireWholeWithin(TypedSpec n, Lists lists) {
        if (n instanceof TypedSubQuery || n instanceof TypedLambda l && l.parameters().isEmpty()) {
            return;
        }
        requireWhole(n, lists);
        boolean compares = comparesValues(n);
        n.children().forEach(c -> requireWholeWithin(compares && c instanceof TypedNativeCall of
                && Pipelines.isClassDistinct(of) ? of.args().get(0) : c, lists));
    }

    /** Whether {@code n} compares each value: one that is there twice says no more than one that is there once. */
    private static boolean comparesValues(TypedSpec n) {
        return n instanceof TypedNativeCall c && Comparisons.EQUAL.contains(c.callee().id());
    }

    /** Whether {@code n} leaves out some of a list, told by the others there are. */
    private static boolean isCut(TypedSpec n) {
        return (n instanceof TypedLimit || n instanceof TypedDrop || n instanceof TypedSlice || n instanceof TypedNativeCall c
                && (Pure.AT_COLLECTION_INIT.contains(c.callee().id()) || Pipelines.isClassDistinct(c)))
                && stepFrom(n) instanceof TypedSpec from && from.info().multiplicity().isMany();
    }

    /** What of {@code list} a table's rows are read by, one a value: the last of its steps that leads from one to
     *  several, with the filters that keep some of them, or an {@code if} or a function a list is given by; null where
     *  it is read off none. */
    private @Nullable TypedSpec rowsRead(TypedSpec list, Lists lists) {
        TypedSpec kept = null;
        for (TypedSpec cur = list; cur != null; cur = stepFrom(cur)) {
            kept = kept == null && cur instanceof TypedFilter ? cur : kept;
            if (isRead(cur) && declared(cur).isMany()) {
                return !lists.ofTables().test(cur) ? null : kept != null ? kept : cur;
            }
            if (cur instanceof TypedIf either && java.util.stream.Stream.concat(java.util.stream.Stream.of(either.thenBranch()),
                    either.elseBranch().stream()).anyMatch(l -> rowsRead(l, lists) != null)
                    || cur instanceof TypedMap m
                            && rowsRead(m.mapper().body().get(m.mapper().body().size() - 1), lists) != null) {
                return cur;
            }
        }
        return null;
    }

    static boolean ofEachObject(TypedMap m) {
        return m.mapper().parameters().size() == 1 && m.mapper().body().size() == 1
                && Type.asClassType(m.source().info().type()) instanceof Type.ClassType;
    }

    private static Set<String> union(Set<String> a, Set<String> b) {
        Set<String> both = new LinkedHashSet<>(a);
        both.addAll(b);
        return both;
    }

    /** {@code value}, a function of an object, where {@code there} says it is there; nothing where it is not. */
    TypedSpec whereThere(TypedSpec there, TypedSpec value) {
        Multiplicity held = value.info().multiplicity() instanceof Multiplicity.Bounded b
                ? new Multiplicity.Bounded(0, b.upper()) : value.info().multiplicity();
        return new TypedIf(there, value, Optional.empty(), new ExprType(value.info().type(), held));
    }

    private static boolean isWhereThere(TypedSpec value) {
        return value instanceof TypedIf there && there.elseBranch().isEmpty();
    }

    /** Whether {@code value}, one or none, is one. */
    TypedSpec held(TypedSpec value) {
        return new TypedNativeCall(callees.of(Pure.IS_NOT_EMPTY__ANY_0_1), List.of(value),
                ExprType.one(Type.Primitive.BOOLEAN));
    }

    /** Whether {@code n} answers a question about the whole of a list: a call that takes a list and gives one value, or
     *  the graph of a list's objects. */
    static boolean asks(TypedSpec n) {
        return n instanceof TypedSerialize || n instanceof TypedNativeCall c && listAt(c) >= 0 || isOfTheFirst(n);
    }

    static TypedSpec listOf(TypedSpec question) {
        return isOfTheFirst(question) ? question
                : question instanceof TypedNativeCall c ? c.args().get(listAt(c)) : StoreResolver.serializedChain(question);
    }

    /** Whether {@code n} is one value of the first object of a list: that object's, also where it is none. */
    private static boolean isOfTheFirst(TypedSpec n) {
        if (n.info().multiplicity().isMany() || Type.asClassType(n.info().type()) instanceof Type.ClassType
                || n instanceof TypedNativeCall) {
            return false;
        }
        TypedSpec cur = n;
        while (isRead(cur) || cur instanceof TypedMap m && ofEachObject(m)
                || cur instanceof TypedNativeCall one && StoreResolver.isClassToOne(one)) {
            cur = Objects.requireNonNull(stepFrom(cur));
        }
        return cur != n && isFirst(cur);
    }

    /** {@code n}, a list cut to its first value or the values of a list cut to its first object, as the one value it is,
     *  or none; null for any other. */
    private @Nullable TypedSpec cutToOne(TypedSpec n) {
        if (!n.info().multiplicity().isMany() || Type.asClassType(n.info().type()) instanceof Type.ClassType) {
            return null;
        }
        TypedSpec cur = n;
        while (isRead(cur) && !declared(cur).isMany() || cur instanceof TypedMap m && ofEachObject(m) && !stepped(m).isMany()) {
            cur = Objects.requireNonNull(stepFrom(cur));
        }
        if (n instanceof TypedNativeCall c && isOfOneItself(c.callee().id())) {
            return theOneIn(c.args().get(0));
        }
        TypedSpec from = cur instanceof TypedNativeCall ? null : cutToTheFirst(cur);
        if (from == null || !from.info().multiplicity().isMany()) {
            return cur == n ? from : null;
        }
        return ofOne(n, cur, new TypedNativeCall(
                callees.of(Pure.FIRST__T_MANY), List.of(from), new ExprType(cur.info().type(), Multiplicity.Bounded.ZERO_ONE)));
    }

    /** {@code list}, of values, as the one it holds, or none; null where it may hold several. */
    private @Nullable TypedSpec theOneIn(TypedSpec list) {
        return !list.info().multiplicity().isMany() || isOne(list) ? list : cutToOne(list);
    }

    /** {@code n}, a cut of one value or of none, as what it leaves of it; null for any other. */
    private @Nullable TypedSpec cutOfOne(TypedSpec n) {
        TypedSpec from = n instanceof TypedLimit || n instanceof TypedDrop || n instanceof TypedSlice
                ? Objects.requireNonNull(stepFrom(n)) : null;
        if (from == null || Type.relationValued(from.info()) || Type.asClassType(from.info().type()) instanceof Type.ClassType) {
            return null;
        }
        TypedSpec one = theOneIn(from);
        if (one == null) {
            return null;
        }
        return switch (n) {
            case TypedLimit l -> whereAny(l.count(), one, none(n));
            case TypedDrop d -> whereAny(d.count(), none(n), one);
            case TypedSlice s when wholeNumber(s.start()) instanceof Long start && wholeNumber(s.stop()) instanceof Long stop
                    && start <= stop -> start <= 0 && stop > 0 ? one : none(n);
            default -> null;
        };
    }

    private static TypedSpec none(TypedSpec list) {
        return new TypedCollection(List.of(), list.info());
    }

    /** {@code any} where {@code count} is above zero, else {@code other}. */
    private TypedSpec whereAny(TypedSpec count, TypedSpec any, TypedSpec other) {
        if (wholeNumber(count) instanceof Long known) {
            return known > 0 ? any : other;
        }
        return new TypedIf(new TypedNativeCall(callees.of(Pure.GREATER_THAN__NUMBER_1__NUMBER_1), List.of(count,
                new com.legend.compiler.spec.typed.TypedCInteger(0L, ExprType.one(Type.Primitive.INTEGER))),
                ExprType.one(Type.Primitive.BOOLEAN)), any, Optional.of(other),
                new ExprType(any.info().type(), Multiplicity.Bounded.ZERO_ONE));
    }

    private static @Nullable Long wholeNumber(TypedSpec n) {
        return n instanceof com.legend.compiler.spec.typed.TypedCInteger i ? (Long) i.value().longValue() : null;
    }

    private static boolean isNumber(TypedSpec n, long value) {
        return n instanceof com.legend.compiler.spec.typed.TypedCInteger i && i.value().longValue() == value;
    }

    /** {@code n}, read of {@code list}, read of {@code one} in its place. */
    private static TypedSpec ofOne(TypedSpec n, TypedSpec list, TypedSpec one) {
        if (n == list) {
            return one;
        }
        TypedSpec from = Objects.requireNonNull(stepFrom(n));
        return replaced(n, from, ofOne(from, list, one)).withInfo(
                new ExprType(n.info().type(), Multiplicity.Bounded.ZERO_ONE));
    }

    private static boolean isFirst(TypedSpec n) {
        return n instanceof TypedNativeCall c && ClassSorts.isFirstLike(c) && c.args().get(0).info().multiplicity().isMany()
                && Type.asClassType(c.info().type()) instanceof Type.ClassType;
    }

    /** Which argument of {@code c} is the list it asks about; -1 where it asks nothing. Whether a value of a list equals
     *  another, and that a list is one value long, the row the list is joined to says itself. */
    private static int listAt(TypedNativeCall c) {
        var id = c.callee().id();
        if (Pure.AT_COLLECTION_IS_EMPTY.contains(id) || Pure.AT_COLLECTION_IS_NOT_EMPTY.contains(id)) {
            return isOfTheFirst(c.args().get(0)) ? -1 : 0;   // of a value of one object, not of the list
        }
        if (c.info().multiplicity().isMany() || Type.asClassType(c.info().type()) instanceof Type.ClassType
                || PlatformTypes.isValueCarrier(c.info().type())
                || Comparisons.EQUAL.contains(id) || Comparisons.EQ.contains(id)
                || Pure.isToOneCall(c.callee().qualifiedName())) {
            return -1;
        }
        for (int i = 0; i < c.args().size(); i++) {
            if (c.callee().parameters().get(i).multiplicity().isMany()) {
                return i;
            }
        }
        return -1;
    }

    /** {@code c}, a question about lists joined together, as what the question about each of them comes to: one is there
     *  where one of them has one, all hold where all of each do, and there are as many as they have. Null where it is a
     *  question of another kind, or about one list. */
    private @Nullable TypedSpec ofEachList(TypedNativeCall c, Set<String> rows) {
        List<TypedSpec> lists = joined(listOf(c));
        if (lists.size() < 2 || lists.stream().allMatch(l -> hopOf(l, rows) == null)) {
            return null;
        }
        var id = c.callee().id();
        List<TypedSpec> each = lists.stream().map(l -> (TypedSpec) c.withChildren(
                c.args().stream().map(a -> a == listOf(c) ? l : a).toList())).toList();
        if (Pure.AT_COLLECTION_SIZE.contains(id) || Pure.AT_COLLECTION_COUNT.contains(id)) {
            return new TypedNativeCall(callees.of(Pure.PLUS__INTEGER_MANY), List.of(new TypedCollection(each,
                    new ExprType(c.info().type(), new Multiplicity.Bounded(each.size(), each.size())))), c.info());
        }
        boolean all = Pure.AT_COLLECTION_FOR_ALL.contains(id) || Pure.AT_COLLECTION_IS_EMPTY.contains(id);
        return !all && !isExistence(id) ? null : each.stream().reduce((a, b) -> new TypedNativeCall(
                callees.of(all ? Pure.AND__BOOLEAN_1__BOOLEAN_1 : Pure.OR__BOOLEAN_1__BOOLEAN_1), List.of(a, b),
                c.info())).orElseThrow();
    }

    /** Whether {@code question} has one answer whatever the order of its list. */
    static boolean inAnyOrder(TypedNativeCall question) {
        var id = question.callee().id();
        return isExistence(id) || Pure.AT_COLLECTION_FOR_ALL.contains(id) || Pure.AT_COLLECTION_IS_EMPTY.contains(id)
                || CorrelatedSubselects.isCountFamily(question);
    }

    /** Whether {@code question} is how many a list has, or whether it has any. */
    private static boolean isHowMany(TypedNativeCall question) {
        var id = question.callee().id();
        return Pure.AT_COLLECTION_IS_EMPTY.contains(id) || Pure.AT_COLLECTION_IS_NOT_EMPTY.contains(id)
                || CorrelatedSubselects.isCountFamily(question);
    }

    /** {@code list} without the sorts that say no more than the order of what is in it. */
    private static TypedSpec unsorted(TypedSpec list) {
        TypedSpec from = stepFrom(list);
        if (from == null || list instanceof TypedLimit || list instanceof TypedDrop || list instanceof TypedSlice
                || list instanceof TypedNativeCall c && (ClassSorts.isFirstLike(c) || Anchors.isStaticAt(c))) {
            return list;
        }
        TypedSpec any = unsorted(from);
        return list instanceof TypedSortBy || list instanceof TypedNativeCall s && (ClassSorts.classSortOf(s) != null
                || Pure.AT_COLLECTION_SORT.contains(s.callee().id())) ? any
                : any == from ? list : replaced(list, from, any);
    }

    /** Whether {@code question} is whether a list has one, any or of a kind. */
    private static boolean isExistence(FunctionId question) {
        return Comparisons.CONTAINS.contains(question) || Comparisons.IN.contains(question)
                || Pure.AT_COLLECTION_EXISTS.contains(question) || Pure.AT_COLLECTION_IS_NOT_EMPTY.contains(question);
    }

    /** The rows of {@code rows} the lists {@code list} is made of lead from, a value joined to them aside; none where one
     *  of them leads from none. */
    private Set<String> rowsOf(TypedSpec list, Set<String> rows) {
        Set<String> out = new LinkedHashSet<>();
        for (TypedSpec l : sources(list)) {
            TypedSpec hop = hopOf(l, rows);
            if (hop != null) {
                out.add(rowOf(hop));
            } else if (l == list || rows.stream().anyMatch(r -> readsVar(opened(l, rows, Set.of(), Places.in(l, Set.of())), r))) {
                return Set.of();
            }
        }
        return out;
    }

    /** The lists {@code list} is made of: itself, or those it joins. */
    static List<TypedSpec> sources(TypedSpec list) {
        for (TypedSpec cur = list; cur != null; cur = stepFrom(cur)) {
            if (cur instanceof TypedNativeCall c && Pure.AT_COLLECTION_CONCATENATE.contains(c.callee().id())) {
                return c.args().stream().flatMap(a -> sources(a).stream()).toList();
            }
        }
        return List.of(list);
    }

    /** The lists {@code list} joins, each with the steps taken of every one of them; {@code list} alone where it is no
     *  lists joined, or a step is of all of them together. */
    private static List<TypedSpec> joined(TypedSpec list) {
        return joinsLists(withinEach(list)) instanceof TypedNativeCall c
                ? c.args().stream().flatMap(a -> joined(a).stream()).toList() : List.of(list);
    }

    private static @Nullable TypedNativeCall joinsLists(TypedSpec list) {
        return list instanceof TypedNativeCall c && Pure.AT_COLLECTION_CONCATENATE.contains(c.callee().id()) ? c : null;
    }

    /** {@code list}, each step it takes of the elements of lists joined together taken in each of the lists. */
    private static TypedSpec withinEach(TypedSpec list) {
        if (joinsLists(list) instanceof TypedNativeCall c) {
            return c.mapChildren(Questions::withinEach);
        }
        TypedSpec from = stepFrom(list);
        if (from == null) {
            return list;
        }
        TypedSpec within = withinEach(from);
        if (joinsLists(within) instanceof TypedNativeCall c
                && (isRead(list) || list instanceof TypedMap || list instanceof TypedFilter)) {
            return new TypedNativeCall(c.callee(), c.args().stream().map(a -> withinEach(replaced(list, from, a)))
                    .toList(), list.info());
        }
        return within == from ? list : replaced(list, from, within);
    }

    /** The first step {@code list} takes from a row of {@code rows}, to other objects or to a list of values; null where
     *  it takes none. */
    static @Nullable TypedSpec hopOf(TypedSpec list, Set<String> rows) {
        TypedSpec cur = list;
        while (true) {
            TypedSpec from = stepFrom(cur);
            if (from == null) {
                return null;
            }
            if (from instanceof TypedVariable v && rows.contains(v.name())) {
                return isRead(cur) && (Type.asClassType(cur.info().type()) instanceof Type.ClassType
                        || cur.info().multiplicity().isMany()) ? cur : null;
            }
            cur = from;
        }
    }

    /** The list {@code n} is made from, itself a list of objects or of their values; null for any other expression. */
    static @Nullable TypedSpec stepFrom(TypedSpec n) {
        return switch (n) {
            case TypedPropertyAccess pa -> pa.source();
            case TypedMilestonedAccess ma -> ma.source();
            case TypedMap m -> m.source();
            case TypedFilter f -> f.source();
            case TypedSortBy s -> s.source();
            case TypedLimit l -> l.source();
            case TypedDrop d -> d.source();
            case TypedSlice s -> s.source();
            case TypedDistinct d -> d.source();
            case TypedCast c -> c.source();
            case TypedNativeCall c when keepsTheList(c) -> c.args().get(0);
            default -> null;
        };
    }

    private static String rowOf(TypedSpec hop) {
        return ((TypedVariable) readOf(hop)).name();
    }

    /** Whether {@code n} reads a property of an object. */
    static boolean isRead(TypedSpec n) {
        return n instanceof TypedPropertyAccess || n instanceof TypedMilestonedAccess;
    }

    private static boolean readsAnObject(TypedSpec n) {
        return isRead(n) || n.children().stream().anyMatch(Questions::readsAnObject);
    }

    /** The object the read {@code n} is of. */
    static TypedSpec readOf(TypedSpec n) {
        return n instanceof TypedPropertyAccess pa ? pa.source() : ((TypedMilestonedAccess) n).source();
    }

    /** The property the read {@code n} is of. */
    static String propertyOf(TypedSpec n) {
        return n instanceof TypedPropertyAccess pa ? pa.property() : ((TypedMilestonedAccess) n).property();
    }

    /** The steps {@code list} is made by, from the row {@code of} on. */
    static List<TypedSpec> stepsOf(TypedSpec list, String of) {
        java.util.LinkedList<TypedSpec> steps = new java.util.LinkedList<>();
        for (TypedSpec cur = list; cur != null && !(cur instanceof TypedVariable v && v.name().equals(of));
                cur = stepFrom(cur)) {
            steps.addFirst(cur);
        }
        return steps;
    }

    private static boolean keepsTheList(TypedNativeCall c) {
        return !c.args().isEmpty() && (StoreResolver.isClassToOne(c) || ClassSorts.isFirstLike(c)
                || NativeFn.SubtypeForm.isDowncast(c.callee().id())
                || Anchors.isStaticAt(c) || Pipelines.isClassDistinct(c) || ClassSorts.classSortOf(c) != null
                || Pure.AT_COLLECTION_SORT.contains(c.callee().id())
                || Pure.AT_COLLECTION_INIT.contains(c.callee().id())
                || Pure.AT_COLLECTION_DISTINCT.contains(c.callee().id()));
    }

    /** Whether the row, joined to what the list of {@code q} leads to, answers it: one asked of the value at the end of
     *  a plain to-one path. */
    private static boolean onTheRow(TypedSpec q, Set<String> rows) {
        TypedSpec list = listOf(q);
        return !(Type.asClassType(list.info().type()) instanceof Type.ClassType)
                && rows.stream().anyMatch(r -> Substitution.pathOf(list, r) != null) && toOne(list);
    }

    /** The value {@code list}, made of a written value or of the one at the end of a plain to-one path, is, or none;
     *  null for any other list. */
    private @Nullable TypedSpec theOneOf(TypedSpec list) {
        if (Type.asClassType(list.info().type()) instanceof Type.ClassType) {
            return null;
        }
        if (!list.info().multiplicity().isMany()
                && (toOne(list) || isWhereThere(list) || Literals.isConstant(list, List.of()))) {
            return list;
        }
        return switch (list) {
            case TypedFilter f when theOneOf(f.source()) instanceof TypedSpec value ->
                    whereThere(holds(f.predicate(), value, false), value);
            case TypedMap m when !m.mapper().body().get(0).info().multiplicity().isMany()
                    && theOneOf(m.source()) instanceof TypedSpec value ->
                    whereThere(held(value), applied(m.mapper(), value));
            case TypedNativeCall c when isOfOneItself(c.callee().id()) -> theOneOf(c.args().get(0));
            default -> null;
        };
    }

    /** Whether the function {@code id} of a list of one value is that value. */
    private static boolean isOfOneItself(FunctionId id) {
        return Pure.AT_COLLECTION_SORT.contains(id) || Pure.AT_COLLECTION_DISTINCT.contains(id)
                || Pure.AT_COLLECTION_REMOVE_DUPLICATES.contains(id) || Pure.AT_COLLECTION_REVERSE.contains(id);
    }

    /** {@code q}, a question of a list, asked of the one value the list is, or none. */
    private TypedSpec askedOf(TypedNativeCall q, TypedSpec value) {
        var id = q.callee().id();
        if (Pure.AT_COLLECTION_EXISTS.contains(id) || Pure.AT_COLLECTION_FOR_ALL.contains(id)) {
            boolean all = Pure.AT_COLLECTION_FOR_ALL.contains(id);
            TypedSpec one = holds((TypedLambda) q.args().get(1), value, all);
            return all ? notSo(one) : one;
        }
        TypedSpec list = listOf(q);
        return Pure.AT_COLLECTION_COUNT.contains(id)
                ? new TypedNativeCall(callees.of(Pure.SIZE__ANY_MANY), List.of(value), q.info())
                : q.mapChildren(a -> a == list ? value : a);
    }

    /** {@code l} of {@code value}, one there. */
    static TypedSpec applied(TypedLambda l, TypedSpec value) {
        return TypedSubst.apply(l.body().get(0), Map.of(l.parameters().get(0), one(value)));
    }

    private static boolean toOne(TypedSpec path) {
        return switch (path) {
            case TypedVariable v -> true;
            case TypedPropertyAccess pa -> !pa.info().multiplicity().isMany() && toOne(pa.source());
            case TypedMilestonedAccess ma -> !ma.info().multiplicity().isMany() && toOne(ma.source());
            case TypedNativeCall c when StoreResolver.isClassToOne(c) -> toOne(c.args().get(0));
            case TypedMap m -> toOne(m.source()) && toOne(m.mapper().body().get(0));
            default -> false;
        };
    }

    /** The question {@code q} about the objects {@code of} leads to, the row's own values it reads taken out. */
    private TypedSpec asked(TypedSpec q, String of, Set<String> row, Set<String> enclosing, Lists lists) {
        Places places = Places.in(q, placesAround);
        TypedSpec list = listOf(q);
        TypedSpec open = q instanceof TypedSerialize ? replaced(q, list, openedList(withinEach(list), row, places))
                : q.mapChildren(c -> c == list ? openedList(withinEach(c), row, places)
                        : opened(c, row, Set.of(), places));
        TypedSubQuery asked = places.question(of, open, q.info());
        return asked.mapChildren(r -> of(r, row, enclosing, lists));
    }

    /** {@code list} opened but for the steps it takes. */
    private TypedSpec openedList(TypedSpec list, Set<String> row, Places places) {
        if (list instanceof TypedNativeCall c && Pure.AT_COLLECTION_CONCATENATE.contains(c.callee().id())) {
            return c.mapChildren(l -> joinsLists(l) == null && hopOf(l, row) == null ? opened(l, row, Set.of(), places)
                    : openedList(l, row, places));
        }
        TypedSpec from = stepFrom(list);
        return from == null ? list : list.mapChildren(c -> c == from ? openedList(c, row, places)
                : opened(c, row, Set.of(), places));
    }

    /** {@code n}, each value of the row alone in it, and each value the question around this one has a place for, left
     *  as a place to be filled. */
    private TypedSpec opened(TypedSpec n, Set<String> row, Set<String> bound, Places places) {
        if (n instanceof TypedLambda l) {
            return l.mapChildren(c -> opened(c, row, union(bound, new LinkedHashSet<>(l.parameters())), places));
        }
        boolean given = n instanceof TypedVariable v ? !bound.contains(v.name())
                : row.stream().anyMatch(r -> readsVar(n, r)) && bound.stream().noneMatch(b -> readsVar(n, b));
        if (given && oneValue(n)) {
            return places.of(n);
        }
        return n.mapChildren(c -> opened(c, row, bound, places));
    }

    private static boolean oneValue(TypedSpec n) {
        return n.info().multiplicity() instanceof Multiplicity.Bounded b && b.upper() != null && b.upper() == 1
                && (n.info().type() instanceof Type.Primitive || n.info().type() instanceof Type.EnumType);
    }

    /** The objects of other rows than its own {@code l} reads values of, or asks of. */
    static List<TypedVariable> objectsRead(TypedLambda l) {
        List<TypedVariable> out = new ArrayList<>();
        l.body().forEach(b -> objectsRead(b, new LinkedHashSet<>(l.parameters()), out));
        return out;
    }

    private static void objectsRead(TypedSpec n, Set<String> bound, List<TypedVariable> out) {
        if (n instanceof TypedVariable v && !bound.contains(v.name()) && !out.contains(v)
                && Type.asClassType(v.info().type()) instanceof Type.ClassType) {
            out.add(v);
        }
        if (n instanceof TypedSubQuery q) {
            objectsRead(q.query(), bound, out);
        }
        Set<String> within = n instanceof TypedLambda l ? union(bound, new LinkedHashSet<>(l.parameters())) : bound;
        n.children().forEach(c -> objectsRead(c, within, out));
    }

    /** What {@code n} reads: its parts, and of a question the objects its lists are read of. */
    static List<TypedSpec> readBy(TypedSpec n) {
        if (!(n instanceof TypedSubQuery q)) {
            return n.children();
        }
        List<TypedSpec> out = new ArrayList<>(q.reads());
        listsReadOf(q.query(), Set.of(), out);
        return out;
    }

    private static void listsReadOf(TypedSpec n, Set<String> bound, List<TypedSpec> out) {
        if (isRead(n) && n.info().multiplicity().isMany() && isLedTo(readOf(n), bound)) {
            out.add(readOf(n));
        }
        Set<String> within = n instanceof TypedLambda l ? union(bound, new LinkedHashSet<>(l.parameters())) : bound;
        n.children().forEach(c -> listsReadOf(c, within, out));
    }

    /** Whether steps to one object each lead to {@code n} from an object other than those {@code bound}. */
    private static boolean isLedTo(TypedSpec n, Set<String> bound) {
        TypedSpec from = n;
        while (isRead(from) && !from.info().multiplicity().isMany()
                || from instanceof TypedNativeCall c && StoreResolver.isClassToOne(c)) {
            from = Objects.requireNonNull(stepFrom(from));
        }
        return from != n && from instanceof TypedVariable v && !bound.contains(v.name());
    }

    static boolean readsVar(TypedSpec n, String var) {
        if (n instanceof TypedVariable v) {
            return v.name().equals(var);
        }
        if (n instanceof TypedLambda l && l.parameters().contains(var)) {
            return false;
        }
        return n.children().stream().anyMatch(c -> readsVar(c, var));
    }

    /** {@code resolved}, the values each question in it reads of its row put in their places, the innermost question
     *  first: it may read a place of the one around it. */
    static TypedSpec placed(TypedSpec resolved) {
        return resolved.rewriteNodes(n -> true, n -> n instanceof TypedSubQuery q
                ? new TypedSubQuery(q.of(), placed(q.query()), q.holes(), q.reads(), q.info()).filled() : n);
    }

    /** {@code planned}, each value of the row still read in it left as a place to be filled. */
    TypedSpec closed(TypedSpec planned, Set<String> row, Places places) {
        if (planned instanceof TypedLambda l && l.parameters().stream().anyMatch(row::contains)) {
            Set<String> seen = new LinkedHashSet<>(row);
            l.parameters().forEach(seen::remove);
            return l.mapChildren(c -> closed(c, seen, places));
        }
        if (planned instanceof TypedPropertyAccess && row.stream().anyMatch(r -> Substitution.pathOf(planned, r) != null)) {
            return places.of(planned);
        }
        if (planned instanceof TypedVariable v && row.contains(v.name())) {
            throw new NotImplementedException(CatalogFeature.FUNCTION_OVER_A_LIST, "a question about other objects"
                    + " reads the object it is asked of as a whole, not a value of it: not supported yet");
        }
        return planned.mapChildren(c -> closed(c, row, places));
    }

    /** {@code planned}, the rows a join widens kept, and sorted, above it and not below: a condition that reads the row a
     *  question is asked of is then the question's own, where every database reads that row, and so is the order. */
    static TypedSpec keptAbove(TypedSpec planned) {
        TypedSpec n = planned.mapChildren(Questions::keptAbove);
        if (!(n instanceof TypedJoin j) || !keepsEachLeftRow(j)) {
            return n;
        }
        return switch (j.left()) {
            case TypedFilter kept -> kept.rebuilt(keptAbove(joined(j, kept.source())), ofTheRows(kept.predicate(), j),
                    j.info());
            case TypedSortBy sorted -> new TypedSortBy(keptAbove(joined(j, sorted.source())), ofTheRows(sorted.key(), j),
                    sorted.ascending(), sorted.keyAlias(), j.info());
            default -> n;
        };
    }

    private static TypedJoin joined(TypedJoin j, TypedSpec left) {
        return new TypedJoin(left, j.right(), j.kind(), j.condition(), j.prefix(), j.frameName(), j.info(),
                j.userCondition());
    }

    /** {@code l}, a function of a row of the left side of {@code j}, of a row of {@code j}. */
    private static TypedLambda ofTheRows(TypedLambda l, TypedJoin j) {
        TypedVariable row = new TypedVariable(l.parameters().get(0),
                ExprType.one(Type.requireRelationSchema(j.info().type())));
        return new TypedLambda(List.of(row.name()), l.body().stream().map(b -> TypedSubst.apply(b, Map.of(row.name(), row)))
                .toList(), ExprType.one(new Type.FunctionType(List.of(new Type.Param(row.info().type(),
                        Multiplicity.Bounded.ONE)), l.functionType().result())));
    }

    /** Whether a row of the left side of {@code j} is in it, once or more, or is left out for want of a row to join. */
    private static boolean keepsEachLeftRow(TypedJoin j) {
        return j.kind().equals(AssociationJoins.leftKind()) || j.kind().equals(AssociationJoins.innerKind());
    }

    /** {@code answered}, a list reduced to one value, as the aggregate of the rows it is planned as. */
    static TypedSpec reduced(TypedSpec answered) {
        if (!(answered instanceof TypedNativeCall c) || c.args().isEmpty()
                || !(rowsOf(c.args().get(0)) instanceof TypedSpec values)) {
            return answered;
        }
        boolean sorted = sorted(c.args().get(0));
        boolean anyOne = Pure.AT_COLLECTION_FIRST.contains(c.callee().id()) && !sorted && !holds(values, Questions::orders);
        if (!anyOne && !com.legend.compiler.element.Reducers.isDemandReducer(c.callee())
                || Pure.AT_STRING_JOIN_STRINGS.contains(c.callee().id()) && !sorted
                        && holds(values, r -> losesOrder(r) && holds(r, Questions::sorts))) {
            return answered;
        }
        if (CorrelatedSubselects.isCountFamily(c) && values == c.args().get(0)) {
            return answered;
        }
        Type.RelationType rows = Type.requireRelationSchema(values.info().type());
        Type.Column value = rows.columns().get(0);
        ExprType one = new ExprType(value.type(), value.multiplicity());
        TypedLambda map = new TypedLambda(List.of("_v"), List.of(new TypedPropertyAccess(
                new TypedVariable("_v", ExprType.one(rows)), value.name(), one)), ExprType.one(new Type.FunctionType(
                        List.of(new Type.Param(rows, Multiplicity.Bounded.ONE)),
                        new Type.Param(value.type(), value.multiplicity()))));
        List<TypedSpec> args = new ArrayList<>(c.args());
        args.set(0, new TypedVariable("_vs", new ExprType(value.type(), Multiplicity.Bounded.ZERO_MANY)));
        TypedLambda reduce = new TypedLambda(List.of("_vs"), List.of(c.withChildren(args)), ExprType.one(
                new Type.FunctionType(List.of(new Type.Param(value.type(), Multiplicity.Bounded.ZERO_MANY)),
                        new Type.Param(c.info().type(), c.info().multiplicity()))));
        return new com.legend.compiler.spec.typed.TypedAggregate(values, List.of(new TypedAggCol("agg", map, reduce,
                sorted ? List.of(new TypedAggCol.AggOrder(map, true, null)) : List.of())),
                new ExprType(Type.relation(new Type.RelationType(List.of(
                        new Type.Column("agg", c.info().type(), c.info().multiplicity())))), c.info().multiplicity()));
    }

    /** The rows {@code values} are, one each and in any order; null where they are no rows. */
    private static @Nullable TypedSpec rowsOf(TypedSpec values) {
        if (Type.relationSchema(values.info().type()) instanceof Type.RelationType rows) {
            return rows.columns().size() == 1 ? values : null;
        }
        if (!(values instanceof TypedNativeCall c) || c.args().isEmpty()
                || !(rowsOf(c.args().get(0)) instanceof TypedSpec rows)) {
            return null;
        }
        if (Pure.AT_COLLECTION_CONCATENATE.contains(c.callee().id())) {
            return rowsOf(c.args().get(1)) instanceof TypedSpec others ? new TypedConcatenate(
                    inTheirOrder(rows, c.args().get(0)), inTheirOrder(others, c.args().get(1)),
                    TypedConcatenate.Of.COLLECTIONS,
                    TypedConcatenate.unionInfo(rows, others, rows.info().multiplicity())) : null;
        }
        return Pipelines.isClassDistinct(c) ? new TypedDistinct(rows, List.of(), rows.info())
                : c.args().size() == 1 && Pure.AT_COLLECTION_SORT.contains(c.callee().id()) ? rows : null;
    }

    /** The rows {@code values} are, one each, in their order; null where they are no rows. */
    static @Nullable TypedSpec inOrder(TypedSpec values) {
        return rowsOf(values) instanceof TypedSpec rows ? inTheirOrder(rows, values) : null;
    }

    /** {@code rows}, those of {@code values}, in the order of their values where those are sorted. */
    private static TypedSpec inTheirOrder(TypedSpec rows, TypedSpec values) {
        return !sorted(values) ? rows : new com.legend.compiler.spec.typed.TypedSort(rows,
                List.of(new com.legend.compiler.spec.typed.TypedSort.TypedSortKey(
                        Type.requireRelationSchema(rows.info().type()).columns().get(0).name(), true, null)), rows.info());
    }

    /** Whether {@code values} are in the order of their values. */
    private static boolean sorted(TypedSpec values) {
        return values instanceof TypedNativeCall c && c.args().size() == 1
                && (Pure.AT_COLLECTION_SORT.contains(c.callee().id()) || sorted(c.args().get(0)));
    }

    private static boolean sorts(TypedSpec rows) {
        return rows instanceof com.legend.compiler.spec.typed.TypedSort
                || rows instanceof com.legend.compiler.spec.typed.TypedSortBy;
    }

    /** Whether {@code rows} are not in the order the rows they are of have. */
    private static boolean losesOrder(TypedSpec rows) {
        return rows instanceof TypedDistinct || rows instanceof TypedConcatenate;
    }

    /** Whether which of {@code rows} is first is told by more than the tables they are read from. */
    private static boolean orders(TypedSpec rows) {
        return sorts(rows) || rows instanceof TypedConcatenate;
    }

    /** Whether {@code rows}, or rows they are read from, are {@code such}. */
    private static boolean holds(TypedSpec rows, Predicate<TypedSpec> such) {
        return such.test(rows) || rows.children().stream().anyMatch(c -> c.info().type() instanceof Type of
                && Type.relationSchema(of) != null && holds(c, such));
    }

    /** The conditions {@code n} holds where all of them do. */
    static List<TypedSpec> conjuncts(TypedSpec n) {
        return n instanceof TypedNativeCall c && c.args().size() == 2 && Pure.AT_BOOLEAN_AND.contains(c.callee().id())
                ? c.args().stream().flatMap(a -> conjuncts(a).stream()).toList() : List.of(n);
    }

    /** {@code n}, each read of {@code property} of {@code var} in it replaced by {@code by}. */
    static TypedSpec ofRead(TypedSpec n, String var, String property, TypedSpec by) {
        return n instanceof TypedPropertyAccess pa && pa.property().equals(property)
                && pa.source() instanceof TypedVariable v && v.name().equals(var) ? by
                : n.mapChildren(c -> ofRead(c, var, property, by));
    }

    /** {@code n}, {@code from} within it replaced. */
    static TypedSpec replaced(TypedSpec n, TypedSpec from, TypedSpec by) {
        // a condition on the way may read the same object: what it reads stays
        return n == from ? by : n instanceof TypedLambda ? n : n.mapChildren(c -> replaced(c, from, by));
    }

    /** {@code q} as a query the resolver takes: whether one is found, all are or one is there is whether, of the objects
     *  it is asked of, any are left. */
    TypedSpec asClassQuery(TypedSpec q) {
        if (!asks(q) || isOfTheFirst(q)) {
            return q;
        }
        if (!(q instanceof TypedNativeCall c)) {
            // where each object has one, the list says so: no object without a value is looked for
            return replaced(q, listOf(q), valuesOf(listOf(q)) instanceof Values v
                    && Multiplicity.Bounded.ONE.equals(v.value().info().multiplicity()) ? v.list(listOf(q).info())
                    : ofObjects(listOf(q)));
        }
        var id = c.callee().id();
        boolean all = Pure.AT_COLLECTION_FOR_ALL.contains(id);
        boolean none = all || Pure.AT_COLLECTION_IS_EMPTY.contains(id);
        boolean member = Comparisons.CONTAINS.contains(id) || Comparisons.IN.contains(id);
        TypedLambda each = c.args().size() == 2 && c.args().get(1) instanceof TypedLambda l ? l : null;
        if (!none && !isExistence(id)) {
            return replaced(c, listOf(c), ofObjects(listOf(c)));
        }
        TypedSpec left = objectsWhere(listOf(c), value -> {
            if (value.info().multiplicity().isMany()) {
                TypedSpec same = c.withChildren(c.args().stream().map(a -> a == listOf(c) ? value : a).toList());
                return none ? notSo(same) : same;
            }
            if (member) {
                TypedSpec other = c.args().get(1 - c.args().indexOf(listOf(c)));
                return new TypedNativeCall(callees.equalityOf(id), List.of(one(value), one(other)), c.info());
            }
            if (each == null) {
                return held(value);
            }
            return holds(each, value, all);
        });
        if (left == null && each != null) {
            left = new TypedFilter(listOf(c), all ? (TypedLambda) each.mapChildren(this::notSo) : each,
                    listOf(c).info(), TypedFilter.Stamp.NONE);
        }
        return left == null ? q : new TypedNativeCall(callees.of(none ? Pure.IS_EMPTY__T_MANY : Pure.IS_NOT_EMPTY__ANY_MANY),
                List.of(left), c.info());
    }

    /** Whether {@code condition} holds, or does not, of {@code value}, one or none. */
    private TypedSpec holds(TypedLambda condition, TypedSpec value, boolean not) {
        TypedSpec of = applied(condition, value);
        TypedSpec kept = not ? notSo(of) : of;
        return Multiplicity.Bounded.ONE.equals(value.info().multiplicity()) ? kept
                : new TypedNativeCall(callees.and(), List.of(held(value), kept), ExprType.one(Type.Primitive.BOOLEAN));
    }

    /** Whether {@code condition} is not so; a comparison with a sum of no values, which has no value, is not. */
    private TypedSpec notSo(TypedSpec condition) {
        return condition.anyNode(n -> n instanceof TypedNativeCall c && asks(c)
                && Multiplicity.Bounded.ONE.equals(c.info().multiplicity())
                && com.legend.compiler.element.Reducers.isDemandReducer(c.callee())
                && CorrelatedSubselects.emptyGroupValue(c) == null)
                ? new TypedIf(condition, bool(false), Optional.of(bool(true)), condition.info())
                : new TypedNativeCall(callees.of(Pure.NOT__BOOLEAN_1), List.of(condition), condition.info());
    }

    /** {@code answer}, the database's to {@code question}, which gives no value for a list of none where Pure does. */
    TypedSpec ofNone(TypedSpec answer, TypedSpec question) {
        TypedSpec none = question instanceof TypedNativeCall c && (Pure.AT_COLLECTION_OR.contains(c.callee().id())
                || Pure.AT_COLLECTION_AND.contains(c.callee().id())) ? CorrelatedSubselects.emptyGroupValue(c) : null;
        return none == null ? answer : new TypedNativeCall(callees.coalesce(), List.of(answer, none), question.info());
    }

    private static TypedSpec bool(boolean value) {
        return new com.legend.compiler.spec.typed.TypedCBoolean(value, ExprType.one(Type.Primitive.BOOLEAN));
    }

    /** {@code value}, where it is one. */
    private static TypedSpec one(TypedSpec value) {
        return value.withInfo(new ExprType(value.info().type(), Multiplicity.Bounded.ONE));
    }

    /** How many values the property {@code read} reads has in one object. */
    private Multiplicity declared(TypedSpec read) {
        return Type.asClassType(readOf(read).info().type()) instanceof Type.ClassType of
                ? ctx.findProperty(of.fqn(), propertyOf(read)).map(com.legend.compiler.element.Property::multiplicity)
                        .orElse(read.info().multiplicity()) : read.info().multiplicity();
    }

    /** The objects {@code values} are read of, those whose value {@code kept} says; null where they are no values read
     *  of objects. */
    private @Nullable TypedSpec objectsWhere(TypedSpec values, UnaryOperator<TypedSpec> kept) {
        return valuesOf(values) instanceof Values v ? v.where(kept.apply(v.value())).objects() : null;
    }

    /** {@code list}, a filter or a function of values read of objects as one of the objects. */
    private TypedSpec ofObjects(TypedSpec list) {
        return (list instanceof TypedFilter || list instanceof TypedMap) && valuesOf(list) instanceof Values v
                ? v.list(list.info()) : stepFrom(list) instanceof TypedSpec from
                        ? replaced(list, from, ofObjects(from)) : list;
    }

    /** {@code value} of {@code each} of {@code objects}. */
    private record Values(TypedSpec objects, TypedVariable each, TypedSpec value) {

        Values where(TypedSpec kept) {
            return new Values(new TypedFilter(objects, ofEach(kept), objects.info(), TypedFilter.Stamp.NONE), each, value);
        }

        TypedSpec list(ExprType info) {
            return new TypedMap(objects, ofEach(value), info);
        }

        private TypedLambda ofEach(TypedSpec body) {
            return new TypedLambda(List.of(each.name()), List.of(body), ExprType.one(new Type.FunctionType(
                    List.of(new Type.Param(each.info().type(), Multiplicity.Bounded.ONE)),
                    new Type.Param(body.info().type(), body.info().multiplicity()))));
        }
    }

    /** The values {@code list} is of, one or none of each of some objects; null where it is no such list. */
    private @Nullable Values valuesOf(TypedSpec list) {
        if (Type.asClassType(list.info().type()) instanceof Type.ClassType) {
            return null;
        }
        if (list instanceof TypedPropertyAccess pa) {
            TypedVariable each = each(pa.source());
            return each == null ? null : new Values(pa.source(), each,
                    new TypedPropertyAccess(each, pa.property(), new ExprType(pa.info().type(), declared(pa))));
        }
        TypedLambda of = list instanceof TypedMap m ? m.mapper() : list instanceof TypedFilter f ? f.predicate() : null;
        if (of == null || of.parameters().size() != 1 || of.body().size() != 1) {
            return null;
        }
        TypedSpec source = Objects.requireNonNull(stepFrom(list));
        if (list instanceof TypedMap && each(source) instanceof TypedVariable each) {
            return new Values(source, each, applied(of, each));
        }
        Values from = valuesOf(source);
        if (from == null || from.value().info().multiplicity().isMany()) {
            return null;
        }
        return list instanceof TypedFilter ? from.where(holds(of, from.value(), false))
                : new Values(from.objects(), from.each(), whereThere(held(from.value()), applied(of, from.value())));
    }

    /** One of {@code objects}; null where they are none. */
    private static @Nullable TypedVariable each(TypedSpec objects) {
        return Type.asClassType(objects.info().type()) instanceof Type.ClassType
                ? new TypedVariable("_o", new ExprType(objects.info().type(), Multiplicity.Bounded.ONE)) : null;
    }
}
