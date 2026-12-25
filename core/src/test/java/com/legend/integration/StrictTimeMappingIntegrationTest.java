// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import com.legend.error.DataError;
import com.legend.exec.Sessions;
import com.legend.testbackend.Fixture;
import com.legend.testing.LaneFloor;
import com.legend.testing.Lean;
import com.legend.values.PureTimeLiteral;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The two Pure types a legend-engine store has no column type for: a StrictTime over a text column, and a Byte over
 *  a whole number's. */
@DisplayName("A StrictTime property over a text column, a Byte over a TINYINT")
@ExtendWith(LaneFloor.class)
class StrictTimeMappingIntegrationTest {

    private static final String MODEL = """
            ###Pure
            Class t::Desk
            {
               id: Integer[1];
               cutoff: StrictTime[0..1];
               padded: StrictTime[0..1];
               parentCutoff: StrictTime[0..1];
               parentPadded: StrictTime[0..1];
               parent: t::Desk[0..1];
               octet: Byte[0..1];
               parentOctet: Byte[0..1];
            }
            ###Relational
            Database t::DB
            (
               Table DESK (ID INTEGER PRIMARY KEY, PARENT INTEGER, CUTOFF VARCHAR(16), LONG_CUTOFF VARCHAR(16),
                  OCTET TINYINT)
               Join Parent(DESK.PARENT = {target}.ID)
            )
            ###Mapping
            Mapping t::M
            (
               *t::Desk: Relational
               {
                  ~mainTable [t::DB]DESK
                  id: [t::DB]DESK.ID,
                  cutoff: [t::DB]DESK.CUTOFF,
                  padded: substring([t::DB]DESK.LONG_CUTOFF, 2, 8),
                  parentCutoff: [t::DB]@Parent | DESK.CUTOFF,
                  parentPadded: [t::DB]@Parent | substring(DESK.LONG_CUTOFF, 2, 8),
                  parent: [t::DB]@Parent,
                  octet: [t::DB]DESK.OCTET,
                  parentOctet: [t::DB]@Parent | DESK.OCTET
               }
            )
            ###Connection
            RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime t::R { mappings: [ t::M ]; connections: [ t::DB: [ c: t::C ] ]; }
            """;

    private static final String OTHER_KINDS = """
            ###Pure
            Class t::Desk { id: Integer[1]; cutoff: StrictTime[0..1]; }
            ###Relational
            Database t::DB ( Table DESK (ID INTEGER PRIMARY KEY, PARENT INTEGER, STAMP TIMESTAMP, DAY DATE) )
            ###Mapping
            Mapping t::M
            (
               *t::Desk: Relational
               {
                  ~mainTable [t::DB]DESK
                  id: [t::DB]DESK.ID,
                  cutoff: coalesce([t::DB]DESK.STAMP, [t::DB]DESK.STAMP)
               }
            )
            """;

    private Sessions.Session connection;

    @BeforeEach
    void setUp() {
        connection = LaneFloor.backend().openSession();
        try (Fixture tables = Fixture.on(connection)) {
            tables.seed(com.legend.Compiler.parseModel(MODEL).elements(), Map.of("DESK", List.of(
                    Arrays.asList("1", null, "17:30:00", "T17:30:59", "-128"),
                    Arrays.asList("2", "1", "00:00:00", "T00:00:59", "127"),
                    Arrays.asList("3", "2", null, null, null),
                    Arrays.asList("4", "3", "17:30:00", "T17:30:59", "0"))));
        }
    }

    @AfterEach
    void tearDown() {
        connection.close();
    }

    private String rows(String query) {
        return rows(query, connection);
    }

    private static String rows(String query, Sessions.Session on) {
        return Lean.run(MODEL, "|t::Desk.all()" + query, "t::R", on).rows().stream()
                .map(r -> r.stream().map(v -> v instanceof PureTimeLiteral at ? at.canonicalText() : v).toList())
                .toList().toString();
    }

    private String ids(String condition) {
        return rows("->filter(d|" + condition + ")->sortBy(d|$d.id)->project(~[id: d|$d.id])");
    }

    @Test
    @DisplayName("answers the column's time: of a column, an expression, a join's column and a navigation")
    void projects() {
        assertEquals("[[17:30:00, 17:30:59, null, null], [00:00:00, 00:00:59, 17:30:00, 17:30:00],"
                + " [null, null, 00:00:00, 00:00:00], [17:30:00, 17:30:59, null, null]]",
                rows("->sortBy(d|$d.id)->project(~[c: d|$d.cutoff, p: d|$d.padded, j: d|$d.parentCutoff,"
                        + " n: d|$d.parent.cutoff])"));
    }

    @Test
    @DisplayName("is equal to a time as Pure compares: an absent time equals none, and is unequal to every one")
    void compares() {
        assertEquals("[[1], [4]]", ids("$d.cutoff == %17:30:00"));
        assertEquals("[[2], [3]]", ids("$d.cutoff != %17:30:00"));
        assertEquals("[[2]]", ids("$d.parent.cutoff == %17:30:00"));
        assertEquals("[[1], [3], [4]]", ids("$d.parent.cutoff != %17:30:00"));
        assertEquals("[[2]]", ids("$d.parentCutoff == %17:30:00"));
        assertEquals("[[3]]", ids("$d.cutoff->isEmpty()"));
        assertEquals("[[2]]", ids("$d.parentPadded == %17:30:59"));
    }

    @Test
    @DisplayName("reads the text as the database reads a time: the seconds left out are 0, a word is no time")
    void readsTheText() {
        assertEquals("[17:30:00]", cutoffOver("17:30"));
        for (String text : List.of("noon", "", "24:00:00")) {
            assertThrows(DataError.class, () -> cutoffOver(text), text);
        }
    }

    private static String cutoffOver(String text) {
        try (Sessions.Session other = LaneFloor.backend().openSession(); Fixture tables = Fixture.on(other)) {
            tables.seed(com.legend.Compiler.parseModel(MODEL).elements(),
                    Map.of("DESK", List.of(Arrays.asList("1", null, text, null, null))));
            return rows("->project(~[c: d|$d.cutoff])", other).replace("[[", "[").replace("]]", "]");
        }
    }

    @Test
    @DisplayName("answers a Byte as the column's number")
    void bytes() {
        assertEquals("[[-128, null, null], [127, -128, -128], [null, 127, 127], [0, null, null]]",
                rows("->sortBy(d|$d.id)->project(~[o: d|$d.octet, j: d|$d.parentOctet, n: d|$d.parent.octet])"));
    }

    @Test
    @DisplayName("a table with a column of bytes, which are no number, is refused by name when a query is planned")
    void bytesThatAreNoNumber() {
        String binary = MODEL.replace("OCTET TINYINT", "OCTET BINARY(4)");
        var refused = assertThrows(com.legend.error.NotImplementedException.class, () -> com.legend.Compiler.query(
                com.legend.Compiler.compileModel(binary), "|t::Desk.all()->project(~[o: d|$d.octet])").plan("t::R"));
        assertTrue(refused.getMessage().contains("'OCTET' of the table 'DESK' holds bytes"), refused.getMessage());
    }

    @Test
    @DisplayName("is read out of text alone: an expression of another kind is refused by its type")
    void readsTextAlone() {
        for (String kind : List.of("DateTime", "StrictDate", "Integer")) {
            String column = Map.of("DateTime", "STAMP", "StrictDate", "DAY", "Integer", "PARENT").get(kind);
            List<String> errors = com.legend.Compiler.compileErrors(OTHER_KINDS.replace("]DESK.STAMP", "]DESK." + column));
            assertEquals(1, errors.size(), errors.toString());
            assertTrue(errors.get(0).contains("expected StrictTime, got " + kind), errors.get(0));
        }
    }
}
