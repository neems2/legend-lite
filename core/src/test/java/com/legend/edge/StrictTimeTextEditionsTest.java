// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.edge;

import com.legend.Compiler;
import com.legend.compiler.spec.edition.Edition;
import com.legend.database.Databases;
import com.legend.exec.Sessions;
import com.legend.model.ConnectionDefinition.DatabaseType;
import com.legend.sql.DialectCapability;
import com.legend.testbackend.Fixture;
import com.legend.testing.EdgeDoors;
import com.legend.testing.LaneFloor;
import com.legend.testing.Lean;
import com.legend.values.PureTimeLiteral;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** A StrictTime property mapped to a column of text, in each edition: lite's and legend-pure's read the time, and refuse
 *  text that is none; legend-engine's answers the text as written, and compares it as the time it is. */
class StrictTimeTextEditionsTest {

    private static final String MODEL = """
            ###Pure
            Class t::Desk { id: Integer[1]; cutoff: StrictTime[0..1]; parentCutoff: StrictTime[0..1]; }
            Class t::Seat { id: Integer[1]; cutoff: StrictTime[0..1]; number: Number[0..1]; day: Date[0..1]; }
            ###Relational
            Database t::DB ( Table DESK ( ID INTEGER PRIMARY KEY, PARENT INTEGER, CUTOFF VARCHAR(16), DAY DATE )
               Join Parent(DESK.PARENT = {target}.ID) )
            ###Mapping
            Mapping t::M ( *t::Desk: Relational { ~mainTable [t::DB]DESK id: [t::DB]DESK.ID, cutoff: [t::DB]DESK.CUTOFF,
               parentCutoff: [t::DB]@Parent | DESK.CUTOFF }
               *t::Seat: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(own, other) }
               t::Seat[own]: Relational { ~mainTable [t::DB]DESK id: [t::DB]DESK.ID, cutoff: [t::DB]DESK.CUTOFF,
                  number: [t::DB]DESK.ID, day: [t::DB]DESK.DAY }
               t::Seat[other]: Relational { ~mainTable [t::DB]DESK id: [t::DB]DESK.PARENT } )
            ###Connection
            RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime t::R { mappings: [ t::M ]; connections: [ t::DB: [ c: t::C ] ]; }
            """;

    private static final String CUTOFFS = "->sortBy(d|$d.id)->project(~[c: d|$d.cutoff, p: d|$d.parentCutoff])";

    /** {@code query}'s rows through {@code door}, over desks 1, 2, ... holding {@code cutoffs}, each the next one's
     *  parent: a query of the desks, or a whole one where it starts with {@code |}. */
    private static String rows(Lean.Door door, String query, String... cutoffs) {
        List<List<String>> desks = new ArrayList<>();
        for (int i = 0; i < cutoffs.length; i++) {
            desks.add(Arrays.asList(Integer.toString(i + 1), i == 0 ? null : Integer.toString(i), cutoffs[i], "2024-01-01"));
        }
        try (Sessions.Session on = LaneFloor.backend().openSession(door.opens()); Fixture tables = Fixture.on(on)) {
            tables.seed(Compiler.parseModel(MODEL).elements(), Map.of("DESK", desks));
            return Lean.runAt(MODEL, query.startsWith("|") ? query : "|t::Desk.all()" + query, "t::R", on, door).rows().stream()
                    .map(r -> r.stream().map(v -> v instanceof PureTimeLiteral at ? "%" + at.canonicalText() : v).toList())
                    .toList().toString();
        }
    }

    @Test
    @DisplayName("lite's and legend-pure's editions answer the time, and refuse text that is none")
    void aTime() {
        for (Lean.Door door : List.of(Lean.Door.LITE, EdgeDoors.PURE)) {
            assertEquals("[[%17:30:00, null], [%07:30:00, %17:30:00], [null, %07:30:00]]",
                    rows(door, CUTOFFS, "17:30", "7:30:00", null));
            assertThrows(RuntimeException.class, () -> rows(door, CUTOFFS, "noon"));
        }
    }

    private static final String BOTH = "->project(~[i: d|$d.id, c: d|$d.cutoff])";

    /** Queries that hold no time, with legend-engine's edition's answers over desks of {@code 17:30}, {@code 7:30:00},
     *  {@code noon} and none. */
    private static final Map<String, String> HOLDING_NO_TIME = Map.ofEntries(
            Map.entry(CUTOFFS, "[[17:30, null], [7:30:00, 17:30], [noon, 7:30:00], [null, noon]]"),
            Map.entry("->sortBy(d|$d.id)->project(~[t: d|$d.cutoff->map(c|$c->toString() + 'x')])",
                    "[[17:30x], [7:30:00x], [noonx], [null]]"),
            Map.entry(BOTH + "->sort(~c->ascending())", "[[1, 17:30], [2, 7:30:00], [3, noon], [4, null]]"),
            Map.entry(BOTH + "->groupBy(~[c], ~[n: r|$r.i : y|$y->count()])->sort(~c->ascending())",
                    "[[17:30, 1], [7:30:00, 1], [noon, 1], [null, 1]]"),
            Map.entry(BOTH + "->rename(~c, ~k)->select(~[k])->distinct()->sort(~k->ascending())",
                    "[[17:30], [7:30:00], [noon], [null]]"),
            Map.entry("->filter(d|$d.cutoff->isEmpty())->project(~[i: d|$d.id])", "[[4]]"),
            Map.entry(BOTH + "->extend(over(~i->ascending()), ~n: {p, w, r|$p->rowNumber($r)})->sort(~i->ascending())",
                    "[[1, 17:30, 1], [2, 7:30:00, 2], [3, noon, 3], [4, null, 4]]"),
            Map.entry(BOTH + "->extend(over(~i->ascending()), ~n: {p, w, r|$p->lag($r).c})->sort(~i->ascending())",
                    "[[1, 17:30, null], [2, 7:30:00, 17:30], [3, noon, 7:30:00], [4, null, noon]]"),
            Map.entry("->project([d|$d.id, d|$d.cutoff], ['i', 'c'])->olapGroupBy([], asc('i'), y|$y->rank(), 'r')->sort('i')",
                    "[[1, 17:30, 1], [2, 7:30:00, 2], [3, noon, 3], [4, null, 4]]"),
            Map.entry("->project(~[i: d|$d.id, c: d|$d.cutoff, q: d|$d.parentCutoff])->extend(over(~i->ascending()),"
                    + " ~n: {p, w, r|$p->rowNumber($r)})->filter(r|$r.c == $r.q)->select(~[i])", "[]"),
            Map.entry(BOTH + "->pivot(~[i], ~[n: x|$x.c : y|$y->max()])", "[[17:30, 7:30:00, noon, null]]"),
            Map.entry("->project(~[i: d|$d.id, c: d|if($d.id == 1, |[], |$d.cutoff), e: d|[]->cast(@StrictTime)])",
                    "[[1, null, null], [2, 7:30:00, null], [3, noon, null], [4, null, null]]"),
            Map.entry("|t::Seat.all()->filter(s|$s.id->isNotEmpty())->project(~[c: s|$s.cutoff])->distinct()->sort(~c->ascending())",
                    "[[17:30], [7:30:00], [noon], [null]]"));

    @Test
    @DisplayName("legend-engine's edition holds the text as written, a word too, in a query that holds no time")
    void theText() {
        HOLDING_NO_TIME.forEach((query, answer) -> assertEquals(answer,
                rows(EdgeDoors.ENGINE, query, "17:30", "7:30:00", "noon", null), query));
    }

    @Test
    @DisplayName("in a query that holds no time, legend-engine's edition writes the SQL of a String property over the column")
    void aStringsSql() {
        String strings = MODEL.replace("utoff: StrictTime[0..1]", "utoff: String[0..1]");
        for (DatabaseType database : Databases.relational()) {
            for (String query : HOLDING_NO_TIME.keySet()) {
                // (an empty list cast to a time has no String of its own to be compared with)
                String asked = (query.startsWith("|") ? query : "|t::Desk.all()" + query)
                        .replace(", e: d|[]->cast(@StrictTime)", "");
                assertEquals(noText(sql(strings, Edition.ENGINE, database, asked)),
                        noText(sql(MODEL, Edition.ENGINE, database, asked)), database + asked);
            }
        }
    }

    /** {@code sql} with a text that is not there written one way: a database may take the bare NULL for it. */
    private static String noText(String sql) {
        return sql.replaceAll("CAST\\(NULL AS (?!TIME)[^)]*\\)", "NULL");
    }

    @Test
    @DisplayName("a union with a member that lacks a property answers its other properties as every edition does")
    void aUnionsOtherProperties() {
        for (Lean.Door door : List.of(Lean.Door.LITE, EdgeDoors.PURE, EdgeDoors.ENGINE)) {
            assertEquals("[[1.0, 2024-01-01T00:00:00.000000000], [2.0, 2024-01-01T00:00:00.000000000], [null, null]]",
                    rows(door, "|t::Seat.all()->filter(s|$s.id->isNotEmpty())->project(~[n: s|$s.number, d: s|$s.day])"
                            + "->distinct()->sort(~n->ascending())", "17:30", "noon"));
        }
    }

    /** A store with a column of the database's own time type, which legend-engine's grammar has none of. */
    @Test
    @DisplayName("a query over a table with a time column holds a time, whatever it reads of it")
    void besideATimeColumn() {
        String timed = MODEL.replace("DAY DATE", "DAY TIME").replace("day: Date[0..1]", "day: StrictTime[0..1]");
        for (String query : List.of("|t::Desk.all()" + BOTH, "|t::Seat.all()->filter(s|$s.cutoff == $s.day)->project(~[i: s|$s.id])",
                "|#>{t::DB.DESK}#->select(~[DAY])->rename(~DAY, ~c)->concatenate(t::Desk.all()->project(~[c: d|$d.cutoff]))"
                        + "->distinct()->size()->from(t::R)")) {
            assertEquals(readsOfTheColumn(sql(timed, Edition.LITE, Databases.PLATFORM, query)),
                    readsOfTheColumn(sql(timed, Edition.ENGINE, Databases.PLATFORM, query)), query);
        }
    }

    @Test
    @DisplayName("two such columns compare as times, and in legend-engine's edition as the texts they hold")
    void comparedWithEachOther() {
        String same = "->filter(d|$d.cutoff == $d.parentCutoff)->sortBy(d|$d.id)->project(~[i: d|$d.id])";
        for (Lean.Door door : List.of(Lean.Door.LITE, EdgeDoors.PURE)) {
            assertEquals("[[2], [3]]", rows(door, same, "17:30", "17:30:00", "17:30:00"));
        }
        assertEquals("[[3], [5]]", rows(EdgeDoors.ENGINE, same, "17:30", "17:30:00", "17:30:00", "noon", "noon"));
    }

    private static final String IDS = "->sortBy(d|$d.id)->project(~[i: d|$d.id])";

    private static final String SAME = "->filter(r|$r.c == %17:30:00)->sort(~i->ascending())->select(~[i])";

    /** Queries that hold a time, each answering the desks whose property is 17:30:00. */
    private static final List<String> BESIDE_A_TIME = List.of(
            "->filter(d|$d.cutoff == %17:30:00)" + IDS,
            "->filter(d|%17:30:00 == $d.cutoff)" + IDS,
            "->filter(d|!($d.cutoff != %17:30:00))" + IDS,
            "->filter(d|$d.cutoff->in([%17:30:00, %18:00:00]))" + IDS,
            "->filter(d|$d.cutoff->contains(%17:30:00))" + IDS,
            "->filter(d|[%17:30:00, %18:00:00]->contains($d.cutoff->toOne()))" + IDS,
            "->filter(d|[$d.cutoff->toOne(), $d.cutoff->toOne()] == [%17:30:00, %17:30:00])" + IDS,
            "->filter(d|[%17:30:00, %18:00:00]->indexOf($d.cutoff->toOne()) == 0)" + IDS,
            "->filter(d|if($d.id == 9, |%18:00:00, |$d.cutoff->toOne()) == %17:30:00)" + IDS,
            "->filter(d|$d.cutoff->defaultIfEmpty(%18:00:00) == %17:30:00)" + IDS,
            "->filter(d|[$d.cutoff->toOne(), %18:00:00]->at(0) == %17:30:00)" + IDS,
            "->filter(d|pair($d.cutoff->toOne(), 1) == pair(%17:30:00, 1))" + IDS,
            "->filter(d|list([$d.cutoff->toOne()]) == list([%17:30:00]))" + IDS,
            "->filter(d|$d.cutoff->toOne()->in([1, %17:30:00, 'a']))" + IDS,
            "->filter(d|[1, %17:30:00, 'a']->contains($d.cutoff->toOne()))" + IDS,
            "->filter(d|[1, $d.cutoff->toOne()] == [1, %17:30:00])" + IDS,
            "->filter(d|'17:30:00'->cast(@StrictTime) == $d.cutoff)" + IDS,
            "->filter(d|$d.cutoff->isNotEmpty())->filter(d|$d.cutoff->toOne()->toString()->cast(@StrictTime)"
                    + "->in([1, %17:30:00, 'a']))" + IDS,
            "->filter(d|$d.id < 4)->filter(d|newMap([pair($d.cutoff->toOne(), 1)])->get(%17:30:00) == 1)" + IDS,
            "->filter(d|$d.id < 4)->filter(d|newMap([pair(%17:30:00, 1)])->get($d.cutoff->toOne()) == 1)" + IDS,
            BOTH + "->extend(over(~i->ascending()), ~z: {p, w, r|if($r.i == 9, |%18:00:00, |$p->lag($r, 0).c->toOne())})"
                    + "->filter(r|$r.z == %17:30:00)->sort(~i->ascending())->select(~[i])",
            BOTH + SAME, BOTH + "->extend(~t: r|%17:30:00)->filter(r|$r.c == $r.t)->sort(~i->ascending())->select(~[i])");

    /** The SQL {@code edition}'s code plans for {@code query}, or the sentence it is refused by, over a connection to
     *  {@code database}. */
    private static String sql(Edition edition, DatabaseType database, String query) {
        return sql(MODEL, edition, database, query);
    }

    private static String sql(String model, Edition edition, DatabaseType database, String query) {
        try {
            return Compiler.query(Compiler.compileModel(model.replace("type: DuckDB;", "type: " + database.name() + ";")), query).inEdition(edition).plan("t::R")
                    .sql();
        } catch (DialectCapability refused) {
            return refused.getMessage();
        }
    }

    @Test
    @DisplayName("in a query that holds a time, legend-engine's edition writes lite's SQL, whatever holds the two")
    void litesSql() {
        List<String> queries = new ArrayList<>(BESIDE_A_TIME);
        queries.addAll(List.of("->project(~[c: d|$d.cutoff, t: d|%09:00:00])", "->filter(d|$d.cutoff == %17:30:00)" + BOTH,
                ".cutoff->contains(%17:30:00)", "->filter(d|$d.id == 2).cutoff == %17:30:00",
                "->map(d|$d.cutoff->toOne())->concatenate(%17:30:00)->distinct()->size()",
                "->project(~[c: d|$d.cutoff])->concatenate(t::Desk.all()->project(~[c: d|%17:30:00]))->distinct()->size()"));
        for (DatabaseType database : Databases.relational()) {
            for (String query : queries) {
                String lites = sql(Edition.LITE, database, "|t::Desk.all()" + query);
                String engines = sql(Edition.ENGINE, database, "|t::Desk.all()" + query);
                if (query.contains(") == pair(") || query.contains(") == list(")) {
                    // (legend-engine's own equality of two containers: the operator differs, the values do not)
                    assertEquals(readsOfTheColumn(lites), readsOfTheColumn(engines), database + query);
                } else {
                    assertEquals(lites, engines, database + query);
                }
            }
        }
    }

    /** The ways {@code sql} reads the property's column, each with the type it is cast to. */
    private static List<String> readsOfTheColumn(String sql) {
        return Pattern.compile("CUTOFF\\S*(?: AS \\w+)?").matcher(sql).results().map(r -> r.group()).distinct().toList();
    }

    @Test
    @DisplayName("in a query that holds a time, which legend-engine cannot run, every edition reads the time")
    void besideATime() {
        for (Lean.Door door : List.of(Lean.Door.LITE, EdgeDoors.PURE, EdgeDoors.ENGINE)) {
            for (String same : BESIDE_A_TIME) {
                assertEquals("[[1], [3]]", rows(door, same, "17:30:00", "7:30:00", "17:30", null), door + same);
            }
            assertEquals("[[%17:30:00], [%17:30:00]]", rows(door, "->filter(d|$d.cutoff == %17:30:00)->project(~[c: d|$d.cutoff])",
                    "17:30:00", "7:30:00", "17:30", null));
            assertEquals("[[2]]", rows(door, "->map(d|$d.cutoff->toOne())->concatenate(%17:30:00)->distinct()->size()",
                    "17:30:00", "7:30:00", "17:30"));
            assertThrows(RuntimeException.class, () -> rows(door, "->filter(d|$d.cutoff == %17:30:00)" + IDS, "noon"));
        }
    }

    @Test
    @DisplayName("a list of the property's values beside a time, or a list of times, is the list of the times they are")
    void aListOfThem() {
        for (Lean.Door door : List.of(Lean.Door.LITE, EdgeDoors.PURE, EdgeDoors.ENGINE)) {
            for (String same : List.of(".cutoff->contains(%17:30:00)",
                    "->filter(d|$d.id == 2).cutoff == %17:30:00",
                    "->sortBy(d|$d.id)->map(d|$d.cutoff->toOne()) == [%07:30:00, %17:30:00]",
                    "->sortBy(d|$d.id)->map(d|$d.cutoff->toOne())->concatenate(%18:00:00)"
                            + " == [%07:30:00, %17:30:00, %18:00:00]")) {
                assertEquals("[[true]]", rows(door, same, "7:30:00", "17:30"), door + same);
            }
            assertEquals("[[false]]", rows(door, "->filter(d|$d.id == 2).cutoff != %17:30:00", "7:30:00", "17:30"));
        }
    }
}
