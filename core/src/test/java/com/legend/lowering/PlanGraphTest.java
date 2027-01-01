// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

import com.legend.Compiler;
import com.legend.compiler.spec.typed.TypedFrom;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedSerializeGraph;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.planner.Lowered;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The rows a graph fetch writes its objects of are a {@link Plan}: the statement's plan holds the rows of the graph,
 * and the plan of an object's rows holds the rows of each object inside it. Each statement is lowered with both roads
 * compared ({@link BothRoads}, on in every test lane).
 */
class PlanGraphTest {

    private static final String MODEL = """
            ###Pure
            Class g::Firm { id: Integer[1]; name: String[1]; people: g::Person[*]; }
            Class g::Person
            {
              name: String[1]; age: Integer[0..1]; firm: g::Firm[0..1]; addresses: g::Address[*];
              employer: g::Employer[0..1];
              atHome() {$this.addresses->exists(a|$a.street == $this.name)}: Boolean[1];
            }
            Class g::Address { street: String[1]; }
            Class g::Employer { name: String[1]; }
            ###Relational
            Database g::DB
            (
              Table FIRM (ID INTEGER PRIMARY KEY, NAME VARCHAR(20))
              Table PERSON (ID INTEGER PRIMARY KEY, FIRM INTEGER, NAME VARCHAR(20), AGE INTEGER, EMPLOYER VARCHAR(20))
              Table ADDRESS (ID INTEGER PRIMARY KEY, PERSON INTEGER, STREET VARCHAR(20))
              Join FirmPerson(FIRM.ID = PERSON.FIRM)
              Join PersonAddress(PERSON.ID = ADDRESS.PERSON)
              Filter Adults(PERSON.AGE >= 18)
            )
            ###Mapping
            Mapping g::M
            (
              *g::Firm[f]: Relational
              {
                ~mainTable [g::DB]FIRM
                id: [g::DB]FIRM.ID,
                name: [g::DB]FIRM.NAME,
                people[p]: [g::DB]@FirmPerson
              }
              *g::Person[p]: Relational
              {
                ~mainTable [g::DB]PERSON
                name: [g::DB]PERSON.NAME,
                age: [g::DB]PERSON.AGE,
                firm[f]: [g::DB]@FirmPerson,
                addresses[a]: [g::DB]@PersonAddress,
                employer ( name: [g::DB]PERSON.EMPLOYER )
              }
              *g::Address[a]: Relational { ~mainTable [g::DB]ADDRESS street: [g::DB]ADDRESS.STREET }
            )
            Mapping g::Grown
            (
              *g::Person[p]: Relational
              {
                ~filter [g::DB]Adults
                ~mainTable [g::DB]PERSON
                name: [g::DB]PERSON.NAME,
                age: [g::DB]PERSON.AGE
              }
            )
            ###Connection
            RelationalDatabaseConnection g::C { store: g::DB; type: H2; specification: LocalH2 { }; auth: DefaultH2; }
            ###Runtime
            Runtime g::RT { mappings: [ g::M ]; connections: [ g::DB: [ c: g::C ] ]; }
            Runtime g::GrownRT { mappings: [ g::Grown ]; connections: [ g::DB: [ c: g::C ] ]; }
            """;

    private static final String DOCUMENTS = """
            ###Pure
            Class j::Raw { first: String[1]; last: String[1]; age: Integer[1]; }
            Class j::Person { fullName: String[1]; age: Integer[1]; }
            ###Mapping
            Mapping j::M
            (
              j::Person: Pure
              {
                ~src j::Raw
                fullName: $src.first + ' ' + $src.last,
                age: $src.age
              }
            )
            ###Relational
            Database j::DB ( )
            ###Connection
            RelationalDatabaseConnection j::C { type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime j::RT
            {
              mappings: [ j::M ];
              connections:
              [
                j::DB: [ c: j::C ],
                ModelStore:
                [
                  json: #{
                    JsonModelConnection
                    {
                      class: j::Raw;
                      url: 'data:application/json,[{"first":"John","last":"Smith","age":30}]';
                    }
                  }#
                ]
              ];
            }
            """;

    private static final String PEOPLE = "#{g::Person{name, age}}#";
    private static final String FIRMS = "#{g::Firm{name, people{name, addresses{street}}}}#";

    /** {@code query} resolved and lowered for the runtime, both roads compared: the graph at its root. */
    private static TypedSerializeGraph graph(String query) {
        return graph(MODEL, query, "g::RT");
    }

    private static TypedSerializeGraph graph(String model, String query, String runtime) {
        TypedSpec root = Lowered.lower(Compiler.query(Compiler.compileModel(model), query), runtime, false).root();
        while (root instanceof TypedFrom from) {
            root = from.source();
        }
        return assertInstanceOf(TypedSerializeGraph.class, root, query);
    }


    private static Lowerer lowerer() {
        return new Lowerer(PlatformRegistrations.catalogTable());
    }

    private static TypedSerializeGraph child(TypedSerializeGraph graph, String property) {
        for (TypedSerializeGraph.Child child : graph.nested()) {
            if (child.property().equals(property)) {
                return child.node();
            }
        }
        throw new AssertionError("no object under " + property);
    }

    private static List<Class<?>> steps(Plan plan) {
        return plan.steps.stream().<Class<?>>map(Object::getClass).toList();
    }

    @Test
    @DisplayName("a graph fetch's statement is a plan with no rows of its own, which holds the plan of the graph's rows")
    void theStatementHoldsThePlanOfTheGraphsRows() {
        TypedSerializeGraph graph = graph("|g::Person.all()->graphFetch(" + PEOPLE + ")->serialize(" + PEOPLE + ")");
        Plan plan = Plan.of(lowerer(), graph);
        assertNotNull(plan);
        assertTrue(plan.steps.isEmpty());
        Plan rows = plan.inside(graph);
        assertNotNull(rows);
        assertEquals(List.of(Plan.Read.class), steps(rows));
        assertFalse(rows.holdsQueries());
    }

    @Test
    @DisplayName("the rows of an object inside another are a plan that the plan of the rows outside holds, however deep")
    void theRowsOfAnObjectInsideAreAPlanOfTheirOwn() {
        TypedSerializeGraph firms = graph("|g::Firm.all()->graphFetch(" + FIRMS + ")->serialize(" + FIRMS + ")");
        Plan plan = Plan.of(lowerer(), firms);
        assertNotNull(plan);
        Plan rows = plan.inside(firms);
        assertNotNull(rows);
        TypedSerializeGraph people = child(firms, "people");
        Plan theirs = rows.inside(people);
        assertNotNull(theirs, "the people of a firm");
        // the mapping's join ties a person to the firm outside: a condition on the person's rows
        assertTrue(steps(theirs).contains(Plan.Filter.class), steps(theirs).toString());
        assertNotNull(theirs.inside(child(people, "addresses")), "the addresses of a person");
        assertNull(rows.inside(child(people, "addresses")), "an object's rows are held by the rows it is in");
    }

    @Test
    @DisplayName("a table query inside a field of an object is a plan that the plan of the object's rows holds")
    void aTableQueryInsideAFieldIsAPlanTheRowsHold() {
        String tree = "#{g::Person{name, atHome}}#";
        TypedSerializeGraph graph = graph("|g::Person.all()->graphFetch(" + tree + ")->serialize(" + tree + ")");
        Plan plan = Plan.of(lowerer(), graph);
        assertNotNull(plan);
        Plan rows = plan.inside(graph);
        assertNotNull(rows);
        assertTrue(rows.holdsQueries(), "the addresses the field asks of");
    }

    @Test
    @DisplayName("an object written of the row of the one it is in has no rows of its own")
    void anObjectOfTheSameRowHasNoRowsOfItsOwn() {
        String tree = "#{g::Person{name, employer{name}}}#";
        TypedSerializeGraph graph = graph("|g::Person.all()->graphFetch(" + tree + ")->serialize(" + tree + ")");
        assertTrue(child(graph, "employer").inlineChild());
        Plan plan = Plan.of(lowerer(), graph);
        assertNotNull(plan);
        Plan rows = plan.inside(graph);
        assertNotNull(rows);
        assertEquals(List.of(Plan.Read.class), steps(rows));
        assertFalse(rows.holdsQueries());
    }

    @Test
    @DisplayName("a mapping's own filter on a set is a filter step of the plan of its rows")
    void aSetsOwnFilterIsAStep() {
        TypedSerializeGraph graph = graph(MODEL,
                "|g::Person.all()->graphFetch(" + PEOPLE + ")->serialize(" + PEOPLE + ")", "g::GrownRT");
        Plan plan = Plan.of(lowerer(), graph);
        assertNotNull(plan);
        Plan rows = plan.inside(graph);
        assertNotNull(rows);
        assertEquals(List.of(Plan.Read.class, Plan.Filter.class), steps(rows));
    }

    @Test
    @DisplayName("the rows of the document at a URL are a source the plan of a graph's rows begins at")
    void aDocumentsRowsAreASource() {
        String tree = "#{j::Person{fullName, age}}#";
        TypedSerializeGraph graph = graph(DOCUMENTS,
                "|j::Person.all()->graphFetch(" + tree + ")->serialize(" + tree + ")", "j::RT");
        Plan plan = Plan.of(lowerer(), graph);
        assertNotNull(plan);
        Plan rows = plan.inside(graph);
        assertNotNull(rows);
        assertEquals(Plan.Document.class, steps(rows).get(0));
    }

    @ParameterizedTest
    @DisplayName("the rows a graph is fetched of, with the steps a plan has, are a plan")
    @ValueSource(strings = {
        "g::Person.all()->filter(p|$p.age > 30)",
        "g::Person.all()->filter(p|$p.firm.name == 'Acme')",
        "g::Person.all()->sortBy(p|$p.name)",
        "g::Person.all()->filter(p|$p.age > 30)->sortBy(p|$p.name)->take(2)",
    })
    void theRowsUnderAGraphAreAPlan(String rows) {
        TypedSerializeGraph graph = graph("|" + rows + "->graphFetch(" + PEOPLE + ")->serialize(" + PEOPLE + ")");
        Plan plan = Plan.of(lowerer(), graph);
        assertNotNull(plan, rows);
        assertNotNull(plan.inside(graph), rows);
    }

    @Test
    @DisplayName("a property of rows that is no column of theirs is no column read: the rows are read of the plan")
    void aPropertyThatIsNoColumn() {
        TypedSpec root = Lowered.lower(Compiler.query(Compiler.compileModel(MODEL),
                "|g::Person.all()->project(~[name: p|$p.name])->cast(@meta::pure::metamodel::relation::TDS<Any>).csv"),
                "g::RT", false).root();
        while (root instanceof TypedFrom from) {
            root = from.source();
        }
        TypedPropertyAccess csv = assertInstanceOf(TypedPropertyAccess.class, root);
        Plan plan = Plan.of(lowerer(), csv);
        assertNotNull(plan);
        assertNull(plan.said(csv));
        assertNotNull(plan.inside(csv.source()));
    }
}
