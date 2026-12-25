// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.legend.error.NotImplementedException;
import com.legend.exec.Sessions;
import com.legend.testbackend.Fixture;
import com.legend.testing.LaneFloor;
import com.legend.testing.Lean;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** A graph fetch of a list a class mapped in Pure holds: one list an object, of what is there. Each answer is
 *  legend-engine 4.145.0's own to the same fetch, over tables and over documents. */
@ExtendWith(LaneFloor.class)
class ModelToModelListsTest {

    /** A model whose set gives {@code v} the value {@code %2$s}, a property of type {@code %1$s}. */
    private static final String MODEL = """
            ###Pure
            Class s::Src { id: Integer[1]; name: String[1]; opt: String[0..1]; parts: s::Part[*]; main: s::Part[0..1]; }
            Class s::Part { name: String[1]; opt: String[0..1]; %3$s }
            Class s::Sub { deep: String[*]; }
            Class t::V { id: Integer[1]; v: %1$s; }
            Class t::P { name: String[1]; }
            ###Relational
            Database t::DB
            (
              Table T (ID INTEGER PRIMARY KEY, NAME VARCHAR(20), OPT VARCHAR(20), M INTEGER)
              Table N (ID INTEGER PRIMARY KEY, TID INTEGER, NAME VARCHAR(20), OPT VARCHAR(20))
              Join J(T.ID = N.TID) Join K(T.M = N.ID)
            )
            ###Mapping
            Mapping t::Up ( *t::V: Pure { ~src s::Src id: $src.id, v: %2$s } *t::P: Pure { ~src s::Part name: $src.name } )
            """;
    private static final String TABLES = """
            ###Mapping
            Mapping s::Tables
            (
              *s::Src: Relational { ~mainTable [t::DB] T id: [t::DB] T.ID, name: [t::DB] T.NAME, opt: [t::DB] T.OPT, parts: [t::DB] @J, main: [t::DB] @K }
              *s::Part: Relational { ~mainTable [t::DB] N name: [t::DB] N.NAME, opt: [t::DB] N.OPT }
            )
            ###Connection
            ModelChainConnection s::Chain { mappings: [ s::Tables ]; }
            RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime t::R { mappings: [ t::Up ]; connections: [ ModelStore: [ m: s::Chain ], t::DB: [ c: t::C ] ]; }
            """;
    private static final String DOCUMENTS = """
            ###Connection
            JsonModelConnection s::J { class: s::Src; url: 'data:application/json,[
              {"id":1,"name":"a","opt":"x","parts":[{"name":"k1","tags":["t1","t2"],"subs":[{"deep":["d1"]},{"deep":["d2","d3"]},{}]},{"name":"a","opt":"O"}],"main":{"name":"k1","tags":["u1","u2"]}},
              {"id":2,"name":"b","parts":[{"name":"k3","opt":"P"}],"main":{"name":"k3","opt":"P"}},{"id":3,"name":"c","opt":"y","parts":[]}]'; }
            RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime t::R { mappings: [ t::Up ]; connections: [ t::DB: [ c: t::C ], ModelStore: [ j: s::J ] ]; }
            """;
    private static final Map<String, List<List<String>>> ROWS = Map.of(
            "T", List.of(Fixture.cells(1, "a", "x", 11), Fixture.cells(2, "b", null, 21), Fixture.cells(3, "c", "y", null)),
            "N", List.of(Fixture.cells(11, 1, "k1", null), Fixture.cells(12, 1, "a", "O"), Fixture.cells(21, 2, "k3", "P")));

    enum Held {
        IN_TABLES, IN_DOCUMENTS;

        /** What the three objects' {@code v} is, where it is {@code value}. */
        String v(String type, String value) {
            String model = MODEL.formatted(type, value, this == IN_DOCUMENTS ? "tags: String[*]; subs: s::Sub[*];" : "")
                    + (this == IN_TABLES ? TABLES : DOCUMENTS);
            String tree = "t::V{" + (type.startsWith("t::") ? "v{name}" : "v") + "}";
            try (Sessions.Session session = LaneFloor.backend().openSession()) {
                if (this == IN_TABLES) {
                    try (Fixture tables = Fixture.on(session)) {
                        tables.seed(com.legend.Compiler.parseModel(model).elements(), ROWS);
                    }
                }
                return Lean.run(model, "t::V.all()->sortBy(x|$x.id)->graphFetch(#{" + tree + "}#)->serialize(#{" + tree + "}#)",
                        "t::R", session).rows().toString().replace("\"", "").replace("{v:", "").replace("name:", "");
            }
        }
    }

    @ParameterizedTest
    @EnumSource
    void aValueThatIsNotThereIsNoElement(Held held) {
        assertEquals("[[[O]}], [[P]}], [[]}]]", held.v("String[*]", "$src.parts.opt"));
        assertEquals("[[[O]}], [[P]}], [[]}]]", held.v("String[*]", "$src.parts->map(p|$p.opt)"));
    }

    @ParameterizedTest
    @EnumSource
    void oneValueOfAPropertyOfManyIsItsList(Held held) {
        assertEquals("[[[a]}], [[b]}], [[c]}]]", held.v("String[*]", "$src.name"));
        assertEquals("[[[x]}], [[]}], [[y]}]]", held.v("String[*]", "$src.opt"));
        assertEquals("[[[k1]}], [[k3]}], [[]}]]", held.v("String[*]", "$src.main.name"));
        assertEquals("[[[]}], [[P]}], [[]}]]", held.v("String[*]", "$src.main.opt"));
    }

    @ParameterizedTest
    @EnumSource
    void aConditionOfTheOwnerIsOfTheWholeList(Held held) {
        assertEquals("[[[k1,a]}], [[]}], [[]}]]", held.v("String[*]", "if($src.id == 1, |$src.parts.name, |[])"));
        for (String when : List.of("$src.id == 1", "$src.parts->size() == 2", "$src.parts->exists(p|$p.name == 'k1')")) {
            assertEquals("[[[{k1},{a}]}], [[]}], [[]}]]", held.v("t::P[*]", "if(" + when + ", |$src.parts, |[])"), when);
        }
        assertEquals("[[[{k1},{a}]}], [[]}], [[]}]]", held.v("t::P[*]", "$src.parts->filter(p|$src.id == 1)"));
        assertEquals("[[[{k1},{a}]}], [[{k3}]}], [[]}]]", held.v("t::P[*]", "if($src.main->isNotEmpty(), |$src.parts, |[])"));
        assertEquals("[[{k1}}], [null}], [null}]]", held.v("t::P[0..1]", "if($src.id == 1, |$src.main, |[])"));
    }

    /** legend-engine answers each. */
    @ParameterizedTest
    @EnumSource
    void whatObjectsAndTheirOwnerSayTogetherIsRefusedByName(Held held) {
        for (var asked : Map.of("$src.parts->filter(p|$p.name != $src.name)", "t::P[*]",
                "$src.parts->map(p|$p.name + $src.name)", "String[*]",
                "$src.name->concatenate($src.parts.name)", "String[*]",
                "$src.name->map(n|$src.parts.name)", "String[*]",
                "if($src.id == 1, |$src.parts, |$src.main)", "t::P[*]").entrySet()) {
            assertThrows(NotImplementedException.class, () -> held.v(asked.getValue(), asked.getKey()), asked.getKey());
        }
    }

    /** The lists that objects inside a document each hold are one list, as those of a class's to-many property are. */
    @Test
    void theListsOfADocumentsObjectsAreOneList() {
        assertEquals("[[[t1,t2]}], [[]}], [[]}]]", Held.IN_DOCUMENTS.v("String[*]", "$src.parts.tags"));
        assertEquals("[[[t1,t2]}], [[]}], [[]}]]", Held.IN_DOCUMENTS.v("String[*]", "$src.parts->map(p|$p.tags)"));
        assertEquals("[[[u1,u2]}], [[]}], [[]}]]", Held.IN_DOCUMENTS.v("String[*]", "$src.main.tags"));
        assertEquals("[[[d1,d2,d3]}], [[]}], [[]}]]", Held.IN_DOCUMENTS.v("String[*]", "$src.parts.subs.deep"));
        assertEquals("[[[k1]}], [[]}], [[]}]]", Held.IN_DOCUMENTS.v("String[*]", "$src.parts->filter(p|$p.tags->contains('t1')).name"));
        // a count of them is not read yet, and is never the count of the objects
        NotImplementedException refused = assertThrows(NotImplementedException.class,
                () -> Held.IN_DOCUMENTS.v("Integer[1]", "$src.parts.tags->size()"));
        assertTrue(refused.getMessage().contains("tags"), refused.getMessage());
    }
}
