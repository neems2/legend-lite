// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.legend.exec.Sessions;
import com.legend.testbackend.Fixture;
import com.legend.testing.LaneFloor;
import com.legend.testing.Lean;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The rows after a step from a query's root ({@code Person.all().orders->project(...)}, {@code ->groupBy(...)}):
 *  Pure's, a row for each object reached, so none for an object that leads to none.
 *
 *  <p>The data: person 1 has two orders, of which the pen has a part; person 2 has no order and no firm; person 3 has
 *  one order. */
@org.junit.jupiter.api.extension.ExtendWith(LaneFloor.class)
class RowsAfterAStepTest {

    private static final String MODEL = """
            ###Pure
            Class m::Part { name: String[1]; }
            Class m::Order { item: String[1]; qty: Integer[1]; parts: m::Part[*]; }
            Class m::Firm { name: String[1]; }
            Class m::Person { id: Integer[1]; firm: m::Firm[0..1]; orders: m::Order[*]; }
            ###Relational
            Database m::DB
            (
                Table PERSON (ID INTEGER PRIMARY KEY, FIRM VARCHAR(8))
                Table FIRM (NAME VARCHAR(8) PRIMARY KEY)
                Table ORD (ID INTEGER PRIMARY KEY, PID INTEGER, ITEM VARCHAR(8), QTY INTEGER)
                Table PART (ID INTEGER PRIMARY KEY, OID INTEGER, NAME VARCHAR(8))
                Join Of(PERSON.ID = ORD.PID)
                Join At(PERSON.FIRM = FIRM.NAME)
                Join In(ORD.ID = PART.OID)
            )
            ###Mapping
            Mapping m::M
            (
                *m::Person: Relational { ~mainTable [m::DB] PERSON id: [m::DB] PERSON.ID, firm: [m::DB] @At,
                    orders: [m::DB] @Of }
                *m::Firm: Relational { ~mainTable [m::DB] FIRM name: [m::DB] FIRM.NAME }
                *m::Order: Relational { ~mainTable [m::DB] ORD item: [m::DB] ORD.ITEM, qty: [m::DB] ORD.QTY,
                    parts: [m::DB] @In }
                *m::Part: Relational { ~mainTable [m::DB] PART name: [m::DB] PART.NAME }
            )
            ###Connection
            RelationalDatabaseConnection m::Connection
            { store: m::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime m::RT { mappings: [ m::M ]; connections: [ m::DB: [ c: m::Connection ] ]; }
            """;

    private Sessions.Session session;

    @BeforeEach
    void setUp() {
        session = LaneFloor.backend().openSession();
        for (String sql : List.of("DROP TABLE IF EXISTS PERSON", "DROP TABLE IF EXISTS FIRM",
                "DROP TABLE IF EXISTS ORD", "DROP TABLE IF EXISTS PART",
                "CREATE TABLE PERSON (ID INTEGER, FIRM VARCHAR(8))",
                "INSERT INTO PERSON VALUES (1, 'Acme'), (2, NULL), (3, 'Bolt')",
                "CREATE TABLE FIRM (NAME VARCHAR(8))", "INSERT INTO FIRM VALUES ('Acme'), ('Bolt')",
                "CREATE TABLE ORD (ID INTEGER, PID INTEGER, ITEM VARCHAR(8), QTY INTEGER)",
                "INSERT INTO ORD VALUES (1, 1, 'pen', 2), (2, 1, 'ink', 1), (3, 3, 'cup', 30)",
                "CREATE TABLE PART (ID INTEGER, OID INTEGER, NAME VARCHAR(8))",
                "INSERT INTO PART VALUES (1, 1, 'nib')")) {
            try (Fixture f = Fixture.on(session)) {
                f.execute(sql);
            }
        }
    }

    @AfterEach
    void tearDown() {
        session.close();
    }

    /** The rows of {@code query}, sorted as text. */
    private String rows(String query) {
        return Lean.run(MODEL, "|" + query, "m::RT", session).rows().stream().map(Object::toString).sorted().toList()
                .toString();
    }

    @Test
    void aProject_hasARowForEachObjectReached() {
        assertEquals("[[cup, 30], [ink, 1], [pen, 2]]",
                rows("m::Person.all().orders->project([o|$o.item, o|$o.qty], ['item', 'qty'])"));
        assertEquals("[[cup, 30], [ink, 1], [pen, 2]]",
                rows("m::Person.all().orders->project(~[item: o|$o.item, qty: o|$o.qty])"));
    }

    @Test
    void aColumnThatReadsNoneOfTheObject_hasARowForEachObjectReached() {
        assertEquals("[[1], [1], [1]]", rows("m::Person.all().orders->project([o|1], ['one'])"));
    }

    @Test
    void aGroupBy_hasNoGroupOfNothing() {
        assertEquals("[[cup, 30], [ink, 1], [pen, 2]]", rows("m::Person.all().orders"
                + "->groupBy([o|$o.item], [agg(o|$o.qty, y|$y->sum())], ['item', 'total'])"));
    }

    @Test
    void anOwnerWithNone_hasNoRow() {
        assertEquals("[]", rows("m::Person.all()->filter(p|$p.id == 2).orders->project([o|$o.item], ['item'])"));
    }

    @Test
    void aStepToAtMostOne_hasARowForEachObjectReached() {
        assertEquals("[[Acme], [Bolt]]", rows("m::Person.all().firm->project([f|$f.name], ['name'])"));
    }

    @Test
    void twoSteps_haveARowForEachObjectReached() {
        assertEquals("[[nib]]", rows("m::Person.all().orders.parts->project([p|$p.name], ['name'])"));
    }

    @Test
    void aColumnThatReadsAList_keepsItsOwner() {
        // Pure's own project: the owner once, the value empty
        assertEquals("[[1, ink], [1, pen], [2, null], [3, cup]]",
                rows("m::Person.all()->project([p|$p.id, p|$p.orders.item], ['id', 'item'])"));
    }
}
