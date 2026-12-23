// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.normalizer;

import com.legend.Compiler;
import com.legend.compiler.element.ModelContext;
import com.legend.compiler.spec.edition.Edition;
import com.legend.parser.GrammarLevel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Rules of an expression legend-pure's compiler holds and legend-engine's does not: legend-pure's edition and lite's
 * refuse the model, legend-engine's compiles it and refuses the first query that reads the value (register
 * {@code pure-only-rules-at-use}). An edge's test: the two upstream editions are installed with the edge.
 */
@DisplayName("what legend-pure alone refuses of an expression, legend-engine's edition refuses where a query reads it")
class PureOnlyRulesByEditionTest {

    private static final String CLASSES = """
            Class m::S { i: Integer[1]; }
            Class m::T extends m::S { j: Integer[1]; }
            Class m::A { p: String[1]; f: Float[1]; s: m::S[0..1]; d(x: String[1]) { $this.p + $x }: String[1]; e() { 1 }: Integer[1]; }
            Class m::W { t: m::T[1]; }
            Enum m::E { a }
            """;

    private static List<RuntimeException> failures(Edition edition, String model) {
        return Compiler.compileFailures(model,
                edition == Edition.ENGINE ? GrammarLevel.LEGEND_ENGINE : GrammarLevel.LEGEND_LITE, edition);
    }

    private static void refusedOn(List<Edition> editions, String words, String model) {
        for (Edition edition : Edition.values()) {
            List<RuntimeException> failures = failures(edition, model);
            if (!editions.contains(edition)) {
                assertEquals(List.of(), failures, edition + ": " + model);
            } else {
                assertTrue(!failures.isEmpty() && String.valueOf(failures.get(0).getMessage()).contains(words),
                        edition + ": '" + words + "' expected of " + model + "\nsaid: " + failures);
            }
        }
    }

    private static final List<Edition> PURES = List.of(Edition.LITE, Edition.PURE);
    private static final List<Edition> EVERY = List.of(Edition.values());

    private static String function(String body) {
        return CLASSES + "function m::f(a: m::A[1], os: String[0..1]): Any[*] { " + body + " }\n";
    }

    @Test
    @DisplayName("a constructor's values: their properties, types and multiplicities, and the required ones")
    void constructors() {
        refusedOn(PURES, "property 'p' of 'm::A': expected String, got Integer", function("^m::A(p = 1, f = 1.0)"));
        refusedOn(PURES, "property 'f' of 'm::A': expected Float, got Integer", function("^m::A(p = 'a', f = 1)"));
        refusedOn(PURES, "property 'p' of 'm::A' declares multiplicity", function("^m::A(p = $os, f = 1.0)"));
        refusedOn(PURES, "property 'i' of 'm::S': expected Integer, got String",
                function("^m::A(p = 'a', f = 1.0, s = ^m::S(i = 'x'))"));
        refusedOn(PURES, "property 't' of 'm::W': expected m::T, got m::S", function("^m::W(t = ^m::S(i = 1))"));
        refusedOn(PURES, "Missing value(s) for required property 'f'", function("^m::A(p = 'a')"));
        refusedOn(PURES, "class 'm::A' has no property 'zz'", function("^m::A(p = 'a', f = 1.0, zz = 1)"));
        refusedOn(PURES, "unknown class 'm::E' in ^m::E", function("^m::E()"));
        refusedOn(PURES, "property 'p' of 'm::A': expected String, got Integer",
                CLASSES + "Class m::Q { x() { ^m::A(p = 1, f = 1.0) }: m::A[1]; }");
    }

    @Test
    @DisplayName("a derived property's arguments, and a stored property's")
    void argumentsOfAProperty() {
        refusedOn(PURES, "in call to 'm::A$prop$d', argument 2: expected String, got Integer", function("$a.d(1)"));
        refusedOn(PURES, "in call to 'm::A$prop$d', argument 2", function("$a.d($os)"));
        refusedOn(PURES, "in call to 'm::A$prop$d', argument 2", function("$a.d(1) + 'x'"));
        refusedOn(PURES, "in call to 'm::A$prop$d', argument 2", function("[$a, $a].d(1)"));
        refusedOn(PURES, "no qualified property 'd' with 2 argument(s) on 'm::A'", function("$a.d('x', 'y')"));
        refusedOn(PURES, "no qualified property 'e' with 1 argument(s) on 'm::A'", function("$a.e(1)"));
        refusedOn(PURES, "no qualified property 'p' with 1 argument(s) on 'm::A'", function("$a.p('x')"));
        refusedOn(PURES, "in call to 'm::A$prop$d', argument 2", function("#/m::A/d(1)#"));
        refusedOn(PURES, "no qualified property 'd' with 2 argument(s) on 'm::A'", function("#/m::A/d('x', 'y')#"));
        refusedOn(PURES, "no qualified property 'p' with 1 argument(s) on 'm::A'", function("#/m::A/p('x')#"));
    }

    @Test
    @DisplayName("a property's default value, and how many Booleans a constraint gives")
    void defaultsAndConstraints() {
        refusedOn(PURES, "in default value of property 'p' of m::Q: declares return type String but body returns Integer",
                "Class m::Q { p: String[1] = 1; }");
        refusedOn(PURES, "in default value of property 'p' of m::Q", "Class m::Q { p: String[1] = ['a', 'b']; }");
        // neither upstream checks a constructor inside a default, or an empty one: lite's edition alone
        refusedOn(List.of(Edition.LITE), "property 'i' of 'm::S': expected Integer, got String",
                CLASSES + "Class m::Q { p: m::S[1] = ^m::S(i = 'x'); }");
        refusedOn(List.of(Edition.LITE), "in default value of property 'p' of m::Q", "Class m::Q { p: String[1] = []; }");
        refusedOn(PURES, "in function 'm::Q$constraint$c': declares return type Boolean but body returns Boolean",
                "Class m::Q [ c: $this.b ] { b: Boolean[0..1]; }");
        refusedOn(EVERY, "in function 'm::Q$constraint$c': declares return type Boolean but body returns String",
                "Class m::Q [ c: $this.b ] { b: String[1]; }");
    }

    @Test
    @DisplayName("what both upstreams refuse beside such a value stays refused: the rest of the body is checked")
    void theRestOfTheBody() {
        refusedOn(PURES, "property 'p' of 'm::A'", function("let x = ^m::A(p = 1, f = 1.0); $x.p + 'x';"));
        for (String body : List.of("let x = ^m::A(p = 1, f = 1.0); $x->nopeNope();", "^m::A(p = 'a'->nopeNope(), f = 1.0)",
                "^m::A(p = 'a', f = 1.0, zz = 'a'->nopeNope())", "$a.d('x'->nopeNope())", "$a.d(1)->nopeNope()",
                "$a.d(1) + 2", "$a.zz(1)", "^m::Nope(p = 1)")) {
            for (Edition edition : Edition.values()) {
                assertEquals(1, failures(edition, function(body)).size(), edition + ": " + body);
            }
        }
    }

    private static final String MODEL = CLASSES + """
            Class m::P { name: String[1]; age: Integer[1]; full(x: String[1]) { $this.name + $x }: String[1]; }
            Class m::D { p: String[1] = 1; q: Integer[1]; }
            function m::wrong(): m::A[1] { ^m::A(p = 1, f = 1.0) }
            function m::fallback(): m::D[1] { ^m::D(q = 1) }
            ###Relational
            Database m::DB ( Table T ( ID INTEGER PRIMARY KEY, NAME VARCHAR(20), AGE INTEGER ) )
            ###Mapping
            Mapping m::M ( *m::P: Relational { ~mainTable [m::DB]T name: [m::DB]T.NAME, age: [m::DB]T.AGE } )
            ###Connection
            RelationalDatabaseConnection m::C { store: m::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime m::RT { mappings: [ m::M ]; connections: [ m::DB: [ c: m::C ] ]; }
            """;

    @Test
    @DisplayName("on legend-engine's edition the query that reads the value is refused, and one that does not answers")
    void theQueryThatReadsTheValueIsRefused() {
        assertEquals(List.of(), failures(Edition.ENGINE, MODEL));
        ModelContext ctx = Compiler.compileModel(MODEL);
        String persons = "|m::P.all()->project(~[n: x|%s])->from(m::M, m::RT)";
        for (String[] read : new String[][] {
                {"|m::wrong().p", "in function 'm::wrong': property 'p' of 'm::A': expected String, got Integer"},
                {"|m::wrong()", "in function 'm::wrong': property 'p' of 'm::A': expected String, got Integer"},
                {"|m::fallback().p", "in function 'm::fallback': property 'p' of 'm::D': expected String, got Integer"},
                {persons.formatted("$x.full(1)"), "in call to 'm::P$prop$full', argument 2: expected String, got Integer"},
                {persons.formatted("$x.name('q')"), "no qualified property 'name' with 1 argument(s) on 'm::P'"}}) {
            RuntimeException refused = assertThrows(RuntimeException.class, () -> plan(ctx, read[0]), read[0]);
            assertTrue(String.valueOf(refused.getMessage()).startsWith(read[1]), read[0] + ": " + refused.getMessage());
        }
        for (String other : List.of("|m::wrong().f", "|m::fallback().q", persons.formatted("$x.full('!')"))) {
            plan(ctx, other);
        }
    }

    private static void plan(ModelContext ctx, String query) {
        Compiler.query(ctx, query).inEdition(Edition.ENGINE).executionPlan("m::RT");
    }
}
