// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler.spec;

import com.legend.base.Nullable;
import com.legend.builtin.Pure;
import com.legend.compiler.element.ModelContext;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedAggCol;
import com.legend.compiler.spec.typed.TypedAggregate;
import com.legend.compiler.spec.typed.TypedAsOfJoin;
import com.legend.compiler.spec.typed.TypedCast;
import com.legend.compiler.spec.typed.TypedCollection;
import com.legend.compiler.spec.typed.TypedConcatenate;
import com.legend.compiler.spec.typed.TypedDeployedRead;
import com.legend.compiler.spec.typed.TypedDistinct;
import com.legend.compiler.spec.typed.TypedDrop;
import com.legend.compiler.spec.typed.TypedExtend;
import com.legend.compiler.spec.typed.TypedExtendAgg;
import com.legend.compiler.spec.typed.TypedExtendWindow;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedFlatten;
import com.legend.compiler.spec.typed.TypedFrom;
import com.legend.compiler.spec.typed.TypedGroupBy;
import com.legend.compiler.spec.typed.TypedIf;
import com.legend.compiler.spec.typed.TypedJoin;
import com.legend.compiler.spec.typed.TypedJoinSlot;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedLimit;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedNavigate;
import com.legend.compiler.spec.typed.TypedOver;
import com.legend.compiler.spec.typed.TypedPivot;
import com.legend.compiler.spec.typed.TypedProject;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedRename;
import com.legend.compiler.spec.typed.TypedRunTimeComparison;
import com.legend.compiler.spec.typed.TypedSelect;
import com.legend.compiler.spec.typed.TypedSlice;
import com.legend.compiler.spec.typed.TypedSort;
import com.legend.compiler.spec.typed.TypedSortBy;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedTableReference;
import com.legend.compiler.spec.typed.TypedVariable;
import com.legend.compiler.spec.typed.TypedViewRelation;
import com.legend.error.LakehouseFeature;
import com.legend.error.NotImplementedException;
import com.legend.model.DatabaseDefinition;
import com.legend.protocol.IngestWords;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * Where the business date of a class is asked of the rows it is read from
 * (docs/designs/2026-12-29-data-products-are-the-public-interface.md; register: lakehouse-dated-classes). One rule:
 *
 * <ol>
 * <li>Each dataset and each data product that keeps business dates is asked at the place it is read. A place is where it
 * stands among the steps: the same rows read twice are two.
 * <li>But a step that puts rows together or beside one another (a window, a group, a limit) and works with the days of one is
 * given every period of that one, and the date is asked of what the step leaves. Every other is asked beneath it.
 * <li>A place whose days a join compares with the rows of the other side is not asked: those rows say which of its rows.
 * <li>What does not follow from these is refused.
 * </ol>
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

    /** One place that rows with business dates are read at. Two are never equal, though they read the same. */
    private static final class Place {
    }

    /**
     * How the rows of a place stand among those of a step. {@code from}, {@code thru}: the columns that say from when and until
     * when a row holds, by which the date may still be asked; none where it can be asked beneath alone. {@code asked}: whether
     * {@code asOf(%latest)} has asked it for the date already. {@code undecided}: why it is not known where it is asked.
     */
    private record Stands(Set<String> from, Set<String> thru, boolean asked, @Nullable NotImplementedException undecided) {
        Stands beneathAlone() {
            return new Stands(Set.of(), Set.of(), asked, undecided);
        }

        boolean above() {
            return !from.isEmpty() && !thru.isEmpty();
        }

        Stands undecided(NotImplementedException why) {
            return new Stands(from, thru, asked, undecided == null ? why : undecided);
        }

        boolean byTheirNames() {
            return from.contains(FROM) && thru.contains(THRU);
        }
    }

    /**
     * Rows of a step. {@code made}: the step, with the date asked of the places it is given and the others left as they are;
     * {@code places}: those beneath it that the date is asked of; {@code says}: the places whose days a column is worked out
     * from; {@code order}: those whose days the rows are in the order of; {@code dated}: whether anything beneath keeps business
     * dates.
     */
    private record Rows(Function<Set<Place>, TypedSpec> made, Map<Place, Stands> places, Map<String, Set<Place>> says,
            Set<Place> order, boolean dated) {

        static Rows plain(TypedSpec rows, boolean dated) {
            return new Rows(ask -> rows, Map.of(), Map.of(), Set.of(), dated);
        }

        Set<Place> open() {
            return those(p -> !Objects.requireNonNull(places.get(p)).asked());
        }

        Set<Place> those(Predicate<Place> which) {
            Set<Place> all = new LinkedHashSet<>();
            places.keySet().stream().filter(which).forEach(all::add);
            return all;
        }

        /** The places of {@code of}, {@code each} made of how one stands. */
        Rows with(Collection<Place> of, UnaryOperator<Stands> each) {
            Map<Place, Stands> all = new LinkedHashMap<>(places);
            of.forEach(p -> all.computeIfPresent(p, (its, stands) -> each.apply(stands)));
            return new Rows(made, all, says, order, dated);
        }

        /** These, with no date to ask of {@code gone}, whose days are those of {@code others} now. */
        Rows without(Collection<Place> gone, Collection<Place> others) {
            Map<Place, Stands> left = new LinkedHashMap<>(places);
            left.keySet().removeAll(gone);
            Map<String, Set<Place>> now = new LinkedHashMap<>();
            says.forEach((column, of) -> {
                Set<Place> its = of.stream().anyMatch(gone::contains) ? together(minus(of, gone), others) : of;
                if (!its.isEmpty()) {
                    now.put(column, its);
                }
            });
            return new Rows(made, left, now, order.stream().anyMatch(gone::contains) ? together(minus(order, gone), others) : order,
                    dated);
        }

        Rows made(Function<Set<Place>, TypedSpec> by) {
            return new Rows(by, places, says, order, dated);
        }
    }

    private static final String FROM = IngestWords.LAKE_FROM;
    private static final String THRU = IngestWords.LAKE_THRU;

    private final ModelContext model;
    private final String of;
    private final Asks asks;
    /** Whether a day that the rows are asked for in the mapping's own words stands. */
    private final boolean theirOwnStands;
    private final Map<TypedSpec, Boolean> reads = new IdentityHashMap<>();

    private BusinessDay(ModelContext model, String of, Asks asks, boolean theirOwnStands) {
        this.model = model;
        this.of = of;
        this.asks = asks;
        this.theirOwnStands = theirOwnStands;
    }

    /** {@code rows}, those of {@code of}, asked for the date; {@code ofEachRow}: a date that is each row's own, asked of the days
     *  the rows show. A read that the mapping asks for a day it writes itself keeps that day beside others; where nothing else
     *  keeps business dates, the date is asked of it too. */
    static TypedSpec asked(ModelContext model, TypedSpec rows, String of, Asks asks, boolean ofEachRow) {
        Rows all = walked(model, List.of(rows), of, asks).getFirst();
        all.places.values().stream().filter(stands -> !stands.asked() && stands.undecided() != null).findFirst().ifPresent(stands -> {
            throw Objects.requireNonNull(stands.undecided());
        });
        return ofEachRow ? asks.ofRows(all.made.apply(Set.of()), FROM, THRU) : all.made.apply(all.open());
    }

    /** What the rows of {@code body}, an access point's query on the tables it reads, say of the days they hold on. */
    static Shown shown(ModelContext model, List<TypedSpec> body) {
        List<Rows> all = walked(model, body, "", AS_THEY_ARE);
        Rows answer = all.getLast();
        TypedSpec rows = body.getLast();
        List<String> days = new ArrayList<>(answer.says.keySet());
        if (all.stream().allMatch(each -> each.open().isEmpty())) {
            return new Shown(TypedDeployedRead.Periods.ONE_DAY, answer.places.values().stream().anyMatch(Stands::byTheirNames) ? days
                    : List.of());
        }
        boolean shown = all.stream().allMatch(each -> each == answer || each.open().isEmpty()) && time(rows, FROM) && time(rows, THRU)
                && answer.open().stream().map(answer.places::get).allMatch(its -> its.byTheirNames() && its.undecided() == null);
        return new Shown(shown ? TypedDeployedRead.Periods.SHOWN : TypedDeployedRead.Periods.HIDDEN, shown ? days : List.of());
    }

    /** {@code days}: the columns that say a day of a row, where the rows show {@code LAKE_FROM} and {@code LAKE_THRU}. */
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

    private static List<Rows> walked(ModelContext model, List<TypedSpec> all, String of, Asks asks) {
        List<Rows> met = all.stream().map(new BusinessDay(model, of, asks, true)::at).toList();
        return DatedReads.asksOneDay(all) || met.stream().anyMatch(each -> !each.open().isEmpty()) || met.stream().noneMatch(Rows::dated) ? met
                : all.stream().map(new BusinessDay(model, of, asks, false)::at).toList();
    }

    private NotImplementedException refusal(String why) {
        return new NotImplementedException(LakehouseFeature.READING_THE_PAST, "'" + of + "' is asked with a business date, and what"
                + " it is mapped to " + why);
    }

    // ---- the walk, from the reads up

    private Rows at(TypedSpec n) {
        if (!reads(n)) {
            return Rows.plain(n, false);
        }
        return switch (n) {
            case TypedTableReference table -> read(table);
            case TypedDeployedRead product -> read(product);
            case TypedFilter filter when filter.stamp() == TypedFilter.Stamp.HOLDS -> askedForADay(filter);
            // what a mapping joins to its rows has dates of its own
            case TypedJoin join when !join.userCondition() -> eachRow(join, List.of(at(join.left())));
            case TypedJoinSlot slot -> eachRow(slot, List.of(at(slot.children().getFirst())));
            case TypedNavigate step -> eachRow(step, List.of(at(step.children().getFirst())));
            case TypedJoin join -> joined(join, join.kind().value(), it -> join.prefix().orElse("") + it);
            case TypedAsOfJoin join -> joined(join, "LEFT", it -> type(join.left(), it) == null ? it : join.prefix().orElse("") + it);
            case TypedConcatenate both -> united(both);
            case TypedFilter step -> filtered(step);
            case TypedSelect step -> eachRow(step);
            case TypedDistinct step -> eachRow(step);
            case TypedRename step -> eachRow(step);
            case TypedProject step -> eachRow(step);
            case TypedExtend step -> eachRow(step);
            case TypedSort step -> eachRow(step);
            case TypedSortBy step -> eachRow(step);
            case TypedFrom step -> eachRow(step);
            case TypedViewRelation step -> eachRow(step);
            case TypedCast step -> eachRow(step);
            case TypedFlatten step -> eachRow(step);
            default -> across(n);
        };
    }

    /** Whether any rows are read beneath {@code n}. */
    private boolean reads(TypedSpec n) {
        Boolean known = reads.get(n);
        if (known == null) {
            known = n instanceof TypedTableReference || n instanceof TypedDeployedRead || n.children().stream().anyMatch(this::reads);
            reads.put(n, known);
        }
        return known;
    }

    private Rows read(TypedTableReference table) {
        DatabaseDefinition.TableDefinition.Milestoning kept = DatedReads.dates(model, table).orElse(null);
        if (kept == null || kept.batches() == null) {
            return Rows.plain(asks.ofATable(table), false);
        }
        return kept.business() == null ? Rows.plain(table, false) : shown(table, false, IngestReads.daysOf(model, table));
    }

    private Rows read(TypedDeployedRead product) {
        if (product.asked() == TypedDeployedRead.Asked.KNOWN_AND_DAY) {
            return theirOwnStands ? Rows.plain(product, true) : undecided(product, DatedReads.ofADayAlready(product));
        }
        TypedSpec its = product;
        if (product.asksOneDay()) {
            its = asks.inItsPlace(product);
        }
        return switch (product.periods()) {
            case NONE -> Rows.plain(its, false);
            case ONE_DAY -> product.asksOneDay() && product.days().contains(FROM) ? shown(its, true, product.days())
                    : Rows.plain(its, true);
            case SHOWN -> shown(its, false, product.days());
            case HIDDEN -> undecided(its, DatedReads.showsNoDays(of, product));
        };
    }

    /** {@code read}, one place whose rows say their days by the two columns and by {@code also}; {@code asked}: for the date
     *  already. */
    private Rows shown(TypedSpec read, boolean asked, Collection<String> also) {
        Place it = new Place();
        Map<String, Set<Place>> says = new LinkedHashMap<>();
        IngestWords.HOLDS.forEach(column -> says.put(column, Set.of(it)));
        also.stream().filter(column -> type(read, column) != null).forEach(column -> says.put(column, Set.of(it)));
        return new Rows(ask -> ask.contains(it) ? asks.ofRows(read, FROM, THRU) : read, Map.of(it, new Stands(Set.of(FROM), Set.of(
                THRU), asked, null)), says, Set.of(), true);
    }

    private static Rows undecided(TypedSpec read, NotImplementedException why) {
        return new Rows(ask -> read, Map.of(new Place(), new Stands(Set.of(), Set.of(), false, why)), Map.of(), Set.of(), true);
    }

    /** {@code filter}, which asks for a day in the mapping's own words: {@code %latest} is the date, and a day that is written
     *  stays, where another place is asked for the date. */
    private Rows askedForADay(TypedFilter filter) {
        Rows rows = eachRow(filter);
        Set<Place> its = rows.those(p -> IngestWords.HOLDS.stream().allMatch(c -> rows.says.getOrDefault(c, Set.of()).contains(p)));
        if (IngestReads.asksForNoEnd(filter)) {
            return rows.with(its, stands -> new Stands(stands.from(), stands.thru(), true, null)).made(ask -> asks.inItsPlace(rows.made
                    .apply(ask)));
        }
        if (its.isEmpty()) {
            return rows.with(rows.open(), stands -> stands.undecided(refusal("reads a class for a day, by days that it calls"
                    + " otherwise than " + FROM + " and " + THRU + ": leave them their names there")));
        }
        return theirOwnStands ? rows.without(its, Set.of()) : rows;
    }

    // ---- a step that gives each row by itself

    private Rows eachRow(TypedSpec step) {
        return eachRow(step, step.children().stream().map(this::at).toList());
    }

    /** {@code step}, whose rows are each made of one of its first child's; {@code parts}: its children that are walked. */
    private Rows eachRow(TypedSpec step, List<Rows> parts) {
        Rows rows = parts.getFirst();
        List<Column> columns = columns(step);
        Map<Place, Stands> places = new LinkedHashMap<>(rows.places);
        places.replaceAll((place, stands) -> named(place, stands, columns, rows));
        parts.subList(1, parts.size()).forEach(part -> part.places.forEach((place, stands) -> places.put(place, stands.beneathAlone())));
        Set<Place> order = switch (step) {
            case TypedSort sort -> saying(rows.says, sort.keys().stream().map(TypedSort.TypedSortKey::column).toList());
            case TypedSortBy sort -> saying(rows.says, readBy(sort.key(), null));
            default -> rows.order;
        };
        return new Rows(ask -> with(step, parts, ask), places, says(columns, rows.says), order, parts.stream().anyMatch(Rows::dated));
    }

    /** {@code filter}, which a query of another row's may be: whose day is asked where it compares the days of its rows with that
     *  row is not known. */
    private Rows filtered(TypedFilter filter) {
        Rows rows = eachRow(filter);
        String row = filter.predicate().parameters().getFirst();
        Set<Place> compared = new LinkedHashSet<>();
        for (TypedSpec each : IngestReads.eachOf(filter.predicate())) {
            if (each.anyNode(n -> n instanceof TypedPropertyAccess access && access.source() instanceof TypedVariable of && !of.name().equals(
                    row))) {
                compared.addAll(saying(rows.says, readBy(each, row)));
            }
        }
        compared.retainAll(rows.open());
        return rows.with(compared, this::unsaid);
    }

    private static TypedSpec with(TypedSpec step, List<Rows> parts, Set<Place> ask) {
        List<TypedSpec> children = new ArrayList<>(step.children());
        boolean same = true;
        for (int i = 0; i < parts.size(); i++) {
            TypedSpec its = parts.get(i).made.apply(ask);
            same &= its == children.set(i, its);
        }
        return same ? step : step.withChildren(children);
    }

    // ---- a step that puts rows together, or beside one another

    /** {@code step}: a place whose days it works with is given whole, and asked after it; the others are asked beneath it. */
    private Rows across(TypedSpec step) {
        List<Rows> parts = step.children().stream().map(this::at).toList();
        List<Column> columns = columns(step);
        Set<String> read = readBy(step);
        Map<Place, Stands> places = new LinkedHashMap<>();
        Map<String, Set<Place>> says = new LinkedHashMap<>();
        Set<Place> whole = new LinkedHashSet<>();
        Set<Place> order = new LinkedHashSet<>();
        for (Rows part : parts) {
            Set<Place> worked = together(saying(part.says, read), ordersItself(step) ? Set.of() : part.order);
            part.places.forEach((place, stands) -> {
                Stands after = named(place, stands, columns, part);
                if (stands.asked()) {
                    places.put(place, after);
                } else if (!worked.contains(place)) {
                    places.put(place, stands.beneathAlone());
                } else if (stands.above() && after.above()) {
                    whole.add(place);
                    places.put(place, after);
                } else {
                    places.put(place, after.undecided(refusal("works with the days its rows hold on (" + FROM + ", " + THRU + ", or"
                            + " what is worked out from them) " + (stands.above() ? "in a step that leaves out those two, so that no"
                                    + " day is left to ask: keep them through it" : "after a step that ranks, sums, limits or joins the"
                                            + " rows of several days, or leaves out those two: do it before that step"))));
                }
            });
            says(columns, part.says).forEach((column, of) -> says.merge(column, of, BusinessDay::together));
            order.addAll(step instanceof TypedLimit || step instanceof TypedDrop || step instanceof TypedSlice ? part.order : Set.of());
        }
        return new Rows(ask -> {
            TypedSpec rows = with(step, parts, minus(ask, whole));
            Map<String, String> by = new LinkedHashMap<>();
            whole.stream().filter(ask::contains).map(places::get).forEach(stands -> by.put(stands.from().iterator().next(), stands.thru()
                    .iterator().next()));
            for (Map.Entry<String, String> each : by.entrySet()) {
                rows = asks.ofRows(rows, each.getKey(), each.getValue());
            }
            return rows;
        }, places, says, order, parts.stream().anyMatch(Rows::dated));
    }

    /** Whether {@code step} gives the same whatever order its rows come in. */
    private static boolean ordersItself(TypedSpec step) {
        return step instanceof TypedExtendWindow || step instanceof TypedExtendAgg || step instanceof TypedGroupBy
                || step instanceof TypedAggregate || step instanceof TypedPivot;
    }

    /** Two unions of rows are asked together by the columns that say when a row holds in both. */
    private Rows united(TypedConcatenate both) {
        Rows left = at(both.left());
        Rows right = at(both.right());
        List<String> lefts = names(both.left());
        List<String> rights = names(both.right());
        Map<Place, Stands> places = new LinkedHashMap<>();
        left.places.forEach((place, stands) -> places.put(place, inBoth(stands, lefts, right, rights, lefts)));
        right.places.forEach((place, stands) -> places.put(place, inBoth(stands, rights, left, lefts, lefts)));
        Map<String, Set<Place>> says = new LinkedHashMap<>(left.says);
        right.says.forEach((column, of) -> says.merge(lefts.get(rights.indexOf(column)), of, BusinessDay::together));
        return new Rows(ask -> with(both, List.of(left, right), ask), places, says, Set.of(), left.dated || right.dated);
    }

    /** {@code stands}, of rows with the columns {@code its}, by those columns that say as much of {@code other}'s rows; each as
     *  {@code named} names it. */
    private static Stands inBoth(Stands stands, List<String> its, Rows other, List<String> others, List<String> named) {
        Function<Function<Stands, Set<String>>, Set<String>> both = of -> {
            Set<String> all = new LinkedHashSet<>();
            of.apply(stands).stream().map(its::indexOf).filter(i -> other.places.values().stream().anyMatch(o -> of.apply(o).contains(
                    others.get(i)))).forEach(i -> all.add(named.get(i)));
            return all;
        };
        return new Stands(both.apply(Stands::from), both.apply(Stands::thru), stands.asked(), stands.undecided());
    }

    // ---- a join

    /** {@code join}, a function's own; {@code named}: what a column of the right is called in it. */
    private Rows joined(TypedSpec join, String kind, UnaryOperator<String> named) {
        List<Rows> parts = join.children().stream().map(this::at).toList();
        Rows left = parts.get(0);
        Rows right = parts.get(1);
        Set<Place> unclear = new LinkedHashSet<>();
        Set<Place> compared = compared(join, left, right, unclear);
        boolean keepsLeft = kind.equals("INNER") || kind.equals("LEFT");
        boolean keepsRight = kind.equals("INNER") || kind.equals("RIGHT");
        Map<Place, Stands> places = new LinkedHashMap<>();
        left.places.forEach((place, stands) -> places.put(place, keepsLeft ? stands : stands.beneathAlone()));
        right.places.forEach((place, stands) -> places.put(place, !keepsRight ? stands.beneathAlone() : new Stands(named(stands.from(),
                named), named(stands.thru(), named), stands.asked(), stands.undecided())));
        parts.subList(2, parts.size()).forEach(part -> part.places.forEach((place, stands) -> places.put(place, stands.beneathAlone())));
        Map<String, Set<Place>> says = new LinkedHashMap<>(left.says);
        right.says.forEach((column, of) -> says.putIfAbsent(named.apply(column), of));
        Rows rows = new Rows(ask -> with(join, parts, ask), places, says, Set.of(), parts.stream().anyMatch(Rows::dated)).with(unclear,
                this::unsaid);
        return compared.isEmpty() ? rows : saidByTheOther(rows, kind, compared, left, right);
    }

    /** {@code rows}, of a join that compares the days of {@code compared} with the rows of the other side: those are not asked,
     *  since the others say which of their rows. Where each side says the other's, the days that keep their names are asked. */
    private Rows saidByTheOther(Rows rows, String kind, Set<Place> compared, Rows left, Rows right) {
        Set<Place> lefts = minus(compared, right.places.keySet());
        Set<Place> rights = minus(compared, left.places.keySet());
        boolean ofTheRight = switch (kind) {
            case "LEFT" -> true;
            case "RIGHT" -> false;
            default -> lefts.isEmpty() || !rights.isEmpty() && named(lefts, rows) && !named(rights, rows);
        };
        Set<Place> said = ofTheRight ? rights : lefts;
        Set<Place> others = ofTheRight ? lefts : rights;
        if (said.isEmpty()) {
            return rows;
        }
        if (kind.equals("INNER") ? !others.isEmpty() && (named(said, rows) || !named(others, rows)) : !kind.equals("LEFT") && !kind
                .equals("RIGHT")) {
            return rows.with(compared, this::unsaid);
        }
        Rows other = ofTheRight ? left : right;
        if (other.dated) {
            return rows.without(said, others.isEmpty() ? other.open() : others);
        }
        return kind.equals("INNER") ? rows : rows.with(said, stands -> stands.undecided(refusal("joins rows by the days they hold on, "
                + FROM + " and " + THRU + ", to rows that keep none: no row says which day it is of. Join from the rows that have the"
                + " days, or read them with ->asOf(%latest)")));
    }

    private Stands unsaid(Stands stands) {
        return stands.undecided(refusal("joins rows by the days they hold on, and does not say whose day is asked: join with"
                + " JoinKind.LEFT from the rows that are asked for it, by comparing a column of each, or leave their days the names "
                + FROM + " and " + THRU + " and give the others' another"));
    }

    private static boolean named(Set<Place> any, Rows rows) {
        return any.stream().map(rows.places::get).anyMatch(Stands::byTheirNames);
    }

    /** The places still to be asked whose days a condition of {@code join} compares with the other row, but for one that any two
     *  rows of one day meet; {@code unclear}: those whose days it reads together with the other row otherwise. */
    private static Set<Place> compared(TypedSpec join, Rows left, Rows right, Set<Place> unclear) {
        Set<Place> all = new LinkedHashSet<>();
        for (TypedSpec part : join.children().subList(2, join.children().size())) {
            if (part instanceof TypedLambda condition) {
                String a = condition.parameters().get(0);
                String b = condition.parameters().get(1);
                for (TypedSpec each : IngestReads.eachOf(condition)) {
                    Set<String> ofLeft = readBy(each, a);
                    Set<String> ofRight = readBy(each, b);
                    if (!ofLeft.isEmpty() && !ofRight.isEmpty() && !meet(each, a, left, b, right) && !meet(each, b, right, a, left)) {
                        Set<Place> its = together(saying(left.says, ofLeft), saying(right.says, ofRight));
                        TypedNativeCall comparison = comparison(each);
                        boolean oneOfEach = comparison != null && comparison.args().stream().allMatch(arg -> readBy(arg, a).isEmpty()
                                != readBy(arg, b).isEmpty());
                        (oneOfEach ? all : unclear).addAll(its);
                    }
                }
            }
        }
        all.retainAll(together(left.open(), right.open()));
        return all;
    }

    /** Whether {@code condition} asks that a period of {@code a} starts before one of {@code b} ends, which two that hold on
     *  one day do. */
    private static boolean meet(TypedSpec condition, String a, Rows ofA, String b, Rows ofB) {
        TypedNativeCall call = comparison(condition);
        if (call == null || !isBefore(call) && !isAfter(call)) {
            return false;
        }
        String start = column(call.args().get(isBefore(call) ? 0 : 1), a);
        String end = column(call.args().get(isBefore(call) ? 1 : 0), b);
        return ofA.places.values().stream().anyMatch(s -> s.from().contains(start)) && ofB.places.values().stream().anyMatch(s -> s
                .thru().contains(end));
    }

    /** {@code n}, a call on two values; null where it is no such thing. */
    private static @Nullable TypedNativeCall comparison(TypedSpec n) {
        return n instanceof TypedRunTimeComparison ofTypes ? comparison(ofTypes.comparison()) : n instanceof TypedNativeCall call
                && call.args().size() == 2 ? call : null;
    }

    private static boolean isBefore(TypedNativeCall call) {
        return Pure.AT_BOOLEAN_LESS_THAN.contains(call.callee().id()) || Pure.AT_BOOLEAN_LESS_THAN_EQUAL.contains(call.callee().id());
    }

    private static boolean isAfter(TypedNativeCall call) {
        return Pure.AT_BOOLEAN_GREATER_THAN.contains(call.callee().id()) || Pure.AT_BOOLEAN_GREATER_THAN_EQUAL.contains(call.callee()
                .id());
    }

    // ---- columns

    /** A column that a step gives: {@code same}, the one of its rows that it is; or {@code by}, what it is worked out by, from the
     *  columns {@code from}. */
    private record Column(String name, @Nullable String same, @Nullable TypedLambda by, Set<String> from) {
        static Column of(String name, TypedLambda by) {
            String same = by.body().size() == 1 ? column(by.body().getFirst(), by.parameters().getFirst()) : "";
            return new Column(name, same.isEmpty() ? null : same, by, readBy(by, null));
        }
    }

    private static List<Column> columns(TypedSpec step) {
        List<Column> all = new ArrayList<>();
        switch (step) {
            case TypedRename rename -> names(rename.children().getFirst()).forEach(column -> all.add(same(rename.renames().stream().filter(
                    r -> r.from().equals(column)).map(TypedRename.ColRename::to).findFirst().orElse(column), column)));
            case TypedProject project -> project.columns().forEach(column -> all.add(Column.of(column.name(), column.fn())));
            case TypedGroupBy group -> {
                group.keys().forEach(key -> all.add(key.fn().map(fn -> Column.of(key.column(), fn)).orElseGet(() -> same(key.column(),
                        key.column()))));
                group.aggs().forEach(agg -> all.add(workedOut(agg)));
            }
            case TypedAggregate one -> one.aggs().forEach(agg -> all.add(workedOut(agg)));
            default -> {
                Map<String, Column> added = new LinkedHashMap<>();
                if (step instanceof TypedExtend extend) {
                    extend.columns().forEach(column -> added.put(column.name(), Column.of(column.name(), column.fn())));
                } else if (step instanceof TypedExtendWindow window) {
                    window.columns().forEach(column -> added.put(column.name(), workedOut(column.name(), readBy(column.fn(), null))));
                    window.aggs().forEach(agg -> added.put(agg.name(), workedOut(agg)));
                } else if (step instanceof TypedExtendAgg window) {
                    window.aggs().forEach(agg -> added.put(agg.name(), workedOut(agg)));
                }
                List<String> before = step.children().stream().flatMap(child -> names(child).stream()).toList();
                names(step).stream().filter(column -> !added.containsKey(column)).forEach(column -> all.add(before.contains(column)
                        ? same(column, column) : workedOut(column, readBy(step))));
                all.addAll(added.values());
            }
        }
        return all;
    }

    private static Column same(String name, String column) {
        return new Column(name, column, null, Set.of(column));
    }

    private static Column workedOut(String name, Set<String> from) {
        return new Column(name, null, null, from);
    }

    private static Column workedOut(TypedAggCol agg) {
        Set<String> from = readBy(agg.map(), null);
        agg.order().forEach(key -> from.addAll(readBy(key.key(), null)));
        return workedOut(agg.name(), from);
    }

    /** Every column that {@code step} reads of its rows, but those it keeps as they are. */
    private static Set<String> readBy(TypedSpec step) {
        Set<String> all = new LinkedHashSet<>();
        step.children().stream().filter(part -> names(part).isEmpty()).forEach(part -> all.addAll(readBy(part, null)));
        switch (step) {
            case TypedGroupBy group -> group.keys().stream().filter(key -> key.fn().isEmpty()).forEach(key -> all.add(key.column()));
            case TypedPivot pivot -> all.addAll(pivot.pivotColumns());
            default -> step.children().stream().filter(TypedOver.class::isInstance).map(TypedOver.class::cast).forEach(over -> {
                all.addAll(over.partitions());
                over.sortKeys().forEach(key -> all.add(key.column()));
            });
        }
        return all;
    }

    /** The columns {@code n} reads: of the row {@code row}, or of any where that is null. */
    private static Set<String> readBy(TypedSpec n, @Nullable String row) {
        Set<String> read = new LinkedHashSet<>();
        n.eachNode(each -> {
            if (each instanceof TypedPropertyAccess access && (row == null || !column(access, row).isEmpty())) {
                read.add(access.property());
            }
        });
        return read;
    }

    /** The column of {@code row} that {@code n} is; none, where it is no such thing. */
    private static String column(TypedSpec n, String row) {
        return n instanceof TypedPropertyAccess access && access.source() instanceof TypedVariable variable && variable.name().equals(
                row) ? access.property() : "";
    }

    private static Map<String, Set<Place>> says(List<Column> columns, Map<String, Set<Place>> says) {
        Map<String, Set<Place>> now = new LinkedHashMap<>();
        for (Column column : columns) {
            Set<Place> of = saying(says, column.from());
            if (!of.isEmpty()) {
                now.put(column.name(), of);
            }
        }
        return now;
    }

    private static Set<Place> saying(Map<String, Set<Place>> says, Collection<String> columns) {
        Set<Place> all = new LinkedHashSet<>();
        columns.forEach(column -> all.addAll(says.getOrDefault(column, Set.of())));
        return all;
    }

    /** How {@code place} of {@code rows} stands once a step gives {@code columns}. */
    private static Stands named(Place place, Stands stands, List<Column> columns, Rows rows) {
        Set<String> from = new LinkedHashSet<>();
        Set<String> thru = new LinkedHashSet<>();
        for (Column column : columns) {
            if (column.same() != null ? stands.from().contains(column.same()) : bounds(column, rows, Stands::from, true).contains(place)) {
                from.add(column.name());
            }
            if (column.same() != null ? stands.thru().contains(column.same()) : bounds(column, rows, Stands::thru, false).contains(place)) {
                thru.add(column.name());
            }
        }
        return new Stands(from, thru, stands.asked(), stands.undecided());
    }

    /** The places whose starts {@code column} is the last of, or whose ends it is the first of: the days on which they all hold
     *  are asked of it as of each. None, where it is worked out otherwise. */
    private static Set<Place> bounds(Column column, Rows rows, Function<Stands, Set<String>> of, boolean last) {
        TypedLambda by = column.by();
        Set<Place> all = by == null || by.body().size() != 1 ? null : bounds(by.body().getFirst(), by.parameters().getFirst(), rows, of,
                last);
        return all == null ? Set.of() : all;
    }

    private static @Nullable Set<Place> bounds(TypedSpec n, String row, Rows rows, Function<Stands, Set<String>> of, boolean last) {
        List<TypedSpec> among = switch (n) {
            case TypedNativeCall call when (last ? Pure.AT_DATE_MAX : Pure.AT_DATE_MIN).contains(call.callee().id()) -> call.args().getFirst()
                    instanceof TypedCollection list ? list.elements() : call.args();
            case TypedIf either when comparison(either.condition()) instanceof TypedNativeCall call && (isBefore(call) || isAfter(call))
                    && either.elseBranch().isPresent() -> {
                TypedSpec then = value(either.thenBranch());
                TypedSpec other = value(either.elseBranch().get());
                int later = isAfter(call) ? 0 : 1;
                yield then.equals(call.args().get(last ? later : 1 - later)) && other.equals(call.args().get(last ? 1 - later : later))
                        ? List.of(then, other) : List.of();
            }
            default -> List.of();
        };
        Set<Place> all = new LinkedHashSet<>();
        if (among.isEmpty()) {
            String column = column(n, row);
            rows.places.forEach((place, stands) -> {
                if (of.apply(stands).contains(column)) {
                    all.add(place);
                }
            });
        }
        for (TypedSpec each : among) {
            Set<Place> its = bounds(each, row, rows, of, last);
            if (its == null) {
                return null;
            }
            all.addAll(its);
        }
        return all.isEmpty() ? null : all;
    }

    private static TypedSpec value(TypedSpec branch) {
        return branch instanceof TypedLambda thunk && thunk.parameters().isEmpty() && thunk.body().size() == 1 ? thunk.body().getFirst()
                : branch;
    }

    private static Set<String> named(Set<String> columns, UnaryOperator<String> now) {
        Set<String> all = new LinkedHashSet<>();
        columns.forEach(column -> all.add(now.apply(column)));
        return all;
    }

    private static List<String> names(TypedSpec rows) {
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

    private static Set<Place> together(Collection<Place> a, Collection<Place> b) {
        Set<Place> all = new LinkedHashSet<>(a);
        all.addAll(b);
        return all;
    }

    private static Set<Place> minus(Collection<Place> a, Collection<Place> b) {
        Set<Place> left = new LinkedHashSet<>(a);
        left.removeAll(b);
        return left;
    }
}
