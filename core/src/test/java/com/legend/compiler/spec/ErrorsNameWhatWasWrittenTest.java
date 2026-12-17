package com.legend.compiler.spec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.legend.compiler.spec.edition.Edition;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * A body's compile error names what the user wrote -- the derived property, the constraint, the constraint's message,
 * the view, the service's query -- never the function lite lifts it to ({@code <owner>$prop$<name>} and the like), and
 * writes a value as Pure text, never as Java records; and a compile error records no Java stack (the typer's hotspots
 * design, docs/designs/2026-12-16-typer-hotspots.md, approaches 1 and 2).
 */
class ErrorsNameWhatWasWrittenTest {

    /** The one compile error of {@code model}, checked to name no lifted function, no record and to carry no stack. */
    private static String theError(String model) {
        List<RuntimeException> failures = com.legend.Compiler.compileFailures(model, Edition.LITE);
        assertEquals(1, failures.size(), () -> "one error expected: " + failures);
        RuntimeException e = failures.get(0);
        String m = String.valueOf(e.getMessage());
        for (String lifted : List.of("$prop$", "$constraint$", "$constraintMsg$", "$view$", "$query")) {
            assertFalse(m.contains(lifted), () -> "names a lifted function (" + lifted + "): " + m);
        }
        assertFalse(m.contains("AppliedFunction["), () -> "writes Java records: " + m);
        assertEquals(0, e.getStackTrace().length, () -> "a compile error records no stack: " + e);
        return m;
    }

    @Test
    void aDerivedPropertysErrorNamesTheProperty() {
        String m = theError("Class a::B\n{\n  x: Integer[1];\n  d() { $this.x->noSuchFunction() }: Integer[1];\n}\n");
        assertTrue(m.startsWith("in derived property 'd' of a::B: "), m);
    }

    @Test
    void aConstraintsErrorNamesTheConstraint() {
        String m = theError("Class a::B\n[\n  c1: $this.x->noSuchFunction()\n]\n{\n  x: Integer[1];\n}\n");
        assertTrue(m.startsWith("in constraint 'c1' of a::B: "), m);
    }

    @Test
    void aConstraintMessagesErrorNamesTheConstraint() {
        String m = theError("Class a::B\n[\n  c1\n  (\n    ~function: $this.x > 0\n"
                + "    ~message: $this.x->noSuchFunction()\n  )\n]\n{\n  x: Integer[1];\n}\n");
        assertTrue(m.startsWith("in the message of constraint 'c1' of a::B: "), m);
    }

    @Test
    void aValueOfTheWrongTypeIsWrittenAsPure() {
        String m = theError("Class a::P\n{\n  name: String[1];\n}\n"
                + "function a::f(): a::P[1]\n{\n  ^a::P(name = 1 + 2)\n}\n");
        assertEquals("in function 'a::f': property 'name' of 'a::P': expected String, got Integer (value: 1 + 2)", m);
    }

    @Test
    void aValueThePrinterCannotWriteIsLeftOutAndTheErrorStands() {
        // a function type: no rule of the composer's yet (a model with one is lite's own grammar, which this file's
        // models stay out of) -- the value is left out, and the user's error, framed, stands (#329's second audit)
        com.legend.protocol.spec.ValueSpecification fn = new com.legend.protocol.spec.TypeAnnotation.Named(
                new com.legend.protocol.TypeExpression.FunctionType(List.of(),
                        new com.legend.protocol.TypeExpression.TypedParameter(
                                new com.legend.protocol.TypeExpression.NameRef("String", null),
                                com.legend.protocol.Multiplicity.Concrete.PURE_ONE)));
        assertEquals("", NewChecker.writtenValue(fn));
    }

    @Test
    void aViewsErrorNamesTheView() {
        String m = theError("Class a::C\n{\n  x: Integer[1];\n}\n"
                + "###Relational\nDatabase a::Db\n(\n  Table T (X INTEGER, Y VARCHAR(10))\n"
                + "  View V ( a: noSuchFunction(T.X) )\n)\n");
        assertTrue(m.startsWith("in view 'V' of a::Db: "), m);
    }

    @Test
    void aServicesQueryErrorNamesTheService() {
        String m = theError("Class a::C\n{\n  x: Integer[1];\n}\n"
                + "###Relational\nDatabase a::Db\n(\n  Table T (X INTEGER, Y VARCHAR(10))\n)\n"
                + "###Mapping\nMapping a::M\n(\n  a::C: Relational\n  {\n    ~mainTable [a::Db]T\n    x: [a::Db]T.X\n  }\n)\n"
                + "###Connection\nRelationalDatabaseConnection a::Conn { store: a::Db; type: DuckDB; specification: DuckDB { };"
                + " auth: Test; }\n"
                + "###Runtime\nRuntime a::R { mappings: [ a::M ]; connections: [ a::Db: [ db: a::Conn ] ]; }\n"
                + "###Service\nService a::S\n{\n  pattern: '/x';\n  documentation: '';\n  autoActivateUpdates: true;\n"
                + "  execution: Single\n  {\n    query: |a::C.all()->noSuchFunction();\n    mapping: a::M;\n"
                + "    runtime: a::R;\n  }\n}\n");
        assertTrue(m.startsWith("in the query of service a::S: "), m);
    }
}
