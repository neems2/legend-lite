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
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A CLASS WITH A BUSINESS DATE OVER ROWS OF ANY SHAPE (register: lakehouse-dated-classes): shapes made up of a few parts, each
 * asked for a day on DuckDB and on Postgres, over the tables and over data products. The right answer is that of the same shape
 * over plain rows: at each place those of the day alone, but every period where a step works with that place's days, and then
 * the day is asked right after the step. A shape is right on both databases, or refused on both in the same words.
 */
class DeployedAccessPointsShapesTest {

    @TempDir
    Path dir;

    private static final String NO_END = "9999-12-31T23:59:59";

    /** A day with periods before it and after, now, and one before the first load. */
    private static final List<String> DAYS = List.of("2026-11-25", "latest", "2026-10-31");

    /** What a place reads: what is held, and what it costs, each by its periods and on the last day alone; and what was filled,
     *  which has no days. */
    private enum Read {
        HELD("#I{%1$s::Holdings.HOLDING}#->latest()->select(~[ID, QTY, LAKE_FROM, LAKE_THRU])", true),
        HELD_LAST("#I{%1$s::Holdings.HOLDING}#->asOf(%%latest)->select(~[ID, QTY])", false),
        COST("#I{%1$s::Positions.POSITION}#->latest()->select(~[ID, QTY, LAKE_FROM, LAKE_THRU])", true),
        COST_LAST("#I{%1$s::Positions.POSITION}#->asOf(%%latest)->select(~[ID, QTY])", false),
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
            StringBuilder rows = new StringBuilder("#TDS{ID:String[0..1], QTY:Integer[0..1]" + (days
                    ? ", LAKE_FROM:DateTime[0..1], LAKE_THRU:DateTime[0..1]" : ""));
            for (String row : told()) {
                List<String> cells = List.of(row.split(", ", -1));
                String thru = cells.size() < 4 ? "" : cells.get(3);
                if (cells.size() < 4 || day == null || (day.equals("latest") ? thru.isEmpty() : cells.get(2).compareTo(day) <= 0
                        && (thru.isEmpty() || day.compareTo(thru) < 0))) {
                    rows.append('\n').append(cells.get(0)).append(", ").append(cells.get(1)).append(!days ? "" : ", " + cells.get(2)
                            + "T00:00:00, " + (thru.isEmpty() ? NO_END : thru + "T00:00:00"));
                }
            }
            return rows + "}#";
        }

        private List<String> told() {
            return switch (this) {
                case HELD, HELD_LAST -> List.of("AAA, 100, 2026-11-01, 2026-11-15", "AAA, 120, 2026-11-15, 2026-12-01",
                        "AAA, 150, 2026-12-01, ", "BBB, 11, 2026-11-01, ", "CCC, 7, 2026-11-01, 2026-11-10");
                case COST, COST_LAST -> List.of("AAA, 10, 2026-11-01, 2026-11-20", "AAA, 12, 2026-11-20, 2026-12-05",
                        "AAA, 13, 2026-12-05, ", "BBB, 5, 2026-12-01, ");
                case FILLED -> List.of("AAA, 8", "AAA, 2");
            };
        }
    }

    private static void land(Project p) throws Exception {
        String file = "ID,AS_OF,QTY,GONE\n";
        p.load("Holdings", "HOLDING", file + "AAA,2026-11-01,100,N\nBBB,2026-11-01,11,N\nCCC,2026-11-01,7,N\n");
        p.load("Holdings", "HOLDING", file + "AAA,2026-11-15,120,N\nCCC,2026-11-10,,Y\n");
        p.load("Holdings", "HOLDING", file + "AAA,2026-12-01,150,N\n");
        for (String cost : List.of("AAA,2026-11-01,10\nBBB,2026-12-01,5\n", "AAA,2026-11-20,12\n", "AAA,2026-12-05,13\n")) {
            p.load("Positions", "POSITION", "ID,AS_OF,QTY\n" + cost);
        }
        p.load("Fills", "FILL", "ID,DESK,SYMBOL,DAY,QTY,PX,FEE,LOT,RATE\n1,A,AAA,,8,,,,\n2,A,AAA,,2,,,,\n");
    }

    // ---- the shapes

    /**
     * What the rows of {@code reads}, <0> and <1> in {@code text}, are made into. {@code days}: whether it shows the days of the
     * first. {@code asked}: the places whose day is asked by the columns {@code from} and {@code thru} after a step that works
     * with it. {@code said}: the place of which every period is read, since the other's rows say which.
     */
    private record Base(String name, String text, List<Read> reads, boolean days, Set<Integer> asked, String from, String thru,
            Set<Integer> said) {
    }

    /** A step; {@code days}: whether it works with the days of rows that it puts together or beside one another;
     *  {@code keeps}: whether it leaves the days there. */
    private record Step(String name, String text, boolean days, boolean keeps) {
    }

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
            LARGEST = new Step("largest", "->sort([~QTY->descending(), ~ID->ascending(), ~OTHER->ascending()])->limit(1)", false, true),
            NEWEST = new Step("newest", "->sort([~LAKE_FROM->descending(), ~ID->ascending(), ~OTHER->ascending()])->limit(1)", true, true),
            NAMES = new Step("names", "->select(~[ID])->distinct()->extend(~[QTY: r|0, OTHER: r|0])", false, false);

    private static final List<Step> EACH_ROW = List.of(RENAMED, DROPPED, WITH_NO_END, SINCE, ABOVE);
    private static final List<Step> ACROSS = List.of(GROUPED, GROUPED_BY_DAYS, DAYS_COUNTED, BEFORE, RUNNING, RANKED, LARGEST, NEWEST, NAMES);

    private static final String BESIDE = "->rename(~ID, ~I2)->rename(~QTY, ~OTHER)";
    private static final String ITS_DAYS = "->rename(~LAKE_FROM, ~F2)->rename(~LAKE_THRU, ~T2)";

    private static List<Base> bases() {
        List<Base> all = new ArrayList<>();
        for (Read one : List.of(Read.HELD, Read.HELD_LAST)) {
            all.add(new Base(one.named(), "<0>->extend(~OTHER: r|0)", List.of(one), one.days, Set.of(0), "LAKE_FROM", "LAKE_THRU",
                    Set.of()));
        }
        for (String kind : List.of("INNER", "LEFT", "RIGHT", "FULL")) {
            for (Read left : List.of(Read.HELD, Read.HELD_LAST, Read.FILLED)) {
                for (Read right : List.of(Read.COST, Read.COST_LAST, Read.FILLED)) {
                    if (left != right) {
                        all.add(joined(kind, "", left, right, ""));
                    }
                }
            }
            all.add(joined(kind, "", Read.HELD, Read.HELD, ""));
            all.add(joined(kind, "_meeting", Read.HELD, Read.COST, " && ($a.LAKE_FROM < $b.T2) && ($b.F2 < $a.LAKE_THRU)"));
            all.add(joined(kind, "_next_to", Read.HELD, Read.HELD, " && ($a.LAKE_FROM == $b.T2)"));
        }
        for (Read left : List.of(Read.HELD, Read.HELD_LAST)) {
            for (Read right : List.of(Read.COST, Read.COST_LAST, Read.FILLED, Read.HELD)) {
                boolean days = left.days && right.days;
                String same = days ? "" : "->select(~[ID, QTY])";
                all.add(new Base(left.named() + "_and_" + right.named(), "<0>" + same + "->extend(~OTHER: r|0)->concatenate(<1>" + same
                        + "->extend(~OTHER: r|1))", List.of(left, right), days, Set.of(0, 1), "LAKE_FROM", "LAKE_THRU", Set.of()));
            }
        }
        return all;
    }

    private static Base joined(String kind, String how, Read left, Read right, String days) {
        boolean other = !how.equals("_next_to") || !kind.equals("RIGHT");
        return new Base(left.named() + "_" + kind.toLowerCase(Locale.ROOT) + "_" + right.named() + how, "<0>->join(<1>" + BESIDE
                + (right.days ? ITS_DAYS : "") + ", JoinKind." + kind + ", {a, b|($a.ID == $b.I2)" + days + "})", List.of(left, right),
                left.days, Set.of(other ? 0 : 1), other ? "LAKE_FROM" : "F2", other ? "LAKE_THRU" : "T2", !how.equals("_next_to")
                        ? Set.of() : Set.of(other ? 1 : 0));
    }

    /** {@code asked}: whether a refusal is an answer to it, for it works with the days of several. */
    private record Shape(String name, String text, List<Read> reads, boolean days, Map<String, String> plain, boolean asked, int steps) {
        /** Whether it reads one relation at two places. */
        boolean twice() {
            return reads.size() == 2 && reads.get(0) == reads.get(1);
        }

        List<Form> forms() {
            return twice() ? List.of(Form.TABLES, Form.ITSELF) : reads.size() == 1 && steps < 2 ? List.of(Form.values())
                    : List.of(Form.TABLES, Form.PRODUCTS);
        }

        String of(Form form) {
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
        return all;
    }

    /** Every step and every two after every base, some 4,200 shapes in eight minutes: set by hand, for a change of the rule. */
    private static final boolean EVERY = false;

    /** {@code base} with {@code steps} after it; null where one reads a day that is no longer there. */
    private static @Nullable Shape shape(Base base, List<Step> steps) {
        boolean days = base.days;
        int last = -1;
        StringBuilder text = new StringBuilder(base.text);
        for (int i = 0; i < steps.size(); i++) {
            Step step = steps.get(i);
            if (!days && step.text.contains("LAKE_")) {
                return null;
            }
            last = step.days ? i : last;
            days &= step.keeps;
            text.append(step.text.replace("<n>", String.valueOf(i)));
        }
        Map<String, String> plain = new LinkedHashMap<>();
        for (String day : DAYS) {
            StringBuilder rows = new StringBuilder(base.text);
            for (int i = 0; i < steps.size(); i++) {
                rows.append(steps.get(i).text.replace("<n>", String.valueOf(i)));
                if (i == last && steps.subList(0, i + 1).stream().allMatch(Step::keeps)) {
                    // the limit keeps the filter off the rows that the step works with, where a query of plain rows puts it
                    rows.append("->limit(1000)->filter(r|").append(day.equals("latest") ? "$r." + base.thru + " == %" + NO_END : "($r."
                            + base.from + " <= %" + day + "T00:00:00) && ($r." + base.thru + " > %" + day + "T00:00:00)").append(")");
                }
            }
            String its = rows.toString();
            for (int place = 0; place < base.reads.size(); place++) {
                boolean every = base.said.contains(place) || last >= 0 && base.asked.contains(place);
                its = its.replace("<" + place + ">", base.reads.get(place).plain(every ? null : day));
            }
            plain.put(day, its);
        }
        return new Shape(base.name + String.join("", steps.stream().map(s -> "_" + s.name).toList()), text.toString(), base.reads, days, plain,
                !base.said.isEmpty() || last >= 0, steps.size());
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
            Map.entry("held_right_held_next_to", List.of(",,11 AAA,150,120", ",,11 ,,150")),
            Map.entry("held_and_cost_before", List.of("AAA,12,120 AAA,120,10 BBB,11,", "AAA,13,150 AAA,150,12 BBB,11, BBB,5,11")));

    @Test
    void everyShapeIsRightOnBothOrRefusedOnBoth() throws Exception {
        List<Shape> shapes = shapes();
        DeployedAccessPointsPostgresTest postgres = new DeployedAccessPointsPostgresTest();
        CompletableFuture<List<Map<Form, String>>> asPostgres = CompletableFuture.supplyAsync(() -> answers(postgres, "postgres", shapes));
        CompletableFuture<List<Map<Form, String>>> asDuckDb = CompletableFuture.supplyAsync(() -> answers(new DeployedAccessPointsDuckDbTest(),
                "duckdb", shapes));
        List<String> plain = plain(shapes);
        List<Map<Form, String>> onDuckDb = asDuckDb.join();
        List<Map<Form, String>> onPostgres = asPostgres.join();
        postgres.drop();
        Map<String, Integer> counted = new TreeMap<>();
        List<String> wrong = new ArrayList<>();
        Set<String> byHand = new LinkedHashSet<>(BY_HAND.keySet());
        for (int i = 0; i < shapes.size(); i++) {
            Shape shape = shapes.get(i);
            String right = plain.get(i);
            Set<String> said = new LinkedHashSet<>();
            Map<Form, String> there = onPostgres.get(i);
            for (Map.Entry<Form, String> its : onDuckDb.get(i).entrySet()) {
                Set<String> both = new LinkedHashSet<>(List.of(its.getValue(), there.get(its.getKey())));
                // a product that works its rows out from those of several days is read as it is deployed, so its owner is told
                if (its.getKey() == Form.ITSELF && both.stream().allMatch(of -> of.startsWith(REFUSED + "t::Desk.shape"))) {
                    counted.merge(AS_DEPLOYED, 1, Integer::sum);
                } else {
                    said.addAll(both);
                }
            }
            String one = said.iterator().next();
            boolean refused = one.startsWith(REFUSED);
            if (byHand.remove(shape.name)) {
                List<String> rows = new ArrayList<>();
                for (int day = 0; day < 2; day++) {
                    String of = DAYS.get(day);
                    String its = BY_HAND.get(shape.name).get(day);
                    List.of(its.split(" ")).stream().filter(r -> !r.isEmpty()).forEach(r -> rows.add(of + "," + r));
                }
                assertEquals(String.join(" ", rows), right, shape.name);
            }
            if (said.size() > 1 || (refused ? !shape.asked : !one.equals(right))) {
                wrong.add(shape.name + ": " + shape.of(Form.TABLES) + "\n  is    " + String.join("\n  and   ", said) + "\n  right " + right);
            }
            counted.merge(refused ? "refused" : "right", 1, Integer::sum);
        }
        assertEquals("", String.join("\n", wrong));
        assertEquals(Set.of(), byHand, "worked out by hand, and no shape");
        // fewer refused is better, and none may be lost
        assertEquals(EVERY ? Map.of("right", 2984, "refused", 1255, AS_DEPLOYED, 972)
                : Map.of("right", 539, "refused", 82, AS_DEPLOYED, 87), counted);
    }

    private static final String REFUSED = "refused: ", AS_DEPLOYED = "products refused where they are read as deployed";

    /** The rows that are right of each of {@code shapes}. */
    private List<String> plain(List<Shape> shapes) throws Exception {
        Project p = project(new DeployedAccessPointsDuckDbTest(), "plain", List.of());
        return shapes.stream().map(shape -> answer(p, onEachDay(shape.plain, "ID", "QTY", "OTHER"))).toList();
    }

    /** What {@code on} answers of each of {@code shapes} in each form, or its refusal. */
    private List<Map<Form, String>> answers(DeployedAccessPoints on, String folder, List<Shape> shapes) {
        try {
            Project p = project(on, folder, shapes);
            List<Map<Form, String>> all = new ArrayList<>();
            for (int i = 0; i < shapes.size(); i++) {
                Map<Form, String> its = new LinkedHashMap<>();
                for (Form form : shapes.get(i).forms()) {
                    Map<String, String> asked = new LinkedHashMap<>();
                    DAYS.forEach(day -> asked.put(day, "t::Row.all(%" + day + ")"));
                    its.put(form, answer(p, onEachDay(asked, "id", "qty", "other") + "->withMapping(t::" + form + i + ")"));
                }
                all.add(its);
            }
            return all;
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    /** The rows of each day of {@code rows}, their columns called {@code id}, {@code qty} and {@code other}, as one answer. */
    private static String onEachDay(Map<String, String> rows, String id, String qty, String other) {
        List<String> each = new ArrayList<>();
        rows.forEach((day, its) -> each.add(its + "->project(~[day: x|'" + day + "', id: x|$x." + id + ", qty: x|$x." + qty + ", other: x|$x."
                + other + "])"));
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
                + " Integer[0..1]; other: Integer[0..1]; }\n");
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
            for (Form form : shape.forms()) {
                if (form == Form.ITSELF) {
                    points.add("shape" + i + ": LH(|" + rows + "->select(~[ID, QTY, OTHER" + days + "]))");
                }
                functions.append("function %1$s::rows" + form + i + "(): " + RELATION + "<Any>[1] { " + (form == Form.ITSELF
                        ? "#P{%1$s::Desk.shape" + i + "}#" : shape.of(form)) + " }\n");
                mappings.append("Mapping %1$s::" + form + i + " ( *%1$s::Row: Relation { ~func %1$s::rows" + form + i
                        + "():Relation<Any>[1] id: ID, qty: QTY, other: OTHER } )\n");
            }
        }
        DeployedAccessPoints.Db database = on.database();
        Project p = on.new Project(database, String.join(", ", points).replaceAll(DATE, "%%"), null, model -> model + (functions
                + mappings.toString()).replaceAll(DATE, "%%").formatted(database.own()));
        land(p);
        p.deploy();
        return p;
    }
}
