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

/** A chain of joins through a table that keeps versions reads the version of the query's date, whichever way the chain
 *  is navigated. The answers are legend-engine's. */
@org.junit.jupiter.api.extension.ExtendWith(LaneFloor.class)
class DatedJoinChainTest {

    private static final String MODEL = """
            ###Pure
            Class <<temporal.businesstemporal>> m::Division { id: Integer[1]; name: String[1]; people: m::Person[*]; }
            Class <<temporal.businesstemporal>> m::Zone { name: String[1]; people: m::Person[*]; }
            Class m::Person { id: Integer[1]; name: String[1]; division: m::Division[0..1]; }
            ###Relational
            Database m::DB
            (
                Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(20), DEPT INTEGER)
                Table DEPT (ID INTEGER PRIMARY KEY, UNIT INTEGER)
                Table UNIT ( milestoning(business(BUS_FROM = FRM, BUS_THRU = THR))
                    ID INTEGER PRIMARY KEY, DIV INTEGER, FRM DATE PRIMARY KEY, THR DATE)
                Table DIV ( milestoning(business(BUS_FROM = FRM, BUS_THRU = THR))
                    ID INTEGER PRIMARY KEY, NAME VARCHAR(20), FRM DATE PRIMARY KEY, THR DATE)
                Join InDept(PERSON.DEPT = DEPT.ID)
                Join OfUnit(DEPT.UNIT = UNIT.ID)
                Join InDivision(UNIT.DIV = DIV.ID)
                Filter First(DIV.ID = 1)
                Filter Rest(DIV.ID > 1)
            )
            ###Mapping
            Mapping m::M
            (
                *m::Division: Relational
                {
                    ~mainTable [m::DB] DIV
                    id: [m::DB] DIV.ID, name: [m::DB] DIV.NAME, people: [m::DB] @InDivision > [m::DB] @OfUnit > [m::DB] @InDept
                }
                *m::Zone: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(za, zb) }
                m::Zone[za]: Relational
                {
                    ~filter [m::DB] First
                    ~mainTable [m::DB] DIV
                    name: [m::DB] DIV.NAME, people: [m::DB] @InDivision > [m::DB] @OfUnit > [m::DB] @InDept
                }
                m::Zone[zb]: Relational
                {
                    ~filter [m::DB] Rest
                    ~mainTable [m::DB] DIV
                    name: [m::DB] DIV.NAME, people: [m::DB] @InDivision > [m::DB] @OfUnit > [m::DB] @InDept
                }
                *m::Person: Relational
                {
                    ~mainTable [m::DB] PERSON
                    id: [m::DB] PERSON.ID, name: [m::DB] PERSON.NAME,
                    division: [m::DB] @InDept > [m::DB] @OfUnit > [m::DB] @InDivision
                }
            )
            ###Connection
            RelationalDatabaseConnection m::Connection
            { store: m::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime m::R { mappings: [ m::M ]; connections: [ m::DB: [ c: m::Connection ] ]; }
            """;

    private Sessions.Session session;

    @BeforeEach
    void setUp() {
        session = LaneFloor.backend().openSession();
        // unit 1 is in division 1 through 2020, and in division 2 since
        for (String sql : List.of("DROP TABLE IF EXISTS PERSON", "DROP TABLE IF EXISTS DEPT", "DROP TABLE IF EXISTS UNIT",
                "DROP TABLE IF EXISTS DIV", "CREATE TABLE PERSON (ID INTEGER, NAME VARCHAR(20), DEPT INTEGER)",
                "INSERT INTO PERSON VALUES (1, 'Ann', 1), (2, 'Bob', 2)", "CREATE TABLE DEPT (ID INTEGER, UNIT INTEGER)",
                "INSERT INTO DEPT VALUES (1, 1), (2, 2)", "CREATE TABLE UNIT (ID INTEGER, DIV INTEGER, FRM DATE, THR DATE)",
                "INSERT INTO UNIT VALUES (1, 1, '2020-01-01', '2021-01-01'), (1, 2, '2021-01-01', '9999-12-31'),"
                        + " (2, 2, '2020-01-01', '9999-12-31')",
                "CREATE TABLE DIV (ID INTEGER, NAME VARCHAR(20), FRM DATE, THR DATE)",
                "INSERT INTO DIV VALUES (1, 'v1', '2020-01-01', '9999-12-31'), (2, 'v2', '2020-01-01', '9999-12-31')")) {
            try (Fixture f = Fixture.on(session)) {
                f.execute(sql);
            }
        }
    }

    @AfterEach
    void tearDown() {
        session.close();
    }

    private String divisions(String date, String read) {
        return Lean.run(MODEL, "m::Division.all(" + date + ")->project(~[id: v|$v.id, v: v|" + read
                + "])->sort([~id->ascending(), ~v->ascending()])", "m::R", session).rows().toString();
    }

    private String fetched(String of, String type, String tree) {
        String fetch = "(#{" + type + "{" + tree + "}}#)";
        return Lean.run(MODEL, of + "->graphFetch" + fetch + "->serialize" + fetch, "m::R", session).jsonInAnyOrder();
    }

    @Test
    void aDivisionReadsItsPeopleOfTheDate() {
        assertEquals("[[1, Ann], [2, Bob]]", divisions("%2020-06-01", "$v.people.name"));
        assertEquals("[[1, 1], [2, 1]]", divisions("%2020-06-01", "$v.people->count()"));
        assertEquals("[[1, 0], [2, 2]]", divisions("%2022-06-01", "$v.people->count()"));
        assertEquals("[[2]]", Lean.run(MODEL, "m::Division.all(%2022-06-01)->filter(v|$v.people->exists(p|$p.name == 'Ann'))"
                + "->project(~[id: v|$v.id])", "m::R", session).rows().toString());
    }

    @Test
    void aUnionsSetsReadThemToo() {
        assertEquals("[[v1, Ann], [v2, Bob]]", Lean.run(MODEL, "m::Zone.all(%2020-06-01)->project(~[n: z|$z.name,"
                + " p: z|$z.people.name])->sort(~n->ascending())", "m::R", session).rows().toString());
        for (var at : java.util.Map.of("%2020-06-01", "[[v1, 1], [v2, 1]]", "%2022-06-01", "[[v1, 0], [v2, 2]]").entrySet()) {
            assertEquals(at.getValue(), Lean.run(MODEL, "m::Zone.all(" + at.getKey() + ")->project(~[n: z|$z.name,"
                    + " p: z|$z.people->size()])->sort(~n->ascending())", "m::R", session).rows().toString());
        }
        assertEquals("[[v2]]", Lean.run(MODEL, "m::Zone.all(%2022-06-01)->filter(z|$z.people->exists(p|$p.name == 'Ann'))"
                + "->project(~[n: z|$z.name])", "m::R", session).rows().toString());
        assertEquals("[{\"name\":\"v1\",\"people\":[{\"name\":\"Ann\"}]},{\"name\":\"v2\",\"people\":[{\"name\":\"Bob\"}]}]",
                fetched("m::Zone.all(%2020-06-01)", "m::Zone", "name, people{name}"));
    }

    @Test
    void aFetchReadsThemToo() {
        assertEquals("[{\"name\":\"v1\",\"people\":[{\"name\":\"Ann\"}]},{\"name\":\"v2\",\"people\":[{\"name\":\"Bob\"}]}]",
                fetched("m::Division.all(%2020-06-01)", "m::Division", "name, people{name}"));
        assertEquals("[{\"id\":1,\"division\":{\"name\":\"v1\"}},{\"id\":2,\"division\":{\"name\":\"v2\"}}]",
                fetched("m::Person.all()", "m::Person", "id, 'division': division(%2020-06-01){name}"));
        assertEquals("[{\"id\":1,\"division\":{\"name\":\"v2\"}},{\"id\":2,\"division\":{\"name\":\"v2\"}}]",
                fetched("m::Person.all()", "m::Person", "id, 'division': division(%2022-06-01){name}"));
    }
}
