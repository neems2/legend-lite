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
 * A class whose object is put together from several sources' objects, by a merge of sets mapped in Pure. Each answer
 * says where it comes from: "engine" is legend-engine 4.145.0's own answer to the same fetch, "row" a difference from it
 * that the register holds, "rule" what the merged object being an object like any other gives, where legend-engine
 * answers nothing.
 */
@org.junit.jupiter.api.extension.ExtendWith(LaneFloor.class)
class ModelToModelMergeTest {
    private static final String CLASSES = """
            ###Pure
            Class s::A { id: Integer[1]; first: String[1]; addr: s::Ad[0..1]; kids: s::Kid[*]; }
            Class s::B { id: Integer[1]; last: String[0..1]; addr: s::Bd[0..1]; }
            Class s::C { id: Integer[1]; age: Integer[1]; }
            Class s::Ad { id: Integer[1]; street: String[0..1]; }
            Class s::Bd { id: Integer[1]; post: String[0..1]; }
            Class s::Kid { t: String[1]; }
            Class t::P { first: String[0..1]; last: String[0..1]; age: Integer[0..1]; addr: t::Ad[0..1]; kids: t::Kid[*];
              full() { $this.first->toOne() + ' ' + $this.last->toOne() }: String[1]; }
            Class t::Ad { street: String[0..1]; post: String[0..1]; }
            Class t::Kid { t: String[1]; }
            Class t::F { n: Integer[1]; boss: t::P[0..1]; }
            Class t::Co { ceo: t::P[0..1]; }
            Class u::Q { full: String[1]; street: String[0..1]; }
            """;
    private static final String SETS = """
              *t::P: Operation { meta::pure::router::operations::merge_OperationSetImplementation_1__SetImplementation_MANY_([p1,p2,p3],
                {a:s::A[1],b:s::B[1],c:s::C[1]| $a.id == $b.id && $a.id == $c.id}) }
              t::P[p1]: Pure { ~src s::A first: $src.first, addr[a1]: $src.addr, kids: $src.kids }
              t::P[p2]: Pure { ~src s::B last: $src.last, addr[a2]: $src.addr }
              t::P[p3]: Pure { ~src s::C age: $src.age }
              *t::Ad: Operation { meta::pure::router::operations::merge_OperationSetImplementation_1__SetImplementation_MANY_([a1,a2],
                {a:s::Ad[1],b:s::Bd[1]| $a.id == $b.id}) }
              t::Ad[a1]: Pure { ~src s::Ad street: $src.street }
              t::Ad[a2]: Pure { ~src s::Bd post: $src.post }
              *t::Kid: Pure { ~src s::Kid t: $src.t }
              *t::F: Pure { ~src s::A n: $src.id, boss[p1]: $src }
              *t::Co: Operation { meta::pure::router::operations::merge_OperationSetImplementation_1__SetImplementation_MANY_([c1,c2,c3],
                {a:s::A[1],b:s::B[1],c:s::C[1]| $a.id == $b.id && $a.id == $c.id}) }
              t::Co[c1]: Pure { ~src s::A ceo[p1]: $src }
              t::Co[c2]: Pure { ~src s::B ceo[p2]: $src }
              t::Co[c3]: Pure { ~src s::C ceo[p3]: $src }
            """;
    private static final String CHAIN = """
            ###Mapping
            Mapping t::Over ( *u::Q: Pure { ~src t::P full: $src.first->toOne() + '-' + $src.last->toOne(), street: $src.addr.street } )
            ###Connection
            ModelChainConnection t::Chain { mappings: [ t::M ]; }
            """;
    private static final String OVER_JSON = CLASSES + "###Relational\nDatabase t::DB ( )\n###Mapping\nMapping t::M (\n" + SETS + ")\n" + CHAIN + """
            ###Connection
            RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Connection
            JsonModelConnection t::JA { class: s::A; url: 'data:application/json,%s'; }
            ###Connection
            JsonModelConnection t::JB { class: s::B; url: 'data:application/json,%s'; }
            ###Connection
            JsonModelConnection t::JC { class: s::C; url: 'data:application/json,%s'; }
            ###Runtime
            Runtime t::R { mappings: [t::M]; connections: [ t::DB: [ d: t::C ], ModelStore: [ a: t::JA, b: t::JB, c: t::JC ] ]; }
            Runtime t::ROver { mappings: [t::Over]; connections: [ t::DB: [ d: t::C ], ModelStore: [ m: t::Chain, a: t::JA, b: t::JB, c: t::JC ] ]; }
            """;
    private static final String OVER_TABLES = CLASSES + """
            ###Relational
            Database t::DB (
              Table A (ID INTEGER PRIMARY KEY, FIRST VARCHAR(9) NOT NULL, AD INTEGER)
              Table B (ID INTEGER PRIMARY KEY, LAST VARCHAR(9), BD INTEGER)
              Table C (ID INTEGER PRIMARY KEY, AGE INTEGER NOT NULL)
              Table AD (ID INTEGER PRIMARY KEY, STREET VARCHAR(9))
              Table BD (ID INTEGER PRIMARY KEY, POST VARCHAR(9))
              Table K (ID INTEGER PRIMARY KEY, AID INTEGER, T VARCHAR(9) NOT NULL)
              Join AA (A.AD = AD.ID) Join BB (B.BD = BD.ID) Join AK (A.ID = K.AID) )
            ###Mapping
            Mapping t::M (
            """ + SETS + """
              *s::A: Relational { ~mainTable [t::DB]A id: [t::DB]A.ID, first: [t::DB]A.FIRST, addr: [t::DB]@AA, kids: [t::DB]@AK }
              *s::B: Relational { ~mainTable [t::DB]B id: [t::DB]B.ID, last: [t::DB]B.LAST, addr: [t::DB]@BB }
              *s::C: Relational { ~mainTable [t::DB]C id: [t::DB]C.ID, age: [t::DB]C.AGE }
              *s::Ad: Relational { ~mainTable [t::DB]AD id: [t::DB]AD.ID, street: [t::DB]AD.STREET }
              *s::Bd: Relational { ~mainTable [t::DB]BD id: [t::DB]BD.ID, post: [t::DB]BD.POST }
              *s::Kid: Relational { ~mainTable [t::DB]K t: [t::DB]K.T }
            )
            """ + CHAIN + """
            ###Connection
            RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime t::R { mappings: [t::M]; connections: [ t::DB: [ c: t::C ] ]; }
            Runtime t::ROver { mappings: [t::Over]; connections: [ ModelStore: [ m: t::Chain ], t::DB: [ c: t::C ] ]; }
            """;

    private static final String ONE_A = "[{\"id\":1,\"first\":\"a\"}]";
    private static final String ONE_B = "[{\"id\":1,\"last\":\"b\"}]";
    private static final String ONE_C = "[{\"id\":1,\"age\":10}]";

    /** Two people, the second source's the other way round, only the first's address in both. */
    private static final String TWO = OVER_JSON.formatted(
            "[{\"id\":1,\"first\":\"a\",\"addr\":{\"id\":5,\"street\":\"s\"},\"kids\":[{\"t\":\"k1\"},{\"t\":\"k2\"}]},{\"id\":2,\"first\":\"aa\"}]",
            "[{\"id\":2,\"last\":\"bb\"},{\"id\":1,\"last\":\"b\",\"addr\":{\"id\":5,\"post\":\"p\"}}]",
            "[{\"id\":1,\"age\":10},{\"id\":2,\"age\":20}]");
    private static final Map<String, List<List<String>>> TWO_IN_TABLES = Map.of(
            "AD", List.of(List.of("5", "s")), "BD", List.of(List.of("5", "p")),
            "A", List.of(List.of("1", "a", "5"), Arrays.asList("2", "aa", null)),
            "B", List.of(Arrays.asList("2", "bb", null), List.of("1", "b", "5")),
            "C", List.of(List.of("1", "10"), List.of("2", "20")),
            "K", List.of(List.of("1", "1", "k1"), List.of("2", "1", "k2")));

    private static String rows(String model, String query, String runtime) {
        try (Sessions.Session session = LaneFloor.backend().openSession()) {
            return Lean.run(model, query, runtime, session).rows().toString();
        }
    }

    private static String inTables(String query, String runtime) {
        try (Sessions.Session session = LaneFloor.backend().openSession()) {
            try (Fixture tables = Fixture.on(session)) {
                tables.seed(com.legend.Compiler.parseModel(OVER_TABLES).elements(), TWO_IN_TABLES);
            }
            return Lean.run(OVER_TABLES, query, runtime, session).rows().toString();
        }
    }

    private static String fetch(String cls, String tree) {
        return cls + ".all()->graphFetch(#{" + cls + "{" + tree + "}}#)->serialize(#{" + cls + "{" + tree + "}}#)";
    }

    private static String merged(String a, String b, String c, String tree) {
        return rows(OVER_JSON.formatted(a, b, c), fetch("t::P", tree), "t::R");
    }

    private static void raises(String a, String b, String c, String tree) {
        String model = OVER_JSON.formatted(a, b, c);
        RuntimeException raised = assertThrows(RuntimeException.class, () -> rows(model, fetch("t::P", tree), "t::R"));
        assertTrue(String.valueOf(raised.getMessage()).contains("multiplicity [1]"), raised.getMessage());
    }

    /** Where the sources' records are: the answer is the same. */
    enum Held {
        IN_DOCUMENTS, IN_TABLES;

        String rows(String query, String runtime) {
            return this == IN_DOCUMENTS ? ModelToModelMergeTest.rows(TWO, query, runtime) : inTables(query, runtime);
        }
    }

    /** engine. */
    @Test
    void aRecordOfEachSourceIsOneObject() {
        assertEquals("[[{\"first\":\"a\",\"last\":\"b\",\"age\":10}]]", merged(ONE_A, ONE_B, ONE_C, "first,last,age"));
        assertEquals("[[{\"last\":\"b\"}]]", merged(ONE_A, ONE_B, ONE_C, "last"));
    }

    /** engine: the sets a property of the merged object names are merged too. */
    @Test
    void aPropertysObjectsAreMergedToo() {
        String a = "[{\"id\":1,\"first\":\"a\",\"addr\":{\"id\":5,\"street\":\"s\"},\"kids\":[{\"t\":\"k1\"},{\"t\":\"k2\"}]}]";
        String b = "[{\"id\":1,\"last\":\"b\",\"addr\":{\"id\":5,\"post\":\"p\"}}]";
        assertEquals("[[{\"last\":\"b\",\"addr\":{\"street\":\"s\",\"post\":\"p\"}}]]", merged(a, b, ONE_C, "last,addr{street,post}"));
        assertEquals("[[{\"last\":\"b\",\"kids\":[{\"t\":\"k1\"},{\"t\":\"k2\"}]}]]", merged(a, b, ONE_C, "last,kids{t}"));
    }

    /** engine ({@code testMergeNonRoot}): each source's own object, handed on, is merged with the others'. */
    @ParameterizedTest
    @EnumSource
    void theSourcesThemselvesAreMergedToo(Held held) {
        assertEquals("[[{\"ceo\":{\"first\":\"a\",\"last\":\"b\",\"age\":10}}], [{\"ceo\":{\"first\":\"aa\",\"last\":\"bb\",\"age\":20}}]]",
                held.rows(fetch("t::Co", "ceo{first,last,age}"), "t::R"));
    }

    /** legend-engine fails on it with a ClassCastException. */
    @Test
    void aCheckedFetchOfAMergeIsRefusedByName() {
        RuntimeException refusal = assertThrows(RuntimeException.class, () -> rows(OVER_JSON.formatted(ONE_A, ONE_B, ONE_C),
                fetch("t::P", "first").replace("graphFetch(", "graphFetchChecked("), "t::R"));
        assertTrue(String.valueOf(refusal.getMessage()).contains("the source a merged object is made from"), refusal.getMessage());
    }

    /** rule: an object no source holds is none. legend-engine fails on it with a NullPointerException. */
    @Test
    void anObjectNoSourceHoldsIsNone() {
        assertEquals("[[{\"first\":\"a\",\"addr\":null}]]", merged(ONE_A, ONE_B, ONE_C, "first,addr{street,post}"));
    }

    /** row: legend-engine makes one object, of the first record of each source, and raises where those two do not match. */
    @ParameterizedTest
    @EnumSource
    void eachRecordOfTheFirstSourceIsAnObject(Held held) {
        assertEquals("[[{\"first\":\"a\",\"last\":\"b\",\"age\":10}], [{\"first\":\"aa\",\"last\":\"bb\",\"age\":20}]]", held.rows(fetch("t::P", "first,last,age"), "t::R"));
    }

    /** row: legend-engine makes the first object alone, and fails where a source is empty. */
    @Test
    void aRecordMayBeOfSeveralObjects() {
        assertEquals("[[{\"first\":\"a\",\"last\":\"b\",\"age\":10}], [{\"first\":\"aa\",\"last\":\"b\",\"age\":10}]]",
                merged("[{\"id\":1,\"first\":\"a\"},{\"id\":1,\"first\":\"aa\"}]", ONE_B, ONE_C, "first,last,age"));
        assertEquals("[]", merged("[]", ONE_B, ONE_C, "first,last"));
    }

    /** engine: a source with no record of the object's is an error, whether it is empty or its records are others'. */
    @Test
    void aSourceWithNoRecordOfTheObjectsRaises() {
        raises(ONE_A, "[{\"id\":2,\"last\":\"b\"}]", ONE_C, "first,last");
        raises(ONE_A, "[]", ONE_C, "last");
        raises("[{\"id\":1,\"first\":\"a\",\"addr\":{\"id\":5,\"street\":\"s\"}}]",
                "[{\"id\":1,\"last\":\"b\",\"addr\":{\"id\":6,\"post\":\"p\"}}]", ONE_C, "addr{street,post}");
        raises("[{\"id\":1,\"first\":\"a\",\"addr\":{\"id\":5,\"street\":\"s\"}}]", ONE_B, ONE_C, "addr{street,post}");
        raises(ONE_A, "[{\"id\":1,\"last\":\"b\",\"addr\":{\"id\":6,\"post\":\"p\"}}]", ONE_C, "addr{street,post}");
    }

    /** row: legend-engine raises whatever is read. A source nothing is read of is not read. */
    @Test
    void aSourceNothingIsReadOfIsNotRead() {
        assertEquals("[[{\"first\":\"a\"}]]", merged(ONE_A, "[{\"id\":2,\"last\":\"b\"}]", ONE_C, "first"));
    }

    /** row: legend-engine takes the first record and says nothing of the second. */
    @Test
    void aSourceWithTwoRecordsOfTheObjectsRaises() {
        raises(ONE_A, "[{\"id\":1,\"last\":\"b\"},{\"id\":1,\"last\":\"bb\"}]", ONE_C, "first,last");
    }

    /** engine: it refuses the mapping too. */
    @Test
    void aPropertyTwoOfTheSetsMapIsRefused() {
        String model = OVER_JSON.formatted(ONE_A, ONE_B, ONE_C).replace("last: $src.last,", "last: $src.last, first: $src.last,");
        RuntimeException refusal = assertThrows(RuntimeException.class, () -> rows(model, fetch("t::P", "first"), "t::R"));
        assertTrue(String.valueOf(refusal.getMessage()).contains("several of its sets map property first"), refusal.getMessage());
    }

    /** rule: legend-engine answers a merge in a graph fetch over documents alone. */
    @ParameterizedTest
    @EnumSource
    void aMergedObjectIsAnObjectLikeAnyOther(Held held) {
        assertEquals("[[aa, bb, 20, null], [a, b, 10, s]]", held.rows("t::P.all()->project(~[f: p|$p.first, l: p|$p.last, a: p|$p.age, s: p|$p.addr.street])->sort(~a->descending())",
                "t::R"));
        assertEquals("[[{\"first\":\"aa\"}]]", held.rows("t::P.all()->filter(p|($p.last == 'bb') && ($p.age > 5))->graphFetch(#{t::P{first}}#)"
                + "->serialize(#{t::P{first}}#)", "t::R"));
        assertEquals("[[b]]", held.rows("t::P.all()->sortBy(p|$p.age->toOne())->limit(1)->project(~[l: p|$p.last])", "t::R"));
        assertEquals("[[b, 10], [bb, 20]]", held.rows("t::P.all()->groupBy([p|$p.last], [agg(p|$p.age, y|$y->sum())], ['l','a'])->sort('l')", "t::R"));
        assertEquals("[[2]]", held.rows("t::P.all()->size()", "t::R"));
        assertEquals("[[{\"full()\":\"a b\"}], [{\"full()\":\"aa bb\"}]]", held.rows(fetch("t::P", "full"), "t::R"));
    }

    /** engine: a line that names one of the merged sets gives that set's object. */
    @ParameterizedTest
    @EnumSource
    void aLineToOneOfTheSetsIsThatSetsObject(Held held) {
        assertEquals("[[{\"n\":1,\"boss\":{\"first\":\"a\",\"last\":null}}], [{\"n\":2,\"boss\":{\"first\":\"aa\",\"last\":null}}]]", held.rows(fetch("t::F", "n,boss{first,last}"), "t::R"));
    }

    /** rule: legend-engine cannot plan a mapping over a merge. */
    @ParameterizedTest
    @EnumSource
    void aMappingOverAMergeReadsTheMergedObject(Held held) {
        assertEquals("[[{\"full\":\"a-b\",\"street\":\"s\"}], [{\"full\":\"aa-bb\",\"street\":null}]]", held.rows(fetch("u::Q", "full,street"), "t::ROver"));
        assertEquals("[[a-b]]", held.rows("u::Q.all()->filter(q|$q.full == 'a-b')->project(~[f: q|$q.full])", "t::ROver"));
    }
}
