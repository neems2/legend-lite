// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.edge;

import com.legend.builtin.Pure;
import com.legend.json.Json;
import com.legend.server.LiteV1Api;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A TOTAL AND A JOINED TEXT OF A LIST OF NOTHING, IN LEGEND-ENGINE'S EDITION. Pure answers {@code 0} and {@code ''};
 * legend-engine's SQL answers no value, and its own Java answers Pure's. The edition's {@code sum}, {@code plus} and
 * {@code joinStrings} of a list read from data are the functions that answer as the database does
 * ({@link EngineEditionRows}); a list the code writes out is Pure's own, and so is every one outside a store query.
 * Over JSON records, which no database totals, the edition's functions answer Pure's too.
 *
 * <p>The data: person {@code a} has two orders; person {@code b} has none.
 */
class EngineListOfNothingTest {

    static final String MODEL = """
            ###Relational
            Database t::DB (
              Table PERSON ( ID INTEGER PRIMARY KEY, NAME VARCHAR(32) )
              Table ORD ( ID INTEGER PRIMARY KEY, PID INTEGER, ITEM VARCHAR(8), QTY INTEGER )
              Join PO(PERSON.ID = ORD.PID) )
            ###Pure
            Class t::Order { item: String[1]; qty: Integer[1]; }
            Class t::Person { name: String[1]; orders: t::Order[*]; }
            Class t::Row { name: String[1]; total: Integer[1]; items: String[1]; }
            ###Mapping
            Mapping t::M (
              t::Person: Relational { ~mainTable [t::DB]PERSON name: [t::DB]PERSON.NAME, orders: [t::DB]@PO }
              t::Order: Relational { ~mainTable [t::DB]ORD item: [t::DB]ORD.ITEM, qty: [t::DB]ORD.QTY } )
            Mapping t::Top (
              t::Row: Pure { ~src t::Person name: $src.name, total: $src.orders.qty->sum(),
                items: $src.orders.item->joinStrings(',') } )
            Mapping t::One (
              t::Row: Pure { ~src t::Person name: $src.name, total: $src.orders.qty->sum(),
                items: $src.orders.item->joinStrings(',') }
              t::Person: Relational { ~mainTable [t::DB]PERSON name: [t::DB]PERSON.NAME, orders: [t::DB]@PO }
              t::Order: Relational { ~mainTable [t::DB]ORD item: [t::DB]ORD.ITEM, qty: [t::DB]ORD.QTY } )
            ###Connection
            RelationalDatabaseConnection t::Conn { store: t::DB; type: H2; specification: LocalH2 { testDataSetupCSV:
            'default\\nPERSON\\nID,NAME\\n1,a\\n2,b\\n-----\\ndefault\\nORD\\nID,PID,ITEM,QTY\\n1,1,pen,2\\n2,1,ink,1\\n';
              }; auth: DefaultH2; }
            ###Runtime
            Runtime t::RT { mappings: [t::M]; connections: [ t::DB: [ c1: t::Conn ] ]; }
            Runtime t::Chain { mappings: [t::Top, t::M]; connections: [ t::DB: [ c1: t::Conn ],
              ModelStore: [ mc: #{ ModelChainConnection { mappings: [ t::M ]; } }# ] ]; }
            Runtime t::OneRT { mappings: [t::One]; connections: [ t::DB: [ c1: t::Conn ] ]; }
            """;

    static final String RECORDS = """
            ###Pure
            Class t::RawOrder { item: String[1]; qty: Integer[1]; }
            Class t::Raw { name: String[1]; orders: t::RawOrder[*]; }
            Class t::Order { item: String[1]; qty: Integer[1]; }
            Class t::Person { name: String[1]; orders: t::Order[*]; }
            ###Mapping
            Mapping t::M (
              *t::Person: Pure { ~src t::Raw name: $src.name, orders: $src.orders }
              *t::Order: Pure { ~src t::RawOrder item: $src.item, qty: $src.qty } )
            ###Relational
            Database t::DB ()
            ###Connection
            RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime t::RT { mappings: [ t::M ]; connections: [ t::DB: [ c: t::C ], ModelStore: [ j: #{
              JsonModelConnection { class: t::Raw; url:
            'data:application/json,[{"name":"a","orders":[{"item":"pen","qty":2},{"item":"ink","qty":1}]},{"name":"b","orders":[]}]';
              } }# ] ]; }
            """;

    private static final LiteV1Api.Runner EDGE = EdgeServer.runner(null);

    private static String body(String lambdaText) {
        String function = PureV1Routes.grammarToJsonLambda(lambdaText, true).json();
        Map<String, Object> model = new java.util.LinkedHashMap<>();
        model.put("_type", "text");
        model.put("code", MODEL);
        return "{\"clientVersion\":\"vX_X_X\",\"function\":" + function + ",\"model\":" + Json.toCompact(model)
                + ",\"context\":{\"_type\":\"BaseExecutionContext\"}}";
    }

    /** {@code query} executed at legend-engine's door: its JSON answer, with no white space. */
    private static String execute(String query) {
        LiteV1Api.Answer a = PureV1Routes.route("/api/pure/v1/execution/execute", null, body(query), EDGE,
                LiteV1Api.Models.COMPILED);
        assertEquals(200, a.status(), a.json());
        return a.json().replaceAll("\\s", "");
    }

    private static final String[] NAMES = {
        "meta::pure::functions::math::sum", Pure.Lite.SUM_AS_THE_DATABASE,
        "meta::pure::functions::math::plus", Pure.Lite.PLUS_AS_THE_DATABASE,
        "meta::pure::functions::string::plus", Pure.Lite.TEXT_PLUS_AS_THE_DATABASE,
        "meta::pure::functions::string::joinStrings", Pure.Lite.JOIN_STRINGS_AS_THE_DATABASE,
    };

    /** The totals and joined texts that {@code query}'s own code calls, typed at legend-engine's door. */
    private static List<String> atTheDoor(String query) {
        return EditionRowsTest.calledIn(EngineComparisons.query(com.legend.Compiler.compileModel(MODEL), query), NAMES);
    }

    private static String columnOf(String call) {
        return "|t::Person.all()->project([p|" + call + "], ['v'])->from(t::M, t::RT)";
    }

    @Test
    void aListReadFromData_isTheDatabases() {
        assertEquals(List.of(Pure.Lite.SUM_AS_THE_DATABASE), atTheDoor(columnOf("$p.orders.qty->sum()")));
        assertEquals(List.of(Pure.Lite.PLUS_AS_THE_DATABASE), atTheDoor(columnOf("$p.orders.qty->plus()")));
        assertEquals(List.of(Pure.Lite.TEXT_PLUS_AS_THE_DATABASE), atTheDoor(columnOf("$p.orders.item->plus()")));
        assertEquals(List.of(Pure.Lite.JOIN_STRINGS_AS_THE_DATABASE),
                atTheDoor(columnOf("$p.orders.item->joinStrings()")));
        assertEquals(List.of(Pure.Lite.JOIN_STRINGS_AS_THE_DATABASE),
                atTheDoor(columnOf("$p.orders.item->joinStrings(',')")));
    }

    @Test
    void aListTheCodeWritesOut_isPuresOwn() {
        assertEquals(List.of("meta::pure::functions::math::plus"), atTheDoor(columnOf("$p.name->length() + 1")));
        assertEquals(List.of("meta::pure::functions::string::plus"), atTheDoor(columnOf("$p.name + '!'")));
        assertEquals(List.of("meta::pure::functions::math::sum"), atTheDoor(columnOf("[1, 2]->sum()")));
        assertEquals(List.of("meta::pure::functions::string::joinStrings"),
                atTheDoor(columnOf("[$p.name, 'x']->joinStrings(',')")));
    }

    @Test
    void theFormWithAPrefixAndASuffix_isPuresOwn() {
        // legend-engine's SQL answers '[]' of nothing there, as Pure does
        assertEquals(List.of("meta::pure::functions::string::joinStrings"),
                atTheDoor(columnOf("$p.orders.item->joinStrings('[', ',', ']')")));
    }

    @Test
    void inAQuerysOwnCode_ofNothingIsNoValue() {
        String json = execute("|t::Person.all()->sortBy(p|$p.name)->project([p|$p.name, p|$p.orders.qty->sum(),"
                + " p|$p.orders.item->joinStrings(',')], ['n', 't', 'i'])->from(t::M, t::RT)");
        assertTrue(json.contains("[\"a\",3,\"pen,ink\"]") && json.contains("[\"b\",null,null]"), json);
    }

    @Test
    void inAQuerysOwnFilter_ofNothingIsNoValue() {
        String json = execute("|t::Person.all()->filter(p|$p.orders.qty->sum() == 0)->project([p|$p.name], ['n'])"
                + "->from(t::M, t::RT)");
        assertTrue(!json.contains("\"b\""), json);
    }

    @Test
    void ofAllTheValuesAQueryReads_ofNothingIsNoValue() {
        String none = execute("|t::Person.all()->filter(p|$p.name == 'b').orders.qty->sum()->from(t::M, t::RT)");
        assertTrue(none.contains("\"values\":[null]"), none);
        String some = execute("|t::Person.all()->filter(p|$p.name == 'a').orders.qty->sum()->from(t::M, t::RT)");
        assertTrue(some.contains("\"values\":[3]"), some);
    }

    @Test
    void ofAllTheValuesAQueryReads_textsJoinWithNoSeparator() {
        for (String join : List.of("plus()", "joinStrings()")) {
            String json = execute("|t::Person.all()->filter(p|$p.name == 'a').orders.item->" + join
                    + "->from(t::M, t::RT)");
            assertTrue(json.contains("penink") || json.contains("inkpen"), json);
        }
    }

    @Test
    void inAMappingsLine_asColumnsThroughAChain_ofNothingIsNoValue() {
        String json = execute("|t::Row.all()->sortBy(r|$r.name)->project([r|$r.name, r|$r.total, r|$r.items],"
                + " ['n', 't', 'i'])->from(t::Top, t::Chain)");
        assertTrue(json.contains("[\"a\",3,\"pen,ink\"]") && json.contains("[\"b\",null,null]"), json);
    }

    @Test
    void inAQuerysOwnCode_overRecords_ofNothingIsPures() {
        String query = "|t::Person.all()->sortBy(p|$p.name)->project([p|$p.name, p|$p.orders.qty->sum(),"
                + " p|$p.orders.item->joinStrings(',')], ['n', 't', 'i'])";
        assertEquals(List.of(Pure.Lite.JOIN_STRINGS_AS_THE_DATABASE, Pure.Lite.SUM_AS_THE_DATABASE),
                EditionRowsTest.calledIn(EngineComparisons.query(com.legend.Compiler.compileModel(RECORDS),
                        query + "->from(t::M, t::RT)"), NAMES).stream().sorted().toList());
        assertEquals("[[a, 3, pen,ink], [b, 0, ]]", com.legend.testing.Lean.runAt(RECORDS, query, "t::RT",
                com.legend.testing.LaneFloor.backend(), com.legend.testing.EdgeDoors.ENGINE).rows().toString());
    }

    @Test
    void inAMappingsLine_asColumnsWithNoChainNamed_ofNothingIsPures() {
        // legend-engine cannot run it: such a mapping's code is placed where its own Java would run it
        String json = execute("|t::Row.all()->sortBy(r|$r.name)->project([r|$r.name, r|$r.total, r|$r.items],"
                + " ['n', 't', 'i'])->from(t::One, t::OneRT)");
        assertTrue(json.contains("[\"a\",3,\"pen,ink\"]") && json.contains("[\"b\",0,\"\"]"), json);
    }

    @Test
    void inAMappingsLine_fetched_ofNothingIsPures() {
        String json = execute("|t::Row.all()->graphFetch(#{t::Row{name, total, items}}#)"
                + "->serialize(#{t::Row{name, total, items}}#)->from(t::Top, t::Chain)");
        assertTrue(json.contains("{\"name\":\"a\",\"total\":3,\"items\":\"pen,ink\"}")
                && json.contains("{\"name\":\"b\",\"total\":0,\"items\":\"\"}"), json);
    }
}
