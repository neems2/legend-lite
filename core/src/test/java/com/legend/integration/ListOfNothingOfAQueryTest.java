// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.legend.exec.Sessions;
import com.legend.testbackend.Fixture;
import com.legend.testing.LaneFloor;
import com.legend.testing.Lean;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A function of all the values a query reads, of nothing: Pure's answer ({@code 0}, {@code ''}, {@code true}),
 *  whether the query's values are written in it or passed as its parameters.
 *
 *  <p>The data: person 1 has two orders; person 2 has none. */
@org.junit.jupiter.api.extension.ExtendWith(LaneFloor.class)
class ListOfNothingOfAQueryTest {

    private static final String MODEL = """
            ###Pure
            Class m::Order { item: String[1]; qty: Integer[1]; }
            Class m::Person { id: Integer[1]; orders: m::Order[*]; }
            ###Relational
            Database m::DB
            (
                Table PERSON (ID INTEGER PRIMARY KEY)
                Table ORD (ID INTEGER PRIMARY KEY, PID INTEGER, ITEM VARCHAR(8), QTY INTEGER)
                Join Of(PERSON.ID = ORD.PID)
            )
            ###Mapping
            Mapping m::M
            (
                *m::Person: Relational { ~mainTable [m::DB] PERSON id: [m::DB] PERSON.ID, orders: [m::DB] @Of }
                *m::Order: Relational { ~mainTable [m::DB] ORD item: [m::DB] ORD.ITEM, qty: [m::DB] ORD.QTY }
            )
            ###Connection
            RelationalDatabaseConnection m::Connection
            { store: m::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime m::RT { mappings: [ m::M ]; connections: [ m::DB: [ c: m::Connection ] ]; }
            """;

    private static final String OF = "m::Person.all()->filter(p|$p.id == %s).orders";

    private Sessions.Session session;

    @BeforeEach
    void setUp() {
        session = LaneFloor.backend().openSession();
        for (String sql : List.of("DROP TABLE IF EXISTS PERSON", "DROP TABLE IF EXISTS ORD",
                "CREATE TABLE PERSON (ID INTEGER)", "INSERT INTO PERSON VALUES (1), (2)",
                "CREATE TABLE ORD (ID INTEGER, PID INTEGER, ITEM VARCHAR(8), QTY INTEGER)",
                "INSERT INTO ORD VALUES (1, 1, 'pen', 2), (2, 1, 'ink', 1)")) {
            try (Fixture f = Fixture.on(session)) {
                f.execute(sql);
            }
        }
    }

    @AfterEach
    void tearDown() {
        session.close();
    }

    /** {@code read} of person {@code id}'s orders, the id written in the query. */
    private String written(String read, long id) {
        return Lean.run(MODEL, "|" + OF.formatted(id) + read, "m::RT", session).rows().toString();
    }

    /** {@code read} of person {@code id}'s orders, the id the query's parameter. */
    private String passed(String read, long id) {
        return Lean.run(MODEL, "{n: Integer[1]|" + OF.formatted("$n") + read + "}", "m::RT", session,
                Map.of("n", id)).rows().toString();
    }

    @Test
    void aTotal() {
        for (String read : List.of(".qty->sum()", ".qty->plus()")) {
            assertEquals("[[0]]", written(read, 2), read);
            assertEquals("[[0]]", passed(read, 2), read);
            assertEquals("[[3]]", written(read, 1), read);
            assertEquals("[[3]]", passed(read, 1), read);
        }
        assertEquals("[[1]]", passed(".qty->sum() + 1", 2));
        assertEquals("[[true]]", passed(".qty->sum() == 0", 2));
    }

    @Test
    void aJoinedText() {
        for (String read : List.of(".item->plus()", ".item->joinStrings()", ".item->joinStrings(',')")) {
            assertEquals("[[]]", written(read, 2), read);
            assertEquals("[[]]", passed(read, 2), read);
        }
        for (String read : List.of(".item->plus()", ".item->joinStrings()")) {
            assertTrue(List.of("[[penink]]", "[[inkpen]]").contains(written(read, 1)), read);
            assertTrue(List.of("[[penink]]", "[[inkpen]]").contains(passed(read, 1)), read);
        }
    }

    @Test
    void allOfAndAnyOf() {
        assertEquals("[[true]]", written("->map(o|$o.qty > 1)->and()", 2));
        assertEquals("[[true]]", passed("->map(o|$o.qty > 1)->and()", 2));
        assertEquals("[[false]]", written("->map(o|$o.qty > 1)->or()", 2));
        assertEquals("[[false]]", passed("->map(o|$o.qty > 1)->or()", 2));
        assertEquals("[[false]]", passed("->map(o|$o.qty > 1)->and()", 1));
    }

    @Test
    void aLetOfTheParameter() {
        assertEquals("[[0]]", Lean.run(MODEL, "{n: Integer[1]|let m = $n; " + OF.formatted("$m") + ".qty->sum();}",
                "m::RT", session, Map.of("n", 2L)).rows().toString());
    }

    @Test
    void aRowNamedAsTheParameter_isStillARow() {
        assertEquals("[[2]]", Lean.run(MODEL, "{n: Integer[1]|m::Person.all()->filter(n|$n.orders.qty->sum() == 0)"
                + "->filter(p|$p.id == $n)->project([p|$p.id], ['id'])}", "m::RT", session,
                Map.of("n", 2L)).rows().toString());
    }

    @Test
    void aColumnsTotalBesideAParameter_isUnchanged() {
        assertEquals("[[1, 0], [2, 0]]", Lean.run(MODEL, "{n: Integer[1]|m::Person.all()->sortBy(p|$p.id)"
                + "->project([p|$p.id, p|$p.orders->filter(o|$o.qty > $n).qty->sum()], ['id', 't'])}", "m::RT", session,
                Map.of("n", 2L)).rows().toString());
    }
}
