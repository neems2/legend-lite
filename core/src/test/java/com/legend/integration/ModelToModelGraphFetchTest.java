// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import com.legend.Compiler;
import com.legend.exec.Sessions;
import com.legend.testbackend.Fixture;
import com.legend.testing.LaneFloor;
import com.legend.testing.Lean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A graph fetch of a class mapped in Pure, through dated properties, associations between sets and unions. */
@ExtendWith(LaneFloor.class)
class ModelToModelGraphFetchTest {

    private static final String STORE = """
            ###Relational
            Database t::DB
            (
              Table S (K INTEGER PRIMARY KEY, NAME VARCHAR(20) NOT NULL)
              Table V
              (
                milestoning( business(BUS_FROM = D_FROM, BUS_THRU = D_THRU) )
                ID INTEGER PRIMARY KEY, SK INTEGER NOT NULL, TXT VARCHAR(20) NOT NULL, D_FROM DATE, D_THRU DATE
              )
              Table E (ID INTEGER PRIMARY KEY, KEY INTEGER NOT NULL, TXT VARCHAR(20) NOT NULL)
              Join SV (S.K = V.SK)
              Join SE (S.K = E.KEY)
            )
            """;

    private static final String MODEL = """
            ###Pure
            Class t::Src { k: Integer[1]; name: String[1]; vs: t::SVer[*]; plain: t::SE[*]; }
            Class <<temporal.businesstemporal>> t::SVer { txt: String[1]; }
            Class t::SE { txt: String[1]; }
            Class <<temporal.businesstemporal>> t::Ver { txt: String[1]; }
            Class t::Dated { k: Integer[1]; vs: t::Ver[*]; undated: t::Ver[*]; now: String[*]; ever: String[*]; }
            Class t::Holder { name: String[1]; own: t::Own[1]; }
            Class t::Own { k: Integer[1]; next() { $this.k + 1 }: Integer[1]; }
            Class t::Extra { txt: String[1]; }
            Association t::OwnExtra { owns: t::Own[*]; extras: t::Extra[*]; }
            Association t::OwnNext { before: t::Own[*]; after: t::Extra[*]; }
            Class t::Either { k: Integer[1]; part: t::Part[1]; }
            Class t::Part { txt: String[1]; }
            """ + STORE + """
            ###Mapping
            Mapping t::M
            (
              *t::Src: Relational { ~mainTable [t::DB]S k: [t::DB]S.K, name: [t::DB]S.NAME, vs: [t::DB]@SV, plain: [t::DB]@SE }
              *t::SVer: Relational { ~mainTable [t::DB]V txt: [t::DB]V.TXT }
              *t::SE: Relational { ~mainTable [t::DB]E txt: [t::DB]E.TXT }
              *t::Ver[ver]: Pure { ~src t::SVer txt: $src.txt }
              t::Ver[se]: Pure { ~src t::SE txt: $src.txt }
              *t::Dated: Pure { ~src t::Src k: $src.k, vsAllVersions[ver]: $src.vsAllVersions, undatedAllVersions[se]: $src.plain,
                now: $src.vs(%2020-06-01).txt, ever: $src.vsAllVersions.txt }
              *t::Holder: Pure { ~src t::Src name: $src.name, own[own]: $src }
              *t::Own[own]: Pure { ~src t::Src k: $src.k }
              *t::Extra[extra]: Relational { +key: Integer[1]: [t::DB]E.KEY, txt: [t::DB]E.TXT }
              t::OwnExtra: XStore { extras[own, extra]: $this.k == $that.key }
              t::OwnNext: XStore { after[own, extra]: $this.next() == $that.key }
              t::Either[rel]: Relational { ~mainTable [t::DB]E k: [t::DB]E.KEY, part[epart]: [t::DB]@SE > [t::DB]@SE }
              t::Part[epart]: Relational { ~mainTable [t::DB]E txt: [t::DB]E.TXT }
              t::Either[pure]: Pure { ~src t::Src k: $src.k, part[spart]: $src }
              t::Part[spart]: Pure { ~src t::Src txt: 'pure ' + $src.name }
              *t::Part: Operation { meta::pure::router::operations::special_union_OperationSetImplementation_1__SetImplementation_MANY_(epart, spart) }
              *t::Either: Operation { meta::pure::router::operations::special_union_OperationSetImplementation_1__SetImplementation_MANY_(pure, rel) }
            )
            ###Connection
            RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime t::RT { mappings: [ t::M ]; connections: [ t::DB: [ c: t::C ] ]; }
            """;

    private Sessions.Session conn;

    @BeforeEach
    void setUp() {
        conn = LaneFloor.backend().openSession();
        try (Fixture s = Fixture.on(conn)) {
            s.seed(Compiler.parseModel(STORE).elements(), Map.of(
                    "S", List.of(Fixture.cells(1, "a"), Fixture.cells(2, "b")),
                    "V", List.of(Fixture.cells(1, 1, "old", "2020-01-01", "2021-01-01"),
                            Fixture.cells(2, 1, "new", "2021-01-01", "9999-12-31")),
                    "E", List.of(Fixture.cells(1, 1, "x"), Fixture.cells(2, 2, "y"))));
        }
    }

    @AfterEach
    void tearDown() {
        conn.close();
    }

    private void answers(String objects, String extent, String tree) {
        assertEquals(objects, Lean.run(MODEL, extent + "->graphFetch(#{" + tree + "}#)->serialize(#{" + tree + "}#)",
                "t::RT", conn).rows().toString(), extent + " " + tree);
    }

    @Test
    void aDatedPropertyIsReadAtTheDateTheFetchGives() {
        answers("[[{\"k\":1,\"vs(%2020-06-01)\":[{\"txt\":\"old\"}]}], [{\"k\":2,\"vs(%2020-06-01)\":[]}]]",
                "t::Dated.all()", "t::Dated{k,vs(%2020-06-01){txt}}");
        answers("[[{\"vs(%2021-06-01)\":[{\"txt\":\"new\"}]}]]",
                "t::Dated.all()->filter(d|$d.k == 1)", "t::Dated{vs(%2021-06-01){txt}}");
    }

    /** An object that keeps no dates is a version at none. */
    @Test
    void anUndatedSourceHasNoVersionAtADate() {
        answers("[[{\"k\":1,\"undated(%2020-06-01)\":[]}], [{\"k\":2,\"undated(%2020-06-01)\":[]}]]",
                "t::Dated.all()", "t::Dated{k,undated(%2020-06-01){txt}}");
    }

    @Test
    void aTransformReadsItsSourceAtItsOwnDates() {
        answers("[[{\"now\":[\"old\"]}], [{\"now\":[]}]]", "t::Dated.all()", "t::Dated{now}");
        answers("[[{\"ever\":[\"old\",\"new\"]}], [{\"ever\":[]}]]", "t::Dated.all()", "t::Dated{ever}");
    }

    @Test
    void anAssociationIsFollowedFromAnObjectTheMappingMakes() {
        answers("[[{\"name\":\"a\",\"own\":{\"k\":1,\"extras\":[{\"txt\":\"x\"}]}}],"
                + " [{\"name\":\"b\",\"own\":{\"k\":2,\"extras\":[{\"txt\":\"y\"}]}}]]",
                "t::Holder.all()", "t::Holder{name,own{k,extras{txt}}}");
        answers("[[{\"own\":{\"after\":[{\"txt\":\"y\"}]}}], [{\"own\":{\"after\":[]}}]]",
                "t::Holder.all()", "t::Holder{own{after{txt}}}");
    }

    @Test
    void aUnionsMembersEachAnswerTheFetch() {
        answers("[[{\"k\":1,\"part\":{\"txt\":\"x\"}}], [{\"k\":2,\"part\":{\"txt\":\"y\"}}],"
                + " [{\"k\":1,\"part\":{\"txt\":\"pure a\"}}], [{\"k\":2,\"part\":{\"txt\":\"pure b\"}}]]",
                "t::Either.all()", "t::Either{k,part{txt}}");
        answers("[[{\"part\":{\"txt\":\"y\"}}], [{\"part\":{\"txt\":\"pure b\"}}]]",
                "t::Either.all()->filter(e|$e.k == 2)", "t::Either{part{txt}}");
    }

    /** What the objects are sorted by is no property of theirs, asked for or not. Over documents legend-engine leaves them
     *  in the documents' order. */
    @Test
    void aUnionsObjectsAreSortedByAPropertyOfTheirs() {
        answers("[[{\"k\":2}], [{\"k\":2}], [{\"k\":1}], [{\"k\":1}]]",
                "t::Either.all()->sortByReversed(e|$e.k)", "t::Either{k}");
        answers("[[{\"part\":{\"txt\":\"x\"}}], [{\"part\":{\"txt\":\"pure a\"}}]]",
                "t::Either.all()->sortBy(e|$e.k)->limit(2)", "t::Either{part{txt}}");
    }

    /** legend-engine 4.145.0 gives the first two. The rest it answers and lite refuses by name. */
    @Test
    void aListOfWhatItsObjectsHoldHasNoneOfWhatTheyDoNot() {
        assertEquals("[[{\"v\":[\"O\"]}], [{\"v\":[\"P\"]}], [{\"v\":[]}]]", v("String[*]", "$src.parts.opt"));
        assertEquals("[[{\"v\":[\"O\"]}], [{\"v\":[\"P\"]}], [{\"v\":[]}]]", v("String[*]", "$src.parts->map(p|$p.opt)"));
        for (var asked : Map.of("$src.parts->filter(p|$src.id == 1)", "t::P[*]",
                "$src.parts->filter(p|$p.name != $src.name)", "t::P[*]",
                "$src.parts->map(p|$p.name + $src.name)", "String[*]",
                "if($src.id == 1, |$src.parts.name, |[])", "String[*]",
                "$src.name->map(n|$src.parts.name)", "String[*]").entrySet()) {
            org.junit.jupiter.api.Assertions.assertThrows(com.legend.error.NotImplementedException.class,
                    () -> v(asked.getValue(), asked.getKey()), asked.getKey());
        }
    }

    /** Each as legend-engine 4.145.0 gives it. */
    @Test
    void whatIsAskedOfNoValuesIsWhatPureAnswersOfNone() {
        assertEquals("[[{\"v\":\"O\"}], [{\"v\":\"P\"}], [{\"v\":\"\"}]]", v("String[1]", "$src.parts.opt->joinStrings(',')"));
        assertEquals("[[{\"v\":\"[O]\"}], [{\"v\":\"[P]\"}], [{\"v\":\"[]\"}]]",
                v("String[1]", "$src.parts.opt->joinStrings('[', ',', ']')"));
        assertEquals("[[{\"v\":\"\"}], [{\"v\":\"P\"}], [{\"v\":\"\"}]]",
                v("String[1]", "$src.parts->filter(p|$p.name == 'k3').opt->joinStrings(',')"));
        assertEquals("[[{\"v\":false}], [{\"v\":true}], [{\"v\":true}]]",
                v("Boolean[1]", "$src.parts->map(p|$p.opt->isNotEmpty())->and()"));
        assertEquals("[[{\"v\":true}], [{\"v\":true}], [{\"v\":false}]]",
                v("Boolean[1]", "$src.parts->map(p|$p.opt->isNotEmpty())->or()"));
    }

    /** legend-engine answers each of what it is asked together; the source's own query would ask it of each value. */
    @Test
    void whatIsAskedOfValuesTogetherIsNeverAskedOfEach() {
        for (var asked : Map.of("$src.main.kin->map(p|$p.name)->joinStrings(',')", "String[1]",
                "$src.main.kin->filter(p|$p.name != 'a').name->joinStrings(',')", "String[1]",
                "$src.main.kin->map(p|$p.name)->max()", "String[0..1]",
                "$src.parts->filter(p|$p.name != 'a').name->first()", "String[0..1]").entrySet()) {
            org.junit.jupiter.api.Assertions.assertThrows(com.legend.error.NotImplementedException.class,
                    () -> v(asked.getValue(), asked.getKey()), asked.getKey());
        }
        assertEquals("[[{\"v\":2}], [{\"v\":1}], [{\"v\":0}]]", v("Integer[1]", "$src.main.kin->size()"));
        assertEquals("[[{\"v\":true}], [{\"v\":false}], [{\"v\":false}]]",
                v("Boolean[1]", "$src.parts->map(p|$p.name)->contains('a')"));
        assertEquals("[[{\"v\":\"k1\"}], [{\"v\":\"k3\"}], [{\"v\":null}]]", v("String[0..1]", "$src.parts->map(p|$p.name)->max()"));
    }

    /** What a line computes of each of several objects is reduced as a value read of them is; read as it is, an owner of
     *  none has none, whatever the line computes. */
    @Test
    void aValueComputedOfEachObjectIsReduced() {
        for (var expected : Map.of("$x.v.loud->joinStrings(',')", "[[K1,A], [K3], [null]]", "$x.v.loud->max()", "[[K1], [K3], [null]]",
                "$x.v.loud->count()", "[[2], [1], [0]]", "$x.v.loud->isDistinct()", "[[true], [true], [true]]",
                "$x.v.none", "[[false], [false], [null], [true]]").entrySet()) {
            String rows = asked("t::P[*]", "$src.parts", "t::V.all()->project(~[r: x|" + expected.getKey() + "])");
            assertEquals(expected.getValue(), expected.getKey().equals("$x.v.none") ? sorted(rows) : rows, expected.getKey());
        }
    }

    private static String sorted(String rows) {
        return java.util.Arrays.stream(rows.substring(1, rows.length() - 1).split(", ")).sorted().toList().toString();
    }

    private static final String PARTS = """
            ###Relational
            Database t::DB
            (
              Table T (ID INTEGER PRIMARY KEY, NAME VARCHAR(20), M INTEGER)
              Table N (ID INTEGER PRIMARY KEY, TID INTEGER, NAME VARCHAR(20), OPT VARCHAR(20))
              Join J(T.ID = N.TID)
              Join K(T.M = N.ID)
              Join L(N.TID = {target}.TID)
            )
            """;

    /** The property {@code v}, of type {@code type}, of three objects mapped to {@code line}. */
    private static String v(String type, String line) {
        String tree = "#{t::V{" + (type.startsWith("t::") ? "v{name}" : "v") + "}}#";
        return asked(type, line, "t::V.all()->graphFetch(" + tree + ")->serialize(" + tree + ")");
    }

    private static String asked(String type, String line, String query) {
        String model = """
                ###Pure
                Class s::Src { id: Integer[1]; name: String[1]; parts: s::Part[*]; main: s::Part[0..1]; }
                Class s::Part { name: String[1]; opt: String[0..1]; kin: s::Part[*]; }
                Class t::V { v: String[*]; }
                Class t::P { name: String[1]; loud: String[1]; none: Boolean[1]; }
                """.replace("v: String[*];", "v: " + type + ";") + PARTS + """
                ###Mapping
                Mapping s::Tables
                (
                  *s::Src: Relational { ~mainTable [t::DB] T id: [t::DB] T.ID, name: [t::DB] T.NAME, parts: [t::DB] @J, main: [t::DB] @K }
                  *s::Part: Relational { ~mainTable [t::DB] N name: [t::DB] N.NAME, opt: [t::DB] N.OPT, kin: [t::DB] @L }
                )
                Mapping t::Up
                (
                  *t::V: Pure { ~src s::Src v: $src.name }
                  *t::P: Pure { ~src s::Part name: $src.name, loud: $src.name->toUpper(), none: $src.opt->isEmpty() }
                )
                ###Connection
                ModelChainConnection s::Chain { mappings: [ s::Tables ]; }
                RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
                ###Runtime
                Runtime t::R { mappings: [ t::Up ]; connections: [ ModelStore: [ m: s::Chain ], t::DB: [ c: t::C ] ]; }
                """.replace("~src s::Src v: $src.name }", "~src s::Src v: " + line + " }");
        try (Sessions.Session session = LaneFloor.backend().openSession()) {
            try (Fixture tables = Fixture.on(session)) {
                tables.seed(Compiler.parseModel(PARTS).elements(), Map.of("T", List.of(Fixture.cells(1, "a", 11),
                        Fixture.cells(2, "b", 21), Fixture.cells(3, "c", null)), "N", List.of(Fixture.cells(11, 1, "k1", null),
                        Fixture.cells(12, 1, "a", "O"), Fixture.cells(21, 2, "k3", "P"))));
            }
            return Lean.run(model, query, "t::R", session).rows().toString();
        }
    }
}
