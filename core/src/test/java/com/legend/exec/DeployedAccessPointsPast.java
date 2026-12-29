// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.base.Nullable;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;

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

    /** The project of these cases on {@code database}, its data product with {@code more} beside {@link #POINTS}. */
    Project ofThePast(Db database, String more) {
        return new Project(database, POINTS + more, null, classes(READ));
    }

    /** {@link #ofThePast}, its rows landed. */
    Project past(String more) throws Exception {
        Project p = ofThePast(database(), more);
        String file = "ID,AS_OF,QTY,GONE\n";
        p.load("Holdings", "HOLDING", file + "AAA,2026-11-01,100,N\nBBB,2026-11-01,10,N\nCCC,2026-11-01,7,N\n");
        p.load("Holdings", "HOLDING", file + "AAA,2026-12-01,150,N\nCCC,2026-11-10,,Y\n");
        p.load("Holdings", "HOLDING", file + "AAA,2026-11-15,120,N\nBBB,2026-11-01,11,N\n");
        p.ended("HOLDING", recorded(FIRST_LOAD), recorded(SECOND_LOAD), recorded(THIRD_LOAD));
        String fills = "ID,DESK,SYMBOL,DAY,QTY,PX,FEE,LOT,RATE\n";
        p.load("Fills", "FILL", fills + "1,A,AAA,,1,,,,\n2,A,AAA,,2,,,,\n3,A,BBB,,5,,,,\n4,A,CCC,,4,,,,\n");
        p.load("Fills", "FILL", fills + "1,A,AAA,,8,,,,\n2,A,AAA,,2,,,,\n4,A,AAA,,4,,,,\n");
        p.ended("FILL", recorded(FIRST_LOAD), recorded(THIRD_LOAD));
        return p;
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

    /** {@code time} as a query gives it for when rows were known: a day is its first moment. */
    private static String moment(String time) {
        return time.contains("T") || time.equals(LATEST) ? asked(time) : asked(time) + "T00:00:00";
    }

    private List<String> asked(Project p, String query) {
        try {
            return inOrder(p.query(query));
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
        if (readsWhatIsDeployed()) {
            left.keySet().stream().filter(name -> name.equals("asked") || name.equals(longest)).forEach(name -> refused.put(desk
                    + name + "_as_of(" + (name.equals("asked") ? "1, " : "") + "%2026-12-01T00:00:00)", desk + name + " can be read as it is"
                            + " now, and not as it was known at a time: " + left.get(name)));
        }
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
        classes.put("Held_fills.all(%2026-11-25)", "'" + its + "Held_fills" + askedOf + (readsWhatIsDeployed() ? desk + "fills"
                : "the dataset FILL of " + its + "Fills") + " keeps none: it keeps when each row was known, so a class over it is"
                        + " <<temporal.processingtemporal>>, or has no dates");
        classes.put("Held_last.all(%2026-11-05, %2026-11-20)", "'" + its + "Held_last' is asked between two business dates, or with"
                + " one that is each row's own, and " + (readsWhatIsDeployed() ? desk + "last" : "what it is mapped to")
                + " gives the rows of one day (it asks asOf(%latest)): ask for one date, or map the class to rows that show"
                + " LAKE_FROM and LAKE_THRU and ask for no day");
        classes.put("Known_then.all(%2026-12-01)", "a class is asked with a processing date, and what it is mapped to reads "
                + (readsWhatIsDeployed() ? desk + "last_as_of, which is as of a time already: read the access point itself there"
                        : "the dataset HOLDING of " + its + "Holdings as of a batch, or the record of its batches: read the dataset"
                                + " plainly there") + ", and the class's date says as of when");
        if (readsWhatIsDeployed()) {
            classes.put("Known_periods.all(%2026-11-05, %2026-12-01)", desk + "periods is read as it was known at one time, and not"
                    + " between two");
            for (String asked : List.of("Held_counts.all(%2026-11-25)", "Held_counts.all(%latest)",
                    "Both_counts.all(%2026-12-01, %2026-11-25)")) {
                classes.put(asked, "'" + its + asked.substring(0, asked.indexOf('.')) + askedOf + desk + "counts does not say which"
                        + " day a row of it holds on. Its owner can say so in one of two ways: show the columns LAKE_FROM and"
                        + " LAKE_THRU, or read its data with ->asOf(%latest)");
            }
        }
        classes.forEach((query, words) -> {
            String said = refusal(p, of(p, query));
            if (!said.equals(words)) {
                wrong.put(query + " says " + said, words);
            }
        });
        assertEquals("", String.join("\n", wrong.entrySet().stream().map(e -> e.getKey() + "\n  not " + e.getValue()).toList()));
    }

    private static String refusal(Project p, String query) {
        try {
            return "the answer " + p.query(query);
        } catch (IOException | RuntimeException e) {
            return String.valueOf(e.getMessage());
        }
    }

    /** A product over a materialized view is asked for what the view held at a time. */
    @Test
    void aProductOverAMaterializedViewIsAskedForWhatTheViewHeld() throws Exception {
        String counted = ", viewed: LH(|#I{%1$s::Counts.COUNTED}#->latest()->select(~[ID, N]))";
        Project p = new Project(database(), POINTS + counted);
        p.load("Holdings", "HOLDING", "ID,AS_OF,QTY,GONE\nAAA,2026-11-01,100,N\nBBB,2026-11-01,10,N\n");
        p.refresh("Counts");
        p.load("Holdings", "HOLDING", "ID,AS_OF,QTY,GONE\nAAA,2026-12-01,150,N\n");
        p.refresh("Counts");
        p.ended("COUNTED", recorded(SECOND_LOAD), recorded(THIRD_LOAD));
        p.deploy();
        String viewed = "|#P{" + p.point("viewed");
        assertEquals(List.of("AAA,2", "BBB,1"), asked(p, viewed + "}#"));
        assertEquals(List.of("AAA,2", "BBB,1"), asked(p, viewed + "_as_of(%latest)}#"));
        assertEquals(List.of("AAA,1", "BBB,1"), asked(p, viewed + "_as_of(%2026-12-01T00:00:00)}#"));
        assertEquals(List.of(), asked(p, viewed + "_as_of(%2026-11-20T00:00:00)}#"));
    }
}
