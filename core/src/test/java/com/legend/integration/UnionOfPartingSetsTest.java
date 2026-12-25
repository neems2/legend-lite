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

/** Two sets of a union that join one table by one column, whose objects have the same ids, and part after it: each
 *  object keeps its own set's people. legend-engine's graph fetch gives the same; its columns mix the two (F146). */
@org.junit.jupiter.api.extension.ExtendWith(LaneFloor.class)
class UnionOfPartingSetsTest {

    private static final String MODEL = """
            ###Pure
            Class m::Site { name: String[1]; people: m::Person[*]; }
            Class m::Loose { name: String[1]; people: m::Person[*]; }
            Class m::Person { name: String[1]; }
            Class m::Stand { name: String[1]; people: m::Person[*]; work: m::Worker[*]; }
            Class m::Worker { name: String[1]; }
            Class m::Branch { id: Integer[1]; name: String[1]; units: m::Unit[*]; }
            Class m::Unit { id: Integer[1]; }
            Class m::Place { }
            Class m::Seat extends m::Place { label: String[1]; staff: m::Staff[*]; }
            Class m::Yard extends m::Place { label: String[1]; }
            Class m::Spot { staff: m::Staff[*]; }
            Class m::Desk extends m::Spot { label: String[1]; }
            Class m::Hall extends m::Spot { label: String[1]; }
            Class m::Staff { name: String[1]; }
            ###Relational
            Database m::DB
            (
                Table OFFICE (ID INTEGER PRIMARY KEY, NAME VARCHAR(20))
                Table SHOP (ID INTEGER PRIMARY KEY, NAME VARCHAR(20))
                Table DEPT (ID INTEGER PRIMARY KEY, UNIT INTEGER, HQ INTEGER, SHOP INTEGER)
                Table STAFF (ID INTEGER PRIMARY KEY, NAME VARCHAR(20), DEPT INTEGER)
                Table TEMP (ID INTEGER PRIMARY KEY, NAME VARCHAR(20), DEPT INTEGER)
                Join OfOffice(DEPT.UNIT = OFFICE.ID)
                Join OfShop(DEPT.UNIT = SHOP.ID)
                Join OwnShop(DEPT.SHOP = SHOP.ID)
                Join LooseOffice(DEPT.UNIT = OFFICE.ID or DEPT.HQ = 1)
                Join StaffIn(STAFF.DEPT = DEPT.ID)
                Join TempIn(TEMP.DEPT = DEPT.ID)
                Join RunBy(DEPT.HQ = SHOP.ID)
                Join LooseStaff(STAFF.ID = OFFICE.ID or STAFF.DEPT = 11)
                Join NoStaff(STAFF.DEPT = OFFICE.ID)
            )
            ###Mapping
            Mapping m::M
            (
                *m::Site: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(so, ss) }
                m::Site[so]: Relational
                { ~mainTable [m::DB] OFFICE name: [m::DB] OFFICE.NAME, people[pa]: [m::DB] @OfOffice > [m::DB] @StaffIn }
                m::Site[ss]: Relational
                { ~mainTable [m::DB] SHOP name: [m::DB] SHOP.NAME, people[pb]: [m::DB] @OfShop > [m::DB] @TempIn }
                *m::Loose: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(lo, ls) }
                m::Loose[lo]: Relational
                { ~mainTable [m::DB] OFFICE name: [m::DB] OFFICE.NAME, people[pa]: [m::DB] @LooseOffice > [m::DB] @StaffIn }
                m::Loose[ls]: Relational
                { ~mainTable [m::DB] SHOP name: [m::DB] SHOP.NAME, people[pa]: [m::DB] @OwnShop > [m::DB] @StaffIn }
                *m::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(pa, pb) }
                m::Person[pa]: Relational { ~mainTable [m::DB] STAFF name: [m::DB] STAFF.NAME }
                m::Person[pb]: Relational { ~mainTable [m::DB] TEMP name: [m::DB] TEMP.NAME }
                m::Person[pz]: Relational { ~mainTable [m::DB] TEMP name: [m::DB] TEMP.NAME }
                *m::Worker[w1]: Relational { ~mainTable [m::DB] STAFF name: [m::DB] STAFF.NAME }
                m::Worker[w2]: Relational { ~mainTable [m::DB] STAFF name: concat('w2-', [m::DB] STAFF.NAME) }
                *m::Stand: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(to, ts) }
                m::Stand[to]: Relational
                {
                    ~mainTable [m::DB] OFFICE name: [m::DB] OFFICE.NAME, people[pa]: [m::DB] @OfOffice > [m::DB] @StaffIn,
                    work[w1]: [m::DB] @OfOffice > [m::DB] @StaffIn
                }
                m::Stand[ts]: Relational
                {
                    ~mainTable [m::DB] SHOP name: [m::DB] SHOP.NAME, people[pz]: [m::DB] @OfShop > [m::DB] @TempIn,
                    work[w2]: [m::DB] @OfShop > [m::DB] @StaffIn
                }
                *m::Branch: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(bo, bs) }
                m::Branch[bo]: Relational
                { ~mainTable [m::DB] OFFICE id: [m::DB] OFFICE.ID, name: [m::DB] OFFICE.NAME, units: [m::DB] @OfOffice }
                m::Branch[bs]: Relational
                { ~mainTable [m::DB] SHOP id: [m::DB] SHOP.ID, name: [m::DB] SHOP.NAME, units: [m::DB] @RunBy }
                *m::Unit: Relational { ~mainTable [m::DB] DEPT id: [m::DB] DEPT.ID }
                *m::Place: Operation { meta::pure::router::operations::inheritance_OperationSetImplementation_1__SetImplementation_MANY_() }
                m::Seat: Relational { ~mainTable [m::DB] OFFICE label: [m::DB] OFFICE.NAME, staff: [m::DB] @LooseStaff }
                m::Yard: Relational { ~mainTable [m::DB] OFFICE label: [m::DB] OFFICE.NAME }
                *m::Spot: Operation { meta::pure::router::operations::inheritance_OperationSetImplementation_1__SetImplementation_MANY_() }
                m::Desk: Relational { ~mainTable [m::DB] OFFICE label: [m::DB] OFFICE.NAME, staff: [m::DB] @LooseStaff }
                m::Hall: Relational { ~mainTable [m::DB] OFFICE label: [m::DB] OFFICE.NAME, staff: [m::DB] @NoStaff }
                *m::Staff: Relational { ~mainTable [m::DB] STAFF name: [m::DB] STAFF.NAME }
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
        // department 10 is office o1's and shop s1's; 11 and 12 are of no unit there is, and every loose office's
        for (String sql : List.of("DROP TABLE IF EXISTS OFFICE", "DROP TABLE IF EXISTS SHOP", "DROP TABLE IF EXISTS DEPT",
                "DROP TABLE IF EXISTS STAFF", "DROP TABLE IF EXISTS TEMP",
                "CREATE TABLE OFFICE (ID INTEGER, NAME VARCHAR(20))", "INSERT INTO OFFICE VALUES (1, 'o1'), (2, 'o2')",
                "CREATE TABLE SHOP (ID INTEGER, NAME VARCHAR(20))", "INSERT INTO SHOP VALUES (1, 's1')",
                "CREATE TABLE DEPT (ID INTEGER, UNIT INTEGER, HQ INTEGER, SHOP INTEGER)",
                "INSERT INTO DEPT VALUES (10, 1, 0, 1), (11, 5, 1, NULL), (12, 6, 1, NULL)",
                "CREATE TABLE STAFF (ID INTEGER, NAME VARCHAR(20), DEPT INTEGER)",
                "INSERT INTO STAFF VALUES (1, 'Ann', 10), (2, 'Hal', 11)",
                "CREATE TABLE TEMP (ID INTEGER, NAME VARCHAR(20), DEPT INTEGER)", "INSERT INTO TEMP VALUES (1, 'Bob', 10)")) {
            try (Fixture f = Fixture.on(session)) {
                f.execute(sql);
            }
        }
    }

    @AfterEach
    void tearDown() {
        session.close();
    }

    /** The sets' people are of two sets themselves. */
    @ParameterizedTest
    @CsvSource(delimiterString = " => ", value = {
            "->project(~[n: x|$x.name, p: x|$x.people.name]) => [[o1, Ann], [o2, null], [s1, Bob]]",
            "->project(~[n: x|$x.name, p: x|$x.people->size()]) => [[o1, 1], [o2, 0], [s1, 1]]",
            "->project(~[n: x|$x.name, p: x|$x.people->filter(p|$p.name != $x.name)->size()]) => [[o1, 1], [o2, 0], [s1, 1]]",
            "->project(~[n: x|$x.name, p: x|$x.people->filter(p|$p.name != $x.name).name])"
                    + " => [[o1, Ann], [o2, null], [s1, Bob]]",
            "->filter(x|$x.people->exists(p|$p.name == 'Bob'))->project(~[n: x|$x.name]) => [[s1]]",
            "->filter(x|$x.people->size() > 1)->project(~[n: x|$x.name]) => []"})
    void anObjectGoesItsOwnSetsWay(String query, String rows) {
        assertEquals(rows, rows("m::Site", query));
    }

    /** One set's join holds without the set's key. */
    @ParameterizedTest
    @CsvSource(delimiterString = " => ", value = {
            "->project(~[n: x|$x.name]) => [[o1], [o2], [s1]]",
            "->project(~[n: x|$x.name, p: x|$x.people->size()]) => [[o1, 2], [o2, 1], [s1, 1]]",
            "->filter(x|$x.name == 's1')->project(~[n: x|$x.name, p: x|$x.people.name]) => [[s1, Ann]]",
            "->project(~[n: x|$x.name, p: x|$x.people->filter(p|$p.name != $x.name)->size()]) => [[o1, 2], [o2, 1], [s1, 1]]",
            "->filter(x|$x.people->size() > 1)->project(~[n: x|$x.name]) => [[o1]]"})
    void aJoinThatHoldsWithoutTheKeyIsItsOwnSetsAlone(String query, String rows) {
        assertEquals(rows, rows("m::Loose", query));
    }

    @Test
    void aFetchKeepsThemApart() {
        assertEquals("[{\"name\":\"o1\",\"people\":[{\"name\":\"Ann\"}]},{\"name\":\"o2\",\"people\":[]},"
                + "{\"name\":\"s1\",\"people\":[{\"name\":\"Bob\"}]}]", fetched("m::Site"));
        assertEquals("[{\"name\":\"o1\",\"people\":[{\"name\":\"Ann\"},{\"name\":\"Hal\"}]},"
                + "{\"name\":\"o2\",\"people\":[{\"name\":\"Hal\"}]},{\"name\":\"s1\",\"people\":[{\"name\":\"Ann\"}]}]",
                fetched("m::Loose"));
    }

    /** Office 1 and shop 1 have one id, which each set's own join compares. */
    @ParameterizedTest
    @CsvSource(delimiterString = " => ", value = {
            "->project(~[n: x|$x.name, p: x|$x.units->size()]) => [[o1, 1], [o2, 0], [s1, 2]]",
            "->project(~[n: x|$x.name, p: x|$x.units.id->max()]) => [[o1, 10], [o2, null], [s1, 12]]",
            "->filter(x|$x.units->exists(u|$u.id == 10))->project(~[n: x|$x.name]) => [[o1]]",
            "->filter(x|$x.units->exists(u|$u.id == 11))->project(~[n: x|$x.name, p: x|$x.id]) => [[s1, 1]]"})
    void anIdBothSetsMapDoesNotMixThem(String query, String rows) {
        assertEquals(rows, rows("m::Branch", query));
    }

    @Test
    void norDoesItInAFetch() {
        String tree = "(#{m::Branch{name, units{id}}}#)";
        assertEquals("[{\"name\":\"o1\",\"units\":[{\"id\":10}]},{\"name\":\"o2\",\"units\":[]},"
                + "{\"name\":\"s1\",\"units\":[{\"id\":11},{\"id\":12}]}]", Lean.run(MODEL, "m::Branch.all()->graphFetch" + tree
                + "->serialize" + tree, "m::R", session).jsonInAnyOrder());
    }

    /** The second set's people are of a set that the class's root leaves out: a navigation finds nobody there, and never
     *  the first set's. */
    @ParameterizedTest
    @CsvSource(delimiterString = " => ", value = {
            "->project(~[n: x|$x.name, p: x|$x.people.name]) => [[o1, Ann], [o2, null], [s1, null]]",
            "->project(~[n: x|$x.name, p: x|$x.people->size()]) => [[o1, 1], [o2, 0], [s1, 0]]",
            "->filter(x|$x.people->exists(p|$p.name == 'Ann'))->project(~[n: x|$x.name]) => [[o1]]",
            "->project(~[n: x|$x.name, p: x|$x.work.name]) => [[o1, Ann], [o2, null], [s1, null]]",
            "->project(~[n: x|$x.name, p: x|$x.work->size()]) => [[o1, 1], [o2, 0], [s1, 0]]"})
    void aSetLeftOutGivesNoOneElsesPeople(String query, String rows) {
        assertEquals(rows, rows("m::Stand", query));
    }

    /** The sets of an inheritance read one table, so a row is every set's and no condition asks for one. */
    @ParameterizedTest
    @CsvSource(delimiterString = " => ", value = {
            "m::Place.all()->project(~[n: x|$x->subType(@m::Seat).label, p: x|$x->subType(@m::Seat).staff.name])"
                    + " => [[o1, Ann], [o1, Hal], [o2, Hal]]",
            "m::Place.all()->filter(x|$x->subType(@m::Seat).staff->exists(y|$y.name == 'Hal'))"
                    + "->project(~[n: x|$x->subType(@m::Seat).label]) => [[o1], [o2]]",
            "m::Spot.all()->project(~[n: x|$x->subType(@m::Desk).label, p: x|$x.staff.name])"
                    + " => [[o1, Ann], [o1, Hal], [o2, Hal]]",
            "m::Spot.all()->filter(x|$x.staff->exists(y|$y.name == 'Ann'))->project(~[n: x|$x->subType(@m::Hall).label])"
                    + " => [[o1]]"})
    void aRowOfOneTablesInheritanceIsEverySets(String query, String rows) {
        assertEquals(rows, Lean.run(MODEL, query, "m::R", session).rows().stream().map(Object::toString).sorted()
                .toList().toString());
    }

    private String rows(String type, String query) {
        return Lean.run(MODEL, type + ".all()" + query + "->sort(~n->ascending())", "m::R", session).rows().toString();
    }

    private String fetched(String type) {
        String tree = "(#{" + type + "{name, people{name}}}#)";
        return Lean.run(MODEL, type + ".all()->graphFetch" + tree + "->serialize" + tree, "m::R", session).jsonInAnyOrder();
    }
}
