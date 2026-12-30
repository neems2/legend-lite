// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler.spec;

import com.legend.base.Nullable;
import com.legend.builtin.Pure;
import com.legend.compiler.element.ModelContext;
import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedAccessPointRead;
import com.legend.compiler.spec.typed.TypedAsItStood;
import com.legend.compiler.spec.typed.TypedCDate;
import com.legend.compiler.spec.typed.TypedCLatestDate;
import com.legend.compiler.spec.typed.TypedDeployedRead;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedGetAll;
import com.legend.compiler.spec.typed.TypedJoin;
import com.legend.compiler.spec.typed.TypedJoinSlot;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedNavigate;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedRawSqlRelation;
import com.legend.compiler.spec.typed.TypedSelect;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedTableReference;
import com.legend.compiler.spec.typed.TypedUserCall;
import com.legend.compiler.spec.typed.TypedVariable;
import com.legend.error.LakehouseFeature;
import com.legend.error.NotImplementedException;
import com.legend.error.TypeInferenceException;
import com.legend.model.DatabaseDefinition;
import com.legend.model.FunctionId;
import com.legend.model.IngestDefinition;
import com.legend.protocol.IngestWords;
import com.legend.protocol.spec.DataProductAccessor;
import com.legend.values.PureDateLiteral;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * The rows of a class that are read from an ingest's datasets, at the dates the class is asked with
 * (docs/designs/2026-12-26-bitemporal-milestoning.md, "A class"; register: lakehouse-dated-classes). A dataset counts in
 * batches, so a processing date is applied where the dataset is read, inside whatever the class is mapped to: a filter
 * over a function's rows would come after the function's own {@code latest()} had left out what was open then.
 */
public final class DatedReads {

    private DatedReads() {
    }

    /** A dataset that {@code rows}, a class's or a joined table's, are read from; null where they are of other tables
     *  alone. A table joined to them by the mapping is no part of them: it has dates of its own. */
    public static @Nullable TypedTableReference dataset(ModelContext model, TypedSpec rows) {
        TypedTableReference[] found = new TypedTableReference[1];
        eachTable(rows, table -> {
            if (found[0] == null && dates(model, table).filter(kept -> kept.batches() != null).isPresent()) {
                found[0] = table;
            }
            return table;
        });
        return found[0];
    }

    /** Whether {@code rows} are read, some of them, from a dataset or as a data product is deployed: what is known of them is
     *  asked where they are read ({@link #known}). */
    public static boolean keepBatches(ModelContext model, TypedSpec rows) {
        return dataset(model, rows) != null || !products(rows).isEmpty();
    }

    /** The data products {@code rows} are read from as they are deployed. */
    private static List<TypedDeployedRead> products(TypedSpec rows) {
        List<TypedDeployedRead> found = new ArrayList<>();
        eachRead(rows, read -> {
            if (read instanceof TypedDeployedRead product) {
                found.add(product);
            }
            return read;
        });
        return found;
    }

    /** Whether {@code body}, a function's with every call in it written out, gives the same rows where each dataset it reads
     *  is read as it is known now ({@link #known} at {@code %latest}): each goes through {@code latest()}, with nothing but
     *  filters and a choice of columns between them. Where that is not seen, it does not. */
    public static boolean asKnownNow(ModelContext model, List<TypedSpec> body) {
        return body.stream().allMatch(of -> asKnownNow(model, of, false));
    }

    private static boolean asKnownNow(ModelContext model, TypedSpec of, boolean open) {
        return switch (of) {
            case TypedTableReference table -> open && table.historyOf() == null && table.versions() == null
                    && table.incoming() == null && dataset(model, table) != null;
            case TypedFilter filter -> asKnownNow(model, filter.source(), open || IngestReads.keepsTheOpen(filter.predicate()))
                    && asKnownNow(model, filter.predicate(), false);
            case TypedSelect select -> asKnownNow(model, select.source(), open);
            case TypedVariable variable -> true;
            // a class's rows, a function's that is not written out, and a text's: what they read is not seen here
            case TypedGetAll rows -> false;
            case TypedUserCall call -> false;
            case TypedAccessPointRead read -> false;
            case TypedRawSqlRelation text -> false;
            default -> (!of.children().isEmpty() || Type.relationSchema(of.info().type()) == null)
                    && of.children().stream().allMatch(child -> asKnownNow(model, child, false));
        };
    }

    /** Refuses a business date of {@code rows}, those of {@code of}, where nothing they are read from keeps any, and where a
     *  data product among them does not say which day a row of it holds on. */
    public static void requireBusinessDates(ModelContext model, TypedSpec rows, String of) {
        List<TypedSpec> keep = new ArrayList<>();
        List<String> none = new ArrayList<>();
        eachRead(rows, read -> {
            if (read instanceof TypedDeployedRead product && product.periods() == TypedDeployedRead.Periods.HIDDEN) {
                throw showsNoDays(of, product.of(), product);
            }
            if (keepsBusinessDates(model, read)) {
                keep.add(read);
            } else if (read instanceof TypedDeployedRead product) {
                none.add(product.of());
            } else if (dataset(model, read) instanceof TypedTableReference dataset) {
                none.add(named(dataset));
            }
            return read;
        });
        if (keep.isEmpty() && !none.isEmpty()) {
            throw new NotImplementedException(LakehouseFeature.READING_THE_PAST, "'" + of + "' is asked with a business date,"
                    + " and " + none.getFirst() + " keeps none: it keeps when each row was known, so a class over it is"
                    + " <<temporal.processingtemporal>>, or has no dates");
        }
    }

    /** Whether {@code read}, a table or a deployed product, keeps the dates its rows hold for. */
    private static boolean keepsBusinessDates(ModelContext model, TypedSpec read) {
        return read instanceof TypedDeployedRead product ? product.periods() != TypedDeployedRead.Periods.NONE
                : read instanceof TypedTableReference table && dates(model, table).filter(kept -> kept.business() != null)
                        .isPresent();
    }

    /** The refusal of a business date of {@code rows}, those of {@code product}, which do not say which day each holds on. */
    static NotImplementedException showsNoDays(String of, String product, TypedSpec rows) {
        Type.RelationType row = Type.requireRelationSchema(rows.info().type());
        boolean some = IngestWords.HOLDS.stream().allMatch(day -> row.columns().stream().anyMatch(c -> c.name().equals(day)));
        return new NotImplementedException(LakehouseFeature.READING_THE_PAST, "'" + of + "' is asked with a business"
                + " date, and " + product + (some ? " shows " + IngestWords.LAKE_FROM + " and " + IngestWords.LAKE_THRU
                        + ", and those do not say which day a row of it holds on: its rows are worked out from those of other days too (it"
                        + " joins, ranks, sums or limits them), or it shows as one of the two a date that no dataset keeps there, or"
                        + " a day that its own query writes. Its owner can read with ->asOf(%latest) what the rows are worked out from,"
                        + " or leave that step to whoever reads it, and give another date another name"
                        : " does not say which day a row of it holds on. Its owner can say so in one of two ways: show the columns "
                                + IngestWords.LAKE_FROM + " and " + IngestWords.LAKE_THRU + ", or read its data with ->asOf(%latest)"));
    }

    /** {@code rows}, each dataset and product among them that is read at no date yet as it is known now: what holds on a day
     *  is asked of what is known, so of no row a batch has closed. */
    public static TypedSpec settled(ModelContext model, TypedSpec rows) {
        return eachDataset(model, rows, table -> table.dated() ? table : IngestReads.knownNow(model, table), other -> other,
                product -> product.asked() == TypedDeployedRead.Asked.NOTHING ? known(product, LATEST) : product);
    }

    /** {@code rows}, each dataset among them that is read at no date yet asked for every version it keeps. */
    public static TypedSpec everyVersion(ModelContext model, TypedSpec rows) {
        return eachDataset(model, rows, table -> table.historyOf() != null || table.versions() != null ? table
                : table.asking(TypedTableReference.Versions.EVERY), other -> other, product -> product);
    }

    /** The dates {@code rows} keep that a filter on their columns can ask for, those of a dataset or a data product they are
     *  read from. */
    public static DatabaseDefinition.TableDefinition.Milestoning kept(ModelContext model, TypedSpec rows) {
        boolean[] business = new boolean[1];
        eachRead(rows, read -> {
            business[0] |= read instanceof TypedDeployedRead product ? product.periods() == TypedDeployedRead.Periods.SHOWN
                    : dataset(model, read) != null && keepsBusinessDates(model, read);
            return read;
        });
        return business[0] ? IngestDefinition.KEPT_BY_BOTH : IngestDefinition.KEPT_BY_BATCH;
    }

    /** Whether any of what {@code rows} are read from keeps the dates they hold for. */
    public static boolean keepBusinessDates(ModelContext model, TypedSpec rows) {
        boolean[] any = new boolean[1];
        eachRead(rows, read -> {
            any[0] |= keepsBusinessDates(model, read);
            return read;
        });
        return any[0];
    }

    /** The dates {@code table} keeps: those it declares, or a materialized view's, which is no table a mapping names and
     *  is read inside a function. Whoever dates a read asks here: the model's own answer knows of no view, and a date
     *  asked of one would be passed over without a word. */
    public static Optional<DatabaseDefinition.TableDefinition.Milestoning> dates(ModelContext model,
            TypedTableReference table) {
        Optional<IngestDefinition.View> view = model.findIngestView(table.store(), table.table());
        return view.isEmpty() ? model.findTableMilestoning(table.store(), table.table()) : Optional.of(view.get().ingest()
                .keepsBusinessDates(view.get().dataset()) ? IngestDefinition.KEPT_BY_BOTH : IngestDefinition.KEPT_BY_BATCH);
    }

    /** {@code rows}, read from a dataset or a deployed product, as they were known at {@code date}; {@code other}: how any
     *  other table among them is read then. */
    public static TypedSpec known(ModelContext model, TypedSpec rows, TypedSpec date, UnaryOperator<TypedSpec> other) {
        boolean now = date instanceof TypedCLatestDate;
        TypedSpec by = now ? date : oneDate(model, rows, date);
        return eachDataset(model, rows, table -> now ? IngestReads.knownNow(model, table) : IngestReads.known(model, table, by),
                other, product -> known(product, by));
    }

    /** {@code product}'s rows as they were known at {@code date}: its own where they are those known now, else its second
     *  form's. */
    private static TypedDeployedRead known(TypedDeployedRead product, TypedSpec date) {
        if (product.asked() != TypedDeployedRead.Asked.NOTHING) {
            throw new NotImplementedException(LakehouseFeature.READING_THE_PAST, "a class is asked with a processing date, and"
                    + " what it is mapped to reads " + product.accessPoint() + ", which is as of a time already: read the access"
                    + " point itself there, and the class's date says as of when");
        }
        return date instanceof TypedCLatestDate && product.asKnownNow() ? product
                : secondForm(product).knownAt(ofAllTime(date), LAST_DAY);
    }

    private static TypedDeployedRead secondForm(TypedDeployedRead product) {
        if (product.asOf().name() == null) {
            throw noSecondForm(product.of(), java.util.Objects.requireNonNull(product.asOf().none()));
        }
        return product;
    }

    private static NotImplementedException noSecondForm(String accessPoint, String why) {
        return new NotImplementedException(LakehouseFeature.READING_THE_PAST, accessPoint + " can be read as it is now, and"
                + " not as it was known at a time: " + why);
    }

    /** What {@code body}, an access point's query, asks for beside the rows it reads, which no time the rows were known at
     *  says: the clock, who is reading, a value drawn afresh; null where it asks for none. */
    public static @Nullable String asksBeside(List<TypedSpec> body) {
        if (calls(body, call -> CLOCK.contains(call.callee().id()) || TODAY_UNLESS_GIVEN.contains(call.callee().id()) && call.args()
                .size() == 1)) {
            return "its query asks for today's date or the time, and those are of the reading, not of a time before it";
        }
        return calls(body, call -> READER.contains(call.callee().id())) ? "its query asks who is reading"
                : calls(body, UserCallInliner::isADraw) ? "its query draws a value afresh at each reading" : null;
    }

    private static final List<FunctionId> CLOCK = FunctionId.all(Pure.AT_DATE_TODAY, Pure.AT_DATE_NOW,
            Pure.AT_DATE_FIRST_DAY_OF_THIS_MONTH, Pure.AT_DATE_FIRST_DAY_OF_THIS_QUARTER, Pure.AT_DATE_FIRST_DAY_OF_THIS_YEAR);
    /** Those that count from today where no date is given to them. */
    private static final List<FunctionId> TODAY_UNLESS_GIVEN = FunctionId.all(Pure.AT_DATE_MOST_RECENT_DAY_OF_WEEK,
            Pure.AT_DATE_PREVIOUS_DAY_OF_WEEK);
    private static final List<FunctionId> READER = FunctionId.all(Pure.AT_RUNTIME_CURRENT_USER_ID,
            Pure.AT_CORE_RUNTIME_CURRENT_USER_ID);

    private static boolean calls(List<TypedSpec> body, Predicate<TypedNativeCall> any) {
        return body.stream().anyMatch(of -> of.anyNode(n -> n instanceof TypedNativeCall call && any.test(call)));
    }

    /** {@code rows}, read from a dataset: each version known at some time from {@code start} to {@code end}. */
    public static TypedSpec knownBetween(ModelContext model, TypedSpec rows, TypedSpec start, TypedSpec end,
            UnaryOperator<TypedSpec> other) {
        TypedSpec from = oneDate(model, rows, start);
        TypedSpec to = oneDate(model, rows, end);
        return eachDataset(model, rows, table -> IngestReads.knownBetween(model, table, from, to), other, product -> {
            throw new NotImplementedException(LakehouseFeature.READING_THE_PAST, product.of() + " is read as it was"
                    + " known at one time, and not between two");
        });
    }

    // ---- a business date

    /** What stands for the rows with no end, and for all that is known, where a second form is asked: no batch is recorded
     *  after it, and only a row with no end holds on it. */
    private static final TypedCDate LAST_DAY = new TypedCDate(PureDateLiteral.parse("9999-12-31"), ExprType.one(
            Type.Primitive.STRICT_DATE));
    private static final TypedCLatestDate LATEST = new TypedCLatestDate(ExprType.one(Type.Primitive.LATEST_DATE));

    private static TypedSpec ofAllTime(TypedSpec date) {
        return date instanceof TypedCLatestDate ? LAST_DAY : date;
    }

    /** How {@code rows} are asked for a business date: those that hold then by their columns {@code from} and {@code thru}. */
    public interface Holding {
        TypedSpec of(TypedSpec rows, String from, String thru);
    }

    /** {@code rows}, those of {@code of}, asked at the business date {@code day}, null where they are asked between two: each
     *  dataset and each product where it is read ({@link BusinessDay}), by {@code holding}, or in place of the {@code
     *  asOf(%latest)} it asks itself; {@code other}: how any other table among them is asked. */
    public static TypedSpec trueOn(ModelContext model, TypedSpec rows, @Nullable TypedSpec day, String of, Holding holding,
            UnaryOperator<TypedSpec> other) {
        boolean theirOwn = day != null && day.anyNode(TypedPropertyAccess.class::isInstance);
        if (day == null || theirOwn) {
            requireNoDayOfTheirOwn(rows, of);
        }
        if (theirOwn) {
            requireDaysOfEachRow(model, rows, of);
        }
        return BusinessDay.asked(model, rows, of, new BusinessDay.Asks() {
            @Override
            public TypedSpec ofRows(TypedSpec those, String from, String thru) {
                TypedFilter asked = (TypedFilter) holding.of(those, from, thru);
                return new TypedFilter(asked.source(), asked.predicate(), asked.info(), TypedFilter.Stamp.HOLDS);
            }

            @Override
            public TypedSpec inItsPlace(TypedSpec asks) {
                return day == null || day instanceof TypedCLatestDate ? asks : trueOn(model, asks, day);
            }

            @Override
            public TypedSpec ofATable(TypedSpec table) {
                return other.apply(table);
            }
        }, theirOwn);
    }

    /** Refuses {@code rows}, those of {@code of}, asked for a day of each row's own, where a row does not say from when until
     *  when it holds. */
    public static void requireDaysOfEachRow(ModelContext model, TypedSpec rows, String of) {
        if (BusinessDay.shown(model, List.of(rows)).periods() != TypedDeployedRead.Periods.SHOWN) {
            throw new NotImplementedException(LakehouseFeature.READING_THE_PAST, "'" + of + "' is asked with a business date"
                    + " that is each row's own, and what it is mapped to does not show " + IngestWords.LAKE_FROM + " and "
                    + IngestWords.LAKE_THRU + " of all that it reads: ask for one date, or map the class to rows that show them");
        }
    }

    /** Whether {@code n} asks {@code asOf(%latest)} of the rows under it, in a function's words or in a deployed product's. */
    private static boolean asksOneDay(TypedSpec n) {
        return n instanceof TypedDeployedRead product ? product.asksOneDay() && product.asked() != TypedDeployedRead.Asked.KNOWN_AND_DAY
                : IngestReads.asksForNoEnd(n);
    }

    /** {@code asks}, which asks {@code asOf(%latest)}, asking for {@code day} instead. */
    private static TypedSpec trueOn(ModelContext model, TypedSpec asks, TypedSpec day) {
        return switch (asks) {
            case TypedDeployedRead product -> trueOn(product, day);
            case TypedAsItStood product -> product.rewriteNodes(n -> true, n -> asksOneDay(n) ? trueOn(model, n, day) : n);
            default -> IngestReads.holdsOn(model, asks, day);
        };
    }

    private static TypedSpec trueOn(TypedDeployedRead product, TypedSpec day) {
        return (product.asked() == TypedDeployedRead.Asked.NOTHING ? secondForm(product).knownAt(LAST_DAY, LAST_DAY) : product)
                .trueOn(day);
    }

    static NotImplementedException ofADayAlready(String accessPoint) {
        return new NotImplementedException(LakehouseFeature.READING_THE_PAST, "a class is asked with a business date, and"
                + " what it is mapped to reads " + accessPoint + ", which is of a day already: read the access"
                + " point itself there, and the class's date says which day");
    }

    /** Refuses {@code rows}, those of {@code of}, asked for more than one day, or for a day of each row's own, where what they
     *  are read through asks {@code asOf(%latest)}, which stands for one day of all its rows. */
    public static void requireNoDayOfTheirOwn(TypedSpec rows, String of) {
        String[] asks = new String[1];
        eachNode(rows, n -> {
            if (asksOneDay(n)) {
                asks[0] = n instanceof TypedDeployedRead product ? product.of() : "what it is mapped to";
            }
            return n;
        });
        if (asks[0] != null) {
            throw new NotImplementedException(LakehouseFeature.READING_THE_PAST, "'" + of + "' is asked between two business"
                    + " dates, or with one that is each row's own, and " + asks[0] + " gives the rows of one day (it asks"
                    + " asOf(%latest)): ask for one date, or map the class to rows that show " + IngestWords.LAKE_FROM + " and "
                    + IngestWords.LAKE_THRU + " and ask for no day");
        }
    }

    /** Whether {@code body}, an access point's function once it stands on the tables it reads, asks {@code asOf(%latest)}. */
    public static boolean asksOneDay(List<TypedSpec> body) {
        return body.stream().anyMatch(n -> n.anyNode(DatedReads::asksOneDay));
    }

    /** What the rows of {@code body}, an access point's function once it stands on the tables it reads, say of the business
     *  dates its datasets keep. */
    public static TypedDeployedRead.Periods periods(ModelContext model, List<TypedSpec> body) {
        return shown(model, body).periods();
    }

    /** The columns by which the rows of {@code body} say a day of theirs, {@code LAKE_FROM} and {@code LAKE_THRU} among them. */
    public static List<String> days(ModelContext model, List<TypedSpec> body) {
        return shown(model, body).days();
    }

    /** What settles an access point whose function is {@code body} for whoever reads it, as it is deployed or from its tables. */
    static BusinessDay.Shown shown(ModelContext model, List<TypedSpec> body) {
        // one that calls two of its columns so says a day of its rows, whether or not a dataset keeps it
        Type.RelationType row = Type.relationSchema(body.getLast().info().type());
        boolean says = row != null && IngestWords.HOLDS.stream().allMatch(day -> row.columns().stream().anyMatch(c -> c.name().equals(day)
                && c.type() == Type.Primitive.DATE_TIME));
        boolean keeps = body.stream().anyMatch(n -> n.anyNode(read -> (read instanceof TypedDeployedRead || dataset(model, read) != null)
                && (says || keepsBusinessDates(model, read))));
        return keeps ? BusinessDay.shown(model, body) : new BusinessDay.Shown(TypedDeployedRead.Periods.NONE, List.of());
    }

    /** {@link #shown} of the access point {@code read}: of what is behind it, whatever that is read through. */
    static BusinessDay.Shown shown(ModelContext model, TypedAsItStood read) {
        return shown(model, List.of(inPlace(read.source())));
    }

    // ---- an access point's second form, asked by its name

    /** {@code rows}, each access point among them that is read by its second form ({@link TypedAsItStood}) read so: once what
     *  it reads stands on its tables. One that is not inlined is refused as such, where it is met. */
    public static TypedSpec asTheyStood(ModelContext model, TypedSpec rows) {
        return rows.rewriteNodes(n -> true, n -> n instanceof TypedAsItStood read && !read.dates().isEmpty()
                && !read.source().anyNode(TypedAccessPointRead.class::isInstance) ? asItStood(model, read) : n);
    }

    /** {@code rows}, with those of each access point that is read from its tables in its place, once no date is left to ask of
     *  it. */
    public static TypedSpec inPlace(TypedSpec rows) {
        return inPlace(rows, read -> true);
    }

    /** {@link #inPlace(TypedSpec)}, of each access point that has no dataset's business dates behind it. */
    public static TypedSpec undatedInPlace(ModelContext model, TypedSpec rows) {
        return inPlace(rows, read -> shown(model, read).periods() == TypedDeployedRead.Periods.NONE);
    }

    private static TypedSpec inPlace(TypedSpec rows, Predicate<TypedAsItStood> which) {
        return rows.rewriteNodes(n -> true, n -> n instanceof TypedAsItStood read && read.dates().isEmpty() && which.test(read)
                ? read.source() : n);
    }

    /** {@code read}'s rows: each dataset as it was known at its time, and as was true on its day where the access point asks
     *  {@code asOf(%latest)}. */
    private static TypedSpec asItStood(ModelContext model, TypedAsItStood read) {
        String asks = asksBeside(List.of(read.source()));
        if (asks != null) {
            throw noSecondForm(read.accessPoint().substring(0, read.accessPoint().length() - DataProductAccessor.AS_OF.length()),
                    asks);
        }
        for (TypedSpec date : read.dates()) {
            if (date instanceof TypedCDate written && written.value().strictDatePart() == null) {
                throw new TypeInferenceException(read.accessPoint() + " takes a day or a time, as %2026-11-25: %"
                        + written.value().canonicalText() + " names no day");
            }
        }
        boolean takesADay = read.source().anyNode(DatedReads::asksOneDay);
        if (takesADay != (read.dates().size() == 2)) {
            throw new TypeInferenceException(read.accessPoint() + (takesADay ? " takes the day its rows were true on after the"
                    + " time they were known at, since its access point asks asOf(%latest): give both ("
                    : " takes no day, since its access point does not ask asOf(%latest): give the time alone (")
                    + DataProductAccessor.KNOWN_AT + (takesADay ? ", "
                            + DataProductAccessor.TRUE_ON : "") + ")");
        }
        TypedSpec time = ofAllTime(read.dates().getFirst());
        TypedSpec rows = read.source().rewriteNodes(n -> true, n -> n instanceof TypedDeployedRead product ? known(product, time)
                : n);
        if (takesADay && !(read.dates().getLast() instanceof TypedCLatestDate)) {
            TypedSpec day = read.dates().getLast();
            rows = rows.rewriteNodes(n -> true, n -> asksOneDay(n) ? trueOn(model, n, day) : n);
            rows = rows instanceof TypedAsItStood ? new TypedAsItStood(read.accessPoint(), rows, List.of(), read.info()) : rows;
        }
        return IngestReads.allKnownAt(model, rows, time);
    }

    /** The refusal of a processing date of {@code rows} that another row gives, or a list of dates. */
    public static NotImplementedException manyDates(ModelContext model, TypedSpec rows) {
        List<TypedDeployedRead> products = products(rows);
        TypedTableReference dataset = dataset(model, rows);
        return new NotImplementedException(LakehouseFeature.READING_THE_PAST, "a processing date that is each row's own"
                + " is not read yet from " + (dataset == null ? products.getFirst().of() : named(dataset)) + ": its batch is looked up once a query, so give one date for"
                + " all of them (a date, %latest, or a parameter)");
    }

    /** The refusal of the times a row of {@code dataset} was known from and until ({@code milestoning.in}, {@code .out},
     *  or its own {@code processingDate} among every version). */
    public static NotImplementedException noTimesOfItsOwn(String of, String read) {
        return new NotImplementedException(LakehouseFeature.READING_THE_PAST, "'" + read + "' of '" + of + "' is not read"
                + " yet: its rows are a dataset's, which keeps the numbers of the batches a row came in with and stood until,"
                + " LAKE_IN_ID and LAKE_OUT_ID, and no times");
    }

    /** What stands for the column of a time a row was known from or until where its table keeps batches: no column's name. */
    public static final String NO_TIME = "";

    private static TypedSpec oneDate(ModelContext model, TypedSpec rows, TypedSpec date) {
        if (date instanceof TypedCDate written && written.value().strictDatePart() == null) {
            throw new NotImplementedException(LakehouseFeature.READING_THE_PAST, "the processing date %"
                    + written.value().canonicalText() + " names no day: a dataset is read as it was known at a day or a"
                    + " time");
        }
        if (date.anyNode(n -> n instanceof TypedPropertyAccess)) {
            throw manyDates(model, rows);
        }
        return date;
    }

    private static String named(TypedTableReference dataset) {
        return "the dataset " + dataset.table() + " of " + dataset.store();
    }

    private static TypedSpec eachDataset(ModelContext model, TypedSpec rows, Function<TypedTableReference, TypedSpec> its,
            UnaryOperator<TypedSpec> other, Function<TypedDeployedRead, TypedSpec> deployed) {
        return eachRead(rows, read -> read instanceof TypedDeployedRead product ? deployed.apply(product)
                : read instanceof TypedTableReference table && dataset(model, table) != null ? its.apply(table)
                        : other.apply(read));
    }

    private static TypedSpec eachTable(TypedSpec rows, Function<TypedTableReference, TypedSpec> read) {
        return eachRead(rows, of -> of instanceof TypedTableReference table ? read.apply(table) : of);
    }

    /** {@code rows} rewritten from the bottom up by {@code rule}, but for what the mapping joins to them ({@link #eachRead}). */
    private static TypedSpec eachNode(TypedSpec rows, UnaryOperator<TypedSpec> rule) {
        return rule.apply(switch (rows) {
            case TypedJoin join when !join.userCondition() -> firstNode(join, rule);
            case TypedJoinSlot slot -> firstNode(slot, rule);
            case TypedNavigate step -> firstNode(step, rule);
            default -> rows.mapChildren(child -> eachNode(child, rule));
        });
    }

    private static TypedSpec firstNode(TypedSpec step, UnaryOperator<TypedSpec> rule) {
        List<TypedSpec> of = new ArrayList<>(step.children());
        of.set(0, eachNode(of.getFirst(), rule));
        return step.withChildren(of);
    }

    private static TypedSpec eachRead(TypedSpec rows, UnaryOperator<TypedSpec> read) {
        return switch (rows) {
            case TypedTableReference table -> read.apply(table);
            case TypedDeployedRead product -> read.apply(product);
            // what the mapping joins to the rows, and not a function's own join
            case TypedJoin join when !join.userCondition() -> first(join, read);
            case TypedJoinSlot slot -> first(slot, read);
            case TypedNavigate step -> first(step, read);
            default -> rows.mapChildren(child -> eachRead(child, read));
        };
    }

    private static TypedSpec first(TypedSpec step, UnaryOperator<TypedSpec> read) {
        List<TypedSpec> of = new ArrayList<>(step.children());
        of.set(0, eachRead(of.getFirst(), read));
        return step.withChildren(of);
    }
}
