// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.normalizer;

import com.legend.Compiler;
import com.legend.compiler.element.PureModelContext;
import com.legend.compiler.spec.edition.Edition;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The normalizer on demand, step 2b, the check in place ({@code docs/designs/2026-12-16-normalizer-on-demand.md},
 * amended 2026-12-17; {@link MappingCodeInPlace}): the compile route expands no mapping and types the code a mapping or
 * a store carries where it is written, as functions no index holds. Its answers are the compile route's answers when it
 * typed every mapping's functions, but where the user ruled otherwise (register relational-mapping-type-at-compile): a
 * formula calling a function nothing defines is refused when a query uses it, not at compile. The probes these come
 * from: {@code docs/records/normalizer-on-demand-2026-12-16/probes/relational-type/}.
 */
class MappingCodeInPlaceTest {

    private static final String RELATIONAL = """
            ###Pure
            Enum w::Kind { A, B }
            Class w::Person { name: String[1]; age: Integer[0..1]; kind: w::Kind[0..1]; }
            Class w::Firm { legal: String[1]; }
            Association w::Emp { firm: w::Firm[0..1]; staff: w::Person[*]; }
            ###Relational
            Database w::DB (
              Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), AGE INTEGER, FIRM_ID INTEGER, K VARCHAR(10))
              Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(100))
              Join PersonFirm(PERSON.FIRM_ID = FIRM.ID)
              Filter IsX(PERSON.NAME = 'x')
            )
            ###Mapping
            Mapping w::M (
              w::Kind : EnumerationMapping KM { A: 'a', B: 'b' }
              *w::Firm[f] : Relational { ~mainTable [w::DB] FIRM legal: [w::DB] FIRM.LEGAL }
              *w::Person[p] : Relational { ~mainTable [w::DB] PERSON name: [w::DB] PERSON.NAME }
            )
            ###Connection
            RelationalDatabaseConnection w::Conn { store: w::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime w::RT { mappings: [w::M]; connections: [ w::DB: [ c0: w::Conn ] ]; }
            """;

    /** The model with the Person set's property mappings replaced (the constant stays a whole model, which the
     *  reference parser reads: parser equivalence's own corpus). */
    private static String person(String propertyMappings) {
        return RELATIONAL.replace("~mainTable [w::DB] PERSON name: [w::DB] PERSON.NAME }",
                "~mainTable [w::DB] PERSON " + propertyMappings + " }");
    }

    private static List<String> compileRoute(String model) {
        return Compiler.compileFailures(model, Edition.LITE).stream().map(e -> String.valueOf(e.getMessage())).toList();
    }

    @Test
    @DisplayName("the five relational shapes lite knows are wrong are refused on the compile route, as before")
    void theFiveShapesAreRefusedAtCompile() {
        String[][] shapes = {
            {"name: plus([w::DB] PERSON.AGE, 1), age: [w::DB] PERSON.AGE",
                "property 'name' of 'w::Person': expected String, got Integer"},
            {"name: equal([w::DB] PERSON.NAME, 'x'), age: [w::DB] PERSON.AGE",
                "property 'name' of 'w::Person': expected String, got Boolean"},
            {"name: case(equal([w::DB] PERSON.AGE, 1), 'one', [w::DB] PERSON.AGE), age: [w::DB] PERSON.AGE",
                "property 'name' of 'w::Person': expected String, got meta::pure::metamodel::type::Any"},
            {"name: [w::DB] PERSON.NAME, firm: [w::DB] PERSON.FIRM_ID",
                "property 'firm' of 'w::Person': expected w::Firm, got Integer"},
            {"name: [w::DB] @PersonFirm, age: [w::DB] PERSON.AGE",
                "property 'name' of 'w::Person': expected String, got"},
        };
        for (String[] shape : shapes) {
            String model = person(shape[0]);
            // the model builds: the record checks names and shapes, the typer types the code
            Compiler.compileModel(model);
            List<String> failures = compileRoute(model);
            assertEquals(1, failures.size(), shape[0] + " -> " + failures);
            assertTrue(failures.get(0).contains(shape[1]), shape[0] + " -> " + failures);
        }
    }

    @Test
    @DisplayName("a formula calling a function nothing defines compiles, and a query using it is refused")
    void anUnknownFunctionIsRefusedAtUse() {
        String model = person("name: noSuchFn([w::DB] PERSON.NAME), age: [w::DB] PERSON.AGE");
        assertEquals(List.of(), compileRoute(model));
        PureModelContext ctx = (PureModelContext) Compiler.compileModel(model);
        RuntimeException refused = assertThrows(RuntimeException.class, () -> Compiler.query(ctx,
                "|w::Person.all()->project(~[name: p|$p.name])->from(w::M, w::RT)").plan("w::RT"));
        assertTrue(String.valueOf(refused.getMessage()).contains("noSuchFn"), refused.getMessage());
    }

    @Test
    @DisplayName("valid formulas, columns and joins compile on the compile route")
    void validCodeCompiles() {
        assertEquals(List.of(), compileRoute(person(
                "name: concat([w::DB] PERSON.NAME, 'x'), age: plus([w::DB] PERSON.AGE, 1), "
                        + "firm: [w::DB] @PersonFirm, kind: EnumerationMapping KM: [w::DB] PERSON.K")));
    }

    @Test
    @DisplayName("a database filter's condition is typed where the store writes it, used by a set or not")
    void aFilterIsTypedInPlace() {
        String notBoolean = RELATIONAL.replace("Filter IsX(PERSON.NAME = 'x')", "Filter IsX(PERSON.NAME)");
        List<String> failures = compileRoute(notBoolean);
        assertEquals(1, failures.size(), failures.toString());
        assertTrue(failures.get(0).contains("in function 'w::DB$filter$IsX': expected Boolean, got String"),
                failures.toString());
        // the same filter, read by a set: one failure, the filter's own
        assertEquals(failures, compileRoute(notBoolean.replace("~mainTable [w::DB] PERSON",
                "~filter [w::DB] IsX ~mainTable [w::DB] PERSON")));
        // a Boolean filter, used or not, compiles
        assertEquals(List.of(), compileRoute(RELATIONAL));
        assertEquals(List.of(), compileRoute(RELATIONAL.replace("~mainTable [w::DB] PERSON",
                "~filter [w::DB] IsX ~mainTable [w::DB] PERSON")));
    }

    private static final String M2M = """
            ###Pure
            Class w::Src { name: String[1]; age: Integer[0..1]; names: String[*]; }
            Class w::Dst { name: String[1]; age: Integer[0..1]; }
            ###Mapping
            Mapping w::M (
              *w::Dst : Pure { ~src w::Src name: $src.name, age: $src.age }
            )
            """;

    /** The M2M model with the set's source and bindings replaced (the constant stays a whole model). */
    private static String m2m(String source, String bindings) {
        return M2M.replace("~src w::Src name: $src.name, age: $src.age", "~src " + source + " " + bindings);
    }

    @Test
    @DisplayName("an M2M set's code is typed in place, against its source type")
    void anM2mSetIsTypedInPlace() {
        assertEquals(List.of(), compileRoute(m2m("w::Src", "name: $src.name, age: $src.age")));
        List<String> wrongType = compileRoute(m2m("w::Src", "name: $src.age->toOne(), age: $src.age"));
        assertEquals(1, wrongType.size(), wrongType.toString());
        assertTrue(wrongType.get(0).contains("property 'name' of 'w::Dst': expected String, got Integer"),
                wrongType.toString());
        List<String> manyToOne = compileRoute(m2m("w::Src", "name: $src.names, age: $src.age"));
        assertEquals(1, manyToOne.size(), manyToOne.toString());
        assertTrue(manyToOne.get(0).contains("property 'name' of 'w::Dst' declares multiplicity"), manyToOne.toString());
        // an unknown ~src is refused where the set's code is typed (PR #332's record leaves it to the typer)
        List<String> unknownSource = compileRoute(m2m("w::NoSuchClass", "name: 'x'"));
        assertEquals(1, unknownSource.size(), unknownSource.toString());
        assertTrue(unknownSource.get(0).contains("w::NoSuchClass"), unknownSource.toString());
    }

    @Test
    @DisplayName("the compile check writes no mapping function: a mapping's pieces are never indexed")
    void theCompileCheckIndexesNoMappingFunction() {
        PureModelContext ctx = (PureModelContext) Compiler.compileModel(m2m("w::Src", "name: $src.name, age: $src.age")
                + person("name: concat([w::DB] PERSON.NAME, 'x')")
                .replace("Mapping w::M", "Mapping w::R").replace("[w::M]", "[w::R]"));
        assertEquals(java.util.Map.of(), Compiler.compileAllBodies(ctx));
        assertEquals(Set.of(), ctx.expandedMappings());
    }
}
