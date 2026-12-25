// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import com.legend.exec.Sessions;
import com.legend.testbackend.Fixture;
import com.legend.testing.LaneFloor;
import com.legend.testing.Lean;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** An aggregate of a list reached through one object ({@code $p.firm.desks.t->joinStrings('+')}): one value a row. */
@org.junit.jupiter.api.extension.ExtendWith(LaneFloor.class)
class AggregateBehindAToOneTest {
    private static final String MODEL = """
            ###Pure
            Class m::Person { name: String[1]; firm: m::Firm[0..1]; }
            Class m::Firm { name: String[1]; seat: m::Address[0..1]; desks: m::Desk[*]; tags() { $this.desks.t->joinStrings('+') }: String[1]; }
            Class m::Address { city: String[1]; }
            Class m::Desk { t: String[1]; }
            ###Relational
            Database m::DB (
              Table A (ID INTEGER PRIMARY KEY, CITY VARCHAR(9)) Table F (ID INTEGER PRIMARY KEY, AID INTEGER, NAME VARCHAR(9))
              Table P (ID INTEGER PRIMARY KEY, FID INTEGER, NAME VARCHAR(9)) Table T (ID INTEGER PRIMARY KEY, FID INTEGER, T VARCHAR(9))
              Join PF (P.FID = F.ID) Join FA (F.AID = A.ID) Join FT (F.ID = T.FID) )
            ###Mapping
            Mapping m::M (
              *m::Person: Relational { ~mainTable [m::DB]P name: [m::DB]P.NAME, firm: [m::DB]@PF }
              *m::Firm: Relational { ~mainTable [m::DB]F name: [m::DB]F.NAME, seat: [m::DB]@FA, desks: [m::DB]@FT }
              *m::Address: Relational { ~mainTable [m::DB]A city: [m::DB]A.CITY }
              *m::Desk: Relational { ~mainTable [m::DB]T t: [m::DB]T.T }
            )
            ###Connection
            RelationalDatabaseConnection m::C { store: m::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime m::R { mappings: [m::M]; connections: [ m::DB: [ c: m::C ] ]; }
            """;
    /** Al and Bo work where there are two desks, Cy where there is none. */
    private static final Map<String, List<List<String>>> ROWS = Map.of(
            "A", List.of(List.of("1", "Paris")),
            "F", List.of(List.of("1", "1", "Acme"), Arrays.asList("2", null, "Bolt")),
            "P", List.of(List.of("1", "1", "Al"), List.of("2", "1", "Bo"), List.of("3", "2", "Cy")),
            "T", List.of(List.of("1", "1", "t1"), List.of("2", "1", "t2")));

    private static String rows(String query) {
        try (Sessions.Session session = LaneFloor.backend().openSession()) {
            try (Fixture tables = Fixture.on(session)) {
                tables.seed(com.legend.Compiler.parseModel(MODEL).elements(), ROWS);
            }
            return Lean.run(MODEL, query, "m::R", session).rows().toString();
        }
    }

    private static String each(String read) {
        return rows("m::Person.all()->project([p|$p.name, p|" + read + "], ['n', 'v'])->sort(asc('n'))");
    }

    @Test
    void theListIsOneValueARow() {
        assertEquals("[[Al, t1+t2], [Bo, t1+t2], [Cy, null]]", each("$p.firm.desks.t->joinStrings('+')"));
        assertEquals("[[Al, t1+t2], [Bo, t1+t2], [Cy, null]]", each("$p.firm.tags"));
        assertEquals("[[Al, t2], [Bo, t2], [Cy, null]]", each("$p.firm.desks.t->max()"));
        assertEquals("[[Al, 2], [Bo, 2], [Cy, 0]]", each("$p.firm.desks.t->count()"));
    }

    @Test
    void aSortByItKeepsEachRowOnce() {
        assertEquals("[[Al], [Bo], [Cy]]", rows("m::Person.all()->sortBy(p|$p.firm.desks.t->max())->project([p|$p.name], ['n'])->sort(asc('n'))"));
    }

    @Test
    void theListIsReadWholeHoweverItIsAsked() {
        assertEquals("[[Al, t1+t2], [Bo, t1+t2], [Cy, null]]", each("$p.firm.desks->map(d|$d.t)->joinStrings('+')"));
        assertEquals("[[Al, t2], [Bo, t2], [Cy, null]]", each("$p.firm.desks.t->filter(t|$t != 't1')->joinStrings('+')"));
        assertEquals("[[Al, true], [Bo, true], [Cy, false]]", each("$p.firm.desks.t->contains('t1')"));
        assertEquals("[[Al, false], [Bo, false], [Cy, true]]", each("$p.firm.desks.t->isEmpty()"));
        assertEquals("[[Al, true], [Bo, true], [Cy, false]]", each("$p.firm.desks.t->isNotEmpty()"));
        assertThrows(com.legend.error.NotImplementedException.class,
                () -> each("$p.firm.desks.t->distinct()->joinStrings('+')"));
    }

    @Test
    void aFilterOnItKeepsEachRowOnce() {
        for (String condition : List.of("$p.firm.desks.t->joinStrings('+') == 't1+t2'", "$p.firm.desks.t->max() == 't2'",
                "$p.firm.desks.t->contains('t1')", "$p.firm.desks.t->isNotEmpty()")) {
            assertEquals("[[Al], [Bo]]", rows("m::Person.all()->filter(p|" + condition
                    + ")->project([p|$p.name], ['n'])->sort(asc('n'))"), condition);
        }
    }

    @Test
    void oneObjectIsCounted() {
        assertEquals("[[Al, 1], [Bo, 1], [Cy, 0]]", each("$p.firm.seat->size()"));
    }
}
