// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.base.Nullable;
import com.legend.exec.DeployedAccessPoints.Project;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A CLASS WITH A BUSINESS DATE OVER ROWS OF ANY SHAPE (register: lakehouse-dated-classes): shapes made up of a few parts, each
 * asked for a day on DuckDB and on Postgres, over the tables and over data products. The right answer is that of the same shape
 * over plain rows: at each place those of the day alone; but every period where a step works with that place's days, and then
 * the day is asked right after the step; and every period where the query itself picks its rows. A shape is right on both
 * databases, or refused on both in the same words. Beside that, {@link #sameHoweverItIsWritten} needs no right answer, so it is
 * asked of queries that nobody wrote as well ({@link Mix}).
 */
class DeployedAccessPointsShapesTest {

    @TempDir
    Path dir;

    private static final String NO_END = "9999-12-31T23:59:59";

    /** A day with periods before it and after, now, and one before the first load. */
    private static final List<String> DAYS = List.of("2026-11-25", "latest", "2026-10-31");

    /** What a place reads: what is held, and what it costs, each by its periods and on the last day alone; what it costs with a
     *  date of the cost's own, no day of its period; and what was filled, which has no days. */
    private enum Read {
        HELD("#I{%1$s::Holdings.HOLDING}#->latest()->select(~[ID, QTY, LAKE_FROM, LAKE_THRU])", true),
        HELD_LAST("#I{%1$s::Holdings.HOLDING}#->asOf(%%latest)->select(~[ID, QTY])", false),
        COST("#I{%1$s::Positions.POSITION}#->latest()->select(~[ID, QTY, LAKE_FROM, LAKE_THRU])", true),
        COST_LAST("#I{%1$s::Positions.POSITION}#->asOf(%%latest)->select(~[ID, QTY])", false),
        DUE("#I{%1$s::Positions.POSITION}#->latest()->select(~[ID, QTY, DUE, LAKE_FROM, LAKE_THRU])", true),
        FILLED("#I{%1$s::Fills.FILL}#->latest()->select(~[SYMBOL, QTY])->rename(~SYMBOL, ~ID)", false);

        final String rows;
        final boolean days;

        Read(String rows, boolean days) {
            this.rows = rows;
            this.days = days;
        }

        String named() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** The rows of {@code day}, or every one where that is null, written out. */
        String plain(@Nullable String day) {
            StringBuilder rows = new StringBuilder("#TDS{ID:String[0..1], QTY:Integer[0..1]" + (this == DUE ? ", DUE:DateTime[0..1]" : "")
                    + (days ? ", LAKE_FROM:DateTime[0..1], LAKE_THRU:DateTime[0..1]" : ""));
            for (String row : told()) {
                List<String> cells = List.of(row.split(", ", -1));
                String thru = cells.size() < 4 ? "" : cells.get(3);
                if (cells.size() < 4 || day == null || (day.equals("latest") ? thru.isEmpty() : cells.get(2).compareTo(day) <= 0
                        && (thru.isEmpty() || day.compareTo(thru) < 0))) {
                    rows.append('\n').append(cells.get(0)).append(", ").append(cells.get(1)).append(this != DUE ? "" : ", " + due(cells
                            .get(1)) + "T00:00:00").append(!days ? "" : ", " + cells.get(2)
                            + "T00:00:00, " + (thru.isEmpty() ? NO_END : thru + "T00:00:00"));
                }
            }
            return rows + "}#";
        }

        private List<String> told() {
            return switch (this) {
                case HELD, HELD_LAST -> List.of("AAA, 100, 2026-11-01, 2026-11-15", "AAA, 120, 2026-11-15, 2026-12-01",
                        "AAA, 150, 2026-12-01, ", "BBB, 11, 2026-11-01, ", "CCC, 7, 2026-11-01, 2026-11-10");
                case COST, COST_LAST, DUE -> List.of("AAA, 10, 2026-11-01, 2026-11-20", "AAA, 12, 2026-11-20, 2026-12-05",
                        "AAA, 13, 2026-12-05, ", "BBB, 5, 2026-12-01, ");
                case FILLED -> List.of("AAA, 8", "AAA, 2");
            };
        }

        /** The date of a cost: in its own period, in the next, or before it. */
        static String due(String cost) {
            return switch (cost) {
                case "10" -> "2026-11-18";
                case "12" -> "2026-12-20";
                case "13" -> "2026-12-10";
                default -> "2026-11-14";
            };
        }
    }

    private static void land(Project p) throws Exception {
        String file = "ID,AS_OF,QTY,GONE\n";
        p.load("Holdings", "HOLDING", file + "AAA,2026-11-01,100,N\nBBB,2026-11-01,11,N\nCCC,2026-11-01,7,N\n");
        p.load("Holdings", "HOLDING", file + "AAA,2026-11-15,120,N\nCCC,2026-11-10,,Y\n");
        p.load("Holdings", "HOLDING", file + "AAA,2026-12-01,150,N\n");
        for (String cost : List.of("AAA,2026-11-01,10\nBBB,2026-12-01,5\n", "AAA,2026-11-20,12\n", "AAA,2026-12-05,13\n")) {
            p.load("Positions", "POSITION", "ID,AS_OF,QTY,DUE\n" + String.join("\n", cost.lines().map(row -> row + "," + Read.due(row
                    .substring(row.lastIndexOf(',') + 1)) + "T00:00:00").toList()) + "\n");
        }
        p.load("Fills", "FILL", "ID,DESK,SYMBOL,DAY,QTY,PX,FEE,LOT,RATE\n1,A,AAA,,8,,,,\n2,A,AAA,,2,,,,\n");
    }

    // ---- the shapes

    /**
     * What the rows of {@code reads}, <0> and <1> in {@code text}, are made into. {@code days}: whether it shows the days of the
     * first. {@code asked}: the places whose day is asked after a step that works with it. {@code said}: those of which every
     * period is read, since the other's rows say which. {@code refused}: whether nothing says whose day is asked. {@code same}:
     * other ways to write it, each with what it is.
     */
    private record Base(String name, String text, List<Read> reads, boolean days, Set<Integer> asked, Set<Integer> said, boolean refused,
            Map<String, String> same) {
    }

    /** A step; {@code days}: whether it works with the days of rows that it puts together or beside one another;
     *  {@code keeps}: whether it leaves the days there; {@code looksUp}: what it reads, as <+>, of which its rows say which. */
    private record Step(String name, String text, boolean days, boolean keeps, @Nullable Read looksUp) {
        Step(String name, String text, boolean days, boolean keeps) {
            this(name, text, days, keeps, null);
        }
    }

    private static final String AT_FIRST = "($p.ID == $r.ID) && ($p.LAKE_FROM <= $r.LAKE_FROM) && ($p.LAKE_THRU > $r.LAKE_FROM)";
    private static final String BY_START = "[~LAKE_FROM->ascending(), ~O<n>->ascending(), ~QTY->ascending()]";

    private static final Step RENAMED = new Step("renamed", "->rename(~QTY, ~Q9)->rename(~Q9, ~QTY)", false, true),
            DROPPED = new Step("dropped", "->select(~[ID, QTY, OTHER])", false, false),
            WITH_NO_END = new Step("with_no_end", "->filter(r|$r.LAKE_THRU == %" + NO_END + ")", false, true),
            SINCE = new Step("since", "->filter(r|$r.LAKE_FROM >= %2026-11-10T00:00:00)", false, true),
            ABOVE = new Step("above", "->filter(r|$r.QTY > 10)", false, true),
            GROUPED = new Step("grouped", "->groupBy(~[ID], ~[QTY: r|$r.QTY : y|$y->sum(), OTHER: r|$r.OTHER : y|$y->count()])", false,
                    false),
            GROUPED_BY_DAYS = new Step("grouped_by_days", "->groupBy(~[ID, LAKE_FROM, LAKE_THRU], ~[QTY: r|$r.QTY : y|$y->sum(),"
                    + " OTHER: r|$r.OTHER : y|$y->count()])", true, true),
            DAYS_COUNTED = new Step("days_counted", "->groupBy(~[ID], ~[QTY: r|$r.QTY : y|$y->sum(), OTHER: r|$r.LAKE_FROM :"
                    + " y|$y->count()])", true, false),
            BEFORE = new Step("before", "->rename(~OTHER, ~O<n>)->extend(over(~ID, " + BY_START + "), ~OTHER: {p, w, r|"
                    + "$p->lag($r).QTY})", true, true),
            RUNNING = new Step("running", "->rename(~OTHER, ~O<n>)->extend(over(~ID, " + BY_START + ", rows(unbounded(), 0)),"
                    + " ~[OTHER: {p, w, r|$r.QTY} : y|$y->sum()])", true, true),
            RANKED = new Step("ranked", "->rename(~OTHER, ~O<n>)->extend(over(~QTY->descending()), ~OTHER: {p, w, r|$p->rank($w, $r)})",
                    false, true),
            LOOKED_UP = new Step("looked_up", "->rename(~OTHER, ~O<n>)->extend(~OTHER: r|<+>->filter(p|" + AT_FIRST + ")->map(p|$p.QTY)"
                    + "->toOne())", false, true, Read.COST),
            WITH_A_COST = new Step("with_a_cost", "->filter(r|<+>->exists(p|" + AT_FIRST + "))", false, true, Read.COST),
            WITH_NO_COST = new Step("with_no_cost", "->filter(r|<+>->filter(p|" + AT_FIRST + ")->isEmpty())", false, true, Read.COST),
            NOT_THE_FIRST = new Step("not_the_first", "->filter(r|$r.LAKE_FROM->in(<+>->map(p|$p.LAKE_THRU)))", false, true, Read.HELD),
            DUE_AFTER = new Step("due_after", "->filter(r|<+>->exists(p|($p.ID == $r.ID) && ($p.DUE >= $r.LAKE_FROM)))", false, true,
                    Read.DUE),
            LARGEST = new Step("largest", "->sort([~QTY->descending(), ~ID->ascending(), ~OTHER->ascending()])->limit(1)", false, true),
            NEWEST = new Step("newest", "->sort([~LAKE_FROM->descending(), ~ID->ascending(), ~OTHER->ascending()])->limit(1)", true, true),
            NAMES = new Step("names", "->select(~[ID])->distinct()->extend(~[QTY: r|0, OTHER: r|0])", false, false);

    private static final List<Step> EACH_ROW = List.of(RENAMED, DROPPED, WITH_NO_END, SINCE, ABOVE, LOOKED_UP, WITH_A_COST, WITH_NO_COST,
            NOT_THE_FIRST, DUE_AFTER);
    private static final List<Step> ACROSS = List.of(GROUPED, GROUPED_BY_DAYS, DAYS_COUNTED, BEFORE, RUNNING, RANKED, LARGEST, NEWEST, NAMES);

    private static final String BESIDE = "->rename(~ID, ~I2)->rename(~QTY, ~OTHER)";
    private static final String ITS_DAYS = "->rename(~LAKE_FROM, ~F2)->rename(~LAKE_THRU, ~T2)";

    private static List<Base> bases() {
        List<Base> all = new ArrayList<>();
        for (Read one : List.of(Read.HELD, Read.HELD_LAST)) {
            all.add(new Base(one.named(), "<0>->extend(~OTHER: r|0)", List.of(one), one.days, Set.of(0), Set.of(), false, !one.days ? Map.of()
                    : Map.of("renamed", "<0>" + BY_OTHER_NAMES + "->extend(~OTHER: r|0)" + BY_THEIR_OWN)));
        }
        for (String kind : List.of("INNER", "LEFT", "RIGHT", "FULL")) {
            for (Read left : List.of(Read.HELD, Read.HELD_LAST, Read.FILLED)) {
                for (Read right : List.of(Read.COST, Read.COST_LAST, Read.FILLED)) {
                    if (left != right) {
                        all.add(joined(kind, "", left, right, "", Set.of(), false));
                    }
                }
            }
            all.add(joined(kind, "", Read.HELD, Read.HELD, "", Set.of(), false));
            boolean kept = kind.equals("RIGHT") || kind.equals("FULL");
            // the rows of the one say which of the other's: both ends of a period, or the same day
            all.add(joined(kind, "_meeting", Read.HELD, Read.COST, " && ($a.LAKE_FROM < $b.T2) && ($b.F2 < $a.LAKE_THRU)", Set.of(1), kept));
            all.add(joined(kind, "_at_first", Read.HELD, Read.COST, " && ($b.F2 <= $a.LAKE_FROM) && ($b.T2 > $a.LAKE_FROM)", Set.of(1), kept));
            all.add(joined(kind, "_next_to", Read.HELD, Read.HELD, " && ($a.LAKE_FROM == $b.T2)", Set.of(1), kept));
            all.add(joined(kind, "_when_due", Read.DUE, Read.HELD, " && ($b.F2 <= $a.DUE) && ($b.T2 > $a.DUE)", Set.of(1), kept));
            // one end says neither which row nor whose day
            all.add(joined(kind, "_until", Read.HELD, Read.HELD, " && ($b.T2 <= $a.LAKE_FROM)", Set.of(), true));
            all.add(joined(kind, "_before_due", Read.DUE, Read.HELD, " && ($b.F2 <= $a.DUE)", Set.of(), true));
            // a date that is no day of a period names no row of it
            all.add(joined(kind, "_due_after", Read.HELD, Read.DUE, " && ($a.LAKE_FROM <= $b.DUE)", Set.of(), false));
        }
        for (Read left : List.of(Read.HELD, Read.HELD_LAST)) {
            for (Read right : List.of(Read.COST, Read.COST_LAST, Read.FILLED, Read.HELD)) {
                boolean days = left.days && right.days;
                String same = days ? "" : "->select(~[ID, QTY])";
                all.add(new Base(left.named() + "_and_" + right.named(), "<0>" + same + "->extend(~OTHER: r|0)->concatenate(<1>" + same
                        + "->extend(~OTHER: r|1))", List.of(left, right), days, Set.of(0, 1), Set.of(), false, Map.of()));
            }
        }
        return all;
    }

    private static final String BY_OTHER_NAMES = "->rename(~LAKE_FROM, ~F1)->rename(~LAKE_THRU, ~T1)",
            BY_THEIR_OWN = "->rename(~F1, ~LAKE_FROM)->rename(~T1, ~LAKE_THRU)";

    /** {@code on}: what the join asks beside the symbol. An inner join says as much with its sides the other way round, with a filter
     *  after it, and with a filter of a column that says whether it is so. */
    private static Base joined(String kind, String how, Read left, Read right, String on, Set<Integer> said, boolean refused) {
        String its = "<1>" + BESIDE + (right.days ? ITS_DAYS : ""), join = ", JoinKind." + kind + ", {a, b|($a.ID == $b.I2)";
        Map<String, String> same = new LinkedHashMap<>();
        if (left.days) {
            same.put("renamed", "<0>" + BY_OTHER_NAMES + "->join(" + its + join + on.replace("$a.LAKE_FROM", "$a.F1").replace("$a.LAKE_THRU",
                    "$a.T1") + "})" + BY_THEIR_OWN);
        }
        same.put("prefixed", "<0>->join(" + its + join + on + "}, 'b_')->rename(~b_OTHER, ~OTHER)");
        if (kind.equals("INNER")) {
            same.put("turned", its + "->join(<0>" + join.replace("{a, b|", "{b, a|") + on + "})");
            if (!on.isEmpty()) {
                String filter = on.substring(4).replaceAll("[$][ab]", "\\$r");
                same.put("filtered", "<0>->join(" + its + join + "})->filter(r|" + filter + ")");
                same.put("worked_out", "<0>->join(" + its + join + "})->extend(~MET: r|" + filter + ")->filter(r|$r.MET->toOne())");
            }
        }
        return new Base(left.named() + "_" + kind.toLowerCase(Locale.ROOT) + "_" + right.named() + how, "<0>->join(" + its + join + on + "})",
                List.of(left, right), left.days, Set.of(0), said, refused, same);
    }

    /** {@code plain}: the same over plain rows, on each day; none where it is to be refused, and null where nobody has said what is
     *  right. {@code asked}: whether a refusal is an answer to it, for it works with the days of several. {@code same}: other ways to
     *  write it. */
    private record Shape(String name, String text, List<Read> reads, boolean days, @Nullable Map<String, String> plain, boolean asked, int steps,
            Map<String, String> same) {
        /** Whether it reads one relation at two places. */
        boolean twice() {
            return plain != null && reads.size() == 2 && reads.get(0) == reads.get(1);
        }

        List<Form> forms() {
            return twice() ? List.of(Form.TABLES, Form.ITSELF) : steps == 0 || (EVERY || reads.size() == 1) && steps < 2 ? List.of(Form
                    .values()) : List.of(Form.TABLES, Form.PRODUCTS);
        }

        String of(Form form) {
            return of(text, form);
        }

        String of(String text, Form form) {
            String rows = text;
            for (int place = 0; place < reads.size(); place++) {
                rows = rows.replace("<" + place + ">", form == Form.PRODUCTS ? "#P{%1$s::Desk." + reads.get(place).named() + "}#" : reads
                        .get(place).rows);
            }
            return rows;
        }
    }

    /** What a class reads a shape of: the tables, a product of each place, or one product that is the shape. */
    private enum Form { TABLES, PRODUCTS, ITSELF }

    /** Every base alone and with one step after it, a right or a full join with a few of them; and every two steps after rows with
     *  days and after one base more. */
    private static List<Shape> shapes() {
        List<List<Step>> two = new ArrayList<>();
        for (List<Step> firsts : List.of(EACH_ROW, ACROSS)) {
            firsts.forEach(first -> ACROSS.forEach(then -> two.add(List.of(first, then))));
        }
        List<Base> bases = bases();
        List<Shape> all = new ArrayList<>();
        for (int b = 0; b < bases.size(); b++) {
            List<List<Step>> steps = new ArrayList<>(List.of(List.of()));
            boolean few = !EVERY && bases.get(b).name.matches(".*_(right|full)_.*");
            for (List<Step> each : few ? List.of(List.of(DROPPED, GROUPED, BEFORE, NEWEST)) : List.of(EACH_ROW, ACROSS)) {
                each.forEach(step -> steps.add(List.of(step)));
            }
            for (int i = 0; i < two.size(); i++) {
                if (EVERY || i % bases.size() == b || b == 0) {
                    steps.add(two.get(i));
                }
            }
            for (List<Step> its : steps) {
                Shape shape = shape(bases.get(b), its);
                if (shape != null) {
                    all.add(shape);
                }
            }
        }
        Random random = new Random(SEED);
        for (int i = 0; i < (EVERY ? 1000 : 150); i++) {
            all.add(new Mix(random).shape("mix" + i));
        }
        return all;
    }

    /** Every step and every two after every base, and more of those that nobody wrote: 10,009 shapes in a quarter of an hour, with
     *  {@code --jvmopt=-Xmx1200m --test_timeout=3600}. Set by hand, for a change of the rule. */
    private static final boolean EVERY = false;
    private static final int SEED = 7;

    /** {@code base} with {@code steps} after it; null where one reads a day that is no longer there. */
    private static @Nullable Shape shape(Base base, List<Step> steps) {
        boolean days = base.days;
        int last = -1;
        StringBuilder all = new StringBuilder();
        List<Read> reads = new ArrayList<>(base.reads);
        Set<Integer> said = new LinkedHashSet<>(base.said);
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < steps.size(); i++) {
            Step step = steps.get(i);
            if (!days && step.text.contains("LAKE_")) {
                return null;
            }
            last = step.days ? i : last;
            days &= step.keeps;
            String text = step.text.replace("<n>", String.valueOf(i));
            if (step.looksUp != null) {
                text = text.replace("<+>", "<" + reads.size() + ">");
                if (step != DUE_AFTER) {
                    said.add(reads.size());
                }
                reads.add(step.looksUp);
            }
            texts.add(text);
            all.append(text);
        }
        Map<String, String> plain = new LinkedHashMap<>();
        for (String day : base.refused ? List.<String>of() : DAYS) {
            StringBuilder rows = new StringBuilder(base.text);
            for (int i = 0; i < steps.size(); i++) {
                rows.append(texts.get(i));
                if (i == last && steps.subList(0, i + 1).stream().allMatch(Step::keeps)) {
                    // the limit keeps the filter off the rows that the step works with, where a query of plain rows puts it
                    rows.append("->limit(1000)->filter(r|").append(day.equals("latest") ? "$r.LAKE_THRU == %" + NO_END : "($r.LAKE_FROM <= %"
                            + day + "T00:00:00) && ($r.LAKE_THRU > %" + day + "T00:00:00)").append(")");
                }
            }
            String its = rows.toString();
            for (int place = 0; place < reads.size(); place++) {
                boolean every = said.contains(place) || last >= 0 && base.asked.contains(place);
                its = its.replace("<" + place + ">", reads.get(place).plain(every ? null : day));
            }
            plain.put(day, its);
        }
        Map<String, String> same = new LinkedHashMap<>();
        if (EVERY || steps.size() < 2) {
            base.same.forEach((how, text) -> same.put(how, text + all));
        }
        if (!EVERY && !steps.isEmpty()) {
            same.keySet().removeAll(Set.of("prefixed", "worked_out"));
        }
        return new Shape(base.name + String.join("", steps.stream().map(s -> "_" + s.name).toList()), base.text + all, List.copyOf(reads), days,
                plain, !said.isEmpty() || last >= 0, steps.size(), same);
    }

    // ---- queries that nobody wrote

    /** The rows of a query as each way writes them; the names of their symbols, their amounts and their dates of another kind, and
     *  the numbers of the places whose days they show. */
    private record Rows(UnaryOperator<String> text, List<String> symbols, List<String> amounts, List<String> dates, List<Integer> days) {
        Rows and(Rows other, UnaryOperator<String> text) {
            return new Rows(text, both(symbols, other.symbols), both(amounts, other.amounts), both(dates, other.dates), both(days, other.days));
        }

        private static <T> List<T> both(List<T> a, List<T> b) {
            return Stream.concat(a.stream(), b.stream()).toList();
        }
    }

    /**
     * Two to four places joined by their days and dates, with a lookup or a window here and there. They come out of a fixed seed.
     * No right answer is written down for one: it is to give the same as itself with the sides of its inner joins turned, with what
     * those ask of the days in a filter after them, with its lookups as left joins, and with other names for the days until the end.
     */
    private static final class Mix {
        /** What is asked of the days <f> and <t> of one side: of the other's, <F> and <T>, or of its date <D>. */
        private static final List<String> OF_DAYS = List.of("(<f> < <T>) && (<F> < <t>)", "(<f> <= <F>) && (<t> > <F>)", "(<f> == <T>)",
                "(<t> == <F>)", "(<f> <= <F>)"), OF_A_DATE = List.of("(<f> <= <D>) && (<t> > <D>)", "(<f> == <D>)", "(<f> <= <D>)");

        private final Random random;
        private final List<Read> reads = new ArrayList<>();
        private int names;
        /** The number of the place that shows its days as {@code LAKE_FROM} and {@code LAKE_THRU}; -1 where none does. */
        private int shown = -1;

        Mix(Random random) {
            this.random = random;
        }

        Shape shape(String name) {
            int places = 2 + random.nextInt(3);
            int named = random.nextInt(places + 1);
            Rows rows = read(named == 0);
            for (int i = 1; i < places; i++) {
                Rows next = read(named == i);
                rows = random.nextInt(4) == 0 ? joined(next, rows) : joined(rows, next);
                rows = random.nextInt(4) == 0 ? lookedUp(rows) : random.nextInt(4) == 0 ? window(rows) : rows;
            }
            boolean days = shown >= 0 && random.nextInt(4) > 0;
            Rows all = rows;
            String shows = "->project(~[ID: r|$r." + one(all.symbols) + ", QTY: r|$r." + one(all.amounts) + ", OTHER: r|$r." + all.amounts
                    .getLast();
            UnaryOperator<String> text = way -> all.text.apply(way) + shows + (days ? ", LAKE_FROM: r|$r." + day(way, "F", shown)
                    + ", LAKE_THRU: r|$r." + day(way, "T", shown) : "") + "])";
            Map<String, String> same = new LinkedHashMap<>();
            for (String way : days ? List.of("turned", "filtered", "left", "renamed") : List.of("turned", "filtered", "left")) {
                same.put(way, text.apply(way));
            }
            return new Shape(name, text.apply(""), List.copyOf(reads), days, null, true, 2, same);
        }

        private <T> T one(List<T> of) {
            return of.get(random.nextInt(of.size()));
        }

        private String day(String way, String end, int place) {
            return place == shown && !way.equals("renamed") ? end.equals("F") ? "LAKE_FROM" : "LAKE_THRU" : end + place;
        }

        private Rows read(boolean named) {
            Read read = one(named ? List.of(Read.HELD, Read.COST, Read.DUE) : List.of(Read.HELD, Read.COST, Read.DUE, Read.HELD_LAST));
            return read(read, named);
        }

        private Rows read(Read read, boolean named) {
            int its = names++;
            shown = named ? its : shown;
            String text = "<" + reads.size() + ">->rename(~ID, ~I" + its + ")->rename(~QTY, ~Q" + its + ")" + (read != Read.DUE ? ""
                    : "->rename(~DUE, ~D" + its + ")");
            reads.add(read);
            return new Rows(way -> text + (!read.days || day(way, "F", its).equals("LAKE_FROM") ? "" : "->rename(~LAKE_FROM, ~F" + its
                    + ")->rename(~LAKE_THRU, ~T" + its + ")"), List.of("I" + its), List.of("Q" + its), read != Read.DUE ? List.of() : List.of("D"
                            + its), read.days ? List.of(its) : List.of());
        }

        /** What is asked of the days of {@code its}, a row {@code $x}, and of {@code others}, a row {@code $y}; null where there is
         *  nothing to ask. */
        private @Nullable UnaryOperator<String> asked(Rows its, Rows others, List<String> ofDays, List<String> ofADate) {
            boolean date = !others.dates.isEmpty() && (others.days.isEmpty() || random.nextInt(3) == 0);
            if (its.days.isEmpty() || !date && others.days.isEmpty()) {
                return null;
            }
            int one = one(its.days);
            int other = date ? -1 : one(others.days);
            String asks = one(date ? ofADate : ofDays).replace("<D>", date ? "$y." + one(others.dates) : "");
            return way -> asks.replace("<f>", "$x." + day(way, "F", one)).replace("<t>", "$x." + day(way, "T", one)).replace("<F>", "$y." + day(
                    way, "F", other)).replace("<T>", "$y." + day(way, "T", other));
        }

        private Rows joined(Rows left, Rows right) {
            String kind = one(List.of("INNER", "INNER", "INNER", "LEFT", "LEFT", "RIGHT"));
            boolean turned = random.nextBoolean();
            UnaryOperator<String> asked = random.nextInt(5) == 0 ? null : turned ? asked(right, left, OF_DAYS, OF_A_DATE) : asked(left, right,
                    OF_DAYS, OF_A_DATE);
            String symbols = "($a." + one(left.symbols) + " == $b." + one(right.symbols) + ")";
            return left.and(right, way -> {
                String days = asked == null ? "" : asked.apply(way).replace("$x", turned ? "$b" : "$a").replace("$y", turned ? "$a" : "$b");
                boolean after = kind.equals("INNER") && way.equals("filtered") && !days.isEmpty();
                String on = symbols + (days.isEmpty() || after ? "" : " && " + days) + "})";
                return kind.equals("INNER") && way.equals("turned") ? right.text.apply(way) + "->join(" + left.text.apply(way)
                        + ", JoinKind.INNER, {b, a|" + on : left.text.apply(way) + "->join(" + right.text.apply(way) + ", JoinKind." + kind
                                + ", {a, b|" + on + (after ? "->filter(r|" + days.replaceAll("[$][ab]", "\\$r") + ")" : "");
            });
        }

        /** An amount of the day on which one of the days of {@code rows} is, or of one of its dates. */
        private Rows lookedUp(Rows rows) {
            Rows from = read(one(List.of(Read.HELD, Read.COST)), false);
            UnaryOperator<String> asked = asked(from, rows, OF_DAYS.subList(1, 2), OF_A_DATE.subList(0, 1));
            if (asked == null) {
                return rows;
            }
            String amount = from.amounts.getFirst();
            String symbols = "($x." + from.symbols.getFirst() + " == $y." + one(rows.symbols) + ") && ";
            return new Rows(way -> rows.text.apply(way) + (way.equals("left") ? "->join(" + from.text.apply(way) + ", JoinKind.LEFT, {y, x|"
                    + symbols + asked.apply(way) + "})" : "->extend(~" + amount + ": y|" + from.text.apply(way) + "->filter(x|" + symbols + asked
                            .apply(way) + ")->map(x|$x." + amount + ")->toOne())"), rows.symbols, Rows.both(rows.amounts, from.amounts), rows.dates,
                    rows.days);
        }

        /** The amount of the row before, or the sum up to here, in the order of a day or of the amounts alone. */
        private Rows window(Rows rows) {
            String amount = "Q" + names++;
            String of = one(rows.amounts);
            String over = "->extend(over(~" + one(rows.symbols) + ", [";
            int by = rows.days.isEmpty() || random.nextInt(3) == 0 ? -1 : one(rows.days);
            String end = one(List.of("F", "T"));
            String then = String.join(", ", rows.amounts.stream().map(each -> "~" + each + "->ascending()").toList()) + (random.nextBoolean()
                    ? "]), ~" + amount + ": {p, w, r|$p->lag($r)." + of + "})" : "], rows(unbounded(), 0)), ~" + amount + ": {p, w, r|$r." + of
                            + "} : y|$y->sum())");
            return new Rows(way -> rows.text.apply(way) + over + (by < 0 ? "" : "~" + day(way, end, by) + "->ascending(), ") + then, rows.symbols,
                    Rows.both(rows.amounts, List.of(amount)), rows.dates, rows.days);
        }
    }

    // ---- the answers

    /** Some worked out by hand, on 25 November and now, of those whose rows are of several days, or read twice, or are kept by a
     *  filter that a person wrote of their days. */
    private static final Map<String, List<String>> BY_HAND = Map.ofEntries(
            Map.entry("held_before", List.of("AAA,120,100 BBB,11,", "AAA,150,120 BBB,11,")),
            Map.entry("held_running", List.of("AAA,120,220 BBB,11,11", "AAA,150,370 BBB,11,11")),
            Map.entry("held_newest", List.of("", "AAA,150,0")),
            Map.entry("held_with_no_end", List.of("BBB,11,0", "AAA,150,0 BBB,11,0")),
            Map.entry("held_since_before", List.of("AAA,120,", "AAA,150,120")),
            Map.entry("held_before_ranked", List.of("AAA,120,1 BBB,11,2", "AAA,150,1 BBB,11,2")),
            Map.entry("held_inner_held", List.of("AAA,120,120 BBB,11,11", "AAA,150,150 BBB,11,11")),
            Map.entry("held_inner_cost_before", List.of("AAA,120,100", "AAA,150,120 BBB,11,")),
            Map.entry("held_inner_cost_running", List.of("AAA,120,220", "AAA,150,370 BBB,11,11")),
            Map.entry("held_left_held_next_to", List.of("AAA,120,100 BBB,11,", "AAA,150,120 BBB,11,")),
            Map.entry("held_inner_held_next_to", List.of("AAA,120,100", "AAA,150,120")),
            Map.entry("held_inner_cost_meeting", List.of("AAA,120,10 AAA,120,12 BBB,11,5", "AAA,150,12 AAA,150,13 BBB,11,5")),
            Map.entry("held_left_cost_at_first", List.of("AAA,120,10 BBB,11,", "AAA,150,12 BBB,11,")),
            Map.entry("held_looked_up", List.of("AAA,120,10 BBB,11,", "AAA,150,12 BBB,11,")),
            Map.entry("held_not_the_first", List.of("AAA,120,0", "AAA,150,0")),
            Map.entry("held_inner_due_due_after", List.of("AAA,120,12", "AAA,150,13")),
            Map.entry("due_inner_held_when_due", List.of("AAA,12,150", "AAA,13,150 BBB,5,11")),
            Map.entry("held_and_cost_before", List.of("AAA,12,120 AAA,120,10 BBB,11,", "AAA,13,150 AAA,150,12 BBB,11, BBB,5,11")));

    @Test
    void everyShapeIsRightOnBothOrRefusedOnBoth() throws Exception {
        List<Shape> shapes = shapes();
        DeployedAccessPointsPostgresTest postgres = new DeployedAccessPointsPostgresTest();
        CompletableFuture<List<Map<String, String>>> asPostgres = CompletableFuture.supplyAsync(() -> answers(postgres, "postgres", shapes));
        CompletableFuture<List<Map<String, String>>> asDuckDb = CompletableFuture.supplyAsync(() -> answers(
                new DeployedAccessPointsDuckDbTest(), "duckdb", shapes));
        List<String> plain = plain(shapes);
        List<Map<String, String>> onDuckDb = asDuckDb.join();
        List<Map<String, String>> onPostgres = asPostgres.join();
        postgres.drop();
        Map<String, Integer> counted = new TreeMap<>();
        List<String> wrong = new ArrayList<>();
        Set<String> byHand = new LinkedHashSet<>(BY_HAND.keySet());
        for (int i = 0; i < shapes.size(); i++) {
            Shape shape = shapes.get(i);
            Set<String> said = new LinkedHashSet<>();
            for (Form form : shape.forms()) {
                said.add(rows(onDuckDb.get(i).get(form.name())));
            }
            for (Form form : shape.forms()) {
                String its = onPostgres.get(i).get(form.name());
                // where a product that works its rows out from those of several days is read as it is deployed, its owner is told
                if (form == Form.ITSELF && its.startsWith(REFUSED + "t::Desk.shape")) {
                    counted.merge(AS_DEPLOYED, 1, Integer::sum);
                } else {
                    said.add(rows(its));
                }
            }
            String one = said.iterator().next();
            boolean refused = one.startsWith(REFUSED);
            String right = shape.plain == null ? one : plain.get(i);
            if (byHand.remove(shape.name)) {
                List<String> rows = new ArrayList<>();
                for (int day = 0; day < 2; day++) {
                    String of = DAYS.get(day);
                    String its = BY_HAND.get(shape.name).get(day);
                    List.of(its.split(" ")).stream().filter(r -> !r.isEmpty()).forEach(r -> rows.add(of + "," + r));
                }
                if (!right.startsWith(String.join(" ", rows))) {
                    wrong.add(shape.name + ": by hand\n  is    " + right + "\n  right " + rows);
                }
            }
            if (said.size() > 1 || (refused ? !shape.asked && !right.equals(TO_BE_REFUSED) : !one.equals(right))) {
                wrong.add(shape.name + ": " + shape.of(Form.TABLES) + "\n  is    " + String.join("\n  and   ", said) + "\n  right " + right);
            }
            counted.merge(refused ? "refused" : "right", 1, Integer::sum);
        }
        wrong.addAll(sameHoweverItIsWritten(shapes, onDuckDb, "DuckDB"));
        wrong.addAll(sameHoweverItIsWritten(shapes, onPostgres, "Postgres"));
        assertEquals("", String.join("\n", wrong));
        assertEquals(Set.of(), byHand, "worked out by hand, and no shape");
        // fewer refused is better, and none may be lost
        assertEquals(EVERY ? Map.of("right", 5094, "refused", 4915, AS_DEPLOYED, 2128)
                : Map.of("right", 838, "refused", 342, AS_DEPLOYED, 169), counted);
    }

    /**
     * What holds of a shape whatever its right answer is, so of one that nobody thought of:
     *
     * <ul>
     * <li>a row that shows {@code LAKE_FROM} and {@code LAKE_THRU} holds on the day by them;
     * <li>an inner join's rows are the left join's with a row on the other side;
     * <li>a condition of an inner join gives what it gives as a filter after it, and its two sides are as good either way round;
     * <li>a prefix for the columns of a join's right side changes no answer;
     * <li>other names for the days, until they are given back, change no answer: it may be refused.
     * </ul>
     */
    private static List<String> sameHoweverItIsWritten(List<Shape> shapes, List<Map<String, String>> answers, String on) {
        List<String> wrong = new ArrayList<>();
        Map<String, String> byName = new LinkedHashMap<>();
        for (int i = 0; i < shapes.size(); i++) {
            byName.put(shapes.get(i).name, answers.get(i).get(Form.TABLES.name()));
        }
        for (int i = 0; i < shapes.size(); i++) {
            Shape shape = shapes.get(i);
            String its = byName.get(shape.name);
            for (Map.Entry<String, String> each : answers.get(i).entrySet()) {
                if (each.getValue().contains(",false")) {
                    wrong.add("SHOWN " + on + " " + shape.name + " " + each.getKey() + ": a row does not hold on the day\n  is    " + each
                            .getValue());
                }
            }
            for (Map.Entry<String, String> way : shape.same.entrySet()) {
                String how = way.getKey();
                String other = answers.get(i).get(how);
                boolean refused = its.startsWith(REFUSED) || other.startsWith(REFUSED);
                if (refused ? !how.equals("renamed") && its.startsWith(REFUSED) != other.startsWith(REFUSED) : !other.equals(its)) {
                    wrong.add(how.toUpperCase(Locale.ROOT) + " " + on + " " + shape.name + ": " + shape.of(way.getValue(), Form.TABLES)
                            + "\n  is    " + other + "\n  and   " + its);
                }
            }
            String left = byName.get(shape.name.replaceFirst("_inner_", "_left_"));
            if (shape.name.contains("_inner_") && left != null && shape.steps <= 1 && EACH_ROW.stream().anyMatch(step -> shape.steps == 0
                    || shape.name.endsWith("_" + step.name) && !step.name.equals("looked_up")) && !left.startsWith(REFUSED)) {
                String both = String.join(" ", List.of(left.split(" ")).stream().filter(row -> row.split(",", -1).length > 3 && !row.split(",",
                        -1)[3].isEmpty()).toList());
                if (!both.equals(its)) {
                    wrong.add("INNER " + on + " " + shape.name + ": " + shape.of(Form.TABLES) + "\n  is    " + its + "\n  and   " + both);
                }
            }
        }
        return wrong;
    }

    private static final String REFUSED = "refused: ", TO_BE_REFUSED = "it is to be refused", AS_DEPLOYED = "products refused where they are read as deployed";

    /** {@code answer} without whether each row holds on the day. */
    private static String rows(String answer) {
        return answer.startsWith(REFUSED) ? answer : answer.replaceAll(",(true|false|-)(?= |$)", "");
    }

    /** The rows that are right of each of {@code shapes}; empty where it is to be refused. */
    private List<String> plain(List<Shape> shapes) throws Exception {
        Project p = project(new DeployedAccessPointsDuckDbTest(), "plain", List.of());
        return shapes.stream().map(shape -> shape.plain == null || shape.plain.isEmpty() ? TO_BE_REFUSED : answer(p, onEachDay(shape.plain, List.of("ID", "QTY",
                "OTHER"), false))).toList();
    }

    /** What {@code on} answers of each of {@code shapes} in each form and each other way to write it, or its refusal. */
    private List<Map<String, String>> answers(DeployedAccessPoints on, String folder, List<Shape> shapes) {
        List<Map<String, String>> all = new ArrayList<>();
        // a project holds so many: one model of them all would not fit in the memory
        for (int from = 0; from < shapes.size(); from += PROJECT) {
            List<Shape> its = shapes.subList(from, Math.min(shapes.size(), from + PROJECT));
            try {
                Project p = project(on, folder + from, its);
                for (int i = 0; i < its.size(); i++) {
                    all.add(answers(p, its.get(i), i));
                }
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        }
        return all;
    }

    private static final int PROJECT = 1200;

    private static Map<String, String> answers(Project p, Shape shape, int number) {
        Map<String, String> asked = new LinkedHashMap<>();
        DAYS.forEach(day -> asked.put(day, "t::Row.all(%" + day + ")"));
        String rows = onEachDay(asked, List.of("id", "qty", "other"), shape.days) + "->withMapping(t::";
        Map<String, String> its = new LinkedHashMap<>();
        for (String way : Stream.concat(shape.same.keySet().stream(), shape.forms().stream().map(Form::name)).toList()) {
            its.put(way, answer(p, rows + way + number + ")"));
        }
        return its;
    }

    /** The rows of each day of {@code rows}, their {@code columns} as one answer; {@code holds}: and whether each holds on the day by
     *  the days it shows. */
    private static String onEachDay(Map<String, String> rows, List<String> columns, boolean holds) {
        List<String> each = new ArrayList<>();
        rows.forEach((day, its) -> {
            String date = day.equals("latest") ? "9999-01-01" : day;
            each.add(its + "->project(~[day: x|'" + day + "', id: x|$x." + columns.get(0) + ", qty: x|$x." + columns.get(1) + ", other: x|$x."
                    + columns.get(2) + (!holds ? "" : ", holds: x|if($x.from->isEmpty(), |'-', |if(($x.from->toOne() <= %" + date
                            + "T00:00:00) && ($x.thru->toOne() > %" + date + "T00:00:00), |'true', |'false'))") + "])");
        });
        return "|" + each.getFirst() + String.join("", each.stream().skip(1).map(its -> "->concatenate(" + its + ")").toList());
    }

    private static String answer(Project p, String query) {
        try {
            return String.join(" ", DeployedAccessPoints.inOrder(p.query(query)));
        } catch (Exception e) {
            String said = String.valueOf(e.getMessage());
            return (said.contains("'t::Row' is asked with a business date, and ") ? REFUSED : "ERROR ") + said.replace(
                    "'t::Row' is asked with a business date, and ", "");
        }
    }

    // ---- the project

    /** The sign of a date in a text that is still to be formatted. */
    private static final String DATE = "%(?=[0-9]{4}-)";
    private static final String RELATION = "meta::pure::metamodel::relation::Relation";

    private Project project(DeployedAccessPoints on, String folder, List<Shape> shapes) throws Exception {
        on.dir = Files.createDirectory(dir.resolve(folder));
        StringBuilder functions = new StringBuilder("\n###Pure\nClass <<temporal.businesstemporal>> %1$s::Row { id: String[0..1]; qty:"
                + " Integer[0..1]; other: Integer[0..1]; from: DateTime[0..1]; thru: DateTime[0..1]; }\n");
        StringBuilder mappings = new StringBuilder("\n###Mapping\n");
        List<String> points = new ArrayList<>();
        for (Read read : Read.values()) {
            points.add(read.named() + ": LH(|" + read.rows + ")");
        }
        for (int i = 0; i < shapes.size(); i++) {
            Shape shape = shapes.get(i);
            String days = shape.days ? ", LAKE_FROM, LAKE_THRU" : "";
            String rows = shape.of(Form.TABLES);
            if (shape.twice()) {
                // one value that a function uses twice
                functions.append("function %1$s::twice" + i + "(p: " + RELATION + "<(ID: Varchar(12), QTY: Int, LAKE_FROM: Timestamp,"
                        + " LAKE_THRU: Timestamp)>[1]): " + RELATION + "<(ID: Varchar(12), QTY: Integer, OTHER: Integer" + days.replaceAll(
                                "(LAKE_[A-Z]*)", "$1: Timestamp") + ")>[1] { " + shape.text.replaceAll("<[01]>", "\\$p")
                        + "->select(~[ID, QTY, OTHER" + days + "]) }\n");
                rows = "%1$s::twice" + i + "(" + shape.reads.getFirst().rows + ")";
            }
            Map<String, String> ways = new LinkedHashMap<>();
            shape.same.forEach((how, text) -> ways.put(how, shape.of(text, Form.TABLES)));
            for (Form form : shape.forms()) {
                if (form == Form.ITSELF) {
                    points.add("shape" + i + ": LH(|" + rows + "->select(~[ID, QTY, OTHER" + days + "]))");
                }
                ways.put(form.name(), form == Form.ITSELF ? "#P{%1$s::Desk.shape" + i + "}#" : shape.of(form));
            }
            for (Map.Entry<String, String> way : ways.entrySet()) {
                String named = way.getKey() + i;
                functions.append("function %1$s::rows" + named + "(): " + RELATION + "<Any>[1] { " + way.getValue() + " }\n");
                mappings.append("Mapping %1$s::" + named + " ( *%1$s::Row: Relation { ~func %1$s::rows" + named
                        + "():Relation<Any>[1] id: ID, qty: QTY, other: OTHER" + (shape.days ? ", from: LAKE_FROM, thru: LAKE_THRU" : "")
                        + " } )\n");
            }
        }
        DeployedAccessPoints.Db database = on.database();
        Project p = on.new Project(database, String.join(", ", points).replaceAll(DATE, "%%"), null, model -> model.replace(
                "POSITION( ID: Varchar(12)[1], AS_OF: StrictDate[1], QTY: Int )", "POSITION( ID: Varchar(12)[1], AS_OF: StrictDate[1], QTY: Int,"
                        + " DUE: Timestamp )") + (functions
                + mappings.toString()).replaceAll(DATE, "%%").formatted(database.own()));
        land(p);
        p.deploy();
        return p;
    }
}
