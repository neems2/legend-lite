// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler.spec;

import com.legend.base.Nullable;
import com.legend.builtin.Pure;
import com.legend.compiler.element.ModelContext;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedAggCol;
import com.legend.compiler.spec.typed.TypedAggregate;
import com.legend.compiler.spec.typed.TypedAsItStood;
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
import com.legend.compiler.spec.typed.TypedLet;
import com.legend.compiler.spec.typed.TypedLimit;
import com.legend.compiler.spec.typed.TypedMap;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedNavigate;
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
import com.legend.model.FunctionId;
import com.legend.protocol.IngestWords;
import com.legend.protocol.spec.DataProductAccessor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Where the business date of a class is asked of the rows it is read from, by the rule of
 * docs/designs/2026-12-29-data-products-are-the-public-interface.md, "Asking a product for its past" (register:
 * lakehouse-dated-classes).
 *
 * <p>The walk ({@link #at}) says of each column which places' days it is worked out from, and notes what is compared and what is
 * put beside one another. {@link #decide} answers from the notes, and then the rows are made. {@link #holds} looks at the plan
 * that comes of it by itself: what the result shows as {@code LAKE_FROM} and {@code LAKE_THRU} is to hold on the date.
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

    /** A place that rows are read at. {@code asked}: {@code %latest} is asked of it, which is the date; {@code own}: it is asked
     *  for a day the mapping writes; {@code asks}: the date is asked of it, {@code after} a step where one works with its days;
     *  {@code passed}: a step that does not work with them has had its rows; {@code byPlace}: a step takes some of its rows by
     *  their place in a data product's own order, which nothing makes right; {@code why}: it cannot be asked. */
    private static final class Place {
        final boolean dated;
        boolean asked;
        boolean own;
        boolean asks;
        boolean passed;
        boolean byPlace;
        @Nullable TypedSpec after;
        @Nullable NotImplementedException why;

        Place(boolean dated) {
            this.dated = dated;
        }
    }

    private enum End { START, END }

    private static final Set<End> BOTH = Set.of(End.values());

    /** A day of {@code one}, compared with a column of {@code other}, {@code itsDay} or none, and the ends of a period that bounds;
     *  {@code named}: where the rows show the days of {@code one} by their own names. */
    private record Met(Place one, Place other, boolean itsDay, Set<End> bounds, boolean named) {
        Met bounding(Set<End> ends) {
            return new Met(one, other, itsDay, ends, named);
        }
    }

    /** What a value is worked out from: the places {@code of}, and the {@code days} of some. {@code end}: it is that end of the
     *  periods it has one of; {@code missing}: a join may leave it out; {@code met}: what it has compared, which counts where a
     *  filter asks it. */
    private record Says(Set<Place> of, Map<Place, Set<End>> days, @Nullable End end, boolean missing, Set<Met> met) {
        static final Says NOTHING = new Says(Set.of(), Map.of(), null, false, Set.of());

        /** One that is worked out from {@code all}, and is no end of a period itself. */
        static Says of(Collection<Says> all) {
            Map<Place, Set<End>> days = new LinkedHashMap<>();
            all.forEach(each -> each.days.forEach((place, ends) -> days.merge(place, ends, BusinessDay::together)));
            return new Says(each(all, Says::of), days, null, all.stream().anyMatch(Says::missing), each(all, Says::met));
        }

        /** One of {@code all}: it ends a period where each of them does. */
        static Says oneOf(List<Says> all) {
            return of(all).end(all.stream().allMatch(each -> each.end == all.getFirst().end) ? all.getFirst().end : null);
        }

        Says end(@Nullable End its) {
            return new Says(of, days, its, missing, met);
        }

        boolean ends(Place place, End its) {
            return end == its && Set.of(its).equals(days.get(place));
        }

        Says missing(boolean may) {
            return new Says(of, days, end, may, met);
        }

        Says met(Collection<Met> now) {
            return new Says(of, days, end, missing, new LinkedHashSet<>(now));
        }

        Says boundingNothing() {
            return met(met.stream().map(each -> each.bounding(Set.of())).toList());
        }

        static <S, T> Set<T> each(Collection<S> all, Function<S, Set<T>> of) {
            Set<T> every = new LinkedHashSet<>();
            all.forEach(one -> every.addAll(of.apply(one)));
            return every;
        }
    }

    /** A part of the query: what it is made into, what it says as a value and by its columns, the places its rows are of, those
     *  whose days they are in the order of, and the data product, if any, whose own order they are in. */
    private record Part(Function<Asks, TypedSpec> made, Says says, Map<String, Says> columns, Set<Place> rows, Set<Place> order,
            Set<Place> sorted) {
        Part made(Function<Asks, TypedSpec> now) {
            return new Part(now, says, columns, rows, order, sorted);
        }

        Says says(String column) {
            return columns.getOrDefault(column, Says.NOTHING);
        }

        /** Whether the rows call the days of {@code place} {@code LAKE_FROM} and {@code LAKE_THRU}. */
        boolean names(Place place) {
            return says(FROM).ends(place, End.START) && says(THRU).ends(place, End.END);
        }

        /** Whether a row holds by those two where its one of {@code place} does. */
        boolean shows(Place place) {
            return names(place) && !says(FROM).missing && !says(THRU).missing;
        }
    }

    private static final String FROM = IngestWords.LAKE_FROM;
    private static final String THRU = IngestWords.LAKE_THRU;
    private static final List<String> PERIOD = List.of(FROM, THRU);

    private final ModelContext model;
    private final String of;
    private final List<Place> places = new ArrayList<>();
    private final List<Met> compared = new ArrayList<>();
    /** What is asked after each step that puts rows beside one another, in their order. */
    private final List<Runnable> besides = new ArrayList<>();
    private final Map<String, Part> lets = new HashMap<>();
    /** The rows that are asked for the date, each with the columns it is asked of. */
    private final Map<TypedSpec, List<String>> asked = new IdentityHashMap<>();

    private BusinessDay(ModelContext model, String of) {
        this.model = model;
        this.of = of;
    }

    /** {@code rows}, those of {@code of}, asked for the date; {@code ofEachRow}: a date that is each row's own, asked of the days
     *  the rows show. A read that the mapping asks for a day it writes itself keeps that day beside others; where nothing else
     *  keeps business dates, the date is asked of it too. */
    static TypedSpec asked(ModelContext model, TypedSpec rows, String of, Asks asks, boolean ofEachRow) {
        BusinessDay day = new BusinessDay(model, of);
        Part all = day.decide(List.of(rows));
        for (Place place : day.places) {
            if ((place.asks || place.byPlace) && place.why != null) {
                throw place.why;
            }
            place.asks &= !ofEachRow;
        }
        TypedSpec made = all.made.apply(asks);
        if (ofEachRow || time(made, FROM) && time(made, THRU) && !day.holds(made, PERIOD)) {
            if (all.says(FROM).missing && all.says(FROM).end == End.START) {
                throw day.refusal("shows " + FROM + " and " + THRU + " of rows that a join may leave out, and picks those by their"
                        + " days: no row is left to ask where there is none. Join from the rows that are asked for the date, or"
                        + " give those two another name");
            }
            return asks.ofRows(made, FROM, THRU);
        }
        return made;
    }

    /** What the rows of {@code body}, an access point's query on the tables it reads, say of the days they hold on: what settles
     *  it for whoever reads it. */
    static Shown shown(ModelContext model, List<TypedSpec> body) {
        BusinessDay day = new BusinessDay(model, "");
        Part answer = day.decide(body);
        List<Place> asks = day.places.stream().filter(place -> place.asks).toList();
        Says from = answer.says(FROM);
        Says thru = answer.says(THRU);
        boolean both = time(body.getLast(), FROM) && time(body.getLast(), THRU) && !from.days.isEmpty() && !thru.days.isEmpty();
        boolean ofOneDay = Stream.of(from, thru).flatMap(says -> says.days.keySet().stream()).allMatch(place -> place.asked);
        // what it shows as one of the two is no day of a dataset's, or is of a day that its query writes
        boolean another = PERIOD.stream().filter(answer.columns::containsKey).map(answer::says).anyMatch(says -> says.days.isEmpty()
                || asks.isEmpty() && !says.days.keySet().containsAll(says.of) || says.days.keySet().stream().anyMatch(place -> place.own));
        if (another || !asks.stream().allMatch(place -> both && answer.shows(place) && !place.passed && place.why == null) || both
                && !ofOneDay && (from.missing || thru.missing)) {
            return new Shown(TypedDeployedRead.Periods.HIDDEN, List.of());
        }
        List<String> days = new ArrayList<>();
        List<String> starts = new ArrayList<>(List.of(FROM));
        List<String> ends = new ArrayList<>(List.of(THRU));
        answer.columns.forEach((column, says) -> {
            if (!says.days.isEmpty() && !PERIOD.contains(column)) {
                (!both ? days : says.days.equals(from.days) ? starts : says.days.equals(thru.days) ? ends : days).add(column);
            }
        });
        if (both) {
            days.addAll(together(starts, ends));
        }
        return new Shown(asks.isEmpty() ? TypedDeployedRead.Periods.ONE_DAY : TypedDeployedRead.Periods.SHOWN, days);
    }

    /** {@code days}: the columns that are worked out from a day of any dataset the rows are read from. Where the rows show
     *  {@code LAKE_FROM} and {@code LAKE_THRU}, those are in it: from the one on, what says when a row starts to hold, and from the
     *  other on, when it ends. */
    record Shown(TypedDeployedRead.Periods periods, List<String> days) {
    }

    private NotImplementedException refusal(String why) {
        return new NotImplementedException(LakehouseFeature.READING_THE_PAST, "'" + of + "' is asked with a business date, and what"
                + " it is mapped to " + why);
    }

    // ---- what is asked, from the notes

    private Part decide(List<TypedSpec> body) {
        Part answer = statements(body, Map.of()).getLast();
        boolean others = places.stream().anyMatch(place -> place.dated && !place.own);
        places.forEach(place -> place.asks = place.dated && !place.asked && !(place.own && others));

        Set<Place> settled = new LinkedHashSet<>(places);
        settled.removeIf(place -> place.asks && !answer.shows(place) && compares(place, met -> true));
        pick(settled);
        // rows that no others pick are those that are asked, where they show their days whenever they are compared to no row that
        // they pick, and the result shows no others'
        settled.addAll(places.stream().filter(place -> compares(place, Met::named) && !compares(place, met -> !met.named
                && !picked(met.other, place::equals) || answer.shows(met.other))
                && compared.stream().noneMatch(met -> met.other == place && answer.shows(met.one))).toList());
        pick(settled);
        places.stream().filter(place -> !settled.contains(place) && place.why == null).forEach(place -> place.why = refusal(compares(place,
                met -> !met.bounds.isEmpty() && settled.contains(met.other)) ? "compares only when a row began to hold, or only when it"
                        + " ended (" + FROM + ", " + THRU + "), so lite cannot tell whether it wants the row of the date or all of them:"
                        + " compare the other end too, or keep those two names" : "joins rows by the days they hold on, and does not say"
                                + " whose day is asked: leave the days of the rows that are asked for it the names " + FROM + " and "
                                + THRU));
        besides.forEach(Runnable::run);
        return answer;
    }

    private boolean compares(Place place, Predicate<Met> which) {
        return compared.stream().anyMatch(met -> met.one == place && which.test(met));
    }

    /** Whether what is compared of {@code place} and those of {@code others} picks its rows. */
    private boolean picked(Place place, Predicate<Place> others) {
        return compared.stream().filter(met -> met.one == place && others.test(met.other)).flatMap(met -> met.bounds.stream()).collect(
                Collectors.toSet()).equals(BOTH);
    }

    /** Settles each place that has its rows picked by those that are: it is left as it is. */
    private void pick(Set<Place> settled) {
        Predicate<Place> picked = place -> !settled.contains(place) && picked(place, settled::contains);
        for (List<Place> more; !(more = places.stream().filter(picked).toList()).isEmpty();) {
            settled.addAll(more);
            more.forEach(place -> place.asks = false);
        }
    }

    /** {@code step} puts the rows of {@code its} beside one another, works with the days of {@code worked} and leaves
     *  {@code columns}. */
    private void beside(TypedSpec step, Set<Place> its, Set<Place> worked, Map<String, Says> columns) {
        // the days of rows that are picked are those of the rows that pick them
        for (List<Place> more = List.copyOf(worked); !more.isEmpty();) {
            List<Place> these = more;
            more = compared.stream().filter(met -> met.itsDay && !met.one.asks && these.contains(met.one)).map(Met::other).filter(
                    worked::add).toList();
        }
        for (Place place : together(its, worked)) {
            if (!worked.contains(place)) {
                place.passed = true;
            } else if (place.asks && place.why == null) {
                if (!place.passed && !ends(place, columns).isEmpty()) {
                    place.after = step;
                } else {
                    place.why = refusal("works with the days its rows hold on (" + FROM + ", " + THRU + ", or what is worked out from"
                            + " them) " + (place.passed ? "after a step that ranks, sums, limits or joins the rows of several days,"
                                    + " or leaves out those two: do it before that step" : "in a step that leaves out those two, or"
                                            + " whose rows need not have them after a right or a full join, so that no day is left to"
                                            + " ask: keep them through it"));
                }
            }
        }
    }

    /** The two columns by which the date can be asked of {@code place}; empty where there are none. */
    private static List<String> ends(Place place, Map<String, Says> columns) {
        List<String> both = Stream.of(End.values()).flatMap(end -> columns.entrySet().stream().filter(each -> each.getValue().ends(place,
                end) && !each.getValue().missing && each.getValue().days.keySet().stream().allMatch(its -> its.asks || its.asked)).map(
                        Map.Entry::getKey).limit(1)).toList();
        return both.size() == 2 ? both : List.of();
    }

    /** {@code rows}, which are asked for the date by the columns {@code by}. */
    private TypedSpec asked(TypedSpec rows, List<String> by) {
        asked.put(rows, by);
        return rows;
    }

    /** Whether every row of {@code plan} that has the columns {@code by} holds on the date by them: whether they come from rows
     *  that are asked for it by those two. */
    private boolean holds(TypedSpec plan, List<String> by) {
        List<TypedSpec> beneath = plan.children();
        IntPredicate its = i -> {
            List<String> were = by.stream().map(column -> was(plan, i, column)).toList();
            return names(beneath.get(i)).containsAll(were) && holds(beneath.get(i), were);
        };
        return by.equals(asked.get(plan)) || !beneath.isEmpty() && (isJoin(plan) ? its.test(0) || its.test(1) : its.test(0)
                && (!(plan instanceof TypedConcatenate) || its.test(1)));
    }

    private static boolean isJoin(TypedSpec n) {
        return n instanceof TypedJoin || n instanceof TypedAsOfJoin;
    }

    /** What {@code column} of {@code plan} is in what it is made of; empty where it is worked out. */
    private static String was(TypedSpec plan, int child, String column) {
        List<String> its = names(plan.children().get(child));
        return switch (plan) {
            case TypedConcatenate both -> its.get(names(both).indexOf(column));
            case TypedRename step -> step.renames().stream().filter(each -> each.to().equals(column)).map(TypedRename.ColRename::from)
                    .findFirst().orElse(column);
            case TypedProject step -> step.columns().stream().filter(each -> each.name().equals(column)).map(each -> each.fn().body()
                    .getLast() instanceof TypedPropertyAccess access && access.source() instanceof TypedVariable ? access.property() : "")
                    .findFirst().orElse("");
            case TypedGroupBy step -> step.keys().stream().anyMatch(key -> key.column().equals(column) && key.fn().isEmpty()) ? column : "";
            default -> child > 0 ? its.stream().filter(c -> named(plan, c).equals(column)).findFirst().orElse("") : isJoin(plan) || eachRow(
                    plan) || ordered(plan) || plan instanceof TypedExtendWindow || plan instanceof TypedExtendAgg ? column : "";
        };
    }

    // ---- the walk, from the reads up

    /** {@code n}, with the rows that the variables of the lambdas around it stand for. */
    private Part at(TypedSpec n, Map<String, Part> around) {
        return switch (n) {
            case TypedTableReference table -> read(table);
            case TypedDeployedRead product -> read(product);
            case TypedAsItStood product -> read(product);
            case TypedVariable variable -> around.getOrDefault(variable.name(), lets.getOrDefault(variable.name(), nothing(n))).made(
                    asks -> n);
            case TypedLambda by -> {
                List<Part> all = statements(by.body(), around);
                yield all.getLast().made(asks -> with(by, all, asks));
            }
            case TypedFilter filter when filter.stamp() == TypedFilter.Stamp.HOLDS -> askedForADay(filter, around);
            // what a mapping joins to its rows has dates of its own
            case TypedJoin join when !join.userCondition() -> step(join, List.of(at(join.left(), around)), around);
            case TypedJoinSlot slot -> step(slot, List.of(at(slot.source(), around)), around);
            case TypedNavigate step -> step(step, List.of(at(step.source(), around)), around);
            case TypedJoin join -> joined(join, join.kind().value(), around);
            case TypedAsOfJoin join -> joined(join, "LEFT", around);
            default -> {
                List<Part> parts = parts(n, around);
                yield names(n).isEmpty() ? value(n, parts, around) : n instanceof TypedConcatenate ? united(n, parts, parts) : n
                        instanceof TypedIf ? united(n, parts.subList(1, parts.size()), parts) : step(n, parts, around);
            }
        };
    }

    private static Part nothing(TypedSpec n) {
        return new Part(asks -> n, Says.NOTHING, Map.of(), Set.of(), Set.of(), Set.of());
    }

    /** The children of {@code n}: a lambda's parameters stand for the rows of its first, and those of a join's for each side's. */
    private List<Part> parts(TypedSpec n, Map<String, Part> around) {
        List<Part> all = new ArrayList<>();
        for (TypedSpec child : n.children()) {
            Map<String, Part> its = new HashMap<>(around);
            for (int i = 0; !all.isEmpty() && child instanceof TypedLambda by && i < by.parameters().size(); i++) {
                its.put(by.parameters().get(i), all.get(isJoin(n) ? i : 0));
            }
            all.add(at(child, its));
        }
        return all;
    }

    private List<Part> statements(List<TypedSpec> body, Map<String, Part> around) {
        List<Part> all = new ArrayList<>();
        for (TypedSpec each : body) {
            all.add(at(each, around));
            if (each instanceof TypedLet let) {
                lets.put(let.name(), all.getLast());
            }
        }
        return all;
    }

    /** {@code n}, its first children as {@code parts} make them. */
    private static TypedSpec with(TypedSpec n, List<Part> parts, Asks asks) {
        List<TypedSpec> children = new ArrayList<>(n.children());
        boolean same = true;
        for (int i = 0; i < parts.size(); i++) {
            TypedSpec its = parts.get(i).made.apply(asks);
            same &= its == children.set(i, its);
        }
        return same ? n : n.withChildren(children);
    }

    // ---- a read

    private Part read(TypedTableReference table) {
        Optional<DatabaseDefinition.TableDefinition.Milestoning> kept = DatedReads.dates(model, table).filter(its -> its.batches() != null);
        Place place = new Place(kept.filter(its -> its.business() != null).isPresent());
        return read(place, table, asks -> kept.isPresent() ? table : asks.ofATable(table), place.dated ? IngestReads.daysOf(model, table)
                : List.of());
    }

    private Part read(TypedDeployedRead product) {
        boolean ofADay = product.asked() == TypedDeployedRead.Asked.KNOWN_AND_DAY;
        return read(product, product.of(), product.accessPoint(), ofADay, product.asksOneDay(), new Shown(product.periods(),
                product.days()));
    }

    /** {@code product}, an access point that is read from the tables behind it: as where it is read as it is deployed. */
    private Part read(TypedAsItStood product) {
        boolean ofADay = product.source() instanceof TypedAsItStood its && product.accessPoint().equals(its.accessPoint()
                + DataProductAccessor.AS_OF);
        Part rows = read(product, product.accessPoint(), product.accessPoint(), ofADay, DatedReads.asksOneDay(List.of(product.source())),
                DatedReads.shown(model, product));
        return new Part(rows.made, rows.says, rows.columns, rows.rows, rows.order, OrderView.of(product, List.of()) == OrderView.SORTED
                ? rows.rows : Set.of());
    }

    /** {@code product}, one place to whoever reads it, whatever is behind it. {@code ofADay}: it is asked for a day already;
     *  {@code asksOneDay}: it asks {@code asOf(%latest)} itself. */
    private Part read(TypedSpec product, String name, String accessPoint, boolean ofADay, boolean asksOneDay, Shown its) {
        boolean hidden = !ofADay && its.periods == TypedDeployedRead.Periods.HIDDEN;
        Place place = new Place(ofADay || hidden || asksOneDay || its.days.contains(FROM));
        place.own = ofADay;
        place.asked = !ofADay && its.periods == TypedDeployedRead.Periods.ONE_DAY && asksOneDay;
        place.why = hidden ? DatedReads.showsNoDays(of, name, product) : ofADay ? DatedReads.ofADayAlready(accessPoint) : null;
        return read(place, product, asks -> {
            TypedSpec rows = !ofADay && asksOneDay ? asks.inItsPlace(product) : product;
            return place.asked ? asked(rows, PERIOD) : rows;
        }, ofADay ? List.of() : its.days);
    }

    /** The rows of {@code place}; {@code days}: the columns that are worked out from a day, from {@code LAKE_FROM} on those that say
     *  when a row starts to hold, and from {@code LAKE_THRU} on those that say when it ends. */
    private Part read(Place place, TypedSpec rows, Function<Asks, TypedSpec> made, List<String> days) {
        places.add(place);
        Map<String, Says> columns = new LinkedHashMap<>();
        names(rows).forEach(column -> columns.put(column, new Says(Set.of(place), Map.of(), null, false, Set.of())));
        End end = null;
        for (String column : days) {
            boolean its = PERIOD.contains(column);
            end = !its ? end : column.equals(FROM) ? End.START : End.END;
            columns.put(column, new Says(Set.of(place), Map.of(place, end == null ? Set.of() : Set.of(end)), its ? end : null, false, Set
                    .of()));
        }
        return new Part(asks -> place.asks && place.after == null ? asked(asks.ofRows(made.apply(asks), FROM, THRU), PERIOD) : made
                .apply(asks), Says.NOTHING, columns, Set.of(place), Set.of(), Set.of());
    }

    /** {@code filter}, which asks for a day in the mapping's own words: {@code %latest} is the date, and a day that is written
     *  stays, where another place is asked for the date. */
    private Part askedForADay(TypedFilter filter, Map<String, Part> around) {
        Part rows = step(filter, parts(filter, around), around);
        List<Place> its = rows.rows.stream().filter(rows::shows).toList();
        if (IngestReads.asksForNoEnd(filter)) {
            its.forEach(place -> place.asked = true);
            return rows.made(asks -> asked(asks.inItsPlace(rows.made.apply(asks)), PERIOD));
        }
        its.forEach(place -> place.own = true);
        if (its.isEmpty()) {
            rows.rows.stream().filter(place -> place.dated && place.why == null).forEach(place -> place.why = refusal("reads a class for a"
                    + " day, by days that it calls otherwise than " + FROM + " and " + THRU + ": leave them their names there"));
        }
        return rows;
    }

    // ---- a step

    /** {@code step}, whose rows are made of its first child's. */
    private Part step(TypedSpec step, List<Part> parts, Map<String, Part> around) {
        if (parts.isEmpty()) {
            return nothing(step);
        }
        Part rows = parts.getFirst();
        Map<String, Says> columns = columns(step, parts);
        Set<Place> order = switch (step) {
            case TypedSort sort -> days(sort.keys().stream().map(key -> rows.says(key.column())).toList());
            case TypedSortBy sort -> days(List.of(parts.get(1).says));
            default -> eachRow(step) || ordered(step) ? rows.order : Set.of();
        };
        Set<Place> sorted = step instanceof TypedSort || step instanceof TypedSortBy ? Set.of() : eachRow(step) || ordered(step)
                || step instanceof TypedExtendWindow || step instanceof TypedExtendAgg ? rows.sorted : Set.of();
        if (ordered(step) || step instanceof TypedExtendWindow window && window.window().sortKeys().isEmpty() && (window.window().frame()
                .isPresent() || !window.columns().isEmpty())) {
            takenByPlace(rows);
        }
        if (eachRow(step) || parts.size() < step.children().size()) {
            Part now = new Part(asks -> with(step, parts, asks), Says.NOTHING, columns, rows.rows, order, sorted);
            if (step instanceof TypedFilter filter && filter.stamp() != TypedFilter.Stamp.HOLDS) {
                note(parts.get(1).says.met, rows.rows, now, around);
            }
            return now;
        }
        Set<Place> worked = days(parts.stream().map(Part::says).toList());
        worked.addAll(days(columnsOf(step).stream().map(rows::says).toList()));
        if (ordered(step)) {
            worked.addAll(rows.order);
        }
        return new Part(asks -> {
            TypedSpec made = with(step, parts, asks);
            for (List<String> by : places.stream().filter(place -> place.asks && place.after == step).map(place -> ends(place, columns))
                    .filter(by -> !by.isEmpty()).distinct().toList()) {
                made = asked(asks.ofRows(made, by.get(0), by.get(1)), by);
            }
            return made;
        }, Says.NOTHING, columns, beside(step, parts, worked, columns, around), order, sorted);
    }

    /** Refuses {@code rows}, taken by their place, where it is a data product that says which of every period's comes first. */
    private void takenByPlace(Part rows) {
        rows.sorted.stream().filter(place -> place.dated && !place.asked && place.why == null).forEach(place -> {
            place.byPlace = true;
            place.why = refusal("takes rows by their place in the order that a data product gives them (a limit, a drop, a slice, the first"
                    + " of them, or a window with no order of its own): sort them in the class's own function, before that step");
        });
    }

    /** The columns that {@code step}, which puts rows beside one another, reads by their names. */
    private static List<String> columnsOf(TypedSpec step) {
        return switch (step) {
            case TypedGroupBy group -> group.keys().stream().filter(key -> key.fn().isEmpty()).map(TypedGroupBy.GroupKey::column).toList();
            case TypedPivot pivot -> pivot.pivotColumns();
            case TypedExtendWindow window -> List.copyOf(together(window.window().partitions(), window.window().sortKeys().stream().map(
                    key -> key.column()).toList()));
            default -> List.of();
        };
    }

    /** Notes that {@code step} puts the rows of {@code parts} beside one another. */
    private Set<Place> beside(TypedSpec step, List<Part> parts, Set<Place> worked, Map<String, Says> columns, Map<String, Part> around) {
        Set<Place> rows = Says.each(parts, Part::rows);
        rows.removeIf(place -> isAround(place, around));
        worked.removeIf(place -> isAround(place, around));
        besides.add(() -> beside(step, rows, worked, columns));
        return rows;
    }

    /** Whether {@code step} gives each row by itself. */
    private static boolean eachRow(TypedSpec step) {
        return step instanceof TypedFilter || step instanceof TypedSelect || step instanceof TypedDistinct || step instanceof TypedRename
                || step instanceof TypedProject || step instanceof TypedExtend || step instanceof TypedSort || step instanceof TypedSortBy
                || step instanceof TypedFrom || step instanceof TypedViewRelation || step instanceof TypedCast
                || step instanceof TypedFlatten;
    }

    private static boolean ordered(TypedSpec step) {
        return step instanceof TypedLimit || step instanceof TypedDrop || step instanceof TypedSlice;
    }

    /** What each column of {@code step} says. */
    private static Map<String, Says> columns(TypedSpec step, List<Part> parts) {
        Map<TypedSpec, Says> by = new IdentityHashMap<>();
        Map<String, Says> before = new LinkedHashMap<>();
        for (int i = 0; i < parts.size(); i++) {
            by.put(step.children().get(i), parts.get(i).says);
            parts.get(i).columns.forEach(before::putIfAbsent);
        }
        Map<String, Says> added = new LinkedHashMap<>();
        List<TypedAggCol> aggs = List.of();
        switch (step) {
            case TypedRename rename -> rename.renames().forEach(each -> added.put(each.to(), before.getOrDefault(each.from(),
                    Says.NOTHING)));
            case TypedProject project -> project.columns().forEach(column -> added.put(column.name(), by.get(column.fn())));
            case TypedExtend extend -> extend.columns().forEach(column -> added.put(column.name(), by.get(column.fn())));
            case TypedGroupBy group -> {
                group.keys().forEach(key -> key.fn().ifPresent(fn -> added.put(key.column(), by.get(fn))));
                aggs = group.aggs();
            }
            case TypedAggregate one -> aggs = one.aggs();
            case TypedExtendAgg window -> aggs = window.aggs();
            case TypedExtendWindow window -> {
                window.columns().forEach(column -> added.put(column.name(), Says.of(List.of(by.get(column.fn()))).boundingNothing()));
                aggs = window.aggs();
            }
            default -> {
            }
        }
        for (TypedAggCol agg : aggs) {
            added.put(agg.name(), Says.of(together(List.of(by.get(agg.map())), agg.order().stream().map(key -> by.getOrDefault(key.key(),
                    Says.NOTHING)).toList())).boundingNothing());
        }
        Says other = Says.of(by.values()).boundingNothing();
        Map<String, Says> now = new LinkedHashMap<>();
        names(step).forEach(column -> now.put(column, added.getOrDefault(column, before.getOrDefault(column, other))));
        return now;
    }

    /** {@code both}, rows of one after another's: a column ends a period where each side's does. */
    private static Part united(TypedSpec both, List<Part> sides, List<Part> parts) {
        List<List<Says>> each = sides.stream().map(side -> List.copyOf(side.columns.values())).toList();
        Map<String, Says> columns = new LinkedHashMap<>();
        for (String column : names(both)) {
            columns.put(column, Says.oneOf(each.stream().map(says -> says.get(columns.size())).toList()));
        }
        return new Part(asks -> with(both, parts, asks), Says.NOTHING, columns, Says.each(sides, Part::rows), Set.of(), Set.of());
    }

    /** {@code join}, a function's own. */
    private Part joined(TypedSpec join, String kind, Map<String, Part> around) {
        List<Part> parts = parts(join, around);
        Part left = parts.get(0);
        Part right = parts.get(1);
        boolean leftMay = kind.equals("RIGHT") || kind.equals("FULL");
        boolean rightMay = kind.equals("LEFT") || kind.equals("FULL");
        Map<String, Says> columns = new LinkedHashMap<>();
        left.columns.forEach((column, says) -> columns.put(column, says.missing(says.missing || leftMay)));
        right.columns.forEach((column, says) -> columns.putIfAbsent(named(join, column), says.missing(says.missing || rightMay)));
        Part rows = new Part(asks -> with(join, parts, asks), Says.NOTHING, columns, together(left.rows, right.rows), Set.of(), Set.of());
        Set<Place> picked = together(rightMay ? Set.of() : left.rows, leftMay ? Set.of() : right.rows);
        Set<Met> met = new LinkedHashSet<>(parts.getLast().says.met);
        if (join instanceof TypedAsOfJoin) {
            // it takes the one row that meets it last
            parts.get(2).says.met.forEach(each -> met.add(each.bounding(BOTH)));
        }
        note(met, picked, rows, around);
        return rows;
    }

    /** What {@code column} of the right is called in {@code join}. */
    private static String named(TypedSpec join, String column) {
        return switch (join) {
            case TypedJoin its -> its.prefix().orElse("") + column;
            case TypedAsOfJoin its when type(its.left(), column) != null -> its.prefix().orElse("") + column;
            default -> column;
        };
    }

    private static boolean isAround(Place place, Map<String, Part> around) {
        return around.values().stream().anyMatch(part -> part.rows.contains(place));
    }

    /** Notes {@code all}, asked of {@code rows}: those of {@code picked} have to meet it. One that is looked up for another row
     *  names no day that is asked. */
    private void note(Set<Met> all, Set<Place> picked, Part rows, Map<String, Part> around) {
        for (Met met : all) {
            boolean named = isAround(met.one, around) ? around.values().stream().anyMatch(part -> part.names(met.one))
                    : !isAround(met.other, around) && rows.names(met.one);
            compared.add(new Met(met.one, met.other, met.itsDay, picked.contains(met.one) ? met.bounds : Set.of(), named));
        }
    }

    // ---- a value

    private static final List<FunctionId> SAME = FunctionId.all(Pure.AT_MULTIPLICITY_TO_ONE, Pure.AT_MULTIPLICITY_TO_ONE_MANY,
            Pure.AT_BOOLEAN_IS_TRUE);
    private static final List<FunctionId> LATER = FunctionId.all(Pure.AT_BOOLEAN_GREATER_THAN, Pure.AT_BOOLEAN_GREATER_THAN_EQUAL,
            Pure.AT_DATE_IS_AFTER_DAY, Pure.AT_DATE_IS_ON_OR_AFTER_DAY);
    private static final List<FunctionId> EARLIER = FunctionId.all(Pure.AT_BOOLEAN_LESS_THAN, Pure.AT_BOOLEAN_LESS_THAN_EQUAL,
            Pure.AT_DATE_IS_BEFORE_DAY, Pure.AT_DATE_IS_ON_OR_BEFORE_DAY);
    private static final List<FunctionId> IN = FunctionId.all(Pure.AT_COLLECTION_IN, Pure.AT_RELATION_IN, Pure.AT_COLLECTION_CONTAINS);
    private static final List<FunctionId> EQUAL = FunctionId.all(Pure.AT_BOOLEAN_EQ, Pure.AT_BOOLEAN_EQUAL, Pure.AT_BOOLEAN_IS,
            Pure.AT_DATE_IS_ON_DAY, IN);
    private static final List<FunctionId> EXISTS = FunctionId.all(Pure.AT_RELATION_EXISTS, Pure.AT_COLLECTION_EXISTS);
    private static final List<FunctionId> ANY = FunctionId.all(EXISTS, IN, SAME, Pure.AT_COLLECTION_IS_EMPTY,
            Pure.AT_COLLECTION_IS_NOT_EMPTY);

    private static final List<FunctionId> BY_PLACE = FunctionId.all(Pure.AT_COLLECTION_FIRST, Pure.AT_COLLECTION_HEAD,
            Pure.AT_COLLECTION_LAST, Pure.AT_COLLECTION_AT, Pure.AT_COLLECTION_LIMIT, Pure.AT_COLLECTION_TAKE, Pure.AT_COLLECTION_DROP,
            Pure.AT_COLLECTION_SLICE, Pure.AT_COLLECTION_TAIL, Pure.AT_COLLECTION_INIT, Pure.AT_COLLECTION_PAGINATED);
    private static final List<FunctionId> SORTS = FunctionId.all(Pure.AT_COLLECTION_SORT, Pure.AT_COLLECTION_SORT_BY,
            Pure.AT_COLLECTION_SORT_BY_REVERSED);

    private static boolean calls(TypedSpec n, List<FunctionId> any) {
        return n instanceof TypedNativeCall call && any.contains(call.callee().id());
    }

    /** {@code n}, no rows: what it says is what all that it is worked out from does. */
    private Part value(TypedSpec n, List<Part> parts, Map<String, Part> around) {
        Map<String, Says> columns = parts.stream().map(Part::columns).filter(each -> !each.isEmpty()).findFirst().orElse(Map.of());
        if (n instanceof TypedPropertyAccess access) {
            Part row = parts.getFirst();
            return new Part(asks -> with(n, parts, asks), row.columns.isEmpty() ? row.says : row.says(access.property()), Map.of(), access
                    .source() instanceof TypedVariable ? Set.of() : row.rows, row.order, row.sorted);
        }
        List<Says> all = parts.stream().map(Part::says).toList();
        Set<Place> rows = Says.each(parts, Part::rows);
        Set<Place> order = parts.isEmpty() ? Set.of() : parts.getFirst().order;
        Says says = Says.of(all);
        if (n instanceof TypedLet || n instanceof TypedCast || n instanceof TypedCollection && !all.isEmpty() || calls(n, SAME)) {
            says = Says.oneOf(all);
        } else {
            boolean looksUp = n instanceof TypedFilter || calls(n, IN) || calls(n, EXISTS);
            Set<Met> met = new LinkedHashSet<>((looksUp || n instanceof TypedRunTimeComparison || n instanceof TypedMap || calls(n,
                    Pure.AT_BOOLEAN_AND) ? says : says.boundingNothing()).met);
            if (n instanceof TypedNativeCall call && !calls(n, Pure.AT_BOOLEAN_AND) && !calls(n, Pure.AT_BOOLEAN_OR)) {
                met.addAll(met(call, parts));
            }
            if (looksUp) {
                Set<Place> inner = calls(n, IN) ? rows : parts.getFirst().rows;
                note(met, inner, new Part(asks -> n, Says.NOTHING, Map.of(), rows, Set.of(), Set.of()), around);
                met.removeIf(each -> inner.contains(each.one));
            }
            says = temporal(n.info().type()) ? firstOrLast(n, says, all).met(Set.of()) : says.met(met);
        }
        if (n instanceof TypedNativeCall call && !calls(n, ANY) && !rows.isEmpty() && call.args().stream().anyMatch(arg -> arg.info()
                .multiplicity().isMany())) {
            beside(n, parts, together(days(all), order), Map.of(), around);
        }
        if (calls(n, BY_PLACE)) {
            takenByPlace(parts.getFirst());
        }
        return new Part(asks -> with(n, parts, asks), says, columns, rows, order, parts.isEmpty() || calls(n, SORTS) ? Set.of() : parts
                .getFirst().sorted);
    }

    /** What {@code call} compares: a day of one place with a column of another. */
    private static Set<Met> met(TypedNativeCall call, List<Part> parts) {
        Set<Met> all = new LinkedHashSet<>();
        for (int i = 0; i < parts.size(); i++) {
            Says one = compared(call, parts, i);
            TypedSpec arg = call.args().get(i);
            boolean later = calls(call, i == 0 ? LATER : EARLIER);
            boolean earlier = calls(call, i == 0 ? EARLIER : LATER);
            // the last of some starts is not after a day where none of them is, and the first of some ends not before it
            boolean each = one.end == End.START && earlier || one.end == End.END && later;
            for (int j = 0; j < parts.size(); j++) {
                Says other = i == j ? Says.NOTHING : compared(call, parts, j);
                one.days.forEach((place, ends) -> {
                    boolean alone = one.of.equals(Set.of(place));
                    boolean day = ends.size() == 1 && (alone || each) && (temporal(arg.info().type()) || !names(arg).isEmpty());
                    Set<End> bounds = day && alone && calls(call, EQUAL) ? BOTH : day && (later || earlier) ? ends : Set.of();
                    // a day of what a product's rows were picked by is no day of the product's
                    other.of.stream().filter(its -> its != place && !ends.isEmpty()).forEach(its -> all.add(new Met(place, its, other.days
                            .containsKey(its), bounds, false)));
                });
            }
        }
        return all;
    }

    /** What the {@code i}th of {@code call} says; rows that are looked through say what their columns do. */
    private static Says compared(TypedNativeCall call, List<Part> parts, int i) {
        return calls(call, IN) && !names(call.args().get(i)).isEmpty() ? Says.of(parts.get(i).columns.values()) : parts.get(i).says;
    }

    /** {@code says}, of the date {@code n}: the last of some starts has none of those periods start after it, and the first of some
     *  ends has none end before it. */
    private static Says firstOrLast(TypedSpec n, Says says, List<Says> all) {
        boolean last = calls(n, Pure.AT_DATE_MAX);
        boolean first = calls(n, Pure.AT_DATE_MIN);
        if (n instanceof TypedIf either && either.elseBranch().isPresent() && either.condition() instanceof TypedNativeCall call
                && (calls(call, LATER) || calls(call, EARLIER))) {
            List<TypedSpec> branches = Stream.of(either.thenBranch(), either.elseBranch().get()).map(branch -> one(branch instanceof
                    TypedLambda by ? by.body().getLast() : branch)).toList();
            List<TypedSpec> both = call.args().stream().map(BusinessDay::one).toList();
            last = branches.equals(calls(call, LATER) ? both : both.reversed());
            first = branches.equals(calls(call, EARLIER) ? both : both.reversed());
        }
        End end = last ? End.START : first ? End.END : null;
        return says.end(all.stream().anyMatch(each -> each.end == end) ? end : null).missing(all.stream().allMatch(Says::missing));
    }

    /** {@code n} without what says that it is one value. */
    private static TypedSpec one(TypedSpec n) {
        return n instanceof TypedNativeCall call && calls(n, SAME) ? one(call.args().getFirst()) : n;
    }

    // ---- columns

    private static List<String> names(TypedSpec rows) {
        Type.RelationType row = Type.relationSchema(rows.info().type());
        return row == null ? List.of() : row.columns().stream().map(Type.Column::name).toList();
    }

    private static @Nullable Type type(TypedSpec rows, String column) {
        int at = names(rows).indexOf(column);
        return at < 0 ? null : Type.requireRelationSchema(rows.info().type()).columns().get(at).type();
    }

    private static boolean time(TypedSpec rows, String column) {
        return type(rows, column) == Type.Primitive.DATE_TIME;
    }

    private static boolean temporal(@Nullable Type type) {
        return type instanceof Type.Primitive one && one.isTemporal();
    }

    private static Set<Place> days(Collection<Says> of) {
        return Says.each(of, says -> says.days.keySet());
    }

    private static <T> Set<T> together(Collection<T> a, Collection<T> b) {
        Set<T> all = new LinkedHashSet<>(a);
        all.addAll(b);
        return all;
    }
}
