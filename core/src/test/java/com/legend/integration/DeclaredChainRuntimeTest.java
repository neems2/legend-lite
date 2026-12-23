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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A runtime the model declares whose model store is a {@code ModelChainConnection}: a class its own mappings do not
 *  bind, a model-to-model mapping's source, is read through the chain's mappings. */
@org.junit.jupiter.api.extension.ExtendWith(LaneFloor.class)
class DeclaredChainRuntimeTest {

    private static final String MODEL = """
            ###Pure
            Class model::RawPerson
            {
                firstName: String[1];
                lastName: String[1];
                nick: String[0..1];
            }

            Class model::Person
            {
                fullName: String[1];
                loudNick: String[0..1];
                alias: String[0..1];
            }

            Class model::Stranger
            {
                name: String[1];
            }

            ###Relational
            Database store::RawDatabase
            (
                Table T_RAW_PERSON
                (
                    ID INTEGER PRIMARY KEY,
                    FIRST_NAME VARCHAR(100) NOT NULL,
                    LAST_NAME VARCHAR(100) NOT NULL,
                    NICK VARCHAR(100)
                )
            )

            ###Mapping
            Mapping model::RawMapping
            (
                model::RawPerson: Relational
                {
                    ~mainTable [store::RawDatabase] T_RAW_PERSON
                    firstName: [store::RawDatabase] T_RAW_PERSON.FIRST_NAME,
                    lastName: [store::RawDatabase] T_RAW_PERSON.LAST_NAME,
                    nick: [store::RawDatabase] T_RAW_PERSON.NICK
                }
            )

            Mapping model::PersonMapping
            (
                model::Person: Pure
                {
                    ~src model::RawPerson
                    fullName: $src.firstName + ' ' + $src.lastName,
                    loudNick: $src.nick->map(n | $n->toUpper())
                }
            )

            ###Connection
            RelationalDatabaseConnection store::TestConnection
            {
                type: DuckDB;
                specification: DuckDB { };
                auth: Test;
            }

            ModelChainConnection model::RawChain
            {
                mappings: [ model::RawMapping ];
            }

            ###Runtime
            Runtime test::ChainRuntime
            {
                mappings: [ model::PersonMapping ];
                connections:
                [
                    ModelStore: [ chain: model::RawChain ],
                    store::RawDatabase: [ environment: store::TestConnection ]
                ];
            }
            """;

    private Sessions.Session connection;

    @BeforeEach
    void setUp() {
        connection = LaneFloor.backend().openSession();
        try (Fixture stmt = Fixture.on(connection)) {
            stmt.execute("CREATE TABLE T_RAW_PERSON (ID INTEGER PRIMARY KEY, FIRST_NAME VARCHAR(100),"
                    + " LAST_NAME VARCHAR(100), NICK VARCHAR(100))");
            stmt.execute("INSERT INTO T_RAW_PERSON VALUES (1, 'John', 'Smith', 'js')");
            stmt.execute("INSERT INTO T_RAW_PERSON VALUES (2, 'Jane', 'Doe', NULL)");
        }
    }

    @AfterEach
    void tearDown() {
        if (connection != null) {
            connection.close();
        }
    }

    private List<String> names(String query) {
        Lean.Result result = Lean.run(MODEL, query, "test::ChainRuntime", connection);
        return result.rows().stream().map(r -> r.get(0).toString()).sorted().toList();
    }

    @Test
    void theSourceOfTheRuntimesMappingIsReadThroughItsChain() {
        assertEquals(List.of("Jane Doe", "John Smith"),
                names("model::Person.all()->project(~[fullName: x | $x.fullName])"));
    }

    @Test
    void underAnExplicitMappingToo() {
        assertEquals(List.of("Jane Doe", "John Smith"),
                names("model::Person.all()->project(~[fullName: x | $x.fullName])"
                        + "->from(model::PersonMapping, test::ChainRuntime)"));
    }

    @Test
    void aClassNeitherTheRuntimesMappingsNorItsChainBindsIsRefused_namingBoth() {
        RuntimeException e = assertThrows(RuntimeException.class,
                () -> names("model::Stranger.all()->project(~[name: x | $x.name])"));
        assertTrue(e.getMessage().contains("has 0 mappings binding class 'model::Stranger'"), e.getMessage());
        assertTrue(e.getMessage().contains("its ModelChainConnection [model::RawMapping] has 0 binders"),
                e.getMessage());
    }

    /** {@code loudNick}'s binding is one the composition does not make yet. When it does, put here another it
     *  refuses: the rule is that such a binding is never read as an unmapped property, which a graph gives as null. */
    @Test
    void aGraphRefusesABindingTheCompositionCouldNotMake_whereAnUnmappedPropertyIsNull() {
        assertThrows(NotImplementedException.class, () -> Lean.run(MODEL,
                "model::Person.all()->graphFetch(#{ model::Person { fullName, loudNick } }#)"
                        + "->serialize(#{ model::Person { fullName, loudNick } }#)", "test::ChainRuntime", connection));
        Lean.Result unmapped = Lean.run(MODEL,
                "model::Person.all()->graphFetch(#{ model::Person { fullName, alias } }#)"
                        + "->serialize(#{ model::Person { fullName, alias } }#)", "test::ChainRuntime", connection);
        assertTrue(unmapped.json().contains("\"alias\":null"), unmapped.json());
    }
}
