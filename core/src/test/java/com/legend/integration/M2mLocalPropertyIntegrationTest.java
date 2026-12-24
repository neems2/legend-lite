// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import com.legend.exec.Sessions;
import com.legend.testbackend.Fixture;
import com.legend.testing.LaneFloor;
import com.legend.testing.Lean;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A local property of a model-to-model mapping ({@code +tag: ...}) that has the name of one of its class's. */
@ExtendWith(LaneFloor.class)
class M2mLocalPropertyIntegrationTest {

    private static final String MODEL = """
            ###Pure
            Class l::Base { inherited: String[0..1]; }
            Class l::Src { k: String[1]; v: String[0..1]; }
            Class l::Tgt extends l::Base { k: String[1]; tag: String[0..1]; kid: l::Kid[0..1]; }
            Class l::Kid { name: String[1]; }
            Association l::Buddy { left: l::Tgt[*]; right: l::Kid[0..1]; }
            ###Relational
            Database l::DB ( Table T ( K VARCHAR(8) PRIMARY KEY, V VARCHAR(8) ) )
            ###Mapping
            Mapping l::SM ( *l::Src: Relational { ~mainTable [l::DB]T k: [l::DB]T.K, v: [l::DB]T.V } )
            Mapping l::M
            (
               *l::Tgt: Pure
               {
                  ~src l::Src
                  k: $src.k,
                  +tag: String[0..1]: $src.v,
                  +kid: l::Kid[1]: $src,
                  +inherited: String[0..1]: $src.k,
                  +onlyHere: String[1]: $src.k
               }
               *l::Kid: Pure { ~src l::Src name: $src.k }
               l::Buddy: XStore { right: $this.tag == $that.name }
            )
            ###Connection
            RelationalDatabaseConnection l::C { store: l::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ModelChainConnection l::Chain { mappings: [ l::SM ]; }
            ###Runtime
            Runtime l::R { mappings: [ l::M ]; connections: [ ModelStore: [ m: l::Chain ], l::DB: [ c: l::C ] ]; }
            """;

    @Test
    @DisplayName("answers a query of the class's own property, or of one it inherits")
    void answersTheClassesProperty() {
        try (Sessions.Session connection = LaneFloor.backend().openSession(); Fixture tables = Fixture.on(connection)) {
            tables.seed(com.legend.Compiler.parseModel(MODEL).elements(), Map.of("T", List.of(
                    List.of("a", "X"), Arrays.asList("b", null))));
            assertEquals("[[a, X, a], [b, null, b]]", Lean.run(MODEL, "|l::Tgt.all()->sortBy(t|$t.k)"
                    + "->project(~[k: t|$t.k, t: t|$t.tag, i: t|$t.inherited])", "l::R", connection).rows().toString());
            assertEquals("[[a]]", Lean.run(MODEL, "|l::Tgt.all()->filter(t|$t.tag == 'X')->project(~[k: t|$t.k])",
                    "l::R", connection).rows().toString());
        }
    }

    @Test
    @DisplayName("hands an object to its class's set, and is a cross-store key")
    void isAnObjectAndAKey() {
        try (Sessions.Session connection = LaneFloor.backend().openSession(); Fixture tables = Fixture.on(connection)) {
            tables.seed(com.legend.Compiler.parseModel(MODEL).elements(), Map.of("T", List.of(
                    List.of("a", "b"), Arrays.asList("b", null))));
            assertEquals("[[a, a], [b, b]]", Lean.run(MODEL, "|l::Tgt.all()->sortBy(t|$t.k)"
                    + "->project(~[k: t|$t.k, n: t|$t.kid.name])", "l::R", connection).rows().toString());
            assertEquals("[[a, b], [b, null]]", Lean.run(MODEL, "|l::Tgt.all()->sortBy(t|$t.k)"
                    + "->project(~[k: t|$t.k, n: t|$t.right.name])", "l::R", connection).rows().toString());
        }
    }
}
