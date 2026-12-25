// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import com.legend.exec.Sessions;
import com.legend.testing.LaneFloor;
import com.legend.testing.Lean;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The class of a document's object is the one its {@code @type} names. Each answer says where it comes from: "engine" is
 * legend-engine 4.145.0's own answer to the same fetch, "row" a difference from it that the register holds, "rule" what
 * a test of an object's class means where legend-engine answers nothing.
 */
@org.junit.jupiter.api.extension.ExtendWith(LaneFloor.class)
class ModelToModelSubtypesTest {
    private static final String MODEL = """
            ###Pure
            Class s::Loc { id: Integer[1]; }
            Class s::Street extends s::Loc { street: String[0..1]; }
            Class s::Ave extends s::Street { trees: Integer[0..1]; }
            Class s::Bridge extends s::Loc { span: Integer[0..1]; }
            Class s::Other { x: Integer[1]; }
            Class s::W { w: Integer[1]; loc: s::Loc[0..1]; locs: s::Loc[*]; }
            Class t::T { id: Integer[1]; isStreet: Boolean[1]; kind: String[1]; street: String[0..1]; hard: String[0..1]; }
            Class t::W { w: Integer[1]; loc: t::T[0..1]; locs: t::T[*]; streets: t::S[*]; bridges: t::S[*]; nStreets: Integer[1]; }
            Class t::S { n: String[0..1]; }
            ###Relational
            Database t::DB ( )
            ###Mapping
            Mapping t::M (
              *t::T: Pure { ~src s::Loc id: $src.id, isStreet: $src->instanceOf(s::Street),
                kind: $src->match([a: s::Ave[1]|'ave ' + $a.trees->toOne()->toString(), s: s::Street[1]|'street ' + $s.street->toOne(), b: s::Bridge[1]|'bridge', l: s::Loc[1]|'loc']),
                street: if($src->instanceOf(s::Street), |$src->cast(@s::Street).street, |'no'), hard: $src->cast(@s::Street).street }
              *t::W: Pure { ~src s::W w: $src.w, loc: $src.loc, locs: $src.locs,
                streets[st]: $src.locs->filter(l|$l->instanceOf(s::Street))->cast(@s::Street),
                bridges[br]: $src.locs->map(l|$l->match([b: s::Bridge[1]|$b, a: Any[*]|[]])),
                nStreets: $src.locs->filter(l|$l->instanceOf(s::Street))->size() }
              *t::S[st]: Pure { ~src s::Street n: $src.street }
              t::S[br]: Pure { ~src s::Bridge n: $src.span->toOne()->toString() }
            )
            ###Connection
            RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Connection
            JsonModelConnection t::JL { class: s::Loc; url: 'data:application/json,%s'; }
            ###Connection
            JsonModelConnection t::JW { class: s::W; url: 'data:application/json,[{"w":1,"loc":{"id":3,"@type":"s::Street","street":"A"},"locs":[{"id":4,"@type":"Street","street":"B"},{"id":5,"@type":"s::Ave","street":"C","trees":7},{"id":6,"@type":"s::Bridge","span":9},{"id":1}]},{"w":2,"locs":[]}]'; }
            ###Runtime
            Runtime t::R { mappings: [t::M]; connections: [ t::DB: [ c: t::C ], ModelStore: [ l: t::JL, w: t::JW ] ]; }
            """;
    /** No type, the connection's class, a subclass by its path and by its name, a subclass's subclass, another subclass. */
    private static final String NAMED = "[{\"id\":1},{\"id\":2,\"@type\":\"s::Loc\"},{\"id\":3,\"@type\":\"s::Street\",\"street\":\"A\"},"
            + "{\"id\":4,\"@type\":\"Street\",\"street\":\"B\"},{\"id\":5,\"@type\":\"s::Ave\",\"street\":\"C\",\"trees\":7},"
            + "{\"id\":6,\"@type\":\"s::Bridge\",\"span\":9}]";

    private static String rows(String document, String query) {
        try (Sessions.Session session = LaneFloor.backend().openSession()) {
            return Lean.run(MODEL.formatted(document), query, "t::R", session).rows().toString();
        }
    }

    private static String fetch(String document, String cls, String over, String tree) {
        return rows(document, cls + ".all()" + over + "->graphFetch(#{" + cls + "{" + tree + "}}#)->serialize(#{" + cls + "{" + tree + "}}#)");
    }

    /** engine. */
    @Test
    void anObjectIsOfTheClassItsTypeNames() {
        assertEquals("[[{\"id\":1,\"isStreet\":false}], [{\"id\":2,\"isStreet\":false}], [{\"id\":3,\"isStreet\":true}], "
                + "[{\"id\":4,\"isStreet\":true}], [{\"id\":5,\"isStreet\":true}], [{\"id\":6,\"isStreet\":false}]]",
                fetch(NAMED, "t::T", "", "id,isStreet"));
        assertEquals("[[{\"id\":1,\"street\":\"no\"}], [{\"id\":2,\"street\":\"no\"}], [{\"id\":3,\"street\":\"A\"}], "
                + "[{\"id\":4,\"street\":\"B\"}], [{\"id\":5,\"street\":\"C\"}], [{\"id\":6,\"street\":\"no\"}]]",
                fetch(NAMED, "t::T", "", "id,street"));
        assertEquals("[[{\"kind\":\"loc\"}], [{\"kind\":\"loc\"}], [{\"kind\":\"street A\"}], [{\"kind\":\"street B\"}], [{\"kind\":\"ave 7\"}], "
                + "[{\"kind\":\"bridge\"}]]", fetch(NAMED, "t::T", "", "kind"));
    }

    /** engine: it raises too, with Java's words. */
    @Test
    void aCastToAClassTheObjectIsNotOfRaises() {
        RuntimeException raised = assertThrows(RuntimeException.class, () -> fetch(NAMED, "t::T", "", "hard"));
        assertTrue(String.valueOf(raised.getMessage()).contains("Cast exception"), raised.getMessage());
        assertEquals("[[{\"hard\":\"A\"}], [{\"hard\":\"B\"}], [{\"hard\":\"C\"}]]", fetch(NAMED, "t::T", "->filter(t|$t.isStreet)", "hard"));
    }

    /** engine: an object inside a record is told apart the same way. */
    @Test
    void anObjectInsideARecordIsOfTheClassItsTypeNames() {
        assertEquals("[[{\"w\":1,\"nStreets\":2,\"streets\":[{\"n\":\"B\"},{\"n\":\"C\"}]}], [{\"w\":2,\"nStreets\":0,\"streets\":[]}]]",
                fetch("[]", "t::W", "", "w,nStreets,streets{n}"));
        assertEquals("[[{\"w\":1,\"bridges\":[{\"n\":\"9\"}]}], [{\"w\":2,\"bridges\":[]}]]", fetch("[]", "t::W", "", "w,bridges{n}"));
    }

    /** rule: legend-engine's plan of a match beneath the root does not compile. */
    @Test
    void aMappedObjectInsideARecordTestsItsClass() {
        assertEquals("[[{\"w\":1,\"loc\":{\"id\":3,\"kind\":\"street A\",\"street\":\"A\"}}], [{\"w\":2,\"loc\":null}]]",
                fetch("[]", "t::W", "", "w,loc{id,kind,street}"));
        assertEquals("[[{\"locs\":[{\"id\":4,\"kind\":\"street B\"},{\"id\":5,\"kind\":\"ave 7\"},{\"id\":6,\"kind\":\"bridge\"},"
                + "{\"id\":1,\"kind\":\"loc\"}]}], [{\"locs\":[]}]]", fetch("[]", "t::W", "", "locs{id,kind}"));
    }

    /** rule: legend-engine refuses a filter on a property that casts, and answers no projection. */
    @Test
    void aTestOfAClassIsAValueLikeAnyOther() {
        assertEquals("[[3, street A, A], [4, street B, B], [5, ave 7, C]]", rows(NAMED, "t::T.all()->filter(t|$t.isStreet)"
                + "->project(~[id: t|$t.id, k: t|$t.kind, s: t|$t.street])->sort(~id->ascending())"));
        assertEquals("[[false, 3], [true, 3]]", rows(NAMED, "t::T.all()->groupBy([t|$t.isStreet], [agg(t|$t.id, y|$y->size())], ['s','n'])->sort('s')"));
        assertEquals("[[{\"w\":1}]]", fetch("[]", "t::W", "->filter(t|$t.locs->exists(l|$l.isStreet))", "w"));
        assertEquals("[[1, B], [1, C], [2, null]]", rows("[]", "t::W.all()->project(~[w: t|$t.w, k: t|$t.streets.n])->sort([ascending(~w), ascending(~k)])"));
    }

    /** row: legend-engine fails on it, whatever is read. */
    @Test
    void aTypeThatIsNullIsTheConnectionsClass() {
        assertEquals("[[{\"isStreet\":false,\"kind\":\"loc\"}]]", fetch("[{\"id\":9,\"@type\":null}]", "t::T", "", "isStreet,kind"));
    }

    /** row: legend-engine reads the connection's class, and says nothing. */
    @Test
    void aTypeThatNamesNoClassOfTheConnectionsRaises() {
        for (String named : new String[] {"s::Nothing", "s::Other"}) {
            RuntimeException raised = assertThrows(RuntimeException.class,
                    () -> fetch("[{\"id\":7,\"@type\":\"" + named + "\"}]", "t::T", "", "isStreet"));
            assertTrue(String.valueOf(raised.getMessage()).contains("cannot be cast to Loc"), raised.getMessage());
        }
    }

    private static final String VEHICLES = """
            ###Pure
            Class s::V { rs: s::RV[*]; }
            Class s::RV { w: Integer[1]; }
            Class s::Car extends s::RV { engine: Boolean[1]; }
            Class s::Moto extends s::RV { type: String[0..1]; }
            Class t::V { vs: t::RV[*]; first: t::RV[0..1]; }
            Class t::RV { s: String[0..1]; }
            Class t::Car extends t::RV { engine: Boolean[0..1]; }
            Class t::Moto extends t::RV { type: String[0..1]; }
            ###Relational
            Database t::DB ( )
            ###Mapping
            Mapping t::M (
              *t::RV: Operation { meta::pure::router::operations::inheritance_OperationSetImplementation_1__SetImplementation_MANY_() }
              *t::V: Pure { ~src s::V vs[car]: $src.rs->map(v|$v->match([c: s::Car[1]|$c, a: Any[*]|[]])), vs[moto]: $src.rs->map(v|$v->match([c: s::Moto[1]|$c, a: Any[*]|[]])) }
              *t::Car[car]: Pure { ~src s::Car s: 'c', engine: $src.engine }
              *t::Moto[moto]: Pure { ~src s::Moto s: 'm', type: $src.type }
            )
            ###Connection
            RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            JsonModelConnection t::J { class: s::V; url: 'data:application/json,[{"rs":[{"w":2,"type":"sp","@type":"Moto"},{"w":4,"engine":true,"@type":"Car"}]},{}]'; }
            ###Runtime
            Runtime t::R { mappings: [ t::M ]; connections: [ t::DB: [ c: t::C ], ModelStore: [ j: t::J ] ]; }
            """;

    /** engine, but the last two, which it fails on: each time a property is asked is a list of its own, of the objects
     *  of the subtype asked for, and those under one key follow each other. */
    @Test
    void aPropertyAskedForAsASubtypesHoldsThatSubtypesObjects() {
        for (var asked : java.util.Map.of(
                "vs->subType(@t::Car){engine}", "{\"vs\":[{\"engine\":true}]}], [{\"vs\":[]}",
                "vs->subType(@t::Car){engine},vs->subType(@t::Moto){type}", "{\"vs\":[{\"engine\":true},{\"type\":\"sp\"}]}], [{\"vs\":[]}",
                "vs{s},vs->subType(@t::Car){engine}", "{\"vs\":[{\"s\":\"c\"},{\"s\":\"m\"},{\"engine\":true}]}], [{\"vs\":[]}",
                "'a': vs->subType(@t::Car){engine},'b': vs->subType(@t::Moto){type}",
                "{\"a\":[{\"engine\":true}],\"b\":[{\"type\":\"sp\"}]}], [{\"a\":[],\"b\":[]}",
                "'a': vs{s},'b': vs->subType(@t::Moto){type}",
                "{\"a\":[{\"s\":\"c\"},{\"s\":\"m\"}],\"b\":[{\"type\":\"sp\"}]}], [{\"a\":[],\"b\":[]}").entrySet()) {
            String tree = "#{t::V{" + asked.getKey() + "}}#";
            try (Sessions.Session session = LaneFloor.backend().openSession()) {
                assertEquals("[[" + asked.getValue() + "]]", Lean.run(VEHICLES, "t::V.all()->graphFetch(" + tree + ")->serialize("
                        + tree + ")", "t::R", session).rows().toString(), asked.getKey());
            }
        }
    }

    /** What {@code t::W}'s {@code v}, mapped to {@code line}, is of the documents' first object. */
    private static String v(String line) {
        String model = MODEL.formatted("[]").replace("nStreets: Integer[1]; }", "nStreets: Integer[1]; v: String[*]; }")
                .replace("*t::W: Pure { ~src s::W w: $src.w,", "*t::W: Pure { ~src s::W w: $src.w, v: " + line + ",");
        try (Sessions.Session session = LaneFloor.backend().openSession()) {
            return Lean.run(model, "t::W.all()->filter(w|$w.w == 1)->graphFetch(#{t::W{v}}#)->serialize(#{t::W{v}}#)", "t::R", session)
                    .rows().toString();
        }
    }

    /** A test of an object's class says nothing of another object, whatever a lambda names it. */
    @Test
    void aTestedClassIsTheTestedObjectsAlone() {
        String tested = "if($src.loc->toOne()->instanceOf(s::Street), |$src.locs->%s, |[])";
        assertEquals("[[{\"v\":[\"B\",\"C\"]}]]", v(tested.formatted("map(l|if($l->instanceOf(s::Street), |$l->cast(@s::Street).street, |[]))")));
        assertEquals("[[{\"v\":[\"B\",\"C\"]}]]", v(tested.formatted("filter(src|$src->instanceOf(s::Street))->map(src|$src->cast(@s::Street).street)")));
        RuntimeException raised = assertThrows(RuntimeException.class, () -> v(tested.formatted("map(src|$src->cast(@s::Street).street)")));
        assertTrue(String.valueOf(raised.getMessage()).contains("cannot be cast to Street"), raised.getMessage());
    }

    private static final String ONE_OF_TWO = """
            ###Pure
            Class s::D { }
            Class s::Pay extends s::D { paid: String[0..1]; }
            Class s::Adj extends s::Pay { by: String[1]; }
            Class s::H { d: s::D[1]; }
            Class t::D { }
            Class t::Pay extends t::D { paid: String[0..1]; }
            Class t::Adj extends t::Pay { by: String[1]; }
            Class t::H { d: t::D[0..1]; }
            ###Relational
            Database t::DB ( )
            ###Mapping
            Mapping t::M (
              *t::H: Pure { ~src s::H d[pay]: if($src.d->instanceOf(s::Pay), |$src.d->cast(@s::Pay), |[]),
                d[adj]: if($src.d->instanceOf(s::Adj), |$src.d->cast(@s::Adj), |[]) }
              *t::Pay[pay]: Pure { ~src s::Pay paid: $src.paid }
              *t::Adj[adj]: Pure { ~src s::Adj paid: $src.paid, by: $src.by }
            )
            ###Connection
            RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            JsonModelConnection t::J { class: s::H; url: 'data:application/json,[{"d":{"paid":"P1","by":"A1","@type":"s::Adj"}},{"d":{"paid":"P2","@type":"s::Pay"}}]'; }
            ###Runtime
            Runtime t::R { mappings: [ t::M ]; connections: [ t::DB: [ c: t::C ], ModelStore: [ j: t::J ] ]; }
            """;

    private static String held(String tree) {
        try (Sessions.Session session = LaneFloor.backend().openSession()) {
            return Lean.run(ONE_OF_TWO, "t::H.all()->graphFetch(" + tree + ")->serialize(" + tree + ")", "t::R", session).rows().toString();
        }
    }

    /** engine, by its own test ({@code testMostSpecificWins}): the property's class has no set, so each line gives its value. */
    @Test
    void anObjectAskedForAsASubtypeIsOfTheLineThatGivesIt() {
        assertEquals("[[{\"d\":{\"paid\":\"P1\",\"by\":\"A1\"}}], [{\"d\":null}]]", held("#{t::H{d->subType(@t::Adj){paid,by}}}#"));
    }

    /** Both lines may give the one object asked for here. */
    @Test
    void oneObjectTwoLinesMayGiveIsRefused() {
        var refused = assertThrows(com.legend.error.NotImplementedException.class, () -> held("#{t::H{d->subType(@t::Pay){paid}}}#"));
        assertTrue(refused.getMessage().contains("one object that several of its lines may each give"), refused.getMessage());
    }
}
