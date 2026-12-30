// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.base.Nullable;
import com.legend.error.DataError;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A DEPLOYED DATA PRODUCT ASKED FOR ITS PAST, in a plain query and through classes with dates
 *  (docs/designs/2026-12-29-data-products-are-the-public-interface.md, rule 3): what its rows were known to be at a time, and
 *  what held on a day, against what {@link #HOLDINGS} and {@link #FILLED} say row by row. */
abstract class DeployedAccessPointsPast extends DeployedAccessPoints {

    /** As many of {@code all} as one case asks for here. */
    <T> List<T> some(List<T> all) {
        return all;
    }

    /** Why the past of the access point {@code id} is left out for the length of its name; null where it is not. */
    @Nullable String noRoomForThePastOf(String id) {
        return null;
    }

    // ---- what was landed, and when

    private static final String LATEST = "9999-12-31";

    /** A row as lite was told it: known from the time {@code since} until {@code until}, and true from the day
     *  {@code from} until {@code thru}. */
    private record Told(String cells, String since, String until, String from, String thru) {

        boolean stands(String known, @Nullable String day) {
            return since.compareTo(known) <= 0 && known.compareTo(until) < 0 && (day == null || from.compareTo(day) <= 0
                    && day.compareTo(thru) < 0);
        }
    }

    private static final String FIRST_LOAD = "2026-11-02T09:00:00", SECOND_LOAD = "2026-11-20T09:00:00", THIRD_LOAD = "2026-12-05T09:00:00";

    private static final String ON = "~";

    /** AAA was told late of another number from the 15th, BBB's number was told again as another, and CCC was gone from the 10th. */
    private static final List<Told> HOLDINGS = List.of(
            new Told("AAA,100", FIRST_LOAD, SECOND_LOAD, "2026-11-01", ON),
            new Told("AAA,100", SECOND_LOAD, THIRD_LOAD, "2026-11-01", "2026-12-01"),
            new Told("AAA,150", SECOND_LOAD, ON, "2026-12-01", ON),
            new Told("AAA,100", THIRD_LOAD, ON, "2026-11-01", "2026-11-15"),
            new Told("AAA,120", THIRD_LOAD, ON, "2026-11-15", "2026-12-01"),
            new Told("BBB,10", FIRST_LOAD, THIRD_LOAD, "2026-11-01", ON),
            new Told("BBB,11", THIRD_LOAD, ON, "2026-11-01", ON),
            new Told("CCC,7", FIRST_LOAD, SECOND_LOAD, "2026-11-01", ON),
            new Told("CCC,7", SECOND_LOAD, ON, "2026-11-01", "2026-11-10"));

    /** The first fill was corrected, the second stayed, the third was deleted and the fourth became another's. */
    private static final List<Told> FILLED = List.of(filled("AAA,1", FIRST_LOAD, THIRD_LOAD), filled("AAA,8", THIRD_LOAD, ON),
            filled("AAA,2", FIRST_LOAD, ON), filled("BBB,5", FIRST_LOAD, THIRD_LOAD), filled("CCC,4", FIRST_LOAD, THIRD_LOAD),
            filled("AAA,4", THIRD_LOAD, ON));

    private static Told filled(String cells, String since, String until) {
        return new Told(cells, since, until, "", ON);
    }

    /** Before the first load, the second before it and the second of it, a day with no load, between two loads, at the last,
     *  and far ahead. */
    private static final List<String> TIMES = List.of("2026-12-01", "2026-12-05T08:59:59", THIRD_LOAD, "2026-11-01",
            "2026-11-02T08:59:59", FIRST_LOAD, "2026-11-10", LATEST);

    private static final List<String> DAYS = List.of("2026-11-25", LATEST, "2026-11-05", "2026-10-31", "2026-12-01");

    private static List<String> stood(List<Told> told, String known, @Nullable String day) {
        return inOrder(told.stream().filter(r -> r.stands(known, day)).map(Told::cells).toList());
    }

    /** {@link #HOLDINGS} beside the {@link #FILLED} of the same name. */
    private static List<String> both(String known, String day) {
        List<String> rows = new ArrayList<>();
        for (String held : stood(HOLDINGS, known, day)) {
            stood(FILLED, known, null).stream().filter(f -> f.startsWith(held.substring(0, 4))).forEach(f -> rows.add(held
                    + f.substring(3)));
        }
        return inOrder(rows);
    }

    private static final String HELD = "|#I{%1$s::Holdings.HOLDING}#";

    private static final String FILLS_NOW = "#I{%1$s::Fills.FILL}#->latest()->select(~[SYMBOL, QTY])";

    /** A product that shows its rows' periods, ones of the last day, one with a parameter, one of groups, one of what is known
     *  now alone, one over both datasets, and two that show every version of a dataset's rows, whole and beside another's. */
    private static final String POINTS = "periods: LH(" + HELD + "->latest()), "
            + "last: LH(" + HELD + "->asOf(%%latest)->select(~[ID, QTY])), "
            + "above: LH(n: Integer[1]" + HELD + "->asOf(%%latest)->select(~[ID, QTY])->filter(x|$x.QTY > $n)), "
            + "counts: LH(" + HELD + "->latest()->groupBy(~[ID], ~[QTY: x|$x.QTY : y|$y->count()])), "
            + "fills: LH(|" + FILLS_NOW + "->rename(~SYMBOL, ~ID)), "
            + "both: LH(" + HELD + "->asOf(%%latest)->select(~[ID, QTY])->join(" + FILLS_NOW + "->rename(~QTY, ~SOLD),"
            + " JoinKind.INNER, {a, b|$a.ID == $b.SYMBOL})->select(~[ID, QTY, SOLD])), "
            + "versions: LH(|#I{%1$s::Fills.FILL}#->select(~[SYMBOL, QTY])->rename(~SYMBOL, ~ID)), "
            + "half: LH(" + HELD + "->asOf(%%latest)->select(~[ID])->join(#I{%1$s::Fills.FILL}#->select(~[SYMBOL, QTY]),"
            + " JoinKind.INNER, {a, b|$a.ID == $b.SYMBOL})->select(~[ID, QTY]))";

    /** What {@link #POINTS} are read through, each by a class with a processing date, one with a business date and one with
     *  both, named {@code Known_}, {@code Held_} and {@code Both_} and its name. */
    private static final Map<String, String> READ = new LinkedHashMap<>(Map.of(
            "periods", "#P{%1$s::Desk.periods}#",
            "chosen", "#P{%1$s::Desk.periods}#->filter(x|$x.QTY > 9)->select(~[ID, QTY])",
            "last", "#P{%1$s::Desk.last}#",
            "above", "#P{%1$s::Desk.above(9)}#",
            "counts", "#P{%1$s::Desk.counts}#",
            "fills", "#P{%1$s::Desk.fills}#",
            "both", "#P{%1$s::Desk.both}#->rename(~QTY, ~HELD)->rename(~SOLD, ~QTY)",
            "versions", "#P{%1$s::Desk.versions}#",
            "half", "#P{%1$s::Desk.half}#",
            "then", "#P{%1$s::Desk.last_as_of(%%2026-12-01T00:00:00, %%latest)}#"));

    private static String classes(Map<String, String> read) {
        StringBuilder classes = new StringBuilder("\n###Pure\n");
        StringBuilder mapped = new StringBuilder();
        read.forEach((name, relation) -> {
            classes.append("function %1$s::read_" + name + "(): meta::pure::metamodel::relation::Relation<Any>[1] { " + relation + " }\n");
            for (List<String> kind : List.of(List.of("Known_", "processing"), List.of("Held_", "business"), List.of("Both_", "bi"))) {
                classes.append("Class <<temporal." + kind.get(1) + "temporal>> %1$s::" + kind.get(0) + name
                        + " { id: String[0..1]; qty: Integer[0..1]; }\n");
                mapped.append("  *%1$s::" + kind.get(0) + name + ": Relation { ~func %1$s::read_" + name
                        + "():Relation<Any>[1] id: ID, qty: QTY }\n");
            }
        });
        return classes + "\n###Mapping\nMapping %1$s::OfThePast\n(\n" + mapped + ")\n";
    }

    /** A model that says {@code more} too. */
    private static UnaryOperator<String> with(Db database, String more) {
        return model -> model + more.formatted(database.own());
    }

    /** The project of these cases on {@code database}, its data product with {@code more} beside {@link #POINTS}. */
    Project ofThePast(Db database, String more) {
        return new Project(database, POINTS + more, null, with(database, classes(READ)));
    }

    /** {@link #ofThePast}, its rows landed. */
    Project past(String more) throws Exception {
        Project p = ofThePast(database(), more);
        rowsOfThePast(p);
        return p;
    }

    private void rowsOfThePast(Project p) throws Exception {
        String file = "ID,AS_OF,QTY,GONE\n";
        p.load("Holdings", "HOLDING", file + "AAA,2026-11-01,100,N\nBBB,2026-11-01,10,N\nCCC,2026-11-01,7,N\n");
        p.load("Holdings", "HOLDING", file + "AAA,2026-12-01,150,N\nCCC,2026-11-10,,Y\n");
        p.load("Holdings", "HOLDING", file + "AAA,2026-11-15,120,N\nBBB,2026-11-01,11,N\n");
        p.ended("HOLDING", recorded(FIRST_LOAD), recorded(SECOND_LOAD), recorded(THIRD_LOAD));
        String fills = "ID,DESK,SYMBOL,DAY,QTY,PX,FEE,LOT,RATE\n";
        p.load("Fills", "FILL", fills + "1,A,AAA,,1,,,,\n2,A,AAA,,2,,,,\n3,A,BBB,,5,,,,\n4,A,CCC,,4,,,,\n");
        p.load("Fills", "FILL", fills + "1,A,AAA,,8,,,,\n2,A,AAA,,2,,,,\n4,A,AAA,,4,,,,\n");
        p.ended("FILL", recorded(FIRST_LOAD), recorded(THIRD_LOAD));
    }

    /** {@code time} as the record of a batch says it. */
    private static String recorded(String time) {
        return time.contains("T") ? time.replace('T', ' ') : time + " 00:00:00";
    }

    private static String written(String time) {
        return "TIMESTAMP '" + recorded(time) + "'";
    }

    private static String asked(String time) {
        return time.equals(LATEST) ? "%latest" : "%" + time;
    }

    // ---- the cases

    /** Whoever asks a product as of a time gets the rows that were known then, of each dataset under it, and of a day those
     *  that were known then to hold on it: through lite, and by the function that a deploy makes. Far ahead is what the
     *  product gives now. */
    @Test
    void aProductIsReadAsItWasKnownAtATimeAndAsItHeldOnADay() throws Exception {
        Project p = past("");
        p.deploy();
        Predicate<String> aboveNine = r -> Integer.parseInt(r.split(",")[1]) > 9;
        for (String known : some(TIMES)) {
            String at = "_as_of(" + moment(known);
            Map<String, List<String>> asked = new LinkedHashMap<>();
            asked.put("periods" + at + ")}#->select(~[ID, QTY])", stood(HOLDINGS, known, null));
            asked.put("fills" + at + ")}#", stood(FILLED, known, null));
            for (String day : some(DAYS)) {
                String then = ", " + asked(day) + ")}#";
                List<String> held = stood(HOLDINGS, known, day);
                asked.put("last" + at + then, held);
                asked.put("above_as_of(9, " + moment(known) + then, held.stream().filter(aboveNine).toList());
                asked.put("both" + at + then, both(known, day));
            }
            String day = DAYS.getFirst();
            assertEquals(stood(HOLDINGS, known, day), p.read(UTC, "ID, QTY", called(p.deployed("last_as_of"), written(known),
                    written(day))), "read by another program as known at " + known);
            asked.forEach((query, rows) -> assertEquals(rows, asked(p, "|#P{" + p.point(query)), query));
        }
        Map<String, List<String>> now = Map.of("periods", stood(HOLDINGS, LATEST, null), "last", stood(HOLDINGS, LATEST, LATEST),
                "above(9)", stood(HOLDINGS, LATEST, LATEST), "fills", stood(FILLED, LATEST, null), "both", both(LATEST, LATEST));
        now.forEach((view, rows) -> assertEquals(rows, asked(p, "|#P{" + p.point(view) + "}#" + (view.equals("periods")
                ? "->select(~[ID, QTY])" : "")), view));
        assertEquals(List.of("AAA,120", "BBB,11"), asked(p, "|#P{" + p.point("last_as_of(%latest, %2026-11-25)}#")));
        assertEquals(List.of("AAA,100", "BBB,10"), asked(p, "|#P{" + p.point("last_as_of(%2026-12-01T00:00:00, %2026-11-25)}#")));
        // a query goes on from it as from the product
        assertEquals(List.of("AAA,150,1", "AAA,150,2"), asked(p, "|#P{" + p.point("last_as_of(%2026-12-01T00:00:00, %latest)}#") + "->join(#P{"
                + p.point("fills_as_of(%2026-12-01T00:00:00)}#") + "->rename(~ID, ~OF)->rename(~QTY, ~SOLD), JoinKind.INNER, {a, b|($a.ID == $b.OF)"
                + " && ($a.QTY > 10)})->select(~[ID, QTY, SOLD])"));
    }

    /** What a product was known to give is asked with values of the row beside it: of each of its own periods' rows, how many
     *  were held above it on the day it began. */
    @Test
    void thePastIsAskedWithTheValuesOfTheRowBesideIt() throws Exception {
        Db database = database();
        String function = "function " + database.own();
        Project p = new Project(database, POINTS, null, model -> with(database, classes(READ)).apply(model) + "\n###Pure\n" + function
                + "::over(n: Integer[1], day: StrictDate[1]): Integer[1] { #P{" + database.own()
                + "::Desk.above_as_of($n, %2026-12-31T00:00:00, $day)}#->size() }\n");
        rowsOfThePast(p);
        p.deploy();
        String began = "|#P{" + p.point("periods_as_of(%2026-12-31T00:00:00)}#") + "->extend(~[OVER: x|" + database.own()
                + "::over($x.QTY->toOne() - 1, $x.LAKE_FROM->toOne()->datePart()->cast(@StrictDate))])->select(~[ID, QTY, OVER])";
        // by hand, as known at the end: AAA 100 from 1 November, 120 from the 15th, 150 from 1 December; BBB 11 and CCC 7 from 1 November
        assertEquals(List.of("AAA,100,1", "AAA,120,1", "AAA,150,1", "BBB,11,2", "CCC,7,3"), asked(p, began));
    }

    /** {@code time} as a query gives it for when rows were known: a day is its first moment. */
    private static String moment(String time) {
        return time.contains("T") || time.equals(LATEST) ? asked(time) : asked(time) + "T00:00:00";
    }

    private List<String> asked(Project p, String query) {
        try {
            List<String> rows = inOrder(p.query(query));
            // another deployment of the same database, which names the product nowhere, reads it as it is deployed too
            assertEquals(rows, inOrder(p.query(p.database.own() + "::Tables", query)), query);
            return rows;
        } catch (IOException | RuntimeException e) {
            throw new AssertionError(query + ": " + e.getMessage(), e);
        }
    }

    /** A class with a processing date, a business date or both, over a product or over what a function makes of one, gives the
     *  rows that its dates ask for. */
    @Test
    void aClassWithDatesOverAProductIsAskedForItsPast() throws Exception {
        Project p = past("");
        p.deploy();
        Predicate<String> aboveNine = r -> Integer.parseInt(r.split(",")[1]) > 9;
        Map<String, List<String>> asked = new LinkedHashMap<>();
        for (String known : some(TIMES)) {
            String at = ".all(" + asked(known);
            asked.put("Known_periods" + at + ")", stood(HOLDINGS, known, null));
            asked.put("Known_chosen" + at + ")", stood(HOLDINGS, known, null).stream().filter(aboveNine).toList());
            asked.put("Known_last" + at + ")", stood(HOLDINGS, known, LATEST));
            asked.put("Known_above" + at + ")", stood(HOLDINGS, known, LATEST).stream().filter(aboveNine).toList());
            asked.put("Known_fills" + at + ")", stood(FILLED, known, null));
            asked.put("Known_versions" + at + ")", stood(FILLED, known, null));
            asked.put("Known_both" + at + ")", both(known, LATEST).stream().map(DeployedAccessPointsPast::sold).sorted().toList());
            asked.put("Known_half" + at + ")", both(known, LATEST).stream().map(DeployedAccessPointsPast::sold).sorted().toList());
            for (String day : some(DAYS)) {
                List<String> held = stood(HOLDINGS, known, day);
                String then = at + ", " + asked(day) + ")";
                asked.put("Both_periods" + then, held);
                asked.put("Both_last" + then, held);
                asked.put("Both_above" + then, held.stream().filter(aboveNine).toList());
                asked.put("Both_both" + then, both(known, day).stream().map(DeployedAccessPointsPast::sold).sorted().toList());
            }
        }
        for (String day : some(DAYS)) {
            List<String> held = stood(HOLDINGS, LATEST, day);
            asked.put("Held_periods.all(" + asked(day) + ")", held);
            asked.put("Held_last.all(" + asked(day) + ")", held);
            asked.put("Held_above.all(" + asked(day) + ")", held.stream().filter(aboveNine).toList());
            asked.put("Held_then.all(" + asked(day) + ")", stood(HOLDINGS, "2026-12-01", day));
        }
        asked.put("Known_counts.all(%2026-12-01)", List.of("AAA,2", "BBB,1", "CCC,1"));
        asked.put("Known_counts.all(%latest)", List.of("AAA,3", "BBB,1", "CCC,1"));
        // the periods that the days touch, and every row that the product itself gives
        asked.put("Held_periods.all(%2026-11-05, %2026-11-20)", List.of("AAA,100", "AAA,120", "BBB,11", "CCC,7"));
        asked.put("Held_periods.allVersions()", stood(HOLDINGS, LATEST, null));
        asked.put("Known_last.allVersions()", stood(HOLDINGS, LATEST, LATEST));
        List<String> wrong = new ArrayList<>();
        asked.forEach((query, rows) -> {
            String got;
            try {
                got = asked(p, of(p, query)).toString();
            } catch (AssertionError e) {
                got = String.valueOf(e.getMessage());
            }
            if (!got.equals(rows.toString())) {
                wrong.add(query + "\n  is " + got + "\n  not " + rows);
            }
        });
        assertEquals("", String.join("\n", wrong));
        assertEquals(List.of("AAA,100", "BBB,10"), asked(p, of(p, "Both_last.all(%2026-12-01, %2026-11-25)")));
    }

    /** What {@link #both} says was sold. */
    private static String sold(String row) {
        return row.replaceAll(",\\d+,", ",");
    }

    static String of(Project p, String all) {
        return "|" + p.database.own() + "::" + all + "->project(~[id: x|$x.id, qty: x|$x.qty])->withMapping(" + p.database.own()
                + "::OfThePast)";
    }

    /** What a product cannot be asked of its past is refused, in words that say what its owner or its reader can do; one with
     *  no second form says at the deploy why, and says it again to whoever asks. */
    @Test
    void whatAProductCannotBeAskedOfItsPastIsRefused() throws Exception {
        // 62 bytes long, which every database here keeps
        String longest = "a_name_that_leaves_no_room_for_what_is_put_after_it_in_here_as";
        Project p = past(", todays: LH(|" + FILLS_NOW + "->filter(x|$x.QTY < today()->dayOfMonth())), theirs: LH(|" + FILLS_NOW
                + "->filter(x|$x.SYMBOL != currentUserId())), drawn: LH(|" + FILLS_NOW + "->extend(~[NO: x|generateGuid()])),"
                + " kept: LH(|" + FILLS_NOW + "), kept_as_of: LH(|" + FILLS_NOW + "->filter(x|$x.QTY > 4)),"
                + " asked: LH(known_at: Integer[1]|" + FILLS_NOW + "->filter(x|$x.QTY > $known_at)), " + longest + ": LH(|"
                + FILLS_NOW + ")");
        List<String> told = p.deploy();
        String desk = p.database.own() + "::Desk.";
        Map<String, String> left = new LinkedHashMap<>();
        left.put("todays", "its query asks for today's date or the time, and those are of the reading, not of a time before it");
        left.put("theirs", "its query asks who is reading");
        left.put("drawn", "its query draws a value afresh at each reading");
        left.put("kept", "the data product has an access point of its own named kept_as_of");
        left.put("asked", "it has a parameter of its own named known_at");
        String noRoom = noRoomForThePastOf(longest);
        if (noRoom != null) {
            left.put(longest, noRoom);
        }
        left.put("refreshed", "it says how the access points stand now");
        left.put("refreshed_from", "it says how the access points stand now");
        assertEquals(left.entrySet().stream().map(e -> (desk + e.getKey() + ": " + e.getValue()).toLowerCase(Locale.ROOT)).toList(),
                told.stream().filter(l -> l.contains("none: ")).map(l -> l.replace("\"", "").replaceFirst(",.*,none: ", ": ")).toList());
        Map<String, String> refused = new LinkedHashMap<>();
        for (String name : List.of("todays", "theirs", "drawn")) {
            refused.put(desk + name + "_as_of(%2026-12-01T00:00:00)", desk + name + " can be read as it is now, and not as it was known at a"
                    + " time: " + left.get(name));
        }
        refused.put(desk + "kept_as_of(%2026-12-01T00:00:00)", "the access point " + desk + "kept_as_of takes no values, and it is read"
                + " with 1 value: write a value for each parameter, in brackets after its name");
        refused.put(desk + "last_as_of(%2026-12-01T00:00:00)", desk + "last_as_of takes the day its rows were true on after the time they"
                + " were known at, since its access point asks asOf(%latest): give both (known_at, true_on)");
        refused.put(desk + "fills_as_of(%2026-12-01T00:00:00, %latest)", desk + "fills_as_of takes no day, since its access point does not"
                + " ask asOf(%latest): give the time alone (known_at)");
        String moment = desk + "last_as_of takes the moment its rows were known at (known_at), and ";
        refused.put(desk + "last_as_of(%2026-12-02, %latest)", moment + "%2026-12-02 is a day: write %2026-12-02T00:00:00 for its"
                + " start, or the next day's T00:00:00 for its end, with all that came in on it (UTC)");
        refused.put(desk + "last_as_of(%2026-12, %latest)", moment + "%2026-12 is none: give a day and a time, as"
                + " %2026-11-25T18:00:00 (UTC), or %latest");
        refused.put(desk + "last_as_of(%latest, %2026-11)", desk + "last_as_of takes a day or a time, as %2026-11-25: %2026-11 names"
                + " no day");
        left.keySet().stream().filter(name -> name.equals("asked") || name.equals(longest)).forEach(name -> refused.put(desk
                + name + "_as_of(" + (name.equals("asked") ? "1, " : "") + "%2026-12-01T00:00:00)", desk + name + " can be read as it is"
                        + " now, and not as it was known at a time: " + left.get(name)));
        Map<String, String> wrong = new LinkedHashMap<>();
        refused.forEach((query, words) -> {
            String said = refusal(p, "|#P{" + query + "}#");
            if (!said.equals(words)) {
                wrong.put(query + " says " + said, words);
            }
        });
        assertEquals(moment + "a StrictDate is none: give a day and a time, as %2026-11-25T18:00:00 (UTC), or %latest", refusal(p,
                "{d: StrictDate[1]|#P{" + desk + "last_as_of($d, %latest)}#->select(~[ID])}"));
        String its = p.database.own() + "::";
        Map<String, String> classes = new LinkedHashMap<>();
        String askedOf = "' is asked with a business date, and ";
        classes.put("Held_fills.all(%2026-11-25)", "'" + its + "Held_fills" + askedOf + desk + "fills keeps none: it keeps when each row was known, so a class over it is"
                        + " <<temporal.processingtemporal>>, or has no dates");
        classes.put("Held_last.all(%2026-11-05, %2026-11-20)", "'" + its + "Held_last' is asked between two business dates, or with"
                + " one that is each row's own, and " + desk + "last gives the rows of one day (it asks asOf(%latest)): ask for one date, or map the class to rows that show"
                + " LAKE_FROM and LAKE_THRU and ask for no day");
        classes.put("Known_then.all(%2026-12-01)", "a class is asked with a processing date, and what it is mapped to reads "
                + desk + "last_as_of, which is as of a time already: read the access point itself there" + ", and the class's date says as of when");
        classes.put("Known_periods.all(%2026-11-05, %2026-12-01)", desk + "periods is read as it was known at one time, and not"
                + " between two");
        for (String asked : List.of("Held_counts.all(%2026-11-25)", "Held_counts.all(%latest)",
                "Both_counts.all(%2026-12-01, %2026-11-25)")) {
            classes.put(asked, "'" + its + asked.substring(0, asked.indexOf('.')) + askedOf + desk + "counts does not say which"
                    + " day a row of it holds on. Its owner can say so in one of two ways: show the columns LAKE_FROM and"
                    + " LAKE_THRU, or read its data with ->asOf(%latest)");
        }
        classes.forEach((query, words) -> {
            String said = refusal(p, of(p, query));
            if (!said.equals(words)) {
                wrong.put(query + " says " + said, words);
            }
        });
        assertEquals("", String.join("\n", wrong.entrySet().stream().map(e -> e.getKey() + "\n  not " + e.getValue()).toList()));
    }

    /** What gives an access point's past is held to what its readers have as the access point is. Where only that one would
     *  change, as when the access point comes to ask for the latest business day, only that one is said to be taken away; and
     *  one of its name that is somebody else's is told before all else. */
    @Test
    void whatGivesThePastIsHeldToWhatItsReadersHave() throws Exception {
        Db database = database();
        String held = "#I{%1$s::Holdings.HOLDING}#";
        String kept = "last: LH(|" + held + "->latest()->select(~[ID, QTY]))";
        Project p = new Project(database, kept);
        p.load("Holdings", "HOLDING", "ID,AS_OF,QTY,GONE\nAAA,2026-11-01,100,N\nAAA,2026-12-01,150,N\n");
        p.deploy();
        Project ofADay = new Project(database, "last: LH(|" + held + "->asOf(%%latest)->select(~[ID, QTY]))");
        String said = refusedToDeploy(ofADay);
        String form = p.deployed("last_as_of");
        assertTrue(said.toLowerCase(Locale.ROOT).startsWith(("the access point " + p.point("last") + " is deployed as " + form
                + " with other parameters: ").toLowerCase(Locale.ROOT)), said);
        assertFalse(droppedBy(said).toUpperCase(Locale.ROOT).contains("DROP VIEW"), said);
        assertEquals(List.of("AAA,100", "AAA,150"), p.read(UTC, "ID, QTY", p.deployed("last")));
        String newer = refusal(ofADay, "|#P{" + ofADay.point("last_as_of") + "(%latest, %latest)}#");
        assertTrue(newer.startsWith(ofADay.point("last_as_of") + " (") && newer.contains(" is not there as this model has it")
                && newer.split("deploy ", -1).length == 2 && newer.contains(ofADay.deployment() + " first"), newer);
        p.change(droppedBy(said).replaceAll("<[^>]*>", "TIMESTAMP_NTZ").split("; "));
        ofADay.deploy();
        assertEquals(List.of("AAA,150"), p.read(UTC, "ID, QTY", p.deployed("last")));
        assertEquals(List.of("AAA,100"), p.read(UTC, "ID, QTY", called(form, NOW, "TIMESTAMP '2026-11-20 00:00:00'")));

        Project fewer = new Project(database, "last: LH(|" + held + "->latest()->select(~[ID]))");
        String both = droppedBy(refusedToDeploy(fewer));
        assertTrue(both.toUpperCase(Locale.ROOT).contains("DROP VIEW"), both);
        p.change(List.of(both.split("; ")).stream().filter(d -> d.toUpperCase(Locale.ROOT).contains("LAST_AS_OF")).toArray(String[]::new));
        p.change("CREATE VIEW " + form + " AS SELECT 7 AS x");
        assertEquals(("the access point " + p.point("last") + " is deployed as " + form + ", and something of that name is there that"
                + " legend-lite did not deploy for it: it is left as it was").toLowerCase(Locale.ROOT), refusedToDeploy(fewer)
                        .toLowerCase(Locale.ROOT));
    }

    private static String refusedToDeploy(Project p) {
        return String.valueOf(assertThrows(DataError.class, p::deploy).getMessage());
    }

    private static String refusal(Project p, String query) {
        try {
            return "the answer " + String.join(" ", inOrder(p.query(query)));
        } catch (IOException | RuntimeException e) {
            return String.valueOf(e.getMessage());
        }
    }

    /** A product over a materialized view is asked for what the view held at a time. */
    @Test
    void aProductOverAMaterializedViewIsAskedForWhatTheViewHeld() throws Exception {
        String counted = ", viewed: LH(|#I{%1$s::Totals.TOTAL}#->latest()->select(~[ID, N]))";
        Project p = new Project(database(), POINTS + counted);
        p.load("Holdings", "HOLDING", "ID,AS_OF,QTY,GONE\nAAA,2026-11-01,100,N\nBBB,2026-11-01,10,N\n");
        p.refresh("Totals");
        p.load("Holdings", "HOLDING", "ID,AS_OF,QTY,GONE\nAAA,2026-12-01,150,N\n");
        p.refresh("Totals");
        p.ended("TOTAL", recorded(SECOND_LOAD), recorded(THIRD_LOAD));
        p.deploy();
        String viewed = "|#P{" + p.point("viewed");
        assertEquals(List.of("AAA,2", "BBB,1"), asked(p, viewed + "}#"));
        assertEquals(List.of("AAA,2", "BBB,1"), asked(p, viewed + "_as_of(%latest)}#"));
        assertEquals(List.of("AAA,1", "BBB,1"), asked(p, viewed + "_as_of(%2026-12-01T00:00:00)}#"));
        assertEquals(List.of(), asked(p, viewed + "_as_of(%2026-11-20T00:00:00)}#"));
    }

    // ---- a day asked of several datasets at once

    /** What {@link #JOINED} joins, a product of each: what is held and what it costs with the days each row holds, the same of
     *  the last day alone, what was filled, which has no days, a price beside what is held for as long as both hold, and three
     *  that work a row out from the rows of several days. */
    private static final Map<String, String> OF_THE_JOINED = new LinkedHashMap<>();

    /** A class over each by the name of what it is mapped to, where {@code <held>} is the product, or the text of it over the
     *  tables; and its rows on 25 November, now, between 5 and 18 November, and now as was known on 1 December, or some words of
     *  its refusal. */
    private static final Map<String, List<String>> JOINED = new LinkedHashMap<>();

    /** Between two days is no day to ask {@code asOf} for. */
    private static final String ONE_DAY = "(it asks asOf(%latest)): ask for one date";
    private static final String NO_DAYS = " keeps none: it keeps when each row was known";

    static {
        String holding = "#I{%1$s::Holdings.HOLDING}#", price = "#I{%1$s::Positions.POSITION}#";
        String days = "->select(~[ID, QTY, LAKE_FROM, LAKE_THRU])";
        String both = "->join(" + price + "->latest()" + days + "->rename(~ID, ~I2)->rename(~QTY, ~OTHER)->rename(~LAKE_FROM, ~F2)"
                + "->rename(~LAKE_THRU, ~T2), JoinKind.INNER, {a, b|($a.ID == $b.I2) && ($a.LAKE_FROM < $b.T2) && ($b.F2 < $a.LAKE_THRU)})";
        OF_THE_JOINED.put("held", holding + "->asOf(%%latest)->select(~[ID, QTY])");
        OF_THE_JOINED.put("periods", holding + "->latest()" + days);
        OF_THE_JOINED.put("prices", price + "->latest()" + days);
        OF_THE_JOINED.put("priced", price + "->asOf(%%latest)->select(~[ID, QTY])");
        OF_THE_JOINED.put("fills", FILLS_NOW + "->rename(~SYMBOL, ~ID)");
        OF_THE_JOINED.put("beside", holding + "->latest()" + days + both + "->project(~[ID: r|$r.ID, QTY: r|$r.QTY, OTHER: r|$r.OTHER,"
                + " LAKE_FROM: r|if($r.LAKE_FROM > $r.F2, |$r.LAKE_FROM, |$r.F2), LAKE_THRU: r|if($r.LAKE_THRU < $r.T2, |$r.LAKE_THRU, |$r.T2)])");
        OF_THE_JOINED.put("ranked", holding + "->latest()->extend(over(~QTY->descending()), ~OTHER: {p, w, r|$p->rank($w, $r)})"
                + "->select(~[ID, QTY, OTHER, LAKE_FROM, LAKE_THRU])");
        OF_THE_JOINED.put("careless", holding + "->latest()" + days + "->join(" + price + "->latest()->select(~[ID, QTY])->rename(~ID, ~I2)"
                + "->rename(~QTY, ~OTHER), JoinKind.INNER, {a, b|$a.ID == $b.I2})->select(~[ID, QTY, OTHER, LAKE_FROM, LAKE_THRU])");
        OF_THE_JOINED.put("first", holding + "->latest()->sort(~QTY->descending())->limit(1)->extend(~OTHER: r|1)"
                + "->select(~[ID, QTY, OTHER, LAKE_FROM, LAKE_THRU])");

        String by = "->rename(~ID, ~I2)->rename(~QTY, ~OTHER)", its = by + "->rename(~LAKE_FROM, ~F2)->rename(~LAKE_THRU, ~T2)";
        String inner = ", JoinKind.INNER, {a, b|$a.ID == $b.I2})", left = ", JoinKind.LEFT, {a, b|$a.ID == $b.I2})";
        String shown = "->select(~[ID, QTY, OTHER])";
        List<String> twice = List.of("AAA,120,120 BBB,11,11", "AAA,150,150 BBB,11,11", ONE_DAY, "AAA,120,120 BBB,11,11");
        JOINED.put("held_periods", asked("<held>->join(<periods>" + by + inner, twice));
        JOINED.put("periods_held", asked("<periods>->join(<held>" + by + inner, twice));
        JOINED.put("held_periods_shown", asked("<held>->join(<periods>" + by + inner + shown, twice));
        JOINED.put("periods_held_shown", asked("<periods>->join(<held>" + by + inner + shown, twice));
        List<String> costs = List.of("AAA,120,12 BBB,11,", "AAA,150,13 BBB,11,5", "AAA,100,10 AAA,120,10 BBB,11, CCC,7,",
                "AAA,120,12 BBB,11,5");
        List<String> costsOfADay = List.of(costs.get(0), costs.get(1), ONE_DAY, costs.get(3));
        JOINED.put("held_prices", asked("<held>->join(<prices>" + by + left, costsOfADay));
        JOINED.put("held_prices_shown", asked("<held>->join(<prices>" + by + left + shown, costsOfADay));
        JOINED.put("periods_priced", asked("<periods>->join(<priced>" + by + left, costsOfADay));
        JOINED.put("periods_prices", asked("<periods>->join(<prices>" + its + left, costs));
        JOINED.put("periods_prices_shown", asked("<periods>->join(<prices>" + its + left + shown, costs));
        List<String> theirs = List.of("AAA,12,120", "AAA,13,150 BBB,5,11", "AAA,10,100 AAA,10,120", "AAA,12,120 BBB,5,11");
        JOINED.put("prices_periods", asked("<prices>->join(<periods>" + its + inner, theirs));
        // a product beside a dataset, each on either side
        String prices = "#I{%1$s::Positions.POSITION}#->latest()" + days;
        JOINED.put("periods_dataset", asked("<periods>->join(" + prices + its + left, costs));
        JOINED.put("held_dataset", asked("<held>->join(" + prices + by + left + shown, costsOfADay));
        JOINED.put("dataset_periods", asked("(" + prices + ")->join(<periods>" + its + inner + shown, theirs));
        // rows that have no days beside rows that have
        JOINED.put("fills_periods", asked("<fills>->join(<periods>" + by + left + shown, List.of("AAA,2,120 AAA,4,120 AAA,8,120",
                "AAA,2,150 AAA,4,150 AAA,8,150", "AAA,2,100 AAA,2,120 AAA,4,100 AAA,4,120 AAA,8,100 AAA,8,120",
                "AAA,2,120 AAA,4,120 AAA,8,120")));
        JOINED.put("periods_fills", asked("<periods>->join(<fills>" + by + left, List.of("AAA,120,2 AAA,120,4 AAA,120,8 BBB,11,",
                "AAA,150,2 AAA,150,4 AAA,150,8 BBB,11,", "AAA,100,2 AAA,100,4 AAA,100,8 AAA,120,2 AAA,120,4 AAA,120,8 BBB,11, CCC,7,",
                "AAA,120,2 AAA,120,4 AAA,120,8 BBB,11,")));
        JOINED.put("together", asked("<periods>->select(~[ID, QTY])->extend(~OTHER: r|0)->concatenate(<held>->extend(~OTHER: r|1))",
                List.of("AAA,120,0 AAA,120,1 BBB,11,0 BBB,11,1", "AAA,150,0 AAA,150,1 BBB,11,0 BBB,11,1", ONE_DAY,
                        "AAA,120,0 AAA,120,1 BBB,11,0 BBB,11,1")));
        JOINED.put("grouped", asked("<periods>->join(<prices>" + its + inner + "->groupBy(~ID, ~[QTY: r|$r.QTY : y|$y->sum(), OTHER: r|$r.OTHER"
                + " : y|$y->count()])", List.of("AAA,120,1", "AAA,150,1 BBB,11,1", "AAA,220,2", "AAA,120,1 BBB,11,1")));
        JOINED.put("in_order", asked("<periods>->extend(over(~QTY->descending()), ~OTHER: {p, w, r|$p->rank($w, $r)})", List.of(
                "AAA,120,1 BBB,11,2", "AAA,150,1 BBB,11,2", "AAA,100,2 AAA,120,1 BBB,11,3 CCC,7,4", "AAA,120,1 BBB,11,2")));
        // what is worked out from the days themselves: what was held before, the price when it began to be held
        JOINED.put("before", asked("<periods>->join(<periods>" + its + ", JoinKind.LEFT, {a, b|($a.ID == $b.I2) && ($a.LAKE_FROM == $b.T2)})",
                List.of("AAA,120,100 BBB,11,", "AAA,150,120 BBB,11,", "AAA,100, AAA,120,100 BBB,11, CCC,7,",
                        "AAA,120,100 BBB,11,")));
        JOINED.put("before_and_priced", asked("<periods>->join(<prices>" + its + inner + "->rename(~OTHER, ~PRICE)->extend(over(~ID,"
                + " ~LAKE_FROM->ascending()), ~OTHER: {p, w, r|$p->lag($r).QTY})", List.of("AAA,120,100", "AAA,150,120 BBB,11,",
                        "AAA,100, AAA,120,100", "AAA,120,100 BBB,11,")));
        JOINED.put("at_first", asked("<periods>->join(<prices>" + its + ", JoinKind.LEFT, {a, b|($a.ID == $b.I2) && ($b.F2 <= $a.LAKE_FROM)"
                + " && ($b.T2 > $a.LAKE_FROM)})" + shown, List.of("AAA,120,10 BBB,11,", "AAA,150,12 BBB,11,",
                        "AAA,100,10 AAA,120,10 BBB,11, CCC,7,", "AAA,120,10 BBB,11,")));
        JOINED.put("at_first_as_of", asked("<periods>->asOfJoin(<prices>" + its + ", {a, b|$a.LAKE_FROM >= $b.F2}, {a, b|$a.ID == $b.I2})"
                + shown, List.of("AAA,120,10 BBB,11,", "AAA,150,12 BBB,11,", "AAA,100,10 AAA,120,10 BBB,11, CCC,7,",
                        "AAA,120,10 BBB,11,")));
        JOINED.put("ended", asked("<periods>->extend(~OTHER: r|0)->filter(r|$r.LAKE_THRU < %%9999-01-01T00:00:00)", List.of("AAA,120,0", "",
                "AAA,100,0 AAA,120,0 CCC,7,0", "")));
        // the function asks asOf(%latest) of what it ranked first
        JOINED.put("ranked_and_asked", asked(holding + "->latest()->extend(over(~QTY->descending()), ~OTHER: {p, w, r|$p->rank($w, $r)})"
                + "->asOf(%%latest)", List.of("AAA,120,2 BBB,11,4", "AAA,150,1 BBB,11,4", ONE_DAY, "AAA,120,1 BBB,11,3")));
        // the price when it began to be held, looked up
        JOINED.put("looked_up", asked("<periods>->extend(~OTHER: r|<prices>->filter(p|($p.ID == $r.ID) && ($p.LAKE_FROM <= $r.LAKE_FROM)"
                + " && ($p.LAKE_THRU > $r.LAKE_FROM))->map(p|$p.QTY)->toOne())", List.of("AAA,120,10 BBB,11,", "AAA,150,12 BBB,11,",
                        "AAA,100,10 AAA,120,10 BBB,11, CCC,7,", "AAA,120,10 BBB,11,")));
        // a filter that a person writes is asked beside the day
        JOINED.put("no_end", asked("<periods>->extend(~OTHER: r|0)->filter(r|$r.LAKE_THRU == %%9999-12-31T23:59:59)", List.of("BBB,11,0",
                "AAA,150,0 BBB,11,0", "BBB,11,0", "AAA,120,0 BBB,11,0")));
        // a day that the mapping itself asks a dataset for stays, and the largest is the day's
        JOINED.put("since_the_tenth", asked("<periods>->join(" + holding + "->asOf(%%2026-11-10)->select(~[ID, QTY])" + by + left, List.of(
                "AAA,120,100 BBB,11,11", "AAA,150,100 BBB,11,11", "AAA,100,100 AAA,120,100 BBB,11,11 CCC,7,",
                "AAA,120,100 BBB,11,11")));
        JOINED.put("largest", asked("<periods>->extend(~OTHER: r|0)->sort(~QTY->descending())->limit(1)", List.of("AAA,120,0",
                "AAA,150,0", "AAA,120,0", "AAA,120,0")));
        JOINED.put("beside", asked("<beside>", List.of("AAA,120,12", "AAA,150,13 BBB,11,5", "AAA,100,10 AAA,120,10",
                "AAA,120,12 BBB,11,5")));
        JOINED.put("undated", asked("<fills>->extend(~OTHER: r|1)", List.of(NO_DAYS, NO_DAYS, NO_DAYS, NO_DAYS)));
    }

    private static List<String> asked(String mapped, List<String> rows) {
        List<String> all = new ArrayList<>(List.of(mapped));
        all.addAll(rows);
        return all;
    }

    /** A class asked for a day gives the rows of that day of each dataset and each product it reads, on whichever side of a join
     *  that is and whatever is selected after it: the same over the products as over the tables. A product that works its rows
     *  out from those of several days, and shows days all the same, is refused where the product itself is what is read. */
    @Test
    void aDayIsAskedOfEachDatasetAndEachProductThatAClassReads() throws Exception {
        StringBuilder classes = new StringBuilder("\n###Pure\n");
        StringBuilder mapped = new StringBuilder();
        Map<String, List<String>> cases = new LinkedHashMap<>(JOINED);
        List<String> careless = List.of("ranked", "careless", "first");
        careless.forEach(name -> cases.put(name, List.of("<" + name + ">")));
        for (String form : List.of("products_", "tables_")) {
            cases.forEach((name, its) -> {
                String rows = its.getFirst();
                for (Map.Entry<String, String> one : OF_THE_JOINED.entrySet()) {
                    rows = rows.replace("<" + one.getKey() + ">", form.equals("products_") ? "#P{%1$s::Desk." + one.getKey() + "}#"
                            : rows.startsWith("<" + one.getKey()) ? "(" + one.getValue() + ")" : one.getValue());
                }
                classes.append("function %1$s::rows_" + form + name + "(): meta::pure::metamodel::relation::Relation<Any>[1] { " + rows
                        + " }\n");
                for (List<String> kind : List.of(List.of("Held_", "business"), List.of("Both_", "bi"))) {
                    classes.append("Class <<temporal." + kind.get(1) + "temporal>> %1$s::" + kind.get(0) + form + name
                            + " { id: String[0..1]; qty: Integer[0..1]; other: Integer[0..1]; }\n");
                    mapped.append("  *%1$s::" + kind.get(0) + form + name + ": Relation { ~func %1$s::rows_" + form + name
                            + "():Relation<Any>[1] id: ID, qty: QTY, other: OTHER }\n");
                }
            });
        }
        Db database = database();
        Project p = new Project(database, String.join(", ", OF_THE_JOINED.entrySet().stream().map(e -> e.getKey() + ": LH(|" + e.getValue()
                + ")").toList()), null, with(database, classes + "\n###Mapping\nMapping %1$s::OfTheJoined\n(\n" + mapped + ")\n"));
        String file = "ID,AS_OF,QTY,GONE\n";
        p.load("Holdings", "HOLDING", file + "AAA,2026-11-01,100,N\nBBB,2026-11-01,11,N\nCCC,2026-11-01,7,N\n");
        p.load("Holdings", "HOLDING", file + "AAA,2026-11-15,120,N\nCCC,2026-11-10,,Y\n");
        p.load("Holdings", "HOLDING", file + "AAA,2026-12-01,150,N\n");
        p.load("Positions", "POSITION", "ID,AS_OF,QTY\nAAA,2026-11-01,10\nBBB,2026-12-01,5\n");
        p.load("Positions", "POSITION", "ID,AS_OF,QTY\nAAA,2026-11-20,12\n");
        p.load("Positions", "POSITION", "ID,AS_OF,QTY\nAAA,2026-12-05,13\n");
        p.load("Fills", "FILL", "ID,DESK,SYMBOL,DAY,QTY,PX,FEE,LOT,RATE\n1,A,AAA,,8,,,,\n2,A,AAA,,2,,,,\n4,A,AAA,,4,,,,\n");
        for (String table : List.of("HOLDING", "POSITION", "FILL")) {
            p.ended(table, recorded(FIRST_LOAD), recorded(SECOND_LOAD), recorded(THIRD_LOAD));
        }
        p.deploy();
        List<String> wrong = new ArrayList<>();
        List<String> asks = List.of("Held_%s.all(%%2026-11-25)", "Held_%s.all(%%latest)", "Held_%s.all(%%2026-11-05, %%2026-11-18)",
                "Both_%s.all(%%2026-12-01, %%latest)");
        for (String form : List.of("products_", "tables_")) {
            JOINED.forEach((name, its) -> {
                for (int i = 0; i < asks.size(); i++) {
                    String asked = asks.get(i).formatted(form + name);
                    String said = refusal(p, ofTheJoined(p, asked));
                    String expected = name.equals("looked_up") && !looksUpByOrder() ? " subquery type cannot be evaluated" : its.get(i + 1);
                    if (expected.startsWith("(") || expected.startsWith(" ") ? !said.contains(expected) : !said.equals("the answer "
                            + expected)) {
                        wrong.add(asked + "\n  is " + said + "\n  not " + expected);
                    }
                }
            });
        }
        for (String name : careless) {
            String said = refusal(p, ofTheJoined(p, asks.getFirst().formatted("products_" + name)));
            if (!said.contains(p.point(name) + " shows LAKE_FROM and LAKE_THRU of its rows, and works them out from rows of other days"
                    + " too")) {
                wrong.add(name + "\n  is " + said);
            }
        }
        assertEquals("", String.join("\n", wrong));
    }

    /** Whether the database answers a lookup that compares by order with the row it is for. */
    boolean looksUpByOrder() {
        return true;
    }

    private static String ofTheJoined(Project p, String asked) {
        return "|" + p.database.own() + "::" + asked + "->project(~[id: x|$x.id, qty: x|$x.qty, other: x|$x.other])"
                + "->withMapping(" + p.database.own() + "::OfTheJoined)";
    }

    /** A column of a product may be called what its past calls the time and the day it is asked for. */
    @Test
    void aColumnMayBeCalledWhatThePastCallsItsDates() throws Exception {
        Project p = past(", stamped: LH(" + HELD + "->asOf(%%latest)->select(~[ID, QTY, AS_OF])->rename(~QTY, ~KNOWN_AT)"
                + "->rename(~AS_OF, ~true_on)->filter(x|($x.KNOWN_AT > 9) && ($x.true_on < %%2026-12-31)))");
        p.deploy();
        assertEquals(List.of("AAA,100,2026-11-01", "BBB,10,2026-11-01"), asked(p, "|#P{" + p.point(
                "stamped_as_of(%2026-12-01T00:00:00, %2026-11-25)}#")));
        assertEquals(List.of("AAA,150,2026-12-01", "BBB,11,2026-11-01"), asked(p, "|#P{" + p.point("stamped}#")));
        assertEquals(List.of("AAA,100", "BBB,10"), p.read(UTC, "ID, KNOWN_AT", called(p.deployed("stamped_as_of"),
                written("2026-12-01"), written("2026-11-25"))));
    }
}
