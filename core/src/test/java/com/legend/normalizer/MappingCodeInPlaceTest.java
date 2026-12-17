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

    /** The model with its Person set replaced by {@code sets} (one set or more). */
    private static String sets(String sets) {
        return RELATIONAL.replace("*w::Person[p] : Relational { ~mainTable [w::DB] PERSON name: [w::DB] PERSON.NAME }",
                sets);
    }

    @Test
    @DisplayName("every error the compile route found when it typed every set's function, it finds, a join's at the join")
    void theCompileRouteFindsWhatTypingEverySetFound() {
        // each model and the compile route's one failure when it typed every mapping's functions (main at 8bc16670,
        // run 2026-12-17): the set's own code, its joins' conditions, its filter's, its group's keys, its local
        // properties, a join's terminal, every set of a class, an association's join (PR #334's first audit). The
        // same words, but a join's condition read by a set typed by its chains alone, named at the join chain it is
        // in, once per table it is read from
        String[][] cases = {
            {sets("*w::Person[p1] : Relational { ~mainTable [w::DB] PERSON name: plus([w::DB] PERSON.AGE, 1) }"
                    + " w::Person[p2] : Relational { ~mainTable [w::DB] PERSON name: [w::DB] PERSON.NAME }"),
                "in function 'w::M$class$w::Person': property 'name' of 'w::Person': expected String, got Integer"},
            {sets("*w::Person[p1] : Relational { ~mainTable [w::DB] PERSON name: [w::DB] PERSON.NAME }"
                    + " w::Person[p2] : Relational { ~mainTable [w::DB] PERSON name: plus([w::DB] PERSON.AGE, 1) }"),
                "in function 'w::M$class$w::Person$set$p2': property 'name' of 'w::Person': expected String, got"
                        + " Integer"},
            {person("name: plus([w::DB] PERSON.AGE, 1), age: noSuchFn([w::DB] PERSON.AGE)"),
                "in function 'w::M$class$w::Person': property 'name' of 'w::Person': expected String, got Integer"},
            {person("name: [w::DB] @PersonFirm | plus(FIRM.ID, 1)"),
                "in function 'w::M$class$w::Person': property 'name' of 'w::Person': expected String, got Integer"},
            {person("name: [w::DB] PERSON.NAME, firm: [w::DB] @PersonFirm | FIRM.ID"),
                "in function 'w::M$class$w::Person': property 'firm' of 'w::Person': expected w::Firm, got Integer"},
            {person("name: [w::DB] @PersonFirm | plus(FIRM.LEGAL, 1)"),
                "in function 'w::M$class$w::Person': no overload of 'meta::pure::functions::string::plus'"},
            {person("name: [w::DB] PERSON.NAME, firm: [w::DB] @PersonFirm").replace(
                    "Join PersonFirm(PERSON.FIRM_ID = FIRM.ID)", "Join PersonFirm(PERSON.FIRM_ID = FIRM.ID and PERSON.NAME)"),
                "in function 'w::DB$join$PERSON@PersonFirm>w::Firm': in call to 'meta::pure::functions::collection::and',"
                        + " argument 2: expected Boolean, got String"},
            {person("name: [w::DB] PERSON.NAME, firm: [w::DB] @PersonFirm").replace(
                    "Join PersonFirm(PERSON.FIRM_ID = FIRM.ID)", "Join PersonFirm(plus(PERSON.NAME, 1) = FIRM.ID)"),
                "in function 'w::DB$join$PERSON@PersonFirm>w::Firm': no overload of 'meta::pure::functions::string::plus'"},
            {person("name: concat([w::DB] PERSON.NAME, 'x'), firm: [w::DB] @PersonFirm").replace(
                    "Join PersonFirm(PERSON.FIRM_ID = FIRM.ID)", "Join PersonFirm(plus(PERSON.NAME, 1) = FIRM.ID)"),
                "in function 'w::M$class$w::Person': no overload of 'meta::pure::functions::string::plus'"},
            {RELATIONAL.replace("Join PersonFirm(PERSON.FIRM_ID = FIRM.ID)",
                    "Join PersonFirm(PERSON.FIRM_ID = FIRM.ID and PERSON.NAME)").replace("  *w::Person[p] : Relational",
                    "  w::Emp : Relational { AssociationMapping ( firm[p, f]: [w::DB]@PersonFirm,"
                            + " staff[f, p]: [w::DB]@PersonFirm ) }\n  *w::Person[p] : Relational"),
                "in function 'w::M$assoc$w::Emp': in call to 'meta::pure::functions::collection::and', argument 2:"
                        + " expected Boolean, got String"},
            {sets("*w::Person[p] : Relational { ~groupBy([w::DB] plus(PERSON.NAME, 1)) ~mainTable [w::DB] PERSON"
                    + " name: [w::DB] PERSON.NAME }"),
                "in function 'w::M$class$w::Person': no overload of 'meta::pure::functions::string::plus'"},
            {person("name: [w::DB] PERSON.NAME, +extra: Integer[0..1]: plus([w::DB] PERSON.NAME, 1)"),
                "in function 'w::M$class$w::Person': no overload of 'meta::pure::functions::string::plus'"},
            {person("name: [w::DB] PERSON.NAME, kind: [w::DB] PERSON.K"),
                "in function 'w::M$class$w::Person': property 'kind' of 'w::Person': expected w::Kind, got String"},
            // a column decoded by another enumeration's mapping: the set's function is typed, so found
            {person("name: [w::DB] PERSON.NAME, kind: EnumerationMapping OM: [w::DB] PERSON.K")
                    .replace("Enum w::Kind { A, B }", "Enum w::Kind { A, B } Enum w::Other { X }")
                    .replace("w::Kind : EnumerationMapping KM { A: 'a', B: 'b' }",
                            "w::Kind : EnumerationMapping KM { A: 'a', B: 'b' } w::Other : EnumerationMapping OM { X: 'x' }"),
                "in function 'w::M$class$w::Person': property 'kind' of 'w::Person': expected w::Kind, got w::Other"},
        };
        for (String[] c : cases) {
            List<String> failures = compileRoute(c[0]);
            assertEquals(1, failures.size(), c[1] + " -> " + failures);
            assertTrue(failures.get(0).startsWith(c[1]), c[1] + " -> " + failures);
        }
        // what it never found stays unfound: a join no set or association reads, columns read as their properties
        // are declared
        assertEquals(List.of(), compileRoute(RELATIONAL.replace("Join PersonFirm(PERSON.FIRM_ID = FIRM.ID)",
                "Join PersonFirm(PERSON.FIRM_ID = FIRM.ID) Join Bad(PERSON.FIRM_ID = FIRM.ID and PERSON.NAME)")));
        assertEquals(List.of(), compileRoute(person("name: [w::DB] PERSON.ID, age: [w::DB] PERSON.NAME")));
    }

    @Test
    @DisplayName("a call lite does not know, in a property's formula or a filter, is refused at use, never at compile")
    void anUnknownCallIsNeverACompileError() {
        // the first failing property was the set's one failure when every set's function was typed; a call lite does
        // not know is refused at use alone, so the property after it is the one found
        assertEquals(List.of(), compileRoute(person("name: [w::DB] PERSON.NAME, age: noSuchFn([w::DB] PERSON.AGE)")));
        List<String> after = compileRoute(person("age: noSuchFn([w::DB] PERSON.AGE), name: plus([w::DB] PERSON.AGE, 1)"));
        assertEquals(1, after.size(), after.toString());
        assertTrue(after.get(0).contains("property 'name' of 'w::Person': expected String, got Integer"), after.toString());
        // a filter calling one, read by a set or not, and a filter lite cannot translate yet: refused where used
        String unknown = RELATIONAL.replace("Filter IsX(PERSON.NAME = 'x')", "Filter IsX(noSuchFn(PERSON.NAME) = 'x')");
        assertEquals(List.of(), compileRoute(unknown));
        assertEquals(List.of(), compileRoute(unknown.replace("~mainTable [w::DB] PERSON",
                "~filter [w::DB] IsX ~mainTable [w::DB] PERSON")));
        assertEquals(List.of(), compileRoute(RELATIONAL.replace("Filter IsX(PERSON.NAME = 'x')",
                "Filter IsX(variantTo(PERSON.NAME) = 'x')")));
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
    @DisplayName("a refusal lands on its property, at use: a query not reading it answers, one reading it is refused")
    void aRefusalLandsOnItsProperty() {
        String[][] shapes = {
            {"name: plus([w::DB] PERSON.AGE, 1), age: [w::DB] PERSON.AGE",
                "property 'name' of 'w::Person': expected String, got Integer"},
            {"name: [w::DB] PERSON.NAME, firm: [w::DB] PERSON.FIRM_ID, age: [w::DB] PERSON.AGE",
                "property 'firm' of 'w::Person': expected w::Firm, got Integer"},
            {"name: noSuchFn([w::DB] PERSON.NAME), age: [w::DB] PERSON.AGE",
                "property 'name' of 'w::Person' is not supported: in function 'w::M$class$w::Person': unknown function"
                        + " 'noSuchFn'"},
        };
        for (String[] shape : shapes) {
            PureModelContext ctx = (PureModelContext) Compiler.compileModel(person(shape[0]));
            // the query that does not read the refused property answers
            Compiler.query(ctx, "|w::Person.all()->project(~[age: p|$p.age])->from(w::M, w::RT)").plan("w::RT");
            // the one that reads it is refused with the typer's words, the property named
            String read = shape[1].contains("'firm'") ? "firm: p|$p.firm.legal" : "name: p|$p.name";
            RuntimeException refused = assertThrows(RuntimeException.class, () -> Compiler.query(ctx,
                    "|w::Person.all()->project(~[" + read + "])->from(w::M, w::RT)").plan("w::RT"), shape[0]);
            assertTrue(String.valueOf(refused.getMessage()).contains(shape[1]), shape[0] + " -> " + refused);
        }
    }

    @Test
    @DisplayName("valid formulas, columns and joins compile on the compile route")
    void validCodeCompiles() {
        assertEquals(List.of(), compileRoute(person(
                "name: concat([w::DB] PERSON.NAME, 'x'), age: plus([w::DB] PERSON.AGE, 1), "
                        + "firm: [w::DB] @PersonFirm, kind: EnumerationMapping KM: [w::DB] PERSON.K")));
    }

    @Test
    @DisplayName("a database filter's condition is typed once: in the function of a set whose function is typed, else in its store")
    void aFilterIsTypedInPlace() {
        String notBoolean = RELATIONAL.replace("Filter IsX(PERSON.NAME = 'x')", "Filter IsX(PERSON.NAME)");
        List<String> failures = compileRoute(notBoolean);
        assertEquals(1, failures.size(), failures.toString());
        assertTrue(failures.get(0).contains("in function 'w::DB$filter$IsX': expected Boolean, got String"),
                failures.toString());
        // the same filter, read by a set of columns: one failure, the filter's own, its set typed by its chains
        assertEquals(failures, compileRoute(notBoolean.replace("~mainTable [w::DB] PERSON",
                "~filter [w::DB] IsX ~mainTable [w::DB] PERSON")));
        // read by a set whose function is typed (a formula): one failure, where that function types it
        assertEquals(List.of("in function 'w::M$class$w::Person': expected Boolean, got String"),
                compileRoute(notBoolean.replace("~mainTable [w::DB] PERSON name: [w::DB] PERSON.NAME",
                        "~filter [w::DB] IsX ~mainTable [w::DB] PERSON name: concat([w::DB] PERSON.NAME, 'x')")));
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
