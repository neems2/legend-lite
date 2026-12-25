// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.legend.exec.Sessions;
import com.legend.testbackend.Fixture;
import com.legend.testing.LaneFloor;
import com.legend.testing.Lean;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Each object of a union keeps its own set's people, however the two sets reach them: by one join, two or three; through
 *  one table by the same column, by another, or through tables of their own, links among them; to one set of people, to
 *  two, or with no people for the second; by equalities, or with one join that holds without its key; dated or not. Each
 *  has others too, whom it reaches by the other set's way. The offices and the shops have the same ids. What each query
 *  must answer is worked out here from the rows, a set at a time. Two shapes are left out, for two sets of people alone
 *  (register union-navigation-by-set): offices, shops or people that map the id the join compares, and a last join with a
 *  part that reads neither side's key. A list of plain values that joins gather by the same ways, the people's names, is
 *  each set's own too; a dated object's is refused where the sets gather it in ways of their own. */
@org.junit.jupiter.api.extension.ExtendWith(LaneFloor.class)
class UnionSetsApartTest {

    /** What the second set's people are. */
    private enum People { PLAIN, SAME, OTHERS, NONE }

    /** How the first set's {@code at}-th join may hold besides by its key. */
    private enum Loose { NO, FAR_ROW, NO_NEAR_KEY, NEAR_ROW }

    /** How a dated object's list is refused where its sets gather it in ways of their own. */
    private static final String DATED_LIST = "a dated object";

    private record Row(int id, String name, Integer k1, Integer k2, int hq) {

        Integer key(String name) {
            return name.equals("ID") ? Integer.valueOf(id) : name.equals("K1") ? k1 : k2;
        }
    }

    private record Step(String far, String farKey, String near, String nearKey, Loose loose) {

        String name() {
            return far + "_" + farKey + "_" + near + "_" + nearKey + "_" + loose;
        }

        String join() {
            String key = far + "." + farKey + " = " + near + "." + nearKey;
            return "Join " + name() + "(" + key + switch (loose) {
                case NO -> "";
                case FAR_ROW -> " or " + far + ".HQ = 1";
                case NO_NEAR_KEY -> " or " + near + "." + nearKey + " is null";
                case NEAR_ROW -> " or " + near + ".HQ = 1";
            } + ")";
        }

        boolean holds(Row f, Row n) {
            Integer of = f.key(farKey);
            return of != null && of.equals(n.key(nearKey))
                    || loose == Loose.FAR_ROW && f.hq() == 1 || loose == Loose.NEAR_ROW && n.hq() == 1;
        }
    }

    private record Case(String type, People people, List<Step> offices, List<Step> shops) {

        /** The way of a set's own people, or of its others: the ones the other set's way leads to from here. */
        List<Step> way(boolean office, boolean others) {
            List<Step> way = office == others ? shops : offices;
            Step first = way.isEmpty() ? null : way.get(0);
            return !others || first == null ? way : java.util.stream.Stream.concat(java.util.stream.Stream.of(new Step(first.far(),
                    first.farKey(), office ? "OFFICE" : "SHOP", first.nearKey(), first.loose())), way.stream().skip(1)).toList();
        }
    }

    private static final Map<String, List<Row>> ROWS = new LinkedHashMap<>();

    static {
        ROWS.put("OFFICE", List.of(new Row(1, "o1", null, null, 0), new Row(2, "o2", null, null, 1)));
        ROWS.put("SHOP", List.of(new Row(1, "s1", null, null, 0), new Row(3, "s3", null, null, 0)));
        ROWS.put("MA", List.of(new Row(1, "", 1, 1, 0), new Row(2, "", 1, 3, 1), new Row(3, "", 2, 1, 0),
                new Row(4, "", 3, 3, 0), new Row(5, "", 9, 9, 1)));
        ROWS.put("MB", List.of(new Row(1, "", 1, null, 0), new Row(2, "", 3, null, 0)));
        ROWS.put("LA", List.of(new Row(1, "", 1, null, 0), new Row(2, "", 2, null, 0), new Row(3, "", 3, null, 0),
                new Row(4, "", 4, null, 0), new Row(5, "", 5, null, 0), new Row(6, "", 9, null, 1)));
        ROWS.put("LB", List.of(new Row(1, "", 1, null, 0), new Row(2, "", 2, null, 0)));
        // (the third shop has a row on the way to its others, which reaches nobody by the key)
        ROWS.put("OP", List.of(new Row(1, "", 1, 1, 0), new Row(2, "", 2, 1, 0), new Row(3, "", 1, 2, 1), new Row(4, "", 3, 9, 0)));
        ROWS.put("SP", List.of(new Row(1, "", 1, 1, 0), new Row(2, "", 3, 1, 0), new Row(3, "", 1, 3, 0)));
        ROWS.put("STAFF", List.of(new Row(1, "Ann", 1, 1, 0), new Row(2, "Bob", 2, 3, 0), new Row(3, "Cat", 3, 1, 0),
                new Row(4, "Dee", 5, null, 0), new Row(5, "Hal", null, null, 1)));
        ROWS.put("TEMP", List.of(new Row(1, "Tim", 1, 1, 0), new Row(2, "Uma", 4, 2, 0), new Row(3, "Val", null, null, 1)));
    }

    private Sessions.Session session;

    @BeforeEach
    void setUp() {
        session = LaneFloor.backend().openSession();
    }

    @AfterEach
    void tearDown() {
        session.close();
    }

    @ParameterizedTest
    @CsvSource({"1, false", "2, false", "3, false", "1, true", "2, true", "3, true"})
    void anObjectHasItsOwnSetsPeople(int joins, boolean dated) {
        load(dated);
        List<Case> cases = cases(joins, dated);
        String model = model(cases, dated);
        Lean.Held held = new Lean.Held();
        Map<String, String> wrong = new TreeMap<>();
        int asked = 0;
        for (Case c : cases) {
            for (var q : queries(c, dated).entrySet()) {
                asked++;
                String got;
                try {
                    got = answer(held.run(model, q.getKey(), "m::R", session), q.getKey().contains("graphFetch"));
                } catch (RuntimeException e) {
                    got = String.valueOf(e.getMessage()).lines().findFirst().orElse("");
                }
                if (!q.getValue().equals(got) && !(dated && got.endsWith(DATED_LIST))) {
                    wrong.put(c.people() + " " + c.offices().stream().map(Step::name).toList() + " / "
                            + c.shops().stream().map(Step::name).toList() + " " + q.getKey(), q.getValue() + " but was " + got);
                }
            }
        }
        assertEquals("", String.join("\n", wrong.entrySet().stream().map(e -> e.getKey() + "\n    " + e.getValue()).toList()),
                wrong.size() + " of " + asked);
    }

    @Test
    void aDatedObjectsListIsRefusedByName() {
        load(true);
        List<Case> cases = cases(1, true);
        String type = cases.stream().filter(c -> c.people() == People.OTHERS).findFirst().orElseThrow().type();
        String tree = "(#{" + type + "{name, names}}#)";
        for (String read : List.of("->project(~[s: x|$x.names->size()])", "->graphFetch" + tree + "->serialize" + tree)) {
            RuntimeException refused = assertThrows(RuntimeException.class,
                    () -> Lean.run(model(cases, true), type + ".all(%2021-01-01)" + read, "m::R", session));
            assertTrue(refused.getMessage().endsWith(DATED_LIST), refused.getMessage());
        }
    }

    private static List<Case> cases(int joins, boolean dated) {
        List<Case> out = new ArrayList<>();
        for (People people : People.values()) {
            List<String> ways = joins == 1 ? List.of("K1", "K2") : joins == 2 ? List.of("K1", "K2", "OWN", "SHORT", "LINK")
                    : List.of("K1", "K2", "OWN", "SHORT");
            for (String way : people == People.NONE ? ways.subList(0, 1) : ways) {
                for (int at = 0; at < joins; at++) {
                    for (Loose loose : Loose.values()) {
                        if (loose == Loose.NO && at > 0 || dated && (at > 0 || loose.ordinal() > Loose.FAR_ROW.ordinal())
                                || people == People.OTHERS && at == joins - 1 && loose == Loose.NEAR_ROW) {
                            continue;
                        }
                        List<Step> shops = people == People.NONE ? List.of() : steps(way.equals("SHORT") ? joins - 1 : joins,
                                "SHOP", way.equals("SHORT") ? "K2" : way, people == People.OTHERS ? "TEMP" : "STAFF", -1, Loose.NO);
                        out.add(new Case("m::S" + out.size(), people,
                                steps(joins, "OFFICE", way.equals("LINK") ? way : "K1", "STAFF", at, loose), shops));
                    }
                }
            }
        }
        return out;
    }

    private static List<Step> steps(int joins, String from, String way, String to, int at, Loose loose) {
        if (way.equals("LINK")) {
            String link = from.equals("OFFICE") ? "OP" : "SP";
            return List.of(new Step(link, "K1", from, "ID", at == 0 ? loose : Loose.NO),
                    new Step(to, "ID", link, "K2", at == 1 ? loose : Loose.NO));
        }
        boolean own = way.equals("OWN");
        List<String> tables = new ArrayList<>(List.of(from));
        tables.addAll(List.of(own ? "MB" : "MA", own ? "LB" : "LA").subList(0, joins - 1));
        tables.add(to);
        List<Step> out = new ArrayList<>();
        for (int i = 0; i < joins; i++) {
            String key = i == 0 && !own ? way : i == joins - 1 && own ? "K2" : "K1";
            out.add(new Step(tables.get(i + 1), key, tables.get(i), "ID", i == at ? loose : Loose.NO));
        }
        return out;
    }

    /** By query, its answer: the rows as text, in order, or a fetch's objects. */
    private static Map<String, String> queries(Case c, boolean dated) {
        Map<String, List<String>> people = new TreeMap<>();
        Map<String, List<String>> others = new TreeMap<>();
        ROWS.get("OFFICE").forEach(o -> people.put(o.name(), reached(o, c.way(true, false))));
        ROWS.get("SHOP").forEach(o -> people.put(o.name(), reached(o, c.way(false, false))));
        ROWS.get("OFFICE").forEach(o -> others.put(o.name(), reached(o, c.way(true, true))));
        ROWS.get("SHOP").forEach(o -> others.put(o.name(), reached(o, c.way(false, true))));
        String all = c.type() + ".all(" + (dated ? "%2021-01-01" : "") + ")";
        Map<String, String> out = new LinkedHashMap<>();
        out.put(all + "->project(~[n: x|$x.name, p: x|$x.people.name])", lines(people, p -> p.isEmpty() ? List.of("null") : p));
        out.put(all + "->project(~[n: x|$x.name, o: x|$x.others.name])", lines(others, p -> p.isEmpty() ? List.of("null") : p));
        out.put(all + "->project(~[n: x|$x.name, s: x|$x.people->size()])", lines(people, p -> List.of("" + p.size())));
        out.put(all + "->project(~[n: x|$x.name, s: x|$x.people->filter(p|$p.name != $x.skip)->size()])",
                lines(people, p -> List.of("" + p.stream().filter(n -> !n.equals("Ann")).count())));
        out.put(all + "->project(~[n: x|$x.name, p: x|$x.people->filter(p|$p.name != $x.skip).name])",
                lines(people, p -> p.stream().allMatch("Ann"::equals) ? List.of("null")
                        : p.stream().filter(n -> !n.equals("Ann")).toList()));
        out.put(all + "->filter(x|$x.people->exists(p|$p.name == 'Bob'))->project(~[n: x|$x.name])",
                lines(people, p -> p.contains("Bob") ? List.of("") : List.of()));
        out.put(all + "->filter(x|$x.people->size() > 1)->project(~[n: x|$x.name])",
                lines(people, p -> p.size() > 1 ? List.of("") : List.of()));
        out.put(all + "->filter(x|$x.people->size() > $x.others->size())->project(~[n: x|$x.name])", people.entrySet().stream()
                .filter(e -> e.getValue().size() > others.get(e.getKey()).size()).map(e -> e.getKey() + " ").toList().toString());
        String tree = "(#{" + c.type() + "{name, people{name}}}#)";
        out.put(all + "->graphFetch" + tree + "->serialize" + tree, people.entrySet().stream().map(e -> "{\"name\":\"" + e.getKey()
                + "\",\"people\":[" + String.join(",", e.getValue().stream().map(n -> "{\"name\":\"" + n + "\"}").toList())
                + "]}").toList().toString().replace("}, {\"name\":\"o", "},{\"name\":\"o").replace("}, {\"name\":\"s", "},{\"name\":\"s"));
        out.put(all + "->project(~[n: x|$x.name, s: x|$x.names->size()])", lines(people, p -> List.of("" + p.size())));
        out.put(all + "->project(~[n: x|$x.name, s: x|$x.names->filter(n|$n != 'Ann')->size()])",
                lines(people, p -> List.of("" + p.stream().filter(n -> !n.equals("Ann")).count())));
        out.put(all + "->filter(x|$x.names->contains('Bob'))->project(~[n: x|$x.name])",
                lines(people, p -> p.contains("Bob") ? List.of("") : List.of()));
        out.put(all + "->filter(x|$x.names->isEmpty() || ($x.people->size() > 1))->project(~[n: x|$x.name])",
                lines(people, p -> p.size() != 1 ? List.of("") : List.of()));
        String names = "(#{" + c.type() + "{name, names}}#)";
        out.put(all + "->graphFetch" + names + "->serialize" + names, people.entrySet().stream().map(e -> "{\"name\":\"" + e.getKey()
                + "\",\"names\":[" + String.join(",", e.getValue().stream().map(n -> "\"" + n + "\"").toList()) + "]}")
                .toList().toString().replace("}, {", "},{"));
        return out;
    }

    private static List<String> reached(Row object, List<Step> way) {
        List<Row> at = way.isEmpty() ? List.of() : List.of(object);
        for (Step step : way) {
            at = at.stream().flatMap(n -> ROWS.get(step.far()).stream().filter(f -> step.holds(f, n))).toList();
        }
        return at.stream().map(Row::name).sorted().toList();
    }

    private static String lines(Map<String, List<String>> people, java.util.function.Function<List<String>, List<String>> of) {
        return people.entrySet().stream().flatMap(e -> of.apply(e.getValue()).stream().map(v -> e.getKey() + " " + v))
                .sorted().toList().toString();
    }

    /** The rows as {@link #lines} writes them. A row on the way that reaches nobody has a row of its own in a column of
     *  names, which is another matter (register join-chain-empty-row): one empty row is left, and only for an object
     *  without people. */
    private static String answer(Lean.Result r, boolean fetched) {
        if (fetched) {
            return r.jsonInAnyOrder();
        }
        List<String> out = new ArrayList<>();
        for (List<Object> row : r.rows()) {
            String line = row.get(0) + " " + (row.size() == 1 ? "" : row.get(1));
            boolean empty = row.size() > 1 && row.get(1) == null;
            if (!empty || !out.contains(line) && r.rows().stream().noneMatch(o -> o.get(0).equals(row.get(0)) && o.get(1) != null)) {
                out.add(line);
            }
        }
        return out.stream().sorted().toList().toString();
    }

    private static String model(List<Case> cases, boolean dated) {
        StringBuilder classes = new StringBuilder(element("Class", "m::Staff { id: Integer[1]; name: String[1]; }")
                + element("Class", "m::Person { name: String[1]; }"));
        StringBuilder sets = new StringBuilder("*m::Staff: " + set("STAFF", "id: [m::DB] STAFF.ID")
                + "*m::Person: " + union("pa", "pb") + "m::Person[pa]: " + set("STAFF", "") + "m::Person[pb]: " + set("TEMP", ""));
        Map<String, String> joins = new TreeMap<>();
        for (Case c : cases) {
            boolean plain = c.people() == People.PLAIN;
            boolean id = c.people() != People.OTHERS;
            classes.append(element("Class", (dated ? "<<temporal.businesstemporal>> " : "") + c.type() + " { "
                    + (id ? "id: Integer[1]; " : "") + "name: String[1]; skip: String[1]; people: m::"
                    + (plain ? "Staff" : "Person") + "[*]; others: m::" + (plain ? "Staff" : "Person") + "[*]; names: String[*]; }"));
            String set = c.type().substring(3);
            sets.append("*").append(c.type()).append(": ").append(union(set + "o", set + "s"));
            for (boolean office : List.of(true, false)) {
                String table = office ? "OFFICE" : "SHOP";
                StringBuilder lines = new StringBuilder((id ? "id: [m::DB] " + table + ".ID, " : "") + "skip: [m::DB] " + table + ".SKIP");
                for (boolean others : List.of(false, true)) {
                    List<Step> way = c.way(office, others);
                    way.forEach(s -> joins.put(s.name(), s.join()));
                    String target = plain || way.isEmpty() ? "" : way.get(way.size() - 1).far().equals("TEMP") ? "[pb]" : "[pa]";
                    lines.append(way.isEmpty() ? "" : (others ? ", others" : ", people") + target + ": " + way(way)
                            + (others ? "" : ", names: " + way(way) + " | " + way.get(way.size() - 1).far() + ".NAME"));
                }
                sets.append(c.type()).append("[").append(set).append(office ? "o" : "s").append("]: ").append(set(table, lines.toString()));
            }
        }
        StringBuilder tables = new StringBuilder();
        for (String t : ROWS.keySet()) {
            boolean versions = dated && !t.equals("STAFF") && !t.equals("TEMP");
            tables.append(element("Table", t + " (" + (versions ? "milestoning(business(BUS_FROM = FRM, BUS_THRU = THR)) " : "")
                    + "ID INTEGER PRIMARY KEY, NAME VARCHAR(20), SKIP VARCHAR(20), K1 INTEGER, K2 INTEGER, HQ INTEGER"
                    + (versions ? ", FRM DATE PRIMARY KEY, THR DATE" : "") + ")"));
        }
        return "###Pure\n" + classes + "###Relational\n" + element("Database", "m::DB (") + tables
                + String.join("\n", joins.values()) + ")\n###Mapping\n" + element("Mapping", "m::M (") + sets
                + ")\n###Connection\n" + element("RelationalDatabaseConnection",
                        "m::Connection { store: m::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }")
                + "###Runtime\n" + element("Runtime",
                        "m::R { mappings: [ m::M ]; connections: [ m::DB: [ c: m::Connection ] ]; }");
    }

    private static String way(List<Step> steps) {
        return String.join(" > ", steps.stream().map(s -> "[m::DB] @" + s.name()).toList());
    }

    private static String element(String kind, String rest) {
        return kind + " " + rest + "\n";
    }

    private static String union(String first, String second) {
        return "Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_("
                + first + ", " + second + ") }\n";
    }

    private static String set(String table, String lines) {
        return "Relational { ~mainTable [m::DB] " + table + " name: [m::DB] " + table + ".NAME"
                + (lines.isEmpty() ? "" : ", " + lines) + " }\n";
    }

    /** A dated table's rows, and before 2020 others, whose keys lead elsewhere. */
    private void load(boolean dated) {
        List<String> sql = new ArrayList<>();
        ROWS.forEach((t, rows) -> {
            boolean versions = dated && !t.equals("STAFF") && !t.equals("TEMP");
            sql.add("DROP TABLE IF EXISTS " + t);
            sql.add("CREATE TABLE " + t + " (ID INTEGER, NAME VARCHAR(20), SKIP VARCHAR(20), K1 INTEGER, K2 INTEGER, HQ INTEGER"
                    + (versions ? ", FRM DATE, THR DATE)" : ")"));
            for (Row r : rows) {
                String row = "INSERT INTO " + t + " VALUES (" + r.id() + ", '" + r.name() + "', 'Ann', ";
                sql.add(row + r.k1() + ", " + r.k2() + ", " + r.hq() + (versions ? ", '2020-01-01', '9999-12-31')" : ")"));
                if (versions) {
                    sql.add(row + (r.id() % 3 + 1) + ", " + (r.id() % 2 + 1) + ", 1, '2010-01-01', '2020-01-01')");
                }
            }
        });
        for (String s : sql) {
            try (Fixture f = Fixture.on(session)) {
                f.execute(s);
            }
        }
    }
}
