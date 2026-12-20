// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.platform;
import com.legend.model.FunctionId;

import com.legend.model.Function;
import com.legend.model.FunctionDefinition;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * EVERY FUNCTION DECLARATION the platform knows, one per {@link FunctionId}
 * (platform architecture untangle, step 2). Its sources are the standard
 * library declared upstream, the catalog, and the platform's own modules; the
 * table does not care which, only that one id is one declaration.
 *
 * <p>The same id met twice is the same entity. The catalog restates upstream's
 * declarations id for id (CatalogUpstreamDiffTest pins DIVERGENT at zero), so a
 * catalog native and upstream's declaration of that id are one declaration:
 * the one WITH a body is kept, since it is the upstream reference and the
 * signature is identical. Two DIFFERENT bodies under one id cannot both be kept:
 * the first is, and the id is reported in {@link #duplicates()} — upstream
 * refuses a duplicate definition at compile; here the model builder still
 * admits one (a harness loading the prelude's copy beside upstream's original),
 * so the table reports rather than refuses, and a census pins the count.
 */
public final class DeclarationTable {

    private Map<FunctionId, Function> byId;
    private Map<String, List<Function>> byFqn;
    private List<String> duplicates;

    private DeclarationTable(Map<FunctionId, Function> byId, List<String> duplicates) {
        this.byId = Collections.unmodifiableMap(byId);
        this.duplicates = List.copyOf(duplicates);
        Map<String, List<Function>> fqns = new LinkedHashMap<>();
        for (Function f : byId.values()) {
            fqns.computeIfAbsent(f.qualifiedName(), k -> new ArrayList<>()).add(f);
        }
        fqns.replaceAll((k, v) -> List.copyOf(v));
        this.byFqn = Collections.unmodifiableMap(fqns);
        this.source = null;
    }

    // ---- SPIKE (never committed): a model's declarations answered when asked, as the whole table would answer ----

    /** Where a view finds its declarations: the catalog's, then the model's met before the view's moment. */
    public interface Source {
        @com.legend.base.Nullable Function catalogById(String qualifiedId);
        List<? extends Function> catalogAt(String fqn);
        List<Function> modelWithId(String qualifiedId);
        List<Function> modelAt(String fqn);
        /** every declaration, catalog first, in the order the whole table is built from */
        List<Function> all();
    }

    private final @com.legend.base.Nullable Source source;
    private final Map<FunctionId, java.util.Optional<Function>> gotById = new java.util.HashMap<>();
    private final Map<String, List<Function>> gotAt = new java.util.HashMap<>();

    private boolean materialized;

    private DeclarationTable(Source source) {
        this.source = source;
        this.byId = Map.of();
        this.byFqn = Map.of();
        this.duplicates = List.of();
    }

    /** SPIKE: a view over {@code source}, each answer the whole table's, computed when asked. */
    public static DeclarationTable view(Source source) {
        return new DeclarationTable(source);
    }

    /** the whole table, built when a whole view is asked of a view */
    private void materialize() {
        if (source != null && !materialized) {
            materialized = true;
            DeclarationTable whole = of(java.util.Objects.requireNonNull(source).all());
            byId = whole.byId;
            byFqn = whole.byFqn;
            duplicates = whole.duplicates;
        }
    }

    /** {@link #of}'s merge of one id's declarations, in the order the whole table meets them. */
    private @com.legend.base.Nullable Function merged(FunctionId id) {
        Source src = java.util.Objects.requireNonNull(source);
        Function prior = src.catalogById(id.qualified());
        for (Function f : src.modelWithId(id.qualified())) {
            if (prior == null) {
                prior = f;
            } else if (f instanceof FunctionDefinition && prior instanceof FunctionDefinition && !f.equals(prior)) {
                // a duplicate: the first kept
            } else if (f instanceof FunctionDefinition) {
                prior = f;
            }
        }
        return prior;
    }

    /** The table over {@code declarations}, merged by id. */
    public static DeclarationTable of(Collection<? extends Function> declarations) {
        Map<FunctionId, Function> byId = new LinkedHashMap<>();
        List<String> duplicates = new ArrayList<>();
        for (Function f : declarations) {
            FunctionId id = FunctionId.of(f);
            Function prior = byId.get(id);
            if (prior == null) {
                byId.put(id, f);
            } else if (f instanceof FunctionDefinition && prior instanceof FunctionDefinition
                    && !f.equals(prior)) {
                duplicates.add(id.qualified());
            } else if (f instanceof FunctionDefinition) {
                byId.put(id, f);   // the bodied declaration is upstream's reference
            }
        }

        return new DeclarationTable(byId, duplicates);
    }

    /** The declaration with exactly this id, or null. */
    public @com.legend.base.Nullable Function get(FunctionId id) {
        if (source != null && !materialized) {
            java.util.Optional<Function> got = gotById.get(id);
            if (got == null) {
                got = java.util.Optional.ofNullable(merged(id));
                gotById.put(id, got);
            }
            return got.orElse(null);
        }
        return byId.get(id);
    }

    /** Every declaration at {@code fqn} (its overloads), in insertion order. */
    public List<Function> at(String fqn) {
        if (source != null && !materialized) {
            List<Function> got = gotAt.get(fqn);
            if (got == null) {
                // the catalog's ids at the name in the catalog's order, then the model's new ids in the order met: the
                // whole table's order (its ids inserted catalog first), each id's merged declaration
                List<Function> out = new ArrayList<>();
                java.util.Set<FunctionId> seen = new java.util.HashSet<>();
                for (Function n : source.catalogAt(fqn)) {
                    FunctionId id = FunctionId.of(n);
                    if (seen.add(id)) {
                        Function d = get(id);
                        if (d != null) {
                            out.add(d);
                        }
                    }
                }
                for (Function f : source.modelAt(fqn)) {
                    FunctionId id = FunctionId.of(f);
                    if (seen.add(id)) {
                        Function d = get(id);
                        if (d != null) {
                            out.add(d);
                        }
                    }
                }
                got = List.copyOf(out);
                gotAt.put(fqn, got);
            }
            return got;
        }
        return byFqn.getOrDefault(fqn, List.of());
    }

    /** Ids declared by two different bodies (the first kept). */
    public List<String> duplicates() {
        materialize();
        return duplicates;
    }

    /** Every id, in insertion order. */
    public java.util.Set<FunctionId> ids() {
        materialize();
        return byId.keySet();
    }

    public int size() {
        materialize();
        return byId.size();
    }
}
