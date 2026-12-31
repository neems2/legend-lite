// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

import com.legend.Compiler;
import com.legend.compiler.spec.typed.TypedFrom;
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
            Class g::Person { name: String[1]; age: Integer[0..1]; firm: g::Firm[0..1]; addresses: g::Address[*]; }
            Class g::Address { street: String[1]; }
            ###Relational
            Database g::DB
            (
              Table FIRM (ID INTEGER PRIMARY KEY, NAME VARCHAR(20))
              Table PERSON (ID INTEGER PRIMARY KEY, FIRM INTEGER, NAME VARCHAR(20), AGE INTEGER)
              Table ADDRESS (ID INTEGER PRIMARY KEY, PERSON INTEGER, STREET VARCHAR(20))
              Join FirmPerson(FIRM.ID = PERSON.FIRM)
              Join PersonAddress(PERSON.ID = ADDRESS.PERSON)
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
                addresses[a]: [g::DB]@PersonAddress
              }
              *g::Address[a]: Relational { ~mainTable [g::DB]ADDRESS street: [g::DB]ADDRESS.STREET }
            )
            ###Connection
            RelationalDatabaseConnection g::C { store: g::DB; type: H2; specification: LocalH2 { }; auth: DefaultH2; }
            ###Runtime
            Runtime g::RT { mappings: [ g::M ]; connections: [ g::DB: [ c: g::C ] ]; }
            """;

    private static final String PEOPLE = "#{g::Person{name, age}}#";
    private static final String FIRMS = "#{g::Firm{name, people{name, addresses{street}}}}#";

    /** {@code query} resolved and lowered for the runtime, both roads compared: the graph at its root. */
    private static TypedSerializeGraph graph(String query) {
        TypedSpec root = Lowered.lower(Compiler.query(Compiler.compileModel(MODEL), query), "g::RT", false).root();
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
        Plan rows = plan.inside(graph.source());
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
        Plan rows = plan.inside(firms.source());
        assertNotNull(rows);
        TypedSerializeGraph people = child(firms, "people");
        Plan theirs = rows.inside(people.source());
        assertNotNull(theirs, "the people of a firm");
        // the mapping's join ties a person to the firm outside: a condition on the person's rows
        assertTrue(steps(theirs).contains(Plan.Filter.class), steps(theirs).toString());
        assertNotNull(theirs.inside(child(people, "addresses").source()), "the addresses of a person");
        assertNull(rows.inside(child(people, "addresses").source()), "an object's rows are held by the rows it is in");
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
        assertNotNull(plan.inside(graph.source()), rows);
    }
}
