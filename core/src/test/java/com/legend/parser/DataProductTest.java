// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.parser;

import com.legend.Compiler;
import com.legend.json.Json;
import com.legend.parser.section.DataProductSectionGrammar;
import com.legend.protocol.ModelComposer;
import com.legend.protocol.ModelReader;
import com.legend.protocol.Protocol;
import com.legend.protocol.ProtocolEmitter;
import com.legend.protocol.SourceInformation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code ###DataProduct}, the part lite carries (docs/DEPLOYMENT_DESIGN_2026_11_14.md §7, step 2; register: data-product-shape): the
 * forms legend-studio shows written read as Studio's fixtures hold them in JSON; Legend's JSON read and written back as
 * Legend wrote it; text to the record and back; what lite does not carry refused by name; and a data space's
 * {@code mappingProvider} checked against the product it names.
 */
class DataProductTest {

    /** legend-studio's TEST_DATA__DataProductRoundtrip.ts, TEST_DATA__DATAPRODUCT_GROUPS's written form (its comment). */
    private static final String GROUPS = """
            ###DataProduct
            DataProduct x::A
            {
              accessPoints: [
                group <<meta::pure::profiles::temporal.bitemporal>> ('Group description') [
                  myId ('Id description'): LH(Snowflake, |1)classification1,
                  myOtherId ('Other Id description'): LH(Snowflake, |1)classification1
                ],
                group2 [
                  latest : LH(Snowflake, |1)classification1
                ]
              ]
            }
            """;

    private static List<Protocol.PDataProduct> parse(String text) {
        return PmcdParser.parse(text, GrammarLevel.LEGEND_LITE).model().elements().stream()
                .filter(e -> e instanceof Protocol.PDataProduct).map(e -> (Protocol.PDataProduct) e).toList();
    }

    private static String resource(String name) throws IOException {
        try (InputStream in = DataProductTest.class.getResourceAsStream("/dataproduct/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** A node with its empty lists left out (Studio's hand-written fixtures leave them out; the engine writes them). */
    private static Json.Node withoutEmptyLists(Json.Node n) {
        if (n instanceof Json.Obj o) {
            LinkedHashMap<String, Json.Node> out = new LinkedHashMap<>();
            o.fields().forEach((k, v) -> {
                if (!(v instanceof Json.Arr a && a.items().isEmpty())) {
                    out.put(k, withoutEmptyLists(v));
                }
            });
            return new Json.Obj(out);
        }
        if (n instanceof Json.Arr a) {
            return new Json.Arr(a.items().stream().map(DataProductTest::withoutEmptyLists).toList());
        }
        return n;
    }

    private static Json.Node written(Protocol.Element e) {
        return withoutEmptyLists(Json.parse(SourceInformation.stripAll(ProtocolEmitter.emitElement(e))));
    }

    @Test
    void legendsJsonReadsAndWritesBackAsLegendWroteIt() throws IOException {
        Json.Arr products = (Json.Arr) Json.parse(resource("studio-data-products.json"));
        assertEquals(2, products.items().size());
        for (Json.Node n : products.items()) {
            Protocol.Element read = ModelReader.readElement(n);
            assertEquals(withoutEmptyLists(n), written(read));
        }
        Protocol.PDataProduct model = (Protocol.PDataProduct) ModelReader.readElement(products.items().get(1));
        assertEquals("model::dummyMapping", model.accessPointGroups().get(0).mapping());
    }

    /** Studio's written form reads as Studio's JSON holds it (the comment above its fixture: the two are one product). */
    @Test
    void studiosWrittenFormIsItsJson() throws IOException {
        Json.Node legend = ((Json.Arr) Json.parse(resource("studio-data-products.json"))).items().get(0);
        assertEquals(withoutEmptyLists(legend), written(parse(GROUPS).get(0)));
        // access points outside a group are the engine's default group (TEST_DATA__DATAPRODUCT_DELIVERY)
        Protocol.PDataProduct loose = parse("""
                ###DataProduct
                DataProduct x::A
                {
                  title: 'Test title'
                  description: 'Test description'
                  accessPoints: [
                    ap ('Description'): LH(Snowflake, |1)classification1
                  ]
                }
                """).get(0);
        assertEquals("Test title", loose.title());
        assertEquals(List.of(new Protocol.PAccessPointGroup("default", "The default access group", List.of(), null,
                loose.accessPointGroups().get(0).accessPoints())), loose.accessPointGroups());
        assertEquals("Snowflake", loose.accessPointGroups().get(0).accessPoints().get(0).targetEnvironment());
    }

    /** text -> record -> text -> record: the same record, spans aside; lite's own spellings among them. */
    @Test
    void theElementGoesToTextAndBack() {
        String lite = """
                ###DataProduct
                DataProduct <<meta::pure::profiles::doc.deprecated>> desk::Desk
                {
                  title: 'Trading desk'
                  description: 'The desk\\'s classes, live'
                  accessPoints: [
                    model ('The desk classes') Model { mapping: desk::DeskMapping; } [
                      volume <<meta::pure::profiles::doc.deprecated, desk::Shown.toAll>> ('Traded volume'): LH(|#>{desk::DB.TRADES}#),
                      latest: LH(Deephaven, |1)
                    ],
                    other [
                      x: LH(|2)internal,
                      since: LH(day: StrictDate[1]|#>{desk::DB.TRADES}#->filter(t|$t.DAY >= $day)),
                      daily: LH({day: StrictDate[1], books: String[*]|
                        #>{desk::DB.TRADES}#->filter(t|$t.DAY == $day && $t.BOOK->in($books))}),
                      live: LH(Deephaven, {day: StrictDate[1]|#P{desk::Desk.since($day)}#}),
                      today: LH(|#P{desk::Desk.daily(%2026-12-22, ['A', 'B'])}#)
                    ]
                  ]
                }
                """;
        for (String text : List.of(GROUPS, lite)) {
            for (Protocol.PDataProduct p : parse(text)) {
                String printed = ModelComposer.element(p);
                Protocol.PDataProduct again = parse("###DataProduct\n" + printed + "\n").get(0);
                assertEquals(SourceInformation.stripAll(ProtocolEmitter.emitElement(p)),
                        SourceInformation.stripAll(ProtocolEmitter.emitElement(again)), printed);
            }
        }
        Protocol.PAccessPointGroup model = parse(lite).get(0).accessPointGroups().get(0);
        assertEquals("desk::DeskMapping", model.mapping());
        assertEquals(List.of("deprecated", "toAll"), model.accessPoints().get(0).stereotypes().stream().map(
                Protocol.PStereotype::value).toList());
        assertEquals(null, model.accessPoints().get(0).targetEnvironment(), "LH(|...): served wherever deployed");
        List<Protocol.PLakehouseAccessPoint> other = parse(lite).get(0).accessPointGroups().get(1).accessPoints();
        assertEquals(java.util.Arrays.asList(null, null, null, "Deephaven", null),
                other.stream().map(Protocol.PLakehouseAccessPoint::targetEnvironment).toList());
        assertEquals(List.of(0, 1, 2, 1, 0), other.stream().map(a -> a.func().parameters().size()).toList());
        assertTrue(ProtocolEmitter.emitElement(parse(lite).get(0)).contains("\"_type\":\"modelAccessPointGroup\""));
    }

    /** A model group is put in a product's text, and all else of the text is as it was: its comments, its spacing, and access
     *  points outside a group, which go in the group they are read as. */
    @Test
    void aModelGroupIsPutInAProductAsItIsWritten() {
        String grouped = """
                DataProduct x::A // accessPoints: [ no ]
                {
                  title: 'accessPoints: [ no ]'
                  /* the desk's own */ accessPoints: [ // all of them
                    a ('A [') [ p: LH(|[1, 2]) ], // the first
                    b [ q: LH(|1) ]
                  ]
                }
                """;
        String put = "model ('Its classes') Model { mapping: x::M; } [ ]";
        for (String[] each : List.of(new String[] {grouped, grouped.replace("accessPoints: [ //", "accessPoints: [\n    " + put
                + ", //")}, new String[] {grouped.replace("\n", "\r\n"), grouped.replace("accessPoints: [ //", "accessPoints: [\n    "
                        + put + ", //").replace("\n", "\r\n")},
                new String[] {"DataProduct x::A { accessPoints: [ ] }", "DataProduct x::A { accessPoints: [ " + put + " ] }"},
                new String[] {"DataProduct x::A { accessPoints: [ p <<x::P.s>> ('P'): LH(|1), q: LH(|{a:Integer[1]|2}) ] }",
                    "DataProduct x::A { accessPoints: [ " + put + ", default ('The default access group') [ p <<x::P.s>> ('P'):"
                            + " LH(|1), q: LH(|{a:Integer[1]|2}) ] ] }"})) {
            String after = DataProductSectionGrammar.withModelGroup(each[0] + "\nDataProduct x::B { accessPoints: [ ] }", "model",
                    "Its classes", "x::M");
            assertEquals(each[1] + "\nDataProduct x::B { accessPoints: [ ] }", after);
            Protocol.PDataProduct was = parse("###DataProduct\n" + each[0]).get(0);
            List<Protocol.PAccessPointGroup> groups = new java.util.ArrayList<>(was.accessPointGroups());
            groups.add(0, new Protocol.PAccessPointGroup("model", "Its classes", List.of(), "x::M", List.of()));
            assertEquals(ModelComposer.element(was.withGroups(groups)), ModelComposer.element(parse("###DataProduct\n" + after)
                    .get(0)));
        }
    }

    private static void refused(String body, String message) {
        ParseException e = assertThrows(ParseException.class, () -> PmcdParser.parse(
                "###DataProduct\nDataProduct x::A\n{\n" + body + "\n}\n", GrammarLevel.LEGEND_LITE));
        assertTrue(String.valueOf(e.getMessage()).contains(message), body + " -> " + e.getMessage());
    }

    @Test
    void whatLiteDoesNotCarryIsRefusedByName() {
        refused("icon: LibraryIcon('react-icons', 'UpArrow') accessPoints: [ a: LH(|1) ]", "'icon' is not carried");
        refused("supportInfo: { } accessPoints: [ a: LH(|1) ]", "'supportInfo' is not carried");
        refused("title: 'a'", "writes no accessPoints");
        refused("accessPoints: [ a: LH(|1), g [ b: LH(|1) ] ]", "outside a group beside groups");
        refused("accessPoints: [ a: FN(|1) ]", "lite carries lakehouse access points");
        refused("accessPoints: [ a {doc.doc = 'x'}: LH(|1) ]", "the access point a writes tagged values");
        refused("accessPoints: [ g Model { } [ a: LH(|1) ] ]", "names no mapping");
        refused("accessPoints: [ g Model { mapping: m::M; diagrams: [ ]; } [ a: LH(|1) ] ]", "'diagrams' is not carried");
        refused("title: 'a' title: 'b' accessPoints: [ a: LH(|1) ]", "'title' is written twice");
        String base = "{\"_type\":\"dataProduct\",\"name\":\"A\",\"package\":\"x\",\"accessPointGroups\":[]";
        for (String extra : List.of("\"icon\":{}", "\"owner\":{}", "\"nativeModelAccess\":{}")) {
            assertThrows(IllegalArgumentException.class, () -> ModelReader.readElement(base + "," + extra + "}"), extra);
        }
        assertThrows(ParseException.class, () -> PmcdParser.parse(GROUPS, GrammarLevel.LEGEND_ENGINE),
                "the engine's dialect knows no ###DataProduct");
    }

    private static final String SPACE = """
            ###Pure
            Class m::P { name: String[1]; }

            ###Relational
            Database m::DB ( Table P (NAME VARCHAR(20) PRIMARY KEY) )

            ###Mapping
            Mapping m::M
            (
              m::P: Relational { ~mainTable [m::DB] P name: [m::DB] P.NAME }
            )

            ###Runtime
            Runtime m::R
            {
              mappings: [ m::M ];
              connections: [ ];
            }

            ###DataProduct
            DataProduct m::Product
            {
              accessPoints: [
                model Model { mapping: m::M; } [
                  everyone: LH(|#>{m::DB.P}#)
                ]
              ]
            }

            ###DataSpace
            DataSpace m::Space
            {
              executionContexts:
              [
                {
                  name: 'one';
                  mappingProvider: m::Product.%s;
                  defaultRuntime: m::R;
                }
              ];
              defaultExecutionContext: 'one';
            }
            """;

    @Test
    void aDataSpacesMappingProviderNamesAProductsModelGroup() {
        Compiler.compileModel(SPACE.formatted("model"));
        RuntimeException e = assertThrows(RuntimeException.class, () -> Compiler.compileModel(SPACE.formatted("nope")));
        assertTrue(e.getMessage().contains("has no model access group 'nope'"), e.getMessage());
    }
}
