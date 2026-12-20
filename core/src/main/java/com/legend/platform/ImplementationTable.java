// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.platform;
import com.legend.model.FunctionId;

import com.legend.builtin.NativeFn;
import com.legend.model.ClassMember;
import com.legend.model.Function;
import com.legend.model.FunctionDefinition;
import com.legend.model.NativeFunctionDefinition;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * WHAT EXECUTES EVERY DECLARATION: one {@link Implementation} per
 * {@link FunctionId} of a {@link DeclarationTable}, total by construction
 * (platform architecture untangle, step 2).
 *
 * <p>Built ONLY from explicit {@link Registrations}, each read exactly: a
 * lowering registry's key is matched to the catalog definition that generated
 * it (whole key, never parsed); a family member's overloads ARE definitions; a
 * form, a wall, a walled body and a subsumed program name exact FQNs, and apply
 * to every declaration there. A declaration no registration names takes the
 * default of its kind — {@code Unimplemented} when it is a native; when it has a
 * body, {@code Body}, unless the catalog declares a function at its FQN or the
 * platform implements one there in its own Pure ({@link Implementation.PlatformPure},
 * by id): then it is a version of a function the platform declares, with no row of
 * its own, and is {@link Implementation.Reason#NO_ROW refused} — upstream's body is
 * the spec, never the platform's implementation — unless a decision names its id
 * ({@code Registrations.upstreamBodies}, {@code refusedVersions}). This table is the one authority (build rebuild
 * Phase 3): the compiler's by-name suppressions (the PCT rule, the platform-owned
 * list) are gone, and every declaration at an FQN is a candidate.
 *
 * <p>A registration that names nothing the table declares is DANGLING; two
 * registrations that cannot both hold (a refusal and an implementation on one
 * id, two forms on one id) are CONFLICTS. Both are reported, never resolved
 * silently.
 */
public final class ImplementationTable {

    private Map<FunctionId, Implementation> rows;
    private List<String> dangling;
    private List<String> conflicts;
    private List<String> memberWalls;

    private ImplementationTable(Map<FunctionId, Implementation> rows, List<String> dangling,
            List<String> conflicts, List<String> memberWalls) {
        this.rows = Collections.unmodifiableMap(rows);
        this.dangling = List.copyOf(dangling);
        this.conflicts = List.copyOf(conflicts);
        this.memberWalls = List.copyOf(memberWalls);
        this.view = null;
        this.registrations = null;
    }

    // ---- SPIKE (never committed): a model's rows computed when asked, from the registrations' rules derived once ----

    private final @com.legend.base.Nullable DeclarationTable view;
    private final @com.legend.base.Nullable Registrations registrations;
    private final Map<FunctionId, java.util.Optional<Implementation>> got = new java.util.HashMap<>();
    private @com.legend.base.Nullable Set<String> viewCatalogFqns;

    private boolean materialized;

    private ImplementationTable(DeclarationTable view, Registrations registrations) {
        this.view = view;
        this.registrations = registrations;
        this.rows = Map.of();
        this.dangling = List.of();
        this.conflicts = List.of();
        this.memberWalls = List.of();
    }

    /** SPIKE: the table over {@code declarations}, each row computed when asked. */
    public static ImplementationTable view(DeclarationTable declarations, Registrations registrations) {
        return new ImplementationTable(declarations, registrations);
    }

    private void materialize() {
        if (view != null && !materialized) {
            materialized = true;
            ImplementationTable whole = build(java.util.Objects.requireNonNull(view),
                    java.util.Objects.requireNonNull(registrations));
            rows = whole.rows;
            dangling = whole.dangling;
            conflicts = whole.conflicts;
            memberWalls = whole.memberWalls;
        }
    }

    /** The registrations' rules, by id and by name, derived once a registrations value. */
    private static final class Rules {
        final Map<FunctionId, Set<Implementation.Position>> positions = new java.util.HashMap<>();
        final Map<FunctionId, Set<Class<? extends NativeFn.Member>>> families = new java.util.HashMap<>();
        final Map<String, CoreFn> forms = new java.util.HashMap<>();
        final Map<String, Implementation.Refused> walledNatives = new java.util.HashMap<>();
        final Map<String, Implementation.Refused> walledBodies = new java.util.HashMap<>();
        final Map<String, Implementation.Refused> subsumed = new java.util.HashMap<>();
        final Map<FunctionId, Implementation.Refused> refusedVersions = new java.util.HashMap<>();
        final Set<String> catalogFqns = new java.util.HashSet<>();
        final Registrations from;

        Rules(Registrations r) {
            from = r;
            for (var e : r.loweringKeys().entrySet()) {
                for (FunctionId id : e.getValue()) {
                    positions.computeIfAbsent(id, k -> EnumSet.noneOf(Implementation.Position.class)).add(e.getKey());
                }
            }
            for (var family : r.families().entrySet()) {
                for (NativeFunctionDefinition o : family.getValue()) {
                    families.computeIfAbsent(FunctionId.of(o), k -> new LinkedHashSet<>()).add(family.getKey());
                }
            }
            for (var e : r.forms().entrySet()) {
                for (String fqn : e.getValue()) {
                    forms.put(fqn, e.getKey());
                }
            }
            for (var e : r.walledNatives().entrySet()) {
                walledNatives.put(e.getKey(), new Implementation.Refused(Implementation.Reason.CANNOT_IMPLEMENT, e.getValue()));
            }
            for (var wall : r.walledBodies().entrySet()) {
                Implementation.Reason reason = switch (wall.getValue().kind()) {
                    case ENGINE_MACHINERY -> Implementation.Reason.ENGINE_MACHINERY;
                    case CANNOT_IMPLEMENT -> Implementation.Reason.CANNOT_IMPLEMENT;
                };
                walledBodies.put(wall.getKey(), new Implementation.Refused(reason, wall.getValue().why()));
            }
            for (String fqn : r.subsumed()) {
                subsumed.put(fqn, new Implementation.Refused(Implementation.Reason.MOOT,
                        "subsumed: its value is never needed on this platform"));
            }
            for (var e : r.refusedVersions().entrySet()) {
                Implementation.Reason reason = switch (e.getValue().kind()) {
                    case ENGINE_MACHINERY -> Implementation.Reason.ENGINE_MACHINERY;
                    case CANNOT_IMPLEMENT -> Implementation.Reason.CANNOT_IMPLEMENT;
                };
                refusedVersions.put(e.getKey(), new Implementation.Refused(reason, e.getValue().why()));
            }
            for (NativeFunctionDefinition n : r.catalog()) {
                catalogFqns.add(n.qualifiedName());
            }
        }
    }

    private static final java.util.IdentityHashMap<Registrations, Rules> RULES = new java.util.IdentityHashMap<>();

    private static synchronized Rules rules(Registrations r) {
        return RULES.computeIfAbsent(r, Rules::new);
    }

    /** the row of the declared {@code id}, as {@link #build}'s loop decides it */
    private Implementation rowNow(FunctionId id, Function decl) {
        Rules rules = rules(java.util.Objects.requireNonNull(registrations));
        DeclarationTable declarations = java.util.Objects.requireNonNull(view);
        Set<Implementation.Position> ps = rules.positions.getOrDefault(id, Set.of());
        Set<Class<? extends NativeFn.Member>> fs = rules.families.get(id);
        if (decl instanceof FunctionDefinition fd && fd.synthesizedFrom() != null
                && fd.synthesizedFrom().hat() == com.legend.model.SynthHat.PROP) {
            ClassMember member = new ClassMember(fd.synthesizedFrom().ownerFqn(), fd.synthesizedFrom().memberName());
            for (var family : rules.from.members().entrySet()) {
                if (family.getValue().contains(member)) {
                    if (fs == null || !(fs instanceof LinkedHashSet<?>) || rules.families.get(id) == fs) {
                        fs = fs == null ? new LinkedHashSet<>() : new LinkedHashSet<>(fs);
                    }
                    fs.add(family.getKey());
                }
            }
        }
        if (fs == null) {
            fs = Set.of();
        }
        String fqn = decl.qualifiedName();
        CoreFn form = rules.forms.get(fqn);
        Implementation.Refused refusal = rules.refusedVersions.get(id);
        if (refusal == null) {
            refusal = rules.subsumed.get(fqn);
        }
        if (refusal == null) {
            refusal = rules.walledBodies.get(fqn);
        }
        if (refusal == null) {
            refusal = rules.walledNatives.get(fqn);
        }
        boolean implemented = !ps.isEmpty() || !fs.isEmpty();
        boolean ownPure = rules.from.platformPure().contains(id);
        boolean decidedBody = rules.from.upstreamBodies().containsKey(id) && decl instanceof FunctionDefinition;
        if (form != null) {
            return new Implementation.Form(form, ps, fs);
        } else if (refusal != null) {
            return refusal;
        } else if (ownPure) {
            return new Implementation.PlatformPure();
        } else if (implemented) {
            return new Implementation.Intrinsic(ps, fs);
        } else if (decidedBody) {
            return new Implementation.Body();
        } else if (decl instanceof FunctionDefinition fd2) {
            Set<String> catalogFqns = viewCatalogFqns;
            if (catalogFqns == null) {
                catalogFqns = new java.util.HashSet<>(rules.catalogFqns);
                for (FunctionId pid : rules.from.platformPure()) {
                    Function f = declarations.get(pid);
                    if (f != null) {
                        catalogFqns.add(f.qualifiedName());
                    }
                }
                viewCatalogFqns = catalogFqns;
            }
            return catalogFqns.contains(fd2.qualifiedName())
                    ? new Implementation.Refused(Implementation.Reason.NO_ROW,
                            "the version " + id.qualified() + " of a function the platform declares has no row"
                                    + " of its own (upstream's body is the spec, not this platform's implementation)")
                    : new Implementation.Body();
        } else {
            return new Implementation.Unimplemented();
        }
    }

    /** The table over {@code declarations}, from {@code registrations}. */
    public static ImplementationTable build(DeclarationTable declarations, Registrations registrations) {
        List<String> dangling = new ArrayList<>();
        List<String> conflicts = new ArrayList<>();
        List<String> memberWalls = new ArrayList<>();

        // the lowering registers by identity (execution plan step 2): a key is
        // a declaration's id, matched whole against the declaration table
        Map<FunctionId, Set<Implementation.Position>> positions = new LinkedHashMap<>();
        for (var e : registrations.loweringKeys().entrySet()) {
            for (FunctionId id : e.getValue()) {
                if (declarations.get(id) == null) {
                    dangling.add(e.getKey() + " " + id);
                    continue;
                }
                positions.computeIfAbsent(id, k -> EnumSet.noneOf(Implementation.Position.class)).add(e.getKey());
            }
        }

        // the implementer families: each member's overloads ARE definitions
        Map<FunctionId, Set<Class<? extends NativeFn.Member>>> families = new LinkedHashMap<>();
        for (var family : registrations.families().entrySet()) {
            for (NativeFunctionDefinition o : family.getValue()) {
                FunctionId id = FunctionId.of(o);
                if (declarations.get(id) == null) {
                    dangling.add(family.getKey().getSimpleName() + " " + id);
                    continue;
                }
                families.computeIfAbsent(id, k -> new LinkedHashSet<>()).add(family.getKey());
            }
        }

        // the class members a family implements: a lifted derived-property
        // declaration whose PROVENANCE names a registered member. Verified
        // against class declarations, not here — a table without lifted
        // functions (the catalog alone) simply has no such rows
        for (FunctionId id : declarations.ids()) {
            if (declarations.get(id) instanceof FunctionDefinition fd && fd.synthesizedFrom() != null
                    && fd.synthesizedFrom().hat() == com.legend.model.SynthHat.PROP) {
                ClassMember member = new ClassMember(fd.synthesizedFrom().ownerFqn(), fd.synthesizedFrom().memberName());
                for (var family : registrations.members().entrySet()) {
                    if (family.getValue().contains(member)) {
                        families.computeIfAbsent(id, k -> new LinkedHashSet<>()).add(family.getKey());
                    }
                }
            }
        }

        // the language forms: every overload at each FQN a form owns
        Map<FunctionId, CoreFn> forms = new LinkedHashMap<>();
        for (var e : registrations.forms().entrySet()) {
            for (String fqn : e.getValue()) {
                List<Function> at = declarations.at(fqn);
                if (at.isEmpty()) {
                    dangling.add("CoreFn." + e.getKey().name() + " " + fqn);
                }
                for (Function f : at) {
                    CoreFn prior = forms.put(FunctionId.of(f), e.getKey());
                    if (prior != null && prior != e.getKey()) {
                        conflicts.add(FunctionId.of(f) + ": forms " + prior + " and " + e.getKey());
                    }
                }
            }
        }

        // the refusals, each with its reason
        Map<FunctionId, Implementation.Refused> refused = new LinkedHashMap<>();
        for (var e : registrations.walledNatives().entrySet()) {
            refuse(e.getKey(), new Implementation.Refused(Implementation.Reason.CANNOT_IMPLEMENT, e.getValue()),
                    "walled native", declarations, refused, dangling);
        }
        for (var wall : registrations.walledBodies().entrySet()) {
            if (declarations.at(wall.getKey()).isEmpty()) {
                // a walled CLASS MEMBER body (a lifted derived property or
                // constraint), not a function declaration: reported apart
                memberWalls.add(wall.getKey());
                continue;
            }
            Implementation.Reason reason = switch (wall.getValue().kind()) {
                case ENGINE_MACHINERY -> Implementation.Reason.ENGINE_MACHINERY;
                case CANNOT_IMPLEMENT -> Implementation.Reason.CANNOT_IMPLEMENT;
            };
            refuse(wall.getKey(), new Implementation.Refused(reason, wall.getValue().why()), "walled body",
                    declarations, refused, dangling);
        }
        for (String fqn : registrations.subsumed()) {
            refuse(fqn, new Implementation.Refused(Implementation.Reason.MOOT,
                    "subsumed: its value is never needed on this platform"), "subsumed",
                    declarations, refused, dangling);
        }

        // the FQNs the catalog declares a function at: a bodied declaration there that no registration
        // names is a version of a function the platform declares
        Set<String> catalogFqns = new java.util.HashSet<>();
        for (NativeFunctionDefinition n : registrations.catalog()) {
            catalogFqns.add(n.qualifiedName());
        }
        // the platform's own Pure, by id (Phase 3b, item 1b): the same rule covers the names it implements at
        Set<FunctionId> platformPure = new LinkedHashSet<>();
        for (FunctionId id : registrations.platformPure()) {
            Function f = declarations.get(id);
            if (f == null) {
                dangling.add("platform's own Pure " + id);
                continue;
            }
            platformPure.add(id);
            catalogFqns.add(f.qualifiedName());
        }
        // the decisions on the other versions at those names, by id
        Map<FunctionId, String> upstreamBodies = new LinkedHashMap<>();
        for (var e : registrations.upstreamBodies().entrySet()) {
            if (!(declarations.get(e.getKey()) instanceof FunctionDefinition)) {
                dangling.add("upstream body " + e.getKey());
                continue;
            }
            upstreamBodies.put(e.getKey(), e.getValue());
        }
        for (var e : registrations.refusedVersions().entrySet()) {
            if (declarations.get(e.getKey()) == null) {
                dangling.add("refused version " + e.getKey());
                continue;
            }
            Implementation.Reason reason = switch (e.getValue().kind()) {
                case ENGINE_MACHINERY -> Implementation.Reason.ENGINE_MACHINERY;
                case CANNOT_IMPLEMENT -> Implementation.Reason.CANNOT_IMPLEMENT;
            };
            refused.put(e.getKey(), new Implementation.Refused(reason, e.getValue().why()));
        }

        // one row per declaration
        Map<FunctionId, Implementation> rows = new LinkedHashMap<>();
        for (FunctionId id : declarations.ids()) {
            Set<Implementation.Position> ps = positions.getOrDefault(id, Set.of());
            Set<Class<? extends NativeFn.Member>> fs = families.getOrDefault(id, Set.of());
            CoreFn form = forms.get(id);
            Implementation.Refused refusal = refused.get(id);
            boolean implemented = !ps.isEmpty() || !fs.isEmpty();
            boolean ownPure = platformPure.contains(id);
            boolean decidedBody = upstreamBodies.containsKey(id);
            Implementation row;
            if (form != null) {
                if (refusal != null) {
                    conflicts.add(id + ": form " + form + " and a refusal (" + refusal.reason() + ")");
                }
                if (ownPure || decidedBody) {
                    conflicts.add(id + ": form " + form + " and " + (ownPure ? "the platform's own Pure" : "an upstream body"));
                }
                row = new Implementation.Form(form, ps, fs);
            } else if (refusal != null) {
                if (implemented) {
                    conflicts.add(id + ": refused (" + refusal.reason() + ") and implemented " + ps + " " + fs);
                }
                if (ownPure || decidedBody) {
                    conflicts.add(id + ": refused (" + refusal.reason() + ") and "
                            + (ownPure ? "the platform's own Pure" : "an upstream body"));
                }
                row = refusal;
            } else if (ownPure) {
                if (implemented || decidedBody) {
                    conflicts.add(id + ": the platform's own Pure and " + (implemented ? "implemented " + ps + " " + fs
                            : "an upstream body"));
                }
                row = new Implementation.PlatformPure();
            } else if (implemented) {
                if (decidedBody) {
                    conflicts.add(id + ": implemented " + ps + " " + fs + " and an upstream body");
                }
                row = new Implementation.Intrinsic(ps, fs);
            } else if (decidedBody) {
                row = new Implementation.Body();
            } else if (declarations.get(id) instanceof FunctionDefinition fd) {
                row = catalogFqns.contains(fd.qualifiedName())
                        ? new Implementation.Refused(Implementation.Reason.NO_ROW,
                                "the version " + id.qualified() + " of a function the platform declares has no row"
                                        + " of its own (upstream's body is the spec, not this platform's implementation)")
                        : new Implementation.Body();
            } else {
                row = new Implementation.Unimplemented();
            }
            rows.put(id, row);
        }
        return new ImplementationTable(rows, dangling, conflicts, memberWalls);
    }

    private static void refuse(String fqn, Implementation.Refused refusal, String source,
            DeclarationTable declarations, Map<FunctionId, Implementation.Refused> refused,
            List<String> dangling) {
        List<Function> at = declarations.at(fqn);
        if (at.isEmpty()) {
            dangling.add(source + " " + fqn);
        }
        for (Function f : at) {
            refused.put(FunctionId.of(f), refusal);
        }
    }

    /** The implementation of the declaration {@code id}, or null if the table does not declare it. */
    public @com.legend.base.Nullable Implementation of(FunctionId id) {
        if (view != null && !materialized) {
            java.util.Optional<Implementation> row = got.get(id);
            if (row == null) {
                Function decl = view.get(id);
                row = java.util.Optional.ofNullable(decl == null ? null : rowNow(id, decl));
                got.put(id, row);
            }
            return row.orElse(null);
        }
        return rows.get(id);
    }

    /** The row for {@code declaration}, or — for one outside this table — the
     *  default of its kind: {@code Body} for a body, {@code Unimplemented} for a
     *  native. A lowering with no model behind it meets such declarations. */
    public Implementation rowOf(Function declaration) {
        Implementation row = of(FunctionId.of(declaration));
        if (row != null) {
            return row;
        }
        return declaration instanceof FunctionDefinition ? new Implementation.Body()
                : new Implementation.Unimplemented();
    }

    /** Whether the platform runs {@code declaration} by its own rule or form
     *  (never by the declaration's body); false for null or an undeclared one. */
    public boolean runsByRule(com.legend.model.@com.legend.base.Nullable Function declaration) {
        return declaration != null && Implementation.byRule(of(FunctionId.of(declaration)));
    }

    /** Every row, in declaration order. */
    public Map<FunctionId, Implementation> rows() {
        materialize();
        return rows;
    }

    /** Registrations naming nothing the table declares. */
    public List<String> dangling() {
        materialize();
        return dangling;
    }

    /** Registrations that cannot both hold. */
    public List<String> conflicts() {
        materialize();
        return conflicts;
    }

    /** Walled class-member bodies (lifted derived properties, constraints): walls that are not function rows. */
    public List<String> memberWalls() {
        materialize();
        return memberWalls;
    }
}
