// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import com.legend.testing.LaneFloor;
import com.legend.testing.Lean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A FILTER WRITTEN AFTER A WINDOW, IN EACH EDITION (the user, 2026-12-13: "The rule is that each edition is faithful
 * to its upstream - pure edition to pure and engine edition to engine - lite I think we said to use Pure mostly").
 * legend-pure computes the window over every row and then filters, for every extend; lite does as legend-pure does;
 * legend-engine does too, but for one extend, one aggregate column over a window, which its SQL generator leaves
 * unwrapped, so the filter runs first and the window reads only the rows it keeps (each answer below run on
 * legend-engine 4.145.0 over H2 and DuckDB, the spike of 2026-12-13). Group A: Peter (age 23, salary 10) and John
 * (30, 20); group C: Oliver (26, 30) and Fabrice (45, 40). The filter keeps everyone but Peter.
 */
@DisplayName("A filter after a window, in each edition")
@org.junit.jupiter.api.extension.ExtendWith(LaneFloor.class)
class FilterAfterAWindowTest {

    private static final String MODEL = """
            ###Relational
            Database store::DB
            (
              Table PERSON (ID INTEGER, NAME VARCHAR(100), AGE INTEGER, GRP VARCHAR(20), SAL INTEGER)
            )

            ###Connection
            RelationalDatabaseConnection store::Conn { type: DuckDB; specification: DuckDB { }; auth: Test; }

            ###Runtime
            Runtime test::RT { mappings: [ ]; connections: [ store::DB: [ environment: store::Conn ] ]; }
            """;

    private static final String SUM = "#>{store::DB.PERSON}#->extend(over(~GRP), ~TOTAL:{p,w,r|$r.SAL}:y|$y->plus())";

    private Connection conn;

    @BeforeEach
    void setUp() throws SQLException {
        conn = LaneFloor.backend().open();
        try (Statement s = conn.createStatement()) {
            s.execute("CREATE TABLE PERSON (ID INT, NAME VARCHAR(100), AGE INT, GRP VARCHAR(20), SAL INT)");
            s.execute("INSERT INTO PERSON VALUES (1, 'Peter', 23, 'A', 10), (2, 'John', 30, 'A', 20),"
                    + " (3, 'Oliver', 26, 'C', 30), (4, 'Fabrice', 45, 'C', 40)");
        }
    }

    @AfterEach
    void tearDown() throws SQLException {
        if (conn != null && !conn.isClosed()) {
            conn.close();
        }
    }

    /** lite's door, legend-pure's and legend-engine's: each types the code in its edition. */
    private static final Map<String, Lean.Door> DOORS = Map.of("lite", Lean.Door.LITE,
            "pure", com.legend.testing.EdgeDoors.PURE, "engine", com.legend.testing.EdgeDoors.ENGINE);

    /** The query's rows through {@code door}, as each name's second column. */
    private Map<String, Object> byName(Lean.Door door, String query) {
        Lean.Result r = Lean.runAt(MODEL, query, "test::RT", conn, door);
        Map<String, Object> out = new TreeMap<>();
        for (var row : r.rows()) {
            Object v = row.get(1);
            out.put(String.valueOf(row.get(0)), v instanceof Number n ? (Object) n.intValue() : v);
        }
        return out;
    }

    @Test
    @DisplayName("one aggregate column over a window: every row summed in lite's and legend-pure's editions, "
            + "the kept rows alone in legend-engine's")
    void oneAggregateColumnOverAWindow() {
        String query = SUM + "->filter(x|$x.AGE > 25)->select(~[NAME, TOTAL])";
        Map<String, Object> everyRow = Map.of("John", 30, "Oliver", 70, "Fabrice", 70);
        assertEquals(everyRow, byName(Lean.Door.LITE, query));
        assertEquals(everyRow, byName(com.legend.testing.EdgeDoors.PURE, query));
        assertEquals(Map.of("John", 20, "Oliver", 70, "Fabrice", 70), byName(com.legend.testing.EdgeDoors.ENGINE, query));
    }

    @Test
    @DisplayName("a plain extend or a select between them: still the kept rows alone in legend-engine's edition")
    void aStepBetweenSharesTheWindowsSelect() {
        // legend-engine writes both steps into the window's own select, and the filter as its WHERE (run on H2 and
        // DuckDB, 2026-12-13)
        String extended = SUM + "->extend(~D:x|$x.NAME)->filter(x|$x.AGE > 25)->select(~[NAME, TOTAL])";
        String selected = SUM + "->select(~[NAME, AGE, TOTAL])->filter(x|$x.AGE > 25)->select(~[NAME, TOTAL])";
        for (String query : java.util.List.of(extended, selected)) {
            assertEquals(Map.of("John", 30, "Oliver", 70, "Fabrice", 70), byName(Lean.Door.LITE, query), query);
            assertEquals(Map.of("John", 30, "Oliver", 70, "Fabrice", 70),
                    byName(com.legend.testing.EdgeDoors.PURE, query), query);
            assertEquals(Map.of("John", 20, "Oliver", 70, "Fabrice", 70),
                    byName(com.legend.testing.EdgeDoors.ENGINE, query), query);
        }
    }

    @Test
    @DisplayName("an array of one aggregate column, a lag: every row read, in every edition")
    void everyOtherExtendReadsEveryRow() {
        String array = "#>{store::DB.PERSON}#->extend(over(~GRP), ~[TOTAL:{p,w,r|$r.SAL}:y|$y->plus()])"
                + "->filter(x|$x.AGE > 25)->select(~[NAME, TOTAL])";
        String lag = "#>{store::DB.PERSON}#->extend(over(~GRP, ~SAL->ascending()), ~PREV:{p,w,r|$p->lag($r).NAME})"
                + "->filter(x|$x.AGE > 25)->select(~[NAME, PREV])";
        java.util.HashMap<String, Object> prev = new java.util.HashMap<>();
        prev.put("John", "Peter");
        prev.put("Oliver", null);
        prev.put("Fabrice", "Oliver");
        DOORS.forEach((name, door) -> {
            assertEquals(Map.of("John", 30, "Oliver", 70, "Fabrice", 70), byName(door, array), name);
            assertEquals(prev, byName(door, lag), name);
        });
    }

    @Test
    @DisplayName("a filter of the window's own column, or of its partition column alone, reads as written in every "
            + "edition")
    void aFilterOfTheWindowsColumnOrItsPartition() {
        DOORS.forEach((name, door) -> {
            assertEquals(Map.of("Oliver", 70, "Fabrice", 70),
                    byName(door, SUM + "->filter(x|$x.TOTAL > 50)->select(~[NAME, TOTAL])"), name);
            assertEquals(Map.of("Peter", 30, "John", 30),
                    byName(door, SUM + "->filter(x|$x.GRP == 'A')->select(~[NAME, TOTAL])"), name);
        });
    }
}
