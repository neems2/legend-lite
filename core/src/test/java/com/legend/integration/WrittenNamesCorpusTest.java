// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import com.legend.Compiler;
import com.legend.compiler.element.ModelContext;
import com.legend.compiler.element.TypedFunction;
import com.legend.compiler.spec.BodyWriter;
import com.legend.compiler.spec.SpecCompiler;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * WHAT LITE WRITES NAMES ONLY WHAT IS THERE, OVER THE STRESS CORPUS: every function the corpus's mappings and views are
 * written as compiles, so each table, column, class, property and function its writer named was found.
 */
class WrittenNamesCorpusTest {

    @Test
    void everyFunctionLiteWritesCompiles() throws Exception {
        ModelContext ctx = Compiler.buildModel(Compiler.parseSources(StressCorpus.sources(List.of())).model());
        SpecCompiler compiler = new SpecCompiler(ctx);
        List<String> refused = new ArrayList<>();
        int written = 0;
        for (String fqn : ctx.functionFqns()) {
            for (TypedFunction function : ctx.findFunction(fqn)) {
                if (!(function.body().orElse(null) instanceof BodyWriter)) {
                    continue;
                }
                written++;
                try {
                    compiler.refusals(compiler.compile(function))
                            .forEach(refusal -> refused.add(fqn + ": " + refusal.atUse().getMessage()));
                } catch (RuntimeException e) {
                    refused.add(fqn + ": " + e.getMessage());
                }
            }
        }

        assertEquals(List.of(), refused);
        int functions = written;
        assertTrue(functions >= 2500, () -> "the corpus's functions lite writes: " + functions);
    }
}
