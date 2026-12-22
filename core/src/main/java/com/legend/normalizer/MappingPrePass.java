// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.normalizer;

import com.legend.compiler.ModelBuilder;
import com.legend.error.LegendCompileException;
import com.legend.error.ModelException;
import com.legend.error.NotImplementedException;
import com.legend.model.ClassMapping;
import com.legend.model.LegacyMappingDefinition;
import com.legend.model.MappingDefinition;
import com.legend.model.PackageableElement;
import com.legend.model.ParsedModel;
import com.legend.model.PropertyMapping;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Phase E's PRE-PASS over every legacy mapping, run to completion for ALL
 * mappings before any synthesis (T4.1 step 2): the JSON-connection
 * identity sets (formerly the index's runtime cross-bake), the M2M cycle
 * check, the sets' own declared-key text, {@code extends} flattening,
 * implicit same-extent inheritance, import-scope store-ref qualification
 * and the implicit Operation sets for routed targets &mdash; ONE construction
 * per mapping (B3.3): every step rewrites the {@link ResolvedMapping} under
 * construction and asks its closure questions of that record. Whether a
 * class is mapped FOR a mapping is the ledger's closure-local answer
 * ({@link MappingLedger#isMapped}); no graph-wide fact exists, so a
 * mapping's synthesis never depends on which mappings normalized before it.
 */
final class MappingPrePass {

    private MappingPrePass() {}

    /** Pre-pass every legacy mapping of {@code parsed}, element order, then
     * build every mapping's RESOLVED record over the graph-wide facts. A
     * mapping whose pre-pass fails is walled under a tolerant build (and
     * absent from the result) or thrown under a strict one &mdash; exactly
     * the driver's own per-mapping discipline. */
    static Map<String, ResolvedMapping> run(ParsedModel parsed, ModelBuilder model,
            java.util.@com.legend.base.Nullable Map<String, String> wallSink, LiftedViews views) {
        Map<String, ResolvedMapping> pre = new LinkedHashMap<>();
        Map<String, MappingValidation.Findings> validated = new HashMap<>();
        for (PackageableElement el : parsed.elements()) {
            if (!(el instanceof LegacyMappingDefinition md)) {
                continue;
            }
            try {
                pre.put(md.qualifiedName(), MappingNormalizer.withElement(
                        md.qualifiedName(), () -> {
                            ResolvedMapping r = prePass(md, model, views);
                            // VALIDATION before synthesis (step 5): the
                            // translator records every invalid set; THE
                            // DRIVER'S policy (B4) — a strict build rejects
                            // the first, a module build poisons them (by set
                            // id: the record survives the construction steps
                            // that rebuild the sets)
                            MappingValidation.Findings found = MappingValidation.run(r, model);
                            if (wallSink == null && found.first() != null) {
                                throw found.first();
                            }
                            validated.put(md.qualifiedName(), found);
                            return r;
                        }));
            } catch (ModelException e) {
                wall(e, wallSink);
            }
        }
        // the record's reference and structure checks (the normalizer on demand, step 1), once EVERY mapping is
        // pre-passed: they read the closure's mapped classes from the complete pre-passed map, as the expansion's
        // ledger does, and come after every mapping's own pre-pass error, as the expansion's errors did. A strict
        // build rejects the first in the record's order; a module build poisons a set by id, an association
        // mapping by position.
        Map<String, ResolvedMapping> out = new LinkedHashMap<>();
        for (Map.Entry<String, ResolvedMapping> entry : pre.entrySet()) {
            String name = entry.getKey();
            ResolvedMapping r = entry.getValue();
            try {
                out.put(name, MappingNormalizer.withElement(name, () -> {
                    MappingValidation.Findings found = MappingValidation.record(r, model, pre,
                            java.util.Objects.requireNonNull(validated.get(name)));
                    if (wallSink == null && found.first() != null) {
                        throw found.first();
                    }
                    Map<String, String> reasons = new LinkedHashMap<>();
                    found.sets().forEach((setId, e) -> reasons.put(setId, String.valueOf(e.getMessage())));
                    Map<Integer, String> associationReasons = new LinkedHashMap<>();
                    found.associations().forEach((i, e) ->
                            associationReasons.put(i, String.valueOf(e.getMessage())));
                    return r.withInvalid(reasons, associationReasons,
                            java.util.Objects.requireNonNull(found.expansionMapping()));
                }));
            } catch (ModelException e) {
                wall(e, wallSink);
            }
        }
        return out;
    }

    /** A mapping's own error: walled under a tolerant build, thrown under a strict one. */
    private static void wall(ModelException e, java.util.@com.legend.base.Nullable Map<String, String> wallSink) {
        if (wallSink == null || e.element() == null) {
            throw e;
        }
        wallSink.putIfAbsent(e.element(), String.valueOf(e.getMessage()).split("\n")[0]);
    }

    private static ResolvedMapping prePass(LegacyMappingDefinition authored, ModelBuilder model,
            LiftedViews views) {
        LegacyMappingDefinition surface = MappingClosures.of(model).surface(authored);
        detectM2MCycles(surface);
        // the sets' OWN key text, captured BEFORE the extends pre-pass
        // merges the parent's in (metamodel facts, ClassBinding.declared)
        Map<String, MappingDefinition.ClassBinding.DeclaredKeys> declaredKeys = new HashMap<>();
        for (ClassMapping cm0 : surface.classMappings()) {
            if (cm0 instanceof ClassMapping.Relational r0) {
                declaredKeys.put(SetKeyFacts.setKey(r0), SetKeyFacts.declaredKeysOf(r0));
            }
        }
        // ONE construction (B3.3): every step rewrites the record under
        // construction and asks its closure questions of that record
        ResolvedMapping r = new ResolvedMapping(surface, surface, declaredKeys, Map.of(),
                MappingClosures.of(model).closure(surface.qualifiedName()), views);
        r = ExtendingSets.resolve(r, model);
        r = r.withMapping(ImplicitInheritance.apply(r, model));
        // Pre-pass: IMPORT-SCOPE store-ref qualification (see
        // StoreSubstitutionRewrite.qualifyStoreRefs).
        r = r.withMapping(StoreSubstitutionRewrite.qualifyStoreRefs(r.raw(), model));
        // Pre-pass: implicit inheritance OPS for unmapped routed targets
        // (association ends, routed class-typed properties) — must precede
        // the multi-hop injection (op visibility).
        return r.withMapping(ImplicitInheritance.implicitOpsForRoutedTargets(r, model));
    }


    // ====================================================================
    // M2M cycle detection  —  rejects A.~src=B, B.~src=A (or longer) cycles
    // ====================================================================

    private static void detectM2MCycles(LegacyMappingDefinition md) {
        // Index PureClassMappings by target class FQN for fast walk.
        Map<String, ClassMapping.Pure> pureByTarget = new HashMap<>();
        for (ClassMapping cm : md.classMappings()) {
            if (cm instanceof ClassMapping.Pure pcm) {
                pureByTarget.put(pcm.className(), pcm);
            }
        }
        for (ClassMapping.Pure root : pureByTarget.values()) {
            Set<String> visiting = new LinkedHashSet<>();
            walkM2MChain(root, pureByTarget, visiting, md);
        }
    }

    private static void walkM2MChain(ClassMapping.Pure pcm,
                                    Map<String, ClassMapping.Pure> pureByTarget,
                                    Set<String> visiting, LegacyMappingDefinition md) {
        if (!visiting.add(pcm.className())) {
            throw new ModelException(LegendCompileException.Phase.NORMALIZE,
                    "Circular M2M ~src chain detected in mapping '"
                  + md.qualifiedName() + "': " + String.join(" -> ", visiting)
                  + " -> " + pcm.className());
        }
        ClassMapping.Pure next = pureByTarget.get(pcm.sourceClass());
        // SELF-SOURCED Pure mapping (~src X on X): the engine's identity/
        // pass-through idiom (XStore linkage, objectReference shared
        // mappings) — the source is the RAW upstream instance, never a
        // recursive route through the same set; a self-edge is a LEAF,
        // not a cycle (the corpus compiles these; only multi-set loops
        // are genuine ~src cycles)
        if (next != null && next != pcm) {
            walkM2MChain(next, pureByTarget, visiting, md);
        }
        visiting.remove(pcm.className());
    }
}
