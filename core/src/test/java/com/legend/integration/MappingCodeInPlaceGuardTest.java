// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import com.legend.Compiler;
import com.legend.compiler.element.PureModelContext;
import com.legend.compiler.spec.CompiledFunction;
import com.legend.compiler.spec.SpecCompiler;
import com.legend.compiler.spec.edition.Edition;
import com.legend.compiler.spec.typed.TypedRefusal;
import com.legend.model.FunctionDefinition;
import com.legend.model.MappingExpansion;
import com.legend.model.SynthHat;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * THE CHECK IN PLACE's GUARD (the normalizer on demand, step 2b; the design's "a comparison over the corpus, on every
 * push", {@code docs/designs/2026-12-16-normalizer-on-demand.md}): over the stress corpus, every mapping expanded, and
 * each set's and association's function checked against what the compile route's check ({@code MappingExpansion#check},
 * {@code normalizer.MappingCodeInPlace}) did with it --
 * <ul>
 *   <li>a function the check types is the function the expansion writes, equal record for record: the check reads the
 *       mapping's code through the expansion's own synthesis, never a translation of its own;</li>
 *   <li>the function of a set the check types by its join chains alone types clean, no property refused (but a call
 *       lite does not know, refused at use on every route): it holds no other code the typer can refuse, so the
 *       compile route lost no error by typing its chains alone.</li>
 * </ul>
 */
class MappingCodeInPlaceGuardTest {

    @Test
    @DisplayName("the check types each set's function as the expansion writes it, and every one it leaves out types clean")
    void theCheckLosesNoErrorOverTheCorpus() throws Exception {
        PureModelContext ctx = (PureModelContext) Compiler.compileModel(StressCorpus.model());
        SpecCompiler specs = new SpecCompiler(ctx, Edition.LITE);
        int checkedSets = 0;
        int leftOut = 0;
        List<String> unclean = new ArrayList<>();
        for (MappingExpansion x : ctx.index().orElseThrow().records()) {
            Map<String, FunctionDefinition> checked = new HashMap<>();
            x.check().functions().forEach(f -> checked.put(f.qualifiedName(), f));
            List<FunctionDefinition> written;
            try {
                written = x.expand().functions();
            } catch (com.legend.error.NotImplementedException gap) {
                // a mapping lite cannot expand yet: no function to compare
                continue;
            }
            for (FunctionDefinition f : written) {
                if (f.synthesizedFrom() == null || (f.synthesizedFrom().hat() != SynthHat.CLASS
                        && f.synthesizedFrom().hat() != SynthHat.ASSOC)) {
                    continue;
                }
                FunctionDefinition own = checked.get(f.qualifiedName());
                if (own != null) {
                    assertEquals(f, own, "the check wrote " + f.qualifiedName() + " otherwise than the expansion");
                    checkedSets++;
                    continue;
                }
                leftOut++;
                try {
                    CompiledFunction typed = specs.compile(ctx.signatureOf(f));
                    for (TypedRefusal refused : TypedRefusal.in(typed.body())) {
                        if (!refused.unsupported()) {
                            unclean.add(f.qualifiedName() + ": " + refused.error().getMessage());
                        }
                    }
                } catch (RuntimeException e) {
                    // a call lite does not know, or what it cannot type yet, is refused at use on every route: no
                    // compile error to lose
                    if (!com.legend.error.UnknownFunctionException.in(e)
                            && !(e instanceof com.legend.error.NotImplementedException)) {
                        unclean.add(f.qualifiedName() + ": " + e.getMessage());
                    }
                }
            }
        }
        assertEquals(List.of(), unclean, "functions the check left out that the typer refuses");
        // the corpus exercises both: the sets that carry code, and the many that read columns alone
        assertTrue(checkedSets > 50, "the check typed " + checkedSets + " functions of the corpus");
        assertTrue(leftOut > 200, "the check left out " + leftOut + " functions of the corpus");
    }
}
