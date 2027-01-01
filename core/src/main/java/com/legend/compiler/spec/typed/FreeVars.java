// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler.spec.typed;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * THE free-variable function of the typed tree (rebuild W0.6 push 1): the
 * names a term reads that no binder inside the term binds. A substitution
 * is capture-avoiding exactly when no binder it passes under is a free
 * variable of a term it substitutes, so every substitution engine over the
 * typed tree asks this one function.
 *
 * <p>Binders: a {@link TypedLambda}'s parameters (over its body); a
 * {@link TypedLet} (over the LATER statements of the same body, never its
 * own value); {@link TypedMatch#param()} and {@code extraParam()} (over the
 * body, not the input or the extra argument); each
 * {@link TypedMatchRuntime.Arm}'s parameter and the node's
 * {@code extraParam} (over every arm body, not the input, the extra
 * argument or the dynamic arm prefix).
 *
 * <p>{@link TypedSerializeGraph#rowVar()} is deliberately NOT a binder
 * here: a name reported free that is in fact bound costs one rename; a
 * name reported bound that is in fact free is a capture.
 */
public final class FreeVars {

    private FreeVars() {
    }

    /** The free variables of one term. */
    public static Set<String> of(TypedSpec term) {
        return new LinkedHashSet<>(new Known(new IdentityHashMap<>(), false).of(term));
    }

    /** {@link #of}, what is known of each node kept in {@code memo} for the next term that shares nodes with this one
     *  ({@code lowering.SharedRelations}). */
    public static Set<String> ofShared(TypedSpec term, Map<TypedSpec, Set<String>> memo) {
        return new Known(memo, false).of(term);
    }

    /** The free variables of {@code term}, given that its subterm
     * {@code known} (the same node, wherever it stands) has the free
     * variables {@code knownFree}: the walk does not enter it. A term
     * grown step by step around its previous value (an unrolled fold's
     * accumulator) is then read in the size of the step, not of the
     * whole. */
    public static Set<String> of(TypedSpec term, TypedSpec known, Set<String> knownFree) {
        Map<TypedSpec, Set<String>> nodes = new IdentityHashMap<>();
        nodes.put(known, knownFree);
        return new LinkedHashSet<>(new Known(nodes, false).of(term));
    }

    /** The union over INDEPENDENT terms (an argument list, the values of
     * an environment): no term binds for another. */
    public static Set<String> of(Collection<? extends TypedSpec> terms) {
        Known known = new Known(new IdentityHashMap<>(), false);
        Set<String> out = new LinkedHashSet<>();
        for (TypedSpec t : terms) {
            out.addAll(known.of(t));
        }
        return out;
    }

    /** The free variables of a STATEMENT SEQUENCE: a let binds its name
     * for the statements after it. */
    public static Set<String> ofBody(List<? extends TypedSpec> statements) {
        return new LinkedHashSet<>(new Known(new IdentityHashMap<>(), false).sequence(statements, List.of()));
    }

    /** {@link #ofBody}, a graph tree's qualifier arguments read too ({@link TypedGraphTree#args}: no child of the
     *  {@link TypedGraphFetch} or the {@link TypedSerialize} that holds the tree, so the plain walk -- the inliner's
     *  and the substitution's -- does not enter them), under the same binders. The product's binding of a consumed let
     *  reads it (M10c item 12: an executeLegendQuery lambda's parameter read in {@code customer($processingDate)}). */
    public static Set<String> ofBodyReadingTrees(List<? extends TypedSpec> statements) {
        return new LinkedHashSet<>(new Known(new IdentityHashMap<>(), true).sequence(statements, List.of()));
    }

    /** Each free read of a variable in {@code statements}, a body's, told to {@code read} with the {@code from()}
     *  nearest around it: {@code under} where the statements hold none around it. A graph tree's qualifier arguments
     *  are read too, as {@link #ofBodyReadingTrees} reads them. */
    public static void readsUnder(List<? extends TypedSpec> statements, Optional<TypedFrom> under,
            BiConsumer<String, Optional<TypedFrom>> read) {
        new Under(read).sequence(statements, under, List.of());
    }

    /** Every name a binder beneath {@code term} introduces (a renaming
     * picks a name outside this set, so the new name is never re-bound
     * below). */
    public static Set<String> binders(TypedSpec term) {
        Set<String> out = new LinkedHashSet<>();
        term.eachNode(n -> {
            switch (n) {
                case TypedLambda l -> out.addAll(l.parameters());
                case TypedLet let -> out.add(let.name());
                case TypedMatch m -> {
                    out.add(m.param());
                    m.extraParam().ifPresent(out::add);
                }
                case TypedMatchRuntime mr -> {
                    mr.arms().forEach(a -> out.add(a.param()));
                    mr.extraParam().ifPresent(out::add);
                }
                default -> { }
            }
        });
        return out;
    }

    /** The name of every {@link TypedLet} beneath {@code term}. */
    public static Set<String> lets(TypedSpec term) {
        Set<String> out = new LinkedHashSet<>();
        term.eachNode(n -> {
            if (n instanceof TypedLet let) {
                out.add(let.name());
            }
        });
        return out;
    }

    /** The walk of {@link #readsUnder}: the binders are {@link Known}'s, each read told with the from() around it. */
    private record Under(BiConsumer<String, Optional<TypedFrom>> read) {

        void of(TypedSpec n, Optional<TypedFrom> under, List<String> bound) {
            switch (n) {
                case TypedVariable v -> {
                    if (!bound.contains(v.name())) {
                        read.accept(v.name(), under);
                    }
                }
                case TypedLambda l -> sequence(l.body(), under, and(bound, l.parameters()));
                case TypedMatch m -> {
                    of(m.input(), under, bound);
                    m.extra().ifPresent(e -> of(e, under, bound));
                    of(m.body(), under, and(bound, Known.with(m.param(), m.extraParam())));
                }
                case TypedMatchRuntime mr -> {
                    of(mr.input(), under, bound);
                    mr.extra().ifPresent(e -> of(e, under, bound));
                    mr.dynamicArms().ifPresent(d -> of(d, under, bound));
                    for (TypedMatchRuntime.Arm a : mr.arms()) {
                        of(a.body(), under, and(bound, Known.with(a.param(), mr.extraParam())));
                    }
                }
                case TypedFrom f -> {
                    for (TypedSpec c : f.children()) {
                        of(c, c == f.source() ? Optional.of(f) : under, bound);
                    }
                }
                default -> {
                    for (TypedGraphTree t : n instanceof TypedGraphFetch gf ? gf.tree()
                            : n instanceof TypedSerialize sz ? sz.tree() : List.<TypedGraphTree>of()) {
                        tree(t, under, bound);
                    }
                    for (TypedSpec c : n.children()) {
                        of(c, under, bound);
                    }
                }
            }
        }

        void sequence(List<? extends TypedSpec> statements, Optional<TypedFrom> under, List<String> bound) {
            List<String> scope = new ArrayList<>(bound);
            for (TypedSpec st : statements) {
                of(st, under, List.copyOf(scope));
                if (st instanceof TypedLet let) {
                    scope.add(let.name());
                }
            }
        }

        private void tree(TypedGraphTree t, Optional<TypedFrom> under, List<String> bound) {
            for (TypedSpec arg : t.args()) {
                of(arg, under, bound);
            }
            for (TypedGraphTree c : t.children()) {
                tree(c, under, bound);
            }
        }

        private static List<String> and(List<String> bound, List<String> more) {
            List<String> out = new ArrayList<>(bound);
            out.addAll(more);
            return out;
        }
    }

    /** What each node reads free, computed once a node and from the bottom up: a let's value stands at each of its reads
     *  as the one node, and a walk from the top would enter it at each. {@code trees}: a graph tree's arguments read
     *  too ({@link #ofBodyReadingTrees}). The sets are shared between nodes, so no caller is handed one to change. */
    private record Known(Map<TypedSpec, Set<String>> nodes, boolean trees) {

        Set<String> of(TypedSpec n) {
            Set<String> was = nodes.get(n);
            if (was != null) {
                return was;
            }
            Set<String> free = switch (n) {
                case TypedVariable v -> Set.of(v.name());
                case TypedLambda l -> sequence(l.body(), l.parameters());
                case TypedMatch m -> {
                    List<Set<String>> parts = new ArrayList<>();
                    parts.add(of(m.input()));
                    m.extra().ifPresent(e -> parts.add(of(e)));
                    parts.add(without(of(m.body()), with(m.param(), m.extraParam())));
                    yield union(parts);
                }
                case TypedMatchRuntime mr -> {
                    List<Set<String>> parts = new ArrayList<>();
                    parts.add(of(mr.input()));
                    mr.extra().ifPresent(e -> parts.add(of(e)));
                    mr.dynamicArms().ifPresent(d -> parts.add(of(d)));
                    for (TypedMatchRuntime.Arm a : mr.arms()) {
                        parts.add(without(of(a.body()), with(a.param(), mr.extraParam())));
                    }
                    yield union(parts);
                }
                default -> {
                    List<Set<String>> parts = new ArrayList<>();
                    if (trees) {
                        for (TypedGraphTree t : n instanceof TypedGraphFetch gf ? gf.tree()
                                : n instanceof TypedSerialize sz ? sz.tree() : List.<TypedGraphTree>of()) {
                            tree(t, parts);
                        }
                    }
                    for (TypedSpec c : n.children()) {
                        parts.add(of(c));
                    }
                    yield union(parts);
                }
            };
            nodes.put(n, free);
            return free;
        }

        /** A body's statements in order, {@code bound} already bound: a let binds its name for those after it. */
        Set<String> sequence(List<? extends TypedSpec> statements, List<String> bound) {
            List<String> scope = new ArrayList<>(bound);
            List<Set<String>> parts = new ArrayList<>();
            for (TypedSpec st : statements) {
                parts.add(without(of(st), scope));
                if (st instanceof TypedLet let) {
                    scope.add(let.name());
                }
            }
            return union(parts);
        }

        private void tree(TypedGraphTree t, List<Set<String>> parts) {
            for (TypedSpec arg : t.args()) {
                parts.add(of(arg));
            }
            for (TypedGraphTree c : t.children()) {
                tree(c, parts);
            }
        }

        private static List<String> with(String name, java.util.Optional<String> another) {
            return another.map(x -> List.of(name, x)).orElse(List.of(name));
        }

        /** {@code names} but those {@code bound}; itself where none is. */
        private static Set<String> without(Set<String> names, List<String> bound) {
            if (Collections.disjoint(names, bound)) {
                return names;
            }
            Set<String> out = new LinkedHashSet<>(names);
            bound.forEach(out::remove);
            return Collections.unmodifiableSet(out);
        }

        /** Every name in {@code parts}, in their order; the one part that names any, itself. */
        private static Set<String> union(List<Set<String>> parts) {
            Set<String> only = Set.of();
            Set<String> all = null;
            for (Set<String> p : parts) {
                if (p.isEmpty() || p == only) {
                    continue;
                }
                if (all == null && only.isEmpty()) {
                    only = p;
                    continue;
                }
                if (all == null) {
                    all = new LinkedHashSet<>(only);
                }
                all.addAll(p);
            }
            return all == null ? only : Collections.unmodifiableSet(all);
        }
    }
}
