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
import static org.junit.jupiter.api.Assertions.assertThrows;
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


    /** {@code query}, a table query over the classes, resolved and lowered for the runtime, both roads compared. */
    private static TypedSpec rows(String query) {
        TypedSpec root = Lowered.lower(Compiler.query(Compiler.compileModel(MODEL), query), "g::RT", false).root();
        while (root instanceof TypedFrom from) {
            root = from.source();
        }
        return root;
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

    // ---- a class's objects in the order of a value of theirs -----------------------------------------------------

    @ParameterizedTest
    @DisplayName("objects in the order of a value of theirs, then a list of their columns, are one select of a plan")
    @ValueSource(strings = {
        "g::Person.all()->sortBy(p|$p.name)->project(~[name: p|$p.name, age: p|$p.age])",
        "g::Person.all()->filter(p|$p.age > 30)->sortBy(p|$p.name)->project(~[name: p|$p.name])",
        "g::Person.all()->sortBy(p|$p.age->toOne() * 2)->project(~[name: p|$p.name->toUpper()])",
        "g::Person.all()->sortBy(p|$p.name)->project(~[name: p|$p.age])",
        "g::Person.all()->sortBy(p|$p.firm.name)->project(~[name: p|$p.name, firm: p|$p.firm.name])",
        "g::Person.all()->sortBy(p|$p.name)->sortBy(p|$p.age)->project(~[name: p|$p.name])",
        "g::Person.all()->sortBy(p|$p.name)->sortBy(p|$p.age)->sortBy(p|$p.name)->project(~[name: p|$p.name])",
        "g::Person.all()->sortBy(p|$p.name)->filter(p|$p.age > 30)->project(~[name: p|$p.name])",
        "g::Person.all()->sortBy(p|$p.name)->filter(p|$p.age > 30)->sortBy(p|$p.age)->filter(p|$p.name == 'a')"
                + "->project(~[name: p|$p.name])",
        "g::Person.all()->sortBy(p|$p.name)->project(~[name: p|$p.name, age: p|$p.age])->filter(x|$x.age > 30)",
        // a key that asks of other rows takes its names before the steps after it take theirs
        "g::Person.all()->sortBy(p|$p.addresses->exists(a|$a.street == 'a'))"
                + "->project(~[n: p|$p.addresses->exists(a|$a.street == 'b')])",
        "g::Person.all()->sortBy(p|$p.addresses->exists(a|$a.street == 'a'))"
                + "->filter(p|$p.addresses->exists(a|$a.street == 'b'))->project(~[n: p|$p.name])",
        "g::Person.all()->sortBy(p|$p.atHome())->project(~[n: p|$p.atHome()])",
        "g::Person.all()->sortBy(p|$p.addresses.street->joinStrings(','))"
                + "->project(~[n: p|$p.addresses->exists(a|$a.street == 'b')])",
        "g::Person.all()->sortBy(p|$p.atHome())->sortBy(p|$p.addresses->exists(a|$a.street == 'a'))"
                + "->filter(p|$p.atHome())->project(~[n: p|$p.atHome()])",
    })
    void inAnOrderThenTheirColumns(String query) {
        Plan plan = Plan.of(lowerer(), rows("|" + query));
        assertNotNull(plan, query);
        List<Class<?>> steps = steps(plan);
        assertTrue(steps.indexOf(Plan.OrderBy.class) >= 0, query);
        assertTrue(steps.indexOf(Plan.Compute.class) > steps.indexOf(Plan.OrderBy.class), query);
        assertEquals(1, steps.stream().filter(step -> Plan.Source.class.isAssignableFrom(step)).count(), query);
    }

    @Test
    @DisplayName("a graph's objects in the order of a value that asks of other rows, then kept by one that does")
    void aGraphsObjectsInTheOrderOfAValueOfOtherRows() {
        TypedSerializeGraph graph = graph("|g::Person.all()->sortBy(p|$p.addresses->exists(a|$a.street == 'a'))"
                + "->filter(p|$p.addresses->exists(a|$a.street == 'b'))"
                + "->graphFetch(" + PEOPLE + ")->serialize(" + PEOPLE + ")");
        Plan plan = Plan.of(lowerer(), graph);
        assertNotNull(plan);
        Plan rows = plan.inside(graph);
        assertNotNull(rows);
        List<Class<?>> steps = steps(rows);
        assertTrue(steps.indexOf(Plan.Filter.class) > steps.indexOf(Plan.OrderBy.class), steps.toString());
    }

    @ParameterizedTest
    @DisplayName("of objects in the order of a value of theirs and cut, a list of columns is of a select of its own")
    @ValueSource(strings = {
        "g::Person.all()->sortBy(p|$p.name)->take(2)->project(~[name: p|$p.name, age: p|$p.age])",
        "g::Person.all()->filter(p|$p.age > 30)->sortBy(p|$p.name)->drop(1)->project(~[name: p|$p.name])",
        "g::Person.all()->sortBy(p|$p.name)->slice(1, 3)->project(~[name: p|$p.name])->take(1)",
        "g::Person.all()->sortBy(p|$p.name)->take(2)->project(~[name: p|$p.name, age: p|$p.age])"
                + "->filter(x|$x.age > 30)",
    })
    void inAnOrderAndCutThenTheirColumns(String query) {
        Plan plan = Plan.of(lowerer(), rows("|" + query));
        assertNotNull(plan, query);
        Plan.Rows cut = assertInstanceOf(Plan.Rows.class, plan.steps.get(0), query);
        List<Class<?>> under = steps(cut.plan);
        assertTrue(under.indexOf(Plan.OrderBy.class) >= 0 && under.indexOf(Plan.Cut.class) >= 0, query);
        assertEquals(Plan.Compute.class, plan.steps.get(1).getClass(), query);
    }

    @ParameterizedTest
    @DisplayName("objects cut, then in the order of another value, are a table of their own whose order is said again")
    @ValueSource(strings = {
        "g::Person.all()->sortBy(p|$p.name)->take(2)->sortBy(p|$p.age)->project(~[name: p|$p.name])",
        "g::Person.all()->sortBy(p|$p.name->toLower())->take(2)->sortBy(p|$p.age)->project(~[name: p|$p.name])",
        "g::Person.all()->sortBy(p|$p.name)->drop(1)->sortBy(p|$p.age)->sortBy(p|$p.name)->project(~[name: p|$p.name])",
        "g::Person.all()->sortBy(p|$p.name)->sortBy(p|$p.age)->drop(1)->sortBy(p|$p.name)->filter(p|$p.age > 3)"
                + "->project(~[name: p|$p.name])",
        "g::Person.all()->sortBy(p|$p.firm.name)->take(2)->sortBy(p|$p.name)->project(~[name: p|$p.name])",
        "g::Person.all()->take(2)->sortBy(p|$p.age)->project(~[name: p|$p.name])",
        "g::Person.all()->distinct()->sortBy(p|$p.name)->take(3)->sortBy(p|$p.age)->project(~[name: p|$p.name])",
    })
    void cutThenInTheOrderOfAnotherValue(String query) {
        Plan plan = Plan.of(lowerer(), rows("|" + query));
        assertNotNull(plan, query);
        Plan.Rows cut = assertInstanceOf(Plan.Rows.class, plan.steps.get(0), query);
        assertTrue(cut.ordered, query);
        assertTrue(steps(cut.plan).contains(Plan.Cut.class), query);
        List<Class<?>> over = steps(plan);
        assertTrue(over.indexOf(Plan.OrderBy.class) > 0, query);
        assertTrue(over.indexOf(Plan.Compute.class) > over.indexOf(Plan.OrderBy.class), query);
    }

    @ParameterizedTest
    @DisplayName("each different object of a table, in the order of a column of theirs, is one select")
    @ValueSource(strings = {
        "g::Person.all()->distinct()->sortBy(p|$p.name)->project(~[name: p|$p.name])",
        "g::Person.all()->filter(p|$p.age > 30)->distinct()->sortBy(p|$p.name)->project(~[name: p|$p.name])",
        "g::Person.all()->sortBy(p|$p.name)->distinct()->project(~[name: p|$p.name])",
        "g::Person.all()->distinct()->sortBy(p|$p.name)->sortBy(p|$p.age)->project(~[name: p|$p.name])",
        "g::Person.all()->distinct()->sortByReversed(p|$p.name)->take(3)->project(~[name: p|$p.name])",
    })
    void eachDifferentObjectInTheOrderOfAColumn(String query) {
        Plan plan = Plan.of(lowerer(), rows("|" + query));
        assertNotNull(plan, query);
        // their columns are listed over them as a table of their own, in whose select the order is
        Plan.Rows once = assertInstanceOf(Plan.Rows.class, plan.steps.get(0), query);
        assertFalse(once.ordered, query);
        List<Class<?>> under = steps(once.plan);
        assertEquals(Plan.Read.class, under.get(0), query);
        assertTrue(under.indexOf(Plan.OrderBy.class) > under.indexOf(Plan.Distinct.class), query);
        assertTrue(under.indexOf(Plan.Distinct.class) > 0, query);
    }

    @ParameterizedTest
    @DisplayName("a condition on objects in an order and cut, and a path read off them, is over a table of their own")
    @ValueSource(strings = {
        "g::Person.all()->sortBy(p|$p.name)->take(2)->filter(p|$p.age > 30)->project(~[name: p|$p.name])",
        "g::Person.all()->sortBy(p|$p.name)->take(2)->filter(p|$p.firm.name == 'x')->project(~[name: p|$p.name])",
        "g::Person.all()->sortBy(p|$p.name)->limit(3).firm.name",
        "g::Person.all()->sortBy(p|$p.name)->drop(3).addresses.street",
        "g::Person.all()->sortBy(p|$p.name)->slice(1, 4).firm.name",
        "g::Person.all()->filter(p|$p.age > 3)->sortBy(p|$p.name)->limit(3).addresses->project(~[s: x|$x.street])",
        "g::Person.all()->sortBy(p|$p.name)->limit(3).addresses->sortBy(x|$x.street).street",
        // in an order and not cut: the join's left side is their select all the same
        "g::Person.all()->sortBy(p|$p.name)->limit(3)->sortBy(p|$p.age).firm.name",
    })
    void aConditionOrAPathOverObjectsInAnOrder(String query) {
        Plan plan = Plan.of(lowerer(), rows("|" + query));
        assertNotNull(plan, query);
        Plan.Rows sorted = assertInstanceOf(Plan.Rows.class, plan.steps.get(0), query);
        // the order those objects are in stays in their select: nothing over it is in an order it decides
        assertFalse(sorted.ordered, query);
        assertTrue(steps(sorted.plan).contains(Plan.OrderBy.class), query);
        List<Class<?>> over = steps(plan);
        assertTrue(over.contains(Plan.Filter.class) || over.contains(Plan.Join.class), query);
    }

    @ParameterizedTest
    @DisplayName("objects inside a value, in the order of a value of the row around them and cut: a plan reads the "
            + "key of that row. The fold rules read a sort's key by its name alone, of the objects' own table where "
            + "that has a column of the name, so the two roads differ on these, and the comparison says so")
    @ValueSource(strings = {
        "g::Firm.all()->project(~[n: f|$f.name, x: f|$f.people->sortBy(p|$f.name)->take(2)->exists(p|$p.age > 3)])",
        "g::Firm.all()->project(~[n: f|$f.name, x: f|$f.people->sortBy(p|$p.name + $f.name)->take(2)"
                + "->exists(p|$p.age > 3)])",
        "g::Firm.all()->filter(f|$f.people->sortBy(p|$f.id)->drop(1)->exists(p|$p.age > 3))"
                + "->project(~[n: f|$f.name])",
    })
    void inTheOrderOfAValueOfTheRowAroundThem(String query) {
        IllegalStateException differ = assertThrows(IllegalStateException.class, () -> rows("|" + query), query);
        String said = differ.getMessage();
        assertTrue(said.startsWith("a statement's plan and the fold rules do not write it alike"), said);
        int folded = said.indexOf("by the folds:");
        // the firm is the statement's first table: the plan's key is its column, the fold rules' the person's
        assertTrue(said.substring(0, folded).contains("Column[table=t0, name="), said);
        assertFalse(said.substring(folded).contains("Column[table=t0, name="), said);
    }

    @ParameterizedTest
    @DisplayName("what else is said of objects in the order of a value of theirs is the fold rules' to write")
    @ValueSource(strings = {
        "g::Person.all()->sortBy(p|$p.name)->project(~[name: p|$p.name])->sort(~name->ascending())",
        "g::Person.all()->sortBy(p|$p.name)->project(~[name: p|$p.name])->distinct()",
        // each different object shows no value worked out of it: where the order goes is the fold rules' to say
        "g::Person.all()->distinct()->sortBy(p|$p.name->toLower())->project(~[name: p|$p.name])",
        "g::Person.all()->sortBy(p|$p.name)->sortBy(p|$p.firm.name->toOne())->distinct()->project(~[name: p|$p.name])",
        // one value of a list in an order reads the list in it
        "g::Firm.all()->project(~[n: f|$f.people->sortBy(p|$p.name)->map(p|$p.name)->joinStrings(',')])",
        // a join of columns listed of them
        "g::Person.all()->sortBy(p|$p.name)->project(~[name: p|$p.name])"
                + "->join(g::Firm.all()->project(~[firm: f|$f.name]), JoinKind.INNER, {l, r|$l.name == $r.firm})",
    })
    void inAnOrderAndWhatIsLeft(String query) {
        assertNull(Plan.of(lowerer(), rows("|" + query)), query);
    }
}
