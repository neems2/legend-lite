// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.normalizer;

import java.util.Map;
import java.util.Set;

/**
 * What a mapping's includes' records refused, as the including mapping reads it (the normalizer on demand, step 2a:
 * docs/records/normalizer-on-demand-2026-12-16/STEP2.md). The include closure itself is read as written, as every
 * reference by set id resolves in it; what a refusal changes is only this:
 * <ul>
 *   <li>{@code associationsOutOfView}: an included mapping's association mappings, by position, that take no part in
 *       the including mapping's view (its record refused them; or the mapping is walled, or is reached only through a
 *       walled one, and all of them are out);</li>
 *   <li>{@code lostClasses}, {@code lostAssociations}: what the includes would give the mapping that no set or
 *       association mapping it can still read gives it, each with its first refusal's words, in which the expansion
 *       refuses it in this mapping;</li>
 *   <li>{@code walledIncludes}: its direct includes walled whole, which its compiled mapping leaves out.</li>
 * </ul>
 */
record IncludedRefusals(Map<String, Set<Integer>> associationsOutOfView, Map<String, String> lostClasses,
        Map<String, String> lostAssociations, Set<String> walledIncludes) {

    static final IncludedRefusals NONE = new IncludedRefusals(Map.of(), Map.of(), Map.of(), Set.of());

    /** Whether the association mapping at {@code position} of the included mapping {@code mappingFqn} takes part in
     *  the including mapping's view. */
    boolean inView(String mappingFqn, int position) {
        Set<Integer> out = associationsOutOfView.get(mappingFqn);
        return out == null || !out.contains(position);
    }
}
