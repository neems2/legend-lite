// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import com.legend.error.MappingResolutionException;
import com.legend.exec.Sessions;
import com.legend.testbackend.Fixture;
import com.legend.testing.LaneFloor;
import com.legend.testing.Lean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A positional cut ({@code take}, {@code limit}, {@code first}, {@code drop}, {@code slice}) on a class query, then a
 * step that spreads a to-many into rows (resolver/CutBeforeFanOut, register {@code class-cut-before-project}). Pure
 * counts the OBJECTS, then gives each one a row per element it reaches, one row with an empty cell when it reaches
 * none; two to-many columns multiply (legend-engine's pinned {@code core/pure/tds/tds.pure:337}). The everyday shapes
 * answer that way; the rare ones are refused by name when the query is compiled (the user, 2026-12-20: "Yes keep the
 * everyday shapes and refuse the rare ones"), each with the way round.
 *
 * <p>The data: Alice lives in NYC and LA, Bob in Chicago, Charlie and Diana nowhere; Acme employs Alice and Bob,
 * Globex Charlie; Alice and Charlie are in Engineering, Bob in Sales, both departments of Acme Corp.
 */
@org.junit.jupiter.api.extension.ExtendWith(LaneFloor.class)
class CutBeforeFanOutTest {

    private Sessions.Session conn;

    @BeforeEach
    void setUp() {
        conn = LaneFloor.backend().openSession();
        try (Fixture s = Fixture.on(conn)) {
            for (String stmt : List.of(
                    "CREATE TABLE T_PERSON (ID INT PRIMARY KEY, NAME VARCHAR(100), FIRM_ID INT, DEPT_ID INT)",
                    "CREATE TABLE T_FIRM (ID INT PRIMARY KEY, LEGAL_NAME VARCHAR(100))",
                    "CREATE TABLE T_DEPT (ID INT PRIMARY KEY, NAME VARCHAR(50), ORG_ID INT)",
                    "CREATE TABLE T_ORG (ID INT PRIMARY KEY, NAME VARCHAR(100))",
                    "CREATE TABLE T_ADDRESS (ID INT PRIMARY KEY, PERSON_ID INT, CITY VARCHAR(100))",
                    "INSERT INTO T_ORG VALUES (1, 'Acme Corp')",
                    "INSERT INTO T_FIRM VALUES (1, 'Acme'), (2, 'Globex')",
                    "INSERT INTO T_DEPT VALUES (1, 'Engineering', 1), (2, 'Sales', 1)",
                    "INSERT INTO T_PERSON VALUES (1, 'Alice', 1, 1), (2, 'Bob', 1, 2), (3, 'Charlie', 2, 1),"
                            + " (4, 'Diana', NULL, NULL)",
                    "INSERT INTO T_ADDRESS VALUES (1, 1, 'NYC'), (2, 1, 'LA'), (3, 2, 'Chicago')")) {
                s.execute(stmt);
            }
        }
    }

    @AfterEach
    void tearDown() {
        if (conn != null && !Sessions.closed(conn)) {
            conn.close();
        }
    }

    private static final String DB = """
            ###Relational
            Database store::DB
            (
                Table T_PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), FIRM_ID INTEGER, DEPT_ID INTEGER)
                Table T_FIRM (ID INTEGER PRIMARY KEY, LEGAL_NAME VARCHAR(100))
                Table T_DEPT (ID INTEGER PRIMARY KEY, NAME VARCHAR(50), ORG_ID INTEGER)
                Table T_ORG (ID INTEGER PRIMARY KEY, NAME VARCHAR(100))
                Table T_ADDRESS (ID INTEGER PRIMARY KEY, PERSON_ID INTEGER, CITY VARCHAR(100))
                Join PersonFirm(T_PERSON.FIRM_ID = T_FIRM.ID)
                Join PersonDept(T_PERSON.DEPT_ID = T_DEPT.ID)
                Join PersonAddress(T_PERSON.ID = T_ADDRESS.PERSON_ID)
                Join DeptOrg(T_DEPT.ORG_ID = T_ORG.ID)
            )
            """;

    private static final String RUNTIME = """
            ###Connection
            RelationalDatabaseConnection store::Conn { type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime test::RT { mappings: [ test::M ]; connections: [ store::DB: [ environment: store::Conn ] ]; }
            """;

    /** Every navigation an association. */
    private static final String ASSOCIATIONS = """
            ###Pure
            Class test::Person { id: Integer[1]; name: String[1]; }
            Class test::Firm { id: Integer[1]; legalName: String[1]; }
            Class test::Dept { id: Integer[1]; name: String[1]; }
            Class test::Org { id: Integer[1]; name: String[1]; }
            Class test::Address { id: Integer[1]; city: String[1]; }
            Association test::PersonFirm { firm: test::Firm[0..1]; employees: test::Person[*]; }
            Association test::PersonDept { dept: test::Dept[0..1]; members: test::Person[*]; }
            Association test::PersonAddress { addresses: test::Address[*]; person: test::Person[1]; }
            Association test::DeptOrg { org: test::Org[1]; departments: test::Dept[*]; }
            """ + DB + """
            ###Mapping
            Mapping test::M
            (
                test::Person: Relational { ~mainTable [store::DB] T_PERSON id: [store::DB] T_PERSON.ID, name: [store::DB] T_PERSON.NAME }
                test::Firm: Relational { ~mainTable [store::DB] T_FIRM id: [store::DB] T_FIRM.ID, legalName: [store::DB] T_FIRM.LEGAL_NAME }
                test::Dept: Relational { ~mainTable [store::DB] T_DEPT id: [store::DB] T_DEPT.ID, name: [store::DB] T_DEPT.NAME }
                test::Org: Relational { ~mainTable [store::DB] T_ORG id: [store::DB] T_ORG.ID, name: [store::DB] T_ORG.NAME }
                test::Address: Relational { ~mainTable [store::DB] T_ADDRESS id: [store::DB] T_ADDRESS.ID, city: [store::DB] T_ADDRESS.CITY }
                test::PersonFirm: Relational { AssociationMapping ( employees: [store::DB]@PersonFirm, firm: [store::DB]@PersonFirm ) }
                test::PersonDept: Relational { AssociationMapping ( members: [store::DB]@PersonDept, dept: [store::DB]@PersonDept ) }
                test::PersonAddress: Relational { AssociationMapping ( person: [store::DB]@PersonAddress, addresses: [store::DB]@PersonAddress ) }
                test::DeptOrg: Relational { AssociationMapping ( departments: [store::DB]@DeptOrg, org: [store::DB]@DeptOrg ) }
            )
            """ + RUNTIME;

    /** {@code dept} a class property the class mapping maps by a join; from there on, associations. */
    private static final String DEPT_BY_A_JOIN = """
            ###Pure
            Class test::Person { id: Integer[1]; name: String[1]; dept: test::Dept[0..1]; }
            Class test::Firm { id: Integer[1]; legalName: String[1]; }
            Class test::Dept { id: Integer[1]; name: String[1]; }
            Class test::Org { id: Integer[1]; name: String[1]; }
            Class test::Address { id: Integer[1]; city: String[1]; }
            Association test::PersonAddress { addresses: test::Address[*]; person: test::Person[1]; }
            Association test::DeptOrg { org: test::Org[1]; departments: test::Dept[*]; }
            """ + DB + """
            ###Mapping
            Mapping test::M
            (
                test::Person: Relational { ~mainTable [store::DB] T_PERSON id: [store::DB] T_PERSON.ID, name: [store::DB] T_PERSON.NAME, dept: [store::DB]@PersonDept }
                test::Firm: Relational { ~mainTable [store::DB] T_FIRM id: [store::DB] T_FIRM.ID, legalName: [store::DB] T_FIRM.LEGAL_NAME }
                test::Dept: Relational { ~mainTable [store::DB] T_DEPT id: [store::DB] T_DEPT.ID, name: [store::DB] T_DEPT.NAME }
                test::Org: Relational { ~mainTable [store::DB] T_ORG id: [store::DB] T_ORG.ID, name: [store::DB] T_ORG.NAME }
                test::Address: Relational { ~mainTable [store::DB] T_ADDRESS id: [store::DB] T_ADDRESS.ID, city: [store::DB] T_ADDRESS.CITY }
                test::PersonAddress: Relational { AssociationMapping ( person: [store::DB]@PersonAddress, addresses: [store::DB]@PersonAddress ) }
                test::DeptOrg: Relational { AssociationMapping ( departments: [store::DB]@DeptOrg, org: [store::DB]@DeptOrg ) }
            )
            """ + RUNTIME;

    /** {@code addresses} a to-many class property the class mapping maps by a join, {@code cities} a to-many String
     *  read through one. */
    private static final String TO_MANY_BY_A_JOIN = """
            ###Pure
            Class test::Person { id: Integer[1]; name: String[1]; addresses: test::Address[*]; cities: String[*]; }
            Class test::Firm { id: Integer[1]; legalName: String[1]; }
            Class test::Dept { id: Integer[1]; name: String[1]; }
            Class test::Org { id: Integer[1]; name: String[1]; }
            Class test::Address { id: Integer[1]; city: String[1]; }
            """ + DB + """
            ###Mapping
            Mapping test::M
            (
                test::Person: Relational { ~mainTable [store::DB] T_PERSON id: [store::DB] T_PERSON.ID, name: [store::DB] T_PERSON.NAME,
                    addresses: [store::DB]@PersonAddress, cities: [store::DB]@PersonAddress | T_ADDRESS.CITY }
                test::Firm: Relational { ~mainTable [store::DB] T_FIRM id: [store::DB] T_FIRM.ID, legalName: [store::DB] T_FIRM.LEGAL_NAME }
                test::Dept: Relational { ~mainTable [store::DB] T_DEPT id: [store::DB] T_DEPT.ID, name: [store::DB] T_DEPT.NAME }
                test::Org: Relational { ~mainTable [store::DB] T_ORG id: [store::DB] T_ORG.ID, name: [store::DB] T_ORG.NAME }
                test::Address: Relational { ~mainTable [store::DB] T_ADDRESS id: [store::DB] T_ADDRESS.ID, city: [store::DB] T_ADDRESS.CITY }
            )
            """ + RUNTIME;

    /** A model-to-model class over the first, its to-many the source's join-mapped one. */
    private static final String MODEL_TO_MODEL = """
            ###Pure
            Class m::RawPerson { name: String[1]; rawAddresses: m::RawAddress[*]; }
            Class m::RawAddress { city: String[1]; }
            Class m::P { name: String[1]; addresses: m::A[*]; }
            Class m::A { city: String[1]; }
            """ + DB + """
            ###Mapping
            Mapping test::M
            (
                m::RawPerson: Relational { ~mainTable [store::DB] T_PERSON name: [store::DB] T_PERSON.NAME, rawAddresses: [store::DB]@PersonAddress }
                m::RawAddress: Relational { ~mainTable [store::DB] T_ADDRESS city: [store::DB] T_ADDRESS.CITY }
                m::P: Pure { ~src m::RawPerson name: $src.name, addresses: $src.rawAddresses }
                m::A: Pure { ~src m::RawAddress city: $src.city }
            )
            """ + RUNTIME;

    private static final String BY_NAME = "test::Person.all()->sortBy(p|$p.name)";
    private static final String NAME_CITY = "->project(~[name:x|$x.name, city:x|$x.addresses.city])";

    /** {@code query}'s rows on the lane's database, each its cells joined by "|", in the order they come. */
    private List<String> rows(String model, String query) {
        Lean.Result r = Lean.run(model, query, "test::RT", conn);
        List<String> out = new ArrayList<>();
        for (List<Object> row : r.rows()) {
            out.add(String.join("|", row.stream().map(String::valueOf).toList()));
        }
        return out;
    }

    /** {@link #rows}, sorted: the rows of one object come in no order. */
    private List<String> sorted(String model, String query) {
        return rows(model, query).stream().sorted().toList();
    }

    /** {@code query} is refused when it is compiled, the message naming the to-many, why, and the way round. */
    private void refused(String model, String query, String toMany, String why) {
        MappingResolutionException e = assertThrows(MappingResolutionException.class,
                () -> Lean.run(model, query, "test::RT", conn));
        String m = e.getMessage();
        assertTrue(m.contains("the to-many '" + toMany + "' then gives a row for each of its elements"), m);
        assertTrue(m.contains(why), m);
        assertTrue(m.contains("Collapse '" + toMany + "' to one value per object (its count, or its values joined into"
                + " one string), or cut after the projection if a row for each element was meant."), m);
    }

    // ---- the everyday shapes: Pure's answer ----

    @Test
    @DisplayName("take, then a to-many column: the first person's rows, one for each of her addresses")
    void take() {
        assertEquals(List.of("Alice|LA", "Alice|NYC"), sorted(ASSOCIATIONS, BY_NAME + "->take(1)" + NAME_CITY));
    }

    @Test
    @DisplayName("limit and first cut as take does")
    void limitAndFirst() {
        assertEquals(List.of("Alice|LA", "Alice|NYC"), sorted(ASSOCIATIONS, BY_NAME + "->limit(1)" + NAME_CITY));
        assertEquals(List.of("Alice|LA", "Alice|NYC"), sorted(ASSOCIATIONS, BY_NAME + "->first()" + NAME_CITY));
    }

    @Test
    @DisplayName("drop: every person but the first, in the order asked, one row with an empty cell for one with no address")
    void drop() {
        assertEquals(List.of("Bob|Chicago", "Charlie|null", "Diana|null"),
                rows(ASSOCIATIONS, BY_NAME + "->drop(1)" + NAME_CITY));
    }

    @Test
    @DisplayName("slice: the second and third people's rows")
    void slice() {
        assertEquals(List.of("Bob|Chicago", "Charlie|null"), rows(ASSOCIATIONS, BY_NAME + "->slice(1, 3)" + NAME_CITY));
    }

    @Test
    @DisplayName("two to-many columns multiply: two addresses by two departments")
    void twoToManyColumns() {
        assertEquals(List.of("Alice|LA|Engineering", "Alice|LA|Sales", "Alice|NYC|Engineering", "Alice|NYC|Sales"),
                sorted(ASSOCIATIONS, BY_NAME + "->take(1)->project(~[name:x|$x.name, city:x|$x.addresses.city,"
                        + " d:x|$x.dept.org.departments.name])"));
    }

    @Test
    @DisplayName("a filter by exists, isNotEmpty or isEmpty of the projected to-many, then take")
    void filterByEmptiness() {
        assertEquals(List.of("Alice|LA", "Alice|NYC"), sorted(ASSOCIATIONS, "test::Person.all()"
                + "->filter(p|$p.addresses->exists(a|$a.city == 'NYC'))->sortBy(p|$p.name)->take(1)" + NAME_CITY));
        assertEquals(List.of("Alice|LA", "Alice|NYC", "Bob|Chicago"), sorted(ASSOCIATIONS, "test::Person.all()"
                + "->filter(p|$p.addresses->isNotEmpty())->sortBy(p|$p.name)->take(2)" + NAME_CITY));
        assertEquals(List.of("Charlie|null"), sorted(ASSOCIATIONS, "test::Person.all()"
                + "->filter(p|$p.addresses->isEmpty())->sortBy(p|$p.name)->take(1)" + NAME_CITY));
        assertEquals(List.of("Alice|LA", "Alice|NYC"), sorted(ASSOCIATIONS, "test::Person.all()"
                + "->filter(p|$p.addresses->filter(a|$a.city == 'NYC')->isNotEmpty())->sortBy(p|$p.name)->take(1)"
                + NAME_CITY));
    }

    @Test
    @DisplayName("a filter or sort by the size of the projected to-many, then take")
    void filterOrSortBySize() {
        assertEquals(List.of("Alice|LA", "Alice|NYC", "Bob|Chicago"), sorted(ASSOCIATIONS, "test::Person.all()"
                + "->filter(p|$p.addresses->size() > 0)->sortBy(p|$p.name)->take(2)" + NAME_CITY));
        assertEquals(List.of("Alice|LA", "Alice|NYC"), sorted(ASSOCIATIONS, "test::Person.all()"
                + "->sortByReversed(p|$p.addresses->size())->take(1)" + NAME_CITY));
    }

    @Test
    @DisplayName("an exists filter after the cut keeps the cut's people, then their rows")
    void existsFilterAfterTheCut() {
        assertEquals(List.of("Alice|LA", "Alice|NYC", "Bob|Chicago"), sorted(ASSOCIATIONS,
                BY_NAME + "->take(3)->filter(p|$p.addresses->isNotEmpty())" + NAME_CITY));
    }

    @Test
    @DisplayName("an aggregate column beside the to-many, directly or through a to-one hop")
    void aggregateBeside() {
        assertEquals(List.of("Alice|LA|2", "Alice|NYC|2"), sorted(ASSOCIATIONS, BY_NAME + "->take(1)->project(~["
                + "name:x|$x.name, city:x|$x.addresses.city, n:x|$x.addresses->size()])"));
        assertEquals(List.of("Alice|LA|2", "Alice|NYC|2"), sorted(ASSOCIATIONS, BY_NAME + "->take(1)->project(~["
                + "name:x|$x.name, city:x|$x.addresses.city, n:x|$x.dept.members->size()])"));
    }

    @Test
    @DisplayName("a to-one hop then a to-many, no filter or sort reading the hop")
    void toOneThenToMany() {
        assertEquals(List.of("Alice|Engineering", "Alice|Sales"), sorted(ASSOCIATIONS,
                BY_NAME + "->take(1)->project(~[name:x|$x.name, d:x|$x.dept.org.departments.name])"));
    }

    @Test
    @DisplayName("a filter or sort through a to-one hop off the projected to-many's way")
    void toOneFilterOffTheWay() {
        assertEquals(List.of("Alice|Acme|LA", "Alice|Acme|NYC"), sorted(ASSOCIATIONS, "test::Person.all()"
                + "->filter(p|$p.firm.legalName == 'Acme')->sortBy(p|$p.name)->take(1)"
                + "->project(~[name:x|$x.name, f:x|$x.firm.legalName, city:x|$x.addresses.city])"));
        assertEquals(List.of("Alice|LA", "Alice|NYC", "Bob|Chicago"), sorted(ASSOCIATIONS, "test::Person.all()"
                + "->filter(p|$p.id < 4)->sortBy(p|$p.firm.legalName->toOne())->take(2)" + NAME_CITY));
        assertEquals(List.of("Alice|LA", "Alice|NYC"), sorted(ASSOCIATIONS, "test::Person.all()"
                + "->filter(p|$p.firm.legalName == 'Acme' && $p.firm.employees->isNotEmpty())->sortBy(p|$p.name)"
                + "->take(1)" + NAME_CITY));
    }

    @Test
    @DisplayName("a filtered navigation, correlated with the row or not")
    void filteredNavigation() {
        assertEquals(List.of("Alice|LA", "Alice|NYC", "Bob|Chicago"), sorted(ASSOCIATIONS, BY_NAME + "->take(2)"
                + "->project(~[name:x|$x.name, city:x|$x.addresses->filter(a|$a.city != $x.name).city])"));
        assertEquals(List.of("Alice|NYC"), sorted(ASSOCIATIONS, BY_NAME + "->take(1)"
                + "->project(~[name:x|$x.name, city:x|$x.addresses->filter(a|$a.city != 'LA').city])"));
    }

    @Test
    @DisplayName("a to-many of a to-many: the first firm's employees' cities")
    void toManyOfToMany() {
        assertEquals(List.of("Acme|Alice|LA", "Acme|Alice|NYC", "Acme|Bob|Chicago"), sorted(ASSOCIATIONS,
                "test::Firm.all()->sortBy(f|$f.legalName)->take(1)->project(~[firm:f|$f.legalName,"
                        + " emp:f|$f.employees.name, c:f|$f.employees.addresses.city])"));
    }

    @Test
    @DisplayName("a to-one the class mapping maps by a join, beside an association's to-many")
    void joinMappedToOneBeside() {
        assertEquals(List.of("Alice|LA|Engineering", "Alice|NYC|Engineering"), sorted(DEPT_BY_A_JOIN, BY_NAME
                + "->take(1)->project(~[name:x|$x.name, city:x|$x.addresses.city, d:x|$x.dept.name])"));
    }

    // ---- outside the family: what the cut always counted ----

    @Test
    @DisplayName("a filter across a to-many before the cut, nothing spread after it: the cut counts the filter's rows")
    void notTheFamily() {
        assertEquals(List.of("Alice"), rows(ASSOCIATIONS, "test::Person.all()->filter(p|$p.addresses.city == 'NYC')"
                + "->sortBy(p|$p.name)->take(1)->project(~[name:x|$x.name])"));
        assertEquals(List.of("Alice|2"), rows(ASSOCIATIONS,
                BY_NAME + "->take(1)->project(~[name:x|$x.name, n:x|$x.addresses->size()])"));
        assertEquals(List.of("Acme|2", "Globex|1"), sorted(ASSOCIATIONS, BY_NAME + "->take(3)"
                + "->groupBy([x|$x.firm.legalName], [agg(x|$x.name, y|$y->count())], ['firm', 'n'])"));
    }

    // ---- the rare shapes: refused by name ----

    @Test
    @DisplayName("refused: an aggregate taken for each element of a to-many (Bob's count was Alice's)")
    void aggregateForEachElement() {
        String firms = "test::Firm.all()->sortBy(f|$f.legalName)->take(1)";
        String why = "an aggregate is taken for each element of 'employees'";
        refused(ASSOCIATIONS, firms + "->project(~[firm:f|$f.legalName, emp:f|$f.employees.name,"
                + " n:f|$f.employees->map(e|$e.addresses.city->count())])", "employees", why);
        refused(ASSOCIATIONS, firms + "->project([f|$f.legalName, f|$f.employees.name,"
                + " f|$f.employees->map(e|2 + $e.addresses.city->count())], ['firm', 'emp', 'n'])", "employees", why);
        refused(ASSOCIATIONS, firms + "->project(~[firm:f|$f.legalName,"
                + " n:f|$f.employees->map(e|$e.addresses.city->count())])", "employees", why);
    }

    @Test
    @DisplayName("refused: a filter or sort reading a hop on the way to the projected to-many")
    void filterOrSortOnTheWay() {
        String departments = "->project(~[name:x|$x.name, d:x|$x.dept.org.departments.name])";
        String why = "a filter or sort reads 'dept'";
        refused(ASSOCIATIONS, "test::Person.all()->filter(p|$p.dept.name == 'Engineering')->sortBy(p|$p.name)->take(1)"
                + departments, "dept.org.departments", why);
        refused(ASSOCIATIONS, "test::Person.all()->filter(p|$p.dept.org->isNotEmpty())->sortBy(p|$p.name)->take(1)"
                + departments, "dept.org.departments", why);
        refused(ASSOCIATIONS, "test::Person.all()->sortBy(p|$p.dept.name->toOne())->take(1)" + departments,
                "dept.org.departments", why);
        refused(ASSOCIATIONS, BY_NAME + "->take(3)->filter(p|$p.dept.org.name == 'Acme Corp')" + departments,
                "dept.org.departments", why);
        refused(ASSOCIATIONS, "test::Person.all()->filter(p|$p.firm.legalName == 'Acme')->sortBy(p|$p.name)->take(1)"
                + "->project(~[name:x|$x.name, e:x|$x.firm.employees.name])", "firm.employees",
                "a filter or sort reads 'firm'");
    }

    @Test
    @DisplayName("refused: a filter that reads the to-many on each of its joined rows, before the cut or after it")
    void filterReadingEachJoinedRow() {
        String why = "a filter or sort reads 'addresses'";
        refused(ASSOCIATIONS, "test::Person.all()->filter(p|$p.addresses.city == 'NYC')->sortBy(p|$p.name)->take(1)"
                + NAME_CITY, "addresses", why);
        refused(ASSOCIATIONS, "test::Person.all()->filter(p|$p.addresses.city->isNotEmpty())->sortBy(p|$p.name)"
                + "->take(2)" + NAME_CITY, "addresses", why);
        refused(ASSOCIATIONS, BY_NAME + "->take(3)->filter(p|$p.addresses.city == 'NYC')->project(~[name:x|$x.name])",
                "addresses", why);
    }

    @Test
    @DisplayName("refused: a to-many the class mapping reaches by a join of its own")
    void classMappingJoin() {
        refused(DEPT_BY_A_JOIN, BY_NAME + "->take(1)->project(~[name:x|$x.name, d:x|$x.dept.org.departments.name])",
                "dept.org.departments", "the class mapping reaches 'dept' by a join of its own");
        refused(TO_MANY_BY_A_JOIN, BY_NAME + "->take(1)" + NAME_CITY, "addresses",
                "the class mapping reaches 'addresses' by a join of its own");
        refused(TO_MANY_BY_A_JOIN, BY_NAME + "->take(1)->project(~[name:x|$x.name, city:x|$x.cities])", "cities",
                "the class mapping reaches 'cities' by a join of its own");
        refused(MODEL_TO_MODEL, "m::P.all()->sortBy(p|$p.name)->take(1)->project(~[n:p|$p.name, c:p|$p.addresses.city])",
                "addresses", "the class mapping reaches 'addresses' by a join of its own");
    }

    @Test
    @DisplayName("refused: a distinct, before the cut or after it")
    void distinct() {
        refused(ASSOCIATIONS, BY_NAME + "->take(1)->distinct()" + NAME_CITY, "addresses", "the query has a distinct");
        refused(ASSOCIATIONS, "test::Person.all()->distinct()->sortBy(p|$p.name)->take(1)" + NAME_CITY, "addresses",
                "the query has a distinct");
    }

    @Test
    @DisplayName("refused: a groupBy after the cut that spreads a to-many")
    void groupBy() {
        refused(ASSOCIATIONS, BY_NAME + "->take(1)->groupBy([x|$x.name], [agg(x|$x.addresses.city, y|$y->count())],"
                + " ['name', 'n'])", "addresses", "a groupBy follows the cut");
        refused(ASSOCIATIONS, BY_NAME + "->take(1)->groupBy([x|$x.addresses.city], [agg(x|$x.name, y|$y->count())],"
                + " ['city', 'n'])", "addresses", "a groupBy follows the cut");
    }
}
