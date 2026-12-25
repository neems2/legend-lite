// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import com.legend.exec.Sessions;
import com.legend.testbackend.Fixture;
import com.legend.testing.LaneFloor;
import com.legend.testing.Lean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A property a Pure set writes several lines for, each to a set of its own: its objects are the lines' put together, in
 * the order written. Each answer says where it comes from: "engine" is legend-engine 4.145.0's own answer to the same
 * fetch over the documents, "row" a difference from it that the register holds, "rule" what the lines put together give
 * where legend-engine answers nothing.
 */
@org.junit.jupiter.api.extension.ExtendWith(LaneFloor.class)
class ModelToModelSeveralLinesTest {
    private static final String CLASSES = """
            ###Pure
            Class s::F { id: Integer[1]; name: String[1]; emps: s::E[*]; one: s::E[0..1]; }
            Class s::E { eid: Integer[1]; full: String[1]; age: Integer[1]; }
            Class t::R { name: String[1]; kids: t::K[*]; both: t::B[*]; one: t::K[0..1]; up: t::K[0..1]; solo: t::K[*]; part: t::K[*];
              n() { $this.kids->size() }: Integer[1]; }
            Class t::K { n: String[1]; m: String[0..1]; age: Integer[0..1]; g: t::G[*]; }
            Class t::G { t: String[1]; }
            Class t::B { n: String[1]; m: String[0..1]; }
            """;
    private static final String SETS = """
              *t::R[r]: Pure { ~src s::F name: $src.name, kids[k1]: $src.emps, kids[k2]: $src, both: $src.emps,
                one[k1]: $src.one, one[k2]: $src, up[k1]: $src.one, solo[k2]: $src, part[k1]: $src.emps, part[k4]: $src }
              *t::K: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(k1,k2) }
              t::K[k1]: Pure { ~src s::E n: $src.full, age: $src.age, g[g1]: $src, g[g2]: $src }
              t::K[k2]: Pure { ~src s::F n: $src.name, m: 'k2', g[g2]: $src.emps }
              t::K[k4]: Pure { ~src s::F n: $src.name + '4' }
              *t::B: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(b1,b3) }
              t::B[b1]: Pure { ~src s::E n: $src.full }
              t::B[b3]: Pure { ~src s::E n: $src.full + '3', m: 'k3' }
              *t::G: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(g1,g2) }
              t::G[g1]: Pure { ~src s::E t: 'one ' + $src.full }
              t::G[g2]: Pure { ~src s::E t: 'two ' + $src.full }
            """;
    private static final String OVER_JSON = CLASSES + "###Relational\nDatabase t::DB ( )\n###Mapping\nMapping t::M (\n" + SETS + """
            )
            ###Connection
            RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Connection
            JsonModelConnection t::J { class: s::F; url: 'data:application/json,[{"id":1,"name":"F","emps":[{"eid":1,"full":"x","age":20},{"eid":2,"full":"y","age":40}],"one":{"eid":3,"full":"o","age":50}},{"id":2,"name":"G","emps":[]}]'; }
            ###Runtime
            Runtime t::RT { mappings: [t::M]; connections: [ t::DB: [ d: t::C ], ModelStore: [ j: t::J ] ]; }
            """;
    private static final String OVER_TABLES = CLASSES + """
            ###Relational
            Database t::DB (
              Table F (ID INTEGER PRIMARY KEY, NAME VARCHAR(20) NOT NULL, ONEID INTEGER)
              Table E (EID INTEGER PRIMARY KEY, FID INTEGER, FULLN VARCHAR(20) NOT NULL, AGE INTEGER NOT NULL)
              Join FE (F.ID = E.FID) Join F1 (F.ONEID = E.EID) )
            ###Mapping
            Mapping t::M (
            """ + SETS + """
              *s::F: Relational { ~mainTable [t::DB]F id: [t::DB]F.ID, name: [t::DB]F.NAME, emps: [t::DB]@FE, one: [t::DB]@F1 }
              *s::E: Relational { ~mainTable [t::DB]E eid: [t::DB]E.EID, full: [t::DB]E.FULLN, age: [t::DB]E.AGE }
            )
            ###Connection
            RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime t::RT { mappings: [t::M]; connections: [ t::DB: [ c: t::C ] ]; }
            """;
    private static final Map<String, List<List<String>>> ROWS = Map.of(
            "F", List.of(List.of("1", "F", "3"), Arrays.asList("2", "G", null)),
            "E", List.of(List.of("1", "1", "x", "20"), List.of("2", "1", "y", "40"), Arrays.asList("3", null, "o", "50")));

    private static String overJson(String query) {
        try (Sessions.Session session = LaneFloor.backend().openSession()) {
            return Lean.run(OVER_JSON, query, "t::RT", session).rows().toString();
        }
    }

    private static String overTables(String query) {
        try (Sessions.Session session = LaneFloor.backend().openSession()) {
            try (Fixture tables = Fixture.on(session)) {
                tables.seed(com.legend.Compiler.parseModel(OVER_TABLES).elements(), ROWS);
            }
            return Lean.run(OVER_TABLES, query, "t::RT", session).rows().toString();
        }
    }

    /** Where the source's records are: the answer is the same. */
    enum Held {
        IN_DOCUMENTS, IN_TABLES;

        String rows(String query) {
            return this == IN_DOCUMENTS ? overJson(query) : overTables(query);
        }

        String fetch(String over, String tree) {
            return rows("t::R.all()" + over + "->graphFetch(#{t::R{" + tree + "}}#)->serialize(#{t::R{" + tree + "}}#)");
        }

        String kept(String filter) {
            return fetch("->filter(r|" + filter + ")", "name");
        }
    }

    /** engine. */
    @ParameterizedTest
    @EnumSource
    void thePropertysObjectsAreItsLinesTogether(Held held) {
        assertEquals("[[{\"name\":\"F\",\"kids\":[{\"n\":\"x\",\"m\":null},{\"n\":\"y\",\"m\":null},{\"n\":\"F\",\"m\":\"k2\"}]}], "
                + "[{\"name\":\"G\",\"kids\":[{\"n\":\"G\",\"m\":\"k2\"}]}]]", held.fetch("", "name,kids{n,m}"));
        assertEquals("[[{\"name\":\"F\",\"kids\":[{\"n\":\"x\",\"g\":[{\"t\":\"one x\"},{\"t\":\"two x\"}]},{\"n\":\"y\",\"g\":[{\"t\":\"one y\"},"
                + "{\"t\":\"two y\"}]},{\"n\":\"F\",\"g\":[{\"t\":\"two x\"},{\"t\":\"two y\"}]}]}], "
                + "[{\"name\":\"G\",\"kids\":[{\"n\":\"G\",\"g\":[]}]}]]", held.fetch("", "name,kids{n,g{t}}"));
    }

    /** engine: an object given to a union each of whose members can take it is an object of each. */
    @ParameterizedTest
    @EnumSource
    void anObjectGivenToAUnionIsOneOfEachMember(Held held) {
        assertEquals("[[{\"name\":\"F\",\"both\":[{\"n\":\"x\",\"m\":null},{\"n\":\"y\",\"m\":null},{\"n\":\"x3\",\"m\":\"k3\"},"
                + "{\"n\":\"y3\",\"m\":\"k3\"}]}], [{\"name\":\"G\",\"both\":[]}]]", held.fetch("", "name,both{n,m}"));
    }

    /** engine: a line to one member of the root's union gives that member's object alone, and a line to a set the root does not
     *  put together (k4) gives nothing. */
    @ParameterizedTest
    @EnumSource
    void onlyLinesToSetsTheRootPutsTogetherCount(Held held) {
        assertEquals("[[{\"up\":{\"n\":\"o\",\"age\":50}}], [{\"up\":null}]]", held.fetch("", "up{n,age}"));
        assertEquals("[[{\"solo\":[{\"n\":\"F\"}]}], [{\"solo\":[{\"n\":\"G\"}]}]]", held.fetch("", "solo{n}"));
        assertEquals("[[{\"part\":[{\"n\":\"x\"},{\"n\":\"y\"}]}], [{\"part\":[]}]]", held.fetch("", "part{n}"));
    }

    /** engine. */
    @ParameterizedTest
    @EnumSource
    void aFilterAsksEveryLine(Held held) {
        assertEquals("[[{\"name\":\"F\"}]]", held.kept("$r.kids->exists(k|$k.n == 'y')"));
        assertEquals("[[{\"name\":\"G\"}]]", held.kept("$r.kids->size() == 1"));
        assertEquals("[[{\"name\":\"G\"}]]", held.kept("$r.kids.n->contains('G')"));
        assertEquals("[[{\"name\":\"F\"}]]", held.kept("$r.both->exists(k|$k.n == 'x3')"));
        assertEquals("[[{\"name\":\"G\"}]]", held.kept("$r.both->isEmpty()"));
    }

    /** row: legend-engine counts none in a derived property, and counts them all in a filter. */
    @ParameterizedTest
    @EnumSource
    void aDerivedPropertyCountsEveryLine(Held held) {
        assertEquals("[[{\"name\":\"F\",\"n()\":3}], [{\"name\":\"G\",\"n()\":1}]]", held.fetch("", "name,n"));
    }

    /** rule: legend-engine answers these in a graph fetch alone. */
    @ParameterizedTest
    @EnumSource
    void anAggregateIsOverEveryLine(Held held) {
        assertEquals("[[F, 3, 40], [G, 1, null]]", held.rows("t::R.all()->project(~[name: r|$r.name, c: r|$r.kids->size(), a: r|$r.kids.age->max()])->sort(~name->ascending())"));
        assertEquals("[[F, 60], [G, null]]", held.rows("t::R.all()->groupBy([r|$r.name], [agg(r|$r.kids.age, y|$y->sum())], ['name','a'])->sort('name')"));
    }

    /** engine: it refuses the mapping too, a plain value having no set to name. */
    @Test
    void severalLinesForAPlainPropertyAreRefused() {
        String model = OVER_JSON.replace("name: $src.name, kids[k1]", "name: $src.name, names: $src.name, names: $src.emps.full, kids[k1]")
                .replace("Class t::R { name: String[1];", "Class t::R { name: String[1]; names: String[*];");
        RuntimeException refusal = assertThrows(RuntimeException.class, () -> {
            try (Sessions.Session session = LaneFloor.backend().openSession()) {
                Lean.run(model, "t::R.all()->graphFetch(#{t::R{names}}#)->serialize(#{t::R{names}}#)", "t::RT", session);
            }
        });
        assertTrue(String.valueOf(refusal.getMessage()).contains("names"), refusal.getMessage());
    }

    /** A property of one object two lines give: legend-engine answers where one of them gives one, and raises where both do. */
    @Test
    void severalLinesForOneObjectAreRefusedByName() {
        refused("t::R.all()->graphFetch(#{t::R{one{n}}}#)->serialize(#{t::R{one{n}}}#)");
        refused("t::R.all()->project(~[k: r|$r.kids.n])");
        refused("t::R.all().kids->graphFetch(#{t::K{n}}#)->serialize(#{t::K{n}}#)");
    }

    private static void refused(String query) {
        RuntimeException refusal = assertThrows(RuntimeException.class, () -> overJson(query));
        assertTrue(refusal instanceof com.legend.error.NotImplementedException, String.valueOf(refusal));
        assertTrue(refusal.getMessage().contains("lines") || refusal.getMessage().contains("several sets put together"), refusal.getMessage());
    }
}
