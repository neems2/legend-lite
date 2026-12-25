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
 * A set whose lines are exploded ({@code full*: $src.emps.full}) makes an object of each element. Each answer says where
 * it comes from: "engine" is legend-engine 4.145.0's own answer to the same fetch, "row" a difference from it that the
 * register holds, "rule" what the objects made being objects like any other gives, where legend-engine answers nothing.
 */
@org.junit.jupiter.api.extension.ExtendWith(LaneFloor.class)
class ModelToModelExplosionTest {
    private static final String MODEL = """
            ###Pure
            Class s::Firm { name: String[1]; city: s::City[0..1]; emps: s::Emp[*]; notes: String[*]; }
            Class s::City { c: String[1]; }
            Class s::Emp { full: String[1]; addr: s::Addr[0..1]; dob: String[0..1]; }
            Class s::Addr { street: String[0..1]; }
            Class t::FE { firm: String[1]; city: String[0..1]; full: String[0..1]; street: String[0..1]; dob: String[0..1]; }
            Class t::TF { name: String[1]; fes: t::FE[*]; }
            Class t::N { firm: String[1]; note: String[0..1]; }
            Class t::Two { firm: String[1]; full: String[0..1]; note: String[0..1]; }
            Class t::Written { name: String[0..1]; }
            Class t::One { name: String[0..1]; }
            Class t::Maybe { city: String[0..1]; }
            ###Relational
            Database t::DB ( )
            ###Mapping
            Mapping t::M (
              *t::FE: Pure { ~src s::Firm firm: $src.name, city: $src.city.c, full*: $src.emps.full, street*: $src.emps.addr.street, dob*: $src.emps.dob }
              *t::TF: Pure { ~src s::Firm name: $src.name, fes: $src }
              *t::N: Pure { ~src s::Firm firm: $src.name, note*: $src.notes }
              *t::Two: Pure { ~src s::Firm firm: $src.name, full*: $src.emps.full, note*: $src.notes }
              *t::Written: Pure { ~src s::Firm name*: [$src.name, $src.name] }
              *t::One: Pure { ~src s::Firm name*: $src.name }
              *t::Maybe: Pure { ~src s::Firm city*: $src.city.c }
            )
            ###Connection
            RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Connection
            JsonModelConnection t::J { class: s::Firm; url: 'data:application/json,[{"name":"F","city":{"c":"Rome"},"emps":[{"full":"x","addr":{"street":"s1"}},{"full":"y","dob":"d2"}],"notes":["n1","n2"]},{"name":"G","emps":[]},{"name":"H","emps":[{"full":"z"}]}]'; }
            ###Runtime
            Runtime t::R { mappings: [t::M]; connections: [ t::DB: [ c: t::C ], ModelStore: [ j: t::J ] ]; }
            """;

    private static String rows(String query) {
        try (Sessions.Session session = LaneFloor.backend().openSession()) {
            return Lean.run(MODEL, query, "t::R", session).rows().toString();
        }
    }

    private static String fetch(String cls, String over, String tree) {
        return rows(cls + ".all()" + over + "->graphFetch(#{" + cls + "{" + tree + "}}#)->serialize(#{" + cls + "{" + tree + "}}#)");
    }

    /** engine, and its own tests ({@code testExplosion.pure}, {@code mft/rowExposion.pure}): a value an element does not have
     *  keeps its place, and a source object with no element makes no object. */
    @Test
    void anElementIsAnObject() {
        assertEquals("[[{\"firm\":\"F\",\"city\":\"Rome\",\"full\":\"x\",\"street\":\"s1\",\"dob\":null}], "
                + "[{\"firm\":\"F\",\"city\":\"Rome\",\"full\":\"y\",\"street\":null,\"dob\":\"d2\"}], "
                + "[{\"firm\":\"H\",\"city\":null,\"full\":\"z\",\"street\":null,\"dob\":null}]]", fetch("t::FE", "", "firm,city,full,street,dob"));
    }

    /** engine: a list of plain values is exploded the same way. */
    @Test
    void aPlainValueIsAnObject() {
        assertEquals("[[{\"firm\":\"F\",\"note\":\"n1\"}], [{\"firm\":\"F\",\"note\":\"n2\"}]]", fetch("t::N", "", "firm,note"));
    }

    /** engine: one value makes one object. */
    @Test
    void oneValueIsOneObject() {
        assertEquals("[[{\"name\":\"F\"}], [{\"name\":\"G\"}], [{\"name\":\"H\"}]]", fetch("t::One", "", "name"));
    }

    /** engine. */
    @Test
    void aPropertyHoldsTheObjectsItsSourceObjectMakes() {
        assertEquals("[[{\"name\":\"F\",\"fes\":[{\"firm\":\"F\",\"full\":\"x\",\"street\":\"s1\"},{\"firm\":\"F\",\"full\":\"y\",\"street\":null}]}], "
                + "[{\"name\":\"G\",\"fes\":[]}], [{\"name\":\"H\",\"fes\":[{\"firm\":\"H\",\"full\":\"z\",\"street\":null}]}]]",
                fetch("t::TF", "", "name,fes{firm,full,street}"));
    }

    /** engine: the source of a checked object is the whole object its element is of, with what every line of the set reads. */
    @Test
    void aCheckedObjectsSourceIsTheObjectItsElementIsOf() {
        String n = "{\"defects\":[],\"source\":{\"defects\":[],\"source\":{\"number\":1,\"record\":%s},\"value\":{\"name\":\"F\",\"notes\":[\"n1\",\"n2\"]}},"
                + "\"value\":{\"note\":\"%s\"}}";
        String record = "\"{\\\"name\\\":\\\"F\\\",\\\"notes\\\":[\\\"n1\\\",\\\"n2\\\"]}\"";
        String query = "t::N.all()->graphFetchChecked(#{t::N{note}}#)->serialize(#{t::N{note}}#)";
        try (Sessions.Session session = LaneFloor.backend().openSession()) {
            assertEquals("[[" + n.formatted(record, "n1") + "], [" + n.formatted(record, "n2") + "]]", Lean.run(MODEL.replaceFirst(
                    "application/json,.*'; }", "application/json,[{\"name\":\"F\",\"notes\":[\"n1\",\"n2\"]}]'; }"), query, "t::R", session).rows().toString());
        }
    }

    /** engine. */
    @Test
    void aFilterIsOverTheObjectsMade() {
        assertEquals("[[{\"firm\":\"F\",\"full\":\"y\"}], [{\"firm\":\"H\",\"full\":\"z\"}]]",
                fetch("t::FE", "->filter(e|($e.full == 'y') || ($e.firm == 'H'))", "firm,full"));
    }

    /** row: legend-engine passes over the cut, and over a filter before it, and answers every object. */
    @Test
    void aCutIsOfTheObjectsMade() {
        assertEquals("[[{\"full\":\"x\"}]]", fetch("t::FE", "->first()", "full"));
        assertEquals("[[{\"full\":\"x\"}]]", fetch("t::FE", "->limit(1)", "full"));
        assertEquals("[[{\"full\":\"y\"}]]", fetch("t::FE", "->slice(1,2)", "full"));
        assertEquals("[[{\"full\":\"y\"}], [{\"full\":\"z\"}]]", fetch("t::FE", "->drop(1)", "full"));
        assertEquals("[[{\"full\":\"z\"}]]", fetch("t::FE", "->filter(e|$e.firm != 'F')->limit(1)", "full"));
    }

    /** rule: legend-engine answers a model over documents in a graph fetch alone. */
    @Test
    void anObjectMadeIsAnObjectLikeAnyOther() {
        assertEquals("[[z, H, null, null], [y, F, null, Rome], [x, F, s1, Rome]]", rows("t::FE.all()->project(~[n: e|$e.full, f: e|$e.firm, "
                + "s: e|$e.street, c: e|$e.city])->sort(~n->descending())"));
        assertEquals("[[3]]", rows("t::FE.all()->size()"));
        assertEquals("[[F, 2], [H, 1]]", rows("t::FE.all()->groupBy([e|$e.firm], [agg(e|$e.full, y|$y->size())], ['f','n'])->sort('f')"));
        assertEquals("[[F, 2], [G, 0], [H, 1]]", rows("t::TF.all()->project(~[n: f|$f.name, c: f|$f.fes->size()])->sort(~n->ascending())"));
    }

    /** legend-engine answers the first two: two lists of one length side by side, and a list written out in the line. */
    @Test
    void anotherExplosionIsRefusedByName() {
        refused("t::Two.all()->graphFetch(#{t::Two{full,note}}#)->serialize(#{t::Two{full,note}}#)");
        refused("t::Written.all()->graphFetch(#{t::Written{name}}#)->serialize(#{t::Written{name}}#)");
        refused("t::Maybe.all()->graphFetch(#{t::Maybe{city}}#)->serialize(#{t::Maybe{city}}#)");
    }

    private static void refused(String query) {
        RuntimeException refusal = assertThrows(RuntimeException.class, () -> rows(query));
        assertTrue(refusal instanceof com.legend.error.NotImplementedException, String.valueOf(refusal));
        assertTrue(refusal.getMessage().contains("explode"), refusal.getMessage());
    }
}
