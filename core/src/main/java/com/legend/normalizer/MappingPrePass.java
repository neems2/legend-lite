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
        // The records run in include order (the normalizer on demand, step 2a), so each include's verdicts are known
        // before any mapping that includes it: a strict build rejects an include's record error before any record
        // error of a mapping that includes it; a module build's record reads what its includes refused
        // (IncludedRefusals: their refused association mappings, and a walled include's, take no part in its view;
        // what it loses to them is refused in its own name, in the refusal's words). Every record reads the classes
        // of its closure's sets that lite does not know, so its view's anchor walk never reads their sets.
        Map<String, ResolvedMapping> out = new LinkedHashMap<>();
        Map<String, Verdict> verdicts = new HashMap<>();
        Set<String> unknownClasses = unknownEmbeddingClasses(parsed, pre, model);
        for (String name : includeOrder(pre)) {
            ResolvedMapping r0 = java.util.Objects.requireNonNull(pre.get(name));
            try {
                out.put(name, MappingNormalizer.withElement(name, () -> {
                    ResolvedMapping r = (wallSink == null ? r0 : refused(r0, model, verdicts, wallSink))
                            .withUnknownClasses(unknownClasses);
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
                    verdicts.put(name, new Verdict(reasons, associationReasons));
                    return r.withInvalid(reasons, associationReasons,
                            java.util.Objects.requireNonNull(found.expansionMapping()));
                }));
            } catch (ModelException e) {
                wall(e, wallSink);
            }
        }
        // the result in element order, as before
        Map<String, ResolvedMapping> inOrder = new LinkedHashMap<>();
        for (String name : pre.keySet()) {
            ResolvedMapping r = out.get(name);
            if (r != null) {
                inOrder.put(name, r);
            }
        }
        return inOrder;
    }

    /** A mapping's record's verdicts: its refused sets by set id, its refused association mappings by position, each
     *  with its reason. */
    private record Verdict(Map<String, String> sets, Map<Integer, String> associations) {
    }

    /** The pre-passed mappings, each after the mappings it includes (depth-first in include order), else in element
     *  order. */
    private static List<String> includeOrder(Map<String, ResolvedMapping> pre) {
        List<String> order = new ArrayList<>();
        Set<String> seen = new java.util.HashSet<>();
        for (String name : pre.keySet()) {
            visitIncludes(name, pre, seen, order);
        }
        return order;
    }

    private static void visitIncludes(String name, Map<String, ResolvedMapping> pre, Set<String> seen,
            List<String> order) {
        if (!seen.add(name)) {
            return;
        }
        ResolvedMapping r = pre.get(name);
        if (r == null) {
            return;     // walled in its pre-pass, or no legacy mapping of this build
        }
        for (com.legend.model.MappingInclude inc : r.includes()) {
            visitIncludes(inc.mappingPath(), pre, seen, order);
        }
        order.add(name);
    }

    /**
     * The record's binding of the class of every relational set with an embedded block, in this build's mappings as
     * pre-passed and as written (a mapping's include closure reads the second): the classes lite does not know, each
     * looked up once (step 2a). The anchor walk reads the class of such a set only, and reads none of these.
     */
    private static Set<String> unknownEmbeddingClasses(ParsedModel parsed, Map<String, ResolvedMapping> pre,
            ModelBuilder model) {
        MappingClosures closures = MappingClosures.of(model);
        List<LegacyMappingDefinition> definitions = new ArrayList<>();
        for (ResolvedMapping r : pre.values()) {
            definitions.add(r.raw());
        }
        for (PackageableElement el : parsed.elements()) {
            if (el instanceof LegacyMappingDefinition md) {
                definitions.add(closures.surface(md));
            }
        }
        Set<String> seen = new java.util.HashSet<>();
        Set<String> unknown = new java.util.LinkedHashSet<>();
        for (LegacyMappingDefinition m : definitions) {
            for (ClassMapping cm : m.classMappings()) {
                if (cm instanceof ClassMapping.Relational rcm && embeds(rcm) && seen.add(rcm.className())
                        && model.knowledge().hierarchyClass(rcm.className()).isEmpty()) {
                    unknown.add(rcm.className());
                }
            }
        }
        return java.util.Collections.unmodifiableSet(unknown);
    }

    /** Whether {@code rcm} maps a property with an embedded block (the sets the anchor walk reads the class of). */
    private static boolean embeds(ClassMapping.Relational rcm) {
        for (PropertyMapping pm : rcm.propertyMappings()) {
            if (pm instanceof PropertyMapping.Embedded || pm instanceof PropertyMapping.OtherwiseEmbedded) {
                return true;
            }
        }
        return false;
    }

    /**
     * {@code r} reading what its includes' records refused (the normalizer on demand, step 2a; {@link
     * IncludedRefusals}): {@code r} itself where nothing in its closure was refused. An included mapping is reached
     * through the include tree as written; one reached only through a walled include is out of reach, in that
     * include's words.
     */
    private static ResolvedMapping refused(ResolvedMapping r, ModelBuilder model, Map<String, Verdict> verdicts,
            Map<String, String> walls) {
        MappingClosures closures = MappingClosures.of(model);
        String fqn = r.qualifiedName();
        if (nothingRefused(closures.closure(fqn).mappings(), verdicts, walls)) {
            return r;
        }
        // the included mappings reached through mappings no wall stops, and those reached only through a walled one
        Set<String> reached = new java.util.LinkedHashSet<>();
        reach(closures, r.includes(), verdicts, walls, reached);
        Map<String, String> outOfReach = new LinkedHashMap<>();
        for (LegacyMappingDefinition m : closures.closure(fqn).mappings()) {
            if (!reached.contains(m.qualifiedName())) {
                outOfReach.put(m.qualifiedName(), null);
            }
        }
        wallWords(closures, r.includes(), null, verdicts, walls, outOfReach, new java.util.HashSet<>());
        // the association mappings out of the view, and what still maps a class or an association
        Map<String, Set<Integer>> associationsOut = new LinkedHashMap<>();
        Set<String> stillClasses = new java.util.HashSet<>();
        Set<String> stillAssociations = new java.util.HashSet<>();
        for (ClassMapping cm : r.classMappings()) {
            stillClasses.add(cm.className());
        }
        for (com.legend.model.AssociationMapping am : r.associationMappings()) {
            stillAssociations.add(associationOf(model, fqn, am));
        }
        for (LegacyMappingDefinition m : closures.closure(fqn).mappings()) {
            String path = m.qualifiedName();
            Verdict v = verdicts.get(path);
            boolean out = outOfReach.containsKey(path);
            Set<Integer> positions = new java.util.TreeSet<>();
            for (int i = 0; i < m.associationMappings().size(); i++) {
                if (out || (v != null && v.associations().containsKey(i))) {
                    positions.add(i);
                } else {
                    stillAssociations.add(associationOf(model, path, m.associationMappings().get(i)));
                }
            }
            if (!positions.isEmpty()) {
                associationsOut.put(path, java.util.Collections.unmodifiableSet(positions));
            }
            for (ClassMapping cm : m.classMappings()) {
                if (!out && (v == null || !v.sets().containsKey(ResolvedMapping.idOf(cm)))) {
                    stillClasses.add(cm.className());
                }
            }
        }
        // what is lost, each with its first refusal's words, in the closure's order
        Map<String, String> lostClasses = new LinkedHashMap<>();
        Map<String, String> lostAssociations = new LinkedHashMap<>();
        for (LegacyMappingDefinition m : closures.closure(fqn).mappings()) {
            String path = m.qualifiedName();
            Verdict v = verdicts.get(path);
            String wall = outOfReach.get(path);
            for (ClassMapping cm : m.classMappings()) {
                String why = wall != null ? wall : v != null ? v.sets().get(ResolvedMapping.idOf(cm)) : null;
                if (why != null && !stillClasses.contains(cm.className())) {
                    lostClasses.putIfAbsent(cm.className(), why);
                }
            }
            for (int i = 0; i < m.associationMappings().size(); i++) {
                String why = wall != null ? wall : v != null ? v.associations().get(i) : null;
                String association = associationOf(model, path, m.associationMappings().get(i));
                if (why != null && !stillAssociations.contains(association)) {
                    lostAssociations.putIfAbsent(association, why);
                }
            }
        }
        Set<String> walledIncludes = new java.util.LinkedHashSet<>();
        for (com.legend.model.MappingInclude inc : r.includes()) {
            if (walled(inc.mappingPath(), verdicts, walls)) {
                walledIncludes.add(inc.mappingPath());
            }
        }
        return r.withIncludedRefusals(new IncludedRefusals(
                java.util.Collections.unmodifiableMap(associationsOut),
                java.util.Collections.unmodifiableMap(lostClasses),
                java.util.Collections.unmodifiableMap(lostAssociations),
                java.util.Collections.unmodifiableSet(walledIncludes)));
    }

    /** Whether the mapping at {@code path} was walled before its record judged it. */
    private static boolean walled(String path, Map<String, Verdict> verdicts, Map<String, String> walls) {
        return !verdicts.containsKey(path) && walls.containsKey(path);
    }

    /** The included mappings {@code includes} reach through mappings no wall stops (a walled one is not reached, nor
     *  what only it includes). */
    private static void reach(MappingClosures closures, List<com.legend.model.MappingInclude> includes,
            Map<String, Verdict> verdicts, Map<String, String> walls, Set<String> reached) {
        for (com.legend.model.MappingInclude inc : includes) {
            String path = inc.mappingPath();
            if (walled(path, verdicts, walls) || !reached.add(path)) {
                continue;
            }
            closures.surfaceAt(path).ifPresent(m -> reach(closures, m.includes(), verdicts, walls, reached));
        }
    }

    /** Each mapping out of reach with the words of the first walled include above it, depth-first in include order. */
    private static void wallWords(MappingClosures closures, List<com.legend.model.MappingInclude> includes,
            @com.legend.base.Nullable String inherited, Map<String, Verdict> verdicts, Map<String, String> walls,
            Map<String, String> outOfReach, Set<String> seen) {
        for (com.legend.model.MappingInclude inc : includes) {
            String path = inc.mappingPath();
            String below = inherited != null ? inherited
                    : walled(path, verdicts, walls)
                            ? "the included mapping '" + path + "' is refused: " + walls.get(path)
                            : null;
            if (outOfReach.containsKey(path) && below != null && outOfReach.get(path) == null) {
                outOfReach.put(path, below);
            }
            if (!seen.add(below == null ? path : path + " (refused)")) {
                continue;
            }
            java.util.Optional<LegacyMappingDefinition> surface = closures.surfaceAt(path);
            if (surface.isPresent()) {
                wallWords(closures, surface.get().includes(), below, verdicts, walls, outOfReach, seen);
            }
        }
    }

    /** An association mapping's association, by its qualified name where the model has it, else as written. */
    private static String associationOf(ModelBuilder model, String mappingFqn, com.legend.model.AssociationMapping am) {
        return AssociationSynthesis.resolveAssociation(model, mappingFqn, am)
                .map(a -> a.qualifiedName()).orElse(am.associationName());
    }

    /** Whether no mapping of {@code closure} was refused anything. */
    private static boolean nothingRefused(List<LegacyMappingDefinition> closure, Map<String, Verdict> verdicts,
            Map<String, String> walls) {
        for (LegacyMappingDefinition m : closure) {
            Verdict v = verdicts.get(m.qualifiedName());
            if (walled(m.qualifiedName(), verdicts, walls)
                    || (v != null && (!v.sets().isEmpty() || !v.associations().isEmpty()))) {
                return false;
            }
        }
        return true;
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
        // Pre-pass: flatten `extends [parentSetId]` by merging inherited
        // property mappings into each child mapping (child overrides on
        // property-name conflict; multi-level resolves recursively). See
        // docs/MAPPING_LEGACY_TO_FUNCTION.md §5.2.3.
        // ONE construction (B3.3): every step rewrites the record under
        // construction and asks its closure questions of that record
        ResolvedMapping r = new ResolvedMapping(surface, surface, declaredKeys, Map.of(),
                MappingClosures.of(model).closure(surface.qualifiedName()), views);
        r = r.withMapping(resolveExtends(r, model));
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
    // Pre-pass: extends flattening
    // ====================================================================

    /**
     * Flatten {@code extends [parentSetId]} by merging inherited property
     * mappings into each Relational child (child overrides on property
     * identity; multi-level resolves recursively). A Pure (M2M) child
     * must declare its own (the function form requires explicitness).
     */
    private static LegacyMappingDefinition resolveExtends(ResolvedMapping r,
                                                          ModelBuilder model) {
        LegacyMappingDefinition md = r.raw();
        boolean any = md.classMappings().stream().anyMatch(cm -> cm.extendsSetId() != null);
        if (!any) return md;
        // set-ids resolve within this mapping AND its includes (transitive,
        // own definitions win) — extends [set] across an include is the
        // union::extend corpus family's normal shape
        Map<String, ClassMapping> bySetId = new HashMap<>(r.visibleSets());
        List<ClassMapping> rewritten = new ArrayList<>(md.classMappings().size());
        for (ClassMapping cm : md.classMappings()) {
            if (cm.extendsSetId() == null) {
                rewritten.add(cm);
            } else if (cm instanceof ClassMapping.Relational rcm) {
                rewritten.add(flattenExtends(rcm, bySetId, new LinkedHashSet<>(), md));
            } else {
                // Pure (M2M) extends is not covered by §5.2.3; reject loudly
                // rather than silently ignore the inheritance (AGENTS.md: no
                // fallbacks).
                throw new NotImplementedException(
                        "Class mapping for '" + cm.className() + "' uses extends ["
                      + cm.extendsSetId() + "] on " + kindOf(cm) + " class mapping; "
                      + "only Relational extends is supported. Mapping="
                      + md.qualifiedName());
            }
        }
        return md.withClassMappings(rewritten);
    }

    /**
     * Recursively flatten one Relational child's {@code extends} chain into a
     * single binding carrying the merged property mappings (child overrides
     * parent on property-name conflict).
     */
    private static ClassMapping.Relational flattenExtends(ClassMapping.Relational child,
                                                         Map<String, ClassMapping> bySetId,
                                                         Set<String> chain,
                                                         LegacyMappingDefinition md) {
        String parentSetId = child.extendsSetId();
        if (!chain.add(parentSetId)) {
            throw new ModelException(LegendCompileException.Phase.NORMALIZE,
                    "Circular 'extends' chain in mapping '" + md.qualifiedName()
                  + "': " + String.join(" -> ", chain) + " -> " + parentSetId);
        }
        ClassMapping parent = bySetId.get(parentSetId);
        if (parent == null) {
            throw new ModelException(LegendCompileException.Phase.NORMALIZE,
                    "Class mapping for '" + child.className() + "' extends ["
                  + parentSetId + "] but no class mapping with set id '" + parentSetId
                  + "' exists in mapping=" + md.qualifiedName());
        }
        if (!(parent instanceof ClassMapping.Relational parentRcm)) {
            throw new NotImplementedException(
                    "Class mapping for '" + child.className() + "' extends ["
                  + parentSetId + "] which is not a Relational mapping; only "
                  + "Relational extends is supported. Mapping=" + md.qualifiedName());
        }
        ClassMapping.Relational flatParent = parentRcm.extendsSetId() != null
                ? flattenExtends(parentRcm, bySetId, chain, md)
                : parentRcm;
        // Parent PMs first (declaration order), child overrides by property
        // IDENTITY = (name, targetSetId): a routed property's per-set
        // duplicates (employees[set1], employees[set2]) are DISTINCT
        // mappings — merging by name alone silently dropped all but the
        // last route (audit 11: the extends-of-union-Firm corpus family
        // then navigated one member only).
        LinkedHashMap<String, PropertyMapping> merged = new LinkedHashMap<>();
        for (PropertyMapping pm : flatParent.propertyMappings()) {
            merged.put(UnionSynthesis.pmIdentity(pm), pm);
        }
        for (PropertyMapping pm : child.propertyMappings()) {
            merged.put(UnionSynthesis.pmIdentity(pm), pm);
        }
        // prop[setId] routes do NOT inherit: the parent's set ids name the
        // PARENT mapping's sets — a child that re-unions its own members
        // (Person[mySet1] extends [set1]) can't resolve them, and the
        // name-keyed merge already collapsed multi-route PMs to one, whose
        // parent route would mis-read as a PARTIAL union route (wrong rows).
        // The child's own routes are authoritative; inherited multi-route
        // properties keep the merged single PM (equivalent-join shape).
        // Table-level attributes INHERIT-IF-ABSENT, child REPLACES (never
        // ANDs) — real legend-pure resolveFilter/resolveGroupBy/
        // resolveDistinct (platform_store_relational functions.pure:143-167)
        // and the pk priority ladder (:190-214). Hardcoding the child's
        // silently DROPPED a parent ~filter for filter-less children —
        // wrong ROWS, not an error (audit 17 bucket analysis).
        return new ClassMapping.Relational(
                child.className(), child.setId(), child.extendsSetId(), child.root(),
                child.mainTable() != null ? child.mainTable() : flatParent.mainTable(),
                child.filter() != null ? child.filter() : flatParent.filter(),
                child.distinct() || flatParent.distinct(),
                !child.groupBy().isEmpty() ? child.groupBy()
                        : flatParent.groupBy(),
                !child.primaryKey().isEmpty()
                        ? child.primaryKey() : flatParent.primaryKey(),
                new ArrayList<>(merged.values()), child.sourceUrl(),
                child.propertyTargetSets(), child.aggregation());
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

    /** A class mapping's kind, as its grammar names it (for a message). */
    private static String kindOf(ClassMapping cm) {
        return switch (cm) {
            case ClassMapping.Relational r -> "a Relational";
            case ClassMapping.Pure p -> "a Pure (M2M)";
            case ClassMapping.Union u -> "an Operation (union)";
            case ClassMapping.Inheritance i -> "an Operation (inheritance)";
            case ClassMapping.RelationFunction f -> "a Relation";
        };
    }
}
