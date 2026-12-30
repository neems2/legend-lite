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
 * asked of queries that nobody wrote as well ({@link Mix}). Nor does {@link #aProductGivesTheSameRowsHoweverItIsRead}, which
 * asks products, made up too, against a dataset that holds what each shows.
 */
class DeployedAccessPointsShapesTest {

    @TempDir
    Path dir;

    private static final String NO_END = "9999-12-31T23:59:59";

    /** A day with periods before it and after, now, and one before the first load. */
    private static final List<String> DAYS = List.of("2026-11-25", "latest", "2026-10-31");

    /** What a place reads: what is held, and what it costs, each by its periods and on the last day alone; what it costs with a
     *  date of the cost's own, no day of its period; and what was filled, which has no days, or the date of the trade beside it. */
    private enum Read {
        HELD("#I{%1$s::Holdings.HOLDING}#->latest()->select(~[ID, QTY, LAKE_FROM, LAKE_THRU])", true),
        HELD_LAST("#I{%1$s::Holdings.HOLDING}#->asOf(%%latest)->select(~[ID, QTY])", false),
        COST("#I{%1$s::Positions.POSITION}#->latest()->select(~[ID, QTY, LAKE_FROM, LAKE_THRU])", true),
        COST_LAST("#I{%1$s::Positions.POSITION}#->asOf(%%latest)->select(~[ID, QTY])", false),
        DUE("#I{%1$s::Positions.POSITION}#->latest()->select(~[ID, QTY, DUE, LAKE_FROM, LAKE_THRU])", true),
        FILLED("#I{%1$s::Fills.FILL}#->latest()->select(~[SYMBOL, QTY])->rename(~SYMBOL, ~ID)", false),
        TRADED("#I{%1$s::Fills.FILL}#->latest()->select(~[SYMBOL, QTY, DAY])->rename(~SYMBOL, ~ID)", false);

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
                case FILLED, TRADED -> List.of("AAA, 8", "AAA, 2", "BBB, 5");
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
        p.load("Fills", "FILL", "ID,DESK,SYMBOL,DAY,QTY,PX,FEE,LOT,RATE\n1,A,AAA,2026-11-12T00:00:00,8,,,,\n"
                + "2,A,AAA,2026-11-22T00:00:00,2,,,,\n3,A,BBB,2026-12-02T00:00:00,5,,,,\n");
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
        all.addAll(ofSeveralComparisons());
        Random random = new Random(SEED);
        for (int i = 0; i < (EVERY ? 1000 : 150); i++) {
            all.add(new Mix(random).shape("mix" + i));
        }
        return all;
    }

    /** Every step and every two after every base, and more of those that nobody wrote: 10,014 shapes and 2,078 products in half an
     *  hour, with {@code --jvmopt=-Xmx1200m --test_timeout=3600}. Set by hand, for a change of the rule. */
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

    private static List<Shape> ofSeveralComparisons() {
        String beside = "<1>" + BESIDE + ITS_DAYS;
        String meeting = "<0>->join(" + beside + ", JoinKind.INNER, {a, b|($a.ID == $b.I2) && ($a.LAKE_FROM < $b.T2) && ($b.F2 < $a.LAKE_THRU)})";
        String first = "<0>->join(" + beside + ", JoinKind.LEFT, {a, b|($a.ID == $b.I2) && ($b.F2 <= $a.LAKE_FROM) && ($b.T2 > $a.LAKE_FROM)})";
        String common = "F8: r|if($r.LAKE_FROM > $r.F2, |$r.LAKE_FROM, |$r.F2), T8: r|if($r.LAKE_THRU < $r.T2, |$r.LAKE_THRU, |$r.T2)";
        List<Read> reads = List.of(Read.HELD, Read.COST, Read.TRADED);
        String trades = "->rename(~ID, ~I3)->rename(~QTY, ~TRADED)";
        String traded = "->project(~[ID: r|$r.I3, QTY: r|$r.TRADED, OTHER: r|$r.OTHER])";
        return List.of(
                new Shape("traded_in_common", "<2>" + trades + "->join(" + meeting + "->project(~[ID: r|$r.ID, OTHER: r|$r.OTHER, " + common
                        + "]), JoinKind.LEFT, {a, b|($a.I3 == $b.ID) && ($b.F8 <= $a.DAY) && ($b.T8 > $a.DAY)})" + traded, reads, false, null,
                        true, 2, Map.of()),
                new Shape("in_common_traded", meeting + "->extend(~[" + common + "])->join(<2>" + trades + ", JoinKind.INNER, {a, b|($a.ID =="
                        + " $b.I3) && ($a.F8 <= $b.DAY) && ($a.T8 > $b.DAY)})" + traded, reads, false, null, true, 2, Map.of()),
                new Shape("first_then_since", first + "->select(~[ID, QTY, OTHER, LAKE_FROM])->join(<2>" + trades + ", JoinKind.INNER, {a, b|"
                        + "($a.ID == $b.I3) && ($a.LAKE_FROM <= $b.DAY)})->select(~[ID, QTY, OTHER])", reads, false, null, true, 2, Map.of()),
                new Shape("two_at_first", first + "->project(~[ID: r|$r.ID, QTY: r|$r.OTHER, START: r|$r.LAKE_FROM])->join(<2>->rename(~ID, ~I3)"
                        + "->rename(~QTY, ~OTHER), JoinKind.LEFT, {a, b|($a.ID == $b.I3) && ($b.LAKE_FROM <= $a.START) && ($b.LAKE_THRU >"
                        + " $a.START)})->select(~[ID, QTY, OTHER])", List.of(Read.HELD, Read.COST, Read.HELD), false, null, true, 2, Map.of()),
                new Shape("in_common_for_sure", "<0>" + BY_OTHER_NAMES + "->join(" + beside + ", JoinKind.INNER, {a, b|($a.ID == $b.I2) && ($a.F1 <"
                        + " $b.T2) && ($b.F2 < $a.T1)})->project(~[ID: r|$r.ID, QTY: r|$r.QTY, OTHER: r|$r.OTHER, LAKE_FROM: r|if($r.F1->toOne()"
                        + " > $r.F2->toOne(), |$r.F1, |$r.F2), LAKE_THRU: r|if($r.T1->toOne() < $r.T2->toOne(), |$r.T1, |$r.T2)])", List.of(
                                Read.HELD, Read.COST), true, null, true, 2, Map.of()));
    }

    // ---- queries that nobody wrote

    /** The rows of a query as each way writes them, with every column they have: a letter for what it is and the number of its
     *  place. {@code I}: a symbol; {@code Q}: an amount; {@code F} and {@code T}: when a row starts to hold, and ends; {@code D}: a
     *  date of another kind. {@code sure}: no join may have left a side of a row out. */
    private record Rows(UnaryOperator<String> text, List<String> columns, boolean sure) {
        List<String> of(String letter) {
            return columns.stream().filter(column -> column.startsWith(letter)).toList();
        }

        /** The numbers of the places both of whose days are there. */
        List<String> days() {
            return of("F").stream().map(from -> from.substring(1)).filter(place -> columns.contains("T" + place)).toList();
        }

        /** The starts whose ends are gone. */
        List<String> starts() {
            return of("F").stream().filter(from -> !columns.contains("T" + from.substring(1))).toList();
        }

        List<String> dates() {
            return Stream.concat(of("D").stream(), starts().stream()).toList();
        }

        Rows with(List<String> more, UnaryOperator<String> text) {
            return new Rows(text, Stream.concat(columns.stream(), more.stream()).toList(), sure);
        }
    }

    /**
     * Two to four places joined by their days and dates, with a lookup or a window here and there, the days that two have in common
     * worked out, and days left out in between. They come out of a fixed seed. No right answer is written down for one: it is to
     * give the same as itself with the sides of its joins turned, with what those ask of the days in a filter after them, with its
     * lookups as left joins; and the same or a refusal with other names for the days until the end, with none left out, and with
     * what is asked of days in common asked of the days of each.
     */
    private static final class Mix {
        /** What is asked of the days <f> and <t> of one side: of the other's, <F> and <T>, or of its date <D>. */
        private static final List<String> OF_DAYS = List.of("(<f> < <T>) && (<F> < <t>)", "(<f> <= <F>) && (<t> > <F>)", "(<f> == <T>)",
                "(<t> == <F>)", "(<f> <= <F>)"), OF_A_DATE = List.of("(<f> <= <D>) && (<t> > <D>)", "(<f> == <D>)", "(<f> <= <D>)");

        private final Random random;
        private final List<Read> reads = new ArrayList<>();
        private int names;
        /** Whether it is three places, the days in common of two of which are asked of the third. */
        private final boolean several;
        /** The number of the place whose days are called {@code LAKE_FROM} and {@code LAKE_THRU}; empty where none are. */
        private String named = "";
        /** The two whose days in common each number is of. */
        private final Map<String, List<String>> common = new LinkedHashMap<>();

        Mix(Random random) {
            this.random = random;
            several = random.nextInt(3) == 0;
        }

        Shape shape(String name) {
            int places = several ? 3 : 2 + random.nextInt(3);
            int its = random.nextInt(places + 1);
            Rows rows = read(its == 0);
            for (int i = 1; i < places; i++) {
                Rows next = read(its == i);
                rows = random.nextInt(4) == 0 ? joined(next, rows) : joined(rows, next);
                rows = random.nextInt(4) == 0 ? lookedUp(rows) : random.nextInt(4) == 0 ? window(rows) : rows;
                rows = i < places - 1 && random.nextBoolean() ? leftOut(rows) : rows;
            }
            String shown = Stream.concat(Stream.of(named), common.keySet().stream()).filter(rows.days()::contains).findFirst().orElse("");
            boolean days = !shown.isEmpty() && random.nextInt(4) > (several ? 2 : 0);
            UnaryOperator<String> all = rows.text;
            String shows = "->project(~[ID: r|$r." + one(rows.of("I")) + ", QTY: r|$r." + one(rows.of("Q")) + ", OTHER: r|$r." + rows.of("Q")
                    .getLast() + (days ? ", LAKE_FROM: r|$r.F" + shown + ", LAKE_THRU: r|$r.T" + shown : "") + "])";
            Map<String, String> same = new LinkedHashMap<>();
            for (String way : List.of("turned", "filtered", "left", "renamed", "whole", "apart")) {
                same.put(way, written(all.apply(way) + shows, way));
            }
            return new Shape(name, written(all.apply("") + shows, ""), List.copyOf(reads), days, null, true, 2, same);
        }

        private <T> T one(List<T> of) {
            return of.get(random.nextInt(of.size()));
        }

        /** One of {@code days}, more often the last that were worked out. */
        private String recent(List<String> days) {
            return random.nextBoolean() ? days.getLast() : one(days);
        }

        private String written(String text, String way) {
            String its = way.equals("apart") ? apart(text) : text;
            return named.isEmpty() || way.equals("renamed") ? its : its.replace("->rename(~LAKE_FROM, ~F" + named + ")->rename(~LAKE_THRU, ~T"
                    + named + ")", "").replaceAll("\\bF" + named + "\\b", "LAKE_FROM").replaceAll("\\bT" + named + "\\b", "LAKE_THRU");
        }

        /** {@code text}, with what it asks of the days that two have in common asked of each of the two. */
        private String apart(String text) {
            String its = text;
            for (Map.Entry<String, List<String>> both : common.entrySet()) {
                for (String asks : List.of("(\\([$]\\w\\.)(F" + both.getKey() + ")( <=? [^)]*\\))", "(\\([$]\\w\\.)(T" + both.getKey()
                        + ")( >=? [^)]*\\))", "(\\([^)]* < [$]\\w\\.)(T" + both.getKey() + ")(\\))")) {
                    its = java.util.regex.Pattern.compile(asks).matcher(its).replaceAll(found -> java.util.regex.Matcher.quoteReplacement(
                            String.join(" && ", both.getValue().stream().map(place -> found.group(1) + found.group(2).charAt(0) + place
                                    + found.group(3)).toList())));
                }
            }
            return its;
        }

        private Rows read(boolean its) {
            List<Read> dated = List.of(Read.HELD, Read.COST, Read.DUE, Read.HELD_LAST, Read.TRADED);
            return read(several && reads.size() == 2 ? one(List.of(Read.TRADED, Read.DUE)) : one(dated.subList(0, its || several ? 3
                    : reads.isEmpty() ? 4 : 5)), its);
        }

        private Rows read(Read read, boolean its) {
            String place = String.valueOf(names++);
            named = its ? place : named;
            String date = read == Read.DUE ? "DUE" : read == Read.TRADED ? "DAY" : "";
            String text = "<" + reads.size() + ">->rename(~ID, ~I" + place + ")->rename(~QTY, ~Q" + place + ")" + (date.isEmpty() ? ""
                    : "->rename(~" + date + ", ~D" + place + ")") + (!read.days ? "" : "->rename(~LAKE_FROM, ~F" + place
                            + ")->rename(~LAKE_THRU, ~T" + place + ")");
            reads.add(read);
            return new Rows(way -> text, Stream.of("I", "Q", date.isEmpty() ? "" : "D", read.days ? "F" : "", read.days ? "T" : "").filter(
                    letter -> !letter.isEmpty()).map(letter -> letter + place).toList(), true);
        }

        /** What is asked of the days of {@code its}, a row {@code $x}, and of {@code others}, a row {@code $y}; empty where there is
         *  nothing to ask. */
        private String asked(Rows its, Rows others, List<String> ofDays, List<String> ofADate) {
            boolean date = !others.dates().isEmpty() && (others.days().isEmpty() || random.nextInt(3) == 0);
            if (its.days().isEmpty() && its.starts().isEmpty() || !date && others.days().isEmpty()) {
                return "";
            }
            String other = date ? "" : recent(others.days());
            String of = date ? one(others.dates()) : "F" + other;
            if (its.days().isEmpty() || !its.starts().isEmpty() && random.nextInt(3) == 0) {
                return "($x." + one(its.starts()) + " <= $y." + of + ")";
            }
            String one = recent(its.days());
            List<String> asks = date ? ofADate : ofDays;
            return (several ? asks.getFirst() : one(asks)).replace("<D>", "$y." + of).replace("<f>", "$x.F" + one).replace("<t>", "$x.T" + one).replace(
                    "<F>", "$y." + of).replace("<T>", "$y.T" + other);
        }

        private Rows joined(Rows left, Rows right) {
            String kind = several && names == 2 ? "INNER" : one(List.of("INNER", "INNER", "INNER",
                    "LEFT", "LEFT", "RIGHT"));
            boolean other = several ? right.days().size() > left.days().size() : random.nextBoolean();
            String asked = !several && random.nextInt(5) == 0 ? "" : other ? asked(right, left, OF_DAYS, OF_A_DATE) : asked(left, right, OF_DAYS,
                    OF_A_DATE);
            String days = asked.replace("$x", other ? "$b" : "$a").replace("$y", other ? "$a" : "$b");
            String symbols = "($a." + one(left.of("I")) + " == $b." + one(right.of("I")) + ")";
            String turned = kind.equals("INNER") ? kind : kind.equals("LEFT") ? "RIGHT" : "LEFT";
            Rows both = left.with(right.columns, way -> {
                boolean after = kind.equals("INNER") && way.equals("filtered") && !days.isEmpty();
                String on = symbols + (days.isEmpty() || after ? "" : " && " + days) + "})";
                return way.equals("turned") ? right.text.apply(way) + "->join(" + left.text.apply(way) + ", JoinKind." + turned + ", {b, a|" + on
                        : left.text.apply(way) + "->join(" + right.text.apply(way) + ", JoinKind." + kind + ", {a, b|" + on + (after
                                ? "->filter(r|" + days.replaceAll("[$][ab]", "\\$r") + ")" : "");
            });
            boolean sure = left.sure && right.sure && kind.equals("INNER");
            Rows its = new Rows(both.text, both.columns, sure);
            return sure && !left.days().isEmpty() && !right.days().isEmpty() && (several || random.nextBoolean()) ? inCommon(its, one(left.days()), one(
                    right.days())) : its;
        }

        /** {@code rows} with the days that {@code one} and {@code other} have in common. */
        private Rows inCommon(Rows rows, String one, String other) {
            String its = String.valueOf(names++);
            common.put(its, Stream.of(one, other).flatMap(place -> common.getOrDefault(place, List.of(place)).stream()).toList());
            String sure = random.nextBoolean() ? "->toOne()" : "";
            String text = "->extend(~[F" + its + ": r|if($r.F" + one + sure + " > $r.F" + other + sure + ", |$r.F" + one + ", |$r.F" + other
                    + "), T" + its + ": r|if($r.T" + one + " < $r.T" + other + ", |$r.T" + one + ", |$r.T" + other + ")])";
            return rows.with(List.of("F" + its, "T" + its), way -> rows.text.apply(way) + text);
        }

        /** {@code rows} without the days of one place, or without when they end. */
        private Rows leftOut(Rows rows) {
            if (rows.days().isEmpty()) {
                return rows;
            }
            String place = one(rows.days());
            List<String> gone = random.nextInt(3) == 0 ? List.of("T" + place) : List.of("F" + place, "T" + place);
            List<String> left = rows.columns.stream().filter(column -> !gone.contains(column)).toList();
            return new Rows(way -> rows.text.apply(way) + (way.equals("whole") || way.equals("apart") ? "" : "->select(~[" + String.join(", ",
                    left) + "])"), left, rows.sure);
        }

        /** An amount of the day on which one of the days of {@code rows} is, or of one of its dates. */
        private Rows lookedUp(Rows rows) {
            Rows from = read(one(List.of(Read.HELD, Read.COST)), false);
            String asked = asked(from, rows, OF_DAYS.subList(1, 2), OF_A_DATE.subList(0, 1));
            if (asked.isEmpty()) {
                return rows;
            }
            String amount = from.of("Q").getFirst();
            String on = "($x." + from.of("I").getFirst() + " == $y." + one(rows.of("I")) + ") && " + asked;
            return rows.with(List.of(amount), way -> rows.text.apply(way) + (way.equals("left") ? "->join(" + from.text.apply(way)
                    + ", JoinKind.LEFT, {y, x|" + on + "})" : "->extend(~" + amount + ": y|" + from.text.apply(way) + "->filter(x|" + on
                            + ")->map(x|$x." + amount + ")->toOne())"));
        }

        /** The amount of the row before, or the sum up to here, in the order of a day or of the amounts alone. */
        private Rows window(Rows rows) {
            String amount = "Q" + names++;
            String of = one(rows.of("Q"));
            String by = rows.days().isEmpty() || random.nextInt(3) == 0 ? "" : "~" + one(List.of("F", "T")) + one(rows.days())
                    + "->ascending(), ";
            String text = "->extend(over(~" + one(rows.of("I")) + ", [" + by + String.join(", ", rows.of("Q").stream().map(each -> "~" + each
                    + "->ascending()").toList()) + (random.nextBoolean() ? "]), ~" + amount + ": {p, w, r|$p->lag($r)." + of + "})"
                            : "], rows(unbounded(), 0)), ~" + amount + ": {p, w, r|$r." + of + "} : y|$y->sum())");
            return rows.with(List.of(amount), way -> rows.text.apply(way) + text);
        }
    }

    // ---- products that nobody wrote

    /** A data product and what a class reads of it. {@code rows}: the product's query, of {@code columns}; {@code then}: what the
     *  class's function does with its rows, {@code days} where it leaves their days there. {@code thenFrozen}: the same of a dataset
     *  that holds the product's rows, null where that cannot stand for it, since it keeps the rows of one day alone. */
    private record Product(String name, String rows, String columns, String then, boolean days, @Nullable String thenFrozen) {
    }

    private static final List<String> OF_THE_DAYS = List.of("($a.LAKE_FROM < $b.T2) && ($b.F2 < $a.LAKE_THRU)",
            "($b.F2 <= $a.LAKE_FROM) && ($b.T2 > $a.LAKE_FROM)", "($b.F2 < $a.LAKE_THRU) && ($b.T2 >= $a.LAKE_THRU)", "($a.LAKE_FROM == $b.T2)",
            "($b.T2 <= $a.LAKE_FROM)"), OF_THE_TRADE = List.of("($b.F2 <= $a.DAY) && ($b.T2 > $a.DAY)", "($b.F2 <= $a.DAY)");

    /** Two reads joined by their days, or by a trade's, and up to three steps after them, which look at the days that the product
     *  shows as the rows' own, at those that it shows beside them, or at none. */
    private static Product product(Random random, int number) {
        boolean ofOneDay = random.nextInt(10) == 0;
        boolean traded = !ofOneDay && random.nextInt(3) == 0;
        Read left = ofOneDay ? Read.HELD_LAST : traded ? Read.TRADED : random.nextBoolean() ? Read.HELD : Read.COST;
        Read right = random.nextInt(3) == 0 ? Read.HELD : Read.COST;
        String last = "#I{%1$s::Positions.POSITION}#->asOf(%%latest)->select(~[ID, QTY, LAKE_FROM, LAKE_THRU])";
        String kind = List.of("INNER", "INNER", "INNER", "LEFT", "LEFT", "LEFT", "LEFT", "RIGHT").get(random.nextInt(8));
        // the first of each more often: the rows of the last are of days that nothing says
        List<String> asks = traded ? OF_THE_TRADE : OF_THE_DAYS;
        int asked = Math.max(0, random.nextInt(asks.size() + 5) - 4);
        String on = ofOneDay || asked == asks.size() ? "" : " && " + asks.get(asked);
        int shows = traded ? 1 + 2 * random.nextInt(2) : ofOneDay ? 3 : asked == 0 ? random.nextInt(3) : random.nextInt(8) == 0 ? 3 : 2 * random
                .nextInt(2);
        // where each has a day of the other's, they have some in common
        boolean common = shows == 2 && kind.equals("INNER") && on.contains(") && ($b.") && !traded;
        List<String> days = traded ? List.of("DAY", "DAY", "F2", "T2") : shows == 1 ? List.of("LAKE_FROM", "LAKE_THRU", "F2", "T2") : List.of("F2",
                "T2", "LAKE_FROM", "LAKE_THRU");
        String rows = "<" + left + ">->join(<" + right + ">" + BESIDE + ITS_DAYS + ", JoinKind." + kind + ", {a, b|($a.ID == $b.I2)" + on
                + "})->project(~[ID: r|$r.ID, QTY: r|$r.QTY, OTHER: r|$r.OTHER, F2: r|$r." + (shows == 3 ? "F2" : days.get(0)) + ", T2: r|$r."
                + (shows == 3 ? "T2" : days.get(1)) + (shows == 3 ? "" : common ? ", LAKE_FROM: r|if($r.LAKE_FROM > $r.F2, |$r.LAKE_FROM, |$r.F2),"
                        + " LAKE_THRU: r|if($r.LAKE_THRU < $r.T2, |$r.LAKE_THRU, |$r.T2)" : ", LAKE_FROM: r|$r." + days.get(2)
                                + ", LAKE_THRU: r|$r." + days.get(3)) + "])";
        String columns = "ID, QTY, OTHER, F2, T2" + (shows == 3 ? "" : ", LAKE_FROM, LAKE_THRU");
        for (Read read : List.of(left, right)) {
            rows = rows.replaceFirst("<" + read + ">", java.util.regex.Matcher.quoteReplacement(random.nextInt(4) == 0 && !ofOneDay ? "#P{%1$s::Desk."
                    + read.named() + "}#" : ofOneDay && read == right ? last : read.rows));
        }
        if (random.nextInt(6) == 0) {
            Step inside = List.of(ABOVE, LARGEST, RANKED).get(random.nextInt(3));
            rows += inside.text.replace("<n>", "") + "->select(~[" + columns + "])";
        }
        return then(random, number, rows, columns, shows != 3, !traded || shows == 3, ofOneDay);
    }

    /** {@code product} in an order of its own, of which the class's function may take some rows by their place, in that order or in
     *  one that it says itself; or with a date shown as when its rows begin to hold which is none of a dataset's days. */
    private static Product ordered(Random random, int number, Product product) {
        List<String> columns = List.of(product.columns.split(", "));
        if (random.nextInt(4) == 0) {
            String days = "->select(~[ID, QTY, OTHER, F2, T2])->extend(~[LAKE_FROM: r|$r.F2, LAKE_THRU: r|%" + NO_END + "])";
            return new Product("dated" + number, product.rows + days, "ID, QTY, OTHER, F2, T2, LAKE_FROM, LAKE_THRU", product.then, product.days,
                    product.thenFrozen);
        }
        String by = columns.get(random.nextInt(columns.size()));
        String all = String.join("", columns.stream().filter(column -> !column.equals("QTY")).map(column -> ", ~" + column + "->ascending()")
                .toList());
        String taken = List.of("", "", "->limit(2)", "->drop(1)", "->slice(1, 3)", "->filter(r|$r.QTY > 10)->limit(1)", "->sort([~QTY->descending()"
                + all + "])->limit(2)", "->sort([~QTY->descending()" + all + "])->drop(1)").get(random.nextInt(8));
        return new Product("ordered" + number, product.rows + "->sort([~" + by + (random.nextBoolean() ? "->descending()" : "->ascending()")
                + ", ~ID->ascending()])", product.columns, taken + product.then, product.days, product.thenFrozen == null ? null : taken
                        + product.thenFrozen);
    }

    /** {@code day}: whether {@code F2} and {@code T2} are days of a dataset. */
    private static Product then(Random random, int number, String rows, String columns, boolean days, boolean day, boolean ofOneDay) {
        String from = days ? "LAKE_FROM" : "";
        String thru = days ? "LAKE_THRU" : "";
        boolean others = true;
        // every amount so far, by which no two rows of a window are alike
        List<String> amounts = new ArrayList<>(List.of("QTY"));
        StringBuilder then = new StringBuilder();
        for (int n = 0, steps = random.nextInt(4); n < steps; n++) {
            boolean its = !from.isEmpty() && (!others || random.nextBoolean());
            String start = its ? from : others ? "F2" : "";
            String end = its ? thru : "T2";
            String amount = "->select(~[ID, OTHER, " + String.join(", ", amounts);
            String kept = (others ? ", F2, T2" : "") + (from.isEmpty() ? "" : ", " + from + ", " + thru);
            int step = random.nextInt(8);
            if (step == 0 && !from.isEmpty()) {
                then.append(amount + (others ? ", F2, T2" : "") + "])");
                from = "";
            } else if (step == 1 && others) {
                then.append(amount + (from.isEmpty() ? "" : ", " + from + ", " + thru) + "])");
                others = false;
            } else if (step == 2 && !from.isEmpty()) {
                then.append("->rename(~" + from + ", ~A" + n + ")->rename(~" + thru + ", ~Z" + n + ")");
                from = "A" + n;
                thru = "Z" + n;
            } else if (step == 3) {
                boolean both = !from.isEmpty() && random.nextInt(4) > 0;
                then.append("->groupBy(~[ID" + (both ? ", " + from + ", " + thru : "") + (others && random.nextBoolean() ? ", F2" : "")
                        + "], ~[QTY: r|$r.QTY : y|$y->sum(), OTHER: r|$r.OTHER : y|$y->count()])");
                from = both ? from : "";
                others = false;
                amounts.retainAll(List.of("QTY"));
            } else if (step == 4) {
                then.append("->filter(r|" + (start.isEmpty() || random.nextBoolean() ? "$r.QTY > 10" : "$r." + start
                        + " >= %2026-11-10T00:00:00") + ")");
            } else if (step >= 6 && !start.isEmpty()) {
                // a dataset is not told that F2 is a day of another: it is told by a key that decides nothing more
                String told = its || !day || from.isEmpty() ? "" : "<, ~" + from + "->ascending()>";
                amounts.add("O" + n);
                then.append("->rename(~OTHER, ~O" + n + ")->extend(over(~ID, [~" + (random.nextInt(3) == 0 ? end : start) + "->ascending(), ~"
                        + String.join("->ascending(), ~", amounts) + "->ascending()" + told + "]" + (random.nextBoolean()
                                ? "), ~OTHER: {p, w, r|$p->lag($r).QTY})" : ", rows(unbounded(), 0)), ~[OTHER: {p, w, r|$r.QTY} : y|$y->sum()])")
                        + amount + ", O" + n + kept + "])");
            } else if (step == 5 && !start.isEmpty()) {
                Read read = List.of(Read.COST, Read.HELD, Read.TRADED).get(random.nextInt(3));
                String on = read == Read.TRADED ? "($a." + start + " <= $b.DAY) && ($a." + end + " > $b.DAY)" : random.nextBoolean() ? "($b.X"
                        + " <= $a." + start + ") && ($b.Y > $a." + start + ")" : "($a." + start + " < $b.Y) && ($b.X < $a." + end + ")";
                amounts.add("O" + n);
                then.append("->rename(~OTHER, ~O" + n + ")->join(" + read.rows + "->rename(~ID, ~I)->rename(~QTY, ~OTHER)" + (!read.days ? ""
                        : "->rename(~LAKE_FROM, ~X)->rename(~LAKE_THRU, ~Y)") + ", JoinKind." + (random.nextBoolean() ? "INNER" : "LEFT")
                        + ", {a, b|($a.ID == $b.I) && " + on + "})" + amount + ", O" + n + kept + "])");
            }
        }
        boolean shown = !from.isEmpty() && random.nextInt(3) > 0;
        then.append("->select(~[ID, QTY, OTHER" + (shown ? ", " + from + ", " + thru : "") + "])" + (!shown || from.equals("LAKE_FROM") ? ""
                : "->rename(~" + from + ", ~LAKE_FROM)->rename(~" + thru + ", ~LAKE_THRU)"));
        return new Product("made" + number, rows, columns, then.toString().replaceAll("<,.*?>(?=])", ""), shown, ofOneDay ? null : then.toString()
                .replaceAll("<(,.*?)>(?=])", "$1"));
    }

    // ---- the answers

    private static final String REFUSED = "refused: ", TO_BE_REFUSED = "it is to be refused", AS_A_PRODUCT = "refused as one product";

    /** Some worked out by hand, on 25 November and now, of those whose rows are of several days, or read twice, or are kept by a
     *  filter that a person wrote of their days. */
    private static final Map<String, List<String>> BY_HAND = Map.ofEntries(
            Map.entry("traded_in_common", List.of("AAA,2,12 AAA,8,10 BBB,5,5", "AAA,2,12 AAA,8,10 BBB,5,5")),
            Map.entry("in_common_traded", List.of("AAA,2,12 AAA,8,10 BBB,5,5", "AAA,2,12 AAA,8,10 BBB,5,5")),
            Map.entry("first_then_since", List.of(TO_BE_REFUSED)),
            Map.entry("two_at_first", List.of("AAA,10,120 BBB,,11", "AAA,12,150 BBB,,11")),
            Map.entry("in_common_for_sure", List.of("AAA,120,12", "AAA,150,13 BBB,11,5")),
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
            Map.entry("held_inner_due_due_after", List.of("AAA,120,12", "AAA,150,13 BBB,11,5")),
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
                String its = rows(onDuckDb.get(i).get(form.name()));
                // a product that works its rows out from those of several days is refused, as deployed and from its tables alike
                if (form == Form.ITSELF && its.startsWith(REFUSED + "t::Desk.shape") && its.equals(onPostgres.get(i).get(form.name()))) {
                    counted.merge(AS_A_PRODUCT, 1, Integer::sum);
                } else {
                    said.addAll(List.of(its, rows(onPostgres.get(i).get(form.name()))));
                }
            }
            String one = said.iterator().next();
            boolean refused = one.startsWith(REFUSED);
            String right = shape.plain == null ? one : plain.get(i);
            if (byHand.remove(shape.name)) {
                String rows = byHand(BY_HAND.get(shape.name));
                if (!(refused && shape.plain == null ? TO_BE_REFUSED : firstDays(right)).equals(rows)) {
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
        assertEquals(EVERY ? Map.of("right", 5243, "refused", 4771, AS_A_PRODUCT, 2128)
                : Map.of("right", 852, "refused", 333, AS_A_PRODUCT, 169), counted);
    }

    /** {@code answer} on the first two of {@link #DAYS}. */
    private static String firstDays(String answer) {
        return answer.replaceAll(DAYS.getLast() + ",\\S* ?", "").strip();
    }

    /** {@code rows} of the first days as an answer writes them, or that it is to be refused. */
    private static String byHand(List<String> rows) {
        List<String> all = new ArrayList<>();
        for (int day = 0; day < rows.size(); day++) {
            String of = rows.size() == 1 ? "" : DAYS.get(day) + ",";
            Stream.of(rows.get(day)).flatMap(its -> of.isEmpty() ? Stream.of(its) : Stream.of(its.split(" "))).filter(row -> !row.isEmpty())
                    .forEach(row -> all.add(of + row));
        }
        return String.join(" ", all);
    }

    /**
     * What holds of a shape whatever its right answer is, so of one that nobody thought of:
     *
     * <ul>
     * <li>a row that shows {@code LAKE_FROM} and {@code LAKE_THRU} holds on the day by them;
     * <li>an inner join's rows are the left join's with a row on the other side;
     * <li>a condition of an inner join gives what it gives as a filter after it, and its two sides are as good either way round;
     * <li>a prefix for the columns of a join's right side changes no answer;
     * <li>other names for the days until they are given back, days that are left out later or not at all, and what is asked of the
     *     days in common asked of each of the two, change no answer: it may be refused.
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
                if (refused ? !Set.of("renamed", "whole", "apart").contains(how) && its.startsWith(REFUSED) != other.startsWith(REFUSED) : !other.equals(its)) {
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

    // ---- a product, however it is read

    /** By hand: the holding or the cost that each product of {@link #products} by the name gives, on the first two days. */
    private static final Map<String, List<String>> OF_PRODUCTS = new LinkedHashMap<>(Map.of(
            // the cost on the day of a trade, which the product shows until that cost ends
            "traded", List.of("AAA,2,12", "BBB,5,5"),
            "traded_summed", List.of("AAA,2,1", "BBB,5,1"),
            // the row before by the day that the cost began, which the product shows beside the days of its rows
            "at_first_before", List.of("AAA,120,100 BBB,11,", "AAA,150,120 BBB,11,"),
            "in_common_before", List.of("AAA,120,120", "AAA,150,150 BBB,11,"),
            // an order that the product has decides nothing where the class's function takes no row by its place, or sorts itself
            "in_order", List.of("AAA,120,0 BBB,11,0", "AAA,150,0 BBB,11,0"),
            "in_order_amounts", List.of("AAA,120,0 BBB,11,0", "AAA,150,0 BBB,11,0"),
            "in_order_summed", List.of("AAA,120,1 BBB,11,1", "AAA,150,1 BBB,11,1"),
            "in_order_largest", List.of("AAA,120,0", "AAA,150,0"),
            "in_order_before", List.of("AAA,120,100 BBB,11,", "AAA,150,120 BBB,11,")));

    /** What is done with rows by their place, in the order that a product has. */
    private static final Map<String, String> BY_PLACE = new TreeMap<>(Map.of(
            "first", "->limit(1)",
            "two_amounts", "->limit(2)->select(~[ID, QTY, OTHER])",
            "all_but_one", "->drop(1)",
            "second", "->slice(1, 2)",
            "first_large", "->filter(r|$r.QTY > 10)->limit(1)",
            "next", "->rename(~OTHER, ~O)->extend(over(~ID), ~OTHER: {p, w, r|$p->lag($r).QTY})",
            "numbered", "->rename(~OTHER, ~O)->extend(over(~ID), ~OTHER: {p, w, r|$p->rowNumber($r)})",
            "so_far", "->rename(~OTHER, ~O)->extend(over(~ID, rows(unbounded(), 0)), ~[OTHER: {p, w, r|$r.QTY} : y|$y->sum()])"));

    static {
        BY_PLACE.keySet().forEach(how -> List.of("in_order_", "in_order_of_ids_").forEach(product -> OF_PRODUCTS.put(product + how, List.of(
                TO_BE_REFUSED))));
        OF_PRODUCTS.put("with_a_written_date_beside_held", List.of(TO_BE_REFUSED));
        List.of("with_a_plain_date", "of_a_written_day").forEach(product -> List.of("", "_amounts", "_summed", "_beside_held").forEach(
                how -> OF_PRODUCTS.put(product + how, List.of(TO_BE_REFUSED))));
    }

    private static List<Product> products() {
        List<Product> all = new ArrayList<>();
        String cost = "<1>" + BESIDE + ITS_DAYS;
        String traded = ("<0>->join(" + cost + ", JoinKind.INNER, {a, b|($a.ID == $b.I2) && ($b.F2 <= $a.DAY) && ($b.T2 > $a.DAY)})->project(~[ID:"
                + " r|$r.ID, QTY: r|$r.QTY, OTHER: r|$r.OTHER, LAKE_FROM: r|$r.F2, LAKE_THRU: r|$r.T2])").replace("<0>", Read.TRADED.rows).replace(
                        "<1>", Read.COST.rows);
        all.add(new Product("traded", traded, "ID, QTY, OTHER, LAKE_FROM, LAKE_THRU", "->select(~[ID, QTY, OTHER])", false,
                "->select(~[ID, QTY, OTHER])"));
        all.add(new Product("traded_summed", traded, "ID, QTY, OTHER, LAKE_FROM, LAKE_THRU", GROUPED.text, false, GROUPED.text));
        String before = "->rename(~OTHER, ~O)->extend(over(~ID, [~F2->ascending(), ~QTY->ascending()<>]), ~OTHER: {p, w, r|$p->lag($r).QTY})";
        for (String how : List.of("at_first", "in_common")) {
            boolean common = how.equals("in_common");
            String rows = ("<0>->join(" + cost + (common ? ", JoinKind.INNER, {a, b|($a.ID == $b.I2) && " + OF_THE_DAYS.get(0)
                    + "})->project(~[ID: r|$r.ID, QTY: r|$r.QTY, OTHER: r|$r.OTHER, F2: r|$r.F2, T2: r|$r.T2, LAKE_FROM: r|if($r.LAKE_FROM > $r.F2,"
                    + " |$r.LAKE_FROM, |$r.F2), LAKE_THRU: r|if($r.LAKE_THRU < $r.T2, |$r.LAKE_THRU, |$r.T2)])" : ", JoinKind.LEFT, {a, b|($a.ID"
                            + " == $b.I2) && " + OF_THE_DAYS.get(1) + "})->select(~[ID, QTY, OTHER, F2, T2, LAKE_FROM, LAKE_THRU])")).replace("<0>",
                                    Read.HELD.rows).replace("<1>", Read.COST.rows);
            all.add(new Product(how + "_before", rows, "ID, QTY, OTHER, F2, T2, LAKE_FROM, LAKE_THRU", before.replace("<>", ""), true, before.replace(
                    "<>", ", ~LAKE_FROM->ascending()")));
        }
        String shown = "ID, QTY, OTHER, LAKE_FROM, LAKE_THRU", amounts = "->select(~[ID, QTY, OTHER])", held = Read.HELD.rows
                + "->extend(~OTHER: r|0)";
        String inOrder = held + "->sort([~LAKE_FROM->descending(), ~ID->ascending()])";
        Map<String, String> then = new TreeMap<>(Map.of("in_order", "", "in_order_amounts", amounts, "in_order_summed", GROUPED.text,
                "in_order_largest", "->sort([~QTY->descending(), ~ID->ascending()])->limit(1)", "in_order_before", BEFORE.text.replace("<n>",
                        "")));
        BY_PLACE.forEach((how, text) -> then.put("in_order_" + how, text));
        then.forEach((name, text) -> all.add(new Product(name, inOrder, shown, text, !text.contains(amounts) && !name.endsWith("_summed"), text)));
        BY_PLACE.forEach((how, text) -> all.add(new Product("in_order_of_ids_" + how, held + "->sort(~ID->ascending())", shown, text, !text
                .contains(amounts), text)));
        // dates shown as the rows' days that are none of a dataset's, or of one day that the product's own query writes
        Map<String, String> others = new LinkedHashMap<>();
        others.put("with_a_plain_date", traded.replace("LAKE_FROM: r|$r.F2, LAKE_THRU: r|$r.T2", "LAKE_FROM: r|$r.DAY, LAKE_THRU: r|%" + NO_END));
        others.put("of_a_written_day", "#I{%1$s::Holdings.HOLDING}#->asOf(%2026-11-10)->select(~[ID, QTY, LAKE_FROM, LAKE_THRU])"
                + "->extend(~OTHER: r|0)");
        others.forEach((name, rows) -> {
            all.add(new Product(name, rows, shown, "", true, ""));
            all.add(new Product(name + "_amounts", rows, shown, amounts, false, amounts));
            all.add(new Product(name + "_summed", rows, shown, GROUPED.text, false, GROUPED.text));
        });
        others.put("with_a_written_date", Read.FILLED.rows + "->extend(~[OTHER: r|0, LAKE_FROM: r|%2026-11-10T00:00:00, LAKE_THRU: r|%" + NO_END
                + "])");
        String beside = "->select(~[ID, QTY])->join(" + Read.HELD.rows + BESIDE + ITS_DAYS + ", JoinKind.INNER, {a, b|$a.ID == $b.I2})" + amounts;
        others.forEach((name, rows) -> all.add(new Product(name + "_beside_held", rows, shown, beside, false, beside)));
        for (Shape shape : shapes()) {
            if (shape.days && shape.plain != null && !shape.twice() && shape.forms().contains(Form.ITSELF) && !shape.reads.contains(Read.HELD_LAST)
                    && !shape.reads.contains(Read.COST_LAST)) {
                all.add(new Product(shape.name, shape.of(Form.TABLES) + "->select(~[ID, QTY, OTHER, LAKE_FROM, LAKE_THRU])",
                        "ID, QTY, OTHER, LAKE_FROM, LAKE_THRU", "", true, ""));
            }
        }
        Random random = new Random(SEED);
        for (int i = 0; i < (EVERY ? 1000 : 150); i++) {
            all.add(product(random, i));
        }
        for (int i = 0; i < (EVERY ? 500 : 75); i++) {
            all.add(ordered(random, i, product(random, i)));
        }
        return all;
    }

    /**
     * A product is one place to whoever reads it, whatever is behind it: a class over it gives the same rows as over a dataset that
     * holds the product's rows, or is refused. It does so where the product is read as it is deployed and where it is read from the
     * tables behind it; and in a query as in another product of the deployment, whose own text reads the tables.
     */
    @Test
    void aProductGivesTheSameRowsHoweverItIsRead() throws Exception {
        List<Product> products = products();
        DeployedAccessPointsPostgresTest postgres = new DeployedAccessPointsPostgresTest();
        CompletableFuture<List<Map<String, String>>> asPostgres = CompletableFuture.supplyAsync(() -> ofProducts(postgres, "ofPostgres",
                products));
        List<Map<String, String>> onDuckDb = ofProducts(new DeployedAccessPointsDuckDbTest(), "ofDuckDb", products);
        List<Map<String, String>> onPostgres = asPostgres.join();
        postgres.drop();
        Map<String, Integer> counted = new TreeMap<>();
        List<String> wrong = new ArrayList<>();
        for (int i = 0; i < products.size(); i++) {
            Product product = products.get(i);
            Map<String, String> all = new LinkedHashMap<>();
            onDuckDb.get(i).forEach((how, rows) -> all.put("DuckDB " + how, rows));
            onPostgres.get(i).forEach((how, rows) -> all.put("Postgres " + how, rows));
            String one = all.values().iterator().next();
            String right = OF_PRODUCTS.containsKey(product.name) ? byHand(OF_PRODUCTS.get(product.name)) : "";
            if (new LinkedHashSet<>(all.values()).size() > 1 || one.contains(",false") || !right.isEmpty() && !(one.startsWith(REFUSED)
                    ? TO_BE_REFUSED : firstDays(rows(one))).equals(right)) {
                wrong.add(product.name + ": " + product.rows + "   " + product.then + all.entrySet().stream().map(each -> "\n  " + each.getKey()
                        + ": " + each.getValue()).collect(java.util.stream.Collectors.joining()) + (right.isEmpty() ? "" : "\n  right " + right));
            }
            counted.merge(one.startsWith(REFUSED) ? "refused" : "right", 1, Integer::sum);
        }
        assertEquals("", String.join("\n", wrong));
        assertEquals(EVERY ? Map.of("right", 844, "refused", 1234) : Map.of("right", 127, "refused", 172), counted);
    }

    /** What {@code on} answers of a class over each of {@code products}: in a query, in another product's text, and over a dataset of
     *  the product's rows. Of one that is refused, the refusal alone. */
    private List<Map<String, String>> ofProducts(DeployedAccessPoints on, String folder, List<Product> products) {
        List<Map<String, String>> all = new ArrayList<>();
        for (int from = 0; from < products.size(); from += PROJECT / 3) {
            try {
                all.addAll(ofProject(on, folder + from, products.subList(from, Math.min(products.size(), from + PROJECT / 3))));
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        }
        return all;
    }

    private List<Map<String, String>> ofProject(DeployedAccessPoints on, String folder, List<Product> products) throws Exception {
        on.dir = Files.createDirectory(dir.resolve(folder));
        StringBuilder elements = new StringBuilder(ROW);
        List<String> points = new ArrayList<>();
        List<String> asked = new ArrayList<>();
        for (int i = 0; i < products.size(); i++) {
            Product product = products.get(i);
            points.add("shape" + i + ": LH(|" + product.rows + ")");
            asked.add(asked("t::Itself" + i, product.days));
            elements.append(mapped("Itself" + i, "#P{%1$s::Desk.shape" + i + "}#" + product.then, product.days)).append(mapped("Frozen" + i,
                    "#I{%1$s::Frozen.ROW}#->latest()->filter(r|$r.PRODUCT == " + i + ")->select(~[" + product.columns + "])"
                            + (product.thenFrozen == null ? "" : product.thenFrozen), product.days));
        }
        DeployedAccessPoints.Db database = on.database();
        Project before = project(on, database, points, elements.toString());
        List<String> refused = asked.stream().map(query -> refusal(before, query)).toList();
        for (int i = 0; i < products.size(); i++) {
            if (refused.get(i).isEmpty()) {
                points.add("in_a_view" + i + ": LH(" + asked.get(i) + ")");
            }
        }
        Project p = project(on, database, points, elements.toString());
        land(p);
        p.deploy();
        StringBuilder frozen = new StringBuilder("PRODUCT,NO,ID,QTY,OTHER,F2,T2,SINCE,UNTIL\n");
        for (int i = 0; i < products.size(); i++) {
            String columns = products.get(i).columns;
            int no = 0;
            for (String row : refused.get(i).isEmpty() ? p.query("|#P{t::Desk.shape" + i + "}#->project(~[ID: r|$r.ID, QTY: r|$r.QTY, OTHER: r|$r.OTHER"
                    + (columns.contains("F2") ? ", F2: r|$r.F2, T2: r|$r.T2" : ", F2: r|'', T2: r|''") + (columns.contains("LAKE_") ? ", F: r|"
                            + "$r.LAKE_FROM, T: r|$r.LAKE_THRU" : ", F: r|'2000-01-01', T: r|''") + "])") : List.<String>of()) {
                List<String> cells = List.of(row.replaceAll("(\\d{4}-\\d\\d-\\d\\d)[T ][^,]*", "$1").split(",", -1));
                frozen.append(i + "," + no++ + "," + String.join(",", cells) + "\n");
            }
        }
        p.load("Frozen", "ROW", frozen.toString());
        List<Map<String, String>> all = new ArrayList<>();
        for (int i = 0; i < products.size(); i++) {
            Map<String, String> its = new LinkedHashMap<>();
            its.put("a query", refused.get(i).isEmpty() ? answer(p, asked.get(i)) : refused.get(i));
            if (refused.get(i).isEmpty()) {
                its.put("another product", answer(p, "|#P{t::Desk.in_a_view" + i + "}#"));
                if (products.get(i).thenFrozen != null) {
                    its.put("its rows", answer(p, asked.get(i).replace("t::Itself", "t::Frozen")));
                }
            }
            all.add(its);
        }
        return all;
    }

    /** Why {@code p} refuses {@code query}; empty where it does not. */
    private static String refusal(Project p, String query) {
        try {
            com.legend.Compiler.query(p.ctx, query).executionPlan(p.deployment());
            return "";
        } catch (Exception e) {
            return refusal(e);
        }
    }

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
        Map<String, String> its = new LinkedHashMap<>();
        for (String way : Stream.concat(shape.same.keySet().stream(), shape.forms().stream().map(Form::name)).toList()) {
            its.put(way, answer(p, asked("t::" + way + number, shape.days)));
        }
        return its;
    }

    /** The class on each day, by {@code mapping}. */
    private static String asked(String mapping, boolean days) {
        Map<String, String> asked = new LinkedHashMap<>();
        DAYS.forEach(day -> asked.put(day, "t::Row.all(%" + day + ")"));
        return onEachDay(asked, List.of("id", "qty", "other"), days) + "->withMapping(" + mapping + ")";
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
            return refusal(e);
        }
    }

    private static String refusal(Exception e) {
        String said = String.valueOf(e.getMessage());
        return (said.contains("'t::Row' is asked with a business date, and ") ? REFUSED : "ERROR ") + said.replace(
                "'t::Row' is asked with a business date, and ", "");
    }

    // ---- the project

    /** The sign of a date in a text that is still to be formatted. */
    private static final String DATE = "%(?=[0-9]{4}-|latest)";
    private static final String RELATION = "meta::pure::metamodel::relation::Relation";

    private static final String ROW = "\n###Pure\nClass <<temporal.businesstemporal>> %1$s::Row { id: String[0..1]; qty: Integer[0..1];"
            + " other: Integer[0..1]; from: DateTime[0..1]; thru: DateTime[0..1]; }\n";

    /** The mapping {@code name}, of the class to {@code rows}. */
    private static String mapped(String name, String rows, boolean days) {
        return "\n###Pure\nfunction %1$s::rows" + name + "(): " + RELATION + "<Any>[1] { " + rows + " }\n###Mapping\nMapping %1$s::" + name
                + " ( *%1$s::Row: Relation { ~func %1$s::rows" + name + "():Relation<Any>[1] id: ID, qty: QTY, other: OTHER" + (days
                        ? ", from: LAKE_FROM, thru: LAKE_THRU" : "") + " } )\n";
    }

    private Project project(DeployedAccessPoints on, String folder, List<Shape> shapes) throws Exception {
        on.dir = Files.createDirectory(dir.resolve(folder));
        StringBuilder elements = new StringBuilder(ROW);
        List<String> points = new ArrayList<>();
        for (int i = 0; i < shapes.size(); i++) {
            Shape shape = shapes.get(i);
            String days = shape.days ? ", LAKE_FROM, LAKE_THRU" : "";
            String rows = shape.of(Form.TABLES);
            if (shape.twice()) {
                // one value that a function uses twice
                elements.append("\n###Pure\nfunction %1$s::twice" + i + "(p: " + RELATION + "<(ID: Varchar(12), QTY: Int, LAKE_FROM: Timestamp,"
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
                elements.append(mapped(way.getKey() + i, way.getValue(), shape.days));
            }
        }
        Project p = project(on, on.database(), points, elements.toString());
        land(p);
        p.deploy();
        return p;
    }

    /** A model whose data product has {@code points} and each read as it is, with {@code elements} beside it. */
    private static Project project(DeployedAccessPoints on, DeployedAccessPoints.Db database, List<String> points, String elements) {
        String all = Stream.concat(Stream.of(Read.values()).map(read -> read.named() + ": LH(|" + read.rows + ")"), points.stream()).collect(
                java.util.stream.Collectors.joining(", "));
        String group = database.group() == null ? "" : "datasetGroup=" + database.group();
        return on.new Project(database, plain(all), null, model -> model.replace("POSITION( ID: Varchar(12)[1], AS_OF: StrictDate[1], QTY: Int )",
                "POSITION( ID: Varchar(12)[1], AS_OF: StrictDate[1], QTY: Int, DUE: Timestamp )").replace("SYMBOL: Varchar(8), DAY: StrictDate",
                        "SYMBOL: Varchar(8), DAY: Timestamp").replace("deploys: [ ", "deploys: [ " + database.own() + "::Frozen, ") + plain(FROZEN
                                + group + FROZEN_ROWS + elements).formatted(database.own()));
    }

    /** {@code text} with the sign of each date as a text that is to be formatted has it. */
    private static String plain(String text) {
        return text.replace("%%latest", "%latest").replaceAll(DATE, "%%");
    }

    /** What the products' rows are put into, each row with its product's number: with the days they show. */
    private static final String FROZEN = "\n###Lakehouse\nIngest %1$s::Frozen Delta<CSV(parseHeader=true, quoteCharacter='\"')>"
            + " temporalPassThrough=TemporalPassThrough(lakeFrom='SINCE', lakeThru='UNTIL') writeMode=BatchMilestonedBusinessTemporal ",
            FROZEN_ROWS = "\n[ ROW( PRODUCT: Int[1], NO: Int[1], ID: Varchar(12), QTY: Int, OTHER: Int, F2: Timestamp, T2: Timestamp,"
                    + " SINCE: StrictDate[1], UNTIL: StrictDate ) pk=[ PRODUCT, NO ]; ]\n";
}
