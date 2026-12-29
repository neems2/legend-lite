// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler.spec;

import com.legend.base.Nullable;
import com.legend.builtin.Pure;
import com.legend.compiler.element.ModelContext;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedAsOfJoin;
import com.legend.compiler.spec.typed.TypedConcatenate;
import com.legend.compiler.spec.typed.TypedDeployedRead;
import com.legend.compiler.spec.typed.TypedDistinct;
import com.legend.compiler.spec.typed.TypedExtend;
import com.legend.compiler.spec.typed.TypedExtendAgg;
import com.legend.compiler.spec.typed.TypedExtendWindow;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedFrom;
import com.legend.compiler.spec.typed.TypedFuncCol;
import com.legend.compiler.spec.typed.TypedJoin;
import com.legend.compiler.spec.typed.TypedJoinSlot;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedNavigate;
import com.legend.compiler.spec.typed.TypedOver;
import com.legend.compiler.spec.typed.TypedProject;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedRename;
import com.legend.compiler.spec.typed.TypedSelect;
import com.legend.compiler.spec.typed.TypedSort;
import com.legend.compiler.spec.typed.TypedSortBy;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedTableReference;
import com.legend.compiler.spec.typed.TypedVariable;
import com.legend.compiler.spec.typed.TypedViewRelation;
import com.legend.error.LakehouseFeature;
import com.legend.error.NotImplementedException;
import com.legend.model.DatabaseDefinition;
import com.legend.model.FunctionId;
import com.legend.protocol.IngestWords;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Where the business date of a class is asked of the rows it is read from: of each dataset and each data product that keeps
 * business dates, where it is read, whatever is joined to it, chosen, grouped or ranked above it
 * (docs/designs/2026-12-29-data-products-are-the-public-interface.md; register: lakehouse-dated-classes).
 *
 * <p>A step that keeps each row with its days changes nothing of that, so the filter waits above it. A step that works with
 * the days themselves (the row before this one, a price as of a period's start) is given every period, and the date is asked
 * of the days its rows go on to show.
 */
final class BusinessDay {

    /** How the date is asked. */
    interface Asks {
        /** {@code rows}, those that hold then by their columns {@code from} and {@code thru}. */
        TypedSpec ofRows(TypedSpec rows, String from, String thru);

        /** {@code asks}, which asks {@code asOf(%latest)} itself, asking for the date in place of that. */
        TypedSpec inItsPlace(TypedSpec asks);

        /** {@code table}, which is no dataset's, as the dates it declares are asked. */
        TypedSpec ofATable(TypedSpec table);
    }

    /** One place that rows are read from, told apart from any other. */
    private static final class Read {
    }

    /** The columns that say from when until when a row of {@code of} holds, by the names they have where they stand. */
    private record Days(String from, String thru, Set<Read> of) {
        boolean areOf(Collection<Read> any) {
            return of.stream().anyMatch(any::contains);
        }
    }

    /** {@code rows}, still to be asked by {@code days}, each of them; {@code says}: every column that says a day of what it
     *  names, the days themselves among them; {@code dated}: whether anything beneath keeps business dates; {@code sorted}:
     *  where they are in an order, themselves once asked, the order put on what is left. */
    private record Rows(TypedSpec rows, List<Days> days, Map<String, Set<Read>> says, boolean dated,
            @Nullable Supplier<TypedSpec> sorted) {
        static Rows asked(TypedSpec rows, boolean dated) {
            return new Rows(rows, List.of(), Map.of(), dated, null);
        }

        /** These, {@code settled} among their days asked. */
        Rows without(Collection<Days> settled) {
            Set<Read> of = reads(settled);
            Map<String, Set<Read>> left = new LinkedHashMap<>(says);
            left.values().removeIf(each -> each.stream().anyMatch(of::contains));
            return new Rows(rows, days.stream().filter(d -> !settled.contains(d)).toList(), left, dated, sorted);
        }
    }

    /** What the walk found: something was asked for the date; it was, by its days, beneath a step that works its rows out;
     *  something cannot be. */
    private enum Found { ASKED, BENEATH, REFUSED }

    private static final String FROM = IngestWords.LAKE_FROM;
    private static final String THRU = IngestWords.LAKE_THRU;

    private final ModelContext model;
    private final String of;
    private final Asks asks;
    /** Whether a day that the rows are asked for in the mapping's own words stands. */
    private final boolean theirOwnStands;
    private final Map<TypedSpec, Rows> met = new IdentityHashMap<>();
    private final Set<Found> found = EnumSet.noneOf(Found.class);

    private BusinessDay(ModelContext model, String of, Asks asks, boolean theirOwnStands) {
        this.model = model;
        this.of = of;
        this.asks = asks;
        this.theirOwnStands = theirOwnStands;
    }

    /** {@code rows}, those of {@code of}, asked for the date. A read that the mapping asks for a day it writes itself keeps
     *  that day beside others; where nothing else keeps business dates, the date is asked of it too. */
    static TypedSpec asked(ModelContext model, TypedSpec rows, String of, Asks asks) {
        BusinessDay day = of(model, List.of(rows), of, asks);
        return day.closed(day.at(rows));
    }

    /** What the rows of {@code body}, an access point's query on the tables it reads, say of the days they hold on. */
    static Shown shown(ModelContext model, List<TypedSpec> body) {
        BusinessDay day = of(model, body, "", AS_THEY_ARE);
        body.subList(0, body.size() - 1).forEach(each -> day.closed(day.at(each)));
        Rows answer = day.at(body.getLast());
        if (day.found.contains(Found.REFUSED) || day.found.contains(Found.BENEATH) || answer.days.size() > 1) {
            return new Shown(TypedDeployedRead.Periods.HIDDEN, List.of());
        }
        if (answer.days.isEmpty()) {
            return new Shown(TypedDeployedRead.Periods.ONE_DAY, List.of());
        }
        Days days = answer.days.getFirst();
        return days.from().equals(FROM) && days.thru().equals(THRU) && time(answer.rows, FROM) && time(answer.rows, THRU)
                ? new Shown(TypedDeployedRead.Periods.SHOWN, answer.says.keySet().stream().filter(c -> !IngestWords.HOLDS
                        .contains(c)).toList())
                : new Shown(TypedDeployedRead.Periods.HIDDEN, List.of());
    }

    /** {@code days}: the columns beside the two that say a day of a row. */
    record Shown(TypedDeployedRead.Periods periods, List<String> days) {
    }

    private static final Asks AS_THEY_ARE = new Asks() {
        @Override
        public TypedSpec ofRows(TypedSpec rows, String from, String thru) {
            return rows;
        }

        @Override
        public TypedSpec inItsPlace(TypedSpec it) {
            return it;
        }

        @Override
        public TypedSpec ofATable(TypedSpec table) {
            return table;
        }
    };

    private static BusinessDay of(ModelContext model, List<TypedSpec> all, String of, Asks asks) {
        BusinessDay day = new BusinessDay(model, of, asks, true);
        List<Rows> met = all.stream().map(day::at).toList();
        return day.found.contains(Found.ASKED) || met.stream().anyMatch(each -> !each.days.isEmpty())
                || met.stream().noneMatch(Rows::dated) ? day : new BusinessDay(model, of, asks, false);
    }

    /** Something under the rows cannot be asked for the date: said to whoever asks for one, and noted where none is asked. */
    private void refuse(NotImplementedException why) {
        if (asks != AS_THEY_ARE) {
            throw why;
        }
        found.add(Found.REFUSED);
    }

    // ---- the walk, from the reads up

    private Rows at(TypedSpec n) {
        Rows known = met.get(n);
        if (known == null) {
            known = walked(n);
            met.put(n, known);
        }
        return known;
    }

    /** {@code rows}, asked for the date by the days still to be asked. */
    private TypedSpec closed(Rows rows) {
        if (!rows.days.isEmpty() && rows.sorted != null) {
            return rows.sorted.get();
        }
        TypedSpec its = rows.rows;
        for (Days days : rows.days) {
            its = asks.ofRows(its, days.from(), days.thru());
            found.add(Found.ASKED);
            found.add(Found.BENEATH);
        }
        return its;
    }

    private TypedSpec closed(TypedSpec n) {
        return closed(at(n));
    }

    private Rows walked(TypedSpec n) {
        return switch (n) {
            case TypedTableReference table -> read(table);
            case TypedDeployedRead product -> read(product);
            case TypedFilter filter -> filtered(filter);
            case TypedSelect step -> kept(step, true, named(step.columns()));
            case TypedDistinct step -> kept(step, true, step.columns().isEmpty() ? it -> it : named(step.columns()));
            case TypedRename step -> kept(step, true, it -> step.renames().stream().filter(r -> r.from().equals(it)).map(
                    TypedRename.ColRename::to).findFirst().orElse(it));
            case TypedProject step -> kept(step, true, it -> null, step.columns());
            case TypedExtend step -> kept(step, true, it -> it, step.columns());
            case TypedSort step -> kept(step, true, it -> it);
            case TypedSortBy step -> kept(step, true, it -> it);
            case TypedFrom step -> kept(step, true, it -> it);
            case TypedViewRelation step -> kept(step, true, it -> it);
            case TypedExtendWindow step when worksWithDays(step) -> kept(step, true, it -> it);
            case TypedExtendAgg step when worksWithDays(step) -> kept(step, true, it -> it);
            // what a mapping joins to its rows has dates of its own
            case TypedJoin join when !join.userCondition() -> kept(join, false, it -> it);
            case TypedJoinSlot slot -> kept(slot, false, it -> it);
            case TypedNavigate step -> kept(step, false, it -> it);
            case TypedJoin join -> joined(join, join.kind().value(), join.prefix().orElse(""));
            case TypedAsOfJoin join -> joined(join, "LEFT", join.prefix().orElse(""));
            case TypedConcatenate both -> united(both);
            default -> Rows.asked(n.mapChildren(this::closed), n.children().stream().anyMatch(child -> at(child).dated));
        };
    }

    private Rows read(TypedTableReference table) {
        DatabaseDefinition.TableDefinition.Milestoning kept = DatedReads.dates(model, table).orElse(null);
        if (kept == null || kept.batches() == null) {
            return Rows.asked(asks.ofATable(table), false);
        }
        return kept.business() == null ? Rows.asked(table, false) : shown(table, IngestReads.daysOf(model, table));
    }

    private Rows read(TypedDeployedRead product) {
        TypedSpec its = product;
        if (product.asked() == TypedDeployedRead.Asked.KNOWN_AND_DAY) {
            if (!theirOwnStands) {
                refuse(DatedReads.ofADayAlready(product));
            }
            return Rows.asked(product, true);
        }
        if (product.asksOneDay()) {
            found.add(Found.ASKED);
            its = asks.inItsPlace(product);
        }
        return switch (product.periods()) {
            case NONE -> Rows.asked(its, false);
            case ONE_DAY -> Rows.asked(its, true);
            case SHOWN -> shown(its, product.days());
            case HIDDEN -> {
                refuse(DatedReads.showsNoDays(of, product));
                yield Rows.asked(its, true);
            }
        };
    }

    /** {@code read}, whose rows show the two columns, and {@code also} where they have them. */
    private static Rows shown(TypedSpec read, Collection<String> also) {
        Set<Read> it = Set.of(new Read());
        Map<String, Set<Read>> says = new LinkedHashMap<>();
        IngestWords.HOLDS.forEach(column -> says.put(column, it));
        also.stream().filter(column -> type(read, column) != null).forEach(column -> says.put(column, it));
        return new Rows(read, List.of(new Days(FROM, THRU, it)), says, true, null);
    }

    private Rows filtered(TypedFilter filter) {
        Rows rows = at(filter.source());
        TypedFilter its = (TypedFilter) filter.withChildren(List.of(rows.rows, closed(filter.predicate())));
        Supplier<TypedSpec> sorted = rows.sorted == null ? null : () -> its.withChildren(List.of(closed(rows), its.predicate()));
        if (IngestReads.asksForNoEnd(its)) {
            found.add(Found.ASKED);
            return new Rows(asks.inItsPlace(its), rows.days, rows.says, rows.dated, null).without(theirs(rows));
        }
        boolean aDay = theirOwnStands && IngestReads.asksForADay(its.predicate(), its.predicate().parameters().getFirst());
        return new Rows(its, rows.days, rows.says, rows.dated, aDay ? null : sorted).without(aDay ? theirs(rows) : List.of());
    }

    /** The days {@code asOf} asks by, where they are among those of {@code rows}. */
    private static List<Days> theirs(Rows rows) {
        return rows.days.stream().filter(d -> d.thru().equals(THRU)).toList();
    }

    // ---- a step that keeps each row

    /** What a column of the rows a step is given is called among those it gives; null where it is none of them. */
    private interface Named {
        @Nullable String now(String column);
    }

    private static Named named(List<String> columns) {
        return column -> columns.contains(column) ? column : null;
    }

    private Rows kept(TypedSpec step, boolean others, Named named) {
        return kept(step, others, named, List.of());
    }

    /** {@code step}, which gives each row its first child gives, the columns {@code added} worked out from it. */
    private Rows kept(TypedSpec step, boolean others, Named named, List<TypedFuncCol> added) {
        List<TypedSpec> children = new ArrayList<>(step.children());
        for (int i = 1; others && i < children.size(); i++) {
            children.set(i, closed(children.get(i)));
        }
        Rows rows = at(children.getFirst());
        Map<String, Set<Read>> says = new LinkedHashMap<>();
        Map<String, String> now = new LinkedHashMap<>();
        rows.says.forEach((column, reads) -> {
            String its = named.now(column);
            if (its != null) {
                now.put(column, its);
                says.put(its, reads);
            }
        });
        for (TypedFuncCol column : added) {
            Set<Read> from = new HashSet<>();
            for (String read : columnsReadBy(column.fn(), null)) {
                from.addAll(rows.says.getOrDefault(read, Set.of()));
            }
            if (!from.isEmpty()) {
                says.put(column.name(), from);
            }
            if (column.fn().body().size() == 1 && column.fn().body().getFirst() instanceof TypedPropertyAccess same
                    && same.source() instanceof TypedVariable && rows.says.containsKey(same.property())) {
                now.putIfAbsent(same.property(), column.name());
            }
        }
        List<Days> same = named(rows.days, now);
        List<Days> days = workedOut(step, rows.days, says) ? List.of(new Days(FROM, THRU, reads(rows.days))) : same;
        Supplier<TypedSpec> asked = () -> {
            children.set(0, closed(rows));
            return step.withChildren(children);
        };
        if (days == null) {
            return Rows.asked(asked.get(), rows.dated);
        }
        boolean ordered = (rows.sorted != null || step instanceof TypedSort || step instanceof TypedSortBy) && days.equals(same)
                && !(step instanceof TypedExtendWindow || step instanceof TypedExtendAgg);
        List<TypedSpec> its = new ArrayList<>(children);
        its.set(0, rows.rows);
        return new Rows(step.withChildren(its), days, says, rows.dated, ordered ? asked : null);
    }

    /** Whether the rows of {@code step} have a {@code LAKE_FROM} and a {@code LAKE_THRU} that say all that {@code days} do: theirs,
     *  or worked out from them, as the days on which two periods both hold are. */
    private static boolean workedOut(TypedSpec step, List<Days> days, Map<String, Set<Read>> says) {
        return !days.isEmpty() && IngestWords.HOLDS.stream().allMatch(c -> time(step, c) && says.getOrDefault(c, Set.of())
                .containsAll(reads(days)));
    }

    /** {@code days} by the names their columns have {@code now}; null where one has none. */
    private static @Nullable List<Days> named(List<Days> days, Map<String, String> now) {
        List<Days> still = new ArrayList<>();
        for (Days each : days) {
            String from = now.get(each.from());
            String thru = now.get(each.thru());
            if (from == null || thru == null) {
                return null;
            }
            still.add(new Days(from, thru, each.of()));
        }
        return still;
    }

    private boolean worksWithDays(TypedSpec window) {
        Set<String> says = at(window.children().getFirst()).says.keySet();
        return window.children().stream().skip(1).anyMatch(part -> part instanceof TypedOver over
                ? over.partitions().stream().anyMatch(says::contains) || over.sortKeys().stream().anyMatch(key -> says.contains(
                        key.column()))
                : columnsReadBy(part, null).stream().anyMatch(says::contains));
    }

    // ---- a step that puts rows together

    /** Two unions of rows show their days where both do, in the same places. */
    private Rows united(TypedConcatenate both) {
        Rows left = at(both.left());
        Rows right = at(both.right());
        List<String> lefts = columns(both.left());
        List<String> rights = columns(both.right());
        List<Days> days = new ArrayList<>();
        Map<String, Set<Read>> says = new LinkedHashMap<>();
        for (Map.Entry<String, Set<Read>> each : left.says.entrySet()) {
            int at = lefts.indexOf(each.getKey());
            Set<Read> its = at < 0 || at >= rights.size() ? null : right.says.get(rights.get(at));
            if (its != null) {
                says.put(each.getKey(), together(each.getValue(), its));
            }
        }
        for (Days each : left.days) {
            right.days.stream().filter(d -> rights.indexOf(d.from()) == lefts.indexOf(each.from()) && rights.indexOf(d.thru())
                    == lefts.indexOf(each.thru())).forEach(d -> days.add(new Days(each.from(), each.thru(), together(each.of(),
                            d.of()))));
        }
        if (days.size() != left.days.size() || days.size() != right.days.size()) {
            return Rows.asked(both.withChildren(List.of(closed(left), closed(right))), left.dated || right.dated);
        }
        return new Rows(both.withChildren(List.of(left.rows, right.rows)), days, says, left.dated || right.dated, null);
    }

    /** {@code join}, a function's own. A side whose rows it may leave empty is asked before it is joined, so that no row of
     *  the other is lost. A side that it is joined by the days of is given whole, and the date is the other's to ask. */
    private Rows joined(TypedSpec join, String kind, String prefix) {
        List<TypedSpec> children = new ArrayList<>(join.children());
        List<TypedLambda> on = new ArrayList<>();
        for (int i = 2; i < children.size(); i++) {
            children.set(i, closed(children.get(i)));
            if (children.get(i) instanceof TypedLambda condition) {
                on.add(condition);
            }
        }
        Rows left = askedInItsWords(at(children.get(0)), on, 0, kind.equals("INNER") || kind.equals("RIGHT"));
        Rows right = askedInItsWords(at(children.get(1)), on, 1, kind.equals("INNER") || kind.equals("LEFT"));
        List<Days> byLeft = joinedBy(on, 0, left, right);
        List<Days> byRight = joinedBy(on, 1, right, left);
        boolean datedBeside = left.dated && byLeft.isEmpty() || right.dated && byRight.isEmpty()
                || left.days.size() + right.days.size() > byLeft.size() + byRight.size();
        switch (kind) {
            case "LEFT" -> right = before(right, byRight);
            case "RIGHT" -> left = before(left, byLeft);
            case "INNER" -> {
                List<Days> all = new ArrayList<>(byLeft);
                all.addAll(byRight);
                // both joined by their days: those the rows are named for, or else the left's, are the rows' own
                List<Days> own = datedBeside || all.isEmpty() ? List.of() : List.of(all.stream().filter(d -> d.from().equals(
                        FROM) && (byLeft.contains(d) || prefix.isEmpty())).findFirst().orElse(all.getFirst()));
                left = left.without(byLeft.stream().filter(d -> !own.contains(d)).toList());
                right = right.without(byRight.stream().filter(d -> !own.contains(d)).toList());
            }
            default -> {
                left = before(left, byLeft);
                right = before(right, byRight);
            }
        }
        if (left.days.isEmpty() && right.days.isEmpty() && !datedBeside && !(byLeft.isEmpty() && byRight.isEmpty())) {
            refuse(new NotImplementedException(LakehouseFeature.READING_THE_PAST, "'" + of + "' is asked with a business date,"
                    + " and what it is mapped to joins rows by the days they hold on, " + FROM + " and " + THRU + ", to rows that"
                    + " keep none: no row says which day it is of. Join from the rows that have the days, or read them with"
                    + " ->asOf(%latest)"));
        }
        children.set(0, left.rows);
        children.set(1, right.rows);
        TypedSpec its = join.withChildren(children);
        if (IngestReads.asksForNoEnd(its)) {
            found.add(Found.ASKED);
            its = asks.inItsPlace(its);
        }
        List<Days> days = new ArrayList<>(left.days);
        right.days.forEach(d -> days.add(new Days(prefix + d.from(), prefix + d.thru(), d.of())));
        Map<String, Set<Read>> says = new LinkedHashMap<>(left.says);
        right.says.forEach((column, reads) -> says.putIfAbsent(prefix + column, reads));
        return new Rows(its, days, says, left.dated || right.dated, null);
    }

    /** {@code side}, once {@code on} asks {@code asOf(%latest)} or a day of it in its own words, as the rows of a class that
     *  a function joins are asked; {@code filters}: whether a row of the side that {@code on} does not hold for is in none. */
    private Rows askedInItsWords(Rows side, List<TypedLambda> on, int at, boolean filters) {
        return filters && on.stream().anyMatch(condition -> IngestReads.asksForNoEnd(condition, condition.parameters().get(at))
                || theirOwnStands && IngestReads.asksForADay(condition, condition.parameters().get(at)))
                        ? side.without(theirs(side)) : side;
    }

    /** {@code side} as it is joined where the join may leave it empty: asked, but for the days {@code by} it is joined by. */
    private Rows before(Rows side, List<Days> by) {
        Rows rest = side.without(by);
        return Rows.asked(closed(rest), side.dated);
    }

    /** Which days of {@code side} the conditions {@code on} work with, one that any two rows of one day meet beside. */
    private static List<Days> joinedBy(List<TypedLambda> on, int at, Rows side, Rows other) {
        Set<Read> by = new HashSet<>();
        for (TypedLambda condition : on) {
            String its = condition.parameters().get(at);
            String others = condition.parameters().get(1 - at);
            for (TypedSpec each : IngestReads.eachOf(condition)) {
                if (!meet(each, its, side, others, other) && !meet(each, others, other, its, side)) {
                    columnsReadBy(each, its).forEach(column -> by.addAll(side.says.getOrDefault(column, Set.of())));
                }
            }
        }
        return side.days.stream().filter(d -> d.areOf(by)).toList();
    }

    /** Whether {@code condition} asks that a period of {@code a} starts before one of {@code b} ends, which two that hold on
     *  one day do. */
    private static boolean meet(TypedSpec condition, String a, Rows ofA, String b, Rows ofB) {
        if (!(condition instanceof TypedNativeCall call) || call.args().size() != 2) {
            return false;
        }
        FunctionId asks = call.callee().id();
        boolean before = Pure.AT_BOOLEAN_LESS_THAN.contains(asks) || Pure.AT_BOOLEAN_LESS_THAN_EQUAL.contains(asks);
        boolean after = Pure.AT_BOOLEAN_GREATER_THAN.contains(asks) || Pure.AT_BOOLEAN_GREATER_THAN_EQUAL.contains(asks);
        TypedSpec start = call.args().get(before ? 0 : 1);
        TypedSpec end = call.args().get(before ? 1 : 0);
        return (before || after) && ofA.days.stream().anyMatch(d -> isColumn(start, a, d.from()))
                && ofB.days.stream().anyMatch(d -> isColumn(end, b, d.thru()));
    }

    // ---- columns

    private static boolean isColumn(TypedSpec n, String row, String column) {
        return n instanceof TypedPropertyAccess access && access.property().equals(column)
                && access.source() instanceof TypedVariable variable && variable.name().equals(row);
    }

    /** The columns {@code n} reads: of the row {@code row}, or of any where that is null. */
    private static Set<String> columnsReadBy(TypedSpec n, @Nullable String row) {
        Set<String> read = new HashSet<>();
        n.eachNode(each -> {
            if (each instanceof TypedPropertyAccess access && (row == null || access.source() instanceof TypedVariable variable
                    && variable.name().equals(row))) {
                read.add(access.property());
            }
        });
        return read;
    }

    private static List<String> columns(TypedSpec rows) {
        Type.RelationType row = Type.relationSchema(rows.info().type());
        return row == null ? List.of() : row.columns().stream().map(Type.Column::name).toList();
    }

    private static @Nullable Type type(TypedSpec rows, String column) {
        Type.RelationType row = Type.relationSchema(rows.info().type());
        return row == null ? null : row.columns().stream().filter(c -> c.name().equals(column)).map(Type.Column::type)
                .findFirst().orElse(null);
    }

    private static boolean time(TypedSpec rows, String column) {
        return type(rows, column) == Type.Primitive.DATE_TIME;
    }

    private static Set<Read> reads(Collection<Days> days) {
        Set<Read> all = new HashSet<>();
        days.forEach(d -> all.addAll(d.of()));
        return all;
    }

    private static Set<Read> together(Set<Read> a, Set<Read> b) {
        Set<Read> all = new HashSet<>(a);
        all.addAll(b);
        return all;
    }
}
