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

/** What a model-to-model transform reads of a JSON source as its source's own query reads it. */
@org.junit.jupiter.api.extension.ExtendWith(LaneFloor.class)
class ModelToModelOverJsonTest {
    private static final String NAMED = """
            ###Pure
            Enum t::Colour { ROUGE, VERT }
            Enum t::Day { FRIDAY }
            Class t::Src { f: Float[1]; c: t::Colour[1]; }
            Class t::Name { name: String[1]; }
            ###Mapping
            Mapping t::M ( t::Name: Pure { ~src t::Src name: $src.c.name } )
            Mapping t::On ( t::Name: Pure { ~src t::Src name: $src.c.name + ' on ' + t::Day.FRIDAY.name } )
            ###Relational
            Database t::DB ( )
            ###Connection
            RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime t::R { mappings: [t::M]; connections: [ t::DB: [ c: t::C ], ModelStore: [ j: #{ JsonModelConnection { class: t::Src;
              url: 'data:application/json,[{"f": 2.5, "c":"ROUGE"}]'; } }# ] ]; }
            Runtime t::ROn { mappings: [t::On]; connections: [ t::DB: [ c: t::C ], ModelStore: [ j: #{ JsonModelConnection { class: t::Src;
              url: 'data:application/json,[{"f": 2.5, "c":"ROUGE"}]'; } }# ] ]; }
            """;
    private static final String DATED = """
            ###Pure
            Class <<temporal.businesstemporal>> t::T { vehicleName: String[1]; personName: String[1]; }
            Class t::S { name: String[1]; vehicleName: String[1]; }
            ###Mapping
            Mapping t::M ( *t::T: Pure { ~src t::S vehicleName: $src.vehicleName, personName: $src.name } )
            ###Relational
            Database t::DB ( )
            ###Connection
            RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime t::R { mappings: [t::M]; connections: [ t::DB: [ c: t::C ], ModelStore: [ j: #{ JsonModelConnection { class: t::S;
              url: 'data:application/json,[{"name" : "Ram", "vehicleName": "B"}]'; } }# ] ]; }
            """;

    private static String rows(String model, String query, String runtime) {
        try (Sessions.Session session = LaneFloor.backend().openSession()) {
            return Lean.run(model, query, runtime, session).rows().toString();
        }
    }

    @Test
    void anEnumerationValuesNameIsReadOfTheValue() {
        String fetch = "t::Name.all()->graphFetch(#{t::Name{name}}#)->serialize(#{t::Name{name}}#)";
        assertEquals("[[{\"name\":\"ROUGE\"}]]", rows(NAMED, fetch, "t::R"));
        assertEquals("[[{\"name\":\"ROUGE on FRIDAY\"}]]", rows(NAMED, fetch, "t::ROn"));
        assertEquals("[[ROUGE]]", rows(NAMED, "t::Name.all()->project(~[n: x|$x.name])", "t::R"));
        // the source's own query reads it the same
        assertEquals("[[ROUGE]]", rows(NAMED, "t::Src.all()->project(~[n: x|$x.c.name])", "t::R"));
    }

    /** A source that keeps no dates has the one version, whatever date its class is read at. */
    @Test
    void aDatedClassOverASourceWithNoDatesIsReadAtAnyDate() {
        assertEquals("[[{\"vehicleName\":\"B\",\"personName\":\"Ram\"}]]", rows(DATED,
                "t::T.all(%2020-10-15)->graphFetch(#{t::T{vehicleName, personName}}#)"
                        + "->serialize(#{t::T{vehicleName, personName}}#)", "t::R"));
    }

    private static final String LISTS = """
            ###Pure
            Class t::S { n: String[1]; xs: Integer[*]; one: String[*]; }
            Class t::Part { a: String[1]; }
            Class t::T { n: String[1]; twice: Integer[*]; first: String[1]; none: String[0..1]; part: t::Part[0..1]; }
            ###Relational
            Database t::DB ( )
            ###Mapping
            Mapping t::M ( *t::T: Pure { ~src t::S n: $src.n, twice: $src.xs->map(x|$x + $x), first: $src.one->toOne(), none: [],
              part: []->cast(@t::S) } t::Part: Pure { ~src t::S a: $src.n } )
            ###Connection
            RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime t::R { mappings: [t::M]; connections: [ t::DB: [ c: t::C ], ModelStore: [ j: #{ JsonModelConnection { class: t::S;
              url: 'data:application/json,[{"n":"a","xs":[1,2],"one":["x"]},{"n":"b","xs":[],"one":"y"}]'; } }# ] ]; }
            """;

    /** A list a document holds is a value: a map reads each of its elements, and toOne() its one. */
    @Test
    void aDocumentsListIsAValueOfItsElements() {
        assertEquals("[[{\"n\":\"a\",\"twice\":[2,4],\"first\":\"x\"}], [{\"n\":\"b\",\"twice\":[],\"first\":\"y\"}]]",
                rows(LISTS, "t::T.all()->graphFetch(#{t::T{n,twice,first}}#)->serialize(#{t::T{n,twice,first}}#)", "t::R"));
        // the source's own query reads it the same
        assertEquals("[[a, 6], [b, 0]]", rows(LISTS, "t::S.all()->project(~[n: s|$s.n, t: s|$s.xs->map(x|$x + $x)->sum()])"
                + "->sort(~n->ascending())", "t::R"));
    }

    @Test
    void aPropertyMappedToNothingIsNull() {
        assertEquals("[[{\"n\":\"a\",\"none\":null,\"part\":null}]]", rows(LISTS, "t::T.all()->filter(t|$t.n == 'a')"
                + "->graphFetch(#{t::T{n,none,part{a}}}#)->serialize(#{t::T{n,none,part{a}}}#)", "t::R"));
    }

    private static final String HELD = """
            ###Pure
            Class t::Base { boss: t::Man[0..1]; }
            Class t::S extends t::Base { n: String[1]; firms: t::Firm[*]; }
            Class t::Firm { name: String[1]; }
            Class t::Man { who: String[1]; }
            Association t::FirmMen { of: t::Firm[0..1]; men: t::Man[*]; }
            Class t::TS { n: String[1]; boss: t::TMan[0..1]; firms: t::TFirm[*]; names: String[1]; first: t::TFirm[0..1]; }
            Class t::TFirm { name: String[1]; men: t::TMan[*]; }
            Class t::TMan { who: String[1]; }
            ###Relational
            Database t::DB ( )
            ###Mapping
            Mapping t::M ( *t::TS: Pure { ~src t::S n: $src.n, boss: $src.boss, firms: $src.firms,
                names: $src.firms.name->joinStrings(','), first: $src.firms->first() }
              *t::TFirm: Pure { ~src t::Firm name: $src.name, men: $src.men } *t::TMan: Pure { ~src t::Man who: $src.who } )
            ###Connection
            RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime t::R { mappings: [t::M]; connections: [ t::DB: [ c: t::C ], ModelStore: [ j: #{ JsonModelConnection { class: t::S;
              url: 'data:application/json,%s'; } }# ] ]; }
            """;
    private static final String HOLDS = "[{\"n\":\"a\",\"boss\":{\"who\":\"Al\"},\"firms\":[{\"name\":\"Z\",\"men\":[{\"who\":\"Cy\"},"
            + "{\"who\":\"Bo\"}]},{\"name\":\"Y\",\"men\":[]},{\"name\":\"X\"}]},{\"n\":\"b\",\"boss\":null,\"firms\":[]}]";

    private static String fetched(String document, String tree) {
        return rows(HELD.formatted(document), "t::TS.all()->graphFetch(#{t::TS{" + tree + "}}#)->serialize(#{t::TS{"
                + tree + "}}#)", "t::R");
    }

    /** An object a record holds, one its class inherits and one an association gives among them, is an object of its own,
     *  and a list of them is in the document's order. */
    @Test
    void anObjectARecordHoldsIsReadAsAnyOther() {
        assertEquals("[[{\"n\":\"a\",\"boss\":{\"who\":\"Al\"}}], [{\"n\":\"b\",\"boss\":null}]]",
                fetched(HOLDS, "n,boss{who}"));
        assertEquals("[[{\"n\":\"a\",\"firms\":[{\"name\":\"Z\",\"men\":[{\"who\":\"Cy\"},{\"who\":\"Bo\"}]},"
                + "{\"name\":\"Y\",\"men\":[]},{\"name\":\"X\",\"men\":[]}]}], [{\"n\":\"b\",\"firms\":[]}]]",
                fetched(HOLDS, "n,firms{name,men{who}}"));
        assertEquals("[[a, Z,Y,X]]", rows(HELD.formatted(HOLDS), "t::TS.all()->filter(x|$x.firms->exists(f|$f.name == 'Y'))"
                + "->project(~[n: x|$x.n, l: x|$x.names])", "t::R"));
        assertEquals("[[{\"n\":\"a\",\"first\":{\"name\":\"Z\"}}], [{\"n\":\"b\",\"first\":null}]]",
                fetched(HOLDS, "n,first{name}"));
        // the source's own query reads them the same
        assertEquals("[[Al], [null]]", rows(HELD.formatted(HOLDS), "t::S.all()->project(~[w: s|$s.boss.who])->sort(~w->ascending())",
                "t::R"));
        assertEquals("[[{\"n\":\"a\",\"firms\":[{\"name\":\"Z\"},{\"name\":\"Y\"},{\"name\":\"X\"}]}], [{\"n\":\"b\",\"firms\":[]}]]",
                rows(HELD.formatted(HOLDS), "t::S.all()->graphFetch(#{t::S{n,firms{name}}}#)->serialize(#{t::S{n,firms{name}}}#)",
                        "t::R"));
    }

    /** As legend-engine reads a document: one object alone is a list of it, a list of one is the object, and a list of two
     *  is no one object. */
    @Test
    void howManyObjectsAPropertyHoldsIsItsDocumentsToSay() {
        assertEquals("[[{\"n\":\"a\",\"firms\":[{\"name\":\"Z\"}]}]]",
                fetched("[{\"n\":\"a\",\"firms\":{\"name\":\"Z\"}}]", "n,firms{name}"));
        assertEquals("[[{\"n\":\"a\",\"boss\":{\"who\":\"Al\"}}]]",
                fetched("[{\"n\":\"a\",\"boss\":[{\"who\":\"Al\"}]}]", "n,boss{who}"));
        RuntimeException two = assertThrows(RuntimeException.class,
                () -> fetched("[{\"n\":\"a\",\"boss\":[{\"who\":\"Al\"},{\"who\":\"Bo\"}]}]", "n,boss{who}"));
        assertTrue(String.valueOf(two.getMessage()).contains("to multiplicity [0..1]"), two.getMessage());
    }

    /** An object of the source's, passed on: legend-engine 4.145.0 gives the same. */
    @Test
    void anObjectOfTheSourceIsPassedOn() {
        String model = """
                ###Pure
                Class demo::Firm { name: String[1]; }
                Class demo::Src { k: String[1]; firm: demo::Firm[0..1]; }
                Class demo::Tgt { k: String[1]; firm: demo::Firm[0..1]; }
                ###Relational
                Database t::DB ( )
                ###Mapping
                Mapping demo::M ( *demo::Tgt: Pure { ~src demo::Src k: $src.k, firm: $src.firm } )
                ###Connection
                RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
                JsonModelConnection t::J { class: demo::Src; url: 'data:application/json,[{"k":"a","firm":{"name":"F"}},{"k":"b"}]'; }
                ###Runtime
                Runtime t::R { mappings: [ demo::M ]; connections: [ t::DB: [ c: t::C ], ModelStore: [ j: t::J ] ]; }
                """;
        assertEquals("[[{\"k\":\"a\",\"firm\":{\"name\":\"F\"}}], [{\"k\":\"b\",\"firm\":null}]]", rows(model,
                "demo::Tgt.all()->graphFetch(#{demo::Tgt{k,firm{name}}}#)->serialize(#{demo::Tgt{k,firm{name}}}#)", "t::R"));
    }
}
