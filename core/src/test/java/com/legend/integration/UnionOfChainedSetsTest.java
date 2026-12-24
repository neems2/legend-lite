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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** A class mapped by several sets has each set's objects once, also where a set reaches its people through a table with
 *  several rows for one object: asked for or not, that table's rows are no objects. The answers are legend-engine's;
 *  where it fails (a size over a union, F6's zero) they are Pure's. */
@org.junit.jupiter.api.extension.ExtendWith(LaneFloor.class)
class UnionOfChainedSetsTest {

    private static final String MODEL = """
            ###Pure
            Class m::Place { name: String[1]; people: m::Person[*]; }
            Class m::Office extends m::Place { floor: Integer[1]; }
            Class m::Shop extends m::Place { till: String[1]; }
            Class m::Site { name: String[1]; people: m::Person[*]; pets: m::Pet[*]; }
            Class m::Person { name: String[1]; site: m::Site[0..1]; }
            Class m::Pet { name: String[1]; site: m::Site[0..1]; }
            ###Relational
            Database m::DB
            (
                Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(20), DEPT INTEGER)
                Table PET (ID INTEGER PRIMARY KEY, NAME VARCHAR(20), OWNER INTEGER)
                Table DEPT (ID INTEGER PRIMARY KEY, OFFICE INTEGER, SHOP INTEGER)
                Table OFFICE (ID INTEGER PRIMARY KEY, NAME VARCHAR(20), FLOOR INTEGER)
                Table SHOP (ID INTEGER PRIMARY KEY, NAME VARCHAR(20), TILL VARCHAR(20))
                Join OwnedBy(PET.OWNER = PERSON.ID)
                Join InDept(PERSON.DEPT = DEPT.ID)
                Join OfOffice(DEPT.OFFICE = OFFICE.ID)
                Join OfShop(DEPT.SHOP = SHOP.ID)
            )
            ###Mapping
            Mapping m::M
            (
                *m::Place: Operation { meta::pure::router::operations::inheritance_OperationSetImplementation_1__SetImplementation_MANY_() }
                *m::Office[o]: Relational
                {
                    ~mainTable [m::DB] OFFICE
                    name: [m::DB] OFFICE.NAME, floor: [m::DB] OFFICE.FLOOR, people[p]: [m::DB] @OfOffice > [m::DB] @InDept
                }
                *m::Shop[s]: Relational
                {
                    ~mainTable [m::DB] SHOP
                    name: [m::DB] SHOP.NAME, till: [m::DB] SHOP.TILL, people[p]: [m::DB] @OfShop > [m::DB] @InDept
                }
                *m::Site: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(so, ss) }
                m::Site[so]: Relational
                {
                    ~mainTable [m::DB] OFFICE
                    name: [m::DB] OFFICE.NAME, people[p]: [m::DB] @OfOffice > [m::DB] @InDept,
                    pets[t]: [m::DB] @OfOffice > [m::DB] @InDept > [m::DB] @OwnedBy
                }
                m::Site[ss]: Relational
                {
                    ~mainTable [m::DB] SHOP
                    name: [m::DB] SHOP.NAME, people[p]: [m::DB] @OfShop > [m::DB] @InDept,
                    pets[t]: [m::DB] @OfShop > [m::DB] @InDept > [m::DB] @OwnedBy
                }
                *m::Person[p]: Relational
                { ~mainTable [m::DB] PERSON name: [m::DB] PERSON.NAME, site[so]: [m::DB] @InDept > [m::DB] @OfOffice }
                *m::Pet[t]: Relational
                {
                    ~mainTable [m::DB] PET
                    name: [m::DB] PET.NAME, site[so]: [m::DB] @OwnedBy > [m::DB] @InDept > [m::DB] @OfOffice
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
        // office o1 has two departments with one person each; o2 has none, and shop s1 one department with two
        for (String sql : List.of("DROP TABLE IF EXISTS PERSON", "DROP TABLE IF EXISTS DEPT", "DROP TABLE IF EXISTS OFFICE",
                "DROP TABLE IF EXISTS SHOP", "DROP TABLE IF EXISTS PET",
                "CREATE TABLE PET (ID INTEGER, NAME VARCHAR(20), OWNER INTEGER)",
                "INSERT INTO PET VALUES (1, 'Rex', 1), (2, 'Sam', 1), (3, 'Tom', 2), (4, 'Una', 4)",
                "CREATE TABLE PERSON (ID INTEGER, NAME VARCHAR(20), DEPT INTEGER)",
                "INSERT INTO PERSON VALUES (1, 'Ann', 1), (2, 'Bob', 2), (3, 'Cat', 3), (4, 'Dan', 3)",
                "CREATE TABLE DEPT (ID INTEGER, OFFICE INTEGER, SHOP INTEGER)",
                "INSERT INTO DEPT VALUES (1, 1, NULL), (2, 1, NULL), (3, NULL, 7)",
                "CREATE TABLE OFFICE (ID INTEGER, NAME VARCHAR(20), FLOOR INTEGER)",
                "INSERT INTO OFFICE VALUES (1, 'o1', 3), (2, 'o2', 4)",
                "CREATE TABLE SHOP (ID INTEGER, NAME VARCHAR(20), TILL VARCHAR(20))",
                "INSERT INTO SHOP VALUES (7, 's1', 't')")) {
            try (Fixture f = Fixture.on(session)) {
                f.execute(sql);
            }
        }
    }

    @AfterEach
    void tearDown() {
        session.close();
    }

    @ParameterizedTest
    @CsvSource(delimiterString = " => ", value = {
            "->project(~[n: x|$x.name])->sort(~n->ascending()) => [[o1], [o2], [s1]]",
            "->filter(x|$x.name == 'o1')->project(~[n: x|$x.name]) => [[o1]]",
            "->project(~[n: x|$x.name])->groupBy(~n, ~c: x|$x.n : y|$y->count())->sort(~n->ascending()) => [[o1, 1], [o2, 1], [s1, 1]]",
            "->project(~[n: x|$x.name, p: x|$x.people->size()])->sort(~n->ascending()) => [[o1, 2], [o2, 0], [s1, 2]]",
            "->filter(x|$x.people->isEmpty())->project(~[n: x|$x.name]) => [[o2]]",
            "->filter(x|$x.people->exists(p|$p.name == 'Bob'))->project(~[n: x|$x.name]) => [[o1]]",
            "->project(~[n: x|$x.name, p: x|$x.people.name])->sort([~n->ascending(), ~p->ascending()])"
                    + " => [[o1, Ann], [o1, Bob], [o2, null], [s1, Cat], [s1, Dan]]"})
    void eachObjectIsThereOnce(String query, String rows) {
        for (String type : List.of("m::Site", "m::Place")) {
            assertEquals(rows, rows(type + ".all()" + query), type);
        }
    }

    @Test
    void aFetchWritesEachObjectWithAllItsPeople() {
        for (String type : List.of("m::Site", "m::Place")) {
            assertEquals("[{\"name\":\"o1\",\"people\":[{\"name\":\"Ann\"},{\"name\":\"Bob\"}]},"
                    + "{\"name\":\"s1\",\"people\":[{\"name\":\"Cat\"},{\"name\":\"Dan\"}]}]",
                    fetched(type + ".all()->filter(x|$x.name != 'o2')", type, "name, people{name}"), type);
        }
    }

    @Test
    void aNavigationIntoTheUnionReachesItsObjectOnce() {
        assertEquals("[[Ann, o1, 2], [Bob, o1, 2], [Cat, null, 0], [Dan, null, 0]]", rows("m::Person.all()"
                + "->project(~[n: p|$p.name, s: p|$p.site.name, c: p|$p.site.people->size()])->sort(~n->ascending())"));
        assertEquals("[{\"name\":\"Ann\",\"site\":{\"name\":\"o1\"}}]",
                fetched("m::Person.all()->filter(p|$p.name == 'Ann')", "m::Person", "name, site{name}"));
    }

    @Test
    void aChainOfThreeIsReadTheSame() {
        assertEquals("[[o1, 3], [o2, 0], [s1, 1]]",
                rows("m::Site.all()->project(~[n: x|$x.name, p: x|$x.pets->size()])->sort(~n->ascending())"));
        assertEquals("[[o1]]", rows("m::Site.all()->filter(x|$x.pets->exists(p|$p.name == 'Tom'))->project(~[n: x|$x.name])"));
        assertEquals("[{\"name\":\"o1\",\"pets\":[{\"name\":\"Rex\"},{\"name\":\"Sam\"},{\"name\":\"Tom\"}]},"
                + "{\"name\":\"s1\",\"pets\":[{\"name\":\"Una\"}]}]",
                fetched("m::Site.all()->filter(x|$x.name != 'o2')", "m::Site", "name, pets{name}"));
        assertEquals("[[Rex, o1], [Sam, o1], [Tom, o1], [Una, null]]",
                rows("m::Pet.all()->project(~[n: p|$p.name, s: p|$p.site.name])->sort(~n->ascending())"));
    }

    private String rows(String query) {
        return Lean.run(MODEL, query, "m::R", session).rows().toString();
    }

    private String fetched(String of, String type, String tree) {
        String fetch = "(#{" + type + "{" + tree + "}}#)";
        return Lean.run(MODEL, of + "->graphFetch" + fetch + "->serialize" + fetch, "m::R", session).json();
    }
}
